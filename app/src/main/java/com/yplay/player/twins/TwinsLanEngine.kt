package com.yplay.player.twins

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.spec.SecretKeySpec

/**
 * Zero-backend encrypted LAN host & client for TWINS — by Y Play.
 * Uses newline-delimited AES-256-GCM frames over TCP so passwords and chat never travel in plaintext.
 */
class TwinsLanEngine : TwinsTransport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(TwinsRoomState())
    val state: StateFlow<TwinsRoomState> = _state.asStateFlow()

    @Volatile private var roomKey: SecretKeySpec? = null
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var clientSocket: Socket? = null
    @Volatile private var clientWriter: BufferedWriter? = null
    @Volatile private var maxPeopleLimit: Int = 6
    @Volatile private var onRemoteSync: ((TwinsSyncEvent) -> Unit)? = null

    private val peerWriters = CopyOnWriteArrayList<BufferedWriter>()
    private val failedAttempts = ConcurrentHashMap<String, Pair<Int, Long>>()

    fun setSyncListener(listener: (TwinsSyncEvent) -> Unit) {
        onRemoteSync = listener
    }

    fun hostRoom(roomName: String, password: String, maxPeople: Int, displayName: String) {
        leave()
        if (password.length < 4) {
            _state.update { it.copy(error = "Password must be at least 4 characters") }
            return
        }
        val code = TwinsCrypto.generateRoomCode()
        val salt = TwinsCrypto.generateSaltBytes()
        val key = TwinsCrypto.deriveKey(password, salt)
        val clampedMax = maxPeople.coerceIn(2, 12)
        roomKey = key
        maxPeopleLimit = clampedMax

        scope.launch {
            runCatching {
                val ss = ServerSocket(0)
                serverSocket = ss
                val localIp = resolveLocalIpv4()
                val saltB64 = Base64.getEncoder().encodeToString(salt)
                _state.value = TwinsRoomState(
                    active = true,
                    isHost = true,
                    roomCode = code,
                    roomName = roomName.trim().ifBlank { "TWINS Room" },
                    hostAddress = localIp,
                    port = ss.localPort,
                    maxPeople = clampedMax,
                    peerCount = 1,
                    saltBase64 = saltB64
                )
                while (!ss.isClosed) {
                    val sock = ss.accept()
                    handlePeerSocket(sock, displayName)
                }
            }.onFailure { err ->
                if (_state.value.active) {
                    _state.update { it.copy(error = err.message ?: "Room closed") }
                }
            }
        }
    }

    private fun handlePeerSocket(sock: Socket, hostName: String) {
        scope.launch {
            val ip = sock.inetAddress?.hostAddress.orEmpty()
            val now = System.currentTimeMillis()
            val lockInfo = failedAttempts[ip]
            if (lockInfo != null && lockInfo.first >= 3 && now < lockInfo.second) {
                runCatching { sock.close() }
                return@launch
            }
            if (peerWriters.size + 1 >= maxPeopleLimit) {
                runCatching { sock.close() }
                return@launch
            }

            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val key = roomKey ?: run { sock.close(); return@launch }

            try {
                // First line must decrypt cleanly with the room password key
                val authLine = reader.readLine() ?: run { sock.close(); return@launch }
                val authJson = JSONObject(TwinsCrypto.decrypt(authLine, key))
                if (authJson.optString("type") != "join") {
                    sock.close()
                    return@launch
                }
                failedAttempts.remove(ip)
                val peerName = authJson.optString("name").ifBlank { "Guest" }
                peerWriters.add(writer)
                _state.update { it.copy(peerCount = peerWriters.size + 1) }

                val welcome = JSONObject()
                    .put("type", "welcome")
                    .put("host", hostName)
                    .put("roomName", _state.value.roomName)
                    .put("peerCount", peerWriters.size + 1)
                sendEncrypted(writer, welcome.toString(), key)

                while (true) {
                    val line = reader.readLine() ?: break
                    val plain = TwinsCrypto.decrypt(line, key)
                    handleIncomingJson(plain, isHostSender = false)
                    broadcastRaw(line, exclude = writer)
                }
            } catch (_: Throwable) {
                val prev = failedAttempts[ip]?.first ?: 0
                failedAttempts[ip] = (prev + 1) to (System.currentTimeMillis() + 30_000L)
            } finally {
                peerWriters.remove(writer)
                _state.update { it.copy(peerCount = peerWriters.size + 1) }
                runCatching { sock.close() }
            }
        }
    }

    fun joinRoom(
        hostAddress: String,
        port: Int,
        saltBase64: String,
        password: String,
        displayName: String,
        roomCode: String
    ) {
        leave()
        scope.launch {
            runCatching {
                val salt = Base64.getDecoder().decode(saltBase64)
                val key = TwinsCrypto.deriveKey(password, salt)
                roomKey = key
                val sock = Socket(hostAddress.trim(), port)
                clientSocket = sock
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                clientWriter = writer

                val joinFrame = JSONObject()
                    .put("type", "join")
                    .put("name", displayName.ifBlank { "Guest" })
                sendEncrypted(writer, joinFrame.toString(), key)

                val welcomeLine = reader.readLine() ?: error("Wrong password or room full")
                val welcome = JSONObject(TwinsCrypto.decrypt(welcomeLine, key))
                _state.value = TwinsRoomState(
                    active = true,
                    isHost = false,
                    roomCode = roomCode,
                    roomName = welcome.optString("roomName", "TWINS Room"),
                    hostAddress = hostAddress,
                    port = port,
                    peerCount = welcome.optInt("peerCount", 2),
                    saltBase64 = saltBase64
                )

                while (true) {
                    val line = reader.readLine() ?: break
                    val plain = TwinsCrypto.decrypt(line, key)
                    handleIncomingJson(plain, isHostSender = true)
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(active = false, error = err.message?.ifBlank { "Couldn't unlock room" } ?: "Couldn't unlock room")
                }
            }
        }
    }

    fun rejectJoinRequest(id: String) {
        _state.update { s -> s.copy(pendingRequests = s.pendingRequests.filterNot { it.id == id }) }
    }

    /** Adds a video to the shared Up Next queue (deduped by URL) and broadcasts it to all peers. */
    fun enqueueVideo(preview: TwinsLinkPreview) {
        val key = roomKey ?: return
        _state.update { s ->
            if (s.queue.any { it.url == preview.url }) s
            else s.copy(queue = s.queue + preview)
        }
        sendFrame(
            JSONObject()
                .put("type", "queue_add")
                .put("url", preview.url)
                .put("title", preview.title)
                .put("source", preview.source)
                .put("dur", preview.durationSec)
                .put("thumb", preview.thumbUrl)
                .put("quality", preview.qualityLabel)
                .toString(),
            key
        )
    }

    fun removeFromQueue(url: String) {
        val key = roomKey ?: return
        _state.update { s -> s.copy(queue = s.queue.filterNot { it.url == url }) }
        sendFrame(JSONObject().put("type", "queue_remove").put("url", url).toString(), key)
    }

    /**
     * Locks every peer in the room and runs a synchronized 10s backward countdown before starting playback.
     */
    fun startWithCountdown(seconds: Int = 10, mediaUrl: String = "", mediaTitle: String = "") {
        val total = seconds.coerceIn(3, 30)
        val key = roomKey ?: return
        _state.update { it.copy(countdownSeconds = total, isLockedInRoom = true) }
        sendFrame(
            JSONObject()
                .put("type", "countdown")
                .put("sec", total)
                .put("url", mediaUrl)
                .put("title", mediaTitle)
                .toString(),
            key
        )
        runCountdownLoop(total, mediaUrl, mediaTitle)
    }

    private fun runCountdownLoop(totalSeconds: Int, mediaUrl: String, mediaTitle: String) {
        scope.launch {
            for (sec in totalSeconds downTo 1) {
                if (!_state.value.active) return@launch
                _state.update { it.copy(countdownSeconds = sec, isLockedInRoom = true) }
                kotlinx.coroutines.delay(1000L)
            }
            if (!_state.value.active) return@launch
            _state.update { it.copy(countdownSeconds = 0, isLockedInRoom = false) }
            val startEvent = TwinsSyncEvent(action = "play", positionMs = 0L, mediaUrl = mediaUrl, mediaTitle = mediaTitle)
            if (_state.value.isHost) {
                sendSync(startEvent)
            }
            onRemoteSync?.invoke(startEvent)
        }
    }

    override fun sendChat(message: TwinsChatMessage) {
        val key = roomKey ?: return
        val localMsg = message.copy(isSelf = true)
        _state.update { it.copy(messages = (it.messages + localMsg).takeLast(120)) }
        val json = JSONObject()
            .put("type", "chat")
            .put("id", message.id.ifBlank { UUID.randomUUID().toString() })
            .put("sender", message.senderName)
            .put("initials", message.senderInitials)
            .put("isHost", _state.value.isHost)
            .put("text", message.text)
            .put("ts", message.timestampMs)
        message.linkPreview?.let { lp ->
            json.put(
                "link",
                JSONObject()
                    .put("url", lp.url)
                    .put("title", lp.title)
                    .put("source", lp.source)
                    .put("dur", lp.durationSec)
                    .put("thumb", lp.thumbUrl)
                    .put("quality", lp.qualityLabel)
            )
        }
        sendFrame(json.toString(), key)
    }

    override fun sendSync(event: TwinsSyncEvent) {
        val key = roomKey ?: return
        val json = JSONObject()
            .put("type", "sync")
            .put("action", event.action)
            .put("pos", event.positionMs)
            .put("url", event.mediaUrl)
            .put("title", event.mediaTitle)
            .put("ts", event.timestampMs)
        sendFrame(json.toString(), key)
    }

    override fun leave() {
        runCatching { serverSocket?.close() }
        runCatching { clientSocket?.close() }
        peerWriters.forEach { w -> runCatching { w.close() } }
        peerWriters.clear()
        serverSocket = null
        clientSocket = null
        clientWriter = null
        roomKey = null
        _state.value = TwinsRoomState() // Auto-burns chat in memory on close
    }

    private fun handleIncomingJson(plain: String, isHostSender: Boolean) {
        val obj = JSONObject(plain)
        when (obj.optString("type")) {
            "chat" -> {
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
                val msg = TwinsChatMessage(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    senderName = obj.optString("sender", "Guest"),
                    senderInitials = obj.optString("initials", "G"),
                    isHost = obj.optBoolean("isHost", isHostSender),
                    isSelf = false,
                    text = obj.optString("text"),
                    linkPreview = preview,
                    timestampMs = obj.optLong("ts", System.currentTimeMillis())
                )
                _state.update { it.copy(messages = (it.messages + msg).takeLast(120)) }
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
                if (preview.url.isNotBlank()) {
                    _state.update { s ->
                        if (s.queue.any { it.url == preview.url }) s else s.copy(queue = s.queue + preview)
                    }
                }
            }
            "queue_remove" -> {
                val url = obj.optString("url")
                if (url.isNotBlank()) {
                    _state.update { s -> s.copy(queue = s.queue.filterNot { it.url == url }) }
                }
            }
            "countdown" -> {
                val sec = obj.optInt("sec", 10).coerceIn(1, 30)
                runCountdownLoop(sec, obj.optString("url"), obj.optString("title"))
            }
            "sync" -> {
                val ev = TwinsSyncEvent(
                    action = obj.optString("action"),
                    positionMs = obj.optLong("pos", 0L),
                    mediaUrl = obj.optString("url"),
                    mediaTitle = obj.optString("title"),
                    timestampMs = obj.optLong("ts", System.currentTimeMillis())
                )
                onRemoteSync?.invoke(ev)
            }
        }
    }

    private fun sendFrame(plain: String, key: SecretKeySpec) {
        scope.launch {
            val enc = TwinsCrypto.encrypt(plain, key)
            if (_state.value.isHost) {
                broadcastRaw(enc, exclude = null)
            } else {
                clientWriter?.let { w ->
                    runCatching {
                        w.write(enc)
                        w.newLine()
                        w.flush()
                    }
                }
            }
        }
    }

    private fun sendEncrypted(writer: BufferedWriter, plain: String, key: SecretKeySpec) {
        val enc = TwinsCrypto.encrypt(plain, key)
        writer.write(enc)
        writer.newLine()
        writer.flush()
    }

    private fun broadcastRaw(encryptedLine: String, exclude: BufferedWriter?) {
        peerWriters.forEach { w ->
            if (w !== exclude) {
                runCatching {
                    w.write(encryptedLine)
                    w.newLine()
                    w.flush()
                }
            }
        }
    }

    private fun resolveLocalIpv4(): String {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching "127.0.0.1"
            while (ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val a = addrs.nextElement()
                    if (a is Inet4Address && !a.isLoopbackAddress) return@runCatching a.hostAddress ?: "127.0.0.1"
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }
}
