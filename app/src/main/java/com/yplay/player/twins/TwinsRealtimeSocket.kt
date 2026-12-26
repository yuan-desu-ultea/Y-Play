package com.yplay.player.twins

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class TwinsPresenceState(
    val userId: String,
    val displayName: String = "",
    val ready: Boolean = true,
    val buffering: Boolean = false,
    val avatarUrl: String = ""
)

/**
 * Lightweight OkHttp WebSocket client for Supabase Realtime Phoenix Channels v1.0.0.
 * Zero extra heavy dependencies (reuses existing OkHttp client).
 *
 * Subscribes to private authorized channels:
 * - `realtime:room:<roomId>:control` (host-only broadcast; MEMBER_KICKED / HOST_CHANGED events)
 * - `realtime:room:<roomId>:chat` (DB-trigger broadcast from `public.twins_room_messages`)
 */
class TwinsRealtimeSocket(
    private val projectUrl: String,
    private val anonKey: String,
    private val accessJwt: String,
    private val roomId: String,
    private val selfUserId: String,
    private val httpClient: OkHttpClient,
    private val onAnchorReceived: (TwinsAnchor) -> Unit,
    private val onChatBroadcast: (JSONObject) -> Unit,
    private val onHostChanged: (newHostId: String, newHostEpoch: Long) -> Unit,
    private val onMemberKicked: (targetUserId: String) -> Unit,
    private val onPresenceUpdate: (List<TwinsPresenceState>) -> Unit = {},
    private val onConnected: () -> Unit = {},
    private val onDisconnected: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)
    private var socket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private val activePresence = ConcurrentHashMap<String, TwinsPresenceState>()
    @Volatile private var closed = false
    @Volatile private var latestPresence: TwinsPresenceState? = null

    private val controlTopic get() = "realtime:room:$roomId:control"
    private val chatTopic get() = "realtime:room:$roomId:chat"

    fun connect() {
        closed = false
        val wsBase = projectUrl.trim().trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val url = "$wsBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        val req = Request.Builder().url(url).build()
        socket = httpClient.newWebSocket(req, listener)
    }

    /** Leaves and re-joins private channels to refresh cached Supabase Realtime authorization. */
    fun refreshChannelAuth() {
        sendFrame(controlTopic, "phx_leave", JSONObject())
        sendFrame(chatTopic, "phx_leave", JSONObject())
        scope.launch {
            delay(120L)
            if (!closed) {
                joinPrivateChannel(controlTopic, allowBroadcastSelf = false)
                joinPrivateChannel(chatTopic, allowBroadcastSelf = false)
            }
        }
    }

    fun sendAnchorBroadcast(anchor: TwinsAnchor) {
        val payload = JSONObject()
            .put("type", "broadcast")
            .put("event", "sync_anchor")
            .put("payload", TwinsAnchorCodec.toJson(anchor))
        sendFrame(controlTopic, "broadcast", payload)
    }

    fun trackPresence(presence: TwinsPresenceState) {
        latestPresence = presence
        val payload = JSONObject()
            .put("type", "presence")
            .put("event", "track")
            .put(
                "payload",
                JSONObject()
                    .put("user_id", presence.userId)
                    .put("display_name", presence.displayName)
                    .put("ready", presence.ready)
                    .put("buffering", presence.buffering)
                    .put("avatar_url", presence.avatarUrl)
            )
        sendFrame(controlTopic, "presence", payload)
    }

    fun close() {
        closed = true
        heartbeatJob?.cancel()
        heartbeatJob = null
        runCatching {
            sendFrame(controlTopic, "phx_leave", JSONObject())
            sendFrame(chatTopic, "phx_leave", JSONObject())
            socket?.close(1000, "Leaving room")
        }
        activePresence.clear()
        socket = null
    }

    private fun joinPrivateChannel(topic: String, allowBroadcastSelf: Boolean) {
        val config = JSONObject()
            .put("private", true)
            .put("broadcast", JSONObject().put("self", allowBroadcastSelf).put("ack", false))
            .put("presence", JSONObject().put("key", selfUserId))
        val payload = JSONObject()
            .put("config", config)
            .put("access_token", accessJwt)
        sendFrame(topic, "phx_join", payload)
    }

    private fun sendFrame(topic: String, event: String, payload: JSONObject) {
        val frame = JSONObject()
            .put("topic", topic)
            .put("event", event)
            .put("payload", payload)
            .put("ref", refCounter.getAndIncrement().toString())
        socket?.send(frame.toString())
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !closed) {
                delay(25_000L)
                sendFrame("phoenix", "heartbeat", JSONObject())
            }
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            joinPrivateChannel(controlTopic, allowBroadcastSelf = false)
            joinPrivateChannel(chatTopic, allowBroadcastSelf = false)
            startHeartbeat()
            latestPresence?.let { trackPresence(it) }
            onConnected()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val frame = runCatching { JSONObject(text) }.getOrNull() ?: return
            val topic = frame.optString("topic")
            val event = frame.optString("event")
            val payload = frame.optJSONObject("payload") ?: return

            when (event) {
                "broadcast" -> {
                    val innerEvent = payload.optString("event")
                    val inner = payload.optJSONObject("payload") ?: return
                    when (innerEvent) {
                        "sync_anchor" -> TwinsAnchorCodec.fromJson(inner)?.let(onAnchorReceived)
                        "host_changed" -> {
                            val newHost = inner.optString("new_host_id")
                            val newEpoch = inner.optLong("host_epoch", 0L)
                            if (newHost.isNotBlank() && newEpoch > 0L) {
                                onHostChanged(newHost, newEpoch)
                            }
                        }
                        "member_kicked" -> {
                            val target = inner.optString("target_user_id")
                            if (target.isNotBlank()) onMemberKicked(target)
                        }
                        "chat_message" -> onChatBroadcast(inner)
                    }
                }
                "presence_state" -> {
                    if (topic == controlTopic) {
                        activePresence.clear()
                        val keys = payload.keys()
                        while (keys.hasNext()) {
                            val uid = keys.next()
                            val meta = payload.optJSONObject(uid)?.optJSONArray("metas")?.optJSONObject(0) ?: continue
                            activePresence[uid] = TwinsPresenceState(
                                userId = uid,
                                displayName = meta.optString("display_name"),
                                ready = meta.optBoolean("ready", true),
                                buffering = meta.optBoolean("buffering", false),
                                avatarUrl = meta.optString("avatar_url")
                            )
                        }
                        onPresenceUpdate(activePresence.values.toList())
                    }
                }
                "presence_diff" -> {
                    if (topic == controlTopic) {
                        val leaves = payload.optJSONObject("leaves")
                        if (leaves != null) {
                            val lkeys = leaves.keys()
                            while (lkeys.hasNext()) activePresence.remove(lkeys.next())
                        }
                        val joins = payload.optJSONObject("joins")
                        if (joins != null) {
                            val jkeys = joins.keys()
                            while (jkeys.hasNext()) {
                                val uid = jkeys.next()
                                val meta = joins.optJSONObject(uid)?.optJSONArray("metas")?.optJSONObject(0) ?: continue
                                activePresence[uid] = TwinsPresenceState(
                                    userId = uid,
                                    displayName = meta.optString("display_name"),
                                    ready = meta.optBoolean("ready", true),
                                    buffering = meta.optBoolean("buffering", false),
                                    avatarUrl = meta.optString("avatar_url")
                                )
                            }
                        }
                        onPresenceUpdate(activePresence.values.toList())
                    }
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!closed) onDisconnected(reason.ifBlank { "Connection closed" })
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!closed) onDisconnected(t.message ?: "Realtime error")
        }
    }
}
