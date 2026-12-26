package com.yplay.player.ui

import com.yplay.player.BuildConfig
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.extract.DeviceTierProfile
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.ui.components.ServerBackendPickerSheet
import com.yplay.player.ui.components.YMiniPlayerBar
import com.yplay.player.ui.components.YTopChromeBar
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.LocalForceReducedMotion
import com.yplay.player.ui.icons.LocalYPlayAmbientEffectsActive
import com.yplay.player.ui.icons.LocalYPlayHapticsEnabled
import com.yplay.player.ui.icons.LocalYPlayMotionMode
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.ui.icons.NavPillBar
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
import com.yplay.player.ui.icons.readSystemAnimatorScale
import com.yplay.player.ui.screens.DownloadConfigSheetHost
import com.yplay.player.ui.screens.DownloadsScreen
import com.yplay.player.ui.screens.HoloDevCardOverlayHost
import com.yplay.player.ui.screens.HomeScreen
import com.yplay.player.ui.screens.LibraryScreen
import com.yplay.player.ui.screens.PlayerScreen
import com.yplay.player.ui.screens.PlaylistPickerDialogHost
import com.yplay.player.ui.screens.PlaylistsScreen
import com.yplay.player.ui.screens.SearchScreen
import com.yplay.player.ui.screens.SettingsScreen
import com.yplay.player.ui.screens.ShareSheetHost
import com.yplay.player.ui.screens.StreamScreen
import com.yplay.player.ui.screens.UpdateSheetHost
import com.yplay.player.ui.screens.UserProfileScreen
import com.yplay.player.ui.screens.XiTrueCardSheetHost
import com.yplay.player.ui.screens.XtTopPlayedPreview
import com.yplay.player.ui.screens.YouTubeFeedScreen
import com.yplay.player.ui.state.SettingsSubPage
import com.yplay.player.ui.state.SubScreen
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.FixedScale
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YPlayAuroraSurface
import com.yplay.player.ui.theme.YPlayTheme
import com.yplay.player.ui.theme.YTokens
import com.yplay.player.xitrue.XiTrueCardViewerScreen
import com.yplay.player.xitrue.XiTrueQrScannerScreen

@Immutable
private data class RootNavTarget(
    val tab: MainNavTab,
    val sub: SubScreen,
    val settingsSub: SettingsSubPage
) {
    val routeKey: String
        get() = when (tab) {
            MainNavTab.HOME -> "home/${sub.name}"
            MainNavTab.STREAM -> "stream/${sub.name}"
            MainNavTab.SETTINGS -> "settings/${settingsSub.name}"
        }

    val depth: Int
        get() = when (tab) {
            MainNavTab.SETTINGS -> if (settingsSub == SettingsSubPage.ROOT) 0 else 1
            MainNavTab.HOME, MainNavTab.STREAM -> when (sub) {
                SubScreen.NONE -> 0
                SubScreen.PLAYLIST_DETAIL -> 2
                else -> 1
            }
        }
}

@Composable
fun MainComposeRoot(
    controller: YPlayController,
    mediaEngine: NativeMediaEngine,
    onApplySystemBars: (Boolean) -> Unit,
    onRequestInstallPermission: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by controller.settings.collectAsState()
    val ui by controller.ui.collectAsState()
    val watchProgress by controller.watchProgress.collectAsState()
    val recentStreams by controller.recentStreams.collectAsState()
    val savedStreams by controller.savedStreams.collectAsState()
    val playlists by controller.playlists.collectAsState()
    val searchHistory by controller.searchHistory.collectAsState()
    val xitrueBuckets by controller.xitrueBuckets.collectAsState()
    val xitrueProfile by controller.xitrueProfile.collectAsState()
    val savedXtCards by controller.savedXtCards.collectAsState()
    val diagnostics by controller.diagnostics.collectAsState()
    val downloadJobs by controller.downloadJobs.collectAsState()
    val cookieStatuses by controller.cookieStatuses.collectAsState()
    val lastBackupMs by controller.lastBackupMs.collectAsState()
    val updateState by controller.updateState.collectAsState()
    // Collect structural status cleanly so 250-500ms position ticks never recompose MainComposeRoot
    val playbackStatus by controller.playbackStatus.collectAsState()

    val effectivePerf = remember(settings.perfMode) {
        DeviceTierProfile.resolvePerfMode(settings.perfMode, context)
    }
    val isLowRamOrHeap = remember(context) {
        val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val lowRam = am?.isLowRamDevice == true
        val lowHeap = Runtime.getRuntime().maxMemory() <= 256L * 1024L * 1024L
        lowRam || lowHeap
    }
    val liteSurface = effectivePerf == "lite" ||
        isLowRamOrHeap ||
        (Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU && effectivePerf != "balanced_high")
    val liteBackdrop = effectivePerf == "lite" || isLowRamOrHeap || Build.VERSION.SDK_INT <= Build.VERSION_CODES.R

    var systemAnimatorReduced by remember {
        mutableStateOf(readSystemAnimatorScale(context) <= 0f)
    }
    DisposableEffect(context, lifecycleOwner) {
        val resolver = context.contentResolver
        val handler = Handler(Looper.getMainLooper())
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                systemAnimatorReduced = readSystemAnimatorScale(context) <= 0f
            }
        }
        runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                obs
            )
        }
        val lcObs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) {
                systemAnimatorReduced = readSystemAnimatorScale(context) <= 0f
            }
        }
        lifecycleOwner.lifecycle.addObserver(lcObs)
        onDispose {
            runCatching { resolver.unregisterContentObserver(obs) }
            lifecycleOwner.lifecycle.removeObserver(lcObs)
        }
    }

    val xitrueSummary = remember(xitrueBuckets, xitrueProfile, playlists.size, downloadJobs) {
        XiTrueEngine.computeSummary(
            buckets = xitrueBuckets,
            offlineVaultCount = downloadJobs.count { it.phase == DownloadMorphPhase.DONE },
            playlistsCount = playlists.size,
            profileState = xitrueProfile
        )
    }
    val topPlayedPreview = remember(watchProgress, recentStreams, settings.incognitoMode) {
        if (settings.incognitoMode) {
            null
        } else {
            val topProg = watchProgress.maxByOrNull { it.positionMs }
            when {
                topProg != null -> XtTopPlayedPreview(
                    title = topProg.title,
                    sourceUrl = topProg.sourceUrl,
                    thumbUrl = topProg.thumbUrl,
                    isLocal = topProg.isLocal
                )
                recentStreams.isNotEmpty() -> {
                    val rec = recentStreams.first()
                    XtTopPlayedPreview(
                        title = rec.title,
                        sourceUrl = rec.sourceUrl,
                        thumbUrl = rec.thumbUrl,
                        isLocal = false
                    )
                }
                else -> null
            }
        }
    }

    val isMono = settings.themeMode == "mono"
    val isDark = when (settings.themeMode) {
        "light" -> false
        "dark", "mono" -> true
        else -> isSystemInDarkTheme()
    }
    LaunchedEffect(isDark) {
        onApplySystemBars(isDark)
    }
    LaunchedEffect(ui.isPlayerOpen, ui.activeItem != null, ui.isPipMode) {
        if ((!ui.isPlayerOpen || ui.activeItem == null) && !ui.isPipMode) {
            controller.ensureWindowedOrientation()
        }
    }

    val forceReduced = systemAnimatorReduced || settings.motionMode.equals("off", ignoreCase = true)
    var isAppStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isAppStarted = true
                Lifecycle.Event.ON_STOP -> isAppStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val ambientEffectsActive = isAppStarted && !ui.isPlayerOpen && effectivePerf != "lite" && !forceReduced

    // Single authoritative Back owner cleanly synchronized with ViewModel stacks (no NavHost BackHandler trap)
    val canPopInternal = ui.isPlayerOpen ||
        ui.hasTabBackStack ||
        ui.showXiTrueViewer || ui.showXiTrueScanner ||
        ui.pendingShareUrl != null ||
        ui.subScreen != SubScreen.NONE ||
        (ui.navTab == MainNavTab.HOME && ui.discoverQuery.isNotBlank()) ||
        (ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT) ||
        ui.showQualitySheet || ui.showAudioEqSheet || ui.showSubtitlesSheet ||
        ui.showAboutDialog || ui.showXiTrueCard || ui.showHoloDevOverlay ||
        ui.showPlaylistPickerFor != null ||
        ui.showDownloadSheetFor != null || ui.showServerPickerSheet
    BackHandler(enabled = canPopInternal) {
        controller.handleBackPressed()
    }

    FixedScale(uiScalePreset = settings.uiScalePreset, isPipMode = ui.isPipMode) {
        CompositionLocalProvider(
            LocalForceReducedMotion provides forceReduced,
            LocalYPlayMotionMode provides settings.motionMode,
            LocalYPlayHapticsEnabled provides settings.hapticFeedback,
            LocalYPlayAmbientEffectsActive provides ambientEffectsActive
        ) {
            YPlayTheme(
                darkTheme = isDark,
                monochromeTheme = isMono,
                accentColor = settings.accentComposeColor(),
                liteSurface = liteSurface
            ) {
                val palette = LocalYPlayPalette.current
                val twinsStep by controller.twinsController.screenStep.collectAsState()
                var showFirstRunOnboarding by remember { mutableStateOf(!controller.settingsStore.isOnboardingDone()) }
                var showDownloadsPopover by remember { mutableStateOf(false) }
                var ytSearchOpen by remember { mutableStateOf(false) }
                val activeDlJobs = remember(downloadJobs) {
                    downloadJobs.filter { it.phase != DownloadMorphPhase.DONE }
                }
                val avgDlFraction = remember(activeDlJobs) {
                    val known = activeDlJobs.map { it.progressPct }.filter { it >= 0 }
                    if (known.isEmpty()) 0f else (known.average().toFloat() / 100f).coerceIn(0f, 1f)
                }
                val isFullBleedSub = showFirstRunOnboarding ||
                    ui.subScreen == SubScreen.ONBOARDING
                val hideNavPill = isFullBleedSub ||
                    (ui.subScreen == SubScreen.TWINS && twinsStep == com.yplay.player.twins.TwinsScreenStep.CREATE)

                YPlayAuroraSurface(animated = false, liteBackdrop = liteBackdrop) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (showFirstRunOnboarding) {
                            com.yplay.player.ui.components.YOnboardingScreen(
                                versionLabel = "v${BuildConfig.VERSION_NAME}",
                                dnsStatusLabel = com.yplay.player.extractor.YPlayDnsCatalog.infoFor(settings.dnsMode, settings.customDnsHost).displayName,
                                onGetStarted = {
                                    controller.settingsStore.markOnboardingDone()
                                    showFirstRunOnboarding = false
                                }
                            )
                        } else {
                        // Main tabbed workspace (centered cleanly up to 480dp on tablets & foldables)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .displayCutoutPadding(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = YTokens.TabletMaxWidth)
                            ) {
                                val chromeBack: (() -> Unit)? = when {
                                    ui.subScreen != SubScreen.NONE -> { -> controller.handleBackPressed() }
                                    ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT -> { -> controller.handleBackPressed() }
                                    else -> null
                                }
                                val isSettingsRoot = ui.subScreen == SubScreen.NONE &&
                                    ui.navTab == MainNavTab.SETTINGS &&
                                    ui.settingsSubPage == SettingsSubPage.ROOT
                                val chromeTitle = when {
                                    ui.subScreen == SubScreen.LIBRARY -> "Library"
                                    ui.subScreen == SubScreen.PLAYLISTS -> "Playlists"
                                    ui.subScreen == SubScreen.PLAYLIST_DETAIL -> "Playlist"
                                    ui.subScreen == SubScreen.DOWNLOADS -> "Downloads"
                                    ui.subScreen == SubScreen.SEARCH -> "Search"
                                    ui.subScreen == SubScreen.YT_FEED -> "YouTube"
                                    ui.subScreen == SubScreen.PROFILE -> "My Profile"
                                    ui.subScreen == SubScreen.TWINS -> "TWINS"
                                    ui.subScreen == SubScreen.ONBOARDING -> "Welcome"
                                    ui.subScreen == SubScreen.HELP_REPORTS -> "Help & Reports"
                                    ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT -> ui.settingsSubPage.title
                                    isSettingsRoot -> "Settings"
                                    else -> "YPLAY"
                                }
                                val twinsState by controller.twinsController.roomState.collectAsState()
                                if (!isFullBleedSub) {
                                YTopChromeBar(
                                    title = chromeTitle,
                                    isDarkTheme = isDark,
                                    onToggleTheme = {
                                        val nextMode = when (settings.themeMode) {
                                            "dark" -> "light"
                                            "light" -> "mono"
                                            else -> "dark"
                                        }
                                        controller.setThemeMode(nextMode)
                                    },
                                    onOpenSearch = {
                                        if (ui.subScreen == SubScreen.YT_FEED) {
                                            ytSearchOpen = !ytSearchOpen
                                            if (!ytSearchOpen) controller.clearDiscoverSearch()
                                        } else {
                                            controller.openSubScreen(SubScreen.SEARCH)
                                        }
                                    },
                                    onOpenDownloads = { showDownloadsPopover = !showDownloadsPopover },
                                    onOpenDocs = { controller.openSettingsSubPage(SettingsSubPage.DOCS) },
                                    onOpenSettingsDeveloper = { controller.openSettingsSubPage(SettingsSubPage.DEVELOPER) },
                                    onOpenInfo = { controller.setShowHoloDevOverlay(true) },
                                    onCheckUpdates = { controller.updateManager.checkManually() },
                                    onOpenProfile = { controller.openSubScreen(SubScreen.PROFILE) },
                                    onOpenTwins = { controller.openSubScreen(SubScreen.TWINS) },
                                    twinsActiveCount = if (twinsState.active) twinsState.peerCount else 0,
                                    showTwinsButton = false,
                                    profileDisplayName = settings.xitrueDisplayName,
                                    profileAvatarPath = settings.profileAvatarPath,
                                    showProfileButton = false,
                                    showInfoButton = ui.navTab == MainNavTab.SETTINGS,
                                    showDownloadsButton = ui.subScreen != SubScreen.YT_FEED,
                                    downloadProgressFraction = avgDlFraction,
                                    hasActiveDownloads = activeDlJobs.isNotEmpty(),
                                    showSearch = false,
                                    showSearchOnSub = ui.subScreen == SubScreen.YT_FEED,
                                    showMoreButton = false,
                                    showLogoWhenRoot = !isSettingsRoot && ui.subScreen == SubScreen.NONE,
                                    onBack = chromeBack
                                )
                                com.yplay.player.ui.components.YDownloadsPopover(
                                    visible = showDownloadsPopover,
                                    jobs = downloadJobs,
                                    onOpenAll = { controller.openSubScreen(SubScreen.DOWNLOADS) },
                                    onDismiss = { showDownloadsPopover = false }
                                )
                                }

                                // Bottom clearance = nav overlay height (108dp) + 16dp gap (+ mini player when docked)
                                val bottomPad = PaddingValues(
                                    bottom = if (ui.activeItem != null && !ui.isPlayerOpen) 188.dp else 124.dp
                                )

                                val saveableStateHolder = rememberSaveableStateHolder()
                                val targetScreen = RootNavTarget(ui.navTab, ui.subScreen, ui.settingsSubPage)
                                val navSlideSpec = if (forceReduced || effectivePerf == "lite") {
                                    snap<IntOffset>()
                                } else {
                                    androidx.compose.animation.core.spring(dampingRatio = 0.88f, stiffness = 460f)
                                }
                                val navFadeSpec = if (forceReduced || effectivePerf == "lite") {
                                    snap<Float>()
                                } else {
                                    androidx.compose.animation.core.tween(durationMillis = 155)
                                }

                                Box(modifier = Modifier.weight(1f)) {
                                    AnimatedContent(
                                        targetState = targetScreen,
                                        transitionSpec = {
                                            if (forceReduced || effectivePerf == "lite") {
                                                fadeIn(snap()) togetherWith fadeOut(snap())
                                            } else if (ui.navDirection > 0) {
                                                (slideInHorizontally(navSlideSpec) { it / 5 } + fadeIn(navFadeSpec)) togetherWith
                                                    (slideOutHorizontally(navSlideSpec) { -it / 7 } + fadeOut(navFadeSpec))
                                            } else if (ui.navDirection < 0) {
                                                (slideInHorizontally(navSlideSpec) { -it / 5 } + fadeIn(navFadeSpec)) togetherWith
                                                    (slideOutHorizontally(navSlideSpec) { it / 5 } + fadeOut(navFadeSpec))
                                            } else if (targetState.tab != initialState.tab) {
                                                fadeIn(navFadeSpec) togetherWith fadeOut(navFadeSpec)
                                            } else if (targetState.depth >= initialState.depth) {
                                                (slideInHorizontally(navSlideSpec) { it / 5 } + fadeIn(navFadeSpec)) togetherWith
                                                    (slideOutHorizontally(navSlideSpec) { -it / 7 } + fadeOut(navFadeSpec))
                                            } else {
                                                (slideInHorizontally(navSlideSpec) { -it / 5 } + fadeIn(navFadeSpec)) togetherWith
                                                    (slideOutHorizontally(navSlideSpec) { it / 5 } + fadeOut(navFadeSpec))
                                            }
                                        },
                                        contentKey = { it.routeKey },
                                        label = "rootScreenTransition"
                                    ) { navTarget ->
                                        saveableStateHolder.SaveableStateProvider(navTarget.routeKey) {
                                            when (navTarget.tab) {
                                                MainNavTab.HOME -> when (navTarget.sub) {
                                                    SubScreen.LIBRARY -> LibraryScreen(
                                                        ui = ui,
                                                        savedStreams = savedStreams,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.PLAYLISTS, SubScreen.PLAYLIST_DETAIL -> PlaylistsScreen(
                                                        ui = ui,
                                                        playlists = playlists,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.DOWNLOADS -> DownloadsScreen(
                                                        settings = settings,
                                                        downloadJobs = downloadJobs,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.SEARCH -> SearchScreen(
                                                        ui = ui,
                                                        recentStreams = recentStreams,
                                                        playlists = playlists,
                                                        searchHistory = searchHistory,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.YT_FEED -> YouTubeFeedScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        controller = controller,
                                                        bottomPadding = bottomPad,
                                                        searchExpanded = ytSearchOpen,
                                                        onCloseSearch = {
                                                            ytSearchOpen = false
                                                            controller.clearDiscoverSearch()
                                                        }
                                                    )
                                                    SubScreen.PROFILE -> UserProfileScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        xitrueSummary = xitrueSummary,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.TWINS -> com.yplay.player.twins.TwinsHubScreen(
                                                        twins = controller.twinsController,
                                                        settings = settings,
                                                        activeMediaUrl = ui.activeItem?.sourceUrl.orEmpty(),
                                                        activeMediaTitle = ui.activeItem?.title.orEmpty(),
                                                        onOpenQrScanner = { controller.setShowXiTrueScanner(true) },
                                                        onOpenPlayerWithChat = {
                                                            controller.twinsController.setChatDrawerOpen(true)
                                                            if (ui.activeItem != null) {
                                                                controller.reopenMinimizedPlayer()
                                                            } else {
                                                                controller.showToast("Play a video to open chat")
                                                            }
                                                        },
                                                        onCopyText = { label, text -> controller.copyText(label, text) },
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.ONBOARDING -> com.yplay.player.ui.components.YOnboardingScreen(
                                                        versionLabel = "v${BuildConfig.VERSION_NAME}",
                                                        dnsStatusLabel = if (settings.dnsMode != "off") "DNS Active" else "System DNS",
                                                        onGetStarted = { controller.openSubScreen(SubScreen.NONE) }
                                                    )
                                                    SubScreen.HELP_REPORTS -> com.yplay.player.ui.components.YHelpReportsScreen(
                                                        versionLabel = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                                        dnsActive = settings.dnsMode != "off",
                                                        diagnosticsSummary = diagnostics.take(6).joinToString("\n") { it.summary },
                                                        onSubmitReport = {
                                                            controller.copyText("Diagnostics", diagnostics.take(12).joinToString("\n") { it.summary }.ifBlank { "No issues recorded" })
                                                        },
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.NONE -> HomeScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        watchProgress = watchProgress,
                                                        playlists = playlists,
                                                        downloadJobs = downloadJobs,
                                                        xitrueSummary = xitrueSummary,
                                                        controller = controller,
                                                        bottomPadding = bottomPad,
                                                        isCarouselActive = ui.isAppForeground &&
                                                            !ui.isPlayerOpen &&
                                                            ui.navTab == MainNavTab.HOME &&
                                                            ui.subScreen == SubScreen.NONE &&
                                                            !ui.showXiTrueCard &&
                                                            !ui.showHoloDevOverlay
                                                    )
                                                }

                                                MainNavTab.STREAM -> when (navTarget.sub) {
                                                    SubScreen.LIBRARY -> LibraryScreen(
                                                        ui = ui,
                                                        savedStreams = savedStreams,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.PLAYLISTS, SubScreen.PLAYLIST_DETAIL -> PlaylistsScreen(
                                                        ui = ui,
                                                        playlists = playlists,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.DOWNLOADS -> DownloadsScreen(
                                                        settings = settings,
                                                        downloadJobs = downloadJobs,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.SEARCH -> SearchScreen(
                                                        ui = ui,
                                                        recentStreams = recentStreams,
                                                        playlists = playlists,
                                                        searchHistory = searchHistory,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.YT_FEED -> YouTubeFeedScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        controller = controller,
                                                        bottomPadding = bottomPad,
                                                        searchExpanded = ytSearchOpen,
                                                        onCloseSearch = {
                                                            ytSearchOpen = false
                                                            controller.clearDiscoverSearch()
                                                        }
                                                    )
                                                    SubScreen.PROFILE -> UserProfileScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        xitrueSummary = xitrueSummary,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.TWINS -> com.yplay.player.twins.TwinsHubScreen(
                                                        twins = controller.twinsController,
                                                        settings = settings,
                                                        activeMediaUrl = ui.activeItem?.sourceUrl.orEmpty(),
                                                        activeMediaTitle = ui.activeItem?.title.orEmpty(),
                                                        onOpenQrScanner = { controller.setShowXiTrueScanner(true) },
                                                        onOpenPlayerWithChat = {
                                                            controller.twinsController.setChatDrawerOpen(true)
                                                            if (ui.activeItem != null) {
                                                                controller.reopenMinimizedPlayer()
                                                            } else {
                                                                controller.showToast("Play a video to open chat")
                                                            }
                                                        },
                                                        onCopyText = { label, text -> controller.copyText(label, text) },
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.ONBOARDING -> com.yplay.player.ui.components.YOnboardingScreen(
                                                        versionLabel = "v${BuildConfig.VERSION_NAME}",
                                                        dnsStatusLabel = if (settings.dnsMode != "off") "DNS Active" else "System DNS",
                                                        onGetStarted = { controller.openSubScreen(SubScreen.NONE) }
                                                    )
                                                    SubScreen.HELP_REPORTS -> com.yplay.player.ui.components.YHelpReportsScreen(
                                                        versionLabel = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                                        dnsActive = settings.dnsMode != "off",
                                                        diagnosticsSummary = diagnostics.take(6).joinToString("\n") { it.summary },
                                                        onSubmitReport = {
                                                            controller.copyText("Diagnostics", diagnostics.take(12).joinToString("\n") { it.summary }.ifBlank { "No issues recorded" })
                                                        },
                                                        bottomPadding = bottomPad
                                                    )
                                                    SubScreen.NONE -> StreamScreen(
                                                        ui = ui,
                                                        settings = settings,
                                                        watchProgress = watchProgress,
                                                        recentStreams = recentStreams,
                                                        downloadJobs = downloadJobs,
                                                        controller = controller,
                                                        bottomPadding = bottomPad
                                                    )
                                                }

                                                MainNavTab.SETTINGS -> SettingsScreen(
                                                    ui = ui,
                                                    settings = settings,
                                                    cookieStatuses = cookieStatuses,
                                                    updateState = updateState,
                                                    playbackStatus = playbackStatus,
                                                    lastBackupMs = lastBackupMs,
                                                    xithruSummary = xitrueSummary,
                                                    diagnostics = diagnostics,
                                                    controller = controller,
                                                    bottomPadding = bottomPad
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Docked Mini Player + Floating Nav Pill
                        if (!ui.isPlayerOpen && !ui.showXiTrueScanner && !ui.showXiTrueViewer && !hideNavPill) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .height(if (ui.activeItem != null) 168.dp else 108.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                palette.bg.copy(alpha = 0.78f),
                                                palette.bg.copy(alpha = 0.96f)
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .widthIn(max = YTokens.TabletMaxWidth)
                                    .navigationBarsPadding()
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val active = ui.activeItem
                                val slideSpec = YSpring.adaptiveSpec<IntOffset>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                                val fadeSpec = YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                                AnimatedVisibility(
                                    visible = active != null && !ui.isPlayerOpen,
                                    enter = slideInVertically(animationSpec = slideSpec) { it / 2 } + fadeIn(animationSpec = fadeSpec),
                                    exit = slideOutVertically(animationSpec = slideSpec) { it / 2 } + fadeOut(animationSpec = fadeSpec)
                                ) {
                                    active?.let { item ->
                                        YMiniPlayerBar(
                                            title = item.title,
                                            subtitle = item.subtitle.ifBlank { if (item.isLocal) "Local" else "Stream" },
                                            isPlaying = playbackStatus.isPlaying,
                                            isLive = item.isLive || playbackStatus.isLive,
                                            sourceUrl = item.sourceUrl,
                                            thumbUrl = item.thumbUrl,
                                            isLocal = item.isLocal,
                                            snapshotFlow = controller.playbackSnapshot,
                                            onOpenPlayer = { controller.reopenMinimizedPlayer() },
                                            onTogglePlay = { mediaEngine.control("toggle") },
                                            onClose = { controller.closePlayerCompletely() }
                                        )
                                    }
                                }
                                NavPillBar(
                                    selectedTab = ui.navTab,
                                    onSelect = { tab -> controller.selectMainTab(tab) }
                                )
                            }
                        }

                        // Full Player Screen overlay (full screen edge-to-edge)
                        val playerSlideSpec = YSpring.adaptiveSpec<IntOffset>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                        val playerFadeSpec = YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                        AnimatedVisibility(
                            visible = ui.isPlayerOpen && ui.activeItem != null,
                            enter = slideInVertically(playerSlideSpec) { it / 2 } + fadeIn(playerFadeSpec),
                            exit = slideOutVertically(playerSlideSpec) { it / 2 } + fadeOut(playerFadeSpec)
                        ) {
                            PlayerScreen(
                                ui = ui,
                                settings = settings,
                                status = playbackStatus,
                                snapshotFlow = controller.playbackSnapshot,
                                downloadJobs = downloadJobs,
                                mediaEngine = mediaEngine,
                                controller = controller
                            )
                        }

                        // In-app XiTrue QR / File Scanner overlay
                        if (ui.showXiTrueScanner) {
                            XiTrueQrScannerScreen(
                                hasCameraPermission = ui.hasCameraPermission,
                                onRequestCameraPermission = { controller.requestCameraPermission() },
                                onPickImageOrHtmlFile = { controller.pickXiTrueFile() },
                                onQrDecoded = { raw -> controller.openIncomingXiTrueText(raw) },
                                onClose = { controller.setShowXiTrueScanner(false) }
                            )
                        }

                        // Locked offline WebView XT Card receiver viewer (FLAG_SECURE + burn on close)
                        if (ui.showXiTrueViewer) {
                            XiTrueCardViewerScreen(
                                payload = ui.openedXtPayload,
                                refusalMessage = ui.openedXtRefusal,
                                onSaveToCollection = { controller.saveOpenedXtCardToCollection() },
                                onCloseAndBurn = { controller.closeOpenedXtCardAndBurn() }
                            )
                        }

                        // Shared Modals & Bottom Sheets
                        UpdateSheetHost(
                            updateState = updateState,
                            controller = controller,
                            onRequestInstallPermission = onRequestInstallPermission
                        )
                        ShareSheetHost(
                            ui = ui,
                            controller = controller
                        )
                        DownloadConfigSheetHost(
                            ui = ui,
                            settings = settings,
                            controller = controller
                        )
                        if (ui.showServerPickerSheet) {
                            ServerBackendPickerSheet(
                                settings = settings,
                                onSelectMode = { mode -> controller.settingsStore.update { it.copy(serverMode = mode) } },
                                onUpdateUrl = { url -> controller.settingsStore.update { it.copy(customServerUrl = url) } },
                                onSelectDns = { dns -> controller.settingsStore.update { it.copy(dnsMode = dns) } },
                                onUpdateCustomDnsHost = { host -> controller.settingsStore.update { it.copy(customDnsHost = host) } },
                                onOpenStreamingSettings = { controller.openSettingsSubPage(SettingsSubPage.STREAMING) },
                                onDismiss = { controller.setShowServerPickerSheet(false) }
                            )
                        }
                        PlaylistPickerDialogHost(
                            ui = ui,
                            playlists = playlists,
                            controller = controller
                        )
                        XiTrueCardSheetHost(
                            visible = ui.showXiTrueCard,
                            summary = xitrueSummary,
                            settings = settings,
                            topPlayedItem = topPlayedPreview,
                            userIdTag = ui.userIdTag,
                            controller = controller,
                            onDismiss = { controller.setShowXiTrueCard(false) }
                        )
                        HoloDevCardOverlayHost(
                            visible = ui.showHoloDevOverlay,
                            bugCode = controller.diagnosticsManager.getDeviceBugCode(),
                            controller = controller,
                            onDismiss = { controller.setShowHoloDevOverlay(false) }
                        )

                        // Floating Toast Pill anchored at bottom safe zone so top chrome & Live Audio stage never overlap
                        ui.toastMessage?.let { msg ->
                            val toastBottomPad = when {
                                ui.isPlayerOpen -> 24.dp
                                ui.activeItem != null -> 166.dp
                                else -> 92.dp
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = toastBottomPad, start = 24.dp, end = 24.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceSolid)
                                    .border(1.dp, palette.accent.copy(alpha = 0.45f), CircleShape)
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        } // end !showFirstRunOnboarding
                    }
                }
            }
        }
    }
}
