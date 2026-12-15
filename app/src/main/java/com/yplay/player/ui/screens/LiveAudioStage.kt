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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.yplay.player.playback.SubtitleCue
import com.yplay.player.ui.components.YGhostChip
import com.yplay.player.ui.components.formatDurationMs
import com.yplay.player.ui.icons.AbLoopIcon
import com.yplay.player.ui.icons.AbLoopPhase
import com.yplay.player.ui.icons.EqualizerIcon
import com.yplay.player.ui.icons.PlayPauseIcon
import com.yplay.player.ui.icons.Skip10Icon
import com.yplay.player.ui.icons.SkipTrackIcon
import com.yplay.player.ui.icons.YPlayBrandMark
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import com.yplay.player.ui.state.NativeUiState
import com.yplay.player.ui.state.PlayerQueueItem
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.ui.theme.LocalYPlayPalette
import com.yplay.player.ui.theme.YTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.sin

/**
 * Live Audio Mode stage placed cleanly below top chrome / outside the video HUD:
 * - 36 thin 2.dp FFT equalizer stems (session Visualizer or smooth procedural cadence)
 * - Breathing cover art with carmine halo + optional beat haptics
 * - 2.dp hairline waveform scrubber with A/B markers + drag time bubble
 * - Synced lyrics/captions transcript with 1-tap seek + crossfade chip
 * - Calm static layout under Reduce Motion / Battery Saver
 */
@Composable
fun LiveAudioStage(
    activeItem: PlayerQueueItem,
    ui: NativeUiState,
    settings: YPlaySettings,
    snap: NativePlaybackSnapshot,
    mediaEngine: NativeMediaEngine,
    controller: YPlayController,
    onOpenEq: () -> Unit,
    onOpenSubtitles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalYPlayPalette.current
    val ctx = LocalContext.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val bridge = remember(ctx) { AudioVisualizerBridge(ctx.applicationContext) }
    val frame by bridge.frame.collectAsState()
    val batterySaver = remember(ui.audioOnly, snap.isPlaying) { bridge.isBatterySaverActive() }
    val calmFallback = reducedMotion || batterySaver || !settings.audioLiveFft

    var prevBass by remember { mutableFloatStateOf(0f) }
    var lastBeatHapticMs by remember { mutableLongStateOf(0L) }
    var showRemainingTime by remember { mutableStateOf(false) }

    DisposableEffect(bridge) {
        onDispose { bridge.release() }
    }

    LaunchedEffect(ui.audioOnly, snap.audioSessionId, snap.isPlaying, settings.audioLiveFft, reducedMotion, ui.hasRecordAudioPermission) {
        bridge.updateSession(
            audioSessionId = snap.audioSessionId,
            isPlaying = snap.isPlaying,
            enabled = settings.audioLiveFft && ui.audioOnly,
            reducedMotion = reducedMotion
        )
    }

    // 20 Hz UI/procedural fallback ticker (stops completely when not in Audio Mode or when calm)
    LaunchedEffect(ui.audioOnly, snap.isPlaying, calmFallback) {
        if (!ui.audioOnly) return@LaunchedEffect
        bridge.tickProceduralFallback(snap.positionMs, snap.isPlaying, calmIdle = calmFallback)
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

    // Beat haptic pulse on rising bass transients
    LaunchedEffect(frame.bassEnergy, snap.isPlaying, settings.audioBeatHaptics, calmFallback) {
        if (!calmFallback && settings.audioBeatHaptics && snap.isPlaying) {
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
    val scaleFactor = if (calmFallback || !snap.isPlaying) 1.0f else (1.0f + frame.bassEnergy * 0.055f)
    val haloAlpha = if (calmFallback) 0.14f else (0.14f + frame.bassEnergy * 0.28f).coerceIn(0.12f, 0.45f)
    val cues: List<SubtitleCue> = remember(snap.subtitleCuesCount, snap.positionMs / 500L) {
        mediaEngine.getSubtitleCuesSnapshot()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        p.accent.copy(alpha = haloAlpha),
                        Color.Black
                    )
                )
            )
            .padding(horizontal = YTokens.Space16, vertical = YTokens.Space12),
        verticalArrangement = Arrangement.spacedBy(YTokens.Space12)
    ) {
        // Breathing artwork + title + live FFT status
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YTokens.Space16)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer(scaleX = scaleFactor, scaleY = scaleFactor)
                    .clip(RoundedCornerShape(YTokens.RadiusInner))
                    .background(Brush.linearGradient(listOf(p.heroStart, Color(0xFF0A0A0E))))
                    .border(1.dp, p.accent.copy(alpha = haloAlpha + 0.15f), RoundedCornerShape(YTokens.RadiusInner)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    YPlayBrandMark(modifier = Modifier.size(34.dp), accent = p.accent)
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = activeItem.title,
                    color = Color.White,
                    fontSize = YTokens.TextTitle,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeItem.subtitle.ifBlank { if (activeItem.isLocal) "Local Audio" else "Stream Audio" },
                    color = Color(0xFFB5BBC9),
                    fontSize = YTokens.TextCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!ui.hasRecordAudioPermission && settings.audioLiveFft && !calmFallback) {
                        YGhostChip(
                            label = "Live FFT mic opt-in",
                            onClick = { controller.requestRecordAudioPermission() }
                        )
                    } else {
                        Text(
                            text = when {
                                calmFallback -> "Calm Audio Mode"
                                frame.isLiveSessionActive -> "Live Session FFT"
                                else -> "Audio Pulse"
                            },
                            color = p.accentText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (settings.audioCrossfadeSec > 0) {
                        Text(
                            text = "· Fade ${settings.audioCrossfadeSec}s",
                            color = Color(0xFFA0A7B8),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // 36 slim 2.dp hairline FFT spectrum bars
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            val count = frame.bins.size.coerceAtLeast(1)
            val strokePx = 2.dp.toPx()
            val gap = size.width / count.toFloat()
            val maxH = size.height
            for (i in 0 until count) {
                val amp = frame.bins[i].coerceIn(0.05f, 1f)
                val barH = maxOf(4.dp.toPx(), maxH * amp)
                val x = (i + 0.5f) * gap
                val yTop = (maxH - barH) * 0.5f
                drawLine(
                    brush = Brush.verticalGradient(listOf(p.accentText, p.accent)),
                    start = Offset(x, yTop),
                    end = Offset(x, yTop + barH),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }

        // 2.dp Hairline Waveform Scrubber (with Buffered, A/B markers, drag bubble & remaining toggle)
        AudioWaveformScrubber(
            posMs = snap.positionMs.coerceAtLeast(0L),
            durMs = snap.durationMs.coerceAtLeast(0L),
            bufferedMs = snap.bufferedMs.coerceAtLeast(0L),
            isLive = activeItem.isLive || snap.isLive,
            abPhase = ui.abPhase,
            abStartMs = ui.abStartMs,
            abEndMs = ui.abEndMs,
            showRemaining = showRemainingTime,
            accentColor = p.accent,
            onToggleRemaining = { showRemainingTime = !showRemainingTime },
            onScrubTick = { haptics.tick() },
            onCommitSeek = { ms -> mediaEngine.control("seek_ms", ms.toString()) }
        )

        // Transport controls (-10s / Prev / Play-Pause / Next / +10s)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .clickable {
                        haptics.tick()
                        mediaEngine.control("seek_by", "-${settings.doubleTapSkipSec}")
                    },
                contentAlignment = Alignment.Center
            ) {
                Skip10Icon(isForward = false, tapCount = 0, tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .clickable {
                        haptics.click()
                        controller.playPrevInQueue()
                    },
                contentAlignment = Alignment.Center
            ) {
                SkipTrackIcon(next = false, size = 20.dp, tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(p.accent)
                    .clickable {
                        haptics.click()
                        mediaEngine.control("toggle")
                    },
                contentAlignment = Alignment.Center
            ) {
                PlayPauseIcon(isPlaying = snap.isPlaying, tint = Color.White, onClick = { mediaEngine.control("toggle") })
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .clickable {
                        haptics.click()
                        controller.playNextInQueue()
                    },
                contentAlignment = Alignment.Center
            ) {
                SkipTrackIcon(next = true, size = 20.dp, tint = Color.White)
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(YTokens.TouchTargetMin, YTokens.TouchTargetMin)
                    .clip(CircleShape)
                    .clickable {
                        haptics.tick()
                        mediaEngine.control("seek_by", "${settings.doubleTapSkipSec}")
                    },
                contentAlignment = Alignment.Center
            ) {
                Skip10Icon(isForward = true, tapCount = 0, tint = Color.White)
            }
        }

        // Utility strip (EQ thin lines, Crossfade cycle, A-B Loop, Synced Lyrics toggle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            YGhostChip(
                label = "EQ",
                leadingIcon = {
                    EqualizerIcon(
                        bandLevelsNormalized = settings.eqBandsDb.map { ((it + 12) / 24f).coerceIn(0f, 1f) },
                        presetLabel = settings.eqPreset,
                        tint = p.accentText,
                        enforceTouchTarget = false
                    )
                },
                onClick = onOpenEq
            )
            YGhostChip(
                label = if (settings.audioCrossfadeSec == 0) "Fade: Off" else "Fade: ${settings.audioCrossfadeSec}s",
                selected = settings.audioCrossfadeSec > 0,
                onClick = {
                    val steps = listOf(0, 2, 4, 6)
                    val next = steps[(steps.indexOf(settings.audioCrossfadeSec).let { if (it < 0) 0 else it } + 1) % steps.size]
                    controller.settingsStore.update { it.copy(audioCrossfadeSec = next) }
                }
            )
            YGhostChip(
                label = "A-B",
                selected = ui.abPhase != AbLoopPhase.OFF,
                leadingIcon = {
                    AbLoopIcon(
                        phase = ui.abPhase,
                        tint = if (ui.abPhase != AbLoopPhase.OFF) p.accentText else Color.White,
                        enforceTouchTarget = false
                    )
                },
                onClick = { controller.cycleAbLoop() }
            )
        }

        // Synced lyrics / caption lines (tap any line to seek immediately)
        val liveCue = snap.activeCueText
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(YTokens.RadiusInner))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(YTokens.RadiusInner))
                .padding(horizontal = YTokens.Space12, vertical = YTokens.Space8)
        ) {
            when {
                cues.isNotEmpty() -> {
                    val activeIdx = cues.indexOfLast { snap.positionMs >= it.startMs }.coerceAtLeast(0)
                    val windowCues = cues.subList(maxOf(0, activeIdx - 1), minOf(cues.size, activeIdx + 4))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(windowCues, key = { idx, c -> "${c.startMs}_$idx" }) { _, cue ->
                            val isCurrent = snap.positionMs in cue.startMs..cue.endMs
                            Text(
                                text = cue.text,
                                color = if (isCurrent) Color.White else Color(0xFF8C93A4),
                                fontSize = if (isCurrent) 14.sp else 12.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        mediaEngine.control("seek_ms", cue.startMs.toString())
                                    }
                                    .padding(vertical = 2.dp)
                            )
                        }
                    }
                }
                !liveCue.isNullOrBlank() -> {
                    Text(
                        text = liveCue,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    Text(
                        text = "Load synced lyrics or turn on CC to view interactive timed lines",
                        color = Color(0xFF9EA5B5),
                        fontSize = YTokens.TextCaption,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clickable(onClick = onOpenSubtitles)
                    )
                }
            }
        }
    }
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
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                    val strokePx = 2.dp.toPx()
                    val step = size.width / waveHeights.size
                    val midY = size.height * 0.5f
                    for (i in waveHeights.indices) {
                        val barFrac = i.toFloat() / waveHeights.size.toFloat()
                        val col = when {
                            barFrac <= frac -> accentColor
                            barFrac <= bufFrac -> Color.White.copy(alpha = 0.42f)
                            else -> Color.White.copy(alpha = 0.16f)
                        }
                        val h = waveHeights[i] * size.height * 0.85f
                        val x = (i + 0.5f) * step
                        drawLine(col, Offset(x, midY - h * 0.5f), Offset(x, midY + h * 0.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                    }
                    if (abPhase != AbLoopPhase.OFF && abStartMs > 0L) {
                        val ax = (abStartMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(Color.White, Offset(ax, 0f), Offset(ax, size.height), strokeWidth = 2.dp.toPx())
                    }
                    if (abPhase == AbLoopPhase.LOOP_ACTIVE && abEndMs > abStartMs) {
                        val bx = (abEndMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(Color.White, Offset(bx, 0f), Offset(bx, size.height), strokeWidth = 2.dp.toPx())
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
                color = if (isDragging) accentColor else Color.White,
                fontSize = YTokens.TextCaption,
                fontWeight = FontWeight.Medium
            )
            if (!isLive && durMs > 0L) {
                Text(
                    text = if (showRemaining) "-${formatDurationMs((durMs - displayedMs).coerceAtLeast(0L))}" else formatDurationMs(durMs),
                    color = Color(0xFFB5BBC9),
                    fontSize = YTokens.TextCaption,
                    modifier = Modifier.clickable(onClick = onToggleRemaining)
                )
            }
        }
    }
}
