package com.yplay.player.ui.state

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.yplay.player.YPlayApplication
import com.yplay.player.data.CookieStore
import com.yplay.player.data.DiagnosticEntry
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.DownloadRepository
import com.yplay.player.data.ExtensionRepoRecord
import com.yplay.player.data.MediaItemRecord
import com.yplay.player.data.PlaylistEntryRecord
import com.yplay.player.data.PlaylistRecord
import com.yplay.player.data.RecentStreamRecord
import com.yplay.player.data.SettingsStore
import com.yplay.player.data.SiteCookieStatus
import com.yplay.player.data.UserIdentityVault
import com.yplay.player.data.WatchProgressRecord
import com.yplay.player.data.XiTrueActionType
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueProfileSnapshot
import com.yplay.player.data.XiTrueSavedCard
import com.yplay.player.data.XiTrueStatBucket
import com.yplay.player.data.XiTrueSummary
import com.yplay.player.data.YPlayDataRepository
import com.yplay.player.data.YPlaySettings
import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.twins.TwinsRoomController
import com.yplay.player.twins.TwinsScreenStep
import com.yplay.player.extract.LinkRouter
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaKind
import com.yplay.player.extract.SpotifyPlaylistImporter
import com.yplay.player.extract.YouTubeFeedRepository
import com.yplay.player.extract.YouTubePlaylistImporter
import com.yplay.player.extract.YtFeedCategory
import com.yplay.player.extract.YtFeedVideo
import com.yplay.player.extractor.QualityChoice
import com.yplay.player.extractor.ResolvedStreamPayload
import com.yplay.player.extractor.ResolverHealth
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.extractor.SubtitleChoice
import com.yplay.player.extractor.toMediaCandidates
import com.yplay.player.media.DeviceMediaScanner
import com.yplay.player.media.DeviceVideoEntry
import com.yplay.player.media.DownloadRequestSpec
import com.yplay.player.media.MediaDownloadHelpers
import com.yplay.player.media.WebpThumbnailCache
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.playback.NativePlaybackSnapshot
import com.yplay.player.playback.NativePlaybackStatus
import com.yplay.player.playback.YPlayPlaybackService
import com.yplay.player.ui.icons.AbLoopPhase
import com.yplay.player.ui.icons.LinkStatusPhase
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.update.AppUpdateManager
import com.yplay.player.update.UpdateState
import com.yplay.player.xitrue.XiTrueCardEvaluator
import com.yplay.player.xitrue.XiTrueCardHtmlGenerator
import com.yplay.player.xitrue.XiTrueCardPayload
import com.yplay.player.xitrue.XiTrueExpiryMode
import com.yplay.player.xitrue.XiTrueOpenVerdict
import com.yplay.player.xitrue.XiTrueShareConfig
import com.yplay.player.xitrue.XiTrueSharePictureRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

enum class SettingsSubPage(val title: String) {
    ROOT("Settings"),
    NETWORK("Network"),
    APPEARANCE("Appearance"),
    STREAMING("Streaming and quality"),
    GESTURES("Gestures & margins"),
    SPEED("Speed and cache"),
    SUBTITLES("Subtitles"),
    AUDIO("Audio & EQ"),
    SOURCES("Sources and extractors"),
    LOGIN("Login and cookies"),
    DOWNLOADS("Downloads"),
    NOTIFICATIONS("Notifications"),
    LANGUAGE("Language and region"),
    PRIVACY("Privacy"),
    BACKUP("Backup and restore"),
    DOCS("How to Use Y Play"),
    DEVELOPER("Developer")
}

enum class SubScreen {
    NONE,
    LIBRARY,
    PLAYLISTS,
    PLAYLIST_DETAIL,
    DOWNLOADS,
    SEARCH,
    YT_FEED,
    PROFILE,
    TWINS,
    ONBOARDING,
    HELP_REPORTS
}

enum class LibraryFilterTab { ALL, RECENT, FOLDERS }
enum class SearchFilterTab { VIDEOS, STREAMS, PLAYLISTS }
enum class RepeatMode { OFF, ALL, ONE }

@Immutable
data class PlayerQueueItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceUrl: String,
    val thumbUrl: String = "",
    val durationSec: Long = 0L,
    val isLocal: Boolean = false,
    val isLive: Boolean = false,
    val localUri: Uri? = null,
    val resolvedPayload: ResolvedStreamPayload? = null
)

@Immutable
data class NativeUiState(
    val navTab: MainNavTab = MainNavTab.STREAM,
    val subScreen: SubScreen = SubScreen.NONE,
    val activePlaylistId: String? = null,
    val settingsSubPage: SettingsSubPage = SettingsSubPage.ROOT,
    val libraryTab: LibraryFilterTab = LibraryFilterTab.ALL,
    val libraryGridView: Boolean = false,
    val selectedFolder: String? = null,
    val searchQuery: String = "",
    val searchTab: SearchFilterTab = SearchFilterTab.VIDEOS,

    // Link analyzer state machine (Idle -> Analyzing -> Found / Failed)
    val linkInput: String = "",
    val linkPhase: LinkStatusPhase = LinkStatusPhase.IDLE,
    val linkStageLabel: String = "",
    val linkErrorReason: String = "",
    val linkPayload: ResolvedStreamPayload? = null,

    // Device videos & runtime permissions
    val deviceVideos: List<DeviceVideoEntry> = emptyList(),
    val loadingLocalVideos: Boolean = false,
    val hasMediaPermission: Boolean = false,
    val hasCameraPermission: Boolean = false,
    val hasRecordAudioPermission: Boolean = false,
    val isAppForeground: Boolean = true,

    // Clipboard link banner on Stream
    val detectedClipboardUrl: String? = null,
    val dismissedClipboardUrl: String = "",

    // Region-aware YouTube Feed
    val ytFeedCategory: YtFeedCategory = YtFeedCategory.TRENDING,
    val ytFeedLoading: Boolean = false,
    val ytFeedError: String = "",
    val ytFeedRegion: String = "",
    val ytFeedItems: List<YtFeedVideo> = emptyList(),

    // Home Discover: Dedicated YouTube video search only
    val discoverQuery: String = "",
    val discoverLoading: Boolean = false,
    val discoverError: String = "",
    val discoverResults: List<YtFeedVideo> = emptyList(),

    // Active Player & Queue
    val queue: List<PlayerQueueItem> = emptyList(),
    val queueIndex: Int = -1,
    val isPlayerOpen: Boolean = false,
    val resolvingStream: Boolean = false,
    val resolvingError: String = "",
    val isPipMode: Boolean = false,
    val isFullscreen: Boolean = false,
    val hudLocked: Boolean = false,
    val audioOnly: Boolean = false,
    val selectedQualityId: String = "auto",
    val availableQualities: List<QualityChoice> = emptyList(),
    val availableSubtitles: List<SubtitleChoice> = emptyList(),
    val selectedSubtitleUrl: String = "",
    val hasSubtitlesTrack: Boolean = false,
    val aspectMode: String = "contain",
    val orientationMode: String = "auto",
    val abPhase: AbLoopPhase = AbLoopPhase.OFF,
    val abStartMs: Long = 0L,
    val abEndMs: Long = 0L,
    val sleepTotalMs: Long = 0L,
    val sleepRemainingMs: Long = 0L,
    val sleepEndOfVideo: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,

    // Modal Sheets, XiTrue & Dialogs
    val showXiTrueCard: Boolean = false,
    val showXiTrueScanner: Boolean = false,
    val showXiTrueViewer: Boolean = false,
    val openedXtPayload: XiTrueCardPayload? = null,
    val openedXtRefusal: String? = null,
    val openedXtTempPath: String? = null,
    val showHoloDevOverlay: Boolean = false,
    val pendingShareUrl: String? = null,
    val pendingSharePayload: ResolvedStreamPayload? = null,
    val shareAnalyzing: Boolean = false,
    val shareError: String = "",
    val showDownloadSheetFor: PlayerQueueItem? = null,
    val showServerPickerSheet: Boolean = false,
    val showPlaylistPickerFor: PlayerQueueItem? = null,
    val showQualitySheet: Boolean = false,
    val showAudioEqSheet: Boolean = false,
    val showSubtitlesSheet: Boolean = false,
    val showAboutDialog: Boolean = false,
    val playlistImportBusy: Boolean = false,
    val resolverHealth: ResolverHealth? = null,
    val extractorTestOutput: String = "",
    val extractorTesting: Boolean = false,
    val nativeCacheBytes: Long = 0L,
    val streamCacheEntries: Int = 0,
    val ytdlpStatusMessage: String = "",
    val toastMessage: String? = null,
    val hasTabBackStack: Boolean = false,
    val navDirection: Int = 0,
    val userIdTag: String = "",
    val userIdHardwareSealed: Boolean = false,
    val userIdSurvivesReinstall: Boolean = false
) {
    val activeItem: PlayerQueueItem?
        get() = queue.getOrNull(queueIndex)
}

interface HostActivityCallbacks {
    fun requestMediaPermission()
    fun requestCameraPermission(onResult: (Boolean) -> Unit = {})
    fun requestRecordAudioPermission(onResult: (Boolean) -> Unit = {})
    fun pickLocalVideos()
    fun pickLocalFolder()
    fun pickSubtitleFile()
    fun pickDownloadFolder()
    fun pickXiTrueFile()
    fun applySystemBars(isDark: Boolean)
    fun applyFullscreen(fullscreen: Boolean, orientationMode: String)
    fun exitFullscreenIfNeeded(wasFullscreen: Boolean)
    fun enterPip(playing: Boolean, width: Int, height: Int)
    fun updatePipParams(inPlayer: Boolean, playing: Boolean, width: Int, height: Int)
    fun setBackgroundPlay(enabled: Boolean)
    fun setAudioOnlyFlag(enabled: Boolean)
    fun openExternalUrl(url: String, preferredPackage: String = ""): Boolean
    fun shareTextLink(title: String, url: String)
    fun shareHtmlFile(title: String, file: File)
    fun shareImageFile(title: String, file: File)
    fun copyText(label: String, text: String)
}

class YPlayController(
    private val appContext: Context,
    private val streamResolver: StreamResolver,
    private val mediaEngine: NativeMediaEngine,
    private val host: HostActivityCallbacks
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settingsStore = SettingsStore.get(appContext)
    val dataRepo = YPlayDataRepository.get(appContext)
    val downloadRepo = DownloadRepository.get(appContext)
    val cookieStore = CookieStore.get(appContext)
    val updateManager = AppUpdateManager.get(appContext)
    val diagnosticsManager = DiagnosticsManager.get(appContext)
    val twinsController = TwinsRoomController(
        context = appContext,
        regionProvider = { settingsStore.current.effectiveCountryCode() },
        languageProvider = { settingsStore.current.contentLanguage },
        liveNotifEnabledProvider = { settingsStore.current.notifWatchPartyLive }
    )

    val settings: StateFlow<YPlaySettings> = settingsStore.settings
    val watchProgress: StateFlow<List<WatchProgressRecord>> = dataRepo.watchProgress
    val recentStreams: StateFlow<List<RecentStreamRecord>> = dataRepo.recentStreams

    fun deleteRecentStreams(ids: Set<String>) {
        if (ids.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            dataRepo.deleteRecentStreams(ids)
        }
        showToast("Removed ${ids.size} from history")
    }

    fun clearAllRecentStreams() {
        scope.launch(Dispatchers.IO) {
            dataRepo.clearAllRecentStreams()
        }
        showToast("Stream history cleared")
    }
    val savedStreams: StateFlow<List<MediaItemRecord>> = dataRepo.savedStreams
    val playlists: StateFlow<List<PlaylistRecord>> = dataRepo.playlists
    val searchHistory: StateFlow<List<String>> = dataRepo.searchHistory
    val repos: StateFlow<List<ExtensionRepoRecord>> = dataRepo.repos
    val xitrueBuckets: StateFlow<List<XiTrueStatBucket>> = dataRepo.xitrueBuckets
    val xitrueProfile: StateFlow<XiTrueProfileSnapshot> = dataRepo.xitrueProfile
    val savedXtCards: StateFlow<List<XiTrueSavedCard>> = dataRepo.savedXtCards
    val diagnostics: StateFlow<List<DiagnosticEntry>> = dataRepo.diagnostics
    val lastBackupMs: StateFlow<Long> = dataRepo.lastBackupMs
    val downloadJobs: StateFlow<List<DownloadJobState>> = downloadRepo.jobs
    val cookieStatuses: StateFlow<List<SiteCookieStatus>> = cookieStore.statuses
    val updateState: StateFlow<UpdateState> = updateManager.state
    val playbackSnapshot: StateFlow<NativePlaybackSnapshot> = mediaEngine.snapshot
    val playbackStatus: StateFlow<NativePlaybackStatus> = mediaEngine.status

    private val _ui = MutableStateFlow(NativeUiState())
    val ui: StateFlow<NativeUiState> = _ui.asStateFlow()

    private var analyzeJob: Job? = null
    private var shareAnalyzeJob: Job? = null
    private var queueResolveJob: Job? = null
    private var activeResolveToken: Long = 0L
    private var lastSurfacedPlayerError: String? = null
    private var ytFeedJob: Job? = null
    private var discoverJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lastSavedPosMs: Long = -1L
    private var serviceStarted = false
    private var lastPipState: String = ""
    private var lastServiceSyncState: String = ""
    private var lastServiceSyncElapsedMs: Long = 0L
    private var handledEndedSessionId: Long = -1L
    private var xtLastTickElapsedMs: Long = 0L
    private var xtAccumulatedMs: Long = 0L
    private var xtAccumulatedBgMs: Long = 0L
    private var xtSessionStartedId: Long = -1L
    private var xtWasPlaying: Boolean = false
    private val audioManager by lazy {
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private val navHistory = NavHistoryStack(maxEntries = 32)

    private fun currentNavEntry(st: NativeUiState = _ui.value): NavEntry = NavEntry(
        tab = st.navTab,
        subScreen = st.subScreen,
        settingsSubPage = if (st.navTab == MainNavTab.SETTINGS) st.settingsSubPage else SettingsSubPage.ROOT,
        playlistId = if (st.subScreen == SubScreen.PLAYLIST_DETAIL) st.activePlaylistId else null
    )

    init {
        refreshResolverAndCacheStats()
        observePlaybackLoopAndService()
        twinsController.bindPlayerStateProvider {
            val snap = playbackSnapshot.value
            val status = playbackStatus.value
            com.yplay.player.twins.TwinsLivePlayerState(
                positionMs = snap.positionMs.coerceAtLeast(0L),
                isPlaying = snap.isPlaying,
                isBuffering = snap.playbackState == androidx.media3.common.Player.STATE_BUFFERING || status.playbackState == androidx.media3.common.Player.STATE_BUFFERING,
                canFineTuneRate = !status.activeLabel.contains("Web", ignoreCase = true),
                currentUrl = _ui.value.activeItem?.sourceUrl.orEmpty()
            )
        }
        twinsController.bindCallbacks(
            onRemoteSync = { ev ->
                scope.launch(Dispatchers.Main.immediate) {
                    val nowMs = System.currentTimeMillis()
                    val localMs = playbackSnapshot.value.positionMs.coerceAtLeast(0L)
                    when (ev.action) {
                        "load" -> {
                            if (ev.mediaUrl.isNotBlank() && ev.mediaUrl != _ui.value.activeItem?.sourceUrl) {
                                playStreamUrl(ev.mediaUrl, ev.mediaTitle.ifBlank { "TWINS Stream" })
                            }
                            if (ev.positionMs > 0L) {
                                delay(900L)
                                mediaEngine.control("seek_ms", ev.positionMs.toString())
                            }
                            if (ev.rate in 0.25f..4.0f) {
                                mediaEngine.control("set_rate", ev.rate.toString())
                            }
                        }
                        "rate" -> {
                            mediaEngine.control("set_rate", ev.rate.coerceIn(0.25f, 4.0f).toString())
                        }
                        "play" -> {
                            if (twinsController.roomState.value.transportMode == com.yplay.player.twins.TwinsTransportMode.ONLINE_E2EE) {
                                if (ev.mediaUrl.isNotBlank() && ev.mediaUrl != _ui.value.activeItem?.sourceUrl) {
                                    playStreamUrl(ev.mediaUrl, ev.mediaTitle.ifBlank { "TWINS Stream" })
                                } else {
                                    mediaEngine.control("play")
                                }
                            } else {
                                val expectedMs = com.yplay.player.twins.TwinsSyncMath.expectedPositionMs(
                                    eventPositionMs = ev.positionMs,
                                    eventSentAtMs = ev.timestampMs,
                                    nowAdjustedMs = nowMs,
                                    isPlaying = true
                                )
                                if (ev.mediaUrl.isNotBlank() && ev.mediaUrl != _ui.value.activeItem?.sourceUrl) {
                                    playStreamUrl(ev.mediaUrl, ev.mediaTitle.ifBlank { "TWINS Stream" })
                                    if (expectedMs > 0L) {
                                        delay(900L)
                                        mediaEngine.control("seek_ms", expectedMs.toString())
                                    }
                                } else {
                                    mediaEngine.control("play")
                                    when (val corr = com.yplay.player.twins.TwinsSyncMath.decideCorrection(localMs, expectedMs)) {
                                        is com.yplay.player.twins.TwinsSyncMath.Correction.HardSeek -> {
                                            mediaEngine.control("seek_ms", corr.targetMs.toString())
                                            mediaEngine.control("set_rate", "1.0")
                                        }
                                        is com.yplay.player.twins.TwinsSyncMath.Correction.NudgeRate -> {
                                            mediaEngine.control("set_rate", corr.speed.toString())
                                        }
                                        com.yplay.player.twins.TwinsSyncMath.Correction.None -> {
                                            mediaEngine.control("set_rate", "1.0")
                                        }
                                    }
                                }
                            }
                        }
                        "pause" -> {
                            mediaEngine.control("pause")
                            mediaEngine.control("set_rate", "1.0")
                        }
                        "seek" -> {
                            val targetMs = ev.positionMs.coerceAtLeast(0L)
                            mediaEngine.control("seek_ms", targetMs.toString())
                            mediaEngine.control("set_rate", "1.0")
                        }
                    }
                }
            },
            onToast = { msg -> showToast(msg) }
        )
        scope.launch(YPlayApplication.bgDispatcher) {
            val idInfo = UserIdentityVault.loadOrCreateIdentity(appContext)
            _ui.update {
                it.copy(
                    userIdTag = idInfo.userIdTag,
                    userIdHardwareSealed = idInfo.isHardwareSealed,
                    userIdSurvivesReinstall = idInfo.survivesReinstall
                )
            }
        }
    }

    fun selectMainTab(tab: MainNavTab) {
        val st = _ui.value
        val current = currentNavEntry(st)
        if (tab == st.navTab) {
            navHistory.resetTabToRoot(tab)
            _ui.update {
                it.copy(
                    navTab = tab,
                    subScreen = SubScreen.NONE,
                    settingsSubPage = if (tab == MainNavTab.SETTINGS) SettingsSubPage.ROOT else it.settingsSubPage,
                    hasTabBackStack = navHistory.isNotEmpty,
                    navDirection = -1
                )
            }
            diagnosticsManager.recordTrace("Nav", "reset_tab_root", "tab=${tab.name}")
            return
        }
        val restored = navHistory.snapshotForTab(tab) ?: NavEntry(tab = tab)
        navHistory.recordTransition(current, restored)
        _ui.update {
            it.copy(
                navTab = restored.tab,
                subScreen = if (restored.tab == MainNavTab.SETTINGS) SubScreen.NONE else restored.subScreen,
                settingsSubPage = if (restored.tab == MainNavTab.SETTINGS) restored.settingsSubPage else it.settingsSubPage,
                activePlaylistId = restored.playlistId ?: it.activePlaylistId,
                hasTabBackStack = navHistory.isNotEmpty,
                navDirection = 0
            )
        }
        diagnosticsManager.recordTrace("Nav", "switch_tab", "to=${tab.name} restored=${restored.subScreen}/${restored.settingsSubPage}")
    }

    fun openSubScreen(screen: SubScreen, playlistId: String? = null) {
        val st = _ui.value
        val current = currentNavEntry(st)
        val tab = if (st.navTab == MainNavTab.SETTINGS) MainNavTab.HOME else st.navTab
        val target = NavEntry(
            tab = tab,
            subScreen = screen,
            settingsSubPage = SettingsSubPage.ROOT,
            playlistId = if (screen == SubScreen.PLAYLIST_DETAIL) (playlistId ?: st.activePlaylistId) else null
        )
        if (screen == SubScreen.NONE) {
            navHistory.resetTabToRoot(tab)
        } else {
            navHistory.recordTransition(current, target)
        }
        _ui.update {
            it.copy(
                navTab = tab,
                subScreen = screen,
                activePlaylistId = playlistId ?: it.activePlaylistId,
                hasTabBackStack = navHistory.isNotEmpty,
                navDirection = if (screen == SubScreen.NONE) -1 else 1
            )
        }
        if (screen == SubScreen.LIBRARY && _ui.value.deviceVideos.isEmpty()) {
            refreshLocalVideos()
        }
        if (screen == SubScreen.YT_FEED && (_ui.value.ytFeedItems.isEmpty() ||
                !_ui.value.ytFeedRegion.equals(settingsStore.current.effectiveCountryCode(), true))
        ) {
            loadYouTubeFeed(_ui.value.ytFeedCategory, forceRefresh = false)
        }
    }

    fun openSettingsSubPage(sub: SettingsSubPage) {
        val st = _ui.value
        val current = currentNavEntry(st)
        val target = NavEntry(
            tab = MainNavTab.SETTINGS,
            subScreen = SubScreen.NONE,
            settingsSubPage = sub
        )
        if (sub == SettingsSubPage.ROOT) {
            navHistory.resetTabToRoot(MainNavTab.SETTINGS)
        } else {
            navHistory.recordTransition(current, target)
        }
        _ui.update {
            it.copy(
                navTab = MainNavTab.SETTINGS,
                subScreen = SubScreen.NONE,
                settingsSubPage = sub,
                hasTabBackStack = navHistory.isNotEmpty,
                navDirection = if (sub == SettingsSubPage.ROOT) -1 else 1
            )
        }
        if (sub == SettingsSubPage.DEVELOPER || sub == SettingsSubPage.SPEED) {
            refreshResolverAndCacheStats()
        }
    }

    fun handleBackPressed(): Boolean {
        val st = _ui.value
        if (st.showXiTrueViewer) {
            closeOpenedXtCardAndBurn()
            return true
        }
        if (st.showXiTrueScanner) {
            _ui.update { it.copy(showXiTrueScanner = false) }
            return true
        }
        if (st.pendingShareUrl != null) {
            dismissShareSheet()
            return true
        }
        if (st.showQualitySheet || st.showAudioEqSheet || st.showSubtitlesSheet ||
            st.showAboutDialog || st.showXiTrueCard || st.showHoloDevOverlay ||
            st.showPlaylistPickerFor != null ||
            st.showDownloadSheetFor != null || st.showServerPickerSheet
        ) {
            _ui.update {
                it.copy(
                    showQualitySheet = false,
                    showAudioEqSheet = false,
                    showSubtitlesSheet = false,
                    showAboutDialog = false,
                    showXiTrueCard = false,
                    showHoloDevOverlay = false,
                    showPlaylistPickerFor = null,
                    showDownloadSheetFor = null,
                    showServerPickerSheet = false
                )
            }
            return true
        }
        if (st.isPlayerOpen) {
            minimizePlayer()
            return true
        }
        if (st.subScreen == SubScreen.TWINS) {
            if (twinsController.roomState.value.isLockedInRoom) {
                showToast("Locked in room during countdown")
                return true
            }
            val currentStep = twinsController.screenStep.value
            if (currentStep != TwinsScreenStep.MENU) {
                val parentStep = when (currentStep) {
                    TwinsScreenStep.OTP -> TwinsScreenStep.AUTH
                    TwinsScreenStep.INVITE -> TwinsScreenStep.LOBBY
                    else -> TwinsScreenStep.MENU
                }
                twinsController.navigateTo(parentStep)
                return true
            }
        }
        if (st.navTab == MainNavTab.HOME && st.subScreen == SubScreen.NONE && st.discoverQuery.isNotBlank()) {
            clearDiscoverSearch()
            return true
        }
        // Never feel trapped inside nested Settings pages: step back to Settings ROOT first
        if (st.navTab == MainNavTab.SETTINGS && st.subScreen == SubScreen.NONE && st.settingsSubPage != SettingsSubPage.ROOT) {
            _ui.update { it.copy(settingsSubPage = SettingsSubPage.ROOT, navDirection = -1) }
            return true
        }
        val prev = navHistory.popPrevious(currentNavEntry(st))
        if (prev != null) {
            _ui.update {
                it.copy(
                    navTab = prev.tab,
                    subScreen = if (prev.tab == MainNavTab.SETTINGS) SubScreen.NONE else prev.subScreen,
                    settingsSubPage = if (prev.tab == MainNavTab.SETTINGS) prev.settingsSubPage else it.settingsSubPage,
                    activePlaylistId = prev.playlistId ?: it.activePlaylistId,
                    hasTabBackStack = navHistory.isNotEmpty,
                    navDirection = -1
                )
            }
            return true
        }
        if (st.subScreen == SubScreen.PLAYLIST_DETAIL) {
            _ui.update { it.copy(subScreen = SubScreen.PLAYLISTS, navDirection = -1) }
            return true
        }
        if (st.subScreen != SubScreen.NONE) {
            _ui.update { it.copy(subScreen = SubScreen.NONE, navDirection = -1) }
            return true
        }
        if (st.navTab == MainNavTab.SETTINGS && st.settingsSubPage != SettingsSubPage.ROOT) {
            _ui.update { it.copy(settingsSubPage = SettingsSubPage.ROOT, navDirection = -1) }
            return true
        }
        return false
    }

    fun setHasMediaPermission(granted: Boolean) {
        _ui.update { it.copy(hasMediaPermission = granted) }
        if (granted) refreshLocalVideos()
    }

    fun setHasCameraPermission(granted: Boolean) {
        _ui.update { it.copy(hasCameraPermission = granted) }
    }

    fun setHasRecordAudioPermission(granted: Boolean) {
        _ui.update { it.copy(hasRecordAudioPermission = granted) }
    }

    fun setAppForeground(fg: Boolean) {
        _ui.update { it.copy(isAppForeground = fg) }
    }

    fun refreshClipboardDetection(clipboardText: String?) {
        val raw = clipboardText?.trim().orEmpty()
        if (raw.isBlank()) return
        val extracted = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE).find(raw)?.value ?: raw
        if (!StreamPicker.isHttpUrl(extracted)) return
        val cur = _ui.value
        if (extracted == cur.linkInput.trim() || extracted == cur.dismissedClipboardUrl) return
        _ui.update { it.copy(detectedClipboardUrl = extracted) }
    }

    fun dismissClipboardBanner() {
        val cur = _ui.value.detectedClipboardUrl.orEmpty()
        _ui.update { it.copy(detectedClipboardUrl = null, dismissedClipboardUrl = cur) }
    }

    fun refreshLocalVideos() {
        _ui.update { it.copy(loadingLocalVideos = true) }
        scope.launch(YPlayApplication.bgDispatcher) {
            val found = runCatching { DeviceMediaScanner.scanAllVideos(appContext) }.getOrDefault(emptyList())
            _ui.update { it.copy(deviceVideos = found, loadingLocalVideos = false) }
        }
    }

    fun onSafVideosPicked(entries: List<DeviceVideoEntry>) {
        if (entries.isEmpty()) return
        refreshLocalVideos()
        if (entries.size == 1) {
            playLocalVideo(entries.first())
        } else {
            showToast("Added ${entries.size} videos to library")
        }
    }

    fun onLocalSubtitleLoaded(name: String, rawText: String) {
        mediaEngine.loadSubtitlesFromText(rawText)
        settingsStore.update { it.copy(subtitlesEnabled = true) }
        _ui.update { it.copy(hasSubtitlesTrack = true) }
        showToast("Loaded subtitles: $name")
    }

    fun onLinkTextEdited(newText: String) {
        analyzeJob?.cancel()
        _ui.update {
            it.copy(
                linkInput = newText,
                linkPhase = LinkStatusPhase.IDLE,
                linkStageLabel = "",
                linkErrorReason = "",
                linkPayload = null
            )
        }
    }

    fun analyzeAndOptionallyPlay(autoPlay: Boolean) {
        val raw = _ui.value.linkInput.trim()
        if (raw.isBlank()) {
            _ui.update {
                it.copy(
                    linkPhase = LinkStatusPhase.FAILED,
                    linkErrorReason = "Paste a valid http:// or https:// video link.",
                    linkPayload = null
                )
            }
            return
        }
        val already = _ui.value.linkPayload
        val normalizedRaw = if (StreamPicker.isInstagramUrl(raw)) {
            StreamPicker.normalizeInstagramUrl(raw)
        } else {
            raw
        }
        if (autoPlay && already != null && (already.sourceUrl == raw || already.sourceUrl == normalizedRaw)) {
            playStreamPayload(already)
            return
        }

        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _ui.update {
                it.copy(
                    linkPhase = LinkStatusPhase.ANALYZING,
                    linkStageLabel = "Site found, finding stream...",
                    linkErrorReason = "",
                    linkPayload = null
                )
            }
            val stageHintJob = launch {
                delay(1200)
                if (_ui.value.linkPhase == LinkStatusPhase.ANALYZING) {
                    _ui.update { it.copy(linkStageLabel = "Checking playable qualities...") }
                }
            }
            try {
                val st = settingsStore.current
                val payload = withContext(Dispatchers.IO) {
                    streamResolver.resolve(
                        rawUrl = raw,
                        forceRefresh = false,
                        preferredClient = "auto",
                        serverMode = st.serverMode,
                        serverUrl = st.customServerUrl
                    )
                }
                stageHintJob.cancel()
                val errMsg = payloadErrorIfEmpty(raw, payload)
                if (errMsg != null) {
                    _ui.update {
                        it.copy(
                            linkPhase = LinkStatusPhase.FAILED,
                            linkStageLabel = "",
                            linkErrorReason = errMsg,
                            linkPayload = null
                        )
                    }
                } else {
                    _ui.update {
                        it.copy(
                            linkPhase = LinkStatusPhase.FOUND,
                            linkStageLabel = "",
                            linkErrorReason = "",
                            linkPayload = payload
                        )
                    }
                    if (autoPlay) {
                        playStreamPayload(payload)
                    }
                }
            } catch (ce: CancellationException) {
                stageHintJob.cancel()
                throw ce
            } catch (t: Throwable) {
                stageHintJob.cancel()
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "Unable to resolve link"
                _ui.update {
                    it.copy(
                        linkPhase = LinkStatusPhase.FAILED,
                        linkStageLabel = "",
                        linkErrorReason = msg,
                        linkPayload = null
                    )
                }
            }
        }
    }

    private fun payloadErrorIfEmpty(rawUrl: String, payload: ResolvedStreamPayload): String? {
        if (payload.qualities.isNotEmpty() || payload.audioTracks.isNotEmpty()) return null
        if (!StreamPicker.isHttpUrl(rawUrl)) return "Invalid link"
        val reason = LinkRouter.classifyFailure(payload.attempts)
        return when (reason) {
            com.yplay.player.extract.ExtractFailureReason.NO_VIDEO_FOUND -> "No video found on this link"
            com.yplay.player.extract.ExtractFailureReason.SITE_BLOCKED -> "Site blocked extraction"
            com.yplay.player.extract.ExtractFailureReason.RATE_LIMITED -> "Rate limited (HTTP 429) — retry shortly"
            com.yplay.player.extract.ExtractFailureReason.NEEDS_SIGN_IN -> "Login required (Settings > Login & cookies)"
            com.yplay.player.extract.ExtractFailureReason.TIMEOUT -> "Extractor timed out"
            com.yplay.player.extract.ExtractFailureReason.UNSUPPORTED -> "Unsupported or protected stream"
            com.yplay.player.extract.ExtractFailureReason.NETWORK -> "Network connection failed"
            com.yplay.player.extract.ExtractFailureReason.INVALID_URL -> "Paste a valid http:// or https:// link"
        }
    }

    fun saveFoundLinkToLibrary() {
        val p = _ui.value.linkPayload ?: return
        dataRepo.saveStreamItem(
            MediaItemRecord(
                id = stableMediaId("st_", p.sourceUrl),
                title = p.title,
                subtitle = "${p.extractor} • ${p.uploader}",
                sourceUrl = p.sourceUrl,
                resolvedUrl = p.qualities.firstOrNull()?.url.orEmpty(),
                thumbUrl = p.thumbnail,
                durationSec = p.duration,
                isLocal = false
            )
        )
        showToast("Saved stream to Library")
    }

    fun playLocalVideo(entry: DeviceVideoEntry, allEntries: List<DeviceVideoEntry> = _ui.value.deviceVideos) {
        val list = if (allEntries.isEmpty()) listOf(entry) else allEntries
        val queue = list.map {
            PlayerQueueItem(
                id = it.id,
                title = it.title,
                subtitle = it.channel,
                sourceUrl = it.uri.toString(),
                durationSec = it.durationSec,
                isLocal = true,
                localUri = it.uri
            )
        }
        val idx = list.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
        startQueuePlayback(queue, idx)
    }

    fun playStreamUrl(url: String, titleHint: String = "") {
        val clean = url.trim()
        if (clean.isBlank()) return
        onLinkTextEdited(clean)
        _ui.update { it.copy(navTab = MainNavTab.STREAM) }
        analyzeAndOptionallyPlay(autoPlay = true)
    }

    fun playStreamPayload(
        payload: ResolvedStreamPayload,
        queueItems: List<PlayerQueueItem>? = null,
        initialIndex: Int = 0
    ) {
        val item = PlayerQueueItem(
            id = stableMediaId("st_", payload.sourceUrl),
            title = payload.title.ifBlank { "Stream" },
            subtitle = "${payload.extractor} • ${payload.uploader}".trim(' ', '•'),
            sourceUrl = payload.sourceUrl,
            thumbUrl = payload.thumbnail,
            durationSec = payload.duration,
            isLocal = false,
            isLive = payload.isLive,
            resolvedPayload = payload
        )
        val q = queueItems ?: listOf(item)
        startQueuePlayback(q, initialIndex.coerceIn(0, q.lastIndex))
    }

    fun startQueuePlayback(queue: List<PlayerQueueItem>, index: Int) {
        if (queue.isEmpty() || index !in queue.indices) return
        val item = queue[index]
        val s = settingsStore.current
        val resumeMs = if (s.autoResume && !item.isLive) {
            dataRepo.getResumePositionMs(item.id).takeIf { it > 0L }
                ?: dataRepo.getResumePositionMs("st_" + item.sourceUrl.hashCode().toString(16))
        } else 0L
        queueResolveJob?.cancel()
        activeResolveToken++
        lastSurfacedPlayerError = null
        mediaEngine.cancelPendingQualitySwitch()
        recordXiTrueCounterEvent(deltaTaps = 1)

        _ui.update {
            it.copy(
                queue = queue,
                queueIndex = index,
                isPlayerOpen = true,
                resolvingStream = !item.isLocal && item.resolvedPayload == null,
                resolvingError = "",
                hudLocked = false,
                abPhase = AbLoopPhase.OFF,
                abStartMs = 0L,
                abEndMs = 0L,
                availableSubtitles = item.resolvedPayload?.availableSubtitles.orEmpty(),
                selectedSubtitleUrl = item.resolvedPayload?.subtitle?.url.orEmpty(),
                hasSubtitlesTrack = item.resolvedPayload?.let { p -> p.availableSubtitles.isNotEmpty() || p.subtitle != null } ?: false,
                orientationMode = s.orientationMode,
                aspectMode = if (it.isPlayerOpen) {
                    it.aspectMode
                } else when (s.aspectMode) {
                    "fill" -> "cover"
                    "stretch" -> "fill"
                    else -> "contain"
                }
            )
        }

        host.setBackgroundPlay(s.backgroundPlay)
        mediaEngine.control("set_rate", s.defaultSpeed.toString())
        mediaEngine.control("set_fit", _ui.value.aspectMode)
        mediaEngine.setEmbeddedCaptionsEnabled(s.subtitlesEnabled)
        mediaEngine.setCrossfadeMultiplier(1.0f)
        mediaEngine.updateEqualizerDirect(s.eqEnabled, s.eqPreampDb, s.eqAutoHeadroom, s.eqBandsDb)

        if (item.isLocal) {
            _ui.update { it.copy(resolvingStream = false, resolvingError = "") }
            val uriStr = item.localUri?.toString() ?: item.sourceUrl
            val cand = MediaCandidate(
                url = uriStr,
                kind = MediaKind.VIDEO,
                mime = "video/*",
                score = 100,
                headers = emptyMap(),
                qualityLabel = "Local"
            )
            _ui.update {
                it.copy(
                    availableQualities = emptyList(),
                    availableSubtitles = emptyList(),
                    selectedSubtitleUrl = "",
                    selectedQualityId = "auto",
                    hasSubtitlesTrack = false
                )
            }
            mediaEngine.playCandidatesDirect(
                parsedCandidates = listOf(cand),
                initialIndex = 0,
                startPositionMs = resumeMs,
                isAudioOnly = false,
                live = false,
                resolveMs = 0L,
                cachedHit = true,
                sourceLabel = "Local"
            )
            recordHistoryIfAllowed(item, "Local")
            schedulePreResolveAndWarm(queue, index)
            return
        }

        val payload = item.resolvedPayload
        if (payload != null) {
            val audioOnly = s.audioOnlyOnMobileData && isMeteredConnection()
            val cands = payload.toMediaCandidates(audioOnly = audioOnly)
            if (cands.isNotEmpty()) {
                val chosen = choosePreferredCandidateIndex(payload, s)
                _ui.update {
                    it.copy(
                        audioOnly = audioOnly,
                        availableQualities = payload.qualities,
                        selectedQualityId = if (s.defaultQuality == "auto") "auto" else payload.qualities.getOrNull(chosen)?.id ?: "auto",
                        hasSubtitlesTrack = payload.availableSubtitles.isNotEmpty() || payload.subtitle != null
                    )
                }
                host.setAudioOnlyFlag(audioOnly)
                mediaEngine.playCandidatesDirect(
                    parsedCandidates = cands,
                    initialIndex = chosen,
                    startPositionMs = resumeMs,
                    isAudioOnly = audioOnly,
                    live = payload.isLive,
                    resolveMs = payload.resolveLatencyMs,
                    cachedHit = payload.cachedHit,
                    sourceLabel = payload.extractor
                )
                payload.subtitle?.takeIf { s.subtitlesEnabled }?.let { sub ->
                    mediaEngine.loadSubtitlesFromUrl(sub.url, sub.headers)
                } ?: mediaEngine.clearSubtitles()
                mediaEngine.setSubtitleOffsetMs(s.captionDelayMs)
                recordHistoryIfAllowed(item, payload.extractor)
                schedulePreResolveAndWarm(queue, index)
                return
            } else {
                // Stop infinite re-resolve loop when a cached payload has zero playable candidates.
                val reason = payloadErrorIfEmpty(item.sourceUrl, payload) ?: "No playable stream candidates found"
                _ui.update { it.copy(resolvingStream = false, resolvingError = reason) }
                showToast(reason)
                return
            }
        }

        // Lazy resolve on Dispatchers.IO so slow extractors never starve the 2-thread bgDispatcher.
        val token = activeResolveToken
        queueResolveJob = scope.launch {
            try {
                val resolved = withContext(Dispatchers.IO) {
                    streamResolver.resolve(
                        rawUrl = item.sourceUrl,
                        forceRefresh = false,
                        preferredClient = "auto",
                        serverMode = s.serverMode,
                        serverUrl = s.customServerUrl
                    )
                }
                if (token != activeResolveToken || _ui.value.activeItem?.id != item.id) return@launch
                val updated = item.copy(
                    title = resolved.title.ifBlank { item.title },
                    subtitle = "${resolved.extractor} • ${resolved.uploader}".trim(' ', '•'),
                    thumbUrl = resolved.thumbnail.ifBlank { item.thumbUrl },
                    durationSec = resolved.duration.takeIf { it > 0 } ?: item.durationSec,
                    isLive = resolved.isLive,
                    resolvedPayload = resolved
                )
                val newQueue = _ui.value.queue.toMutableList()
                if (index in newQueue.indices) newQueue[index] = updated
                _ui.update { it.copy(resolvingStream = false, resolvingError = "") }
                playStreamPayload(resolved, newQueue, index)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (token == activeResolveToken) {
                    val reason = t.message?.ifBlank { "Unable to resolve stream" } ?: "Unable to resolve stream"
                    _ui.update { it.copy(resolvingStream = false, resolvingError = reason) }
                    showToast(reason)
                }
            }
        }
    }

    private fun choosePreferredCandidateIndex(payload: ResolvedStreamPayload, s: YPlaySettings): Int {
        if (payload.qualities.isEmpty()) return 0
        val configuredQuality = s.defaultQuality.toIntOrNull()
        val effectiveCap = when {
            s.dataSaverMax480p && isMeteredConnection() -> 480
            configuredQuality != null -> configuredQuality
            else -> return payload.defaultQualityIndex.coerceIn(0, payload.qualities.lastIndex)
        }
        val underCap = payload.qualities.withIndex().filter { it.value.height in 1..effectiveCap }
        if (underCap.isEmpty()) return 0
        val targetCodec = s.preferredCodec.trim().lowercase()
        return underCap.maxWithOrNull(
            compareBy<IndexedValue<QualityChoice>>(
                { if (targetCodec != "auto" && it.value.codec.contains(targetCodec, true)) 1 else 0 },
                { if (s.prefer60fps && it.value.fps >= 50) 1 else 0 },
                { it.value.height }
            )
        )?.index ?: 0
    }

    private fun schedulePreResolveAndWarm(queue: List<PlayerQueueItem>, currentIndex: Int) {
        val st = settingsStore.current
        val count = st.preResolveCount.coerceIn(0, 3)
        if (count <= 0) return
        if (st.preResolveWifiOnly && isMeteredConnection()) return

        val nextItems = ((currentIndex + 1)..minOf(queue.lastIndex, currentIndex + count)).map { queue[it] }
        val httpUrls = nextItems.filter { !it.isLocal && it.resolvedPayload == null }.map { it.sourceUrl }
        if (httpUrls.isNotEmpty()) {
            streamResolver.preResolveQueue.enqueueNext(httpUrls, st.serverMode, st.customServerUrl)
        }
        val nextFirst = nextItems.firstOrNull() ?: return
        if (st.warmPlayerEnabled) {
            if (nextFirst.isLocal) {
                val u = nextFirst.localUri?.toString() ?: nextFirst.sourceUrl
                mediaEngine.prewarmNextCandidates(
                    listOf(MediaCandidate(u, MediaKind.VIDEO, "video/*", 100, emptyMap(), "Local"))
                )
            } else {
                nextFirst.resolvedPayload?.toMediaCandidates(false)?.let { cands ->
                    if (cands.isNotEmpty()) mediaEngine.prewarmNextCandidates(cands)
                }
            }
        }
    }

    fun selectQuality(choiceId: String) {
        val payload = _ui.value.activeItem?.resolvedPayload ?: return
        if (choiceId == "audio") {
            val audioCands = payload.toMediaCandidates(audioOnly = true)
            if (audioCands.isNotEmpty()) {
                _ui.update { it.copy(audioOnly = true, selectedQualityId = "audio") }
                host.setAudioOnlyFlag(true)
                mediaEngine.switchCandidatesSeamlessly(
                    newCandidates = audioCands,
                    targetIndex = 0,
                    label = "Audio",
                    isAudioOnly = true
                ) { ok, err ->
                    if (!ok && !err.isNullOrBlank()) showToast("Audio switch failed: $err")
                }
            }
            return
        }
        val cands = payload.toMediaCandidates(audioOnly = false)
        if (cands.isEmpty()) return
        val chosenQuality = if (choiceId == "auto") {
            payload.qualities.getOrNull(payload.defaultQualityIndex.coerceIn(0, (payload.qualities.size - 1).coerceAtLeast(0)))
        } else {
            payload.qualities.firstOrNull { it.id == choiceId }
        }
        val candIdx = if (chosenQuality == null) {
            0
        } else {
            cands.indexOfFirst { it.url == chosenQuality.url }.takeIf { it >= 0 } ?: 0
        }
        val targetLabel = chosenQuality?.label ?: "Auto"
        mediaEngine.switchCandidatesSeamlessly(
            newCandidates = cands,
            targetIndex = candIdx,
            label = targetLabel,
            isAudioOnly = false
        ) { ok, err ->
            if (ok) {
                _ui.update { it.copy(audioOnly = false, selectedQualityId = choiceId) }
                host.setAudioOnlyFlag(false)
            } else if (!err.isNullOrBlank()) {
                showToast("Quality switch skipped: $err")
            }
        }
    }

    fun toggleAudioOnly() {
        val next = !_ui.value.audioOnly
        val payload = _ui.value.activeItem?.resolvedPayload
        if (payload != null) {
            val cands = payload.toMediaCandidates(audioOnly = next)
            if (cands.isNotEmpty()) {
                _ui.update { it.copy(audioOnly = next) }
                host.setAudioOnlyFlag(next)
                mediaEngine.switchCandidatesSeamlessly(
                    newCandidates = cands,
                    targetIndex = 0,
                    label = if (next) "Audio" else (cands.firstOrNull()?.qualityLabel ?: "Video"),
                    isAudioOnly = next
                ) { _, _ -> }
                return
            }
        }
        _ui.update { it.copy(audioOnly = next) }
        host.setAudioOnlyFlag(next)
        mediaEngine.control("set_audio_only", next.toString())
    }

    fun cycleAspectMode() {
        val next = when (_ui.value.aspectMode) {
            "contain" -> "cover"
            "cover" -> "fill"
            else -> "contain"
        }
        _ui.update { it.copy(aspectMode = next) }
        mediaEngine.control("set_fit", next)
    }

    fun toggleFullscreen() {
        val snapshot = _ui.value
        if (!snapshot.isPlayerOpen || snapshot.activeItem == null || snapshot.isPipMode) return
        var nextFs = false
        var prefMode = snapshot.orientationMode
        _ui.update { cur ->
            if (!cur.isPlayerOpen || cur.activeItem == null || cur.isPipMode) {
                nextFs = false
                cur.copy(isFullscreen = false)
            } else {
                nextFs = !cur.isFullscreen
                prefMode = cur.orientationMode
                cur.copy(isFullscreen = nextFs)
            }
        }
        val mode = if (nextFs) {
            if (prefMode == "portrait") "portrait" else "landscape"
        } else {
            prefMode
        }
        host.applyFullscreen(nextFs, mode)
    }

    fun cycleAbLoop() {
        val curPos = playbackSnapshot.value.positionMs
        when (_ui.value.abPhase) {
            AbLoopPhase.OFF -> {
                _ui.update { it.copy(abPhase = AbLoopPhase.A_SET, abStartMs = curPos, abEndMs = 0L) }
                showToast("Loop point A set at ${formatMsBrief(curPos)}")
            }
            AbLoopPhase.A_SET -> {
                val a = _ui.value.abStartMs
                if (curPos <= a + 500L) {
                    showToast("Move past A to set loop point B")
                    return
                }
                _ui.update { it.copy(abPhase = AbLoopPhase.LOOP_ACTIVE, abEndMs = curPos) }
                showToast("A-B loop active")
                scope.launch(YPlayApplication.bgDispatcher) {
                    dataRepo.recordXiTrueAction(XiTrueActionType.AB_LOOP)
                }
            }
            AbLoopPhase.LOOP_ACTIVE -> {
                _ui.update { it.copy(abPhase = AbLoopPhase.OFF, abStartMs = 0L, abEndMs = 0L) }
                showToast("A-B loop cleared")
            }
        }
    }

    fun toggleShuffle() {
        val next = !_ui.value.shuffleEnabled
        _ui.update { it.copy(shuffleEnabled = next) }
        showToast(if (next) "Shuffle: On" else "Shuffle: Off")
    }

    fun cycleRepeatMode() {
        val next = when (_ui.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _ui.update { it.copy(repeatMode = next) }
        showToast(
            when (next) {
                RepeatMode.OFF -> "Repeat: Off"
                RepeatMode.ALL -> "Repeat: All queued"
                RepeatMode.ONE -> "Repeat: This track"
            }
        )
    }

    fun setSleepTimerPreset(minutes: Int?, endOfVideo: Boolean = false) {
        if (endOfVideo) {
            sleepTimerJob?.cancel()
            _ui.update { it.copy(sleepTotalMs = 0L, sleepRemainingMs = 0L, sleepEndOfVideo = true) }
            showToast("Pause after current video")
            return
        }
        _ui.update { it.copy(sleepEndOfVideo = false) }
        if (minutes == null || minutes <= 0) {
            sleepTimerJob?.cancel()
            _ui.update { it.copy(sleepTotalMs = 0L, sleepRemainingMs = 0L) }
            showToast("Sleep timer off")
            return
        }
        val totalMs = minutes * 60_000L
        val deadlineElapsedMs = SystemClock.elapsedRealtime() + totalMs
        sleepTimerJob?.cancel()
        _ui.update { it.copy(sleepTotalMs = totalMs, sleepRemainingMs = totalMs) }
        showToast("Sleep timer set for $minutes min")
        sleepTimerJob = scope.launch {
            while (isActive) {
                val rem = (deadlineElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                _ui.update { it.copy(sleepRemainingMs = rem) }
                if (rem <= 0L) break
                delay(minOf(1000L, rem))
            }
            if (isActive) {
                mediaEngine.control("pause")
                _ui.update { it.copy(sleepTotalMs = 0L, sleepRemainingMs = 0L) }
                showToast("Paused by sleep timer")
            }
        }
    }

    fun selectSubtitleChoice(choice: SubtitleChoice?) {
        if (choice == null) {
            settingsStore.update { it.copy(subtitlesEnabled = false) }
            mediaEngine.setEmbeddedCaptionsEnabled(false)
            mediaEngine.clearSubtitles()
            _ui.update { it.copy(selectedSubtitleUrl = "") }
            return
        }
        settingsStore.update { it.copy(subtitlesEnabled = true) }
        mediaEngine.setEmbeddedCaptionsEnabled(true)
        mediaEngine.loadSubtitlesFromUrl(choice.url, choice.headers)
        _ui.update { it.copy(selectedSubtitleUrl = choice.url, hasSubtitlesTrack = true) }
        showToast("Captions: ${choice.label.ifBlank { choice.lang }}")
    }

    fun toggleSleepTimer(minutes: Int? = null) {
        val active = _ui.value.sleepRemainingMs > 0L || _ui.value.sleepEndOfVideo
        if (minutes == null && active) {
            setSleepTimerPreset(null, endOfVideo = false)
        } else {
            setSleepTimerPreset(minutes ?: 15, endOfVideo = false)
        }
    }

    fun handlePlaybackCommand(cmd: String) {
        val snap = playbackSnapshot.value
        val curUrl = _ui.value.activeItem?.sourceUrl.orEmpty()
        val curTitle = _ui.value.activeItem?.title.orEmpty()
        when (cmd.lowercase()) {
            "play" -> {
                mediaEngine.control("play")
                twinsController.sendLocalSync("play", snap.positionMs, curUrl, curTitle, snap.playbackRate)
            }
            "pause" -> {
                mediaEngine.control("pause")
                twinsController.sendLocalSync("pause", snap.positionMs, curUrl, curTitle, snap.playbackRate)
            }
            "toggle" -> {
                mediaEngine.control("toggle")
                val nextAction = if (snap.isPlaying) "pause" else "play"
                twinsController.sendLocalSync(nextAction, snap.positionMs, curUrl, curTitle, snap.playbackRate)
            }
            "seek_back" -> {
                val deltaMs = settingsStore.current.doubleTapSkipSec * 1_000L
                mediaEngine.control("seek_by", "-${settingsStore.current.doubleTapSkipSec}")
                twinsController.sendLocalSync("seek", (snap.positionMs - deltaMs).coerceAtLeast(0L), curUrl, curTitle, snap.playbackRate)
            }
            "seek_fwd" -> {
                val deltaMs = settingsStore.current.doubleTapSkipSec * 1_000L
                mediaEngine.control("seek_by", settingsStore.current.doubleTapSkipSec.toString())
                twinsController.sendLocalSync("seek", (snap.positionMs + deltaMs).coerceAtLeast(0L), curUrl, curTitle, snap.playbackRate)
            }
            "next" -> playNextInQueue()
            "prev" -> playPrevInQueue()
            "close" -> closePlayerCompletely()
        }
    }

    fun playNextInQueue() {
        val cur = _ui.value
        if (cur.shuffleEnabled && cur.queue.size > 1) {
            val pool = cur.queue.indices.filter { it != cur.queueIndex }
            if (pool.isNotEmpty()) {
                startQueuePlayback(cur.queue, pool.random())
                return
            }
        }
        val nextIdx = cur.queueIndex + 1
        if (nextIdx in cur.queue.indices) {
            startQueuePlayback(cur.queue, nextIdx)
        } else if (cur.repeatMode == RepeatMode.ALL && cur.queue.isNotEmpty()) {
            startQueuePlayback(cur.queue, 0)
        }
    }

    fun playPrevInQueue() {
        val cur = _ui.value
        val prevIdx = cur.queueIndex - 1
        when {
            playbackSnapshot.value.positionMs > 4000L -> mediaEngine.control("seek_ms", "0")
            prevIdx in cur.queue.indices -> startQueuePlayback(cur.queue, prevIdx)
            cur.repeatMode == RepeatMode.ALL && cur.queue.isNotEmpty() -> startQueuePlayback(cur.queue, cur.queue.lastIndex)
            else -> mediaEngine.control("seek_ms", "0")
        }
    }

    fun reopenMinimizedPlayer() {
        if (_ui.value.activeItem == null) return
        _ui.update { it.copy(isPlayerOpen = true) }
    }

    fun minimizePlayer() {
        var wasFs = false
        saveCurrentWatchProgress()
        _ui.update { cur ->
            wasFs = cur.isFullscreen
            cur.copy(isPlayerOpen = false, isFullscreen = false)
        }
        host.exitFullscreenIfNeeded(wasFs)
    }

    fun closePlayerCompletely() {
        var wasFs = false
        queueResolveJob?.cancel()
        activeResolveToken++
        saveCurrentWatchProgress()
        sleepTimerJob?.cancel()
        mediaEngine.stopAndParkWarm()
        YPlayPlaybackService.stop(appContext)
        _ui.update { cur ->
            wasFs = cur.isFullscreen
            cur.copy(
                isPlayerOpen = false,
                isFullscreen = false,
                queue = emptyList(),
                queueIndex = -1,
                abPhase = AbLoopPhase.OFF,
                sleepTotalMs = 0L,
                sleepRemainingMs = 0L
            )
        }
        host.exitFullscreenIfNeeded(wasFs)
        host.updatePipParams(false, false, 16, 9)
    }

    fun ensureWindowedOrientation() {
        val cur = _ui.value
        if ((!cur.isPlayerOpen || cur.activeItem == null) && !cur.isPipMode) {
            var wasFs = false
            _ui.update { state ->
                wasFs = state.isFullscreen
                if (state.isFullscreen) state.copy(isFullscreen = false) else state
            }
            host.exitFullscreenIfNeeded(wasFs)
        }
    }

    fun onPipModeChanged(inPip: Boolean) {
        _ui.update { it.copy(isPipMode = inPip) }
        if (inPip) {
            scope.launch(YPlayApplication.bgDispatcher) {
                dataRepo.recordXiTrueAction(XiTrueActionType.PIP)
            }
        }
    }

    fun captureCurrentFrameToGallery() {
        val title = _ui.value.activeItem?.title ?: "YPlay"
        mediaEngine.captureFrameBitmapAsync { bmp ->
            if (bmp == null) {
                showToast("Play a video frame first to capture")
                return@captureFrameBitmapAsync
            }
            scope.launch(YPlayApplication.bgDispatcher) {
                val savedPath = saveBitmapToPictures(bmp, title)
                bmp.recycle()
                if (savedPath != null) {
                    dataRepo.recordXiTrueAction(XiTrueActionType.FRAME_CAPTURE)
                }
                withContext(Dispatchers.Main.immediate) {
                    showToast(savedPath?.let { "Saved frame to $it" } ?: "Unable to save frame")
                }
            }
        }
    }

    fun openDownloadSheet(item: PlayerQueueItem) {
        _ui.update { it.copy(showDownloadSheetFor = item) }
        if (!item.isLocal && item.resolvedPayload == null) {
            val st = settingsStore.current
            scope.launch(Dispatchers.IO) {
                val resolved = runCatching {
                    streamResolver.resolve(item.sourceUrl, serverMode = st.serverMode, serverUrl = st.customServerUrl)
                }.getOrNull() ?: return@launch
                withContext(Dispatchers.Main.immediate) {
                    val current = _ui.value.showDownloadSheetFor
                    if (current != null && current.id == item.id && current.resolvedPayload == null) {
                        _ui.update { it.copy(showDownloadSheetFor = current.copy(resolvedPayload = resolved)) }
                    }
                }
            }
        }
    }

    fun dismissDownloadSheet() {
        _ui.update { it.copy(showDownloadSheetFor = null) }
    }

    fun setShowServerPickerSheet(open: Boolean) {
        _ui.update { it.copy(showServerPickerSheet = open) }
    }

    fun startConfiguredDownload(
        item: PlayerQueueItem,
        formatOverride: String? = null,
        bitrateKbpsOverride: Int? = null,
        selectedQualityUrl: String? = null,
        selectedQualityAudioUrl: String? = null,
        selectedQualityIsHls: Boolean? = null,
        selectedQualityHeaders: Map<String, String> = emptyMap(),
        customFileName: String? = null,
        saveTargetOverride: String? = null,
        embedCoverOverride: Boolean? = null
    ) {
        val st = settingsStore.current
        val fmt = when (formatOverride ?: st.downloadFormat) {
            "mp3" -> "mp3"
            "opus" -> "opus"
            "m4a", "audio" -> "m4a"
            else -> "mp4"
        }
        val isAudio = fmt != "mp4"
        val bitrate = bitrateKbpsOverride ?: st.downloadAudioBitrateKbps
        val saveTarget = saveTargetOverride ?: st.downloadSaveTarget
        val embedCover = embedCoverOverride ?: st.embedCoverArt
        scope.launch(Dispatchers.IO) {
            val payload = item.resolvedPayload ?: runCatching {
                streamResolver.resolve(item.sourceUrl, serverMode = st.serverMode, serverUrl = st.customServerUrl)
            }.getOrNull()
            if (payload == null) {
                withContext(Dispatchers.Main.immediate) { showToast("Resolve stream before downloading") }
                return@launch
            }
            val q = if (!selectedQualityUrl.isNullOrBlank()) {
                payload.qualities.firstOrNull { it.url == selectedQualityUrl }
            } else null
            val chosenQ = q ?: payload.qualities.firstOrNull()
            val a = payload.audioTracks.firstOrNull()
            val vUrl = selectedQualityUrl?.ifBlank { null } ?: chosenQ?.url ?: a?.url
            if (vUrl.isNullOrBlank()) {
                withContext(Dispatchers.Main.immediate) { showToast("No downloadable stream URL found") }
                return@launch
            }
            val pairedAudio = selectedQualityAudioUrl?.takeIf { it.isNotBlank() }
                ?: chosenQ?.audioUrl?.takeIf { it.isNotBlank() }
                ?: if (isAudio || chosenQ == null || !chosenQ.hasAudio) a?.url else null
            val mergedHeaders = when {
                selectedQualityHeaders.isNotEmpty() -> selectedQualityHeaders
                !chosenQ?.headers.isNullOrEmpty() -> chosenQ?.headers ?: emptyMap()
                !a?.headers.isNullOrEmpty() -> a?.headers ?: emptyMap()
                else -> mediaEngine.getActiveCandidateHeaders()
            }
            val audioHdrs = a?.headers?.takeIf { it.isNotEmpty() } ?: mergedHeaders
            val finalName = MediaDownloadHelpers.sanitizeFileName(
                customFileName?.takeIf { it.isNotBlank() } ?: payload.title.ifBlank { item.title }
            )
            downloadRepo.enqueue(
                spec = DownloadRequestSpec(
                    id = item.id,
                    mode = if (isAudio) "audio" else "video",
                    format = fmt,
                    audioBitrateKbps = bitrate,
                    videoUrl = vUrl,
                    audioUrl = pairedAudio,
                    isHls = selectedQualityIsHls ?: (chosenQ?.type == "hls"),
                    fileName = finalName,
                    saveTarget = saveTarget,
                    customTreeUri = st.customDownloadTreeUri.takeIf { it.isNotBlank() },
                    embedCover = embedCover,
                    thumbnailUrl = payload.thumbnail.ifBlank { item.thumbUrl },
                    metadataTitle = finalName,
                    metadataArtist = payload.uploader,
                    headers = mergedHeaders,
                    audioHeaders = audioHdrs,
                    hasEmbeddedAudio = (chosenQ?.hasAudio == true && pairedAudio == null)
                ),
                sourceUrl = item.sourceUrl
            )
            withContext(Dispatchers.Main.immediate) { showToast("Download queued (${fmt.uppercase()})") }
        }
    }

    fun downloadActiveOrItem(item: PlayerQueueItem, modeOverride: String? = null) {
        if (modeOverride != null) {
            startConfiguredDownload(item, formatOverride = modeOverride)
        } else {
            openDownloadSheet(item)
        }
    }

    fun importYouTubePlaylist(playlistUrl: String) {
        val clean = playlistUrl.trim()
        if (clean.isBlank()) return
        _ui.update { it.copy(playlistImportBusy = true) }
        scope.launch(Dispatchers.IO) {
            try {
                if (SpotifyPlaylistImporter.isSpotifyUrl(clean)) {
                    val matched = SpotifyPlaylistImporter.importAndMatchYouTube(clean, limit = 30)
                    val pl = dataRepo.createPlaylist(matched.playlistTitle, matched.playlistUrl)
                    val entries = matched.items.mapIndexed { idx, t ->
                        PlaylistEntryRecord(
                            playlistId = pl.id,
                            position = idx,
                            mediaId = stableMediaId("ytp_", t.url),
                            title = t.title,
                            subtitle = t.uploader,
                            sourceUrl = t.url,
                            thumbUrl = t.thumbnailUrl,
                            durationSec = t.durationSec,
                            isLocal = false
                        )
                    }
                    dataRepo.replacePlaylistEntries(pl.id, entries)
                    withContext(Dispatchers.Main.immediate) {
                        _ui.update { it.copy(playlistImportBusy = false) }
                        showToast("Matched '${matched.playlistTitle}' (${entries.size} tracks)")
                    }
                } else {
                    val page = YouTubePlaylistImporter.fetchPage(clean, limit = 30)
                    val pl = dataRepo.createPlaylist(page.playlistTitle, page.playlistUrl)
                    val entries = page.items.mapIndexed { idx, t ->
                        PlaylistEntryRecord(
                            playlistId = pl.id,
                            position = idx,
                            mediaId = stableMediaId("ytp_", t.url),
                            title = t.title,
                            subtitle = t.uploader,
                            sourceUrl = t.url,
                            thumbUrl = t.thumbnailUrl,
                            durationSec = t.durationSec,
                            isLocal = false
                        )
                    }
                    dataRepo.replacePlaylistEntries(pl.id, entries)
                    withContext(Dispatchers.Main.immediate) {
                        _ui.update { it.copy(playlistImportBusy = false) }
                        showToast("Imported '${page.playlistTitle}' (${entries.size} tracks)")
                    }
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main.immediate) {
                    _ui.update { it.copy(playlistImportBusy = false) }
                    showToast("Playlist import failed: ${t.message ?: "error"}")
                }
            }
        }
    }

    fun syncPlaylistFromSourceUrl(playlist: PlaylistRecord) {
        val url = playlist.sourceUrl.trim()
        if (!StreamPicker.isHttpUrl(url)) {
            showToast("Playlist has no remote URL to refresh")
            return
        }
        _ui.update { it.copy(playlistImportBusy = true) }
        scope.launch(Dispatchers.IO) {
            try {
                val entries = if (SpotifyPlaylistImporter.isSpotifyUrl(url)) {
                    val matched = SpotifyPlaylistImporter.importAndMatchYouTube(url, limit = 30)
                    matched.items.mapIndexed { idx, t ->
                        PlaylistEntryRecord(
                            playlistId = playlist.id,
                            position = idx,
                            mediaId = stableMediaId("ytp_", t.url),
                            title = t.title,
                            subtitle = t.uploader,
                            sourceUrl = t.url,
                            thumbUrl = t.thumbnailUrl,
                            durationSec = t.durationSec,
                            isLocal = false
                        )
                    }
                } else {
                    val page = YouTubePlaylistImporter.fetchPage(url, limit = 30)
                    page.items.mapIndexed { idx, t ->
                        PlaylistEntryRecord(
                            playlistId = playlist.id,
                            position = idx,
                            mediaId = stableMediaId("ytp_", t.url),
                            title = t.title,
                            subtitle = t.uploader,
                            sourceUrl = t.url,
                            thumbUrl = t.thumbnailUrl,
                            durationSec = t.durationSec,
                            isLocal = false
                        )
                    }
                }
                dataRepo.replacePlaylistEntries(playlist.id, entries)
                withContext(Dispatchers.Main.immediate) {
                    _ui.update { it.copy(playlistImportBusy = false) }
                    showToast("Synced '${playlist.name}' (${entries.size} items)")
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main.immediate) {
                    _ui.update { it.copy(playlistImportBusy = false) }
                    showToast("Refresh failed: ${t.message ?: "error"}")
                }
            }
        }
    }

    fun loadYouTubeFeed(
        category: YtFeedCategory = _ui.value.ytFeedCategory,
        forceRefresh: Boolean = false
    ) {
        val region = settingsStore.current.effectiveCountryCode()
        val lang = settingsStore.current.contentLanguage
        val cached = if (!forceRefresh) YouTubeFeedRepository.getCached(region, lang, category) else null
        _ui.update {
            it.copy(
                ytFeedCategory = category,
                ytFeedLoading = cached == null,
                ytFeedItems = cached ?: if (it.ytFeedCategory == category) it.ytFeedItems else emptyList(),
                ytFeedError = "",
                ytFeedRegion = region
            )
        }
        if (cached != null) return
        ytFeedJob?.cancel()
        ytFeedJob = scope.launch(Dispatchers.IO) {
            try {
                val items = if (category == YtFeedCategory.FOR_YOU) {
                    val seeds = buildList {
                        searchHistory.value.take(3).forEach { add(it) }
                        recentStreams.value
                            .filter { it.sourceUrl.contains("youtube", true) || it.sourceUrl.contains("youtu.be", true) }
                            .take(4)
                            .forEach { rec ->
                                val cleanTitle = rec.title.substringBefore('|').substringBefore('-').trim()
                                if (cleanTitle.length in 3..42) add(cleanTitle)
                            }
                    }
                    val watched = recentStreams.value.map { it.sourceUrl }.toSet()
                    YouTubeFeedRepository.fetchPersonalizedFeed(
                        region = region,
                        lang = lang,
                        seedQueries = seeds,
                        excludeUrls = watched,
                        limit = 24,
                        forceRefresh = forceRefresh
                    )
                } else {
                    YouTubeFeedRepository.fetchFeed(
                        region = region,
                        lang = lang,
                        category = category,
                        limit = 24,
                        forceRefresh = forceRefresh
                    )
                }
                withContext(Dispatchers.Main.immediate) {
                    _ui.update {
                        it.copy(
                            ytFeedLoading = false,
                            ytFeedItems = items,
                            ytFeedError = if (items.isEmpty()) "No feed entries for $region" else ""
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                withContext(Dispatchers.Main.immediate) {
                    _ui.update {
                        it.copy(
                            ytFeedLoading = false,
                            ytFeedError = t.message?.ifBlank { "Unable to load feed" } ?: "Unable to load feed"
                        )
                    }
                }
            }
        }
    }

    fun queueItemForFeedEntry(entry: YtFeedVideo): PlayerQueueItem {
        return PlayerQueueItem(
            id = stableMediaId("ytf_", entry.url),
            title = entry.title,
            subtitle = entry.channel.ifBlank { "YouTube" },
            sourceUrl = entry.url,
            thumbUrl = entry.thumbUrl,
            durationSec = entry.durationSec,
            isLocal = false,
            isLive = entry.isLive
        )
    }

    fun playYouTubeFeedEntry(entry: YtFeedVideo, allEntries: List<YtFeedVideo>) {
        val queue = allEntries.map(::queueItemForFeedEntry)
        val idx = allEntries.indexOfFirst { it.url == entry.url }.coerceAtLeast(0)
        startQueuePlayback(queue, idx)
    }

    fun updateDiscoverQuery(query: String, immediate: Boolean = false) {
        _ui.update { it.copy(discoverQuery = query) }
        val clean = query.trim()
        discoverJob?.cancel()
        if (clean.isBlank()) {
            _ui.update {
                it.copy(
                    discoverLoading = false,
                    discoverError = "",
                    discoverResults = emptyList()
                )
            }
            return
        }
        _ui.update { it.copy(discoverLoading = true, discoverError = "") }
        discoverJob = scope.launch(Dispatchers.IO) {
            if (!immediate) delay(300L)
            try {
                val region = settingsStore.current.effectiveCountryCode()
                val items = YouTubeFeedRepository.searchVideos(
                    query = clean,
                    region = region,
                    lang = settingsStore.current.contentLanguage,
                    limit = 24
                )
                withContext(Dispatchers.Main.immediate) {
                    if (_ui.value.discoverQuery.trim() == clean) {
                        _ui.update {
                            it.copy(
                                discoverLoading = false,
                                discoverResults = items,
                                discoverError = ""
                            )
                        }
                    }
                }
                dataRepo.recordXiTrueAction(XiTrueActionType.SEARCH)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                withContext(Dispatchers.Main.immediate) {
                    if (_ui.value.discoverQuery.trim() == clean) {
                        _ui.update {
                            it.copy(
                                discoverLoading = false,
                                discoverError = t.message?.ifBlank { "Unable to search YouTube" } ?: "Unable to search YouTube"
                            )
                        }
                    }
                }
            }
        }
    }

    fun clearDiscoverSearch() {
        updateDiscoverQuery("")
    }

    fun handleIncomingShareOrView(url: String?, localEntry: DeviceVideoEntry?) {
        if (localEntry != null) {
            playLocalVideo(localEntry)
            return
        }
        val clean = url?.trim().orEmpty()
        if (!StreamPicker.isHttpUrl(clean)) return
        _ui.update {
            it.copy(
                pendingShareUrl = clean,
                pendingSharePayload = null,
                shareAnalyzing = true,
                shareError = ""
            )
        }
        shareAnalyzeJob?.cancel()
        shareAnalyzeJob = scope.launch(Dispatchers.IO) {
            val st = settingsStore.current
            try {
                val payload = streamResolver.resolve(clean, serverMode = st.serverMode, serverUrl = st.customServerUrl)
                val err = payloadErrorIfEmpty(clean, payload).orEmpty()
                withContext(Dispatchers.Main.immediate) {
                    _ui.update {
                        it.copy(
                            pendingSharePayload = if (err.isEmpty()) payload else null,
                            shareAnalyzing = false,
                            shareError = err
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message?.ifBlank { "Unable to resolve link" } ?: "Unable to resolve link"
                withContext(Dispatchers.Main.immediate) {
                    _ui.update { it.copy(pendingSharePayload = null, shareAnalyzing = false, shareError = msg) }
                }
            }
        }
    }

    fun dismissShareSheet() {
        shareAnalyzeJob?.cancel()
        _ui.update {
            it.copy(
                pendingShareUrl = null,
                pendingSharePayload = null,
                shareAnalyzing = false,
                shareError = ""
            )
        }
    }

    fun syncExtensionRepo(rawUrl: String) {
        val url = rawUrl.trim()
        if (!StreamPicker.isHttpUrl(url)) return
        scope.launch(Dispatchers.IO) {
            val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(url)?.second.orEmpty()
            val itemsArr = JSONArray()
            var repoName = Uri.parse(url).host ?: "Repo"
            var repoDesc = ""
            if (fetched.trim().startsWith("{")) {
                runCatching {
                    val obj = JSONObject(fetched)
                    repoName = obj.optString("name", repoName).ifBlank { repoName }
                    repoDesc = obj.optString("description", "")
                    val flatArr = obj.optJSONArray("streams") ?: obj.optJSONArray("items") ?: obj.optJSONArray("entries")
                    if (flatArr != null) {
                        for (i in 0 until flatArr.length()) itemsArr.put(flatArr.get(i))
                    }
                    // Support yplay-repo-v1 nested "playlists" schema
                    val nestedPl = obj.optJSONArray("playlists")
                    if (nestedPl != null) {
                        for (pIdx in 0 until nestedPl.length()) {
                            val plObj = nestedPl.optJSONObject(pIdx) ?: continue
                            val plTitle = plObj.optString("title", plObj.optString("name", ""))
                            val plUrl = plObj.optString("url", "")
                            val plItems = plObj.optJSONArray("items") ?: plObj.optJSONArray("entries")
                            if (plItems != null && plItems.length() > 0) {
                                for (j in 0 until plItems.length()) itemsArr.put(plItems.get(j))
                            } else if (StreamPicker.isHttpUrl(plUrl)) {
                                itemsArr.put(JSONObject().apply {
                                    put("title", plTitle.ifBlank { "Playlist" })
                                    put("url", plUrl)
                                })
                            }
                        }
                    }
                }
            } else if (fetched.contains("#EXTM3U", ignoreCase = true)) {
                repoName = "M3U List"
                var lastName = "Stream"
                fetched.lineSequence().forEach { line ->
                    val tr = line.trim()
                    if (tr.startsWith("#EXTINF", true)) {
                        lastName = tr.substringAfter(',', "Stream").trim()
                    } else if (StreamPicker.isHttpUrl(tr)) {
                        itemsArr.put(JSONObject().apply {
                            put("title", lastName)
                            put("url", tr)
                        })
                    }
                }
            }
            dataRepo.upsertRepo(
                ExtensionRepoRecord(
                    url = url,
                    name = repoName,
                    description = repoDesc,
                    enabled = true,
                    itemsJson = itemsArr.toString(),
                    syncedAt = System.currentTimeMillis()
                )
            )
            withContext(Dispatchers.Main.immediate) {
                showToast("Synced $repoName (${itemsArr.length()} items)")
            }
        }
    }

    fun runDeveloperExtractorTest(testUrl: String) {
        val url = testUrl.trim()
        if (url.isBlank()) return
        _ui.update { it.copy(extractorTesting = true, extractorTestOutput = "Resolving $url...") }
        scope.launch(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            val st = settingsStore.current
            val out = runCatching {
                val p = streamResolver.resolve(url, forceRefresh = true, serverMode = st.serverMode, serverUrl = st.customServerUrl)
                val dt = System.currentTimeMillis() - t0
                buildString {
                    appendLine("Title: ${p.title}")
                    appendLine("Extractor: ${p.extractor} (${dt}ms)")
                    appendLine("Qualities (${p.qualities.size}): ${p.qualities.take(4).joinToString { it.label }}")
                    appendLine("Audio (${p.audioTracks.size}): ${p.audioTracks.take(3).joinToString { it.label }}")
                    appendLine("Subtitles: ${p.subtitle?.lang ?: "none"}")
                    if (p.attempts.isNotEmpty()) {
                        appendLine("Attempts:")
                        p.attempts.forEach { a -> appendLine(" - ${a.plugin}: ok=${a.ok} ${a.elapsedMs}ms ${a.reason}") }
                    }
                }
            }.getOrElse { "Error: ${it.message}" }
            _ui.update { it.copy(extractorTesting = false, extractorTestOutput = out) }
            refreshResolverAndCacheStats()
        }
    }

    fun clearAllCaches() {
        scope.launch(YPlayApplication.bgDispatcher) {
            streamResolver.clearStreamCaches()
            NativeMediaCache.clear(appContext)
            SharedHttpClient.instance.clearHttpCache()
            DeviceMediaScanner.clearThumbCache()
            WebpThumbnailCache.clear(appContext)
            refreshResolverAndCacheStats()
            withContext(Dispatchers.Main.immediate) { showToast("Cleared media, WebP thumbnail & stream caches") }
        }
    }

    fun refreshResolverAndCacheStats() {
        scope.launch(YPlayApplication.bgDispatcher) {
            val health = streamResolver.getHealth()
            val nativeBytes = NativeMediaCache.getStats(appContext).optLong("bytes", 0L)
            val streamEntries = streamResolver.getStreamCacheStats().entryCount
            _ui.update {
                it.copy(
                    resolverHealth = health,
                    nativeCacheBytes = nativeBytes,
                    streamCacheEntries = streamEntries
                )
            }
        }
    }

    fun checkYtdlpEngine() {
        _ui.update { it.copy(ytdlpStatusMessage = "Updating extractor binary...") }
        scope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val (status, ver) = streamResolver.updateYtDlp()
                "yt-dlp $status ($ver)"
            }.getOrElse { "Update skipped: ${it.message}" }
            _ui.update { it.copy(ytdlpStatusMessage = msg) }
            refreshResolverAndCacheStats()
        }
    }

    fun setLibraryTab(tab: LibraryFilterTab) {
        _ui.update { it.copy(libraryTab = tab, selectedFolder = null) }
    }

    fun toggleLibraryGridView() {
        _ui.update { it.copy(libraryGridView = !it.libraryGridView) }
    }

    fun setSelectedFolder(folder: String?) {
        _ui.update { it.copy(selectedFolder = folder) }
    }

    fun setSearchQuery(q: String) {
        _ui.update { it.copy(searchQuery = q) }
    }

    fun setSearchTab(t: SearchFilterTab) {
        _ui.update { it.copy(searchTab = t) }
    }

    fun setHudLocked(locked: Boolean) {
        _ui.update { it.copy(hudLocked = locked) }
    }

    fun setOrientationMode(mode: String) {
        _ui.update { it.copy(orientationMode = mode) }
        settingsStore.update { it.copy(orientationMode = mode) }
        val cur = _ui.value
        if (cur.isPlayerOpen && cur.isFullscreen) {
            host.applyFullscreen(true, mode)
        } else if (!cur.isPipMode) {
            host.exitFullscreenIfNeeded(false)
        }
    }

    fun setShowQualitySheet(open: Boolean) {
        _ui.update { it.copy(showQualitySheet = open) }
    }

    fun setShowAudioEqSheet(open: Boolean) {
        _ui.update { it.copy(showAudioEqSheet = open) }
    }

    fun setShowSubtitlesSheet(open: Boolean) {
        _ui.update { it.copy(showSubtitlesSheet = open) }
    }

    fun setShowAboutDialog(open: Boolean) {
        _ui.update { it.copy(showAboutDialog = open) }
    }

    fun setShowXiTrueCard(open: Boolean) {
        _ui.update { it.copy(showXiTrueCard = open) }
    }

    fun setShowXiTrueScanner(open: Boolean) {
        _ui.update { it.copy(showXiTrueScanner = open) }
    }

    fun openIncomingXiTrueText(rawText: String, tempFilePath: String? = null) {
        if (twinsController.applyQrJoinPayload(rawText)) {
            _ui.update { it.copy(showXiTrueScanner = false, isPlayerOpen = false, subScreen = SubScreen.TWINS) }
            return
        }
        scope.launch(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val elapsedMs = SystemClock.elapsedRealtime()
            val clockValid = dataRepo.checkAndAdvanceMonotonicClock(nowMs, elapsedMs)
            val verdict = XiTrueCardEvaluator.evaluate(
                rawTokenOrHtml = rawText,
                nowEpochMs = nowMs,
                clockGuardValid = clockValid,
                isBurned = { cardId -> dataRepo.isCardBurned(cardId) }
            )
            withContext(Dispatchers.Main.immediate) {
                when (verdict) {
                    is XiTrueOpenVerdict.Valid -> {
                        _ui.update {
                            it.copy(
                                showXiTrueScanner = false,
                                showXiTrueViewer = true,
                                openedXtPayload = verdict.payload,
                                openedXtRefusal = null,
                                openedXtTempPath = tempFilePath
                            )
                        }
                    }
                    is XiTrueOpenVerdict.Refused -> {
                        if (!tempFilePath.isNullOrBlank()) {
                            runCatching { File(tempFilePath).delete() }
                        }
                        _ui.update {
                            it.copy(
                                showXiTrueScanner = false,
                                showXiTrueViewer = true,
                                openedXtPayload = null,
                                openedXtRefusal = verdict.message,
                                openedXtTempPath = null
                            )
                        }
                    }
                }
            }
        }
    }

    fun saveOpenedXtCardToCollection() {
        val payload = _ui.value.openedXtPayload ?: return
        scope.launch(YPlayApplication.bgDispatcher) {
            dataRepo.saveXtCardToCollection(
                XiTrueSavedCard(
                    cardId = payload.cardId,
                    ownerName = payload.ownerName,
                    rankName = payload.rankName,
                    rankScore = payload.rankScore,
                    payloadJson = payload.toJsonString(),
                    issuedAtMs = payload.issuedAtEpochMs,
                    savedAtMs = System.currentTimeMillis()
                )
            )
            withContext(Dispatchers.Main.immediate) {
                showToast("Saved ${payload.ownerName}'s XT Card to collection")
            }
        }
    }

    fun closeOpenedXtCardAndBurn() {
        val payload = _ui.value.openedXtPayload
        val tempPath = _ui.value.openedXtTempPath
        _ui.update {
            it.copy(
                showXiTrueViewer = false,
                openedXtPayload = null,
                openedXtRefusal = null,
                openedXtTempPath = null
            )
        }
        scope.launch(YPlayApplication.bgDispatcher) {
            if (payload != null) {
                val now = System.currentTimeMillis()
                val expiry = payload.expiresAtEpochMs.takeIf { it > 0L } ?: (now + 24L * 3600_000L)
                dataRepo.burnCard(payload.cardId, expiry, now)
            }
            if (!tempPath.isNullOrBlank()) {
                runCatching { File(tempPath).delete() }
            }
        }
    }

    fun buildXiTruePayload(summary: XiTrueSummary, expiryMode: XiTrueExpiryMode): XiTrueCardPayload {
        val nowMs = System.currentTimeMillis()
        val s = settingsStore.current
        return XiTrueCardPayload(
            version = XiTrueCardPayload.CURRENT_PAYLOAD_VERSION,
            cardId = "xt_" + UUID.randomUUID().toString().replace("-", "").take(12),
            ownerName = s.xitrueDisplayName.ifBlank { "Y Play User" },
            rankName = summary.rank.displayName,
            rankScore = summary.rankScore,
            totalMinutes = summary.totalMinutes,
            audioSharePct = summary.audioSharePct,
            streakDays = summary.streakDays,
            activeDays = summary.activeDaysCount,
            tapsCount = summary.tapsCount,
            topSources = summary.sourceShares.map { it.sourceName to it.percent.toFloat() },
            personaTitle = summary.personaTitle,
            skinId = s.selectedXtSkin,
            issuedAtEpochMs = nowMs,
            expiresAtEpochMs = nowMs + expiryMode.durationMs,
            expiryMode = expiryMode
        )
    }

    fun shareXiTrueCardHtml(summary: XiTrueSummary, expiryMode: XiTrueExpiryMode) {
        scope.launch(YPlayApplication.bgDispatcher) {
            val payload = buildXiTruePayload(summary, expiryMode)
            val htmlFile = XiTrueCardHtmlGenerator.writeShareHtmlTempFile(appContext, payload)
            dataRepo.recordXiTrueAction(XiTrueActionType.SHARE_XT)
            withContext(Dispatchers.Main.immediate) {
                host.shareHtmlFile("${payload.ownerName}'s XT Card", htmlFile)
            }
        }
    }

    private fun renderXiTruePictureBitmap(summary: XiTrueSummary, config: XiTrueShareConfig): Bitmap {
        val cur = settingsStore.current
        val resolvedConfig = if (config.profileHandle.isBlank() && cur.profileHandle.isNotBlank()) {
            config.copy(profileHandle = cur.profileHandle)
        } else config
        val avatarBmp = if (resolvedConfig.showDisplayName) {
            XiTrueSharePictureRenderer.decodeAvatarForCard(cur.profileAvatarPath)
        } else null
        val heatmap = XiTrueEngine.buildHeatmapGrid(dataRepo.xitrueBuckets.value, weeks = 34)
        return try {
            XiTrueSharePictureRenderer.renderBitmap(
                summary = summary,
                displayName = cur.xitrueDisplayName,
                config = resolvedConfig,
                avatarBitmap = avatarBmp,
                context = appContext,
                heatmapGrid = heatmap
            )
        } finally {
            avatarBmp?.recycle()
        }
    }

    fun shareXiTruePicture(summary: XiTrueSummary, config: XiTrueShareConfig) {
        scope.launch(YPlayApplication.bgDispatcher) {
            val bmp = renderXiTruePictureBitmap(summary, config)
            val pngFile = XiTrueSharePictureRenderer.writePngToShareCache(appContext, bmp)
            bmp.recycle()
            dataRepo.recordXiTrueAction(XiTrueActionType.SHARE_XT)
            withContext(Dispatchers.Main.immediate) {
                host.shareImageFile("Y Play XT Card", pngFile)
            }
        }
    }

    fun saveXiTruePictureToGallery(summary: XiTrueSummary, config: XiTrueShareConfig) {
        scope.launch(YPlayApplication.bgDispatcher) {
            val bmp = renderXiTruePictureBitmap(summary, config)
            val relPath = saveBitmapToPictures(bmp, "YPlay_XTCard")
            bmp.recycle()
            withContext(Dispatchers.Main.immediate) {
                showToast(if (relPath != null) "Saved to $relPath" else "Unable to save image")
            }
        }
    }

    fun setShowHoloDevOverlay(open: Boolean) {
        _ui.update { it.copy(showHoloDevOverlay = open) }
    }

    fun requestCameraPermission(onResult: (Boolean) -> Unit = {}) = host.requestCameraPermission(onResult)
    fun requestRecordAudioPermission(onResult: (Boolean) -> Unit = {}) = host.requestRecordAudioPermission(onResult)
    fun pickXiTrueFile() = host.pickXiTrueFile()

    fun setPlaylistPickerFor(item: PlayerQueueItem?) {
        _ui.update { it.copy(showPlaylistPickerFor = item) }
    }

    fun requestMediaPermission() = host.requestMediaPermission()
    fun launchVideoPicker() = host.pickLocalVideos()
    fun launchFolderPicker() = host.pickLocalFolder()
    fun launchSubtitlePicker() = host.pickSubtitleFile()
    fun launchDownloadFolderPicker() = host.pickDownloadFolder()
    fun enterPipMode() {
        val snap = playbackSnapshot.value
        host.enterPip(snap.isPlaying, snap.videoWidth, snap.videoHeight)
        scope.launch(YPlayApplication.bgDispatcher) {
            dataRepo.recordXiTrueAction(XiTrueActionType.PIP)
        }
    }
    fun copyText(label: String, text: String) {
        host.copyText(label, text)
        showToast("Copied $label")
    }
    fun shareItemLink(item: PlayerQueueItem) = host.shareTextLink(item.title, item.sourceUrl)
    fun openExternalLink(url: String, preferredPackage: String = "") = host.openExternalUrl(url, preferredPackage)

    fun setThemeMode(mode: String) {
        settingsStore.update { it.copy(themeMode = mode) }
    }

    fun showToast(msg: String) {
        _ui.update { it.copy(toastMessage = msg) }
        scope.launch {
            delay(2600)
            if (_ui.value.toastMessage == msg) _ui.update { it.copy(toastMessage = null) }
        }
    }

    fun dismissToast() {
        _ui.update { it.copy(toastMessage = null) }
    }

    private fun observePlaybackLoopAndService() {
        scope.launch {
            playbackSnapshot.collectLatest { snap ->
                val active = _ui.value.activeItem
                val s = settingsStore.current
                if (snap.lastError != lastSurfacedPlayerError) {
                    lastSurfacedPlayerError = snap.lastError
                    if (!snap.lastError.isNullOrBlank()) {
                        _ui.update { it.copy(resolvingStream = false, resolvingError = snap.lastError) }
                        showToast(snap.lastError)
                    } else if (!_ui.value.resolvingStream && _ui.value.resolvingError.isNotBlank()) {
                        _ui.update { it.copy(resolvingError = "") }
                    }
                }
                // Handle A-B loop repeat
                if (_ui.value.abPhase == AbLoopPhase.LOOP_ACTIVE && snap.isPlaying) {
                    val endMs = _ui.value.abEndMs
                    if (endMs > 0L && snap.positionMs >= endMs) {
                        mediaEngine.control("seek_ms", _ui.value.abStartMs.toString())
                    }
                }
                // Update PiP, anonymous XiTrue counters, crossfade, & foreground media notification
                if (active != null) {
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val crossfadeMs = if (_ui.value.audioOnly && s.audioCrossfadeSec > 0 && snap.durationMs > 8000L) {
                        (s.audioCrossfadeSec * 1000L).coerceIn(1500L, 8000L)
                    } else 0L
                    if (crossfadeMs > 0L && snap.isPlaying && snap.durationMs > crossfadeMs * 2L) {
                        val rem = (snap.durationMs - snap.positionMs).coerceAtLeast(0L)
                        val mult = when {
                            snap.positionMs < crossfadeMs -> (snap.positionMs.toFloat() / crossfadeMs.toFloat()).coerceIn(0.18f, 1f)
                            rem < crossfadeMs -> (rem.toFloat() / crossfadeMs.toFloat()).coerceIn(0.12f, 1f)
                            else -> 1.0f
                        }
                        mediaEngine.setCrossfadeMultiplier(mult)
                    } else {
                        mediaEngine.setCrossfadeMultiplier(1.0f)
                    }

                    val collectXiTrue = s.xitrueCollectionEnabled && !s.incognitoMode && !s.pauseWatchHistory
                    if (collectXiTrue) {
                        val playInc = if (snap.isPlaying && !xtWasPlaying) 1 else 0
                        val pauseInc = if (!snap.isPlaying && xtWasPlaying && snap.playbackState == androidx.media3.common.Player.STATE_READY) 1 else 0
                        xtWasPlaying = snap.isPlaying
                        if (snap.isPlaying) {
                            val streamVol = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1 }.getOrDefault(1)
                            val streamMuted = runCatching { audioManager?.isStreamMute(AudioManager.STREAM_MUSIC) ?: false }.getOrDefault(false)
                            val isAudible = !snap.isMuted && snap.playerVolume > 0.01f && !streamMuted && streamVol > 0
                            if (xtLastTickElapsedMs > 0L && isAudible) {
                                val dt = (nowElapsed - xtLastTickElapsedMs).coerceIn(0L, 5000L)
                                xtAccumulatedMs += dt
                                if (!_ui.value.isAppForeground) {
                                    xtAccumulatedBgMs += dt
                                }
                            }
                            xtLastTickElapsedMs = nowElapsed
                            val sessionInc = if (snap.playbackSessionId > 0L && xtSessionStartedId != snap.playbackSessionId) {
                                xtSessionStartedId = snap.playbackSessionId
                                1
                            } else 0
                            if (sessionInc > 0 && !active.isLocal) {
                                scope.launch(YPlayApplication.bgDispatcher) {
                                    dataRepo.recordXiTrueAction(XiTrueActionType.STREAM_LINK)
                                }
                            }
                            if (xtAccumulatedMs >= 15_000L || sessionInc > 0 || playInc > 0 || pauseInc > 0) {
                                val sec = (xtAccumulatedMs / 1000L).coerceAtLeast(0L)
                                val bgSec = (xtAccumulatedBgMs / 1000L).coerceAtLeast(0L)
                                if (sec > 0L) xtAccumulatedMs -= sec * 1000L
                                if (bgSec > 0L) xtAccumulatedBgMs -= bgSec * 1000L
                                val domain = XiTrueEngine.normalizeSourceLabel(
                                    sourceUrl = active.sourceUrl,
                                    extractorName = active.resolvedPayload?.extractor ?: snap.timings.sourceLabel,
                                    isLocal = active.isLocal
                                )
                                val audioFlag = _ui.value.audioOnly
                                scope.launch(YPlayApplication.bgDispatcher) {
                                    dataRepo.recordXiTrueDelta(
                                        dayKey = XiTrueEngine.dayKeyFromMs(),
                                        sourceCategory = domain,
                                        deltaWatchSec = sec,
                                        isAudioOnly = audioFlag,
                                        deltaBgSec = bgSec,
                                        deltaPlays = sessionInc,
                                        deltaPauses = pauseInc
                                    )
                                }
                            }
                        } else {
                            if (pauseInc > 0) {
                                val domain = XiTrueEngine.normalizeSourceLabel(
                                    sourceUrl = active.sourceUrl,
                                    extractorName = active.resolvedPayload?.extractor ?: snap.timings.sourceLabel,
                                    isLocal = active.isLocal
                                )
                                val audioFlag = _ui.value.audioOnly
                                scope.launch(YPlayApplication.bgDispatcher) {
                                    dataRepo.recordXiTrueDelta(
                                        dayKey = XiTrueEngine.dayKeyFromMs(),
                                        sourceCategory = domain,
                                        isAudioOnly = audioFlag,
                                        deltaPauses = pauseInc
                                    )
                                }
                            }
                            xtLastTickElapsedMs = 0L
                        }
                    } else {
                        xtWasPlaying = false
                        xtLastTickElapsedMs = 0L
                        xtAccumulatedMs = 0L
                        xtAccumulatedBgMs = 0L
                    }

                    val inPlayer = _ui.value.isPlayerOpen || snap.isPlaying
                    val pipKey = "$inPlayer|${snap.isPlaying}|${snap.videoWidth}|${snap.videoHeight}"
                    if (pipKey != lastPipState) {
                        lastPipState = pipKey
                        host.updatePipParams(inPlayer, snap.isPlaying, snap.videoWidth, snap.videoHeight)
                    }
                    val hasNextQueue = _ui.value.queueIndex + 1 in _ui.value.queue.indices ||
                        (_ui.value.repeatMode == RepeatMode.ALL && _ui.value.queue.size > 1)
                    val hasPrevQueue = _ui.value.queueIndex - 1 in _ui.value.queue.indices ||
                        (_ui.value.repeatMode == RepeatMode.ALL && _ui.value.queue.size > 1)
                    if (s.notifPlaybackControls && (snap.isPlaying || serviceStarted)) {
                        val svcKey = "${active.id}|${snap.isPlaying}|${snap.durationMs}|$hasNextQueue|$hasPrevQueue|${_ui.value.audioOnly}|${s.notifLockScreen}"
                        if (svcKey != lastServiceSyncState || (nowElapsed - lastServiceSyncElapsedMs) >= 5000L) {
                            lastServiceSyncState = svcKey
                            lastServiceSyncElapsedMs = nowElapsed
                            serviceStarted = true
                            YPlayPlaybackService.update(
                                context = appContext,
                                title = active.title,
                                subtitle = active.subtitle,
                                playing = snap.isPlaying,
                                posMs = snap.positionMs,
                                durMs = snap.durationMs,
                                thumbUrl = active.thumbUrl,
                                sourceUrl = active.sourceUrl,
                                isLocal = active.isLocal,
                                hasNext = hasNextQueue,
                                hasPrev = hasPrevQueue,
                                audioOnly = _ui.value.audioOnly,
                                allowLockScreen = s.notifLockScreen
                            )
                        }
                    }
                    // Throttled progress save every 3s
                    if (snap.positionMs > 2000L && kotlin.math.abs(snap.positionMs - lastSavedPosMs) >= 3000L) {
                        lastSavedPosMs = snap.positionMs
                        saveCurrentWatchProgress(snap)
                    }
                    // Handle Repeat-One, Sleep-at-End, Auto-Next & Repeat-All cleanly
                    if (snap.playbackState == androidx.media3.common.Player.STATE_ENDED &&
                        snap.playbackSessionId > 0L &&
                        snap.playbackSessionId != handledEndedSessionId
                    ) {
                        handledEndedSessionId = snap.playbackSessionId
                        if (collectXiTrue) {
                            val domain = XiTrueEngine.normalizeSourceLabel(
                                sourceUrl = active.sourceUrl,
                                extractorName = active.resolvedPayload?.extractor ?: snap.timings.sourceLabel,
                                isLocal = active.isLocal
                            )
                            val remSec = (xtAccumulatedMs / 1000L).coerceAtLeast(0L)
                            val remBg = (xtAccumulatedBgMs / 1000L).coerceAtLeast(0L)
                            xtAccumulatedMs = 0L
                            xtAccumulatedBgMs = 0L
                            xtLastTickElapsedMs = 0L
                            val audioFlag = _ui.value.audioOnly
                            scope.launch(YPlayApplication.bgDispatcher) {
                                dataRepo.recordXiTrueDelta(
                                    dayKey = XiTrueEngine.dayKeyFromMs(),
                                    sourceCategory = domain,
                                    deltaWatchSec = remSec,
                                    isAudioOnly = audioFlag,
                                    deltaBgSec = remBg,
                                    deltaCompleted = 1
                                )
                            }
                        }
                        when {
                            _ui.value.repeatMode == RepeatMode.ONE -> {
                                mediaEngine.control("seek_ms", "0")
                                mediaEngine.control("play")
                            }
                            _ui.value.sleepEndOfVideo -> {
                                _ui.update { it.copy(sleepEndOfVideo = false) }
                                mediaEngine.control("pause")
                                showToast("Paused at end of video")
                            }
                            s.autoNext && hasNextQueue -> {
                                playNextInQueue()
                            }
                            _ui.value.repeatMode == RepeatMode.ALL && _ui.value.queue.isNotEmpty() -> {
                                startQueuePlayback(_ui.value.queue, 0)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun saveCurrentWatchProgress(snap: NativePlaybackSnapshot = playbackSnapshot.value) {
        val active = _ui.value.activeItem ?: return
        val s = settingsStore.current
        if (s.incognitoMode || s.pauseWatchHistory || active.isLive) return
        val dur = snap.durationMs.takeIf { it > 0L } ?: (active.durationSec * 1000L)
        dataRepo.upsertWatchProgress(
            WatchProgressRecord(
                mediaId = active.id,
                title = active.title,
                subtitle = active.subtitle,
                sourceUrl = active.sourceUrl,
                thumbUrl = active.thumbUrl,
                positionMs = snap.positionMs,
                durationMs = dur,
                isLocal = active.isLocal,
                isLive = active.isLive
            )
        )
    }

    private fun recordHistoryIfAllowed(item: PlayerQueueItem, extractorName: String) {
        val s = settingsStore.current
        if (s.incognitoMode || s.pauseWatchHistory) return
        if (!item.isLocal) {
            dataRepo.recordStreamPlay(
                RecentStreamRecord(
                    id = item.id,
                    title = item.title,
                    sourceUrl = item.sourceUrl,
                    extractorName = extractorName,
                    thumbUrl = item.thumbUrl,
                    durationSec = item.durationSec,
                    isLive = item.isLive
                )
            )
        }
    }

    private fun isMeteredConnection(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun saveBitmapToPictures(bmp: Bitmap, rawTitle: String): String? {
        return runCatching {
            val safe = rawTitle.replace(Regex("""[^a-zA-Z0-9._-]+"""), "_").trim('_').take(40).ifBlank { "YPlay" }
            val filename = "${safe}_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/YPlay")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            resolver.openOutputStream(uri)?.use { it.write(baos.toByteArray()) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Pictures/YPlay/$filename"
        }.getOrNull()
    }

    private fun formatMsBrief(ms: Long): String {
        val sec = (ms / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(sec / 60L, sec % 60L)
    }

    fun recordXiTrueCounterEvent(deltaTaps: Int = 0) {
        val s = settingsStore.current
        if (!s.xitrueCollectionEnabled || s.incognitoMode || s.pauseWatchHistory) return
        val active = _ui.value.activeItem
        val domain = if (active != null) {
            XiTrueEngine.normalizeSourceLabel(
                sourceUrl = active.sourceUrl,
                extractorName = active.resolvedPayload?.extractor.orEmpty(),
                isLocal = active.isLocal
            )
        } else {
            "App"
        }
        val audioFlag = _ui.value.audioOnly
        scope.launch(YPlayApplication.bgDispatcher) {
            dataRepo.recordXiTrueDelta(
                dayKey = XiTrueEngine.dayKeyFromMs(),
                sourceCategory = domain,
                isAudioOnly = audioFlag,
                deltaTaps = deltaTaps
            )
        }
    }

    fun updateEqLive(
        enabled: Boolean,
        preampDb: Float,
        autoHeadroom: Boolean,
        bandsDb: List<Int>
    ) {
        mediaEngine.updateEqualizerDirect(enabled, preampDb, autoHeadroom, bandsDb)
    }

    fun commitEqSettings(mutator: YPlaySettings.() -> YPlaySettings) {
        val next = settingsStore.update(mutator)
        mediaEngine.updateEqualizerDirect(
            enabled = next.eqEnabled,
            preampDb = next.eqPreampDb,
            autoHeadroom = next.eqAutoHeadroom,
            bandsDb = next.eqBandsDb
        )
        if (next.eqEnabled) {
            scope.launch(YPlayApplication.bgDispatcher) {
                dataRepo.recordXiTrueAction(XiTrueActionType.EQ)
            }
        }
    }

    fun saveCustomEqPreset(preampDb: Float, bandsDb: List<Int>) {
        val cleanPre = preampDb.coerceIn(-12f, 12f)
        val cleanBands = YPlaySettings.migrateOrClampEqBands(bandsDb)
        val next = settingsStore.update {
            it.copy(
                eqPreset = "custom",
                eqPreampDb = cleanPre,
                eqBandsDb = cleanBands,
                eqCustomPreampDb = cleanPre,
                eqCustomBandsDb = cleanBands
            )
        }
        mediaEngine.updateEqualizerDirect(
            enabled = next.eqEnabled,
            preampDb = next.eqPreampDb,
            autoHeadroom = next.eqAutoHeadroom,
            bandsDb = next.eqBandsDb
        )
        showToast("Saved Custom EQ preset")
    }

    fun updateProfileIdentity(displayName: String, handle: String) {
        val cleanName = displayName.trim().take(28).ifBlank { "Y Play User" }
        val cleanHandle = handle.trim().let { raw ->
            if (raw.isBlank()) "" else if (raw.startsWith("@")) raw.take(24) else "@${raw.take(23)}"
        }
        settingsStore.update { it.copy(xitrueDisplayName = cleanName, profileHandle = cleanHandle) }
        showToast("Profile updated")
    }

    fun saveProfileAvatarUri(sourceUri: Uri) {
        scope.launch(YPlayApplication.bgDispatcher) {
            val savedPath = runCatching {
                val resolver = appContext.contentResolver
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 256)
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = resolver.openInputStream(sourceUri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                } ?: return@runCatching null
                val outFile = java.io.File(appContext.filesDir, "profile_avatar.jpg")
                java.io.FileOutputStream(outFile).use { fos ->
                    decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                }
                decoded.recycle()
                outFile.absolutePath
            }.getOrNull()

            if (!savedPath.isNullOrBlank()) {
                settingsStore.update { it.copy(profileAvatarPath = savedPath) }
                showToast("Avatar saved offline")
            } else {
                showToast("Could not read selected image")
            }
        }
    }

    fun clearProfileAvatar() {
        val existing = settingsStore.current.profileAvatarPath
        if (existing.isNotBlank()) {
            runCatching { java.io.File(existing).delete() }
        }
        settingsStore.update { it.copy(profileAvatarPath = "") }
        showToast("Avatar cleared")
    }

    private fun stableMediaId(prefix: String, raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.take(6).joinToString("") { "%02x".format(it) }
        return "$prefix$hex"
    }
}
