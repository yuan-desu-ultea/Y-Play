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
import androidx.compose.ui.unit.dp

/**
 * Translucent Obsidian-Crimson / Ice-Frost glass backdrop with a cached static Dot-Matrix grid.
 * Computed once via drawWithCache so live/scrolling pages consume 0 continuous GPU/CPU frames.
 */
@Composable
fun YPlayAuroraSurface(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") animated: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = LocalYPlayPalette.current
    val baseAlphaScale = if (palette.isDark) 1f else 0.50f
    val accent = palette.accent

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val secondaryGlow = if (palette.isDark) Color(0xFFFF606E) else Color(0xFF6EC8EB)
                val deepGlow = if (palette.isDark) Color(0xFF780C16) else Color(0xFFB5E4F7)
                val orbs = listOf(
                    Triple(
                        Offset(w * 0.12f, h * 0.06f),
                        w * 0.60f,
                        accent.copy(alpha = 0.22f * baseAlphaScale)
                    ),
                    Triple(
                        Offset(w * 0.90f, h * 0.36f),
                        w * 0.50f,
                        secondaryGlow.copy(alpha = 0.18f * baseAlphaScale)
                    ),
                    Triple(
                        Offset(w * 0.08f, h * 0.82f),
                        w * 0.54f,
                        deepGlow.copy(alpha = 0.24f * baseAlphaScale)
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

                // Cached sparse Dot Matrix field concentrated lightly at top & bottom vignette
                val dotStep = 16.dp.toPx().coerceAtLeast(12f)
                val dotRadius = 0.95.dp.toPx().coerceAtLeast(1f)
                val dotColor = if (palette.isDark) Color.White else Color(0xFF0F233A)
                val edgeBandTop = h * 0.28f
                val edgeBandBottom = h * 0.72f
                val dotOffsets = ArrayList<Offset>(180)
                var y = dotStep * 0.5f
                while (y < h) {
                    if (y < edgeBandTop || y > edgeBandBottom) {
                        var x = dotStep * 0.5f
                        while (x < w) {
                            dotOffsets += Offset(x, y)
                            x += dotStep
                        }
                    }
                    y += dotStep
                }

                onDrawBehind {
                    for ((center, radius, brush) in orbs) {
                        drawCircle(brush = brush, center = center, radius = radius)
                    }
                    val dotAlpha = if (palette.isDark) 0.042f else 0.055f
                    val dotPaint = dotColor.copy(alpha = dotAlpha)
                    for (pt in dotOffsets) {
                        drawCircle(color = dotPaint, radius = dotRadius, center = pt)
                    }
                }
            }
    ) {
        content()
    }
}
