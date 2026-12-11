package com.yplay.player.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Translucent radial crimson aurora backdrop cached via drawWithCache so idle screens
 * consume 0 continuous GPU/CPU frames while preserving signature AMOLED / Light lighting.
 */
@Composable
fun YPlayAuroraSurface(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") animated: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = LocalYPlayPalette.current
    val baseAlphaScale = if (palette.isDark) 1f else 0.42f
    val accent = palette.accent

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val orbs = listOf(
                    Triple(
                        Offset(w * 0.12f, h * 0.06f),
                        w * 0.58f,
                        accent.copy(alpha = 0.24f * baseAlphaScale)
                    ),
                    Triple(
                        Offset(w * 0.90f, h * 0.36f),
                        w * 0.48f,
                        Color(0xFFFF606E).copy(alpha = 0.14f * baseAlphaScale)
                    ),
                    Triple(
                        Offset(w * 0.08f, h * 0.80f),
                        w * 0.52f,
                        Color(0xFF780C16).copy(alpha = 0.20f * baseAlphaScale)
                    )
                ).map { (center, radius, color) ->
                    Triple(
                        center,
                        radius.coerceAtLeast(1f),
                        Brush.radialGradient(
                            colors = listOf(color, Color.Transparent),
                            center = center,
                            radius = radius.coerceAtLeast(1f)
                        )
                    )
                }
                onDrawBehind {
                    for ((center, radius, brush) in orbs) {
                        drawCircle(brush = brush, center = center, radius = radius)
                    }
                }
            }
    ) {
        content()
    }
}
