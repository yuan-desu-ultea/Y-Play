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
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

/**
 * Obsidian-Crimson / Ice-Frost glass backdrop with batched point lattice.
 * In [liteBackdrop] mode (Android 10-13 auto-profile / Lite perfMode), uses a single lightweight
 * vertical vignette with 0 radial orb passes and 0 dot draws to maximize GPU fill-rate headroom.
 */
@Composable
fun YPlayAuroraSurface(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") animated: Boolean = false,
    liteBackdrop: Boolean = false,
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
                if (liteBackdrop) {
                    val washBrush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.08f * baseAlphaScale),
                            Color.Transparent,
                            Color.Transparent
                        )
                    )
                    onDrawBehind {
                        drawRect(brush = washBrush)
                    }
                } else {
                    val secondaryGlow = if (palette.isDark) Color(0xFFFF606E) else Color(0xFF6EC8EB)
                    val deepGlow = if (palette.isDark) Color(0xFF780C16) else Color(0xFFB5E4F7)
                    val orbs = listOf(
                        Triple(
                            Offset(w * 0.12f, h * 0.06f),
                            (w * 0.58f).coerceAtLeast(1f),
                            accent.copy(alpha = 0.20f * baseAlphaScale)
                        ),
                        Triple(
                            Offset(w * 0.90f, h * 0.36f),
                            (w * 0.48f).coerceAtLeast(1f),
                            secondaryGlow.copy(alpha = 0.16f * baseAlphaScale)
                        ),
                        Triple(
                            Offset(w * 0.08f, h * 0.82f),
                            (w * 0.52f).coerceAtLeast(1f),
                            deepGlow.copy(alpha = 0.22f * baseAlphaScale)
                        )
                    ).map { (center, radius, color) ->
                        Triple(
                            center,
                            radius,
                            Brush.radialGradient(
                                colors = listOf(color, Color.Transparent),
                                center = center,
                                radius = radius
                            )
                        )
                    }

                    // Batched single-call PointMode.Points lattice instead of 180 individual drawCircle passes
                    val dotStep = 18.dp.toPx().coerceAtLeast(14f)
                    val dotDiameter = 1.8.dp.toPx().coerceAtLeast(1.8f)
                    val dotColor = if (palette.isDark) Color.White else Color(0xFF0F233A)
                    val edgeBandTop = h * 0.25f
                    val edgeBandBottom = h * 0.75f
                    val dotOffsets = ArrayList<Offset>(140)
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
                    val dotPaint = dotColor.copy(alpha = if (palette.isDark) 0.042f else 0.055f)

                    onDrawBehind {
                        for ((center, radius, brush) in orbs) {
                            drawCircle(brush = brush, center = center, radius = radius)
                        }
                        if (dotOffsets.isNotEmpty()) {
                            drawPoints(
                                points = dotOffsets,
                                pointMode = PointMode.Points,
                                color = dotPaint,
                                strokeWidth = dotDiameter,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
    ) {
        content()
    }
}
