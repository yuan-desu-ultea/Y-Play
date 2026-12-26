package com.yplay.player.ui.icons

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Brand wordmark matching exact styling rule: `Y` in `#FE2E4B` crimson, `PLAY` in white/primary.
 * Pure Compose (zero Android imports, KMP `commonMain`-ready).
 */
@Composable
fun YPlayBrandWordmark(
    playColor: Color = Color.White,
    accentColor: Color = Color(0xFFFE2E4B),
    fontSize: TextUnit = 17.sp,
    modifier: Modifier = Modifier
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.ExtraBold)) { append("Y") }
            withStyle(SpanStyle(color = playColor, fontWeight = FontWeight.ExtraBold)) { append("PLAY") }
        },
        fontSize = fontSize,
        letterSpacing = (-0.4).sp,
        maxLines = 1,
        modifier = modifier
    )
}

/**
 * Playful Play <-> Pause SVG-equivalent vector morph icon.
 * Smoothly cross-morphs a rounded triangle into two vertical rounded bars on GPU.
 */
@Composable
fun YPlayPauseMorphIcon(
    isPlaying: Boolean,
    tint: Color = Color.White,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val p = rememberSpringFloat(
        targetValue = if (isPlaying) 1f else 0f,
        feel = YSpringFeel.Playful
    ).coerceIn(0f, 1.15f)
    val clamped = p.coerceIn(0f, 1f)
    val playPath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(size)
            .yIconSemantics(if (isPlaying) "Pause" else "Play", clamped)
            .graphicsLayer {
                val pop = 1f + sin(clamped * PI.toFloat()) * 0.08f
                scaleX = pop
                scaleY = pop
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        // Triangle fades/scales out as bars morph in (reused Path: zero per-frame alloc)
        if (clamped < 0.98f) {
            val inv = 1f - clamped
            playPath.rewind()
            playPath.moveTo(w * (0.28f - 0.04f * clamped), h * (0.18f + 0.06f * clamped))
            playPath.lineTo(w * (0.82f - 0.24f * clamped), h * 0.50f)
            playPath.lineTo(w * (0.28f - 0.04f * clamped), h * (0.82f - 0.06f * clamped))
            playPath.close()
            drawPath(playPath, color = tint.copy(alpha = inv))
        }
        if (clamped > 0.02f) {
            val barW = w * (0.19f * clamped)
            val barH = h * (0.64f * (0.4f + 0.6f * clamped))
            val topY = (h - barH) / 2f
            val r = CornerRadius(w * 0.07f, w * 0.07f)
            drawRoundRect(
                color = tint.copy(alpha = clamped),
                topLeft = Offset(w * 0.24f, topY),
                size = Size(barW, barH),
                cornerRadius = r
            )
            drawRoundRect(
                color = tint.copy(alpha = clamped),
                topLeft = Offset(w * 0.57f, topY),
                size = Size(barW, barH),
                cornerRadius = r
            )
        }
    }
}

/**
 * Playful Lock <-> Unlock vector morph icon with lifted & rotated shackle.
 */
@Composable
fun YLockMorphIcon(
    locked: Boolean,
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val openProgress = rememberSpringFloat(
        targetValue = if (locked) 0f else 1f,
        feel = YSpringFeel.Playful
    )
    val shacklePath = remember { Path() }
    Canvas(
        modifier = modifier
            .size(size)
            .yIconSemantics(if (locked) "Locked" else "Unlocked", openProgress.coerceIn(0f, 1f))
    ) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val liftY = -h * 0.09f * openProgress.coerceIn(0f, 1.2f)
        val swingDeg = -24f * openProgress.coerceIn(0f, 1.2f)

        rotate(degrees = swingDeg, pivot = Offset(w * 0.69f, h * 0.45f)) {
            shacklePath.rewind()
            shacklePath.moveTo(w * 0.31f, h * 0.46f + liftY)
            shacklePath.lineTo(w * 0.31f, h * 0.30f + liftY)
            shacklePath.cubicTo(
                w * 0.31f, h * 0.14f + liftY,
                w * 0.69f, h * 0.14f + liftY,
                w * 0.69f, h * 0.30f + liftY
            )
            shacklePath.lineTo(w * 0.69f, h * 0.46f)
            drawPath(shacklePath, color = tint, style = stroke)
        }
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.18f, h * 0.45f),
            size = Size(w * 0.64f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
            style = stroke
        )
    }
}

enum class YReactionKind { HEART, FLAME, SPARK, THUMB }

/**
 * Pure vector reaction icon (zero emojis) with bouncy selection pop + expanding ring burst.
 */
@Composable
fun YReactionBurstIcon(
    kind: YReactionKind,
    active: Boolean,
    tint: Color = when (kind) {
        YReactionKind.HEART -> Color(0xFFFE2E4B)
        YReactionKind.FLAME -> Color(0xFFF59E0B)
        YReactionKind.SPARK -> Color(0xFFD89A6A)
        YReactionKind.THUMB -> Color(0xFF22C55E)
    },
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val pop = rememberSpringFloat(
        targetValue = if (active) 1f else 0f,
        feel = YSpringFeel.Bouncy
    )
    val iconPath = remember { Path() }
    val scale = 1f + (pop * 0.18f).coerceIn(-0.15f, 0.34f)
    Canvas(
        modifier = modifier
            .size(size)
            .yIconSemantics(kind.name.lowercase(), pop.coerceIn(0f, 1f))
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        val w = this.size.width
        val h = this.size.height
        if (pop > 0.05f && pop < 0.95f) {
            drawCircle(
                color = tint.copy(alpha = (1f - pop) * 0.55f),
                radius = w * (0.35f + 0.35f * pop),
                style = Stroke(width = w * 0.08f)
            )
        }
        iconPath.rewind()
        when (kind) {
            YReactionKind.HEART -> {
                iconPath.moveTo(w * 0.50f, h * 0.84f)
                iconPath.cubicTo(w * 0.14f, h * 0.58f, w * 0.10f, h * 0.24f, w * 0.32f, h * 0.20f)
                iconPath.cubicTo(w * 0.42f, h * 0.18f, w * 0.48f, h * 0.28f, w * 0.50f, h * 0.34f)
                iconPath.cubicTo(w * 0.52f, h * 0.28f, w * 0.58f, h * 0.18f, w * 0.68f, h * 0.20f)
                iconPath.cubicTo(w * 0.90f, h * 0.24f, w * 0.86f, h * 0.58f, w * 0.50f, h * 0.84f)
                iconPath.close()
            }
            YReactionKind.SPARK -> {
                iconPath.moveTo(w * 0.50f, h * 0.10f)
                iconPath.lineTo(w * 0.62f, h * 0.38f)
                iconPath.lineTo(w * 0.90f, h * 0.50f)
                iconPath.lineTo(w * 0.62f, h * 0.62f)
                iconPath.lineTo(w * 0.50f, h * 0.90f)
                iconPath.lineTo(w * 0.38f, h * 0.62f)
                iconPath.lineTo(w * 0.10f, h * 0.50f)
                iconPath.lineTo(w * 0.38f, h * 0.38f)
                iconPath.close()
            }
            YReactionKind.FLAME -> {
                iconPath.moveTo(w * 0.52f, h * 0.12f)
                iconPath.cubicTo(w * 0.72f, h * 0.32f, w * 0.82f, h * 0.52f, w * 0.74f, h * 0.72f)
                iconPath.cubicTo(w * 0.66f, h * 0.88f, w * 0.34f, h * 0.88f, w * 0.26f, h * 0.72f)
                iconPath.cubicTo(w * 0.20f, h * 0.54f, w * 0.34f, h * 0.38f, w * 0.44f, h * 0.30f)
                iconPath.cubicTo(w * 0.42f, h * 0.42f, w * 0.48f, h * 0.46f, w * 0.52f, h * 0.38f)
                iconPath.close()
            }
            YReactionKind.THUMB -> {
                iconPath.moveTo(w * 0.28f, h * 0.48f)
                iconPath.lineTo(w * 0.46f, h * 0.18f)
                iconPath.lineTo(w * 0.58f, h * 0.22f)
                iconPath.lineTo(w * 0.54f, h * 0.44f)
                iconPath.lineTo(w * 0.82f, h * 0.44f)
                iconPath.lineTo(w * 0.74f, h * 0.84f)
                iconPath.lineTo(w * 0.28f, h * 0.84f)
                iconPath.close()
            }
        }
        if (active) {
            drawPath(iconPath, color = tint)
        } else {
            drawPath(iconPath, color = tint, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * 3-bar animated EQ vector (GPU `scaleY` only — pauses cleanly when inactive or reduced motion).
 */
@Composable
fun YAnimatedEqBars(
    active: Boolean,
    tint: Color = Color.White,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val phase = if (active && !reduced) {
        val t = rememberInfiniteTransition(label = "eqBars")
        t.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
            label = "eqPhase"
        ).value
    } else 0f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.20f
        val r = CornerRadius(barW / 2f, barW / 2f)
        val xs = listOf(w * 0.12f, w * 0.40f, w * 0.68f)
        xs.forEachIndexed { idx, x ->
            val frac = if (active && !reduced) {
                0.35f + 0.65f * ((sin(phase + idx * 1.3f) + 1f) * 0.5f)
            } else 0.35f
            val bh = h * frac
            drawRoundRect(
                color = tint,
                topLeft = Offset(x, h - bh),
                size = Size(barW, bh),
                cornerRadius = r
            )
        }
    }
}

/**
 * 3-dot staggered typing indicator (GPU `translationY` only).
 */
@Composable
fun YTypingDots(
    tint: Color = Color(0xFFA6A3AA),
    dotSize: Dp = 5.dp,
    modifier: Modifier = Modifier
) {
    val reduced = rememberReducedMotion()
    val phase = if (!reduced) {
        val t = rememberInfiniteTransition(label = "typingDots")
        t.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart),
            label = "typingPhase"
        ).value
    } else 0f

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val wave = if (!reduced) sin(phase - idx * 0.85f).coerceAtLeast(0f) else 0f
            Canvas(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        translationY = -wave * 3.dp.toPx()
                        alpha = 0.40f + 0.60f * wave
                    }
            ) {
                drawCircle(color = tint)
            }
        }
    }
}
