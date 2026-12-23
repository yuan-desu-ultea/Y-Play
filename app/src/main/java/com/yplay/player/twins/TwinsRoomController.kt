package com.yplay.player.twins

import android.content.Context
import com.yplay.player.BuildConfig
import com.yplay.player.extract.YouTubeFeedRepository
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
import java.util.Base64
import java.util.UUID

/**
 * Single state owner for **TWINS — by Y Play**.
 * Unifies Wi-Fi LAN (`TwinsLanEngine`), Online E2EE (`TwinsSupabaseTransport`),
 * Auth/OTP/Friends (`TwinsAuthStore`), on-device Session History (`TwinsSessionHistoryStore`),
 * QR invites, live YouTube chat suggestions, and Media3 sync events.
 */
class TwinsRoomController(
    context: Context,
    private val regionProvider: () -> String = { "IN" },
    private val languageProvider: () -> String = { "en" }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val lanEngine = TwinsLanEngine()
    val authStore = TwinsAuthStore(context.applicationContext)
    val historyStore = TwinsSessionHistoryStore(context.applicationContext)

    val supabaseConfig = TwinsSupabaseConfig(
        projectUrl = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY
    )

    private val _roomState = MutableStateFlow(TwinsRoomState())
    val roomState: StateFlow<TwinsRoomState> = _roomState.asStateFlow()

    private val _authSession = MutableStateFlow(authStore.loadSession())
    val authSession: StateFlow<TwinsAuthSession> = _authSession.asStateFlow()

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authError = MutableStateFlow("")
    val authError: StateFlow<String> = _authError.asStateFlow()

    private val _pendingOtpEmail = MutableStateFlow("")
    val pendingOtpEmail: StateFlow<String> = _pendingOtpEmail.asStateFlow()

    private val _friends = MutableStateFlow<List<TwinsFriend>>(emptyList())
    val friends: StateFlow<List<TwinsFriend>> = _friends.asStateFlow()

    private val _friendStatusMessage = MutableStateFlow("")
    val friendStatusMessage: StateFlow<String> = _friendStatusMessage.asStateFlow()

    private val _friendStatusIsError = MutableStateFlow(false)
    val friendStatusIsError: StateFlow<Boolean> = _friendStatusIsError.asStateFlow()

    private val _friendBusy = MutableStateFlow(false)
    val friendBusy: StateFlow<Boolean> = _friendBusy.asStateFlow()

    private val _sessions = MutableStateFlow(historyStore.loadAll())
    val sessions: StateFlow<List<TwinsSessionRecord>> = _sessions.asStateFlow()

    private val _screenStep = MutableStateFlow(TwinsScreenStep.MENU)
    val screenStep: StateFlow<TwinsScreenStep> = _screenStep.asStateFlow()

    private val _pendingQrInvite = MutableStateFlow<TwinsQrInvite?>(null)
    val pendingQrInvite: StateFlow<TwinsQrInvite?> = _pendingQrInvite.asStateFlow()

    private val _chatSuggestions = MutableStateFlow<List<TwinsLinkPreview>>(emptyList())
    val chatSuggestions: StateFlow<List<TwinsLinkPreview>> = _chatSuggestions.asStateFlow()

    private val _chatDrawerOpen = MutableStateFlow(false)
    val chatDrawerOpen: StateFlow<Boolean> = _chatDrawerOpen.asStateFlow()

    fun setChatDrawerOpen(open: Boolean) {
        _chatDrawerOpen.value = open
    }

    @Volatile private var onlineTransport: TwinsSupabaseTransport? = null
    @Volatile private var onlineCountdownJob: Job? = null
    @Volatile private var searchJob: Job? = null
    @Volatile private var onRemoteSyncCallback: ((TwinsSyncEvent) -> Unit)? = null
    @Volatile private var onToastCallback: ((String) -> Unit)? = null
    @Volatile private var suppressSyncEchoUntilMs: Long = 0L

    private val rejectedSuggestionUrls = mutableSetOf<String>()

    init {
        scope.launch {
            lanEngine.state.collect { lan ->
                if (onlineTransport == null) {
                    _roomState.value = lan
                }
            }
        }
        lanEngine.setSyncListener { ev ->
            suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
            onRemoteSyncCallback?.invoke(ev)
        }
        lanEngine.setStatusListener { msg -> onToastCallback?.invoke(msg) }
    }

    fun bindCallbacks(
        onRemoteSync: (TwinsSyncEvent) -> Unit,
        onToast: (String) -> Unit
    ) {
        onRemoteSyncCallback = onRemoteSync
        onToastCallback = onToast
    }

    fun navigateTo(step: TwinsScreenStep) {
        _authError.value = ""
        _screenStep.value = step
        if (step == TwinsScreenStep.HISTORY) _sessions.value = historyStore.loadAll()
        if (step == TwinsScreenStep.FRIENDS || step == TwinsScreenStep.INVITE) refreshFriends()
    }

    fun clearError() {
        _authError.value = ""
        _roomState.update { it.copy(error = "") }
    }

    /** Routes decoded `yplay://twins?...` QR payload directly into the Join screen. */
    fun applyQrJoinPayload(rawQr: String): Boolean {
        val invite = TwinsRoomState.parseQrPayload(rawQr) ?: return false
        _pendingQrInvite.value = invite
        _screenStep.value = TwinsScreenStep.JOIN
        onToastCallback?.invoke("Scanned room ${invite.code}")
        return true
    }

    fun consumePendingQrInvite() {
        _pendingQrInvite.value = null
    }

    fun hostRoom(
        mode: TwinsTransportMode,
        roomName: String,
        password: String,
        maxPeople: Int,
        displayName: String,
        avatarUrl: String,
        presetCode: String,
        autoBurnChat: Boolean,
        hostControlsOnly: Boolean
    ) {
        clearError()
        if (password.length < 4) {
            _roomState.update { it.copy(error = "Password must be at least 4 characters") }
            return
        }
        if (mode == TwinsTransportMode.ONLINE_E2EE) {
            val session = _authSession.value
            if (!supabaseConfig.isConfigured) {
                _roomState.update { it.copy(error = "Online E2EE relay is not configured") }
                return
            }
            if (!session.isSignedIn) {
                _authError.value = "Sign in to host an Online E2EE room"
                _screenStep.value = TwinsScreenStep.AUTH
                return
            }
            leaveRoom()
            _roomState.update { it.copy(connecting = true, error = "") }
            scope.launch {
                val activeSession = authStore.refreshSessionIfNeeded(supabaseConfig)
                _authSession.value = activeSession
                if (!activeSession.isSignedIn) {
                    _roomState.update { it.copy(connecting = false) }
                    _authError.value = "Session expired — please sign in again"
                    _screenStep.value = TwinsScreenStep.AUTH
                    return@launch
                }
                val code = presetCode.trim().uppercase().take(6).takeIf { it.length >= 4 } ?: TwinsCrypto.generateRoomCode()
                val salt = TwinsCrypto.generateSaltBytes()
                val saltB64 = Base64.getEncoder().encodeToString(salt)
                val key = TwinsCrypto.deriveKey(password, salt)
                val cfg = supabaseConfig.copy(accessJwt = activeSession.accessToken)
                val created = TwinsSupabaseTransport.createOnlineRoom(cfg, code, saltB64, maxPeople, activeSession.accessToken)
                if (created.isFailure) {
                    _roomState.update { it.copy(connecting = false, error = created.exceptionOrNull()?.message ?: "Failed to create room") }
                    return@launch
                }
                val cleanHost = displayName.trim().take(24).ifBlank { activeSession.displayName }
                val hostMember = TwinsMember(
                    id = activeSession.userId,
                    displayName = cleanHost,
                    initials = cleanHost.firstOrNull()?.uppercaseChar()?.toString() ?: "H",
                    avatarUrl = avatarUrl.ifBlank { activeSession.avatarUrl },
                    status = TwinsMemberStatus.HOST
                )
                val transport = createOnlineTransport(cfg, code, key, isHost = true)
                onlineTransport = transport
                _roomState.value = TwinsRoomState(
                    active = true,
                    connecting = false,
                    isHost = true,
                    transportMode = TwinsTransportMode.ONLINE_E2EE,
                    roomCode = code,
                    roomName = roomName.trim().ifBlank { "TWINS Room" },
                    maxPeople = maxPeople.coerceIn(2, 12),
                    peerCount = 1,
                    peakPeerCount = 1,
                    startedAtMs = System.currentTimeMillis(),
                    autoBurnChat = autoBurnChat,
                    hostControlsOnly = hostControlsOnly,
                    saltBase64 = saltB64,
                    members = listOf(hostMember)
                )
                transport.sendPresence(hostMember)
                transport.startPolling()
                _screenStep.value = TwinsScreenStep.LOBBY
                onToastCallback?.invoke("Online E2EE room $code ready")
            }
        } else {
            leaveRoom()
            lanEngine.hostRoom(
                roomName = roomName,
                password = password,
                maxPeople = maxPeople,
                displayName = displayName,
                avatarUrl = avatarUrl,
                presetCode = presetCode,
                autoBurnChat = autoBurnChat,
                hostControlsOnly = hostControlsOnly
            )
            _screenStep.value = TwinsScreenStep.LOBBY
        }
    }

    fun joinRoom(
        mode: TwinsTransportMode,
        roomCode: String,
        hostIp: String,
        hostPort: Int,
        saltBase64: String,
        password: String,
        displayName: String,
        avatarUrl: String
    ) {
        clearError()
        val cleanCode = roomCode.trim().uppercase()
        if (password.length < 4) {
            _roomState.update { it.copy(error = "Password must be at least 4 characters") }
            return
        }
        if (mode == TwinsTransportMode.ONLINE_E2EE) {
            val session = _authSession.value
            if (!session.isSignedIn) {
                _authError.value = "Sign in to join an Online E2EE room"
                _screenStep.value = TwinsScreenStep.AUTH
                return
            }
            if (cleanCode.length < 4) {
                _roomState.update { it.copy(error = "Enter the 6-character room code") }
                return
            }
            leaveRoom()
            _roomState.update { it.copy(connecting = true, error = "") }
            scope.launch {
                val activeSession = authStore.refreshSessionIfNeeded(supabaseConfig)
                _authSession.value = activeSession
                if (!activeSession.isSignedIn) {
                    _roomState.update { it.copy(connecting = false) }
                    _authError.value = "Session expired — please sign in again"
                    _screenStep.value = TwinsScreenStep.AUTH
                    return@launch
                }
                val cfg = supabaseConfig.copy(accessJwt = activeSession.accessToken)
                val lookup = TwinsSupabaseTransport.lookupOnlineRoom(cfg, cleanCode, activeSession.accessToken)
                if (lookup.isFailure) {
                    _roomState.update { it.copy(connecting = false, error = lookup.exceptionOrNull()?.message ?: "Room not found") }
                    return@launch
                }
                val meta = lookup.getOrThrow()
                val salt = Base64.getDecoder().decode(meta.saltBase64)
                val key = TwinsCrypto.deriveKey(password, salt)
                val cleanName = displayName.trim().take(24).ifBlank { activeSession.displayName }
                val me = TwinsMember(
                    id = activeSession.userId,
                    displayName = cleanName,
                    initials = cleanName.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                    avatarUrl = avatarUrl.ifBlank { activeSession.avatarUrl },
                    status = TwinsMemberStatus.READY
                )
                val transport = createOnlineTransport(cfg, cleanCode, key, isHost = false)
                onlineTransport = transport
                _roomState.value = TwinsRoomState(
                    active = true,
                    connecting = false,
                    isHost = false,
                    transportMode = TwinsTransportMode.ONLINE_E2EE,
                    roomCode = cleanCode,
                    roomName = "TWINS · $cleanCode",
                    maxPeople = meta.maxPeople,
                    peerCount = 1,
                    peakPeerCount = 1,
                    startedAtMs = System.currentTimeMillis(),
                    saltBase64 = meta.saltBase64,
                    members = listOf(me)
                )
                transport.sendPresence(me)
                transport.startPolling()
                _screenStep.value = TwinsScreenStep.LOBBY
                onToastCallback?.invoke("Joined online room $cleanCode")
            }
        } else {
            leaveRoom()
            lanEngine.joinRoom(
                hostAddress = hostIp,
                port = hostPort,
                saltBase64 = saltBase64,
                password = password,
                displayName = displayName,
                roomCode = cleanCode,
                avatarUrl = avatarUrl
            )
            _screenStep.value = TwinsScreenStep.LOBBY
        }
    }

    private fun createOnlineTransport(
        cfg: TwinsSupabaseConfig,
        code: String,
        key: javax.crypto.spec.SecretKeySpec,
        isHost: Boolean
    ): TwinsSupabaseTransport = TwinsSupabaseTransport(
        config = cfg,
        roomCode = code,
        roomKey = key,
        deleteRoomOnLeave = isHost,
        onChat = { msg -> _roomState.update { it.copy(messages = (it.messages + msg).takeLast(120)) } },
        onSync = { ev ->
            suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
            onRemoteSyncCallback?.invoke(ev)
        },
        onQueueAdd = { lp ->
            _roomState.update { s -> if (s.queue.any { it.url == lp.url }) s else s.copy(queue = s.queue + lp) }
        },
        onQueueRemove = { url ->
            _roomState.update { s -> s.copy(queue = s.queue.filterNot { it.url == url }) }
        },
        onCountdown = { sec, url, title -> runOnlineCountdown(sec, url, title) },
        onMemberSeen = { member ->
            _roomState.update { s ->
                val cleanId = member.id.ifBlank { "name_${member.displayName.lowercase()}" }
                val normalized = member.copy(id = cleanId)
                val merged = (s.members.filterNot { it.id == cleanId } + normalized)
                    .sortedByDescending { it.status == TwinsMemberStatus.HOST }
                s.copy(
                    members = merged,
                    peerCount = merged.size,
                    peakPeerCount = maxOf(s.peakPeerCount, merged.size)
                )
            }
        },
        onMemberLeft = { leavingId ->
            _roomState.update { s ->
                val remaining = s.members.filterNot { it.id == leavingId }
                if (remaining.isEmpty()) s
                else s.copy(members = remaining, peerCount = remaining.size)
            }
        },
        onAuthExpired = {
            val refreshed = authStore.refreshSessionIfNeeded(supabaseConfig)
            _authSession.value = refreshed
            refreshed.accessToken.takeIf { refreshed.isSignedIn }
        },
        onWrongPasswordDetected = {
            _roomState.update {
                val msg = if (isHost) {
                    "Received an unreadable frame — verify your guest has the exact room password."
                } else {
                    "Wrong room password — could not decrypt other users. Leave and rejoin with the host's exact password."
                }
                it.copy(error = msg)
            }
        },
        onError = { msg -> _roomState.update { it.copy(error = msg) } }
    )

    fun sendChat(
        text: String,
        linkPreview: TwinsLinkPreview?,
        senderName: String,
        senderAvatar: String
    ) {
        val cleanName = senderName.trim().take(24).ifBlank { _authSession.value.displayName.ifBlank { "You" } }
        val msg = TwinsChatMessage(
            id = UUID.randomUUID().toString(),
            senderName = cleanName,
            senderInitials = cleanName.firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
            senderAvatar = senderAvatar.ifBlank { _authSession.value.avatarUrl },
            isHost = _roomState.value.isHost,
            isSelf = true,
            text = text,
            linkPreview = linkPreview
        )
        val online = onlineTransport
        if (online != null) {
            _roomState.update { it.copy(messages = (it.messages + msg).takeLast(120)) }
            online.sendChat(msg)
        } else {
            lanEngine.sendChat(msg)
        }
    }

    fun sendLocalSync(action: String, positionMs: Long, mediaUrl: String = "", mediaTitle: String = "") {
        if (!_roomState.value.active) return
        if (System.currentTimeMillis() < suppressSyncEchoUntilMs) return
        val ev = TwinsSyncEvent(action = action, positionMs = positionMs, mediaUrl = mediaUrl, mediaTitle = mediaTitle)
        val online = onlineTransport
        if (online != null) online.sendSync(ev) else lanEngine.sendSync(ev)
    }

    fun enqueueVideo(preview: TwinsLinkPreview) {
        val online = onlineTransport
        if (online != null) {
            _roomState.update { s -> if (s.queue.any { it.url == preview.url }) s else s.copy(queue = s.queue + preview) }
            online.sendQueueAdd(preview)
        } else {
            lanEngine.enqueueVideo(preview)
        }
        onToastCallback?.invoke("Added to room queue")
    }

    fun removeFromQueue(url: String) {
        val online = onlineTransport
        if (online != null) {
            _roomState.update { s -> s.copy(queue = s.queue.filterNot { it.url == url }) }
            online.sendQueueRemove(url)
        } else {
            lanEngine.removeFromQueue(url)
        }
    }

    fun startWithCountdown(seconds: Int = 10, mediaUrl: String = "", mediaTitle: String = "") {
        val online = onlineTransport
        if (online != null) {
            online.sendCountdown(seconds, mediaUrl, mediaTitle)
            runOnlineCountdown(seconds, mediaUrl, mediaTitle)
        } else {
            lanEngine.startWithCountdown(seconds, mediaUrl, mediaTitle)
        }
    }

    private fun runOnlineCountdown(seconds: Int, mediaUrl: String, mediaTitle: String) {
        onlineCountdownJob?.cancel()
        onlineCountdownJob = scope.launch {
            for (sec in seconds.coerceIn(1, 30) downTo 1) {
                if (!_roomState.value.active) return@launch
                _roomState.update { it.copy(countdownSeconds = sec, isLockedInRoom = true) }
                delay(1000L)
            }
            if (!_roomState.value.active) return@launch
            _roomState.update { it.copy(countdownSeconds = 0, isLockedInRoom = false, roomStarted = true) }
            onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "play", positionMs = 0L, mediaUrl = mediaUrl, mediaTitle = mediaTitle))
        }
    }

    fun leaveRoom() {
        val snapshot = _roomState.value
        if (snapshot.active && snapshot.roomCode.isNotBlank()) {
            val durSec = if (snapshot.startedAtMs > 0L) ((System.currentTimeMillis() - snapshot.startedAtMs) / 1000L).coerceAtLeast(1L) else 0L
            historyStore.record(
                TwinsSessionRecord(
                    id = "${snapshot.roomCode}_${snapshot.startedAtMs}",
                    roomName = snapshot.roomName.ifBlank { "TWINS Room" },
                    roomCode = snapshot.roomCode,
                    mode = snapshot.transportMode.label,
                    peerCount = maxOf(snapshot.peakPeerCount, snapshot.peerCount),
                    durationSec = durSec
                )
            )
            _sessions.value = historyStore.loadAll()
        }
        onlineCountdownJob?.cancel()
        onlineTransport?.leave()
        onlineTransport = null
        lanEngine.leave()
        _chatDrawerOpen.value = false
        _roomState.value = TwinsRoomState()
    }

    fun updateChatSearch(query: String, fallbackSeed: List<TwinsLinkPreview>) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _chatSuggestions.value = fallbackSeed.filter { it.url !in rejectedSuggestionUrls }.take(3)
            return
        }
        searchJob = scope.launch {
            delay(320L)
            val found = runCatching {
                YouTubeFeedRepository.searchVideos(trimmed, regionProvider(), languageProvider(), limit = 6)
                    .filter { it.url !in rejectedSuggestionUrls }
                    .map {
                        TwinsLinkPreview(
                            url = it.url,
                            title = it.title,
                            source = it.channel.ifBlank { "YouTube" },
                            durationSec = it.durationSec,
                            thumbUrl = it.thumbUrl
                        )
                    }
            }.getOrDefault(emptyList())
            _chatSuggestions.value = if (found.isNotEmpty()) found else fallbackSeed.filter { it.url !in rejectedSuggestionUrls }.take(3)
        }
    }

    fun rejectSuggestion(url: String) {
        rejectedSuggestionUrls.add(url)
        _chatSuggestions.update { list -> list.filterNot { it.url == url } }
    }

    // ---- Auth, OTP & Friends ----

    fun signIn(email: String, password: String) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.signInWithPassword(supabaseConfig, email, password)
            _authLoading.value = false
            res.onSuccess { sess ->
                _authSession.value = sess
                _screenStep.value = TwinsScreenStep.PROFILE
                refreshFriends()
            }.onFailure { err -> _authError.value = err.message ?: "Sign in failed" }
        }
    }

    fun signUp(email: String, password: String, displayName: String) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.signUpWithEmailOtp(supabaseConfig, email, password, displayName)
            _authLoading.value = false
            res.onSuccess { needsOtp ->
                if (needsOtp) {
                    _pendingOtpEmail.value = email.trim().lowercase()
                    _screenStep.value = TwinsScreenStep.OTP
                } else {
                    _authSession.value = authStore.loadSession()
                    _screenStep.value = TwinsScreenStep.PROFILE
                    refreshFriends()
                }
            }.onFailure { err -> _authError.value = err.message ?: "Sign up failed" }
        }
    }

    fun verifyOtp(otpCode: String, displayName: String) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.verifyEmailOtp(supabaseConfig, _pendingOtpEmail.value, otpCode, displayName)
            _authLoading.value = false
            res.onSuccess { sess ->
                _authSession.value = sess
                _screenStep.value = TwinsScreenStep.PROFILE
                refreshFriends()
            }.onFailure { err -> _authError.value = err.message ?: "Invalid OTP code" }
        }
    }

    fun resendOtp() {
        val email = _pendingOtpEmail.value
        if (email.isBlank()) return
        scope.launch {
            authStore.resendSignupOtp(supabaseConfig, email)
                .onSuccess { onToastCallback?.invoke("Verification code resent") }
                .onFailure { _authError.value = it.message ?: "Could not resend OTP" }
        }
    }

    fun sendPasswordReset(email: String) {
        scope.launch {
            authStore.sendPasswordReset(supabaseConfig, email)
                .onSuccess { onToastCallback?.invoke("Password reset email sent") }
                .onFailure { _authError.value = it.message ?: "Reset failed" }
        }
    }

    fun signOut() {
        authStore.signOut()
        _authSession.value = TwinsAuthSession()
        _friends.value = emptyList()
        _screenStep.value = TwinsScreenStep.MENU
        onToastCallback?.invoke("Signed out of TWINS")
    }

    fun refreshFriends() {
        if (!_authSession.value.isSignedIn || !supabaseConfig.isConfigured) return
        scope.launch {
            val active = authStore.refreshSessionIfNeeded(supabaseConfig)
            _authSession.value = active
            authStore.fetchFriends(supabaseConfig).onSuccess { _friends.value = it }
        }
    }

    fun sendFriendRequestByCode(code: String) {
        if (!_authSession.value.isSignedIn || !supabaseConfig.isConfigured) return
        _friendBusy.value = true
        _friendStatusMessage.value = ""
        _friendStatusIsError.value = false
        scope.launch {
            val res = authStore.sendFriendRequestByCode(supabaseConfig, code)
            _friendBusy.value = false
            res.onSuccess { msg ->
                _friendStatusMessage.value = msg
                _friendStatusIsError.value = false
                onToastCallback?.invoke(msg)
                refreshFriends()
            }.onFailure { err ->
                _friendStatusMessage.value = err.message ?: "Could not send request"
                _friendStatusIsError.value = true
            }
        }
    }

    fun acceptFriend(friend: TwinsFriend) {
        val uid = friend.visibleUserIdOrNull()
        scope.launch {
            val target = uid ?: friend.internalUidForBackend()
            authStore.acceptFriend(supabaseConfig, target).onSuccess { refreshFriends() }
        }
    }

    fun rejectOrRemoveFriend(friend: TwinsFriend) {
        scope.launch {
            authStore.removeOrRejectFriend(supabaseConfig, friend.internalUidForBackend()).onSuccess { refreshFriends() }
        }
    }

    fun deleteSession(id: String) {
        historyStore.deleteById(id)
        _sessions.value = historyStore.loadAll()
    }

    fun clearAllSessions() {
        historyStore.clearAll()
        _sessions.value = emptyList()
    }
}
