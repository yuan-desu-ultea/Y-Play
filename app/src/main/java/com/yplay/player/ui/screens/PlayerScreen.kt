package com.yplay.player.ui.screens

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.IntOffset
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.theme.YTokens
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.yplay.player.data.DownloadJobState
import com.yplay.player.data.YPlaySettings
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.playback.NativePlaybackSnapshot
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import com.yplay.player.playback.NativePlaybackStatus
import com.yplay.player.twins.TwinsChatDrawer
import com.yplay.player.twins.TwinsHeartsIcon
import com.yplay.player.twins.TwinsLinkPreview
import com.yplay.player.twins.TwinsLockIcon
import com.yplay.player.twins.TwinsScreenStep
import com.yplay.player.ui.components.YPlayWordmarkText
import com.yplay.player.ui.state.SubScreen
import kotlinx.coroutines.flow.StateFlow
import com.yplay.player.ui.components.YDivider
import com.yplay.player.ui.components.YHairlineSlider
import com.yplay.player.ui.components.YMatteCard
import com.yplay.player.ui.components.YPlayTenBandEqPanel
import com.yplay.player.ui.components.YSecondaryPill
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.YToggleRow
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.icons.AbLoopIcon
import com.yplay.player.ui.icons.AspectFitIcon
import com.yplay.player.ui.icons.BackArrowIcon
import com.yplay.player.ui.icons.BrightnessIcon
import com.yplay.player.ui.icons.CaptionsIcon
import com.yplay.player.ui.icons.DownloadIcon
import com.yplay.player.ui.icons.DownloadMorphPhase
import com.yplay.player.ui.icons.EqualizerIcon
import com.yplay.player.ui.icons.FullscreenIcon
import com.yplay.player.ui.icons.GestureLockIcon
import com.yplay.player.ui.icons.HeadphonesIcon
import com.yplay.player.ui.icons.PipIcon
import com.yplay.player.ui.icons.PlayPauseIcon
import com.yplay.player.ui.icons.QualityBadgeIcon
import com.yplay.player.ui.icons.Skip10Icon
import com.yplay.player.ui.icons.SkipTrackIcon
import com.yplay.player.ui.icons.SleepTimerIcon
import com.yplay.player.ui.icons.SpeedIcon
import com.yplay.player.ui.icons.VolumeIcon
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.RepeatMode
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ActiveGestureMode { NONE, BRIGHTNESS, VOLUME, SEEK }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    ui: NativeUiState,
    settings: YPlaySettings,
    status: NativePlaybackStatus,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    downloadJobs: List<DownloadJobState>,
    mediaEngine: NativeMediaEngine,
    controller: YPlayController,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscapeConfig = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val activity = ctx as? Activity
    val audioMgr = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val density = LocalDensity.current
    val haptics = rememberYHaptics()
    val gestureScope = rememberCoroutineScope()

    var hudVisible by rememberSaveable { mutableStateOf(true) }
    var lastHudInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(configuration.orientation, ui.isFullscreen, ui.isPlayerOpen) {
        // Orientation / fullscreen transitions always re-surface HUD cleanly while player is open
        if (ui.isPlayerOpen) {
            hudVisible = true
            lastHudInteractionMs = System.currentTimeMillis()
        }
    }
    var isMuted by remember { mutableStateOf(false) }
    var showSleepPresetSheet by remember { mutableStateOf(false) }

    // Live gesture state
    var gestureMode by remember { mutableStateOf(ActiveGestureMode.NONE) }
    var liveBrightness by remember {
        val wAttr = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (wAttr in 0f..1f) wAttr else 0.5f)
    }
    var liveVolumePct by remember {
        val cur = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        mutableIntStateOf((cur * 100f / max).roundToInt())
    }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekDeltaSec by remember { mutableIntStateOf(0) }
    var skipFeedbackForward by remember { mutableStateOf(true) }
    var skipFeedbackTaps by remember { mutableIntStateOf(0) }
    var skipFeedbackVisible by remember { mutableStateOf(false) }
    var skipStreakTotalSec by remember { mutableIntStateOf(0) }
    var rewHudTapCount by remember { mutableIntStateOf(0) }
    var fwdHudTapCount by remember { mutableIntStateOf(0) }
    var isHolding2x by remember { mutableStateOf(false) }
    var priorRateForHold by remember { mutableFloatStateOf(1.0f) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var zoomPanX by remember { mutableFloatStateOf(0f) }
    var zoomPanY by remember { mutableFloatStateOf(0f) }
    var lockedHintCount by remember { mutableIntStateOf(0) }
    var lockedHintVisible by remember { mutableStateOf(false) }

    val activeItem = ui.activeItem ?: return
    val isLive = activeItem.isLive || status.isLive
    val latestIsLive by rememberUpdatedState(isLive)
    val latestRate by rememberUpdatedState(status.playbackRate)

    LaunchedEffect(activeItem.id) {
        zoomScale = 1.0f
        zoomPanX = 0f
        zoomPanY = 0f
        mediaEngine.setInteractiveZoom(1.0f, 0f, 0f)
    }

    // Auto-hide HUD timer when playing and unlocked (0L == Never)
    LaunchedEffect(hudVisible, status.isPlaying, lastHudInteractionMs, ui.hudLocked, settings.hudHideDelayMs) {
        if (settings.hudHideDelayMs > 0L && hudVisible && status.isPlaying && !ui.hudLocked && gestureMode == ActiveGestureMode.NONE && !isHolding2x) {
            delay(settings.hudHideDelayMs)
            hudVisible = false
        }
    }

    LaunchedEffect(skipFeedbackTaps) {
        if (skipFeedbackTaps > 0) {
            skipFeedbackVisible = true
            delay(750)
            skipFeedbackVisible = false
            skipStreakTotalSec = 0
        }
    }

    LaunchedEffect(lockedHintCount) {
        if (lockedHintCount > 0) {
            lockedHintVisible = true
            delay(1400)
            lockedHintVisible = false
        }
    }

    val touchBump: () -> Unit = {
        lastHudInteractionMs = System.currentTimeMillis()
        hudVisible = true
    }

    val qualityBadgeText = remember(ui.selectedQualityId, status.videoHeight, ui.audioOnly) {
        when {
            ui.audioOnly -> "Audio"
            ui.selectedQualityId == "auto" -> if (status.videoHeight > 0) "Auto · ${status.videoHeight}p" else "Auto"
            else -> {
                val chosen = ui.availableQualities.firstOrNull { it.id == ui.selectedQualityId }
                chosen?.label?.substringBefore(' ') ?: ui.selectedQualityId
            }
        }
    }

    val volStep = when {
        liveVolumePct <= 0 -> 0
        liveVolumePct < 35 -> 1
        liveVolumePct < 70 -> 2
        else -> 3
    }

    val rootBg = if (ui.isFullscreen || ui.isPipMode) Color.Black else p.bg

    val isAudioNowPlayingScreen = ui.audioOnly && !ui.isPipMode && !ui.isFullscreen
    val twinsState by controller.twinsController.roomState.collectAsState()
    val twinsChatSuggestions by controller.twinsController.chatSuggestions.collectAsState()
    val showTwinsChat by controller.twinsController.chatDrawerOpen.collectAsState()
    val isTwinsChatOpen = showTwinsChat && twinsState.active

    val fallbackTwinsSuggestions = remember(ui.ytFeedItems) {
        ui.ytFeedItems.take(4).map {
            TwinsLinkPreview(
                url = it.url,
                title = it.title,
                source = it.channel.ifBlank { "YouTube" },
                durationSec = it.durationSec,
                thumbUrl = it.thumbUrl
            )
        }
    }
    val openTwinsHub: () -> Unit = {
        controller.twinsController.navigateTo(
            if (twinsState.active) TwinsScreenStep.LOBBY else TwinsScreenStep.MENU
        )
        controller.minimizePlayer()
        controller.openSubScreen(SubScreen.TWINS)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(rootBg)
            .let {
                if (ui.isFullscreen || ui.isPipMode) it
                else it.statusBarsPadding().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            }
    ) {
        // Portrait top bar above video stage (clean: Back + Y PLAY + Audio + PiP; Chat lives on hybrid controls)
        if (!ui.isFullscreen && !ui.isPipMode && !isAudioNowPlayingScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(p.pill)
                        .border(1.dp, p.border, CircleShape)
                        .clickable(enabled = ui.isPlayerOpen) { controller.minimizePlayer() },
                    contentAlignment = Alignment.Center
                ) {
                    BackArrowIcon(size = 16.dp, tint = p.textPrimary, contentDescription = "Back")
                }
                if (isLive) {
                    Text(
                        text = "LIVE",
                        color = p.accentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    YPlayWordmarkText(modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(if (ui.audioOnly) p.accentSoft else p.pill)
                            .border(
                                1.dp,
                                if (ui.audioOnly) p.accent.copy(alpha = 0.42f) else p.border,
                                CircleShape
                            )
                            .clickable(enabled = ui.isPlayerOpen) { controller.toggleAudioOnly() }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            HeadphonesIcon(
                                active = ui.audioOnly,
                                size = 15.dp,
                                tint = if (ui.audioOnly) p.accentText else p.textPrimary,
                                contentDescription = null
                            )
                            Text(
                                text = if (ui.audioOnly) "On" else "Audio",
                                color = if (ui.audioOnly) p.accentText else p.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (ui.audioOnly) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(p.pill)
                            .border(1.dp, p.border, CircleShape)
                            .clickable(enabled = ui.isPlayerOpen) { controller.enterPipMode() },
                        contentAlignment = Alignment.Center
                    ) {
                        PipIcon(
                            expanded = ui.isPipMode,
                            tint = p.textPrimary,
                            onClick = null
                        )
                    }
                }
            }
        }

        // Dedicated Live Audio Now Playing (Page 3) OR Video Stage + HUD
        if (isAudioNowPlayingScreen) {
            LiveAudioStage(
                activeItem = activeItem,
                ui = ui,
                settings = settings,
                status = status,
                snapshotFlow = snapshotFlow,
                mediaEngine = mediaEngine,
                controller = controller,
                onOpenEq = { controller.setShowAudioEqSheet(true) },
                onOpenSleepPresets = { showSleepPresetSheet = true },
                onOpenSubtitles = { controller.setShowSubtitlesSheet(true) },
                modifier = Modifier.weight(1f)
            )
        } else {
            val stageOuterModifier = when {
                ui.isFullscreen || ui.isPipMode -> Modifier.fillMaxSize()
                else -> Modifier.fillMaxWidth()
            }
            val stageModifier = when {
                ui.isFullscreen || ui.isPipMode -> Modifier
                    .fillMaxSize()
                    .padding(end = if (ui.isFullscreen && !ui.isPipMode && isTwinsChatOpen) 260.dp else 0.dp)
                isLandscapeConfig -> Modifier
                    .fillMaxWidth()
                    .height((configuration.screenHeightDp * 0.54f).coerceIn(180f, 320f).dp)
                else -> Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }.clipToBounds()

            Box(modifier = stageOuterModifier.background(Color.Black)) {
            BoxWithConstraints(
                modifier = stageModifier.background(Color.Black)
            ) {
            val stageW = maxWidth
            val stageH = maxHeight
            val stageWPx = with(density) { stageW.toPx() }
            val stageHPx = with(density) { stageH.toPx() }
            val safeMarginPx = with(density) { settings.safeGestureMarginDp.dp.toPx() }
            val stripWidthPx = with(density) { settings.gestureStripWidthDp.dp.toPx() }
            val topHudGuardPx = with(density) { 52.dp.toPx() }
            val bottomHudGuardPx = with(density) { 56.dp.toPx() }

            // Hardware Media3 TextureView host
            AndroidView(
                factory = { fCtx ->
                    FrameLayout(fCtx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                            val w = right - left
                            val h = bottom - top
                            if (w > 0 && h > 0) mediaEngine.relayoutSurface(w, h)
                        }
                        mediaEngine.attachHostContainer(this)
                    }
                },
                update = { host ->
                    if (host.childCount == 0) {
                        mediaEngine.attachHostContainer(host)
                    }
                },
                modifier = Modifier.fillMaxSize().clipToBounds()
            )

            DisposableEffect(Unit) {
                onDispose {
                    // Surface lifecycle retained while minimized so audio/PiP stays uninterrupted
                }
            }

            // Loading / Resolving / Buffering stage overlay (replaces black screen during cold start or rebuffer)
            val showLoadingStage = !ui.audioOnly && (
                ui.resolvingStream ||
                    status.playbackState == Player.STATE_BUFFERING ||
                    (status.playbackState == Player.STATE_IDLE && status.lastError == null && ui.resolvingError.isBlank()) ||
                    (status.timings.ttffMs < 0L && status.playbackState != Player.STATE_READY && status.lastError == null && ui.resolvingError.isBlank())
                )
            if (ui.resolvingError.isNotBlank() || !status.lastError.isNullOrBlank()) {
                val errText = ui.resolvingError.ifBlank { status.lastError.orEmpty() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                        Text(errText, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 3)
                        Spacer(Modifier.height(10.dp))
                        YSecondaryPill(
                            text = "Retry",
                            onClick = { controller.startQueuePlayback(ui.queue, ui.queueIndex) }
                        )
                    }
                }
            } else if (showLoadingStage) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(
                            color = p.accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = status.statusHint?.takeIf { it.isNotBlank() }
                                ?: if (ui.resolvingStream) "Resolving stream..." else "Loading video...",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }
                }
            }

            // Non-blocking background quality preparation pill while current stream keeps playing
            status.switchingQualityLabel?.takeIf { it.isNotBlank() }?.let { nextQ ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .border(1.dp, p.accent.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                        Text("Switching to $nextQ...", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Audio-only ambient plate
            if (ui.audioOnly) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.28f), Color.Black))),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("Audio Mode", color = p.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(activeItem.title, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }

            // Safe Margin / Gesture Overlay Guide when unlocked and enabled or previewed
            if (settings.showGestureOverlay && !ui.hudLocked && !ui.isPipMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = Color(0x33FF4D5A),
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(safeMarginPx, size.height)
                    )
                    drawRect(
                        color = Color(0x33FF4D5A),
                        topLeft = Offset(size.width - safeMarginPx, 0f),
                        size = androidx.compose.ui.geometry.Size(safeMarginPx, size.height)
                    )
                    drawRect(
                        color = Color(0x222FB882),
                        topLeft = Offset(safeMarginPx, topHudGuardPx),
                        size = androidx.compose.ui.geometry.Size(stripWidthPx, (size.height - topHudGuardPx - bottomHudGuardPx).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = Color(0x223B82F6),
                        topLeft = Offset(size.width - safeMarginPx - stripWidthPx, topHudGuardPx),
                        size = androidx.compose.ui.geometry.Size(stripWidthPx, (size.height - topHudGuardPx - bottomHudGuardPx).coerceAtLeast(0f))
                    )
                }
            }

            // Pointer gesture layer (blocked entirely inside Lock mode or PiP)
            if (!ui.isPipMode && !ui.hudLocked) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("playerVideoStage")
                        // 2-finger pinch-to-zoom (1.0x–2.5x) & bounded pan
                        .pointerInput(ui.hudLocked, stageWPx, stageHPx) {
                            awaitEachGesture {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        if (abs(zoomChange - 1f) > 0.005f || panChange != Offset.Zero) {
                                            val prevZoomed = zoomScale > 1.02f
                                            val nextScale = (zoomScale * zoomChange).coerceIn(1.0f, 2.5f)
                                            if (nextScale <= 1.02f) {
                                                zoomScale = 1.0f
                                                zoomPanX = 0f
                                                zoomPanY = 0f
                                                if (prevZoomed) haptics.tick()
                                            } else {
                                                val maxPanX = (stageWPx * (nextScale - 1f) * 0.5f).coerceAtLeast(0f)
                                                val maxPanY = (stageHPx * (nextScale - 1f) * 0.5f).coerceAtLeast(0f)
                                                zoomScale = nextScale
                                                zoomPanX = (zoomPanX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                                zoomPanY = (zoomPanY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                            }
                                            mediaEngine.setInteractiveZoom(zoomScale, zoomPanX, zoomPanY)
                                            event.changes.forEach { it.consume() }
                                        }
                                    } else if (pressedCount == 0) {
                                        break
                                    }
                                }
                            }
                        }
                        // Tap, Double-Tap +/- skip, & Hold-to-2x Speed Boost (disabled for non-host TWINS viewers!)
                        .pointerInput(settings, ui.hudLocked, stageWPx, twinsState.active, twinsState.isHost) {
                            val allowHold2x = !twinsState.active || twinsState.isHost
                            detectTapGestures(
                                onPress = { offset ->
                                    val inSafeRegion = allowHold2x && offset.x in safeMarginPx..(stageWPx - safeMarginPx) &&
                                        offset.y in topHudGuardPx..(stageHPx - bottomHudGuardPx)
                                    var triggeredHere = false
                                    val holdJob = if (inSafeRegion) {
                                        gestureScope.launch {
                                            delay(340L)
                                            if (gestureMode == ActiveGestureMode.NONE) {
                                                priorRateForHold = latestRate
                                                isHolding2x = true
                                                triggeredHere = true
                                                haptics.hold()
                                                mediaEngine.control("set_rate", "2.0")
                                            }
                                        }
                                    } else null
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        holdJob?.cancel()
                                        if (triggeredHere) {
                                            isHolding2x = false
                                            mediaEngine.control("set_rate", priorRateForHold.toString())
                                        }
                                    }
                                },
                                onTap = {
                                    if (ui.isPlayerOpen && !isHolding2x) {
                                        hudVisible = !hudVisible
                                        if (hudVisible) lastHudInteractionMs = System.currentTimeMillis()
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (!ui.isPlayerOpen) return@detectTapGestures
                                    if (offset.x < safeMarginPx || offset.x > stageWPx - safeMarginPx) return@detectTapGestures
                                    val forward = offset.x > stageWPx / 2f
                                    val step = settings.doubleTapSkipSec
                                    val delta = if (forward) step else -step
                                    val targetMs = (mediaEngine.snapshot.value.positionMs + delta * 1_000L).coerceAtLeast(0L)
                                    mediaEngine.control("seek_by", delta.toString())
                                    controller.twinsController.sendLocalSync("seek", targetMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                                    haptics.tick()
                                    skipStreakTotalSec = if (skipFeedbackVisible && skipFeedbackForward == forward) {
                                        skipStreakTotalSec + step
                                    } else {
                                        step
                                    }
                                    skipFeedbackForward = forward
                                    skipFeedbackTaps++
                                }
                            )
                        }
                        .pointerInput(settings, ui.hudLocked, stageWPx, stageHPx) {
                            if (!settings.edgeGestures && !settings.swipeSeek) return@pointerInput
                            var startPos = Offset.Zero
                            var baseBrightness = liveBrightness
                            var baseVol = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                            var baseSeekMs = mediaEngine.snapshot.value.positionMs.coerceAtLeast(0L)
                            var lastSeekStepBucket = 0

                            detectDragGestures(
                                onDragStart = { offset ->
                                    startPos = offset
                                    if (isHolding2x || zoomScale > 1.02f) {
                                        gestureMode = ActiveGestureMode.NONE
                                        return@detectDragGestures
                                    }
                                    // Respect outer safe margins and top/bottom HUD guard bands
                                    if (offset.x < safeMarginPx || offset.x > stageWPx - safeMarginPx ||
                                        offset.y < topHudGuardPx || offset.y > stageHPx - bottomHudGuardPx
                                    ) {
                                        gestureMode = ActiveGestureMode.NONE
                                        return@detectDragGestures
                                    }
                                    baseBrightness = liveBrightness
                                    baseVol = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    baseSeekMs = mediaEngine.snapshot.value.positionMs.coerceAtLeast(0L)
                                    lastSeekStepBucket = (baseSeekMs / 5000L).toInt()
                                    val dMs = mediaEngine.status.value.durationMs.coerceAtLeast(0L)
                                    val liveNow = latestIsLive
                                    gestureMode = when {
                                        settings.brightnessSwipe && offset.x <= safeMarginPx + stripWidthPx -> ActiveGestureMode.BRIGHTNESS
                                        settings.volumeSwipe && offset.x >= stageWPx - safeMarginPx - stripWidthPx -> ActiveGestureMode.VOLUME
                                        settings.swipeSeek && !liveNow && dMs > 0L -> ActiveGestureMode.SEEK
                                        else -> ActiveGestureMode.NONE
                                    }
                                },
                                onDrag = { change, _ ->
                                    if (gestureMode == ActiveGestureMode.NONE) return@detectDragGestures
                                    change.consume()
                                    val totalDx = change.position.x - startPos.x
                                    val totalDy = startPos.y - change.position.y
                                    val dMs = mediaEngine.status.value.durationMs.coerceAtLeast(0L)
                                    when (gestureMode) {
                                        ActiveGestureMode.BRIGHTNESS -> {
                                            if (abs(totalDy) > abs(totalDx)) {
                                                val delta = totalDy / (stageHPx * 0.75f)
                                                val nextB = (baseBrightness + delta).coerceIn(0.02f, 1.0f)
                                                liveBrightness = nextB
                                                activity?.window?.let { win ->
                                                    val lp = win.attributes
                                                    lp.screenBrightness = nextB
                                                    win.attributes = lp
                                                }
                                            }
                                        }
                                        ActiveGestureMode.VOLUME -> {
                                            if (abs(totalDy) > abs(totalDx)) {
                                                val maxVol = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                val deltaVol = (totalDy / (stageHPx * 0.75f)) * maxVol
                                                val nextVol = (baseVol + deltaVol).roundToInt().coerceIn(0, maxVol)
                                                audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                                liveVolumePct = (nextVol * 100f / maxVol).roundToInt()
                                            }
                                        }
                                        ActiveGestureMode.SEEK -> {
                                            val deltaMs = ((totalDx / stageWPx) * 60_000f).toLong()
                                            val clamped = (baseSeekMs + deltaMs).coerceIn(0L, dMs)
                                            seekPreviewMs = clamped
                                            seekDeltaSec = ((clamped - baseSeekMs) / 1000L).toInt()
                                            val bucket = (clamped / 5000L).toInt()
                                            if (bucket != lastSeekStepBucket) {
                                                lastSeekStepBucket = bucket
                                                haptics.tick()
                                            }
                                        }
                                        ActiveGestureMode.NONE -> Unit
                                    }
                                },
                                onDragEnd = {
                                    if (gestureMode == ActiveGestureMode.SEEK && mediaEngine.status.value.durationMs > 0L) {
                                        mediaEngine.control("seek_ms", seekPreviewMs.toString())
                                        controller.twinsController.sendLocalSync("seek", seekPreviewMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                                    }
                                    gestureMode = ActiveGestureMode.NONE
                                },
                                onDragCancel = {
                                    gestureMode = ActiveGestureMode.NONE
                                }
                            )
                        }
                )
            }

            // Captions overlay isolated in a tiny leaf composable so cue ticks never recompose the player stage
            PlayerCaptionOverlayLeaf(
                snapshotFlow = snapshotFlow,
                subtitlesEnabled = settings.subtitlesEnabled,
                isPipMode = ui.isPipMode,
                hudVisible = hudVisible,
                isFullscreen = ui.isFullscreen,
                hudLocked = ui.hudLocked,
                captionBgAlpha = settings.captionBgAlpha,
                captionSizeSp = settings.captionSizeSp
            )

            // Live Drag Feedback Overlay + thin 2dp edge Volume/Brightness telemetry strip
            if (gestureMode == ActiveGestureMode.BRIGHTNESS || gestureMode == ActiveGestureMode.VOLUME) {
                val meterFrac = if (gestureMode == ActiveGestureMode.BRIGHTNESS) {
                    liveBrightness.coerceIn(0.02f, 1f)
                } else {
                    (liveVolumePct / 100f).coerceIn(0f, 1f)
                }
                val isLeft = gestureMode == ActiveGestureMode.BRIGHTNESS
                Box(
                    modifier = Modifier
                        .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 14.dp)
                        .width(3.dp)
                        .height(110.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(meterFrac)
                            .clip(CircleShape)
                            .background(p.accent)
                    )
                }
            }
            if (gestureMode != ActiveGestureMode.NONE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (gestureMode) {
                            ActiveGestureMode.BRIGHTNESS -> {
                                BrightnessIcon(brightness = liveBrightness, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("${(liveBrightness * 100).roundToInt()}%", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            ActiveGestureMode.VOLUME -> {
                                VolumeIcon(
                                    levelStep = volStep,
                                    muted = liveVolumePct == 0,
                                    volumePercent = liveVolumePct,
                                    isDragging = true,
                                    tint = Color.White
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("$liveVolumePct%", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            ActiveGestureMode.SEEK -> {
                                val sign = if (seekDeltaSec >= 0) "+" else ""
                                Text(
                                    text = "${formatDurationMs(seekPreviewMs)} (${sign}${seekDeltaSec}s)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            ActiveGestureMode.NONE -> Unit
                        }
                    }
                }
            } else if (skipFeedbackVisible) {
                val bubbleShape = if (skipFeedbackForward) {
                    RoundedCornerShape(topStart = 96.dp, bottomStart = 96.dp, topEnd = 16.dp, bottomEnd = 16.dp)
                } else {
                    RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp, topEnd = 96.dp, bottomEnd = 96.dp)
                }
                val cumulativeSec = skipStreakTotalSec.coerceAtLeast(settings.doubleTapSkipSec)
                val edgePad = (settings.safeGestureMarginDp.dp + 8.dp).coerceAtLeast(14.dp)
                Box(
                    modifier = Modifier
                        .align(if (skipFeedbackForward) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(horizontal = edgePad)
                        .clip(bubbleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(p.accent.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        .border(1.dp, p.accent.copy(alpha = 0.45f), bubbleShape)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Skip10Icon(
                            isForward = skipFeedbackForward,
                            tapCount = skipFeedbackTaps,
                            skipSeconds = settings.doubleTapSkipSec,
                            tint = Color.White
                        )
                        Text(
                            text = if (skipFeedbackForward) "+${cumulativeSec}s" else "-${cumulativeSec}s",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (cumulativeSec > settings.doubleTapSkipSec) {
                                "${settings.doubleTapSkipSec}s step"
                            } else {
                                if (skipFeedbackForward) "Forward ${settings.doubleTapSkipSec}s" else "Back ${settings.doubleTapSkipSec}s"
                            },
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 2.0x Hold Badge & Interactive Pinch Zoom Reset Badge
            if (isHolding2x && !ui.isPipMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 14.dp)
                        .clip(CircleShape)
                        .background(p.accent.copy(alpha = 0.90f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text("2.0x Hold", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else if (zoomScale > 1.02f && !ui.isPipMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 12.dp, start = 12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        .clickable {
                            haptics.tick()
                            zoomScale = 1.0f
                            zoomPanX = 0f
                            zoomPanY = 0f
                            mediaEngine.setInteractiveZoom(1.0f, 0f, 0f)
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${"%.1f".format(zoomScale)}x · Reset",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Locked State HUD: full-stage tap catcher shows hint; only Lock icon accepts unlock touch
            if (ui.hudLocked && !ui.isPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptics.reject()
                            lockedHintCount++
                        }
                )
                if (lockedHintVisible) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.76f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Controls locked — tap lock icon",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                ) {
                    GestureLockIcon(
                        locked = true,
                        tint = p.accent,
                        onClick = {
                            haptics.confirm()
                            controller.setHudLocked(false)
                        }
                    )
                }
            }

            // Normal HUD Overlay (Top & Bottom Strips; Buttons always win over gestures)
            androidx.compose.animation.AnimatedVisibility(
                visible = hudVisible && !ui.hudLocked && !ui.isPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                val hudSkinAccent = when (settings.selectedHudSkin) {
                    "amber_glow" -> Color(0xFFE07A2E)
                    "noir_line" -> Color(0xFFE2E6F0)
                    else -> p.accent
                }
                val hudBgAlpha = (settings.hudAlphaPct / 100f).coerceIn(0.25f, 1f) * 0.72f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .let { if (ui.isFullscreen) it.displayCutoutPadding().navigationBarsPadding() else it }
                ) {
                    // Top HUD bar (portrait & fullscreen parity)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (ui.isFullscreen) 64.dp else 52.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = hudBgAlpha), Color.Transparent)
                                )
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            if (ui.isFullscreen) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f))
                                        .clickable(enabled = ui.isPlayerOpen) { controller.toggleFullscreen() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    BackArrowIcon(size = 18.dp, tint = Color.White, contentDescription = "Exit fullscreen")
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = activeItem.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            } else {
                                Text(
                                    text = activeItem.title,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false)
                                )
                            }
                            if (isLive) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(p.accent)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text("LIVE", color = if (p.accent == Color.White) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.let {
                                if (!ui.isFullscreen) {
                                    it.widthIn(max = 224.dp).horizontalScroll(rememberScrollState())
                                } else {
                                    it
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (ui.isFullscreen) 4.dp else 0.dp)
                        ) {
                            if (ui.isFullscreen && !isTwinsChatOpen) {
                                HudIconButtonContainer {
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                                            .clip(CircleShape)
                                            .clickable(enabled = ui.isPlayerOpen) { controller.toggleAudioOnly() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        HeadphonesIcon(
                                            active = ui.audioOnly,
                                            size = 20.dp,
                                            tint = if (ui.audioOnly) hudSkinAccent else Color.White,
                                            contentDescription = "Audio Mode"
                                        )
                                    }
                                }
                                HudIconButtonContainer {
                                    PipIcon(
                                        expanded = ui.isPipMode,
                                        tint = Color.White,
                                        onClick = { if (ui.isPlayerOpen) controller.enterPipMode() }
                                    )
                                }
                            }
                            if (!isTwinsChatOpen && settings.hudShowCc) {
                                HudIconButtonContainer {
                                    CaptionsIcon(
                                        enabled = settings.subtitlesEnabled,
                                        tint = if (settings.subtitlesEnabled) hudSkinAccent else Color.White,
                                        onClick = {
                                            if (!ui.isPlayerOpen) return@CaptionsIcon
                                            touchBump()
                                            haptics.click()
                                            if (ui.availableSubtitles.size > 1) {
                                                controller.setShowSubtitlesSheet(true)
                                            } else {
                                                val nextEn = !settings.subtitlesEnabled
                                                controller.settingsStore.update { it.copy(subtitlesEnabled = nextEn) }
                                                mediaEngine.setEmbeddedCaptionsEnabled(nextEn)
                                                if (nextEn) {
                                                    val builtInSub = activeItem.resolvedPayload?.subtitle
                                                    if (builtInSub != null) {
                                                        mediaEngine.loadSubtitlesFromUrl(builtInSub.url, builtInSub.headers)
                                                        controller.showToast("Captions enabled")
                                                    } else if (mediaEngine.snapshot.value.activeCueText.isNullOrBlank()) {
                                                        controller.setShowSubtitlesSheet(true)
                                                    }
                                                } else {
                                                    controller.showToast("Captions hidden")
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            if (!isTwinsChatOpen) {
                            HudIconButtonContainer {
                                EqualizerIcon(
                                    bandLevelsNormalized = YPlaySettings.toSixStemNormalized(settings.eqBandsDb),
                                    presetLabel = settings.eqPreset,
                                    tint = if (settings.eqEnabled) hudSkinAccent else Color.White,
                                    enforceTouchTarget = false,
                                    onClick = {
                                        if (!ui.isPlayerOpen) return@EqualizerIcon
                                        touchBump()
                                        haptics.click()
                                        controller.setShowAudioEqSheet(true)
                                    }
                                )
                            }
                            if (settings.hudShowQuality && !activeItem.isLocal) {
                                QualityBadgeIcon(
                                    displayLabel = qualityBadgeText,
                                    containerColor = Color(0xBD0D1017),
                                    contentColor = Color.White,
                                    borderColor = Color.White.copy(alpha = 0.24f),
                                    onClick = {
                                        if (!ui.isPlayerOpen) return@QualityBadgeIcon
                                        touchBump()
                                        haptics.click()
                                        controller.setShowQualitySheet(true)
                                    }
                                )
                            }
                            HudIconButtonContainer {
                                GestureLockIcon(
                                    locked = false,
                                    tint = Color.White,
                                    onClick = {
                                        if (!ui.isPlayerOpen) return@GestureLockIcon
                                        haptics.hold()
                                        controller.setHudLocked(true)
                                    }
                                )
                            }
                            if (!activeItem.isLocal) {
                                val topJob = downloadJobs.firstOrNull { it.id == activeItem.id }
                                HudIconButtonContainer {
                                    DownloadIcon(
                                        phase = topJob?.phase ?: DownloadMorphPhase.READY,
                                        progress = topJob?.morphFraction ?: 0f,
                                        tint = Color.White,
                                        onClick = {
                                            if (!ui.isPlayerOpen) return@DownloadIcon
                                            touchBump()
                                            haptics.click()
                                            controller.openDownloadSheet(activeItem)
                                        }
                                    )
                                }
                            }
                            }
                        }
                    }

                    // Center Transport Row (-10s, Prev, Play/Pause, Next, +10s)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(if (ui.isFullscreen) 18.dp else 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.50f))
                                .clickable(enabled = ui.isPlayerOpen) {
                                    touchBump()
                                    rewHudTapCount++
                                    haptics.tick()
                                    val targetMs = (mediaEngine.snapshot.value.positionMs - settings.doubleTapSkipSec * 1_000L).coerceAtLeast(0L)
                                    mediaEngine.control("seek_by", "-${settings.doubleTapSkipSec}")
                                    controller.twinsController.sendLocalSync("seek", targetMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Skip10Icon(
                                isForward = false,
                                tapCount = rewHudTapCount,
                                skipSeconds = settings.doubleTapSkipSec,
                                tint = Color.White
                            )
                        }

                        Box(
                            modifier = Modifier
                                .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .clickable(enabled = ui.isPlayerOpen) {
                                    touchBump()
                                    controller.playPrevInQueue()
                                },
                            contentAlignment = Alignment.Center
                        ) { SkipTrackIcon(next = false, size = 20.dp, tint = Color.White) }

                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .clickable(
                                    enabled = ui.isPlayerOpen,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    touchBump()
                                    val nextAction = if (status.isPlaying) "pause" else "play"
                                    mediaEngine.control("toggle")
                                    controller.twinsController.sendLocalSync(nextAction, mediaEngine.snapshot.value.positionMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            PlayPauseIcon(
                                isPlaying = status.isPlaying,
                                tint = Color.White,
                                onClick = null
                            )
                        }

                        Box(
                            modifier = Modifier
                                .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .clickable(enabled = ui.isPlayerOpen) {
                                    touchBump()
                                    controller.playNextInQueue()
                                },
                            contentAlignment = Alignment.Center
                        ) { SkipTrackIcon(next = true, size = 20.dp, tint = Color.White) }

                        Box(
                            modifier = Modifier
                                .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.50f))
                                .clickable(enabled = ui.isPlayerOpen) {
                                    touchBump()
                                    fwdHudTapCount++
                                    haptics.tick()
                                    val targetMs = (mediaEngine.snapshot.value.positionMs + settings.doubleTapSkipSec * 1_000L).coerceAtLeast(0L)
                                    mediaEngine.control("seek_by", "${settings.doubleTapSkipSec}")
                                    controller.twinsController.sendLocalSync("seek", targetMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Skip10Icon(
                                isForward = true,
                                tapCount = fwdHudTapCount,
                                skipSeconds = settings.doubleTapSkipSec,
                                tint = Color.White
                            )
                        }
                    }

                    // Bottom HUD Scrubber Bar (3-layer Buffered+Fill+AB markers, drag preview pill, portrait+fullscreen controls)
                    PlayerTimeAndScrubberBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        hudBgAlpha = hudBgAlpha,
                        accentColor = hudSkinAccent,
                        showProgress = settings.hudShowProgress,
                        showTime = settings.hudShowTime,
                        isLive = isLive,
                        snapshotFlow = snapshotFlow,
                        isFullscreen = ui.isFullscreen,
                        playbackRate = status.playbackRate,
                        abPhase = ui.abPhase,
                        abStartMs = ui.abStartMs,
                        abEndMs = ui.abEndMs,
                        sleepTotalMs = ui.sleepTotalMs,
                        sleepRemainingMs = ui.sleepRemainingMs,
                        sleepEndOfVideo = ui.sleepEndOfVideo,
                        aspectMode = ui.aspectMode,
                        orientationMode = ui.orientationMode,
                        volStep = volStep,
                        isMuted = isMuted,
                        volumePercent = liveVolumePct,
                        twinsActive = twinsState.active,
                        twinsPeerCount = twinsState.peerCount,
                        twinsRoomCode = twinsState.roomCode,
                        twinsChatOpen = isTwinsChatOpen,
                        onToggleTwinsChat = {
                            if (ui.isPlayerOpen) {
                                touchBump()
                                haptics.click()
                                if (twinsState.active) controller.twinsController.setChatDrawerOpen(!showTwinsChat)
                                else openTwinsHub()
                            }
                        },
                        onTouchBump = touchBump,
                        onScrubTick = { haptics.tick() },
                        onCommitSeek = { targetMs ->
                            mediaEngine.control("seek_ms", targetMs.toString())
                            controller.twinsController.sendLocalSync("seek", targetMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), status.playbackRate)
                        },
                        onCycleSpeed = {
                            haptics.tick()
                            val rates = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)
                            val curIdx = rates.indexOfFirst { abs(it - status.playbackRate) < 0.1f }.let { if (it < 0) 1 else it }
                            val nextRate = rates[(curIdx + 1) % rates.size]
                            mediaEngine.control("set_rate", nextRate.toString())
                            controller.twinsController.sendLocalSync("rate", mediaEngine.snapshot.value.positionMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), nextRate)
                        },
                        onCycleAb = {
                            haptics.click()
                            controller.cycleAbLoop()
                        },
                        onOpenSleepPresets = {
                            haptics.click()
                            showSleepPresetSheet = true
                        },
                        onCycleAspect = {
                            haptics.click()
                            controller.cycleAspectMode()
                        },
                        onToggleMute = {
                            haptics.click()
                            isMuted = !isMuted
                            mediaEngine.control("set_muted", isMuted.toString())
                        },
                        onCycleOrientation = {
                            haptics.click()
                            val next = when (ui.orientationMode) {
                                "landscape" -> "portrait"
                                "portrait" -> "auto"
                                else -> "landscape"
                            }
                            controller.setOrientationMode(next)
                        },
                        onToggleFullscreen = {
                            if (ui.isPlayerOpen) {
                                haptics.click()
                                controller.toggleFullscreen()
                            }
                        }
                    )
                }
            }
            // Floating "Playing next" popup inside final ~10s when TWINS queue has a next video
            val nextQueued = twinsState.queue.firstOrNull()
            if (twinsState.active && nextQueued != null && !ui.isPipMode) {
                val upNextSnap by snapshotFlow.collectAsState()
                val remainingSec = ((upNextSnap.durationMs - upNextSnap.positionMs) / 1000L).toInt()
                var dismissedNextUrl by remember(nextQueued.url) { mutableStateOf("") }
                if (upNextSnap.durationMs > 15_000L && remainingSec in 1..10 && dismissedNextUrl != nextQueued.url) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = if (ui.isFullscreen && isTwinsChatOpen) 272.dp else 12.dp, bottom = 68.dp)
                        .width(214.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.surfaceSolid.copy(alpha = 0.94f))
                        .border(1.dp, p.border, RoundedCornerShape(13.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Playing next", color = p.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("${remainingSec}s", color = p.accentText, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(nextQueued.title, color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.accent)
                                .clickable {
                                    controller.twinsController.removeFromQueue(nextQueued.url)
                                    controller.playStreamUrl(nextQueued.url, nextQueued.title)
                                    controller.twinsController.sendLocalSync("play", 0L, nextQueued.url, nextQueued.title)
                                }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Play now", color = if (p.accent == Color.White) Color.Black else Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                .clickable { dismissedNextUrl = nextQueued.url }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Cancel", color = p.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                }
            }
            } // end BoxWithConstraints (stage)

            // Fullscreen Landscape right-side TWINS Chat panel (Board 5: sits beside video, zero overlap/detach!)
            if (ui.isFullscreen && !ui.isPipMode) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isTwinsChatOpen,
                    enter = fadeIn(tween(160)) + expandHorizontally(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(spring(stiffness = Spring.StiffnessMediumLow)),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .displayCutoutPadding()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                ) {
                    Row(modifier = Modifier.width(260.dp).fillMaxHeight()) {
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(p.border))
                        TwinsChatDrawer(
                            roomState = twinsState,
                            suggestions = twinsChatSuggestions.ifEmpty { fallbackTwinsSuggestions },
                            selfAvatarPath = settings.profileAvatarPath,
                            isSidePanel = true,
                            onSearchQueryChange = { q -> controller.twinsController.updateChatSearch(q, fallbackTwinsSuggestions) },
                            onSendMessage = { text, preview ->
                                controller.twinsController.sendChat(
                                    text = text,
                                    linkPreview = preview,
                                    senderName = settings.xitrueDisplayName.ifBlank { "You" },
                                    senderAvatar = settings.profileAvatarPath
                                )
                            },
                            onPlayPreview = { lp ->
                                controller.playStreamUrl(lp.url, lp.title)
                                controller.twinsController.sendLocalSync("play", 0L, lp.url, lp.title)
                            },
                            onEnqueueSuggestion = { lp -> controller.twinsController.enqueueVideoChecked(lp) },
                            onRemoveQueueItem = { url -> controller.twinsController.removeFromQueue(url) },
                            onRejectSuggestion = { lp -> controller.twinsController.rejectSuggestion(lp.url) },
                            onUndoRejectSuggestion = { lp -> controller.twinsController.undoRejectSuggestion(lp) },
                            onAddFriendByUsername = { id -> controller.twinsController.sendFriendRequestByCode(id) },
                            onKickMember = { id, ban -> controller.twinsController.kickOrBanMember(id, ban) },
                            onMuteMember = { id -> controller.twinsController.toggleMuteMember(id) },
                            onBlockUser = { id -> controller.twinsController.blockFriend(id) },
                            onDeleteMessage = { msgId -> controller.twinsController.deleteChatMessage(msgId) },
                            onManualResync = { controller.twinsController.manualResync() },
                            onOpenLobby = openTwinsHub,
                            onClose = { controller.twinsController.setChatDrawerOpen(false) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
            } // end stageOuter Box
        }

        // Portrait TWINS Chat Drawer fills full area below video stage (Board 4; hides hybrid controls underneath)
        if (!ui.isFullscreen && !ui.isPipMode && !isAudioNowPlayingScreen && isTwinsChatOpen) {
            TwinsChatDrawer(
                roomState = twinsState,
                suggestions = twinsChatSuggestions.ifEmpty { fallbackTwinsSuggestions },
                selfAvatarPath = settings.profileAvatarPath,
                isSidePanel = false,
                onSearchQueryChange = { q -> controller.twinsController.updateChatSearch(q, fallbackTwinsSuggestions) },
                onSendMessage = { text, preview ->
                    controller.twinsController.sendChat(
                        text = text,
                        linkPreview = preview,
                        senderName = settings.xitrueDisplayName.ifBlank { "You" },
                        senderAvatar = settings.profileAvatarPath
                    )
                },
                onPlayPreview = { lp ->
                    controller.playStreamUrl(lp.url, lp.title)
                    controller.twinsController.sendLocalSync("play", 0L, lp.url, lp.title)
                },
                onEnqueueSuggestion = { lp -> controller.twinsController.enqueueVideoChecked(lp) },
                onRemoveQueueItem = { url -> controller.twinsController.removeFromQueue(url) },
                onRejectSuggestion = { lp -> controller.twinsController.rejectSuggestion(lp.url) },
                onUndoRejectSuggestion = { lp -> controller.twinsController.undoRejectSuggestion(lp) },
                onAddFriendByUsername = { id -> controller.twinsController.sendFriendRequestByCode(id) },
                onKickMember = { id, ban -> controller.twinsController.kickOrBanMember(id, ban) },
                onMuteMember = { id -> controller.twinsController.toggleMuteMember(id) },
                onBlockUser = { id -> controller.twinsController.blockFriend(id) },
                onDeleteMessage = { msgId -> controller.twinsController.deleteChatMessage(msgId) },
                onManualResync = { controller.twinsController.manualResync() },
                onOpenLobby = openTwinsHub,
                onClose = { controller.twinsController.setChatDrawerOpen(false) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }

        // Portrait Info, Controls & Up-Next Section below Video Stage (hidden while TWINS Chat or dedicated Audio owns screen)
        if (!ui.isFullscreen && !ui.isPipMode && !isAudioNowPlayingScreen && !isTwinsChatOpen) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = activeItem.title,
                            color = p.textPrimary,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        val cleanSub = activeItem.subtitle.trim().let {
                            when {
                                it.equals("Local", ignoreCase = true) -> "Device file"
                                it.isBlank() -> if (activeItem.isLocal) "Device file" else "Stream"
                                else -> it.replace("NewPipe:YouTube", "YouTube").replace(" • ", " · ")
                            }
                        }
                        val qualStr = status.activeLabel.ifBlank { qualityBadgeText }.let {
                            if (activeItem.isLocal && it.equals("Local", ignoreCase = true)) {
                                if (status.videoHeight > 0) "${status.videoHeight}p" else ""
                            } else it
                        }
                        Text(
                            text = if (qualStr.isNotBlank()) "$cleanSub · $qualStr" else cleanSub,
                            color = p.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if ((!twinsState.active || twinsState.isHost) && !activeItem.isLive && !status.isLive) {
                            Text(
                                text = "Hold video for 2× speed",
                                color = p.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    if (!activeItem.isLocal && status.candidateCount > 1) {
                        YSecondaryPill(
                            text = activeItem.subtitle.substringBefore(" •").ifBlank { "Media3" },
                            onClick = { mediaEngine.control("next_candidate") }
                        )
                    }
                }

                // Developer latency HUD badge when enabled in Settings > Developer
                if (settings.showHudTimings) {
                    val t = status.timings
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.accentSoft)
                            .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        val hit = if (t.cacheHit) "CACHE" else "COLD"
                        Text(
                            text = "Resolve ${t.resolveMs}ms • Ready ${t.playerReadyMs}ms • 1stFrame ${t.ttffMs}ms • $hit",
                            color = p.accentText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Primary Action Pills Row (single-line menu strip)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YSecondaryPill(text = "+ Playlist", onClick = { controller.setPlaylistPickerFor(activeItem) })
                    if (!activeItem.isLocal) {
                        val job = downloadJobs.firstOrNull { it.id == activeItem.id }
                        YSecondaryPill(
                            text = "Download",
                            selected = job?.phase == DownloadMorphPhase.DOWNLOADING,
                            leadingIcon = {
                                DownloadIcon(
                                    phase = job?.phase ?: DownloadMorphPhase.READY,
                                    progress = job?.morphFraction ?: 0f,
                                    tint = if (job?.phase == DownloadMorphPhase.DOWNLOADING) p.accentText else p.textPrimary,
                                    enforceTouchTarget = false,
                                    iconSize = 16.dp
                                )
                            },
                            onClick = { controller.openDownloadSheet(activeItem) }
                        )
                    }
                    YSecondaryPill(
                        text = if (settings.autoNext) "Autoplay: On" else "Autoplay: Off",
                        selected = settings.autoNext,
                        onClick = { controller.settingsStore.update { it.copy(autoNext = !it.autoNext) } }
                    )
                    YSecondaryPill(
                        text = when (ui.repeatMode) {
                            RepeatMode.OFF -> "Repeat: Off"
                            RepeatMode.ALL -> "Repeat: All"
                            RepeatMode.ONE -> "Repeat: One"
                        },
                        selected = ui.repeatMode != RepeatMode.OFF,
                        onClick = { controller.cycleRepeatMode() }
                    )
                    YSecondaryPill(text = "Frame Shot", onClick = { controller.captureCurrentFrameToGallery() })
                    if (!activeItem.isLocal) {
                        YSecondaryPill(text = "Share", onClick = { controller.shareItemLink(activeItem) })
                    }
                    YSecondaryPill(text = "Close", destructive = true, onClick = { controller.closePlayerCompletely() })
                }

                // Morphing Toolstrip Card (Speed, EQ, Subtitles, A-B Loop, Sleep Timer, Fit)
                YMatteCard(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val rates = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)
                                    val curIdx = rates.indexOfFirst { abs(it - status.playbackRate) < 0.1f }.let { if (it < 0) 1 else it }
                                    val nextRate = rates[(curIdx + 1) % rates.size]
                                    mediaEngine.control("set_rate", nextRate.toString())
                                    controller.twinsController.sendLocalSync("rate", mediaEngine.snapshot.value.positionMs, ui.activeItem?.sourceUrl.orEmpty(), ui.activeItem?.title.orEmpty(), nextRate)
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SpeedIcon(
                                speed = status.playbackRate,
                                tint = p.textPrimary,
                                onClick = null
                            )
                            Text("${status.playbackRate}x", color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { controller.setShowAudioEqSheet(true) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            EqualizerIcon(
                                bandLevelsNormalized = YPlaySettings.toSixStemNormalized(settings.eqBandsDb),
                                presetLabel = settings.eqPreset,
                                tint = p.textPrimary,
                                onClick = null
                            )
                            Text("EQ", color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val nextEn = true
                                    controller.settingsStore.update { it.copy(subtitlesEnabled = nextEn) }
                                    activeItem.resolvedPayload?.subtitle?.let { sub ->
                                        mediaEngine.loadSubtitlesFromUrl(sub.url, sub.headers)
                                    }
                                    controller.setShowSubtitlesSheet(true)
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CaptionsIcon(
                                enabled = settings.subtitlesEnabled,
                                tint = if (settings.subtitlesEnabled) p.accentText else p.textPrimary,
                                onClick = null
                            )
                            Text("Subs", color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { controller.cycleAbLoop() }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AbLoopIcon(
                                phase = ui.abPhase,
                                tint = if (ui.abPhase != com.yplay.player.ui.icons.AbLoopPhase.OFF) p.accentText else p.textPrimary,
                                onClick = null
                            )
                            Text("A-B Loop", color = p.textSecondary, fontSize = 11.sp, maxLines = 1)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.click()
                                    showSleepPresetSheet = true
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SleepTimerIcon(
                                active = ui.sleepRemainingMs > 0L || ui.sleepEndOfVideo,
                                remainingFraction = if (ui.sleepTotalMs > 0L) ui.sleepRemainingMs.toFloat() / ui.sleepTotalMs.toFloat() else 0f,
                                minutesLeft = (ui.sleepRemainingMs / 60_000L).toInt().coerceAtLeast(1),
                                tint = if (ui.sleepRemainingMs > 0L || ui.sleepEndOfVideo) p.accentText else p.textPrimary,
                                onClick = null
                            )
                            Text(
                                text = when {
                                    ui.sleepEndOfVideo -> "End"
                                    ui.sleepRemainingMs > 0L -> "${ui.sleepRemainingMs / 60_000L + 1}m"
                                    else -> "Sleep"
                                },
                                color = p.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { controller.cycleAspectMode() }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.defaultMinSize(44.dp, 44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AspectFitIcon(
                                    mode = ui.aspectMode,
                                    size = 22.dp,
                                    tint = if (ui.aspectMode != "contain") p.accentText else p.textPrimary
                                )
                            }
                            Text(
                                text = when (ui.aspectMode) {
                                    "cover" -> "Fill"
                                    "fill" -> "Stretch"
                                    else -> "Fit"
                                },
                                color = if (ui.aspectMode != "contain") p.accentText else p.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                fontWeight = if (ui.aspectMode != "contain") FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Up Next Queue
                if (ui.queue.size > 1) {
                    YSectionLabel("Up Next (${ui.queue.size})")
                    ui.queue.forEachIndexed { idx, qItem ->
                        if (idx == ui.queueIndex) return@forEachIndexed
                        YFlatListRow(
                            title = qItem.title,
                            subtitle = qItem.subtitle.ifBlank { if (qItem.isLocal) "Local" else "Queue" },
                            leading = {
                                YProgressThumbnail(
                                    sourceUrl = qItem.sourceUrl,
                                    thumbUrl = qItem.thumbUrl,
                                    isLocal = qItem.isLocal,
                                    isLive = qItem.isLive,
                                    cornerRadius = YTokens.RadiusChip,
                                    modifier = Modifier.width(96.dp)
                                )
                            },
                            onClick = { controller.startQueuePlayback(ui.queue, idx) }
                        )
                    }
                }
            }
        }
    }

    // Quality Picker Sheet (PlayerP-quality.dc.html)
    if (ui.showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { controller.setShowQualitySheet(false) },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quality", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                PlayerQualityBufferLineLeaf(
                    snapshotFlow = snapshotFlow,
                    videoHeight = status.videoHeight,
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                YSecondaryPill(
                    text = "Auto (Adapts to network)",
                    selected = ui.selectedQualityId == "auto",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        controller.selectQuality("auto")
                        controller.setShowQualitySheet(false)
                    }
                )
                ui.availableQualities.forEach { q ->
                    YSecondaryPill(
                        text = "${q.label} • ${q.type.uppercase()}",
                        selected = ui.selectedQualityId == q.id,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            controller.selectQuality(q.id)
                            controller.setShowQualitySheet(false)
                        }
                    )
                }
                YSecondaryPill(
                    text = "Audio only (Saves data)",
                    selected = ui.audioOnly,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        controller.selectQuality("audio")
                        controller.setShowQualitySheet(false)
                    }
                )
                YDivider()
                YToggleRow(
                    title = "Data saver",
                    subtitle = "Cap mobile data streams at 480p",
                    checked = settings.dataSaverMax480p,
                    onCheckedChange = { checked ->
                        controller.settingsStore.update { it.copy(dataSaverMax480p = checked) }
                    }
                )
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // Audio & 10-Band Parametric Preamp EQ Sheet (Part F)
    if (ui.showAudioEqSheet) {
        ModalBottomSheet(
            onDismissRequest = { controller.setShowAudioEqSheet(false) },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                YPlayTenBandEqPanel(
                    settings = settings,
                    onApplyLive = { enabled, preampDb, autoHeadroom, bandsDb ->
                        controller.updateEqLive(enabled, preampDb, autoHeadroom, bandsDb)
                    },
                    onCommitSettings = { mutator ->
                        controller.commitEqSettings(mutator)
                    },
                    onSaveCustomPreset = { preampDb, bandsDb ->
                        controller.saveCustomEqPreset(preampDb, bandsDb)
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Subtitles & Multi-Track Selector Sheet
    if (ui.showSubtitlesSheet) {
        ModalBottomSheet(
            onDismissRequest = { controller.setShowSubtitlesSheet(false) },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Subtitles & Sync", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                YToggleRow(
                    title = "Show subtitles",
                    checked = settings.subtitlesEnabled,
                    onCheckedChange = { en ->
                        controller.settingsStore.update { it.copy(subtitlesEnabled = en) }
                        mediaEngine.setEmbeddedCaptionsEnabled(en)
                    }
                )
                if (ui.availableSubtitles.isNotEmpty()) {
                    YSectionLabel("Available caption tracks")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YGhostChip(
                            label = "Off",
                            selected = !settings.subtitlesEnabled,
                            onClick = { controller.selectSubtitleChoice(null) }
                        )
                        ui.availableSubtitles.take(8).forEach { sub ->
                            val lbl = sub.label.ifBlank { sub.lang.ifBlank { "CC" } }
                            YGhostChip(
                                label = lbl,
                                selected = settings.subtitlesEnabled && ui.selectedSubtitleUrl == sub.url,
                                onClick = { controller.selectSubtitleChoice(sub) }
                            )
                        }
                    }
                }
                YGhostChip(
                    label = "Load .srt / .vtt / .ttml file from device",
                    onClick = {
                        controller.setShowSubtitlesSheet(false)
                        controller.launchSubtitlePicker()
                    }
                )
                Text("Caption delay: ${settings.captionDelayMs} ms", color = p.textPrimary, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-500L to "-0.5s", -100L to "-0.1s", 0L to "Reset", 100L to "+0.1s", 500L to "+0.5s").forEach { (delta, lbl) ->
                        YSecondaryPill(
                            text = lbl,
                            onClick = {
                                val nextMs = if (delta == 0L) 0L else (settings.captionDelayMs + delta).coerceIn(-10_000L, 10_000L)
                                controller.settingsStore.update { it.copy(captionDelayMs = nextMs) }
                                mediaEngine.setSubtitleOffsetMs(nextMs)
                            }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // Sleep Timer Presets Sheet
    if (showSleepPresetSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSleepPresetSheet = false },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sleep Timer", color = p.textPrimary, style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = when {
                        ui.sleepEndOfVideo -> "Will pause cleanly at the end of current track"
                        ui.sleepRemainingMs > 0L -> "${(ui.sleepRemainingMs / 60_000L + 1)} minutes remaining"
                        else -> "Automatically pause playback after a duration"
                    },
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YSecondaryPill(
                        text = "Off",
                        selected = !ui.sleepEndOfVideo && ui.sleepRemainingMs <= 0L,
                        onClick = {
                            controller.setSleepTimerPreset(null, endOfVideo = false)
                            showSleepPresetSheet = false
                        }
                    )
                    listOf(15, 30, 60).forEach { mins ->
                        YSecondaryPill(
                            text = "${mins}m",
                            selected = ui.sleepTotalMs == mins * 60_000L && ui.sleepRemainingMs > 0L,
                            onClick = {
                                controller.setSleepTimerPreset(mins, endOfVideo = false)
                                showSleepPresetSheet = false
                            }
                        )
                    }
                    YSecondaryPill(
                        text = "End of video",
                        selected = ui.sleepEndOfVideo,
                        onClick = {
                            controller.setSleepTimerPreset(null, endOfVideo = true)
                            showSleepPresetSheet = false
                        }
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun HudIconButtonContainer(
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.46f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = scrimAlpha))
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
        )
        content()
    }
}

@Composable
private fun BoxScope.PlayerCaptionOverlayLeaf(
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    subtitlesEnabled: Boolean,
    isPipMode: Boolean,
    hudVisible: Boolean,
    isFullscreen: Boolean,
    hudLocked: Boolean,
    captionBgAlpha: Float,
    captionSizeSp: Int
) {
    if (!subtitlesEnabled || isPipMode || (hudVisible && !isFullscreen && !hudLocked)) return
    val snap by snapshotFlow.collectAsState()
    val cueText = snap.activeCueText
    if (!cueText.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = if (hudVisible && !hudLocked) 70.dp else 14.dp,
                    start = 24.dp,
                    end = 24.dp
                )
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = captionBgAlpha))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = cueText,
                color = Color.White,
                fontSize = captionSizeSp.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PlayerQualityBufferLineLeaf(
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    videoHeight: Int,
    color: Color,
    style: androidx.compose.ui.text.TextStyle
) {
    val snap by snapshotFlow.collectAsState()
    Text(
        text = "Buffered ${(snap.bufferedMs / 1000L)}s • Live ${videoHeight}p",
        color = color,
        style = style
    )
}

@Composable
private fun PlayerTimeAndScrubberBar(
    hudBgAlpha: Float,
    accentColor: Color,
    showProgress: Boolean,
    showTime: Boolean,
    isLive: Boolean,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    isFullscreen: Boolean,
    playbackRate: Float,
    abPhase: com.yplay.player.ui.icons.AbLoopPhase,
    abStartMs: Long,
    abEndMs: Long,
    sleepTotalMs: Long,
    sleepRemainingMs: Long,
    sleepEndOfVideo: Boolean,
    aspectMode: String,
    orientationMode: String,
    volStep: Int,
    isMuted: Boolean,
    volumePercent: Int,
    twinsActive: Boolean,
    twinsPeerCount: Int,
    twinsRoomCode: String,
    twinsChatOpen: Boolean,
    onToggleTwinsChat: () -> Unit,
    onTouchBump: () -> Unit,
    onScrubTick: () -> Unit,
    onCommitSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleAb: () -> Unit,
    onOpenSleepPresets: () -> Unit,
    onCycleAspect: () -> Unit,
    onToggleMute: () -> Unit,
    onCycleOrientation: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snap by snapshotFlow.collectAsState()
    val posMs = snap.positionMs.coerceAtLeast(0L)
    val durMs = snap.durationMs.coerceAtLeast(0L)
    val bufferedMs = snap.bufferedMs.coerceAtLeast(0L)
    val liveNow = isLive || snap.isLive
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewMs by remember { mutableLongStateOf(0L) }
    var lastDetentBucket by remember { mutableIntStateOf(0) }
    var showRemaining by remember { mutableStateOf(false) }
    val latestDurMs by rememberUpdatedState(durMs)
    val latestPosMs by rememberUpdatedState(posMs)

    val displayedMs = if (isDragging) dragPreviewMs else posMs

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = hudBgAlpha.coerceAtLeast(0.76f)))
                )
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (showProgress && !liveNow && durMs > 0L) {
            val fraction = (displayedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
            val bufferedFrac = (bufferedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            val dMs = latestDurMs
                            if (dMs <= 0L) return@detectTapGestures
                            onTouchBump()
                            onScrubTick()
                            val f = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onCommitSeek((f * dMs).toLong())
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { off ->
                                onTouchBump()
                                val dMs = latestDurMs
                                isDragging = true
                                val f = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val startTarget = if (dMs > 0L) (f * dMs).toLong() else latestPosMs
                                dragPreviewMs = startTarget
                                lastDetentBucket = (startTarget / 5000L).toInt()
                                onScrubTick()
                            },
                            onDrag = { change, _ ->
                                val dMs = latestDurMs
                                if (dMs <= 0L) return@detectDragGestures
                                change.consume()
                                onTouchBump()
                                val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val target = (f * dMs).toLong()
                                dragPreviewMs = target
                                val bucket = (target / 5000L).toInt()
                                if (bucket != lastDetentBucket) {
                                    lastDetentBucket = bucket
                                    onScrubTick()
                                }
                            },
                            onDragEnd = {
                                if (latestDurMs > 0L) onCommitSeek(dragPreviewMs)
                                isDragging = false
                            },
                            onDragCancel = {
                                isDragging = false
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                val trackW = maxWidth
                if (isDragging) {
                    Box(
                        modifier = Modifier
                            .offset(x = ((trackW - 56.dp) * fraction).coerceAtLeast(0.dp), y = (-22).dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.85f))
                            .border(1.dp, accentColor.copy(alpha = 0.6f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = formatDurationMs(dragPreviewMs),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    // Buffered segment layer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bufferedFrac)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.42f))
                    )
                    // Active playback fill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                if (abPhase != com.yplay.player.ui.icons.AbLoopPhase.OFF && abStartMs > 0L) {
                    val aFrac = (abStartMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .padding(start = ((trackW - 2.dp) * aFrac).coerceAtLeast(0.dp))
                            .size(width = 2.dp, height = 10.dp)
                            .background(Color.White)
                    )
                }
                if (abPhase == com.yplay.player.ui.icons.AbLoopPhase.LOOP_ACTIVE && abEndMs > abStartMs) {
                    val bFrac = (abEndMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .padding(start = ((trackW - 2.dp) * bFrac).coerceAtLeast(0.dp))
                            .size(width = 2.dp, height = 10.dp)
                            .background(Color.White)
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(start = ((trackW - 12.dp) * fraction).coerceAtLeast(0.dp))
                        .size(if (isDragging) 14.dp else 12.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, accentColor, CircleShape)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showTime) {
                val timeLabel = when {
                    liveNow -> "LIVE"
                    showRemaining && durMs > 0L -> "-${formatDurationMs((durMs - displayedMs).coerceAtLeast(0L))} / ${formatDurationMs(durMs)}"
                    else -> "${formatDurationMs(displayedMs)} / ${formatDurationMs(durMs)}"
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.44f))
                        .clickable { showRemaining = !showRemaining }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = timeLabel,
                        color = if (isDragging) accentColor else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (twinsChatOpen && twinsRoomCode.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TwinsLockIcon(tint = Color.White.copy(alpha = 0.9f), size = 12.dp)
                        Text(
                            text = twinsRoomCode,
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                // Chat button sits on the hybrid bottom controls row (never beside Audio in top bar)
                val chatOnAccent = if (accentColor == Color.White) Color.Black else Color.White
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (twinsChatOpen) accentColor else Color.Black.copy(alpha = 0.52f))
                        .border(
                            0.75.dp,
                            if (twinsChatOpen) Color.Transparent else if (twinsActive) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f),
                            CircleShape
                        )
                        .clickable {
                            onTouchBump()
                            onToggleTwinsChat()
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TwinsHeartsIcon(
                        tint = if (twinsChatOpen) chatOnAccent else if (twinsActive) accentColor else Color.White,
                        size = 14.dp
                    )
                    Text(
                        text = if (twinsActive) "Chat · $twinsPeerCount" else "Chat",
                        color = if (twinsChatOpen) chatOnAccent else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                // Hide extra hybrid control buttons while TWINS Chat is open
                if (!twinsChatOpen) {
                HudIconButtonContainer(scrimAlpha = 0.44f) {
                    VolumeIcon(
                        levelStep = volStep,
                        muted = isMuted,
                        volumePercent = volumePercent,
                        isDragging = false,
                        tint = if (isMuted) accentColor else Color.White,
                        onClick = {
                            onTouchBump()
                            onToggleMute()
                        }
                    )
                }
                HudIconButtonContainer(scrimAlpha = 0.44f) {
                    SpeedIcon(
                        speed = playbackRate,
                        tint = Color.White,
                        onClick = {
                            onTouchBump()
                            onCycleSpeed()
                        }
                    )
                }
                HudIconButtonContainer(scrimAlpha = 0.44f) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(44.dp, 44.dp)
                            .clip(CircleShape)
                            .clickable {
                                onTouchBump()
                                onCycleAspect()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AspectFitIcon(
                            mode = aspectMode,
                            size = 20.dp,
                            tint = if (aspectMode != "contain") accentColor else Color.White
                        )
                    }
                }
                if (isFullscreen) {
                    HudIconButtonContainer(scrimAlpha = 0.44f) {
                        AbLoopIcon(
                            phase = abPhase,
                            tint = if (abPhase != com.yplay.player.ui.icons.AbLoopPhase.OFF) accentColor else Color.White,
                            onClick = {
                                onTouchBump()
                                onCycleAb()
                            }
                        )
                    }
                    HudIconButtonContainer(scrimAlpha = 0.44f) {
                        SleepTimerIcon(
                            active = sleepRemainingMs > 0L || sleepEndOfVideo,
                            remainingFraction = if (sleepTotalMs > 0L) sleepRemainingMs.toFloat() / sleepTotalMs.toFloat() else 0f,
                            minutesLeft = (sleepRemainingMs / 60_000L).toInt().coerceAtLeast(1),
                            tint = if (sleepRemainingMs > 0L || sleepEndOfVideo) accentColor else Color.White,
                            onClick = {
                                onTouchBump()
                                onOpenSleepPresets()
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .clickable {
                                onTouchBump()
                                onCycleOrientation()
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (orientationMode) {
                                "landscape" -> "Land"
                                "portrait" -> "Port"
                                else -> "Auto"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                }
                HudIconButtonContainer(scrimAlpha = 0.44f) {
                    FullscreenIcon(
                        isFullscreen = isFullscreen,
                        tint = Color.White,
                        onClick = {
                            onTouchBump()
                            onToggleFullscreen()
                        }
                    )
                }
            }
        }
    }
}
