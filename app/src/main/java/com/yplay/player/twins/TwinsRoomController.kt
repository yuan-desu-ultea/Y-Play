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
import kotlinx.coroutines.withContext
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
    private val languageProvider: () -> String = { "en" },
    private val liveNotifEnabledProvider: () -> Boolean = { true }
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataRepo = runCatching { com.yplay.player.data.YPlayDataRepository.get(appContext) }.getOrNull()

    val lanEngine = TwinsLanEngine()
    val authStore = TwinsAuthStore(appContext)
    val historyStore = TwinsSessionHistoryStore(appContext)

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

    @Volatile private var onlineTransport: TwinsSupabaseTransport? = null
    @Volatile private var onlineCountdownJob: Job? = null
    @Volatile private var searchJob: Job? = null
    @Volatile private var onRemoteSyncCallback: ((TwinsSyncEvent) -> Unit)? = null
    @Volatile private var onToastCallback: ((String) -> Unit)? = null
    @Volatile private var suppressSyncEchoUntilMs: Long = 0L

    private val rejectedSuggestionUrls = mutableSetOf<String>()

    init {
        rejectedSuggestionUrls.addAll(dataRepo?.loadDismissedSuggestions().orEmpty())
        TwinsWatchPartyService.actionListener = { action ->
            when (action) {
                TwinsWatchPartyService.QuickAction.TOGGLE_READY -> toggleSelfReady()
                TwinsWatchPartyService.QuickAction.TOGGLE_PAUSE -> onRemoteSyncCallback?.invoke(TwinsSyncEvent(action = "pause", positionMs = 0L))
                TwinsWatchPartyService.QuickAction.LEAVE -> leaveRoom()
            }
        }
        scope.launch {
            lanEngine.state.collect { lan ->
                if (onlineTransport == null) {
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
                    username = activeSession.username,
                    avatarUrl = avatarUrl.ifBlank { activeSession.avatarUrl },
                    status = TwinsMemberStatus.HOST,
                    isReady = true,
                    tierLevel = activeSession.tierLevel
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
                    selfReady = true,
                    hostPasswordLocal = password,
                    saltBase64 = saltB64,
                    members = listOf(hostMember)
                )
                syncLiveNotification(_roomState.value)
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
        onCountdown = { sec, url, title -> runOnlineCountdown(System.currentTimeMillis() + sec * 1_000L, url, title) },
        onCountdownTarget = { targetMs, url, title -> runOnlineCountdown(targetMs, url, title) },
        onReadyChanged = { id, rdy ->
            _roomState.update { s ->
                s.copy(members = s.members.map { m ->
                    if (m.id == id) m.copy(
                        isReady = rdy,
                        status = if (m.status == TwinsMemberStatus.HOST) TwinsMemberStatus.HOST else if (rdy) TwinsMemberStatus.READY else TwinsMemberStatus.NOT_READY
                    ) else m
                })
            }
            maybeAutoStartOnAllReady()
        },
        onSeenReceived = { msgId, name, avatar ->
            _roomState.update { s ->
                s.copy(messages = s.messages.map { msg ->
                    if (msg.id == msgId && name !in msg.seenByNames) {
                        msg.copy(
                            seenByNames = (msg.seenByNames + name).takeLast(5),
                            seenByAvatars = (msg.seenByAvatars + avatar).takeLast(5)
                        )
                    } else msg
                })
            }
        },
        onKicked = { targetId, ban ->
            if (targetId == _authSession.value.userId) {
                onToastCallback?.invoke(if (ban) "Banned from room" else "Removed from room")
                leaveRoom()
            }
        },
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
        val online = onlineTransport
        if (online != null) {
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
            online.sendReady(selfId, next)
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
        val online = onlineTransport
        if (online != null) {
            online.sendKick(memberId, ban)
            _roomState.update { st ->
                val rem = st.members.filterNot { it.id == memberId }
                st.copy(
                    members = rem,
                    peerCount = rem.size.coerceAtLeast(1),
                    bannedPeerIds = if (ban) st.bannedPeerIds + memberId else st.bannedPeerIds
                )
            }
        } else {
            lanEngine.kickPeer(memberId, ban)
        }
        onToastCallback?.invoke(if (ban) "Banned" else "Kicked")
    }

    fun toggleMuteMember(memberId: String) {
        _roomState.update { s ->
            val next = if (memberId in s.mutedPeerIds) s.mutedPeerIds - memberId else s.mutedPeerIds + memberId
            s.copy(mutedPeerIds = next)
        }
    }

    fun markVisibleMessagesSeen() {
        val lastOther = _roomState.value.messages.lastOrNull { !it.isSelf && it.id.isNotBlank() } ?: return
        val self = _authSession.value
        val readerName = self.displayName.ifBlank { "You" }
        val online = onlineTransport
        if (online != null) online.sendSeen(lastOther.id, readerName, self.avatarUrl)
        else lanEngine.sendSeen(lastOther.id, readerName, self.avatarUrl)
    }

    fun startWithCountdown(
        seconds: Int = TwinsSyncMath.DEFAULT_COUNTDOWN_SECONDS,
        mediaUrl: String = "",
        mediaTitle: String = ""
    ) {
        val total = seconds.coerceIn(1, 30)
        val targetMs = System.currentTimeMillis() + total * 1_000L
        val online = onlineTransport
        if (online != null) {
            online.sendCountdown(total, mediaUrl, mediaTitle, targetMs)
            runOnlineCountdown(targetMs, mediaUrl, mediaTitle)
        } else {
            lanEngine.startWithCountdown(total, mediaUrl, mediaTitle, targetMs)
        }
    }

    private fun runOnlineCountdown(targetStartAtMs: Long, mediaUrl: String, mediaTitle: String) {
        onlineCountdownJob?.cancel()
        onlineCountdownJob = scope.launch {
            while (_roomState.value.active) {
                val rem = TwinsSyncMath.remainingCountdownSeconds(targetStartAtMs, System.currentTimeMillis())
                if (rem <= 0) break
                _roomState.update { it.copy(countdownSeconds = rem, countdownTargetMs = targetStartAtMs, isLockedInRoom = true) }
                syncLiveNotification(_roomState.value)
                delay(250L)
            }
            if (!_roomState.value.active) return@launch
            _roomState.update { it.copy(countdownSeconds = 0, countdownTargetMs = 0L, isLockedInRoom = false, roomStarted = true) }
            syncLiveNotification(_roomState.value)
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
