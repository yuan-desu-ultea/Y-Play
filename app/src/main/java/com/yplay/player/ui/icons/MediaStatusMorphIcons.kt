package com.yplay.player.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 10. Speed dial: needle angle `a` springs smoothly to the active playback rate (0.5x..3x).
 */
@Composable
fun SpeedIcon(
    speed: Float,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val norm = ((speed.coerceIn(0.5f, 3.0f) - 0.5f) / 2.5f).coerceIn(0f, 1f)
    val angle = rememberSpringFloat(lerp(-110f, 110f, norm), YSpringFeel.Snappy)
    val haptic = LocalHapticFeedback.current
    var prevSpeed by remember { mutableFloatStateOf(speed) }
    LaunchedEffect(speed) {
        if (kotlin.math.abs(speed - prevSpeed) > 0.05f) {
            prevSpeed = speed
            performIconTick(haptic, heavy = false)
        }
    }

    val speedTxt = if (speed % 1f == 0f) "${speed.toInt()}x" else "${(speed * 10f).roundToInt() / 10f}x"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics("Speed $speedTxt", angle)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val r = 8.4f * s
            drawArc(
                color = tint,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(12f * s - r, 13f * s - r),
                size = Size(r * 2f, r * 2f),
                style = stroke
            )
            // Center hub + rotating needle
            val pivot = Offset(12f * s, 13.5f * s)
            drawCircle(color = tint, radius = 1.6f * s, center = pivot)
            rotate(degrees = angle, pivot = pivot) {
                drawLine(
                    color = tint,
                    start = pivot,
                    end = Offset(12f * s, 6.8f * s),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

enum class AbLoopPhase { OFF, A_SET, LOOP_ACTIVE }

/**
 * 11. A-B Loop: Marker pins scale in at A and B (`a`, `b`), and connecting loop arc draws by PathMeasure (`l`).
 */
@Composable
fun AbLoopIcon(
    phase: AbLoopPhase,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    enforceTouchTarget: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val aTarget = if (phase != AbLoopPhase.OFF) 1f else 0f
    val bTarget = if (phase == AbLoopPhase.LOOP_ACTIVE) 1f else 0f
    val lTarget = if (phase == AbLoopPhase.LOOP_ACTIVE) 1f else 0f

    val a = rememberSpringFloat(aTarget, YSpringFeel.Smooth)
    val b = rememberSpringFloat(bTarget, YSpringFeel.Smooth)
    val l = rememberSpringFloat(lTarget, YSpringFeel.Smooth)
    val haptic = LocalHapticFeedback.current
    var prev by remember { mutableIntStateOf(phase.ordinal) }
    LaunchedEffect(phase) {
        if (phase.ordinal != prev) {
            prev = phase.ordinal
            performIconTick(haptic, heavy = false)
        }
    }

    val label = when (phase) {
        AbLoopPhase.OFF -> "A-B loop off"
        AbLoopPhase.A_SET -> "Loop point A set"
        AbLoopPhase.LOOP_ACTIVE -> "A-B loop active"
    }
    val mod = modifier
        .let { if (enforceTouchTarget) it.defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget) else it }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, l)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val fullLoop = remember { Path() }
        val partialLoop = remember { Path() }
        val loopMeasure = remember { PathMeasure() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            // Timeline base
            drawLine(tint.copy(alpha = 0.55f), Offset(3.5f * s, 16.5f * s), Offset(20.5f * s, 16.5f * s), stroke.width, StrokeCap.Round)

            // Marker pin A (left) and Marker pin B (right) scaling from base
            fun drawPin(cx: Float, sc: Float) {
                if (sc <= 0.03f) return
                scale(sc, sc, pivot = Offset(cx * s, 16.5f * s)) {
                    drawLine(tint, Offset(cx * s, 16.5f * s), Offset(cx * s, 11.2f * s), stroke.width, StrokeCap.Round)
                    drawCircle(tint, radius = 1.6f * s, center = Offset(cx * s, 10.0f * s))
                }
            }
            drawPin(6.5f, a.coerceAtLeast(0.45f)) // Subtle resting pin at A even in Off, pops to 1.0f when set
            drawPin(17.5f, b.coerceAtLeast(0.45f))

            // Connecting return loop arc measured smoothly with PathMeasure.getSegment
            if (l > 0.02f) {
                fullLoop.rewind()
                fullLoop.moveTo(17.5f * s, 8.2f * s)
                fullLoop.cubicTo(17.5f * s, 3.6f * s, 6.5f * s, 3.6f * s, 6.5f * s, 8.2f * s)
                partialLoop.rewind()
                loopMeasure.setPath(fullLoop, false)
                loopMeasure.getSegment(0f, loopMeasure.length * l.coerceIn(0f, 1f), partialLoop, true)
                drawPath(partialLoop, color = tint, style = stroke)
            }
        }
    }
}

/**
 * 12. Sleep Timer: Moon glyph fades as active countdown ring sweeps real `remainingFraction` (`0..1`).
 */
@Composable
fun SleepTimerIcon(
    active: Boolean,
    remainingFraction: Float,
    minutesLeft: Int,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val m = rememberSpringFloat(if (active) 1f else 0f, YSpringFeel.Smooth)
    val r = rememberSpringFloat(if (active) remainingFraction.coerceIn(0f, 1f) else 0f, YSpringFeel.Smooth)
    val haptic = LocalHapticFeedback.current
    var prevAct by remember { mutableIntStateOf(if (active) 1 else 0) }
    LaunchedEffect(active) {
        val next = if (active) 1 else 0
        if (next != prevAct) {
            prevAct = next
            performIconTick(haptic, heavy = false)
        }
    }

    val label = if (!active) "Sleep timer off" else "Sleep timer, $minutesLeft minutes left"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, r)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val moonPath = remember { Path() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val center = Offset(12f * s, 12f * s)

            // Outer ring track + real countdown progress
            if (m > 0.02f) {
                val rad = 8.8f * s
                drawCircle(
                    color = tint.copy(alpha = 0.22f * m),
                    radius = rad,
                    center = center,
                    style = stroke
                )
                drawArc(
                    color = tint.copy(alpha = m),
                    startAngle = -90f,
                    sweepAngle = -360f * r.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(center.x - rad, center.y - rad),
                    size = Size(rad * 2f, rad * 2f),
                    style = stroke
                )
            }

            // Moon body fading cleanly from full outline when inactive to dimmer inner moon while timer ticks
            val moonScale = lerp(1.0f, 0.78f, m)
            val moonAlpha = lerp(1.0f, 0.72f, m)
            scale(moonScale, moonScale, pivot = center) {
                moonPath.rewind()
                moonPath.moveTo(15.8f * s, 13.6f * s)
                moonPath.cubicTo(11.6f * s, 14.0f * s, 8.8f * s, 10.6f * s, 10.4f * s, 6.2f * s)
                moonPath.cubicTo(6.6f * s, 7.0f * s, 5.2f * s, 11.4f * s, 7.2f * s, 14.8f * s)
                moonPath.cubicTo(9.2f * s, 18.0f * s, 13.8f * s, 18.0f * s, 15.8f * s, 13.6f * s)
                moonPath.close()
                drawPath(moonPath, color = tint.copy(alpha = moonAlpha), style = stroke)
            }
        }
    }
}

enum class LinkStatusPhase { IDLE, ANALYZING, FOUND, FAILED }

/**
 * 13. Link Status: One slot, four morphing glyphs (Idle chain dot -> Analyzing spinner -> Bouncy Check -> Failed !).
 */
@Composable
fun LinkStatusIcon(
    phase: LinkStatusPhase,
    modifier: Modifier = Modifier,
    reasonText: String = "",
    tint: Color = LocalContentColor.current
) {
    val palette = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    val g = rememberSpringFloat(if (phase == LinkStatusPhase.IDLE) 1f else 0f, YSpringFeel.Smooth)
    val sProg = rememberSpringFloat(if (phase == LinkStatusPhase.ANALYZING) 1f else 0f, YSpringFeel.Smooth)
    val k = rememberSpringFloat(if (phase == LinkStatusPhase.FOUND) 1f else 0f, YSpringFeel.Bouncy)
    val x = rememberSpringFloat(if (phase == LinkStatusPhase.FAILED) 1f else 0f, YSpringFeel.Snappy)

    val haptic = LocalHapticFeedback.current
    var prevPhase by remember { mutableIntStateOf(phase.ordinal) }
    LaunchedEffect(phase) {
        if (phase.ordinal != prevPhase) {
            prevPhase = phase.ordinal
            when (phase) {
                LinkStatusPhase.FOUND -> performIconTick(haptic, heavy = false)
                LinkStatusPhase.FAILED -> performIconTick(haptic, heavy = true)
                else -> Unit
            }
        }
    }

    var spinnerDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(phase, reducedMotion) {
        if (phase == LinkStatusPhase.ANALYZING && !reducedMotion) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 0f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.033f)
                    lastNs = ns
                    spinnerDeg = (spinnerDeg + 300f * dt) % 360f
                }
            }
        }
    }

    val a11yLabel = when (phase) {
        LinkStatusPhase.IDLE -> "Ready for link"
        LinkStatusPhase.ANALYZING -> "Analyzing link"
        LinkStatusPhase.FOUND -> "Link found"
        LinkStatusPhase.FAILED -> reasonText.ifBlank { "Couldn't find a video" }
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
            .yIconSemantics(a11yLabel, k),
        contentAlignment = Alignment.Center
    ) {
        val fullPath = remember { Path() }
        val segPath = remember { Path() }
        val pathMeasure = remember { PathMeasure() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val sc = size.minDimension / 24f
            val stroke = Stroke(width = 2.0f * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val center = Offset(12f * sc, 12f * sc)

            if (g > 0.02f) {
                drawCircle(
                    color = tint.copy(alpha = 0.55f * g),
                    radius = 5.5f * sc * g,
                    center = center,
                    style = stroke
                )
            }

            if (sProg > 0.02f) {
                val r = 8.4f * sc
                rotate(degrees = spinnerDeg, pivot = center) {
                    drawArc(
                        color = palette.accentText.copy(alpha = sProg.coerceIn(0f, 1f)),
                        startAngle = 0f,
                        sweepAngle = 225f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = stroke
                    )
                }
            }

            if (k > 0.02f) {
                fullPath.rewind()
                fullPath.moveTo(5.5f * sc, 12.2f * sc)
                fullPath.lineTo(10.0f * sc, 16.8f * sc)
                fullPath.lineTo(18.8f * sc, 7.2f * sc)
                segPath.rewind()
                pathMeasure.setPath(fullPath, false)
                pathMeasure.getSegment(0f, pathMeasure.length * k.coerceIn(0f, 1f), segPath, true)
                drawPath(segPath, color = palette.success.copy(alpha = k.coerceIn(0f, 1f)), style = stroke)
            }

            if (x > 0.02f) {
                val c = palette.destructiveText.copy(alpha = x.coerceIn(0f, 1f))
                drawCircle(color = c.copy(alpha = c.alpha * 0.85f), radius = 8.4f * sc * x.coerceAtMost(1f), center = center, style = stroke)
                fullPath.rewind()
                fullPath.moveTo(12f * sc, 7.6f * sc)
                fullPath.lineTo(12f * sc, 13.0f * sc)
                segPath.rewind()
                pathMeasure.setPath(fullPath, false)
                pathMeasure.getSegment(0f, pathMeasure.length * x.coerceIn(0f, 1f), segPath, true)
                drawPath(segPath, color = c, style = stroke)
                if (x > 0.5f) {
                    drawCircle(color = c, radius = 1.0f * sc, center = Offset(12f * sc, 16.4f * sc))
                }
            }
        }
    }
}

enum class DownloadMorphPhase { READY, DOWNLOADING, DONE }

/**
 * 14. Download: Arrow fades to real-progress ring (indeterminate spinner if progress < 0f),
 * fading cleanly at 100% into a Bouncy checkmark with success pulse.
 */
@Composable
fun DownloadIcon(
    phase: DownloadMorphPhase,
    progress: Float, // 0f..1f, or < 0f when total size unknown
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    enforceTouchTarget: Boolean = true,
    iconSize: Dp = YIconDefaults.GridSize,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    val a = rememberSpringFloat(if (phase == DownloadMorphPhase.READY) 1f else 0f, YSpringFeel.Smooth)
    val p = rememberSpringFloat(if (phase == DownloadMorphPhase.DOWNLOADING && progress >= 0f) progress.coerceIn(0f, 1f) else if (phase == DownloadMorphPhase.DONE) 1f else 0f, YSpringFeel.Smooth)
    val c = rememberSpringFloat(if (phase == DownloadMorphPhase.DONE) 1f else 0f, YSpringFeel.Bouncy)

    val haptic = LocalHapticFeedback.current
    var prevDone by remember { mutableIntStateOf(if (phase == DownloadMorphPhase.DONE) 1 else 0) }
    LaunchedEffect(phase) {
        val isDone = if (phase == DownloadMorphPhase.DONE) 1 else 0
        if (isDone != prevDone) {
            prevDone = isDone
            if (isDone == 1) performIconTick(haptic, heavy = false)
        }
    }

    var unknownSpin by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(phase, progress, reducedMotion) {
        if (phase == DownloadMorphPhase.DOWNLOADING && progress < 0f && !reducedMotion) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 0f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.033f)
                    lastNs = ns
                    unknownSpin = (unknownSpin + 300f * dt) % 360f
                }
            }
        }
    }

    val label = when (phase) {
        DownloadMorphPhase.READY -> "Download"
        DownloadMorphPhase.DOWNLOADING -> if (progress >= 0f) "Downloading ${(progress * 100f).roundToInt()} percent" else "Downloading"
        DownloadMorphPhase.DONE -> "Download complete"
    }
    val mod = modifier
        .let { if (enforceTouchTarget) it.defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget) else it }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, p)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val head = remember { Path() }
        val check = remember { Path() }
        val seg = remember { Path() }
        val pm = remember { PathMeasure() }
        Canvas(modifier = Modifier.size(iconSize)) {
            val sc = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val center = Offset(12f * sc, 12f * sc)

            // Ready downward arrow + tray with file-drop spring offset
            if (a > 0.02f) {
                val dropY = (1f - a).coerceIn(0f, 1f) * 5.2f * sc
                val ac = tint.copy(alpha = a.coerceIn(0f, 1f))
                drawLine(ac, Offset(12f * sc, 4.8f * sc + dropY), Offset(12f * sc, 14.5f * sc + dropY), stroke.width, StrokeCap.Round)
                head.rewind()
                head.moveTo(7.8f * sc, 10.8f * sc + dropY)
                head.lineTo(12f * sc, 15.0f * sc + dropY)
                head.lineTo(16.2f * sc, 10.8f * sc + dropY)
                drawPath(head, color = ac, style = stroke)
                // Tray base stays anchored with subtle catch widening on drop
                val traySpread = (1f - a).coerceIn(0f, 1f) * 1.4f * sc
                drawLine(ac, Offset((5.2f * sc) - traySpread, 18.8f * sc), Offset((18.8f * sc) + traySpread, 18.8f * sc), stroke.width, StrokeCap.Round)
            }

            // Progress ring during Downloading (or spinner fallback when total size is unknown)
            val ringAlpha = ((1f - a) * (1f - c)).coerceIn(0f, 1f)
            if (ringAlpha > 0.02f) {
                val r = 8.4f * sc
                drawCircle(color = tint.copy(alpha = 0.2f * ringAlpha), radius = r, center = center, style = stroke)
                if (progress < 0f && phase == DownloadMorphPhase.DOWNLOADING) {
                    rotate(degrees = unknownSpin, pivot = center) {
                        drawArc(
                            color = palette.accent.copy(alpha = ringAlpha),
                            startAngle = 0f,
                            sweepAngle = 210f,
                            useCenter = false,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = stroke
                        )
                    }
                } else {
                    drawArc(
                        color = palette.accent.copy(alpha = ringAlpha),
                        startAngle = -90f,
                        sweepAngle = 360f * p.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = stroke
                    )
                }
            }

            // Completion check drawn via PathMeasure
            if (c > 0.02f) {
                check.rewind()
                check.moveTo(5.6f * sc, 12.2f * sc)
                check.lineTo(10.0f * sc, 16.8f * sc)
                check.lineTo(18.6f * sc, 7.6f * sc)
                seg.rewind()
                pm.setPath(check, false)
                pm.getSegment(0f, pm.length * c.coerceIn(0f, 1f), seg, true)
                drawPath(seg, color = palette.success.copy(alpha = c.coerceIn(0f, 1f)), style = stroke)
            }
        }
    }
}

/**
 * 15. Equalizer: 6 independent springs h0..h5 driven by preset gains (-12..+12 dB mapped 0..1) or live levels.
 */
@Composable
fun EqualizerIcon(
    bandLevelsNormalized: List<Float>, // 6 items in 0..1
    presetLabel: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    enforceTouchTarget: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val h0 = rememberSpringFloat(bandLevelsNormalized.getOrElse(0) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)
    val h1 = rememberSpringFloat(bandLevelsNormalized.getOrElse(1) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)
    val h2 = rememberSpringFloat(bandLevelsNormalized.getOrElse(2) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)
    val h3 = rememberSpringFloat(bandLevelsNormalized.getOrElse(3) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)
    val h4 = rememberSpringFloat(bandLevelsNormalized.getOrElse(4) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)
    val h5 = rememberSpringFloat(bandLevelsNormalized.getOrElse(5) { 0.5f }.coerceIn(0f, 1f), YSpringFeel.Snappy)

    val haptic = LocalHapticFeedback.current
    var renderSeen by remember { mutableIntStateOf(0) }
    LaunchedEffect(presetLabel) {
        if (renderSeen > 0) performIconTick(haptic, heavy = false)
        renderSeen++
    }

    val mod = modifier
        .let { if (enforceTouchTarget) it.defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget) else it }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics("Equalizer, $presetLabel preset")

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val strokeW = (YIconDefaults.StrokeWidthDp * 0.72f) * s
            val xs = floatArrayOf(4.2f, 7.3f, 10.4f, 13.6f, 16.7f, 19.8f)
            val hs = floatArrayOf(h0, h1, h2, h3, h4, h5)
            for (i in 0 until 6) {
                val barLen = lerp(4.0f, 15.0f, hs[i]) * s
                val topY = 19.5f * s - barLen
                drawLine(
                    color = tint,
                    start = Offset(xs[i] * s, 19.5f * s),
                    end = Offset(xs[i] * s, topY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
