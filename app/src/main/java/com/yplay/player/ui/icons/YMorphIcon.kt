package com.yplay.player.ui.icons

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

class YMorph(
    val from: List<FloatArray>,
    val to: List<FloatArray>,
    val fixed: String?,
    val solid: Boolean,
    val damping: Float,
    val stiffness: Float
)

object YMorphs {
    val PlayPause = YMorph(
        listOf(
            floatArrayOf(8f, 5.5f, 13.5f, 9f, 13.5f, 15f, 8f, 18.5f),
            floatArrayOf(13.5f, 9f, 18.5f, 12f, 18.5f, 12f, 13.5f, 15f)
        ),
        listOf(
            floatArrayOf(7f, 5.5f, 9f, 5.5f, 9f, 18.5f, 7f, 18.5f),
            floatArrayOf(15f, 5.5f, 17f, 5.5f, 17f, 18.5f, 15f, 18.5f)
        ),
        null,
        true,
        1.0f,
        1500f
    )
    val DownloadDone = YMorph(
        listOf(
            floatArrayOf(7f, 11f, 12f, 16f, 17f, 11f),
            floatArrayOf(12f, 4f, 12f, 15f)
        ),
        listOf(
            floatArrayOf(5f, 12f, 10f, 17f, 19f, 8f),
            floatArrayOf(10f, 17f, 10f, 17f)
        ),
        null,
        false,
        0.75f,
        400f
    )
    val VolumeMute = YMorph(
        listOf(
            floatArrayOf(16f, 9f, 19f, 12f),
            floatArrayOf(16f, 15f, 19f, 12f)
        ),
        listOf(
            floatArrayOf(16f, 9f, 21f, 15f),
            floatArrayOf(16f, 15f, 21f, 9f)
        ),
        "M4 9h3l6-5v16l-6-5H4z",
        false,
        0.75f,
        400f
    )
    val LockUnlock = YMorph(
        listOf(floatArrayOf(8f, 11f, 8f, 8f, 9f, 5f, 12f, 4f, 15f, 5f, 16f, 8f, 16f, 11f)),
        listOf(floatArrayOf(8f, 11f, 8f, 7f, 9f, 4f, 12f, 3f, 15f, 4f, 16f, 7f, 16f, 7f)),
        "M8 11h8a3 3 0 0 1 3 3v4a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3v-4a3 3 0 0 1 3-3z",
        false,
        0.75f,
        400f
    )
}

@Composable
fun YMorphIcon(
    m: YMorph,
    on: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false
) {
    val t by animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(m.damping, m.stiffness),
        label = "morph"
    )
    val fixed = remember(m) { m.fixed?.let { PathParser().parsePathString(it).toPath() } }
    Canvas(
        modifier
            .size(24.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        scale(size.minDimension / 24f, Offset.Zero) {
            val path = Path()
            m.from.forEachIndexed { i, a ->
                val b = m.to[i]
                for (j in a.indices step 2) {
                    val x = a[j] + (b[j] - a[j]) * t
                    val y = a[j + 1] + (b[j + 1] - a[j + 1]) * t
                    if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                if (m.solid) path.close()
            }
            val line = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fixed?.let { drawPath(it, color, style = line) }
            if (m.solid) drawPath(path, color, style = Fill)
            drawPath(path, color, style = line)
        }
    }
}
