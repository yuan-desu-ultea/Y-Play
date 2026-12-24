package com.yplay.player.twins

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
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
 *
 * Protocol:
 * 1. Optional pre-auth handshake (`salt_req` -> `salt_res`) exchanges ONLY the public 16-byte
 *    random salt + room code check so manual `IP:Port` joins never fail from a missing salt.
 *    Passwords are NEVER sent over the network.
 * 2. All subsequent frames are newline-delimited AES-256-GCM ciphertexts keyed via PBKDF2.
 * 3. Wrong password fails `AEADBadTagException` and counts toward a 3-try / 30s IP lockout.
 */
class TwinsLanEngine : TwinsTransport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(TwinsRoomState())
    val state: StateFlow<TwinsRoomState> = _state.asStateFlow()

    @Volatile private var roomKey: SecretKeySpec? = null
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var clientSocket: Socket? = null
    @Volatile private var clientWriter: BufferedWriter? = null
    private val clientWriteLock = Any()
    @Volatile private var maxPeopleLimit: Int = 6
    @Volatile private var onRemoteSync: ((TwinsSyncEvent) -> Unit)? = null
    @Volatile private var onStateEvent: ((String) -> Unit)? = null

    private var acceptJob: Job? = null
    private var countdownJob: Job? = null

    private data class ConnectedPeer(
        val id: String,
        val displayName: String,
        val initials: String,
        val avatarUrl: String,
        val writer: BufferedWriter,
        val socket: Socket,
        val writeLock: Any = Any()
    )

    private val peers = CopyOnWriteArrayList<ConnectedPeer>()
    private val failedAttempts = ConcurrentHashMap<String, Pair<Int, Long>>()

    fun setSyncListener(listener: (TwinsSyncEvent) -> Unit) {
        onRemoteSync = listener
    }

    fun setStatusListener(listener: (String) -> Unit) {
        onStateEvent = listener
    }

    fun hostRoom(
        roomName: String,
        password: String,
        maxPeople: Int,
        displayName: String,
        avatarUrl: String = "",
        presetCode: String = "",
        autoBurnChat: Boolean = true,
        hostControlsOnly: Boolean = true
    ) {
        leave()
        if (password.length < 4) {
            _state.update { it.copy(error = "Password must be at least 4 characters") }
            return
        }
        val code = presetCode.trim().uppercase().take(6).takeIf { it.length >= 4 } ?: TwinsCrypto.generateRoomCode()
        val salt = TwinsCrypto.generateSaltBytes()
        val key = TwinsCrypto.deriveKey(password, salt)
        val clampedMax = maxPeople.coerceIn(2, 12)
        val cleanHost = displayName.trim().take(24).ifBlank { "Host" }
        roomKey = key
        maxPeopleLimit = clampedMax

        _state.update { it.copy(connecting = true, error = "") }
        acceptJob = scope.launch {
            runCatching {
                val ss = ServerSocket(0)
                serverSocket = ss
                val localIp = resolveLocalIpv4()
                val saltB64 = Base64.getEncoder().encodeToString(salt)
                val hostMember = TwinsMember(
                    id = "host",
                    displayName = cleanHost,
                    initials = cleanHost.firstOrNull()?.uppercaseChar()?.toString() ?: "H",
                    avatarUrl = avatarUrl,
                    status = TwinsMemberStatus.HOST
                )
                _state.value = TwinsRoomState(
                    active = true,
                    connecting = false,
                    isHost = true,
                    transportMode = TwinsTransportMode.LAN,
                    roomCode = code,
                    roomName = roomName.trim().ifBlank { "TWINS Room" },
                    hostAddress = localIp,
                    port = ss.localPort,
                    maxPeople = clampedMax,
                    peerCount = 1,
                    peakPeerCount = 1,
                    startedAtMs = System.currentTimeMillis(),
                    autoBurnChat = autoBurnChat,
                    hostControlsOnly = hostControlsOnly,
                    saltBase64 = saltB64,
                    members = listOf(hostMember)
                )
                onStateEvent?.invoke("Room $code ready on Wi-Fi LAN")
                while (!ss.isClosed) {
                    val sock = ss.accept()
                    handlePeerSocket(sock, cleanHost, avatarUrl)
                }
            }.onFailure { err ->
                if (serverSocket != null) {
                    _state.update {
                        it.copy(
                            connecting = false,
                            error = err.message?.ifBlank { "Room closed" } ?: "Room closed"
                        )
                    }
                }
            }
        }
    }

    private fun handlePeerSocket(sock: Socket, hostName: String, hostAvatar: String) {
        scope.launch {
            val ip = sock.inetAddress?.hostAddress.orEmpty()
            val now = System.currentTimeMillis()
            val lockInfo = failedAttempts[ip]
            if (lockInfo != null && lockInfo.first >= 3 && now < lockInfo.second) {
                runCatching { sock.close() }
                return@launch
            }
            if (peers.size + 1 >= maxPeopleLimit) {
                runCatching { sock.close() }
                return@launch
            }

            sock.soTimeout = 15_000
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val key = roomKey ?: run { runCatching { sock.close() }; return@launch }

            var registeredPeer: ConnectedPeer? = null
            try {
                var firstLine = reader.readLine() ?: run { sock.close(); return@launch }

                // Pre-auth salt handshake allows manual IP:Port joins without scanning QR
                if (firstLine.startsWith("{")) {
                    val req = JSONObject(firstLine)
                    if (req.optString("type") == "salt_req") {
                        val reqCode = req.optString("code").trim().uppercase()
                        val expectedCode = _state.value.roomCode.uppercase()
                        if (reqCode.isNotBlank() && reqCode != expectedCode) {
                            writer.write(JSONObject().put("type", "err").put("msg", "Room code mismatch").toString())
                            writer.newLine()
                            writer.flush()
                            sock.close()
                            return@launch
                        }
                        val saltRes = JSONObject()
                            .put("type", "salt_res")
                            .put("salt", _state.value.saltBase64)
                            .put("roomName", _state.value.roomName)
                            .put("max", _state.value.maxPeople)
                            .put("code", expectedCode)
                        writer.write(saltRes.toString())
                        writer.newLine()
                        writer.flush()
                        firstLine = reader.readLine() ?: run { sock.close(); return@launch }
                    }
                }

                // Encrypted join frame proves caller derived the correct AES-256-GCM key
                val authJson = JSONObject(TwinsCrypto.decrypt(firstLine, key))
                if (authJson.optString("type") != "join") {
                    sock.close()
                    return@launch
                }
                sock.soTimeout = 0 // Connected cleanly; disable read timeout
                failedAttempts.remove(ip)

                val peerName = authJson.optString("name").trim().take(24).ifBlank { "Guest" }
                val peerAvatar = authJson.optString("avatar").trim().take(512)
                val peer = ConnectedPeer(
                    id = UUID.randomUUID().toString(),
                    displayName = peerName,
                    initials = peerName.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                    avatarUrl = peerAvatar,
                    writer = writer,
                    socket = sock
                )
                registeredPeer = peer
                peers.add(peer)
                updateRosterFromPeers(hostName, hostAvatar, key)

                val welcome = JSONObject()
                    .put("type", "welcome")
                    .put("host", hostName)
                    .put("roomName", _state.value.roomName)
                    .put("peerCount", peers.size + 1)
                    .put("max", _state.value.maxPeople)
                    .put("started", _state.value.roomStarted)
                    .put("members", buildMembersJsonArray(hostName, hostAvatar))
                synchronized(peer.writeLock) {
                    sendEncrypted(writer, welcome.toString(), key)
                }
                broadcastMemberRoster(hostName, hostAvatar, key)

                while (true) {
                    val line = reader.readLine() ?: break
                    val plain = TwinsCrypto.decrypt(line, key)
                    handleIncomingJson(plain, isHostSender = false)
                    broadcastRaw(line, exclude = writer)
                }
            } catch (_: Throwable) {
                if (registeredPeer == null) {
                    val prev = failedAttempts[ip]?.first ?: 0
                    failedAttempts[ip] = (prev + 1) to (System.currentTimeMillis() + 30_000L)
                }
            } finally {
                if (registeredPeer != null) {
                    peers.remove(registeredPeer)
                    updateRosterFromPeers(hostName, hostAvatar, key)
                    broadcastMemberRoster(hostName, hostAvatar, key)
                }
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
        roomCode: String,
        avatarUrl: String = ""
    ) {
        leave()
        val cleanIp = hostAddress.trim()
        val cleanCode = roomCode.trim().uppercase()
        if (cleanIp.isBlank() || port !in 1..65535) {
            _state.update { it.copy(error = "Enter a valid host IP & port (e.g. 192.168.1.12:44556)") }
            return
        }
        if (password.length < 4) {
            _state.update { it.copy(error = "Password must be at least 4 characters") }
            return
        }

        _state.update { it.copy(connecting = true, error = "") }
        acceptJob = scope.launch {
            runCatching {
                val sock = Socket()
                sock.connect(InetSocketAddress(cleanIp, port), 5_000)
                sock.soTimeout = 10_000
                clientSocket = sock
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                clientWriter = writer

                // Negotiate public salt from host if caller joined manually without QR
                var resolvedSaltB64 = saltBase64.trim()
                var resolvedCode = cleanCode
                if (resolvedSaltB64.isBlank()) {
                    val saltReq = JSONObject().put("type", "salt_req").put("code", cleanCode)
                    writer.write(saltReq.toString())
                    writer.newLine()
                    writer.flush()
                    val resLine = reader.readLine() ?: error("Host didn't respond")
                    val res = JSONObject(resLine)
                    if (res.optString("type") == "err") {
                        error(res.optString("msg", "Room code mismatch"))
                    }
                    resolvedSaltB64 = res.optString("salt")
                    if (resolvedCode.isBlank()) resolvedCode = res.optString("code")
                }
                require(resolvedSaltB64.isNotBlank()) { "Unable to fetch room handshake salt" }

                val salt = Base64.getDecoder().decode(resolvedSaltB64)
                val key = TwinsCrypto.deriveKey(password, salt)
                roomKey = key

                val cleanName = displayName.trim().take(24).ifBlank { "Guest" }
                val joinFrame = JSONObject()
                    .put("type", "join")
                    .put("name", cleanName)
                    .put("avatar", avatarUrl.trim().take(512))
                sendEncrypted(writer, joinFrame.toString(), key)

                val welcomeLine = reader.readLine() ?: error("Wrong password, room full, or locked out")
                val welcome = JSONObject(TwinsCrypto.decrypt(welcomeLine, key))
                sock.soTimeout = 0

                val initialMembers = parseMembersJsonArray(welcome.optJSONArray("members"))
                val count = maxOf(welcome.optInt("peerCount", 2), initialMembers.size).coerceAtLeast(1)
                _state.value = TwinsRoomState(
                    active = true,
                    connecting = false,
                    isHost = false,
                    transportMode = TwinsTransportMode.LAN,
                    roomCode = resolvedCode,
                    roomName = welcome.optString("roomName", "TWINS Room"),
                    hostAddress = cleanIp,
                    port = port,
                    maxPeople = welcome.optInt("max", 6).coerceIn(2, 12),
                    peerCount = count,
                    peakPeerCount = count,
                    startedAtMs = System.currentTimeMillis(),
                    roomStarted = welcome.optBoolean("started", false),
                    saltBase64 = resolvedSaltB64,
                    members = initialMembers
                )
                onStateEvent?.invoke("Joined $resolvedCode")

                while (true) {
                    val line = reader.readLine() ?: break
                    val plain = TwinsCrypto.decrypt(line, key)
                    handleIncomingJson(plain, isHostSender = true)
                }
            }.onFailure { err ->
                runCatching { clientSocket?.close() }
                clientSocket = null
                clientWriter = null
                roomKey = null
                _state.update {
                    it.copy(
                        active = false,
                        connecting = false,
                        error = err.message?.ifBlank { "Wrong password or unreachable host" }
                            ?: "Wrong password or unreachable host"
                    )
                }
            }
        }
    }

    fun admitJoinRequest(id: String) {
        _state.update { s -> s.copy(pendingRequests = s.pendingRequests.filterNot { it.id == id }) }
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
    fun startWithCountdown(
        seconds: Int = TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS,
        mediaUrl: String = "",
        mediaTitle: String = "",
        targetStartAtMs: Long = System.currentTimeMillis() + seconds.coerceIn(1, 30) * 1_000L
    ) {
        val total = seconds.coerceIn(1, 30)
        val key = roomKey ?: return
        _state.update { it.copy(countdownSeconds = total, countdownTargetMs = targetStartAtMs, isLockedInRoom = true) }
        sendFrame(
            JSONObject()
                .put("type", "countdown")
                .put("sec", total)
                .put("targetMs", targetStartAtMs)
                .put("url", mediaUrl)
                .put("title", mediaTitle)
                .toString(),
            key
        )
        runCountdownLoop(targetStartAtMs, mediaUrl, mediaTitle)
    }

    private fun runCountdownLoop(targetStartAtMs: Long, mediaUrl: String, mediaTitle: String) {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            while (_state.value.active) {
                val rem = TwinsSyncMath.remainingCountdownSeconds(targetStartAtMs, System.currentTimeMillis())
                if (rem <= 0) break
                _state.update { it.copy(countdownSeconds = rem, countdownTargetMs = targetStartAtMs, isLockedInRoom = true) }
                delay(250L)
            }
            if (!_state.value.active) return@launch
            _state.update { it.copy(countdownSeconds = 0, countdownTargetMs = 0L, isLockedInRoom = false, roomStarted = true) }
            val startEvent = TwinsSyncEvent(action = "play", positionMs = 0L, mediaUrl = mediaUrl, mediaTitle = mediaTitle)
            if (_state.value.isHost) {
                sendSync(startEvent)
            }
            onRemoteSync?.invoke(startEvent)
        }
    }

    fun sendSeen(messageId: String, readerName: String, readerAvatar: String) {
        val key = roomKey ?: return
        sendFrame(
            JSONObject()
                .put("type", "seen")
                .put("msgId", messageId)
                .put("name", readerName)
                .put("avatar", readerAvatar)
                .toString(),
            key
        )
    }

    fun kickPeer(peerId: String, ban: Boolean = false) {
        if (!_state.value.isHost) return
        val key = roomKey ?: return
        val target = peers.firstOrNull { it.id == peerId }
        if (target != null) {
            runCatching {
                target.writer.write(TwinsCrypto.encrypt(JSONObject().put("type", "kicked").put("ban", ban).toString(), key) + "\n")
                target.writer.flush()
            }
            runCatching { target.socket.close() }
            peers.remove(target)
        }
        _state.update { s ->
            val rem = s.members.filterNot { it.id == peerId }
            s.copy(
                members = rem,
                peerCount = rem.size.coerceAtLeast(1),
                bannedPeerIds = if (ban) s.bannedPeerIds + peerId else s.bannedPeerIds
            )
        }
    }

    fun sendReady(memberId: String, ready: Boolean) {
        val key = roomKey ?: return
        _state.update { s ->
            s.copy(
                selfReady = ready,
                members = s.members.map { m ->
                    if (m.id == memberId || (s.isHost && m.status == TwinsMemberStatus.HOST)) {
                        m.copy(isReady = ready, status = if (m.status == TwinsMemberStatus.HOST) TwinsMemberStatus.HOST else if (ready) TwinsMemberStatus.READY else TwinsMemberStatus.NOT_READY)
                    } else m
                }
            )
        }
        sendFrame(JSONObject().put("type", "ready").put("id", memberId).put("ready", ready).toString(), key)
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
            .put("avatar", message.senderAvatar)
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
        acceptJob?.cancel()
        countdownJob?.cancel()
        val ss = serverSocket
        serverSocket = null
        runCatching { ss?.close() }
        runCatching { clientSocket?.close() }
        peers.forEach { p ->
            runCatching { p.writer.close() }
            runCatching { p.socket.close() }
        }
        peers.clear()
        clientSocket = null
        clientWriter = null
        roomKey = null
        _state.value = TwinsRoomState() // Auto-burns chat in memory on close
    }

    private fun updateRosterFromPeers(hostName: String, hostAvatar: String, @Suppress("UNUSED_PARAMETER") key: SecretKeySpec) {
        val list = buildList {
            add(
                TwinsMember(
                    id = "host",
                    displayName = hostName,
                    initials = hostName.firstOrNull()?.uppercaseChar()?.toString() ?: "H",
                    avatarUrl = hostAvatar,
                    status = TwinsMemberStatus.HOST
                )
            )
            peers.forEach { peer ->
                add(
                    TwinsMember(
                        id = peer.id,
                        displayName = peer.displayName,
                        initials = peer.initials,
                        avatarUrl = peer.avatarUrl,
                        status = TwinsMemberStatus.READY
                    )
                )
            }
        }
        val count = list.size
        _state.update { it.copy(members = list, peerCount = count, peakPeerCount = maxOf(it.peakPeerCount, count)) }
    }

    private fun buildMembersJsonArray(hostName: String, hostAvatar: String): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject()
                .put("id", "host")
                .put("name", hostName)
                .put("initials", hostName.firstOrNull()?.uppercaseChar()?.toString() ?: "H")
                .put("avatar", hostAvatar)
                .put("status", "HOST")
        )
        peers.forEach { peer ->
            arr.put(
                JSONObject()
                    .put("id", peer.id)
                    .put("name", peer.displayName)
                    .put("initials", peer.initials)
                    .put("avatar", peer.avatarUrl)
                    .put("status", "READY")
            )
        }
        return arr
    }

    private fun parseMembersJsonArray(arr: JSONArray?): List<TwinsMember> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val st = when (m.optString("status")) {
                    "HOST" -> TwinsMemberStatus.HOST
                    "JOINING" -> TwinsMemberStatus.JOINING
                    else -> TwinsMemberStatus.READY
                }
                add(
                    TwinsMember(
                        id = m.optString("id"),
                        displayName = m.optString("name", "Guest"),
                        initials = m.optString("initials", "G"),
                        avatarUrl = m.optString("avatar"),
                        status = st
                    )
                )
            }
        }.sortedByDescending { it.status == TwinsMemberStatus.HOST }
    }

    private fun broadcastMemberRoster(hostName: String, hostAvatar: String, key: SecretKeySpec) {
        val payload = JSONObject().put("type", "members").put("list", buildMembersJsonArray(hostName, hostAvatar)).toString()
        sendFrame(payload, key)
    }

    private fun handleIncomingJson(plain: String, isHostSender: Boolean) {
        val obj = JSONObject(plain)
        when (obj.optString("type")) {
            "members" -> {
                val list = parseMembersJsonArray(obj.optJSONArray("list"))
                if (list.isNotEmpty()) {
                    _state.update {
                        it.copy(members = list, peerCount = list.size, peakPeerCount = maxOf(it.peakPeerCount, list.size))
                    }
                }
            }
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
                    senderAvatar = obj.optString("avatar"),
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
                val sec = obj.optInt("sec", TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS).coerceIn(1, 30)
                val targetMs = obj.optLong("targetMs", System.currentTimeMillis() + sec * 1_000L)
                runCountdownLoop(targetMs, obj.optString("url"), obj.optString("title"))
            }
            "ready" -> {
                val id = obj.optString("id")
                val rdy = obj.optBoolean("ready", true)
                _state.update { s ->
                    s.copy(members = s.members.map { m ->
                        if (m.id == id) m.copy(isReady = rdy, status = if (m.status == TwinsMemberStatus.HOST) TwinsMemberStatus.HOST else if (rdy) TwinsMemberStatus.READY else TwinsMemberStatus.NOT_READY) else m
                    })
                }
            }
            "seen" -> {
                val msgId = obj.optString("msgId")
                val name = obj.optString("name")
                val av = obj.optString("avatar")
                if (msgId.isNotBlank() && name.isNotBlank()) {
                    _state.update { s ->
                        s.copy(messages = s.messages.map { msg ->
                            if (msg.id == msgId && name !in msg.seenByNames) {
                                msg.copy(
                                    seenByNames = (msg.seenByNames + name).takeLast(5),
                                    seenByAvatars = (msg.seenByAvatars + av).takeLast(5)
                                )
                            } else msg
                        })
                    }
                }
            }
            "kicked" -> {
                leave()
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
                    synchronized(clientWriteLock) {
                        runCatching {
                            w.write(enc)
                            w.newLine()
                            w.flush()
                        }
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
        peers.forEach { p ->
            if (p.writer !== exclude) {
                synchronized(p.writeLock) {
                    runCatching {
                        p.writer.write(encryptedLine)
                        p.writer.newLine()
                        p.writer.flush()
                    }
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
