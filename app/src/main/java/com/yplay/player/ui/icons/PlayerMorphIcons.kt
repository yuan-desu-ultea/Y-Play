package com.yplay.player.ui.icons

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 1. Play <-> Pause: 2 shapes x 4 points, every point lerps from triangle halves to two bars.
 */
@Composable
fun PlayPauseIcon(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val p = rememberSpringFloat(if (isPlaying) 1f else 0f, YSpringFeel.Snappy)
    val haptic = LocalHapticFeedback.current
    var prev by remember { mutableIntStateOf(if (isPlaying) 1 else 0) }
    LaunchedEffect(isPlaying) {
        val next = if (isPlaying) 1 else 0
        if (next != prev) {
            prev = next
            performIconTick(haptic, heavy = false)
        }
    }

    val label = if (isPlaying) "Pause" else "Play"
    val baseMod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, p)

    Box(modifier = baseMod, contentAlignment = Alignment.Center) {
        val leftPath = remember { Path() }
        val rightPath = remember { Path() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            fun pt(ax: Float, ay: Float, bx: Float, by: Float) =
                Offset(lerp(ax, bx, p) * s, lerp(ay, by, p) * s)

            // Shape 1: left half of triangle -> left vertical bar
            leftPath.rewind()
            val p0 = pt(6.5f, 4.5f, 6.2f, 5f)
            val p1 = pt(13.0f, 8.25f, 9.8f, 5f)
            val p2 = pt(13.0f, 15.75f, 9.8f, 19f)
            val p3 = pt(6.5f, 19.5f, 6.2f, 19f)
            leftPath.moveTo(p0.x, p0.y)
            leftPath.lineTo(p1.x, p1.y)
            leftPath.lineTo(p2.x, p2.y)
            leftPath.lineTo(p3.x, p3.y)
            leftPath.close()

            // Shape 2: right triangle tip -> right vertical bar
            rightPath.rewind()
            val q0 = pt(12.8f, 8.15f, 14.2f, 5f)
            val q1 = pt(19.5f, 12.0f, 17.8f, 5f)
            val q2 = pt(19.5f, 12.0f, 17.8f, 19f)
            val q3 = pt(12.8f, 15.85f, 14.2f, 19f)
            rightPath.moveTo(q0.x, q0.y)
            rightPath.lineTo(q1.x, q1.y)
            rightPath.lineTo(q2.x, q2.y)
            rightPath.lineTo(q3.x, q3.y)
            rightPath.close()

            drawPath(leftPath, color = tint)
            drawPath(rightPath, color = tint)
        }
    }
}

/**
 * 2. Volume: Low / Medium / High / Muted driven by level `l` (0..3) and mute factor `m` (0..1).
 * Updates live during drag and fires haptic tick per discrete level step.
 */
@Composable
fun VolumeIcon(
    levelStep: Int,
    muted: Boolean,
    volumePercent: Int,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    isDragging: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val stepClamped = levelStep.coerceIn(0, 3)
    val l = rememberSpringFloat(stepClamped.toFloat(), YSpringFeel.Snappy)
    val m = rememberSpringFloat(if (muted) 1f else 0f, YSpringFeel.Snappy)
    val haptic = LocalHapticFeedback.current
    var prevKey by remember { mutableIntStateOf(if (muted) -1 else stepClamped) }

    LaunchedEffect(stepClamped, muted) {
        val nextKey = if (muted) -1 else stepClamped
        if (nextKey != prevKey) {
            prevKey = nextKey
            if (!isDragging) performIconTick(haptic, heavy = false)
        }
    }

    val label = if (muted) "Muted" else "Volume $volumePercent percent"
    val baseMod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, l)

    Box(modifier = baseMod, contentAlignment = Alignment.Center) {
        val body = remember { Path() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(
                width = YIconDefaults.StrokeWidthDp * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )

            // Speaker body
            body.rewind()
            body.moveTo(3.2f * s, 9.5f * s)
            body.lineTo(7.0f * s, 9.5f * s)
            body.lineTo(11.4f * s, 5.4f * s)
            body.lineTo(11.4f * s, 18.6f * s)
            body.lineTo(7.0f * s, 14.5f * s)
            body.lineTo(3.2f * s, 14.5f * s)
            body.close()
            drawPath(body, color = tint, style = stroke)

            // 3 concentric waves fading sequentially with `l` and suppressed by mute `m`
            val waveVisibility = 1f - m
            if (waveVisibility > 0.02f) {
                val radii = floatArrayOf(3.0f, 5.4f, 7.8f)
                for (i in 0 until 3) {
                    val alpha = ((l - i).coerceIn(0f, 1f) * waveVisibility).coerceIn(0f, 1f)
                    if (alpha > 0.02f) {
                        val r = radii[i] * s
                        drawArc(
                            color = tint.copy(alpha = alpha),
                            startAngle = -42f,
                            sweepAngle = 84f,
                            useCenter = false,
                            topLeft = Offset(12.2f * s - r, 12f * s - r),
                            size = Size(r * 2f, r * 2f),
                            style = stroke
                        )
                    }
                }
            }

            // Mute cross expanding from center (17.5, 12)
            if (m > 0.02f) {
                val cx = 17.5f * s
                val cy = 12f * s
                val arm = 2.6f * s * m
                val c = tint.copy(alpha = m.coerceIn(0f, 1f))
                drawLine(c, Offset(cx - arm, cy - arm), Offset(cx + arm, cy + arm), stroke.width, StrokeCap.Round)
                drawLine(c, Offset(cx + arm, cy - arm), Offset(cx - arm, cy + arm), stroke.width, StrokeCap.Round)
            }
        }
    }
}

/**
 * 3. Brightness: Core radius, ray length, and ray opacity scale directly with `b` (0..1).
 * No haptic tick during drag.
 */
@Composable
fun BrightnessIcon(
    brightness: Float,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    val clamped = brightness.coerceIn(0f, 1f)
    val b = rememberSpringFloat(clamped, YSpringFeel.Snappy)
    val pct = (clamped * 100f).roundToInt()

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
            .yIconSemantics("Brightness $pct percent", b),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val strokeW = YIconDefaults.StrokeWidthDp * s
            val center = Offset(12f * s, 12f * s)
            val coreR = lerp(2.5f, 4.5f, b) * s
            drawCircle(color = tint, radius = coreR, center = center, style = Stroke(width = strokeW))

            val rayInner = coreR + 2.4f * s
            val rayLen = lerp(1.2f, 3.6f, b) * s
            val rayColor = tint.copy(alpha = lerp(0.28f, 1f, b))
            for (k in 0 until 8) {
                val rad = (k * 45.0) * (PI / 180.0)
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                drawLine(
                    color = rayColor,
                    start = Offset(center.x + cosA * rayInner, center.y + sinA * rayInner),
                    end = Offset(center.x + cosA * (rayInner + rayLen), center.y + sinA * (rayInner + rayLen)),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * 4. Skip N seconds (Back / Forward):
 *    - Dedicated un-mirrored counter-clockwise (Back) and clockwise (Forward) circular arcs with
 *      tangent-aligned top arrowheads (no horizontal scaleX mirroring).
 *    - Displays the caller's configured `skipSeconds` upright in tabular numerals.
 *    - Fires a Snappy spring rotate-and-return impulse (`±46°` -> `0°` via `k=260, c=24`)
 *      with subtle text scale pop on each tap; reduced motion settles immediately.
 */
@Composable
fun Skip10Icon(
    isForward: Boolean,
    tapCount: Int,
    modifier: Modifier = Modifier,
    skipSeconds: Int = 10,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val secs = skipSeconds.coerceIn(1, 99)
    val reduced = rememberReducedMotion()
    val motionMode = LocalYPlayMotionMode.current
    val ringAngle = remember { Animatable(0f) }
    val pulseScale = remember { Animatable(1f) }
    val haptic = LocalHapticFeedback.current
    var prevTaps by remember { mutableIntStateOf(tapCount) }

    LaunchedEffect(tapCount, isForward, reduced, motionMode) {
        if (tapCount != prevTaps) {
            val incremented = tapCount > prevTaps
            prevTaps = tapCount
            if (incremented) {
                performIconTick(haptic, heavy = false)
                if (reduced) {
                    ringAngle.snapTo(0f)
                    pulseScale.snapTo(1f)
                } else {
                    val kickDeg = if (isForward) 46f else -46f
                    val returnSpec = YSpring.adaptiveSpec<Float>(YSpringFeel.Snappy, motionMode, false)
                    val kickJob = launch {
                        ringAngle.animateTo(
                            targetValue = kickDeg,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 920f)
                        )
                        ringAngle.animateTo(
                            targetValue = 0f,
                            animationSpec = returnSpec
                        )
                    }
                    val scaleJob = launch {
                        pulseScale.animateTo(
                            targetValue = 1.14f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 920f)
                        )
                        pulseScale.animateTo(
                            targetValue = 1f,
                            animationSpec = returnSpec
                        )
                    }
                    kickJob.join()
                    scaleJob.join()
                }
            }
        }
    }

    val label = if (isForward) "Forward $secs seconds" else "Back $secs seconds"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, ringAngle.value)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val arrow = remember { Path() }
        val density = LocalDensity.current
        val secFontSp = remember(density.fontScale) { (7.6f / density.fontScale.coerceAtLeast(1f)).sp }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val strokeW = YIconDefaults.StrokeWidthDp * s
            val center = Offset(12f * s, 12.3f * s)
            val r = 8.4f * s
            val tipX = center.x
            val tipY = center.y - r

            rotate(degrees = ringAngle.value, pivot = center) {
                if (isForward) {
                    // Clockwise sweep from 2:10 (-22 deg) around bottom to 12:00 (270 deg)
                    drawArc(
                        color = tint,
                        startAngle = -22f,
                        sweepAngle = 292f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Clockwise tangent arrowhead at 12:00 pointing right
                    arrow.rewind()
                    arrow.moveTo(tipX - 2.65f * s, tipY - 2.35f * s)
                    arrow.lineTo(tipX, tipY)
                    arrow.lineTo(tipX - 2.65f * s, tipY + 2.35f * s)
                } else {
                    // Counter-clockwise sweep from 9:50 (-158 deg) around bottom to 12:00 (-90 deg)
                    drawArc(
                        color = tint,
                        startAngle = -158f,
                        sweepAngle = -292f,
                        useCenter = false,
                        topLeft = Offset(center.x - r, center.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Counter-clockwise tangent arrowhead at 12:00 pointing left
                    arrow.rewind()
                    arrow.moveTo(tipX + 2.65f * s, tipY - 2.35f * s)
                    arrow.lineTo(tipX, tipY)
                    arrow.lineTo(tipX + 2.65f * s, tipY + 2.35f * s)
                }
                drawPath(
                    arrow,
                    color = tint,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        Text(
            text = secs.toString(),
            color = tint,
            fontSize = secFontSp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
            modifier = Modifier
                .padding(top = 1.dp)
                .graphicsLayer {
                    scaleX = pulseScale.value
                    scaleY = pulseScale.value
                }
        )
    }
}

/**
 * 5. Captions: Outline fills smoothly while `CC` letters punch cleanly out of the filled shape via DstOut mask.
 */
@Composable
fun CaptionsIcon(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val f = rememberSpringFloat(if (enabled) 1f else 0f, YSpringFeel.Smooth)
    val haptic = LocalHapticFeedback.current
    var prev by remember { mutableIntStateOf(if (enabled) 1 else 0) }
    LaunchedEffect(enabled) {
        val next = if (enabled) 1 else 0
        if (next != prev) {
            prev = next
            performIconTick(haptic, heavy = false)
        }
    }

    val label = if (enabled) "Captions on" else "Captions off"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, f)

    val fillLuminance = 0.2126f * tint.red + 0.7152f * tint.green + 0.0722f * tint.blue
    val filledInk = if (fillLuminance > 0.52f) Color(0xFF0E1016) else Color.White

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val boxRect = Rect(3f * s, 5.2f * s, 21f * s, 18.8f * s)
            val corner = CornerRadius(3.5f * s, 3.5f * s)

            // Filled plate when `f > 0` without offscreen FBO allocation
            if (f > 0.02f) {
                drawRoundRect(
                    color = tint.copy(alpha = f.coerceIn(0f, 1f)),
                    topLeft = boxRect.topLeft,
                    size = boxRect.size,
                    cornerRadius = corner
                )
            }
            // Outer stroke for Off state and crisp edge
            drawRoundRect(
                color = tint,
                topLeft = boxRect.topLeft,
                size = boxRect.size,
                cornerRadius = corner,
                style = stroke
            )

            // Letters C and C morphing smoothly to high-contrast ink as plate fills
            val ccColor = lerpColor(tint, filledInk, f.coerceIn(0f, 1f))
            val cLeft = Rect(6.5f * s, 9.2f * s, 11.2f * s, 14.8f * s)
            val cRight = Rect(12.8f * s, 9.2f * s, 17.5f * s, 14.8f * s)
            val ccStroke = Stroke(width = 1.6f * s, cap = StrokeCap.Round)
            drawArc(
                color = ccColor,
                startAngle = 45f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = cLeft.topLeft,
                size = cLeft.size,
                style = ccStroke
            )
            drawArc(
                color = ccColor,
                startAngle = 45f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = cRight.topLeft,
                size = cRight.size,
                style = ccStroke
            )
        }
    }
}

/**
 * 6. Quality Badge: Springs pill width dynamically to label (Auto shows live resolution) with cross-fade.
 */
@Composable
fun QualityBadgeIcon(
    displayLabel: String,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    contentColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalYPlayPalette.current
    val resolvedBg = containerColor
        ?: if (palette.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val resolvedFg = contentColor ?: palette.textPrimary
    val resolvedBorder = borderColor ?: palette.border
    val haptic = LocalHapticFeedback.current
    var firstRender by remember { mutableIntStateOf(0) }
    LaunchedEffect(displayLabel) {
        if (firstRender > 0) performIconTick(haptic, heavy = false)
        firstRender++
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
            .clip(shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .yIconSemantics("Quality $displayLabel, tap to change"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 54.dp)
                .height(34.dp)
                .clip(shape)
                .background(resolvedBg)
                .border(1.dp, resolvedBorder, shape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val reduced = rememberReducedMotion()
            AnimatedContent(
                targetState = displayLabel,
                transitionSpec = {
                    val anim = if (reduced) snap<Float>() else YSpring.spec<Float>(YSpringFeel.Smooth)
                    fadeIn(anim) togetherWith fadeOut(anim)
                },
                label = "qualityLabelMorph"
            ) { label ->
                Text(
                    text = label,
                    color = resolvedFg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 7. Fullscreen Enter / Exit: Only the 4 corner vertices move; leg endpoints stay fixed.
 */
@Composable
fun FullscreenIcon(
    isFullscreen: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val e = rememberSpringFloat(if (isFullscreen) 1f else 0f, YSpringFeel.Snappy)
    val haptic = LocalHapticFeedback.current
    var prev by remember { mutableIntStateOf(if (isFullscreen) 1 else 0) }
    LaunchedEffect(isFullscreen) {
        val next = if (isFullscreen) 1 else 0
        if (next != prev) {
            prev = next
            performIconTick(haptic, heavy = false)
        }
    }

    val label = if (isFullscreen) "Exit fullscreen" else "Fullscreen"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, e)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val cornerPath = remember { Path() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun corner(vxOut: Float, vyOut: Float, vxIn: Float, vyIn: Float, lx1: Float, ly1: Float, lx2: Float, ly2: Float) {
                val vx = lerp(vxOut, vxIn, e) * s
                val vy = lerp(vyOut, vyIn, e) * s
                cornerPath.rewind()
                cornerPath.moveTo(lx1 * s, ly1 * s)
                cornerPath.lineTo(vx, vy)
                cornerPath.lineTo(lx2 * s, ly2 * s)
                drawPath(cornerPath, color = tint, style = stroke)
            }
            corner(4f, 4f, 8.8f, 8.8f, 4f, 8.8f, 8.8f, 4f)
            corner(20f, 4f, 15.2f, 8.8f, 15.2f, 4f, 20f, 8.8f)
            corner(20f, 20f, 15.2f, 15.2f, 20f, 15.2f, 15.2f, 20f)
            corner(4f, 20f, 8.8f, 15.2f, 8.8f, 20f, 4f, 15.2f)
        }
    }
}

/**
 * 8. Picture-in-Picture: Inner window grows cleanly toward the outer parent rectangle.
 */
@Composable
fun PipIcon(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val sProg = rememberSpringFloat(if (expanded) 1f else 0f, YSpringFeel.Smooth)
    val haptic = LocalHapticFeedback.current
    var prev by remember { mutableIntStateOf(if (expanded) 1 else 0) }
    LaunchedEffect(expanded) {
        val next = if (expanded) 1 else 0
        if (next != prev) {
            prev = next
            performIconTick(haptic, heavy = false)
        }
    }

    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics("Picture in picture", sProg)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val sc = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * sc, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawRoundRect(
                color = tint,
                topLeft = Offset(3f * sc, 5f * sc),
                size = Size(18f * sc, 14f * sc),
                cornerRadius = CornerRadius(2.2f * sc, 2.2f * sc),
                style = stroke
            )
            val ix = lerp(12f, 5f, sProg) * sc
            val iy = lerp(11f, 7f, sProg) * sc
            val iw = lerp(7f, 14f, sProg) * sc
            val ih = lerp(5f, 10f, sProg) * sc
            drawRoundRect(
                color = tint,
                topLeft = Offset(ix, iy),
                size = Size(iw, ih),
                cornerRadius = CornerRadius(1.2f * sc, 1.2f * sc),
                style = stroke
            )
        }
    }
}

/**
 * 9. Gesture Lock: Body stays fixed while right shackle leg lifts and shackle rises (`u`: 0 = Locked, 1 = Unlocked).
 * Fires a medium haptic tick on lock.
 */
@Composable
fun GestureLockIcon(
    locked: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val u = rememberSpringFloat(if (locked) 0f else 1f, YSpringFeel.Snappy)
    val haptic = LocalHapticFeedback.current
    var prevLocked by remember { mutableIntStateOf(if (locked) 1 else 0) }
    LaunchedEffect(locked) {
        val next = if (locked) 1 else 0
        if (next != prevLocked) {
            prevLocked = next
            performIconTick(haptic, heavy = locked)
        }
    }

    val label = if (locked) "Controls locked" else "Controls unlocked"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, u)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        val shackle = remember { Path() }
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)

            // Fixed lock body
            drawRoundRect(
                color = tint,
                topLeft = Offset(5f * s, 11f * s),
                size = Size(14f * s, 9.5f * s),
                cornerRadius = CornerRadius(2.4f * s, 2.4f * s),
                style = stroke
            )

            // Shackle rises (`-2.4f * u`) and right leg lifts cleanly open
            val liftY = -2.4f * u
            val rightLegBottom = 11f - 3.6f * u
            shackle.rewind()
            shackle.moveTo(8f * s, 11f * s)
            shackle.lineTo(8f * s, (8f + liftY) * s)
            shackle.arcTo(
                rect = Rect(8f * s, (4f + liftY) * s, 16f * s, (12f + liftY) * s),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            shackle.lineTo(16f * s, rightLegBottom.coerceAtLeast(8f + liftY) * s)
            drawPath(shackle, color = tint, style = stroke)
        }
    }
}

private fun abs(v: Float): Float = kotlin.math.abs(v)
