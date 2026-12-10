package com.yplay.player.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.yplay.player.ui.icons.rememberReducedMotion

/**
 * Matches the translucent radial crimson aurora blobs behind AMOLED / Light surfaces
 * in the 54 design boards while keeping GPU fill bounded and halting when reduced motion is active.
 */
@Composable
fun YPlayAuroraSurface(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = LocalYPlayPalette.current
    val reducedMotion = rememberReducedMotion()
    val drift = if (animated && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "auroraDrift")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "auroraT"
        )
        t
    } else {
        0.25f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val baseAlphaScale = if (palette.isDark) 1f else 0.45f
            val accent = palette.accent

            fun drawOrb(center: Offset, radius: Float, color: Color) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    center = center,
                    radius = radius
                )
            }

            drawOrb(
                center = Offset(w * 0.08f + drift * 54f, h * 0.04f + drift * 60f),
                radius = w * 0.56f,
                color = accent.copy(alpha = 0.28f * baseAlphaScale)
            )
            drawOrb(
                center = Offset(w * 0.94f - drift * 60f, h * 0.36f + drift * 44f),
                radius = w * 0.48f,
                color = Color(0xFFFF606E).copy(alpha = 0.16f * baseAlphaScale)
            )
            drawOrb(
                center = Offset(w * 0.05f + drift * 46f, h * 0.78f - drift * 36f),
                radius = w * 0.52f,
                color = Color(0xFF780C16).copy(alpha = 0.24f * baseAlphaScale)
            )
        }
        content()
    }
}
