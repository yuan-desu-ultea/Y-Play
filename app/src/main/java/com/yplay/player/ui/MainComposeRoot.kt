package com.yplay.player.ui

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.ui.components.ServerBackendPickerSheet
import com.yplay.player.ui.components.YMiniPlayerBar
import com.yplay.player.ui.components.YTopChromeBar
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.LocalForceReducedMotion
import com.yplay.player.ui.icons.LocalYPlayHapticsEnabled
import com.yplay.player.ui.icons.LocalYPlayMotionMode
import com.yplay.player.ui.icons.MainNavTab
import com.yplay.player.ui.icons.NavPillBar
import com.yplay.player.ui.icons.YSpring
import com.yplay.player.ui.icons.YSpringFeel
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
import com.yplay.player.ui.screens.XiTrueCardSheetHost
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

@Composable
fun MainComposeRoot(
    controller: YPlayController,
    mediaEngine: NativeMediaEngine,
    onApplySystemBars: (Boolean) -> Unit,
    onRequestInstallPermission: () -> Unit
) {
    val settings by controller.settings.collectAsState()
    val ui by controller.ui.collectAsState()
    val watchProgress by controller.watchProgress.collectAsState()
    val recentStreams by controller.recentStreams.collectAsState()
    val savedStreams by controller.savedStreams.collectAsState()
    val playlists by controller.playlists.collectAsState()
    val searchHistory by controller.searchHistory.collectAsState()
    val xitrueBuckets by controller.xitrueBuckets.collectAsState()
    val savedXtCards by controller.savedXtCards.collectAsState()
    val diagnostics by controller.diagnostics.collectAsState()
    val downloadJobs by controller.downloadJobs.collectAsState()
    val cookieStatuses by controller.cookieStatuses.collectAsState()
    val lastBackupMs by controller.lastBackupMs.collectAsState()
    val updateState by controller.updateState.collectAsState()
    val snap by controller.playbackSnapshot.collectAsState()

    val xitrueSummary = remember(xitrueBuckets, playlists.size, downloadJobs) {
        XiTrueEngine.computeSummary(
            buckets = xitrueBuckets,
            offlineVaultCount = downloadJobs.count { it.phase == DownloadMorphPhase.DONE },
            playlistsCount = playlists.size
        )
    }

    val isDark = when (settings.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    LaunchedEffect(isDark) {
        onApplySystemBars(isDark)
    }

    val forceReduced = settings.motionMode.equals("off", ignoreCase = true)

    BackHandler(
        enabled = ui.isPlayerOpen ||
            ui.showXiTrueViewer || ui.showXiTrueScanner ||
            ui.subScreen != SubScreen.NONE ||
            (ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT) ||
            ui.navTab != MainNavTab.STREAM ||
            ui.showQualitySheet || ui.showAudioEqSheet || ui.showSubtitlesSheet ||
            ui.showAboutDialog || ui.showXiTrueCard || ui.showHoloDevOverlay ||
            ui.showPlaylistPickerFor != null ||
            ui.showDownloadSheetFor != null || ui.showServerPickerSheet
    ) {
        controller.handleBackPressed()
    }

    FixedScale {
        CompositionLocalProvider(
            LocalForceReducedMotion provides forceReduced,
            LocalYPlayMotionMode provides settings.motionMode,
            LocalYPlayHapticsEnabled provides settings.hapticFeedback
        ) {
            YPlayTheme(
                darkTheme = isDark,
                accentColor = settings.accentComposeColor()
            ) {
                val palette = LocalYPlayPalette.current
                YPlayAuroraSurface(animated = !forceReduced && settings.perfMode != "lite") {
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                    ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT -> { -> controller.openSettingsSubPage(SettingsSubPage.ROOT) }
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
                                    ui.subScreen == SubScreen.YT_FEED -> "YT Feed"
                                    ui.navTab == MainNavTab.SETTINGS && ui.settingsSubPage != SettingsSubPage.ROOT -> ui.settingsSubPage.title
                                    isSettingsRoot -> "Settings"
                                    else -> "Y PLAY"
                                }
                                YTopChromeBar(
                                    title = chromeTitle,
                                    isDarkTheme = isDark,
                                    onToggleTheme = { controller.setThemeMode(if (isDark) "light" else "dark") },
                                    onOpenSearch = { controller.openSubScreen(SubScreen.SEARCH) },
                                    onOpenDownloads = { controller.openSubScreen(SubScreen.DOWNLOADS) },
                                    onOpenDocs = { controller.openSettingsSubPage(SettingsSubPage.DOCS) },
                                    onOpenSettingsDeveloper = { controller.openSettingsSubPage(SettingsSubPage.DEVELOPER) },
                                    onOpenInfo = { controller.setShowHoloDevOverlay(true) },
                                    onCheckUpdates = { controller.updateManager.checkManually() },
                                    showInfoButton = ui.navTab == MainNavTab.SETTINGS,
                                    showSearch = !isSettingsRoot && ui.subScreen != SubScreen.SEARCH,
                                    showLogoWhenRoot = !isSettingsRoot && ui.subScreen == SubScreen.NONE,
                                    onBack = chromeBack
                                )

                                // Bottom clearance = nav height (64 + 12) + 16dp gap (+ mini player when docked)
                                val bottomPad = PaddingValues(
                                    bottom = if (ui.activeItem != null && !ui.isPlayerOpen) 168.dp else 92.dp
                                )

                                Box(modifier = Modifier.weight(1f)) {
                                    AnimatedContent(
                                        targetState = Triple(ui.navTab, ui.subScreen, ui.settingsSubPage),
                                        transitionSpec = {
                                            if (forceReduced || settings.perfMode == "lite") {
                                                fadeIn(snap()) togetherWith fadeOut(snap())
                                            } else {
                                                val dir = when {
                                                    targetState.second != initialState.second ->
                                                        if (targetState.second != SubScreen.NONE) 1 else -1
                                                    targetState.third != initialState.third ->
                                                        if (targetState.third != SettingsSubPage.ROOT) 1 else -1
                                                    else -> targetState.first.ordinal.compareTo(initialState.first.ordinal)
                                                }.let { if (it == 0) 1 else it }
                                                val slideSpec = YSpring.adaptiveSpec<IntOffset>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                                                val fadeSpec = YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, settings.motionMode, forceReduced)
                                                (slideInHorizontally(slideSpec) { w -> (w / 4) * dir } + fadeIn(fadeSpec)) togetherWith
                                                    (slideOutHorizontally(slideSpec) { w -> -(w / 5) * dir } + fadeOut(fadeSpec))
                                            }
                                        },
                                        label = "mainScreenNav"
                                    ) { (tab, sub, _) ->
                                        when (sub) {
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
                                                bottomPadding = bottomPad
                                            )
                                            SubScreen.NONE -> when (tab) {
                                                MainNavTab.HOME -> HomeScreen(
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
                                                MainNavTab.STREAM -> StreamScreen(
                                                    ui = ui,
                                                    settings = settings,
                                                    watchProgress = watchProgress,
                                                    recentStreams = recentStreams,
                                                    downloadJobs = downloadJobs,
                                                    controller = controller,
                                                    bottomPadding = bottomPad
                                                )
                                                MainNavTab.SETTINGS -> SettingsScreen(
                                                    ui = ui,
                                                    settings = settings,
                                                    cookieStatuses = cookieStatuses,
                                                    updateState = updateState,
                                                    snap = snap,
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
                        if (!ui.isPlayerOpen && !ui.showXiTrueScanner && !ui.showXiTrueViewer) {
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
                                val slideSpec = if (forceReduced) snap<IntOffset>() else YSpring.spec(YSpringFeel.Smooth)
                                val fadeSpec = if (forceReduced) snap<Float>() else YSpring.spec(YSpringFeel.Smooth)
                                AnimatedVisibility(
                                    visible = active != null,
                                    enter = slideInVertically(animationSpec = slideSpec) { it / 2 } + fadeIn(animationSpec = fadeSpec),
                                    exit = slideOutVertically(animationSpec = slideSpec) { it / 2 } + fadeOut(animationSpec = fadeSpec)
                                ) {
                                    active?.let { item ->
                                        YMiniPlayerBar(
                                            title = item.title,
                                            subtitle = item.subtitle.ifBlank { if (item.isLocal) "Local" else "Stream" },
                                            isPlaying = snap.isPlaying,
                                            isLive = item.isLive || snap.isLive,
                                            sourceUrl = item.sourceUrl,
                                            thumbUrl = item.thumbUrl,
                                            isLocal = item.isLocal,
                                            positionMs = snap.positionMs,
                                            durationMs = snap.durationMs,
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
                                snap = snap,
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
                            savedCards = savedXtCards,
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
                    }
                }
            }
        }
    }
}
