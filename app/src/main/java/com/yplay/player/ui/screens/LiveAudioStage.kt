package com.yplay.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.data.YPlaySettings
import com.yplay.player.media.rememberWebpThumbnailState
import com.yplay.player.playback.AudioVisualizerBridge
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.playback.NativePlaybackSnapshot
import com.yplay.player.playback.NativePlaybackStatus
import kotlinx.coroutines.flow.StateFlow
import com.yplay.player.ui.components.YFlatListRow
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.YSectionLabel
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.components.yPressScaleClickable
import com.yplay.player.ui.icons.AbLoopPhase
import com.yplay.player.ui.icons.ChevronIcon
import com.yplay.player.ui.icons.EqualizerIcon
import com.yplay.player.ui.icons.MoreVertIcon
import com.yplay.player.ui.icons.PlayPauseIcon
import com.yplay.player.ui.icons.PlaylistQueueIcon
import com.yplay.player.ui.icons.RepeatIcon
import com.yplay.player.ui.icons.ShuffleIcon
import com.yplay.player.ui.icons.SkipTrackIcon
import com.yplay.player.ui.icons.SleepTimerIcon
import com.yplay.player.ui.icons.SpeedIcon
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.RepeatMode
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.sin

/**
 * Approved Page 3 Audio Now Playing experience (Part E):
 * Collapse chevron + "Now playing" + More menu, 72% square continuous-corner album art
 * with subtle bass halo, 24dp spacer, title & artist, 2dp FFT stems + waveform scrubber,
 * Shuffle / Prev / 64dp crimson Play-Pause / Next / Repeat, EQ / Speed / Sleep / Queue strip,
 * and interactive synced lyrics panel. Works seamlessly in both AMOLED Dark and Light themes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveAudioStage(
    activeItem: PlayerQueueItem,
    ui: NativeUiState,
    settings: YPlaySettings,
    status: NativePlaybackStatus,
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    mediaEngine: NativeMediaEngine,
    controller: YPlayController,
    onOpenEq: () -> Unit,
    onOpenSleepPresets: () -> Unit,
    onOpenSubtitles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val bridge = remember(ctx) { AudioVisualizerBridge(ctx.applicationContext) }
    val frame by bridge.frame.collectAsState()
    val batterySaver = remember(ui.audioOnly, status.isPlaying) { bridge.isBatterySaverActive() }
    val calmFallback = reducedMotion || batterySaver || !settings.audioLiveFft

    var prevBass by remember { mutableFloatStateOf(0f) }
    var lastBeatHapticMs by remember { mutableLongStateOf(0L) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    DisposableEffect(bridge) {
        onDispose { bridge.release() }
    }

    LaunchedEffect(ui.audioOnly, status.audioSessionId, status.isPlaying, settings.audioLiveFft, reducedMotion, ui.hasRecordAudioPermission) {
        bridge.updateSession(
            audioSessionId = status.audioSessionId,
            isPlaying = status.isPlaying,
            enabled = settings.audioLiveFft && ui.audioOnly,
            reducedMotion = reducedMotion
        )
    }

    LaunchedEffect(ui.audioOnly, status.isPlaying, calmFallback) {
        if (!ui.audioOnly) return@LaunchedEffect
        bridge.tickProceduralFallback(
            positionMs = mediaEngine.snapshot.value.positionMs,
            isPlaying = status.isPlaying,
            calmIdle = calmFallback
        )
        if (calmFallback) return@LaunchedEffect
        while (isActive) {
            delay(50L)
            bridge.tickProceduralFallback(
                positionMs = mediaEngine.snapshot.value.positionMs,
                isPlaying = mediaEngine.snapshot.value.isPlaying,
                calmIdle = false
            )
        }
    }

    // Optional light haptic tick on bass transients
    LaunchedEffect(frame.bassEnergy, status.isPlaying, settings.audioBeatHaptics, calmFallback) {
        if (!calmFallback && settings.audioBeatHaptics && status.isPlaying) {
            val b = frame.bassEnergy
            val now = System.currentTimeMillis()
            if (b > 0.62f && prevBass <= 0.56f && now - lastBeatHapticMs >= 420L) {
                lastBeatHapticMs = now
                haptics.tick()
            }
            prevBass = b
        } else {
            prevBass = frame.bassEnergy
        }
    }

    val thumbBitmap by rememberWebpThumbnailState(
        sourceUrl = activeItem.sourceUrl,
        thumbUrl = activeItem.thumbUrl,
        isLocal = activeItem.isLocal
    )
    val scaleFactor = if (calmFallback || !status.isPlaying) 1.0f else (1.0f + frame.bassEnergy * 0.045f)
    val haloAlpha = if (calmFallback) 0.14f else (0.14f + frame.bassEnergy * 0.24f).coerceIn(0.12f, 0.38f)
    val artistSubtitle = remember(activeItem) {
        val raw = activeItem.subtitle.trim()
        when {
            raw.equals("Local", ignoreCase = true) || raw.isBlank() -> {
                if (activeItem.isLocal) "Local audio" else "Stream audio"
            }
            else -> raw
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        p.accent.copy(alpha = haloAlpha * 0.85f),
                        p.bg,
                        p.bg
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = YTokens.Space16, vertical = YTokens.Space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
    ) {
        // Minimal top header: collapse chevron left, "Now playing" center, More menu right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .yPressScaleClickable {
                        haptics.click()
                        controller.minimizePlayer()
                    },
                contentAlignment = Alignment.Center
            ) {
                ChevronIcon(
                    down = true,
                    size = 20.dp,
                    tint = p.textPrimary,
                    contentDescription = "Minimize player"
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (activeItem.isLive || status.isLive) "Now playing · LIVE" else "Now playing",
                    color = if (activeItem.isLive || status.isLive) p.accentText else p.textPrimary,
                    fontSize = YTokens.TextBody,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                val statusMeta = when {
                    calmFallback -> "Calm audio mode"
                    frame.isLiveSessionActive -> "Live session FFT"
                    settings.audioCrossfadeSec > 0 -> "Fade ${settings.audioCrossfadeSec}s"
                    else -> "Float audio engine"
                }
                Text(
                    text = statusMeta,
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = YTokens.TouchTargetMin, minHeight = YTokens.TouchTargetMin)
                        .clip(CircleShape)
                        .yPressScaleClickable { showMoreMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    MoreVertIcon(tint = p.textPrimary, contentDescription = "Audio options")
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Switch to Video mode") },
                        onClick = {
                            showMoreMenu = false
                            controller.toggleAudioOnly()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("+ Add to playlist") },
                        onClick = {
                            showMoreMenu = false
                            controller.setPlaylistPickerFor(activeItem)
                        }
                    )
                    if (!activeItem.isLocal) {
                        DropdownMenuItem(
                            text = { Text("Download audio / video") },
                            onClick = {
                                showMoreMenu = false
                                controller.openDownloadSheet(activeItem)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share link") },
                            onClick = {
                                showMoreMenu = false
                                controller.shareItemLink(activeItem)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            val fadeTxt = if (settings.audioCrossfadeSec == 0) "Off" else "${settings.audioCrossfadeSec}s"
                            Text("Track crossfade: $fadeTxt")
                        },
                        onClick = {
                            showMoreMenu = false
                            val steps = listOf(0, 2, 4, 6)
                            val next = steps[(steps.indexOf(settings.audioCrossfadeSec).let { if (it < 0) 0 else it } + 1) % steps.size]
                            controller.settingsStore.update { it.copy(audioCrossfadeSec = next) }
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            val abTxt = when (ui.abPhase) {
                                AbLoopPhase.OFF -> "Off"
                                AbLoopPhase.A_SET -> "Point A set"
                                AbLoopPhase.LOOP_ACTIVE -> "Active"
                            }
                            Text("A-B Loop ($abTxt)")
                        },
                        onClick = {
                            showMoreMenu = false
                            controller.cycleAbLoop()
                        }
                    )
                    if (!ui.hasRecordAudioPermission && settings.audioLiveFft) {
                        DropdownMenuItem(
                            text = { Text("Enable live session mic") },
                            onClick = {
                                showMoreMenu = false
                                controller.requestRecordAudioPermission()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Lyrics & captions") },
                        onClick = {
                            showMoreMenu = false
                            onOpenSubtitles()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Close player") },
                        onClick = {
                            showMoreMenu = false
                            controller.closePlayerCompletely()
                        }
                    )
                }
            }
        }

        // Centered 72% square artwork with 28dp Apple-style continuous rounded corners
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .widthIn(max = 280.dp)
                .aspectRatio(1f)
                .graphicsLayer(scaleX = scaleFactor, scaleY = scaleFactor)
                .clip(RoundedCornerShape(YTokens.RadiusOuter))
                .background(Brush.linearGradient(listOf(p.heroStart, p.surfaceSolid)))
                .border(1.dp, p.accent.copy(alpha = haloAlpha + 0.14f), RoundedCornerShape(YTokens.RadiusOuter)),
            contentAlignment = Alignment.Center
        ) {
            val artBmp = thumbBitmap
            if (artBmp != null) {
                Image(
                    bitmap = artBmp,
                    contentDescription = activeItem.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                YPlayBrandMark(modifier = Modifier.size(64.dp), accent = p.accent)
            }
        }

        // Exact 20dp rhythm spacer above Title & Artist
        Spacer(Modifier.height(YTokens.Space8))

        // Track title (Display 22sp Bold, max 2 lines) & Artist (14sp Regular, 1 line)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YTokens.Space8),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = activeItem.title,
                color = p.textPrimary,
                fontSize = YTokens.TextDisplay,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = artistSubtitle,
                color = p.textSecondary,
                fontSize = YTokens.TextBody,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(YTokens.Space4))

        // 2.dp Hairline Waveform Scrubber (elapsed left, total/remaining right)
        AudioWaveformScrubberLeaf(
            snapshotFlow = snapshotFlow,
            activeItemIsLive = activeItem.isLive,
            statusIsLive = status.isLive,
            abPhase = ui.abPhase,
            abStartMs = ui.abStartMs,
            abEndMs = ui.abEndMs,
            showRemaining = showRemainingTime,
            accentColor = p.accent,
            activeTrackBg = p.textMuted.copy(alpha = 0.22f),
            bufferedTrackBg = p.textMuted.copy(alpha = 0.48f),
            primaryTextColor = p.textPrimary,
            secondaryTextColor = p.textSecondary,
            markerColor = p.textPrimary,
            onToggleRemaining = { showRemainingTime = !showRemainingTime },
            onScrubTick = { haptics.tick() },
            onCommitSeek = { ms -> mediaEngine.control("seek_ms", ms.toString()) }
        )

        // 5-button primary transport row: Shuffle, Prev, 64dp crimson Play/Pause, Next, Repeat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space16, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .yPressScaleClickable {
                        haptics.tick()
                        controller.toggleShuffle()
                    },
                contentAlignment = Alignment.Center
            ) {
                ShuffleIcon(
                    active = ui.shuffleEnabled,
                    tint = if (ui.shuffleEnabled) p.accentText else p.textSecondary
                )
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .yPressScaleClickable {
                        haptics.click()
                        controller.playPrevInQueue()
                    },
                contentAlignment = Alignment.Center
            ) {
                SkipTrackIcon(next = false, size = 24.dp, tint = p.textPrimary)
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(p.accent)
                    .yPressScaleClickable {
                        haptics.click()
                        mediaEngine.control("toggle")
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
                    .yPressScaleClickable {
                        haptics.click()
                        controller.playNextInQueue()
                    },
                contentAlignment = Alignment.Center
            ) {
                SkipTrackIcon(next = true, size = 24.dp, tint = p.textPrimary)
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .yPressScaleClickable {
                        haptics.tick()
                        controller.cycleRepeatMode()
                    },
                contentAlignment = Alignment.Center
            ) {
                RepeatIcon(
                    active = ui.repeatMode != RepeatMode.OFF,
                    repeatOne = ui.repeatMode == RepeatMode.ONE,
                    tint = if (ui.repeatMode != RepeatMode.OFF) p.accentText else p.textSecondary
                )
            }
        }

        // Secondary 4-action strip: EQ, Speed, Sleep, Queue
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                    .clip(RoundedCornerShape(YTokens.RadiusChip))
                    .yPressScaleClickable {
                        haptics.click()
                        onOpenEq()
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EqualizerIcon(
                    bandLevelsNormalized = YPlaySettings.toSixStemNormalized(settings.eqBandsDb),
                    presetLabel = settings.eqPreset,
                    tint = if (settings.eqEnabled) p.accentText else p.textPrimary,
                    enforceTouchTarget = false,
                    onClick = null
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "EQ",
                    color = if (settings.eqEnabled) p.accentText else p.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                    .clip(RoundedCornerShape(YTokens.RadiusChip))
                    .yPressScaleClickable {
                        haptics.tick()
                        val rates = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f)
                        val curIdx = rates.indexOfFirst { abs(it - status.playbackRate) < 0.1f }.let { if (it < 0) 1 else it }
                        mediaEngine.control("set_rate", rates[(curIdx + 1) % rates.size].toString())
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SpeedIcon(
                    speed = status.playbackRate,
                    tint = if (abs(status.playbackRate - 1.0f) > 0.05f) p.accentText else p.textPrimary,
                    onClick = null
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${status.playbackRate}x",
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                    .clip(RoundedCornerShape(YTokens.RadiusChip))
                    .yPressScaleClickable {
                        haptics.click()
                        onOpenSleepPresets()
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val sleepActive = ui.sleepRemainingMs > 0L || ui.sleepEndOfVideo
                SleepTimerIcon(
                    active = sleepActive,
                    remainingFraction = if (ui.sleepTotalMs > 0L) ui.sleepRemainingMs.toFloat() / ui.sleepTotalMs.toFloat() else 0f,
                    minutesLeft = (ui.sleepRemainingMs / 60_000L).toInt().coerceAtLeast(1),
                    tint = if (sleepActive) p.accentText else p.textPrimary,
                    onClick = null
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        ui.sleepEndOfVideo -> "End"
                        ui.sleepRemainingMs > 0L -> "${ui.sleepRemainingMs / 60_000L + 1}m"
                        else -> "Sleep"
                    },
                    color = if (sleepActive) p.accentText else p.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = YTokens.TouchTargetMin)
                    .clip(RoundedCornerShape(YTokens.RadiusChip))
                    .yPressScaleClickable {
                        haptics.click()
                        showQueueSheet = true
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PlaylistQueueIcon(
                    size = 24.dp,
                    tint = p.textPrimary,
                    contentDescription = "Queue"
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (ui.queue.size > 1) "Queue (${ui.queue.size})" else "Queue",
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(YTokens.Space8))
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = p.surfaceSolid
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
                verticalArrangement = Arrangement.spacedBy(YTokens.Space8)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YSectionLabel("Up Next")
                    Text("${ui.queue.size} tracks", color = p.textMuted, fontSize = YTokens.TextCaption)
                }
                if (ui.queue.isEmpty()) {
                    Text("Only the active track is queued.", color = p.textSecondary, fontSize = YTokens.TextBody)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        itemsIndexed(ui.queue, key = { idx, item -> "aq_${idx}_${item.id}" }) { idx, item ->
                            val isCurrent = idx == ui.queueIndex
                            YFlatListRow(
                                title = item.title,
                                subtitle = if (isCurrent) "Playing now · ${item.subtitle}" else item.subtitle,
                                leading = {
                                    YProgressThumbnail(
                                        sourceUrl = item.sourceUrl,
                                        thumbUrl = item.thumbUrl,
                                        isLocal = item.isLocal,
                                        isLive = item.isLive,
                                        cornerRadius = YTokens.RadiusChip,
                                        modifier = Modifier.width(64.dp)
                                    )
                                },
                                trailing = if (isCurrent) {
                                    {
                                        Text(
                                            text = "Active",
                                            color = p.accentText,
                                            fontSize = YTokens.TextCaption,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showQueueSheet = false
                                    controller.startQueuePlayback(ui.queue, idx)
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(YTokens.Space16))
            }
        }
    }
}

@Composable
private fun AudioWaveformScrubberLeaf(
    snapshotFlow: StateFlow<NativePlaybackSnapshot>,
    activeItemIsLive: Boolean,
    statusIsLive: Boolean,
    abPhase: AbLoopPhase,
    abStartMs: Long,
    abEndMs: Long,
    showRemaining: Boolean,
    accentColor: Color,
    activeTrackBg: Color,
    bufferedTrackBg: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    markerColor: Color,
    onToggleRemaining: () -> Unit,
    onScrubTick: () -> Unit,
    onCommitSeek: (Long) -> Unit
) {
    val snap by snapshotFlow.collectAsState()
    AudioWaveformScrubber(
        posMs = snap.positionMs.coerceAtLeast(0L),
        durMs = snap.durationMs.coerceAtLeast(0L),
        bufferedMs = snap.bufferedMs.coerceAtLeast(0L),
        isLive = activeItemIsLive || statusIsLive || snap.isLive,
        abPhase = abPhase,
        abStartMs = abStartMs,
        abEndMs = abEndMs,
        showRemaining = showRemaining,
        accentColor = accentColor,
        activeTrackBg = activeTrackBg,
        bufferedTrackBg = bufferedTrackBg,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor,
        markerColor = markerColor,
        onToggleRemaining = onToggleRemaining,
        onScrubTick = onScrubTick,
        onCommitSeek = onCommitSeek
    )
}

@Composable
private fun AudioWaveformScrubber(
    posMs: Long,
    durMs: Long,
    bufferedMs: Long,
    isLive: Boolean,
    abPhase: AbLoopPhase,
    abStartMs: Long,
    abEndMs: Long,
    showRemaining: Boolean,
    accentColor: Color,
    activeTrackBg: Color,
    bufferedTrackBg: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    markerColor: Color,
    onToggleRemaining: () -> Unit,
    onScrubTick: () -> Unit,
    onCommitSeek: (Long) -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragPreviewMs by remember { mutableLongStateOf(posMs) }
    var lastBucket by remember { mutableIntStateOf(0) }
    val latestDurMs by rememberUpdatedState(durMs)
    val latestPosMs by rememberUpdatedState(posMs)
    val displayedMs = if (isDragging) dragPreviewMs else posMs

    val waveHeights = remember {
        FloatArray(64) { i ->
            (0.26f + 0.68f * abs(sin(i * 0.43f + 0.9f))).coerceIn(0.18f, 0.95f)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (!isLive && durMs > 0L) {
            val frac = (displayedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
            val bufFrac = (bufferedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(YTokens.TouchTargetMin)
                    .pointerInput(Unit) {
                        detectTapGestures { off ->
                            val d = latestDurMs
                            if (d <= 0L) return@detectTapGestures
                            onScrubTick()
                            onCommitSeek(((off.x / size.width.coerceAtLeast(1)) * d).toLong().coerceIn(0L, d))
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { off ->
                                isDragging = true
                                val d = latestDurMs
                                dragPreviewMs = if (d > 0L) ((off.x / size.width.coerceAtLeast(1)) * d).toLong() else latestPosMs
                                lastBucket = (dragPreviewMs / 5000L).toInt()
                                onScrubTick()
                            },
                            onDrag = { ch, _ ->
                                val d = latestDurMs
                                if (d <= 0L) return@detectDragGestures
                                ch.consume()
                                val target = ((ch.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * d).toLong()
                                dragPreviewMs = target
                                val b = (target / 5000L).toInt()
                                if (b != lastBucket) {
                                    lastBucket = b
                                    onScrubTick()
                                }
                            },
                            onDragEnd = {
                                if (latestDurMs > 0L) onCommitSeek(dragPreviewMs)
                                isDragging = false
                            },
                            onDragCancel = { isDragging = false }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                    val strokePx = 2.dp.toPx()
                    val step = size.width / waveHeights.size
                    val midY = size.height * 0.5f
                    for (i in waveHeights.indices) {
                        val barFrac = i.toFloat() / waveHeights.size.toFloat()
                        val col = when {
                            barFrac <= frac -> accentColor
                            barFrac <= bufFrac -> bufferedTrackBg
                            else -> activeTrackBg
                        }
                        val h = waveHeights[i] * size.height * 0.85f
                        val x = (i + 0.5f) * step
                        drawLine(col, Offset(x, midY - h * 0.5f), Offset(x, midY + h * 0.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                    }
                    if (abPhase != AbLoopPhase.OFF && abStartMs > 0L) {
                        val ax = (abStartMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(markerColor, Offset(ax, 0f), Offset(ax, size.height), strokeWidth = 2.dp.toPx())
                    }
                    if (abPhase == AbLoopPhase.LOOP_ACTIVE && abEndMs > abStartMs) {
                        val bx = (abEndMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(markerColor, Offset(bx, 0f), Offset(bx, size.height), strokeWidth = 2.dp.toPx())
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isLive) "LIVE" else formatDurationMs(displayedMs),
                color = if (isDragging) accentColor else primaryTextColor,
                fontSize = YTokens.TextCaption,
                fontWeight = FontWeight.Medium
            )
            if (!isLive && durMs > 0L) {
                Text(
                    text = if (showRemaining) "-${formatDurationMs((durMs - displayedMs).coerceAtLeast(0L))}" else formatDurationMs(durMs),
                    color = secondaryTextColor,
                    fontSize = YTokens.TextCaption,
                    modifier = Modifier.clickable(onClick = onToggleRemaining)
                )
            }
        }
    }
}
