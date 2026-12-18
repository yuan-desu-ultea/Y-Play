package com.yplay.player.ui.components

import android.graphics.Matrix
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.yplay.player.data.XiTrueRank
import com.yplay.player.extract.DeviceTierProfile
import com.yplay.player.ui.icons.LocalYPlayAmbientEffectsActive
import com.yplay.player.ui.icons.rememberReducedMotion
import com.yplay.player.ui.icons.rememberYHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

@Immutable
private data class EmberSeed(
    val delaySec: Float,
    val durationSec: Float,
    val driftDp: Float,
    val radiusDp: Float,
    val startXFrac: Float
)

private val EMBER_SEEDS: Array<EmberSeed> = Array(16) { i ->
    // Fixed deterministic 16-ember particle bank (zero per-frame allocations):
    // stagger delays 0..3.0s, lifetimes 2.2..3.6s, drift -60..+60dp
    val fracA = ((i * 37 + 13) % 16) / 15f
    val fracB = ((i * 53 + 7) % 16) / 15f
    val fracC = ((i * 29 + 19) % 16) / 15f
    val fracD = ((i * 41 + 3) % 16) / 15f
    EmberSeed(
        delaySec = fracA * 3.0f,
        durationSec = 2.2f + fracB * 1.4f,
        driftDp = (fracC * 2f - 1f) * 60f,
        radiusDp = 2.2f + fracD * 2.8f,
        startXFrac = (fracD * 2f - 1f) * 0.42f
    )
}

/**
 * Animated pre-rendered 3D rank badge using GPU-only transforms and overshoot springs:
 * - Decodes pre-rendered transparent bitmap off the UI thread via [BadgeBitmapCache]
 * - Entrance / rank-up spring (~900ms, ~1000ms Crimson), replayable on tap
 * - Cross-morphs old -> new badge when rank increases
 * - Rank-specific GPU idle motion, paused when off-screen, backgrounded, or low-end (Crimson keeps flicker only)
 * - Reduce-motion renders fade-only without idle motion or overshoot
 */
@Composable
fun XiTrueAnimatedBadge(
    rank: XiTrueRank,
    size: Dp = 96.dp,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    showIdleEffects: Boolean = true,
    enableTapReplay: Boolean = true,
    allowCrimsonEmbers: Boolean = true,
    onBadgeClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberYHaptics()
    val reducedMotion = rememberReducedMotion()
    val ambientActive = LocalYPlayAmbientEffectsActive.current
    val isLowEnd = remember(context) { DeviceTierProfile.isLowEndDevice(context) }

    val badgeBmp = rememberRankBadgeBitmap(rank, size)

    // Detect rank-up transition for smooth cross-morph old -> new badge
    var previousRank by remember { mutableStateOf<XiTrueRank?>(null) }
    var outgoingRank by remember { mutableStateOf<XiTrueRank?>(null) }
    val morphOutAlpha = remember { Animatable(0f) }
    var replayNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(rank) {
        val prev = previousRank
        if (prev != null && rank.ordinal > prev.ordinal) {
            outgoingRank = prev
            morphOutAlpha.snapTo(1f)
            replayNonce++
            morphOutAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = if (reducedMotion) 180 else 420)
            )
            outgoingRank = null
        } else if (prev != null && rank != prev) {
            replayNonce++
        }
        previousRank = rank
    }

    val isCrimson = rank == XiTrueRank.CRIMSON
    val entranceScale = remember { Animatable(1f) }
    val entranceRot = remember { Animatable(0f) }
    val entranceAlpha = remember { Animatable(0f) }

    LaunchedEffect(rank, replayNonce, reducedMotion) {
        if (reducedMotion) {
            entranceScale.snapTo(1f)
            entranceRot.snapTo(0f)
            entranceAlpha.snapTo(0f)
            entranceAlpha.animateTo(1f, tween(220))
        } else {
            val initScale = if (isCrimson) 0.30f else 0.40f
            val initRot = if (isCrimson) -14f else -12f
            val stiffness = if (isCrimson) 72f else 95f // ~1000ms Crimson / ~900ms others
            entranceScale.snapTo(initScale)
            entranceRot.snapTo(initRot)
            entranceAlpha.snapTo(1f)
            // Run scale & rotation together with spring overshoot (zero keyframes)
            entranceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = stiffness)
            )
        }
    }
    LaunchedEffect(rank, replayNonce, reducedMotion) {
        if (!reducedMotion) {
            val initRot = if (isCrimson) -14f else -12f
            val stiffness = if (isCrimson) 72f else 95f
            entranceRot.snapTo(initRot)
            entranceRot.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = stiffness)
            )
        }
    }

    // Continuous GPU idle clock strictly gated on active screen + lifecycle + reducedMotion + device tier.
    // Stored as MutableFloatState and read strictly inside graphicsLayer/draw lambdas (0 recompositions/sec).
    val clockSecState = remember { mutableFloatStateOf(0f) }
    val runContinuousIdle = isActive &&
        showIdleEffects &&
        !reducedMotion &&
        (ambientActive || isCrimson) &&
        (!isLowEnd || isCrimson)

    LaunchedEffect(runContinuousIdle, lifecycleOwner) {
        if (!runContinuousIdle) {
            clockSecState.floatValue = 0f
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var startNanos = -1L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (startNanos < 0L) startNanos = frameNanos
                    clockSecState.floatValue = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
                }
            }
        }
    }

    val floatAmpPx = with(density) { (if (isCrimson) 12f else 8f).dp.toPx() }
    val floatPeriodSec = if (isCrimson) 3.6f else 3.0f
    val enableFloatMotion = runContinuousIdle && !(isLowEnd && !isCrimson)
    val skewMatrix = remember { Matrix() }

    val showGlow = runContinuousIdle && !isLowEnd && (rank == XiTrueRank.EMERALD || rank == XiTrueRank.CRIMSON)
    val showCrimsonEmbers = runContinuousIdle && isCrimson && !isLowEnd && allowCrimsonEmbers

    val glowBrush = remember(rank) {
        val c = Color(rank.mainColorHex)
        Brush.radialGradient(listOf(c.copy(alpha = 0.52f), c.copy(alpha = 0.18f), Color.Transparent))
    }
    val sheenBrush = remember(rank) {
        val hi = Color(rank.lightColorHex)
        Brush.radialGradient(listOf(hi.copy(alpha = 0.72f), hi.copy(alpha = 0.22f), Color.Transparent))
    }

    val outgoingBmp = outgoingRank?.let { rememberRankBadgeBitmap(it, size) }
    val tapModifier = if (enableTapReplay || onBadgeClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {
            haptics.tick()
            replayNonce++
            onBadgeClick?.invoke()
        }
    } else Modifier

    Box(
        modifier = modifier
            .size(size)
            .then(tapModifier)
            .semantics { contentDescription = "${rank.displayName} tier badge" },
        contentAlignment = Alignment.Center
    ) {
        // Optional breathing radial glow for Emerald / Crimson (GPU layer phase only, skipped on low-end)
        if (showGlow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val c = clockSecState.floatValue
                        val gPhase = 0.5f + 0.5f * sin((2.0 * PI * c / 2.4).toDouble()).toFloat()
                        val gScale = (if (isCrimson) 1f + 0.12f * gPhase else 1f + 0.08f * gPhase) * 1.18f
                        scaleX = gScale
                        scaleY = gScale
                        alpha = if (isCrimson) 0.70f + 0.30f * gPhase else 0.55f + 0.35f * gPhase
                    }
                    .clip(CircleShape)
                    .background(glowBrush)
            )
        }

        // Rank-up outgoing badge cross-morph layer
        if (outgoingBmp != null && morphOutAlpha.value > 0.01f) {
            val outScale = 1f + (1f - morphOutAlpha.value) * 0.25f
            Image(
                bitmap = outgoingBmp,
                contentDescription = null,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = morphOutAlpha.value
                        scaleX = outScale
                        scaleY = outScale
                    }
            )
        }

        // Main pre-rendered 3D rank badge with GPU-only layer & draw transforms (bottom pivot for Crimson flame)
        if (badgeBmp != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val c = clockSecState.floatValue
                        transformOrigin = if (isCrimson) TransformOrigin(0.5f, 1f) else TransformOrigin.Center
                        translationY = if (enableFloatMotion) {
                            sin((2.0 * PI * c / floatPeriodSec).toDouble()).toFloat() * floatAmpPx
                        } else 0f
                        val sx = when {
                            !runContinuousIdle -> 1f
                            rank == XiTrueRank.EMERALD -> 1f + 0.02f * (1f + sin((2.0 * PI * c / 2.8).toDouble()).toFloat())
                            rank == XiTrueRank.RUBY -> {
                                val cycle = (c % 1.8f) / 1.8f
                                val b1 = expPulse(cycle, 0.14f, 0.06f) * 0.055f
                                val b2 = expPulse(cycle, 0.30f, 0.06f) * 0.036f
                                1f + b1 + b2
                            }
                            else -> 1f
                        }
                        val sy = when {
                            !runContinuousIdle -> 1f
                            isCrimson -> {
                                val p = 0.5f + 0.5f * sin((2.0 * PI * c / 1.3).toDouble()).toFloat()
                                1f + 0.045f * p
                            }
                            else -> sx
                        }
                        val rot = if (runContinuousIdle && rank == XiTrueRank.WOOD) {
                            sin((2.0 * PI * c / 3.2).toDouble()).toFloat() * 3f
                        } else 0f
                        scaleX = entranceScale.value * sx
                        scaleY = entranceScale.value * sy
                        rotationZ = entranceRot.value + rot
                        alpha = entranceAlpha.value
                    }
                    .drawWithContent {
                        val c = clockSecState.floatValue
                        val crimsonSkew = if (runContinuousIdle && isCrimson) {
                            val rawDeg = sin((2.0 * PI * c / 1.3).toDouble()).toFloat() * 1.6f
                            tan(Math.toRadians(rawDeg.toDouble())).toFloat()
                        } else 0f
                        if (abs(crimsonSkew) > 0.0005f) {
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.save()
                                val pivotX = this@drawWithContent.size.width * 0.5f
                                val pivotY = this@drawWithContent.size.height
                                skewMatrix.reset()
                                skewMatrix.setSkew(crimsonSkew, 0f, pivotX, pivotY)
                                canvas.nativeCanvas.concat(skewMatrix)
                                this@drawWithContent.drawContent()
                                canvas.nativeCanvas.restore()
                            }
                        } else {
                            drawContent()
                        }
                        if (runContinuousIdle) {
                            val glintAlpha = when (rank) {
                                XiTrueRank.SILVER -> 0.14f * (0.5f + 0.5f * sin((2.0 * PI * c / 2.4).toDouble()).toFloat())
                                XiTrueRank.PLATINUM -> {
                                    val p = c % 3.2f
                                    if (p < 0.36f) 0.28f * sin((p / 0.36f) * PI).toFloat() else 0f
                                }
                                XiTrueRank.GOLD -> 0.16f * (0.5f + 0.5f * sin((2.0 * PI * c / 2.1).toDouble()).toFloat())
                                XiTrueRank.CRIMSON -> 0.16f * (0.5f + 0.5f * sin((2.0 * PI * c / 1.3).toDouble()).toFloat())
                                else -> 0f
                            }
                            if (glintAlpha > 0.005f) {
                                drawCircle(
                                    brush = sheenBrush,
                                    radius = this@drawWithContent.size.minDimension * 0.42f,
                                    alpha = glintAlpha,
                                    blendMode = BlendMode.Plus
                                )
                            }
                        }
                    }
            ) {
                Image(
                    bitmap = badgeBmp,
                    contentDescription = null,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Diamond white sparkle twinkle overlay (zero allocation)
        if (runContinuousIdle && rank == XiTrueRank.DIAMOND) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = clockSecState.floatValue
                val p1 = maxOf(0f, sin((c * 2.7f).toDouble()).toFloat()).pow(4f)
                val p2 = maxOf(0f, sin((c * 3.1f + 1.8f).toDouble()).toFloat()).pow(4f)
                val s1 = this.size.width * 0.10f * p1
                val s2 = this.size.width * 0.08f * p2
                if (s1 > 0.5f) drawCrispSparkle(Offset(this.size.width * 0.72f, this.size.height * 0.24f), s1, p1)
                if (s2 > 0.5f) drawCrispSparkle(Offset(this.size.width * 0.28f, this.size.height * 0.66f), s2, p2)
            }
        }

        // Crimson 16 fixed pre-allocated rising ember particles (zero allocation, skipped on low-end)
        if (showCrimsonEmbers) {
            val scaleDensity = density.density
            val riseMaxPx = 330f * scaleDensity
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = clockSecState.floatValue
                val cx = this.size.width * 0.5f
                val bottomY = this.size.height * 0.85f
                for (seed in EMBER_SEEDS) {
                    val elapsed = c - seed.delaySec
                    if (elapsed <= 0f) continue
                    val progress = (elapsed % seed.durationSec) / seed.durationSec
                    val y = bottomY - progress * riseMaxPx
                    val xDrift = sin((progress * PI * 2.0 + seed.delaySec).toDouble()).toFloat() * (seed.driftDp * scaleDensity)
                    val x = cx + seed.startXFrac * this.size.width + xDrift
                    val sizeScale = 1f - 0.8f * progress
                    val emberAlpha = when {
                        progress < 0.15f -> (progress / 0.15f) * 0.85f
                        else -> ((1f - progress) / 0.85f) * 0.85f
                    }.coerceIn(0f, 1f)
                    if (emberAlpha > 0.02f) {
                        val r = ((seed.radiusDp * scaleDensity) * sizeScale).coerceAtLeast(1f)
                        drawCircle(
                            color = Color(0xFFFF8A6B).copy(alpha = emberAlpha),
                            radius = r,
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }
    }
}

private fun expPulse(t: Float, center: Float, width: Float): Float {
    val d = (t - center) / width
    return if (abs(d) > 2.5f) 0f else kotlin.math.exp((-d * d).toDouble()).toFloat()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCrispSparkle(
    center: Offset,
    halfSize: Float,
    alpha: Float
) {
    val color = Color.White.copy(alpha = alpha * 0.92f)
    val stroke = (halfSize * 0.24f).coerceAtLeast(1.2f)
    drawLine(color, Offset(center.x - halfSize, center.y), Offset(center.x + halfSize, center.y), strokeWidth = stroke)
    drawLine(color, Offset(center.x, center.y - halfSize), Offset(center.x, center.y + halfSize), strokeWidth = stroke)
    drawCircle(color, radius = stroke * 0.9f, center = center)
}
