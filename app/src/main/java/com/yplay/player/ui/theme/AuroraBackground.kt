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
    isHome: Boolean = false,
    @Suppress("UNUSED_PARAMETER") animated: Boolean = false,
    liteBackdrop: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = LocalYPlayPalette.current
    val baseBg = if (isHome) palette.bgHome else palette.bg
    val accent = palette.accent

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val glowCenter = Offset(w * 0.5f, h * 0.04f)
                val glowRadius = (w * 0.85f).coerceAtLeast(1f)
                val glowBrush = if (isHome || liteBackdrop) {
                    null
                } else {
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (palette.isDark) 0.14f else 0.06f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    )
                }
                onDrawBehind {
                    if (glowBrush != null) {
                        drawCircle(brush = glowBrush, center = glowCenter, radius = glowRadius)
                    }
                }
            }
    ) {
        content()
    }
}
