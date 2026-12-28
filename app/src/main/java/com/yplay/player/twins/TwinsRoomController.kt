package com.yplay.player.twins

import android.content.Context
import android.os.SystemClock
import android.provider.MediaStore
import com.yplay.player.BuildConfig
import com.yplay.player.extract.YouTubeFeedRepository
import com.yplay.player.extractor.SharedHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class TwinsLivePlayerState(
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val canFineTuneRate: Boolean = true,
    val currentUrl: String = ""
)

/**
 * Single state owner for **TWINS — by YPLAY**.
 * Unifies Wi-Fi LAN (`TwinsLanEngine`) and host-authoritative Online sync
 * (`TwinsSyncEngine` + `TwinsRealtimeSocket` + `TwinsHostSyncRpcClient`),
 * Auth/OTP/Friends (`TwinsAuthStore`), on-device Session History (`TwinsSessionHistoryStore`),
 * QR invites, live YouTube chat suggestions, and Media3 sync events.
 */
class TwinsRoomController(
    context: Context,
    private val regionProvider: () -> String = { "IN" },
    private val languageProvider: () -> String = { "en" },
    private val liveNotifEnabledProvider: () -> Boolean = { true }
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dataRepo = runCatching { com.yplay.player.data.YPlayDataRepository.get(appContext) }.getOrNull()

    val lanEngine = TwinsLanEngine()
    val authStore = TwinsAuthStore(appContext)
    val historyStore = TwinsSessionHistoryStore(appContext)

    val supabaseConfig = TwinsSupabaseConfig(
        projectUrl = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY
    )
    private val rpcClient = TwinsHostSyncRpcClient(supabaseConfig)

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
    @Volatile private var pendingOtpType: String = "signup"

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

    private val _suggestionsCollapsed = MutableStateFlow(false)
    val suggestionsCollapsed: StateFlow<Boolean> = _suggestionsCollapsed.asStateFlow()

    private val _notifications = MutableStateFlow<List<TwinsNotificationItem>>(emptyList())
    val notifications: StateFlow<List<TwinsNotificationItem>> = _notifications.asStateFlow()

    fun setSuggestionsCollapsed(collapsed: Boolean) {
        _suggestionsCollapsed.value = collapsed
    }

    fun setChatDrawerOpen(open: Boolean) {
        _chatDrawerOpen.value = open
        if (open) markVisibleMessagesSeen()
    }

    @Volatile private var syncEngine: TwinsSyncEngine? = null
    @Volatile private var realtimeSocket: TwinsRealtimeSocket? = null
    @Volatile private var syncTickJob: Job? = null
    @Volatile private var onlineRoomId: String = ""
    @Volatile private var onlineAccessJwt: String = ""
    @Volatile private var lastSentBuffering: Boolean = false
    @Volatile private var playerStateProvider: () -> TwinsLivePlayerState = { TwinsLivePlayerState() }
    @Volatile private var searchJob: Job? = null
    @Volatile private var onRemoteSyncCallback: ((TwinsSyncEvent) -> Unit)? = null
    @Volatile private var onToastCallback: ((String) -> Unit)? = null
    @Volatile private var suppressSyncEchoUntilMs: Long = 0L

    private val rejectedSuggestionUrls = mutableSetOf<String>()

    private val isOnlineV3Active: Boolean get() = onlineRoomId.isNotBlank()

    init {
        rejectedSuggestionUrls.addAll(dataRepo?.loadDismissedSuggestions().orEmpty())
        TwinsWatchPartyService.actionListener = { action ->
            when (action) {
                TwinsWatchPartyService.QuickAction.TOGGLE_READY -> toggleSelfReady()
                TwinsWatchPartyService.QuickAction.TOGGLE_PAUSE -> {
                    val ps = playerStateProvider()
                    if (isOnlineV3Active && _roomState.value.isHost) {
                        sendLocalSync("pause", ps.positionMs, ps.currentUrl)
                    }
                    onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "pause", positionMs = ps.positionMs))
                }
                TwinsWatchPartyService.QuickAction.LEAVE -> requestLeaveRoom()
            }
        }
        scope.launch {
            lanEngine.state.collect { lan ->
                if (!isOnlineV3Active && onlineRoomId.isBlank()) {
                    _roomState.value = lan
                    syncLiveNotification(lan)
                }
            }
        }
        lanEngine.setSyncListener { ev ->
            suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
            onRemoteSyncCallback?.invoke(ev)
        }
        lanEngine.setStatusListener { msg -> onToastCallback?.invoke(msg) }
    }

    private fun syncLiveNotification(state: TwinsRoomState) {
        if (!state.active || !liveNotifEnabledProvider()) {
            TwinsWatchPartyService.stop(appContext)
            return
        }
        val status = when {
            state.countdownSeconds > 0 -> "Starting in ${state.countdownSeconds}s"
            state.queue.isNotEmpty() -> "${state.peerCount} live · ${state.queue.size} queued"
            else -> "${state.peerCount} live"
        }
        TwinsWatchPartyService.update(
            context = appContext,
            roomName = state.roomName.ifBlank { "TWINS" },
            statusText = status,
            isReady = state.selfReady,
            force = state.countdownSeconds > 0
        )
    }

    fun bindCallbacks(
        onRemoteSync: (TwinsSyncEvent) -> Unit,
        onToast: (String) -> Unit
    ) {
        onRemoteSyncCallback = onRemoteSync
        onToastCallback = onToast
    }

    fun bindPlayerStateProvider(provider: () -> TwinsLivePlayerState) {
        playerStateProvider = provider
    }

    fun navigateTo(step: TwinsScreenStep) {
        _authError.value = ""
        _screenStep.value = step
        if (step == TwinsScreenStep.HISTORY) _sessions.value = historyStore.loadAll()
        if (step == TwinsScreenStep.FRIENDS || step == TwinsScreenStep.INVITE) refreshFriends()
        if (step == TwinsScreenStep.NOTIFICATIONS) refreshNotifications()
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
                _roomState.update { it.copy(error = "Online sync backend is not configured") }
                return
            }
            if (!session.isSignedIn) {
                _authError.value = "Sign in to host an Online room"
                _screenStep.value = TwinsScreenStep.AUTH
                return
            }
            val pendingReq = PendingHostRoomRequest(
                mode = mode,
                roomName = roomName,
                password = password,
                maxPeople = maxPeople,
                displayName = displayName,
                avatarUrl = avatarUrl,
                presetCode = presetCode,
                autoBurnChat = autoBurnChat,
                hostControlsOnly = hostControlsOnly
            )
            if (isOnlineV3Active && _roomState.value.isHost) {
                _roomState.update { it.copy(pendingRoomConflict = pendingReq) }
                return
            }
            if (!isOnlineV3Active && _roomState.value.active) {
                leaveRoom()
            }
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
                val created = rpcClient.createRoom(code, roomName, password, maxPeople, activeSession.accessToken)
                if (created.isFailure) {
                    val err = created.exceptionOrNull()
                    if (err is TwinsRoomConflictException) {
                        _roomState.update { it.copy(connecting = false, pendingRoomConflict = pendingReq) }
                    } else {
                        _roomState.update { it.copy(connecting = false, error = err?.message ?: "Failed to create room") }
                    }
                    return@launch
                }
                val res = created.getOrThrow()
                val cleanHost = displayName.trim().take(24).ifBlank { activeSession.displayName }
                val hostMember = TwinsMember(
                    id = activeSession.userId,
                    displayName = cleanHost,
                    initials = cleanHost.firstOrNull()?.uppercaseChar()?.toString() ?: "H",
                    username = activeSession.username,
                    avatarUrl = avatarUrl.ifBlank { activeSession.avatarUrl },
                    status = TwinsMemberStatus.HOST,
                    isReady = true,
                    tierLevel = activeSession.tierLevel
                )
                connectV3Room(
                    roomId = res.roomId,
                    roomCode = res.roomCode,
                    roomName = roomName.trim().ifBlank { "TWINS Room" },
                    maxPeople = maxPeople.coerceIn(2, 12),
                    hostId = res.hostId,
                    hostEpoch = res.hostEpoch,
                    initialSeq = res.seq,
                    queueVersion = 0L,
                    selfSession = activeSession,
                    selfMember = hostMember,
                    hostPasswordLocal = password,
                    autoBurnChat = autoBurnChat,
                    hostControlsOnly = hostControlsOnly
                )
                _screenStep.value = TwinsScreenStep.LOBBY
                onToastCallback?.invoke("Online room ${res.roomCode} ready")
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

    fun dismissRoomConflict() {
        _roomState.update { it.copy(pendingRoomConflict = null) }
    }

    fun confirmLeaveAndCreateRoom() {
        val pending = _roomState.value.pendingRoomConflict ?: return
        _roomState.update { it.copy(pendingRoomConflict = null, connecting = true) }
        val roomIdToEnd = onlineRoomId
        val jwt = onlineAccessJwt
        scope.launch {
            if (roomIdToEnd.isNotBlank() && jwt.isNotBlank()) {
                rpcClient.endRoom(roomIdToEnd, jwt)
            }
            leaveRoom()
            withContext(Dispatchers.Main.immediate) {
                hostRoom(
                    mode = pending.mode,
                    roomName = pending.roomName,
                    password = pending.password,
                    maxPeople = pending.maxPeople,
                    displayName = pending.displayName,
                    avatarUrl = pending.avatarUrl,
                    presetCode = pending.presetCode,
                    autoBurnChat = pending.autoBurnChat,
                    hostControlsOnly = pending.hostControlsOnly
                )
            }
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
                _authError.value = "Sign in to join an Online room"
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
                val joined = rpcClient.joinRoom(cleanCode, password, activeSession.accessToken)
                if (joined.isFailure) {
                    _roomState.update { it.copy(connecting = false, error = joined.exceptionOrNull()?.message ?: "Room not found") }
                    return@launch
                }
                val res = joined.getOrThrow()
                val cleanName = displayName.trim().take(24).ifBlank { activeSession.displayName }
                val me = TwinsMember(
                    id = activeSession.userId,
                    displayName = cleanName,
                    initials = cleanName.firstOrNull()?.uppercaseChar()?.toString() ?: "G",
                    username = activeSession.username,
                    avatarUrl = avatarUrl.ifBlank { activeSession.avatarUrl },
                    status = if (res.hostId == activeSession.userId) TwinsMemberStatus.HOST else TwinsMemberStatus.READY,
                    isReady = true,
                    tierLevel = activeSession.tierLevel
                )
                connectV3Room(
                    roomId = res.roomId,
                    roomCode = res.roomCode,
                    roomName = res.roomName.ifBlank { "TWINS · ${res.roomCode}" },
                    maxPeople = 12,
                    hostId = res.hostId,
                    hostEpoch = res.hostEpoch,
                    initialSeq = res.seq,
                    queueVersion = res.queueVersion,
                    selfSession = activeSession,
                    selfMember = me,
                    hostPasswordLocal = "",
                    autoBurnChat = false,
                    hostControlsOnly = true
                )
                _screenStep.value = TwinsScreenStep.LOBBY
                onToastCallback?.invoke("Joined online room ${res.roomCode}")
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

    private suspend fun refreshOnlineJwt(): String {
        val refreshed = authStore.refreshSessionIfNeeded(supabaseConfig)
        _authSession.value = refreshed
        if (refreshed.isSignedIn) onlineAccessJwt = refreshed.accessToken
        return onlineAccessJwt
    }

    private fun connectV3Room(
        roomId: String,
        roomCode: String,
        roomName: String,
        maxPeople: Int,
        hostId: String,
        hostEpoch: Long,
        initialSeq: Long,
        queueVersion: Long,
        selfSession: TwinsAuthSession,
        selfMember: TwinsMember,
        hostPasswordLocal: String,
        autoBurnChat: Boolean,
        hostControlsOnly: Boolean
    ) {
        onlineRoomId = roomId
        onlineAccessJwt = selfSession.accessToken
        lastSentBuffering = false

        val isHostSelf = selfSession.userId == hostId
        _roomState.value = TwinsRoomState(
            active = true,
            connecting = false,
            isHost = isHostSelf,
            transportMode = TwinsTransportMode.ONLINE_E2EE,
            roomCode = roomCode,
            roomId = roomId,
            hostId = hostId,
            hostEpoch = hostEpoch,
            seq = initialSeq,
            queueVersion = queueVersion,
            roomName = roomName,
            maxPeople = maxPeople,
            peerCount = 1,
            peakPeerCount = 1,
            startedAtMs = System.currentTimeMillis(),
            autoBurnChat = autoBurnChat,
            hostControlsOnly = hostControlsOnly,
            selfReady = true,
            hostPasswordLocal = hostPasswordLocal,
            members = listOf(selfMember),
            statusNote = "Syncing..."
        )
        syncLiveNotification(_roomState.value)

        val engine = TwinsSyncEngine(
            roomId = roomId,
            selfUserId = selfSession.userId,
            clock = object : TwinsClock {
                override fun monotonicNowMs(): Long = SystemClock.elapsedRealtime()
                override suspend fun fetchServerTimeMs(): Long =
                    rpcClient.fetchServerTimeMs(onlineAccessJwt).getOrElse {
                        rpcClient.fetchServerTimeMs(refreshOnlineJwt()).getOrThrow()
                    }
            },
            transport = object : TwinsSyncTransport {
                override fun sendAnchor(anchor: TwinsAnchor) {
                    realtimeSocket?.sendAnchorBroadcast(anchor)
                }

                override suspend fun saveSnapshot(anchor: TwinsAnchor) {
                    val res = rpcClient.updateSnapshot(anchor, onlineAccessJwt)
                    if (res.isFailure) {
                        rpcClient.updateSnapshot(anchor, refreshOnlineJwt())
                    }
                }

                override suspend fun fetchSnapshot(roomId: String): TwinsAnchor? =
                    rpcClient.fetchSnapshot(roomId, onlineAccessJwt).getOrElse {
                        rpcClient.fetchSnapshot(roomId, refreshOnlineJwt()).getOrNull()
                    }
            },
            player = object : TwinsPlayerPort {
                override val positionMs: Long get() = playerStateProvider().positionMs
                override val isPlaying: Boolean get() = playerStateProvider().isPlaying
                override val isBuffering: Boolean get() = playerStateProvider().isBuffering
                override val canFineTuneRate: Boolean get() = playerStateProvider().canFineTuneRate

                override fun play() {
                    suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
                    onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "play", positionMs = playerStateProvider().positionMs))
                }

                override fun pause() {
                    suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
                    onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "pause", positionMs = playerStateProvider().positionMs))
                }

                override fun seekTo(positionMs: Long) {
                    suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
                    onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "seek", positionMs = positionMs))
                }

                override fun setRate(rate: Float) {
                    suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_200L
                    onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "rate", rate = rate))
                }

                override fun loadVideo(anchor: TwinsAnchor) {
                    suppressSyncEchoUntilMs = System.currentTimeMillis() + 1_500L
                    onRemoteSyncCallback?.invoke(
                        TwinsSyncEvent(
                            action = "load",
                            positionMs = anchor.anchorPosMs,
                            mediaUrl = anchor.videoUrl,
                            mediaTitle = anchor.videoTitle,
                            rate = anchor.rate
                        )
                    )
                }

                override fun matchLocalFile(sizeBytes: Long, durationMs: Long, partialHash: String): Boolean =
                    matchLocalVideoByFingerprint(sizeBytes, durationMs, partialHash)
            }
        )
        engine.configureRole(hostUserId = hostId, epoch = hostEpoch, initialSeq = initialSeq)
        syncEngine = engine

        val socket = TwinsRealtimeSocket(
            projectUrl = supabaseConfig.cleanBaseUrl,
            anonKey = supabaseConfig.anonKey,
            accessJwt = selfSession.accessToken,
            roomId = roomId,
            selfUserId = selfSession.userId,
            httpClient = SharedHttpClient.instance.client,
            onAnchorReceived = { anchor ->
                syncScope.launch {
                    if (syncEngine !== engine) return@launch
                    val applied = engine.onIncomingAnchor(anchor)
                    if (applied) {
                        syncUiFromEngine(engine)
                    }
                }
            },
            onChatBroadcast = { obj -> handleV3ChatBroadcast(obj, selfSession.userId) },
            onHostChanged = { newHostId, newEpoch ->
                syncScope.launch {
                    if (syncEngine !== engine) return@launch
                    engine.applyHostHandoff(newHostId, newEpoch)
                    realtimeSocket?.refreshChannelAuth()
                    _roomState.update { st ->
                        val isMeHost = st.active && selfSession.userId == newHostId
                        st.copy(
                            hostId = newHostId,
                            hostEpoch = newEpoch,
                            isHost = isMeHost,
                            seq = 0L,
                            hostSilentPaused = false,
                            members = st.members.map { m ->
                                val nowHost = m.id == newHostId
                                m.copy(status = if (nowHost) TwinsMemberStatus.HOST else if (m.isReady) TwinsMemberStatus.READY else TwinsMemberStatus.NOT_READY)
                            }.sortedByDescending { it.status == TwinsMemberStatus.HOST }
                        )
                    }
                    onToastCallback?.invoke(if (selfSession.userId == newHostId) "You are now the host" else "Host changed")
                }
            },
            onMemberKicked = { targetUserId ->
                if (targetUserId == selfSession.userId) {
                    onToastCallback?.invoke("Removed from room")
                    leaveRoom()
                } else {
                    _roomState.update { st ->
                        val rem = st.members.filterNot { it.id == targetUserId }
                        st.copy(members = rem, peerCount = rem.size.coerceAtLeast(1))
                    }
                }
            },
            onPresenceUpdate = { peers -> handleV3PresenceUpdate(peers) },
            onConnected = {
                syncScope.launch {
                    if (syncEngine !== engine || onlineRoomId != roomId) return@launch
                    engine.beginJoinBuffer()
                    runCatching { engine.syncClock() }
                    runCatching { engine.completeJoinFromSnapshot() }
                    syncUiFromEngine(engine)
                    realtimeSocket?.trackPresence(
                        TwinsPresenceState(
                            userId = selfSession.userId,
                            displayName = selfMember.displayName,
                            ready = _roomState.value.selfReady,
                            buffering = playerStateProvider().isBuffering,
                            avatarUrl = selfMember.avatarUrl
                        )
                    )
                    hydrateV3Room(roomId, selfSession.userId, _roomState.value.hostId)
                    startSyncTickLoop(engine)
                    _roomState.update { it.copy(statusNote = "Synced") }
                }
            },
            onDisconnected = { reason ->
                if (onlineRoomId == roomId) {
                    _roomState.update { it.copy(statusNote = "Reconnecting · $reason") }
                }
            }
        )
        realtimeSocket = socket
        socket.connect()
    }

    private fun startSyncTickLoop(engine: TwinsSyncEngine) {
        syncTickJob?.cancel()
        syncTickJob = syncScope.launch {
            while (isActive && syncEngine === engine && isOnlineV3Active) {
                delay(750L)
                if (engine.shouldRefreshClock()) {
                    runCatching { engine.syncClock() }
                }
                val ps = playerStateProvider()
                if (ps.isBuffering != lastSentBuffering) {
                    lastSentBuffering = ps.isBuffering
                    val sess = _authSession.value
                    realtimeSocket?.trackPresence(
                        TwinsPresenceState(
                            userId = sess.userId,
                            displayName = sess.displayName.ifBlank { "You" },
                            ready = _roomState.value.selfReady,
                            buffering = ps.isBuffering,
                            avatarUrl = sess.avatarUrl
                        )
                    )
                }
                if (_roomState.value.isHost) {
                    engine.hostMaybeSendHeartbeat()
                }
                engine.onTick()
                syncUiFromEngine(engine)
            }
        }
    }

    private fun syncUiFromEngine(engine: TwinsSyncEngine) {
        val snap = engine.stateSnapshot()
        _roomState.update { st ->
            if (!st.active) return@update st
            val countdownRem = if (snap.playbackState == TwinsPlaybackState.COUNTDOWN && st.countdownTargetMs > 0L) {
                TwinsSyncMath.remainingCountdownSeconds(st.countdownTargetMs, engine.serverNowMs())
            } else 0
            val started = st.roomStarted || snap.playbackState == TwinsPlaybackState.PLAYING
            st.copy(
                isHost = snap.isHost,
                hostId = snap.hostId.ifBlank { st.hostId },
                hostEpoch = snap.hostEpoch,
                seq = snap.seq,
                driftMs = snap.lastDriftMs,
                sourceUnavailable = snap.sourceUnavailable,
                hostSilentPaused = snap.hostSilentPaused,
                countdownSeconds = countdownRem,
                isLockedInRoom = countdownRem > 0,
                roomStarted = started
            )
        }
        syncLiveNotification(_roomState.value)
    }

    private suspend fun hydrateV3Room(roomId: String, selfUserId: String, hostId: String) {
        val jwt = refreshOnlineJwt()
        rpcClient.fetchMembers(roomId, hostId, jwt).onSuccess { (members, muted) ->
            _roomState.update { st ->
                val merged = members.ifEmpty { st.members }
                st.copy(
                    members = merged,
                    mutedPeerIds = muted,
                    peerCount = merged.size.coerceAtLeast(1),
                    peakPeerCount = maxOf(st.peakPeerCount, merged.size)
                )
            }
        }
        rpcClient.fetchQueue(roomId, jwt).onSuccess { queue ->
            _roomState.update { it.copy(queue = queue) }
        }
        rpcClient.fetchMessages(roomId, selfUserId, hostId, jwt).onSuccess { msgs ->
            _roomState.update { it.copy(messages = msgs) }
        }
    }

    private fun handleV3PresenceUpdate(peers: List<TwinsPresenceState>) {
        if (peers.isEmpty()) return
        _roomState.update { st ->
            val byId = st.members.associateBy { it.id }.toMutableMap()
            peers.forEach { pr ->
                val existing = byId[pr.userId]
                val isHostPeer = pr.userId == st.hostId || existing?.status == TwinsMemberStatus.HOST
                val name = pr.displayName.ifBlank { existing?.displayName.orEmpty().ifBlank { "Member" } }
                byId[pr.userId] = (existing ?: TwinsMember(
                    id = pr.userId,
                    displayName = name,
                    initials = name.firstOrNull()?.uppercaseChar()?.toString() ?: "M"
                )).copy(
                    displayName = name,
                    avatarUrl = pr.avatarUrl.ifBlank { existing?.avatarUrl.orEmpty() },
                    isReady = pr.ready,
                    status = when {
                        isHostPeer -> TwinsMemberStatus.HOST
                        pr.buffering -> TwinsMemberStatus.JOINING
                        pr.ready -> TwinsMemberStatus.READY
                        else -> TwinsMemberStatus.NOT_READY
                    }
                )
            }
            val merged = byId.values.sortedByDescending { it.status == TwinsMemberStatus.HOST }
            st.copy(
                members = merged,
                peerCount = merged.size.coerceAtLeast(1),
                peakPeerCount = maxOf(st.peakPeerCount, merged.size)
            )
        }
        maybeAutoStartOnAllReady()
    }

    private fun handleV3ChatBroadcast(obj: JSONObject, selfUserId: String) {
        val op = obj.optString("op")
        val id = obj.optString("id")
        if (id.isBlank()) return
        val deletedAt = obj.optString("deleted_at")
        if (op.equals("UPDATE", ignoreCase = true) || deletedAt.isNotBlank() && deletedAt != "null") {
            _roomState.update { st -> st.copy(messages = st.messages.filterNot { it.id == id }) }
            return
        }
        val senderId = obj.optString("sender_id")
        val existingMember = _roomState.value.members.firstOrNull { it.id == senderId }
        val name = obj.optString("sender_name").ifBlank { existingMember?.displayName.orEmpty().ifBlank { "Member" } }
        val lpObj = obj.optJSONObject("link_preview")
        val msg = TwinsChatMessage(
            id = id,
            senderId = senderId,
            senderName = name,
            senderUsername = obj.optString("sender_username").ifBlank { existingMember?.username.orEmpty() },
            senderInitials = name.firstOrNull()?.uppercaseChar()?.toString() ?: "M",
            senderAvatar = obj.optString("sender_avatar").ifBlank { existingMember?.avatarUrl.orEmpty() },
            senderTierLevel = obj.optInt("sender_tier_level", existingMember?.tierLevel ?: 1),
            isHost = obj.optBoolean("is_host", senderId == _roomState.value.hostId),
            isSelf = senderId == selfUserId,
            text = obj.optString("body"),
            linkPreview = lpObj?.let { TwinsHostSyncRpcClient.parseLinkPreview(it) },
            timestampMs = TwinsHostSyncRpcClient.parseIsoTimestampMs(obj.optString("created_at"))
        )
        _roomState.update { st ->
            if (st.messages.any { it.id == id }) st
            else st.copy(messages = (st.messages + msg).takeLast(120))
        }
    }

    private fun matchLocalVideoByFingerprint(sizeBytes: Long, durationMs: Long, partialHash: String): Boolean {
        if (sizeBytes <= 0L) return false
        return runCatching {
            val proj = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION
            )
            appContext.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                proj,
                "${MediaStore.Video.Media.SIZE} = ?",
                arrayOf(sizeBytes.toString()),
                null
            )?.use { c ->
                val dataIdx = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val durIdx = c.getColumnIndex(MediaStore.Video.Media.DURATION)
                while (c.moveToNext()) {
                    val dur = if (durIdx >= 0) c.getLong(durIdx) else 0L
                    if (durationMs > 0L && kotlin.math.abs(dur - durationMs) > 1_500L) continue
                    val path = if (dataIdx >= 0) c.getString(dataIdx) else null
                    if (partialHash.isBlank()) return@use true
                    if (!path.isNullOrBlank()) {
                        val file = File(path)
                        if (file.isFile && computePartialSha256(file).equals(partialHash, ignoreCase = true)) {
                            return@use true
                        }
                    }
                }
                false
            } ?: false
        }.getOrDefault(false)
    }

    private fun computePartialSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val chunk = 64 * 1024
        val buf = ByteArray(chunk)
        file.inputStream().use { ins ->
            val n = ins.read(buf)
            if (n > 0) md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sendChat(
        text: String,
        linkPreview: TwinsLinkPreview?,
        senderName: String,
        senderAvatar: String
    ) {
        val cleanText = text.ifBlank { linkPreview?.title.orEmpty() }.take(1000)
        if (cleanText.isBlank()) return
        if (isOnlineV3Active) {
            val rId = onlineRoomId
            val senderId = _authSession.value.userId
            if (senderId in _roomState.value.mutedPeerIds) {
                onToastCallback?.invoke("You are muted in this room")
                return
            }
            scope.launch {
                val res = rpcClient.sendMessage(rId, senderId, cleanText, linkPreview, refreshOnlineJwt())
                res.onFailure { onToastCallback?.invoke(it.message ?: "Message rejected") }
            }
            return
        }
        val cleanName = senderName.trim().take(24).ifBlank { _authSession.value.displayName.ifBlank { "You" } }
        val msg = TwinsChatMessage(
            id = UUID.randomUUID().toString(),
            senderId = _authSession.value.userId,
            senderName = cleanName,
            senderInitials = cleanName.firstOrNull()?.uppercaseChar()?.toString() ?: "Y",
            senderAvatar = senderAvatar.ifBlank { _authSession.value.avatarUrl },
            isHost = _roomState.value.isHost,
            isSelf = true,
            text = text,
            linkPreview = linkPreview
        )
        lanEngine.sendChat(msg)
    }

    fun deleteChatMessage(messageId: String) {
        if (!isOnlineV3Active || !_roomState.value.isHost || messageId.isBlank()) return
        val rId = onlineRoomId
        scope.launch {
            rpcClient.deleteMessage(rId, messageId, refreshOnlineJwt())
                .onSuccess { _roomState.update { st -> st.copy(messages = st.messages.filterNot { m -> m.id == messageId }) } }
                .onFailure { onToastCallback?.invoke(it.message ?: "Delete failed") }
        }
    }

    fun sendLocalSync(
        action: String,
        positionMs: Long,
        mediaUrl: String = "",
        mediaTitle: String = "",
        rate: Float = 1.0f
    ) {
        val st = _roomState.value
        if (!st.active) return
        if (System.currentTimeMillis() < suppressSyncEchoUntilMs) return
        if (isOnlineV3Active) {
            if (!st.isHost) return
            val engine = syncEngine ?: return
            val targetState = when (action) {
                "play", "load" -> TwinsPlaybackState.PLAYING
                "pause" -> TwinsPlaybackState.PAUSED
                else -> engine.stateSnapshot().playbackState.takeIf { it != TwinsPlaybackState.IDLE } ?: TwinsPlaybackState.PLAYING
            }
            val cleanUrl = mediaUrl.ifBlank { playerStateProvider().currentUrl }
            val videoId = if (cleanUrl.isNotBlank()) cleanUrl else engine.stateSnapshot().currentVideoId
            syncScope.launch {
                runCatching {
                    engine.hostEmitChange(
                        state = targetState,
                        positionMs = positionMs,
                        rate = rate,
                        videoId = videoId,
                        videoUrl = cleanUrl,
                        videoTitle = mediaTitle
                    )
                    syncUiFromEngine(engine)
                }
            }
            return
        }
        val ev = TwinsSyncEvent(action = action, positionMs = positionMs, mediaUrl = mediaUrl, mediaTitle = mediaTitle, rate = rate)
        lanEngine.sendSync(ev)
    }

    fun manualResync() {
        val engine = syncEngine ?: return
        syncScope.launch {
            runCatching { engine.syncClock() }
            engine.manualResync()
            syncUiFromEngine(engine)
            onToastCallback?.invoke("Resynced")
        }
    }

    fun revealHostPassword() {
        if (!isOnlineV3Active || !_roomState.value.isHost) return
        val rId = onlineRoomId
        scope.launch {
            rpcClient.getRoomPasswordHostOnly(rId, refreshOnlineJwt())
                .onSuccess { pw -> _roomState.update { it.copy(hostPasswordLocal = pw) } }
                .onFailure { onToastCallback?.invoke(it.message ?: "Host only") }
        }
    }

    fun enqueueVideo(preview: TwinsLinkPreview) {
        if (isOnlineV3Active) {
            val rId = onlineRoomId
            scope.launch {
                rpcClient.appendQueueItem(rId, preview, refreshOnlineJwt())
                    .onSuccess { (id, ver) ->
                        val added = preview.copy(id = id)
                        _roomState.update { s ->
                            if (s.queue.any { it.url == preview.url }) s.copy(queueVersion = ver)
                            else s.copy(queue = s.queue + added, queueVersion = ver)
                        }
                    }
                    .onFailure { onToastCallback?.invoke(it.message ?: "Queue update failed") }
            }
        } else {
            lanEngine.enqueueVideo(preview)
        }
        onToastCallback?.invoke("Added to room queue")
    }

    fun removeFromQueue(url: String) {
        if (isOnlineV3Active) {
            if (!_roomState.value.isHost) {
                onToastCallback?.invoke("Only host can remove queue items")
                return
            }
            val item = _roomState.value.queue.firstOrNull { it.url == url } ?: return
            val rId = onlineRoomId
            _roomState.update { s -> s.copy(queue = s.queue.filterNot { it.url == url }) }
            if (item.id.isNotBlank()) {
                scope.launch {
                    rpcClient.removeQueue(rId, item.id, refreshOnlineJwt())
                        .onSuccess { ver -> _roomState.update { it.copy(queueVersion = ver) } }
                        .onFailure { onToastCallback?.invoke(it.message ?: "Remove failed") }
                }
            }
        } else {
            lanEngine.removeFromQueue(url)
        }
    }

    fun enqueueVideoChecked(preview: TwinsLinkPreview): Boolean {
        val norm = TwinsSyncMath.normalizeMediaUrl(preview.url)
        val isDup = _roomState.value.queue.any { TwinsSyncMath.normalizeMediaUrl(it.url) == norm }
        if (isDup) {
            onToastCallback?.invoke("Already in queue")
            return false
        }
        enqueueVideo(preview)
        return true
    }

    fun toggleSelfReady() {
        val state = _roomState.value
        if (!state.active) return
        val next = !state.selfReady
        val selfId = _authSession.value.userId.ifBlank { if (state.isHost) "host" else "self" }
        if (isOnlineV3Active) {
            val sess = _authSession.value
            _roomState.update { s ->
                s.copy(
                    selfReady = next,
                    members = s.members.map { m ->
                        if (m.id == selfId) m.copy(
                            isReady = next,
                            status = if (m.status == TwinsMemberStatus.HOST) TwinsMemberStatus.HOST else if (next) TwinsMemberStatus.READY else TwinsMemberStatus.NOT_READY
                        ) else m
                    }
                )
            }
            realtimeSocket?.trackPresence(
                TwinsPresenceState(
                    userId = selfId,
                    displayName = sess.displayName.ifBlank { "You" },
                    ready = next,
                    buffering = playerStateProvider().isBuffering,
                    avatarUrl = sess.avatarUrl
                )
            )
            syncLiveNotification(_roomState.value)
            maybeAutoStartOnAllReady()
        } else {
            lanEngine.sendReady(selfId, next)
        }
    }

    private fun maybeAutoStartOnAllReady() {
        val s = _roomState.value
        if (s.active && s.isHost && !s.roomStarted && s.countdownSeconds == 0 && s.members.size >= 2 && s.members.all { it.isReady }) {
            startWithCountdown(TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS)
        }
    }

    fun kickOrBanMember(memberId: String, ban: Boolean) {
        val s = _roomState.value
        if (!s.isHost) return
        if (isOnlineV3Active) {
            val rId = onlineRoomId
            scope.launch {
                rpcClient.moderateMember(rId, memberId, "kick", refreshOnlineJwt())
                    .onSuccess {
                        _roomState.update { st ->
                            val rem = st.members.filterNot { it.id == memberId }
                            st.copy(
                                members = rem,
                                peerCount = rem.size.coerceAtLeast(1),
                                bannedPeerIds = if (ban) st.bannedPeerIds + memberId else st.bannedPeerIds
                            )
                        }
                        onToastCallback?.invoke(if (ban) "Banned" else "Kicked")
                    }
                    .onFailure { onToastCallback?.invoke(it.message ?: "Moderation failed") }
            }
        } else {
            lanEngine.kickPeer(memberId, ban)
            onToastCallback?.invoke(if (ban) "Banned" else "Kicked")
        }
    }

    fun toggleMuteMember(memberId: String) {
        val currentlyMuted = memberId in _roomState.value.mutedPeerIds
        if (isOnlineV3Active && _roomState.value.isHost) {
            val rId = onlineRoomId
            val action = if (currentlyMuted) "unmute" else "mute"
            scope.launch {
                rpcClient.moderateMember(rId, memberId, action, refreshOnlineJwt())
                    .onSuccess {
                        _roomState.update { s ->
                            val next = if (currentlyMuted) s.mutedPeerIds - memberId else s.mutedPeerIds + memberId
                            s.copy(mutedPeerIds = next)
                        }
                        onToastCallback?.invoke(if (currentlyMuted) "Unmuted" else "Muted")
                    }
                    .onFailure { onToastCallback?.invoke(it.message ?: "Mute failed") }
            }
        } else {
            _roomState.update { s ->
                val next = if (currentlyMuted) s.mutedPeerIds - memberId else s.mutedPeerIds + memberId
                s.copy(mutedPeerIds = next)
            }
        }
    }

    fun markVisibleMessagesSeen() {
        if (isOnlineV3Active) return // v3 chat persists via Postgres + DB broadcast
        val lastOther = _roomState.value.messages.lastOrNull { !it.isSelf && it.id.isNotBlank() } ?: return
        val self = _authSession.value
        val readerName = self.displayName.ifBlank { "You" }
        lanEngine.sendSeen(lastOther.id, readerName, self.avatarUrl)
    }

    fun startWithCountdown(
        seconds: Int = TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS,
        mediaUrl: String = "",
        mediaTitle: String = ""
    ) {
        val total = seconds.coerceIn(1, 30)
        if (isOnlineV3Active) {
            if (!_roomState.value.isHost) return
            val engine = syncEngine ?: return
            val url = mediaUrl.ifBlank { _roomState.value.queue.firstOrNull()?.url.orEmpty() }
            val title = mediaTitle.ifBlank { _roomState.value.queue.firstOrNull()?.title.orEmpty() }
            syncScope.launch {
                runCatching {
                    val anchor = engine.hostStartCountdown(
                        videoId = url.ifBlank { "lobby" },
                        videoUrl = url,
                        videoTitle = title,
                        countdownDelayMs = total * 1_000L
                    )
                    _roomState.update {
                        it.copy(
                            countdownTargetMs = anchor.countdownStartServerMs,
                            countdownSeconds = total,
                            isLockedInRoom = true
                        )
                    }
                    syncUiFromEngine(engine)
                }.onFailure {
                    onToastCallback?.invoke(it.message ?: "Could not start countdown")
                }
            }
        } else {
            val targetMs = System.currentTimeMillis() + total * 1_000L
            lanEngine.startWithCountdown(total, mediaUrl, mediaTitle, targetMs)
        }
    }

    fun requestLeaveRoom() {
        val st = _roomState.value
        if (isOnlineV3Active && st.isHost) {
            _roomState.update { it.copy(showHostExitDialog = true) }
        } else {
            leaveRoom()
            _screenStep.value = TwinsScreenStep.MENU
        }
    }

    fun dismissHostExitDialog() {
        _roomState.update { it.copy(showHostExitDialog = false) }
    }

    fun passHostAndLeave(newHostId: String) {
        val rId = onlineRoomId
        _roomState.update { it.copy(showHostExitDialog = false) }
        scope.launch {
            if (rId.isNotBlank() && newHostId.isNotBlank()) {
                rpcClient.passHost(rId, newHostId, refreshOnlineJwt())
            }
            leaveRoom()
            _screenStep.value = TwinsScreenStep.MENU
        }
    }

    fun endRoomForAll() {
        val rId = onlineRoomId
        _roomState.update { it.copy(showHostExitDialog = false) }
        scope.launch {
            if (rId.isNotBlank()) {
                rpcClient.endRoom(rId, refreshOnlineJwt())
            }
            leaveRoom()
            _screenStep.value = TwinsScreenStep.MENU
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
        val leavingRoomId = onlineRoomId
        val leavingJwt = onlineAccessJwt
        val wasHost = snapshot.isHost
        onlineRoomId = ""
        onlineAccessJwt = ""
        syncTickJob?.cancel()
        syncTickJob = null
        syncEngine = null
        realtimeSocket?.close()
        realtimeSocket = null
        if (leavingRoomId.isNotBlank() && leavingJwt.isNotBlank() && !wasHost) {
            scope.launch { rpcClient.leaveRoom(leavingRoomId, leavingJwt) }
        }
        lanEngine.leave()
        TwinsWatchPartyService.stop(appContext)
        _chatDrawerOpen.value = false
        _roomState.value = TwinsRoomState()
    }

    fun updateChatSearch(query: String, fallbackSeed: List<TwinsLinkPreview>) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _chatSuggestions.value = fallbackSeed.filter { TwinsSyncMath.normalizeMediaUrl(it.url) !in rejectedSuggestionUrls }.take(3)
            return
        }
        searchJob = scope.launch {
            delay(320L)
            val found = runCatching {
                YouTubeFeedRepository.searchVideos(trimmed, regionProvider(), languageProvider(), limit = 6)
                    .filter { TwinsSyncMath.normalizeMediaUrl(it.url) !in rejectedSuggestionUrls }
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
            _chatSuggestions.value = if (found.isNotEmpty()) found else fallbackSeed.filter { TwinsSyncMath.normalizeMediaUrl(it.url) !in rejectedSuggestionUrls }.take(3)
        }
    }

    fun rejectSuggestion(url: String) {
        val norm = TwinsSyncMath.normalizeMediaUrl(url)
        rejectedSuggestionUrls.add(norm)
        dataRepo?.dismissSuggestion(norm)
        _chatSuggestions.update { list -> list.filterNot { TwinsSyncMath.normalizeMediaUrl(it.url) == norm } }
    }

    fun undoRejectSuggestion(preview: TwinsLinkPreview) {
        val norm = TwinsSyncMath.normalizeMediaUrl(preview.url)
        rejectedSuggestionUrls.remove(norm)
        dataRepo?.undoDismissSuggestion(norm)
        _chatSuggestions.update { list ->
            if (list.any { TwinsSyncMath.normalizeMediaUrl(it.url) == norm }) list else listOf(preview) + list
        }
    }

    // ---- Auth, OTP & Friends ----

    fun signIn(email: String, password: String) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.signInWithIdentifier(supabaseConfig, email, password)
            _authLoading.value = false
            res.onSuccess { sess ->
                _authSession.value = sess
                _screenStep.value = TwinsScreenStep.PROFILE
                refreshFriends()
                refreshNotifications()
            }.onFailure { err -> _authError.value = err.message ?: "Sign in failed" }
        }
    }

    fun sendLoginOtp(email: String, onSent: (Boolean) -> Unit = {}) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.sendLoginOtp(supabaseConfig, email)
            _authLoading.value = false
            withContext(Dispatchers.Main.immediate) {
                res.onSuccess {
                    _pendingOtpEmail.value = email.trim().lowercase()
                    pendingOtpType = "email"
                    onSent(true)
                }.onFailure {
                    _authError.value = it.message ?: "Could not send code"
                    onSent(false)
                }
            }
        }
    }

    /** Sends an email-only password-recovery OTP via `/auth/v1/recover` (`{{ .Token }}`). */
    fun sendPasswordResetCode(email: String, onSent: (Boolean, String?) -> Unit) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.sendPasswordReset(supabaseConfig, email)
            _authLoading.value = false
            withContext(Dispatchers.Main.immediate) {
                res.onSuccess {
                    onToastCallback?.invoke("Code sent")
                    onSent(true, null)
                }.onFailure {
                    val msg = it.message ?: "Could not send code"
                    _authError.value = msg
                    onSent(false, msg)
                }
            }
        }
    }

    fun verifyRecoveryOtp(email: String, code: String, onResult: (String?, String?) -> Unit) {
        scope.launch {
            val res = authStore.verifyEmailOtp(supabaseConfig, email, code, "You", type = "recovery")
            withContext(Dispatchers.Main.immediate) {
                res.onSuccess { sess ->
                    _authSession.value = sess
                    onResult(sess.accessToken, null)
                }.onFailure {
                    val msg = it.message ?: "Invalid code"
                    _authError.value = msg
                    onResult(null, msg)
                }
            }
        }
    }

    fun updatePassword(accessToken: String, newPassword: String, onDone: (Boolean, String?) -> Unit) {
        scope.launch {
            val res = authStore.updatePassword(supabaseConfig, accessToken, newPassword)
            withContext(Dispatchers.Main.immediate) {
                res.onSuccess {
                    onToastCallback?.invoke("Password updated")
                    onDone(true, null)
                }.onFailure {
                    val msg = it.message ?: "Update failed"
                    _authError.value = msg
                    onDone(false, msg)
                }
            }
        }
    }

    fun updateDisplayName(name: String) {
        scope.launch {
            authStore.updateDisplayName(supabaseConfig, name)
                .onSuccess {
                    _authSession.value = it
                    onToastCallback?.invoke("Name saved")
                }
                .onFailure { onToastCallback?.invoke(it.message ?: "Save failed") }
        }
    }

    fun saveUsername(candidate: String, onDone: (Boolean, String) -> Unit) {
        scope.launch {
            val res = authStore.saveUsernameAtomic(supabaseConfig, candidate)
            withContext(Dispatchers.Main.immediate) {
                res.onSuccess {
                    _authSession.value = it
                    onToastCallback?.invoke("Username saved")
                    onDone(true, "Saved")
                }.onFailure { err ->
                    onDone(false, err.message ?: "Save failed")
                }
            }
        }
    }

    fun uploadAvatarWebp(bytes: ByteArray) {
        scope.launch {
            authStore.uploadAvatarWebp(supabaseConfig, bytes)
                .onSuccess {
                    _authSession.value = it
                    onToastCallback?.invoke("Photo updated")
                }
                .onFailure { onToastCallback?.invoke(it.message ?: "Upload failed") }
        }
    }

    fun removeAvatar() {
        scope.launch {
            authStore.removeAvatar(supabaseConfig)
                .onSuccess {
                    _authSession.value = it
                    onToastCallback?.invoke("Photo removed")
                }
                .onFailure { onToastCallback?.invoke(it.message ?: "Remove failed") }
        }
    }

    fun deleteAccount(onDone: (Boolean) -> Unit) {
        scope.launch {
            authStore.deleteAccount(supabaseConfig)
                .onSuccess {
                    leaveRoom()
                    _authSession.value = TwinsAuthSession()
                    _friends.value = emptyList()
                    _screenStep.value = TwinsScreenStep.MENU
                    onToastCallback?.invoke("Account deleted")
                    onDone(true)
                }
                .onFailure {
                    onToastCallback?.invoke(it.message ?: "Delete failed")
                    onDone(false)
                }
        }
    }

    fun blockFriend(otherUid: String) {
        scope.launch {
            authStore.blockFriend(supabaseConfig, otherUid)
                .onSuccess {
                    onToastCallback?.invoke("Blocked")
                    refreshFriends()
                }
        }
    }

    fun refreshNotifications() {
        if (!_authSession.value.isSignedIn || !supabaseConfig.isConfigured) return
        scope.launch {
            authStore.fetchUnreadNotifications(supabaseConfig).onSuccess { _notifications.value = it }
        }
    }

    fun dismissNotification(id: String) {
        _notifications.update { list -> list.filterNot { it.id == id } }
        scope.launch { authStore.markNotificationRead(supabaseConfig, id) }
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
                    pendingOtpType = "signup"
                    _screenStep.value = TwinsScreenStep.OTP
                } else {
                    _authSession.value = authStore.loadSession()
                    _screenStep.value = TwinsScreenStep.PROFILE
                    refreshFriends()
                }
            }.onFailure { err -> _authError.value = err.message ?: "Sign up failed" }
        }
    }

    fun verifyOtp(otpCode: String, displayName: String, type: String = pendingOtpType) {
        _authLoading.value = true
        _authError.value = ""
        scope.launch {
            val res = authStore.verifyEmailOtp(supabaseConfig, _pendingOtpEmail.value, otpCode, displayName, type = type)
            _authLoading.value = false
            res.onSuccess { sess ->
                _authSession.value = sess
                _screenStep.value = TwinsScreenStep.PROFILE
                refreshFriends()
                refreshNotifications()
            }.onFailure { err -> _authError.value = err.message ?: "Invalid code" }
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
            val res = authStore.sendFriendRequestByIdentifier(supabaseConfig, code)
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
