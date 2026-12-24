package com.yplay.player.twins

import com.yplay.player.extractor.SharedHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.spec.SecretKeySpec

/**
 * Configuration for the blind E2EE Supabase relay.
 * Use ONLY the project URL and public publishable/ANON key — NEVER embed a `service_role` key in the APK.
 */
data class TwinsSupabaseConfig(
    val projectUrl: String,
    val anonKey: String,
    val accessJwt: String = anonKey
) {
    val isConfigured: Boolean
        get() = projectUrl.startsWith("https://", ignoreCase = true) && anonKey.length >= 20

    val cleanBaseUrl: String
        get() = projectUrl.trim().trimEnd('/')
}

data class TwinsOnlineRoomMeta(
    val saltBase64: String,
    val maxPeople: Int
)

/**
 * Zero-trust E2EE relay transport backed by Supabase PostgREST.
 *
 * Security guarantees:
 * 1. Passwords NEVER leave the device (not even hashed).
 * 2. Room codes are hashed with SHA-256 (`room_hash`) before leaving the device.
 * 3. EVERY message, sender name, avatar, link preview, queue item, countdown, and sync event
 *    is encrypted locally with AES-256-GCM (random 12-byte IV) BEFORE network transmission.
 * 4. Tampered or wrong-key frames fail `AEADBadTagException` and are silently dropped.
 */
class TwinsSupabaseTransport(
    private val config: TwinsSupabaseConfig,
    private val roomCode: String,
    private val roomKey: SecretKeySpec,
    private val onChat: (TwinsChatMessage) -> Unit,
    private val onSync: (TwinsSyncEvent) -> Unit,
    private val onQueueAdd: (TwinsLinkPreview) -> Unit = {},
    private val onQueueRemove: (String) -> Unit = {},
    private val onCountdown: (Int, String, String) -> Unit = { _, _, _ -> },
    private val onCountdownTarget: (Long, String, String) -> Unit = { _, _, _ -> },
    private val onReadyChanged: (String, Boolean) -> Unit = { _, _ -> },
    private val onSeenReceived: (String, String, String) -> Unit = { _, _, _ -> },
    private val onKicked: (String, Boolean) -> Unit = { _, _ -> },
    private val onMemberSeen: (TwinsMember) -> Unit = {},
    private val onMemberLeft: (String) -> Unit = {},
    private val onAuthExpired: () -> String? = { null },
    private val onWrongPasswordDetected: () -> Unit = {},
    private val onError: (String) -> Unit = {},
    private val deleteRoomOnLeave: Boolean = false
) : TwinsTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val roomHash = sha256Hex(roomCode)

    @Volatile private var sessionJwt: String = config.accessJwt
    @Volatile private var lastSeenFrameId: Long = 0L
    @Volatile private var closed: Boolean = false
    @Volatile private var selfMember: TwinsMember? = null
    @Volatile private var lastPresenceSentMs: Long = 0L
    @Volatile private var hasDecryptedRemoteFrame: Boolean = false
    @Volatile private var wrongPasswordNotified: Boolean = false
    private val sentFrameIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val undecryptableFrameIds = java.util.Collections.synchronizedSet(HashSet<String>())
    private val memberLastSeenMs = ConcurrentHashMap<String, Long>()
    private val memberRepliedAtMs = ConcurrentHashMap<String, Long>()
    private var pollJob: Job? = null

    private fun ensureSessionJwt(): String? {
        if (sessionJwt != config.anonKey && sessionJwt.count { it == '.' } == 2) return sessionJwt
        onError("Sign in to TWINS to use Online E2EE rooms")
        return null
    }

    fun startPolling(intervalMs: Long = 1_500L) {
        if (!config.isConfigured) {
            onError("Online relay not configured")
            return
        }
        pollJob?.cancel()
        pollJob = scope.launch {
            ensureSessionJwt() ?: return@launch
            while (isActive && !closed) {
                fetchNewFrames()
                val now = System.currentTimeMillis()
                // Periodic presence heartbeat so late-joining peers & transient drops recover
                val self = selfMember
                if (self != null && now - lastPresenceSentMs >= PRESENCE_HEARTBEAT_MS) {
                    sendPresenceNow(self)
                }
                pruneStaleMembers(now)
                delay(intervalMs.coerceIn(750L, 10_000L))
            }
        }
    }

    fun sendQueueAdd(preview: TwinsLinkPreview) {
        val plain = """{"type":"queue_add","url":${jsonStr(preview.url)},"title":${jsonStr(preview.title)},"source":${jsonStr(preview.source)},"dur":${preview.durationSec},"thumb":${jsonStr(preview.thumbUrl)},"quality":${jsonStr(preview.qualityLabel)}}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendQueueRemove(url: String) {
        val plain = """{"type":"queue_remove","url":${jsonStr(url)}}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendCountdown(
        seconds: Int,
        mediaUrl: String,
        mediaTitle: String,
        targetStartAtMs: Long = System.currentTimeMillis() + seconds.coerceIn(1, 30) * 1_000L
    ) {
        val plain = """{"type":"countdown","sec":$seconds,"targetMs":$targetStartAtMs,"url":${jsonStr(mediaUrl)},"title":${jsonStr(mediaTitle)}}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendReady(memberId: String, ready: Boolean) {
        val plain = """{"type":"ready","id":${jsonStr(memberId)},"ready":$ready}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendSeen(messageId: String, readerName: String, readerAvatar: String) {
        val safeAv = sanitizeRemoteAvatar(readerAvatar)
        val plain = """{"type":"seen","msgId":${jsonStr(messageId)},"name":${jsonStr(readerName)},"avatar":${jsonStr(safeAv)}}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendKick(targetId: String, ban: Boolean) {
        val plain = """{"type":"kicked","targetId":${jsonStr(targetId)},"ban":$ban}"""
        enqueueEncryptedFrame(plain)
    }

    fun sendPresence(member: TwinsMember) {
        val sanitized = member.copy(avatarUrl = sanitizeRemoteAvatar(member.avatarUrl))
        selfMember = sanitized
        lastPresenceSentMs = System.currentTimeMillis()
        val frameId = "p_${sanitized.id}_${lastPresenceSentMs}"
        sentFrameIds.add(frameId)
        val plain = """{"type":"presence","fid":${jsonStr(frameId)},"id":${jsonStr(sanitized.id)},"name":${jsonStr(sanitized.displayName)},"username":${jsonStr(sanitized.username)},"tier":${sanitized.tierLevel},"initials":${jsonStr(sanitized.initials)},"avatar":${jsonStr(sanitized.avatarUrl)},"status":${jsonStr(sanitized.status.name)},"ready":${sanitized.isReady}}"""
        enqueueEncryptedFrame(plain)
    }

    private fun sendPresenceNow(member: TwinsMember) {
        lastPresenceSentMs = System.currentTimeMillis()
        val frameId = "p_${member.id}_${lastPresenceSentMs}"
        sentFrameIds.add(frameId)
        val plain = """{"type":"presence","fid":${jsonStr(frameId)},"id":${jsonStr(member.id)},"name":${jsonStr(member.displayName)},"username":${jsonStr(member.username)},"tier":${member.tierLevel},"initials":${jsonStr(member.initials)},"avatar":${jsonStr(member.avatarUrl)},"status":${jsonStr(member.status.name)},"ready":${member.isReady}}"""
        postEncryptedFrameSync(plain, allowAuthRefresh = true)
    }

    private fun pruneStaleMembers(nowMs: Long) {
        val selfId = selfMember?.id
        val stale = memberLastSeenMs.entries.filter { (id, ts) ->
            id != selfId && nowMs - ts > PRESENCE_STALE_MS
        }.map { it.key }
        stale.forEach { id ->
            memberLastSeenMs.remove(id)
            memberRepliedAtMs.remove(id)
            onMemberLeft(id)
        }
    }

    override fun sendChat(message: TwinsChatMessage) {
        if (message.id.isNotBlank()) sentFrameIds.add(message.id)
        enqueueEncryptedFrame(encodeChatPayload(message))
    }

    override fun sendSync(event: TwinsSyncEvent) {
        enqueueEncryptedFrame(encodeSyncPayload(event))
    }

    override fun leave() {
        val leavingSelf = selfMember
        closed = true
        pollJob?.cancel()
        pollJob = null
        if (config.isConfigured && (leavingSelf != null || deleteRoomOnLeave)) {
            scope.launch {
                if (leavingSelf != null && leavingSelf.id.isNotBlank()) {
                    val leaveJson = """{"type":"leave","id":${jsonStr(leavingSelf.id)}}"""
                    postEncryptedFrameSync(leaveJson, allowAuthRefresh = false)
                }
                if (deleteRoomOnLeave) {
                    deleteOnlineRoom(config, roomCode, sessionJwt)
                }
            }
        }
    }

    private fun enqueueEncryptedFrame(plainJson: String) {
        if (closed || !config.isConfigured) return
        scope.launch {
            postEncryptedFrameSync(plainJson, allowAuthRefresh = true)
        }
    }

    private fun postEncryptedFrameSync(plainJson: String, allowAuthRefresh: Boolean) {
        if (!config.isConfigured) return
        runCatching {
            val jwt = ensureSessionJwt() ?: return
            val bodyJson = buildEncryptedPostBody(roomHash, plainJson, roomKey)
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_frames")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .addHeader("Prefer", "return=minimal")
                .post(bodyJson.toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (resp.code == 401 && allowAuthRefresh) {
                    val refreshed = onAuthExpired()
                    if (!refreshed.isNullOrBlank()) {
                        sessionJwt = refreshed
                        postEncryptedFrameSync(plainJson, allowAuthRefresh = false)
                        return
                    }
                }
                if (!resp.isSuccessful) {
                    onError("Relay send failed (HTTP ${resp.code})")
                }
            }
        }.onFailure { err ->
            onError(err.message ?: "Relay send failed")
        }
    }

    private fun fetchNewFrames(allowAuthRefresh: Boolean = true) {
        if (closed || !config.isConfigured) return
        runCatching {
            val jwt = ensureSessionJwt() ?: return
            val url = "${config.cleanBaseUrl}/rest/v1/twins_frames" +
                "?room_hash=eq.$roomHash&id=gt.$lastSeenFrameId&order=id.asc&select=id,cipher_b64&limit=64"
            val req = Request.Builder()
                .url(url)
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (resp.code == 401 && allowAuthRefresh) {
                    val refreshed = onAuthExpired()
                    if (!refreshed.isNullOrBlank()) {
                        sessionJwt = refreshed
                        fetchNewFrames(allowAuthRefresh = false)
                    } else {
                        onError("Session expired — please sign in to TWINS again")
                    }
                    return
                }
                if (!resp.isSuccessful) return
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val id = row.optLong("id", 0L)
                    if (id > lastSeenFrameId) lastSeenFrameId = id
                    val cipher = row.optString("cipher_b64")
                    if (cipher.isBlank()) continue
                    val plain = runCatching { TwinsCrypto.decrypt(cipher, roomKey) }.getOrNull()
                    if (plain == null) {
                        undecryptableFrameIds.add(id.toString())
                        if (!hasDecryptedRemoteFrame && !wrongPasswordNotified && undecryptableFrameIds.isNotEmpty()) {
                            wrongPasswordNotified = true
                            onWrongPasswordDetected()
                        }
                        continue
                    }
                    dispatchDecryptedPayload(plain)
                }
            }
        }
    }

    private fun dispatchDecryptedPayload(plain: String) {
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "chat" -> {
                val msgId = obj.optString("id")
                if (msgId.isNotBlank() && msgId in sentFrameIds) return
                val lpObj = obj.optJSONObject("link")
                val preview = lpObj?.let {
                    TwinsLinkPreview(
                        url = it.optString("url"),
                        title = it.optString("title"),
                        source = it.optString("source", "Stream"),
                        durationSec = it.optLong("dur", 0L),
                        thumbUrl = it.optString("thumb"),
                        qualityLabel = it.optString("quality")
                    )
                }
                onChat(
                    TwinsChatMessage(
                        id = msgId,
                        senderId = obj.optString("senderId"),
                        senderName = obj.optString("sender", "Guest"),
                        senderUsername = obj.optString("username"),
                        senderInitials = obj.optString("initials", "G"),
                        senderAvatar = sanitizeRemoteAvatar(obj.optString("avatar")),
                        senderTierLevel = obj.optInt("tier", 1).coerceAtLeast(1),
                        isHost = obj.optBoolean("isHost", false),
                        isSelf = false,
                        text = obj.optString("text"),
                        linkPreview = preview,
                        timestampMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
            "queue_add" -> {
                val preview = TwinsLinkPreview(
                    url = obj.optString("url"),
                    title = obj.optString("title"),
                    source = obj.optString("source", "Stream"),
                    durationSec = obj.optLong("dur", 0L),
                    thumbUrl = obj.optString("thumb"),
                    qualityLabel = obj.optString("quality")
                )
                if (preview.url.isNotBlank()) onQueueAdd(preview)
            }
            "queue_remove" -> {
                val url = obj.optString("url")
                if (url.isNotBlank()) onQueueRemove(url)
            }
            "countdown" -> {
                val sec = obj.optInt("sec", TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS).coerceIn(1, 30)
                val targetMs = obj.optLong("targetMs", 0L)
                val url = obj.optString("url")
                val title = obj.optString("title")
                if (targetMs > 0L) onCountdownTarget(targetMs, url, title)
                else onCountdown(sec, url, title)
            }
            "ready" -> {
                val id = obj.optString("id").trim()
                if (id.isNotBlank()) onReadyChanged(id, obj.optBoolean("ready", true))
            }
            "seen" -> {
                val msgId = obj.optString("msgId").trim()
                val name = obj.optString("name").trim()
                if (msgId.isNotBlank() && name.isNotBlank()) {
                    onSeenReceived(msgId, name, sanitizeRemoteAvatar(obj.optString("avatar")))
                }
            }
            "kicked" -> {
                val targetId = obj.optString("targetId").trim()
                if (targetId.isNotBlank()) onKicked(targetId, obj.optBoolean("ban", false))
            }
            "presence" -> {
                val fid = obj.optString("fid")
                if (fid.isNotBlank() && fid in sentFrameIds) return
                val rawId = obj.optString("id").trim()
                val name = obj.optString("name", "Guest").trim().ifBlank { "Guest" }
                val memberId = rawId.ifBlank { "name_${name.lowercase()}" }
                val self = selfMember
                if (self != null && memberId == self.id) return
                hasDecryptedRemoteFrame = true
                val now = System.currentTimeMillis()
                val isFirstOrOld = (memberLastSeenMs.put(memberId, now) == null)
                val st = runCatching { TwinsMemberStatus.valueOf(obj.optString("status")) }
                    .getOrDefault(TwinsMemberStatus.READY)
                onMemberSeen(
                    TwinsMember(
                        id = memberId,
                        displayName = name,
                        initials = obj.optString("initials").ifBlank { name.firstOrNull()?.uppercaseChar()?.toString() ?: "G" },
                        username = obj.optString("username"),
                        avatarUrl = sanitizeRemoteAvatar(obj.optString("avatar")),
                        status = st,
                        isReady = obj.optBoolean("ready", true),
                        tierLevel = obj.optInt("tier", 1).coerceAtLeast(1)
                    )
                )
                // Immediately reply with our presence so a newly joined peer sees us right away
                val lastReply = memberRepliedAtMs[memberId] ?: 0L
                if (self != null && (isFirstOrOld || now - lastReply >= PRESENCE_REPLY_COOLDOWN_MS)) {
                    memberRepliedAtMs[memberId] = now
                    sendPresenceNow(self)
                }
            }
            "leave" -> {
                val leavingId = obj.optString("id").trim()
                if (leavingId.isNotBlank() && leavingId != selfMember?.id) {
                    memberLastSeenMs.remove(leavingId)
                    memberRepliedAtMs.remove(leavingId)
                    onMemberLeft(leavingId)
                }
            }
            "sync" -> {
                onSync(
                    TwinsSyncEvent(
                        action = obj.optString("action"),
                        positionMs = obj.optLong("pos", 0L),
                        mediaUrl = obj.optString("url"),
                        mediaTitle = obj.optString("title"),
                        timestampMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val PRESENCE_HEARTBEAT_MS = 12_000L
        private const val PRESENCE_REPLY_COOLDOWN_MS = 5_000L
        private const val PRESENCE_STALE_MS = 45_000L

        /** Never transmit device-local filesystem paths (e.g. /data/user/0/...) to other peers. */
        internal fun sanitizeRemoteAvatar(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                trimmed
            } else {
                ""
            }
        }

        fun createOnlineRoom(
            config: TwinsSupabaseConfig,
            roomCode: String,
            saltBase64: String,
            maxPeople: Int,
            jwt: String
        ): Result<Unit> = runCatching {
            val hash = sha256Hex(roomCode)
            val body = """{"room_hash":${jsonStr(hash)},"salt_b64":${jsonStr(saltBase64)},"max_people":${maxPeople.coerceIn(2, 12)}}"""
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_rooms")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .addHeader("Prefer", "return=minimal")
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Could not create online room (HTTP ${resp.code})")
            }
        }

        fun lookupOnlineRoom(
            config: TwinsSupabaseConfig,
            roomCode: String,
            jwt: String
        ): Result<TwinsOnlineRoomMeta> = runCatching {
            val hash = sha256Hex(roomCode)
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_rooms?room_hash=eq.$hash&select=salt_b64,max_people&limit=1")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Online lookup failed (HTTP ${resp.code})")
                val arr = JSONArray(resp.body?.string().orEmpty())
                if (arr.length() == 0) error("Room $roomCode not found or expired")
                val row = arr.getJSONObject(0)
                TwinsOnlineRoomMeta(
                    saltBase64 = row.optString("salt_b64"),
                    maxPeople = row.optInt("max_people", 6).coerceIn(2, 12)
                )
            }
        }

        fun deleteOnlineRoom(config: TwinsSupabaseConfig, roomCode: String, jwt: String) {
            runCatching {
                val hash = sha256Hex(roomCode)
                val req = Request.Builder()
                    .url("${config.cleanBaseUrl}/rest/v1/twins_rooms?room_hash=eq.$hash")
                    .addHeader("apikey", config.anonKey)
                    .addHeader("Authorization", "Bearer $jwt")
                    .delete()
                    .build()
                SharedHttpClient.instance.client.newCall(req).execute().close()
            }
        }

        /** One-way SHA-256 hash so plaintext room codes are never stored in Supabase. */
        fun sha256Hex(roomCode: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(roomCode.trim().uppercase().toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                digest.forEach { b -> append("%02x".format(b)) }
            }
        }

        private fun jsonStr(raw: String): String {
            val sb = StringBuilder(raw.length + 2)
            sb.append('"')
            for (ch in raw) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
                }
            }
            sb.append('"')
            return sb.toString()
        }

        /** Produces strictly opaque JSON containing ONLY `room_hash` and AES-256-GCM `cipher_b64`. */
        fun buildEncryptedPostBody(roomHash: String, plainJson: String, key: SecretKeySpec): String {
            val cipherB64 = TwinsCrypto.encrypt(plainJson, key)
            return """{"room_hash":${jsonStr(roomHash)},"cipher_b64":${jsonStr(cipherB64)}}"""
        }

        fun encodeChatPayload(message: TwinsChatMessage): String {
            val linkPart = message.linkPreview?.let { lp ->
                ""","link":{"url":${jsonStr(lp.url)},"title":${jsonStr(lp.title)},"source":${jsonStr(lp.source)},"dur":${lp.durationSec},"thumb":${jsonStr(lp.thumbUrl)},"quality":${jsonStr(lp.qualityLabel)}}"""
            }.orEmpty()
            return """{"type":"chat","id":${jsonStr(message.id)},"senderId":${jsonStr(message.senderId)},"sender":${jsonStr(message.senderName)},"username":${jsonStr(message.senderUsername)},"tier":${message.senderTierLevel},"initials":${jsonStr(message.senderInitials)},"avatar":${jsonStr(sanitizeRemoteAvatar(message.senderAvatar))},"isHost":${message.isHost},"text":${jsonStr(message.text)},"ts":${message.timestampMs}$linkPart}"""
        }

        fun encodeSyncPayload(event: TwinsSyncEvent): String {
            return """{"type":"sync","action":${jsonStr(event.action)},"pos":${event.positionMs},"url":${jsonStr(event.mediaUrl)},"title":${jsonStr(event.mediaTitle)},"ts":${event.timestampMs}}"""
        }
    }
}
