package com.yplay.player.ui.icons

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.yplay.player.data.XiTrueRank
import com.yplay.player.ui.components.XiTrueAnimatedBadge
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Crisp 1.8dp stroke vector chrome & player transport icons replacing Unicode glyphs. */

@Composable
fun BackArrowIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Back"
) {
    Box(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val chevron = Path().apply {
                    moveTo(15.2f * s, 5.5f * s)
                    lineTo(8.5f * s, 12f * s)
                    lineTo(15.2f * s, 18.5f * s)
                }
                onDrawBehind {
                    drawPath(chevron, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun ChevronIcon(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    down: Boolean = false,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    val rot = rememberSpringFloat(if (down) 90f else 0f, YSpringFeel.Snappy)
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(9.2f * s, 6.5f * s)
            lineTo(14.8f * s, 12f * s)
            lineTo(9.2f * s, 17.5f * s)
        }
        rotate(degrees = rot, pivot = Offset(12f * s, 12f * s)) {
            drawPath(path, color = tint, style = stroke)
        }
    }
}

@Composable
fun SkipTrackIcon(
    next: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (next) "Next item" else "Previous item" }
    ) {
        val s = this.size.minDimension / 24f
        val strokeW = YIconDefaults.StrokeWidthDp * s
        val tri = Path().apply {
            if (next) {
                moveTo(5.2f * s, 5.6f * s)
                lineTo(14.6f * s, 12f * s)
                lineTo(5.2f * s, 18.4f * s)
            } else {
                moveTo(18.8f * s, 5.6f * s)
                lineTo(9.4f * s, 12f * s)
                lineTo(18.8f * s, 18.4f * s)
            }
            close()
        }
        drawPath(tri, color = tint)
        val barX = if (next) 18.0f * s else 6.0f * s
        drawLine(
            color = tint,
            start = Offset(barX, 5.8f * s),
            end = Offset(barX, 18.2f * s),
            strokeWidth = strokeW * 1.15f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun MoreVertIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "More options"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val r = 1.65f * s
        drawCircle(tint, radius = r, center = Offset(12f * s, 5.6f * s))
        drawCircle(tint, radius = r, center = Offset(12f * s, 12f * s))
        drawCircle(tint, radius = r, center = Offset(12f * s, 18.4f * s))
    }
}

@Composable
fun CloseIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Close"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val sw = YIconDefaults.StrokeWidthDp * s
        drawLine(tint, Offset(6.2f * s, 6.2f * s), Offset(17.8f * s, 17.8f * s), sw, StrokeCap.Round)
        drawLine(tint, Offset(17.8f * s, 6.2f * s), Offset(6.2f * s, 17.8f * s), sw, StrokeCap.Round)
    }
}

@Composable
fun DownloadBadgeIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Downloads"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(12f * s, 4.5f * s), Offset(12f * s, 14.5f * s), stroke.width, StrokeCap.Round)
        val head = Path().apply {
            moveTo(7.5f * s, 10.6f * s)
            lineTo(12f * s, 15.0f * s)
            lineTo(16.5f * s, 10.6f * s)
        }
        drawPath(head, color = tint, style = stroke)
        val tray = Path().apply {
            moveTo(4.8f * s, 16.4f * s)
            lineTo(4.8f * s, 19.2f * s)
            lineTo(19.2f * s, 19.2f * s)
            lineTo(19.2f * s, 16.4f * s)
        }
        drawPath(tray, color = tint, style = stroke)
    }
}

@Composable
fun AspectFitIcon(
    modifier: Modifier = Modifier,
    mode: String = "contain",
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current
) {
    val targetInsetX = when (mode.lowercase()) {
        "fill", "stretch" -> 3.8f
        "cover" -> 4.8f
        else -> 7.0f
    }
    val targetInsetY = when (mode.lowercase()) {
        "fill", "stretch" -> 5.6f
        "cover" -> 6.4f
        else -> 8.2f
    }
    val insetX = rememberSpringFloat(targetInsetX, YSpringFeel.Snappy)
    val insetY = rememberSpringFloat(targetInsetY, YSpringFeel.Snappy)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Aspect ratio $mode" }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.6f * s, 5.4f * s),
            size = Size(16.8f * s, 13.2f * s),
            cornerRadius = CornerRadius(2.6f * s, 2.6f * s),
            style = stroke
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.78f),
            topLeft = Offset(insetX * s, insetY * s),
            size = Size((24f - insetX * 2f) * s, (24f - insetY * 2f) * s),
            cornerRadius = CornerRadius(lerp(1.2f, 2.0f, (7.0f - insetX) / 3.2f) * s),
            style = Stroke(width = 1.45f * s)
        )
    }
}

@Composable
fun PlayTriangleIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Play"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val path = Path().apply {
            moveTo(7.0f * s, 5.2f * s)
            lineTo(18.6f * s, 12f * s)
            lineTo(7.0f * s, 18.8f * s)
            close()
        }
        drawPath(path, color = tint)
    }
}

@Composable
fun LibraryStackIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Library" }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(4.2f * s, 7.4f * s),
            size = Size(15.6f * s, 12.2f * s),
            cornerRadius = CornerRadius(2.4f * s, 2.4f * s),
            style = stroke
        )
        drawLine(tint.copy(alpha = 0.78f), Offset(6.8f * s, 4.6f * s), Offset(17.2f * s, 4.6f * s), stroke.width, StrokeCap.Round)
        val play = Path().apply {
            moveTo(10.2f * s, 10.6f * s)
            lineTo(15.2f * s, 13.5f * s)
            lineTo(10.2f * s, 16.4f * s)
            close()
        }
        drawPath(play, color = tint)
    }
}

@Composable
fun PlaylistQueueIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Playlists"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val sw = YIconDefaults.StrokeWidthDp * s
        drawLine(tint, Offset(4.5f * s, 7.2f * s), Offset(15.2f * s, 7.2f * s), sw, StrokeCap.Round)
        drawLine(tint, Offset(4.5f * s, 12.0f * s), Offset(15.2f * s, 12.0f * s), sw, StrokeCap.Round)
        drawLine(tint, Offset(4.5f * s, 16.8f * s), Offset(11.4f * s, 16.8f * s), sw, StrokeCap.Round)
        val play = Path().apply {
            moveTo(14.5f * s, 14.2f * s)
            lineTo(20.0f * s, 17.2f * s)
            lineTo(14.5f * s, 20.2f * s)
            close()
        }
        drawPath(play, color = tint)
    }
}

@Composable
fun HeadphonesIcon(
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    val activeFill = rememberSpringFloat(if (active) 1f else 0f, YSpringFeel.Smooth)
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val band = Path().apply {
            arcTo(
                rect = Rect(4.2f * s, 4.4f * s, 19.8f * s, 20.0f * s),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = true
            )
        }
        drawPath(band, color = tint, style = stroke)
        listOf(4.2f, 16.0f).forEach { leftX ->
            if (activeFill > 0.02f) {
                drawRoundRect(
                    color = tint.copy(alpha = 0.28f * activeFill),
                    topLeft = Offset(leftX * s, 12.2f * s),
                    size = Size(3.8f * s, 6.8f * s),
                    cornerRadius = CornerRadius(1.7f * s, 1.7f * s)
                )
            }
            drawRoundRect(
                color = tint,
                topLeft = Offset(leftX * s, 12.2f * s),
                size = Size(3.8f * s, 6.8f * s),
                cornerRadius = CornerRadius(1.7f * s, 1.7f * s),
                style = stroke
            )
        }
    }
}

@Composable
fun InfoCircleIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Developer info"
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val c = Offset(12f * s, 12f * s)
        drawCircle(color = tint, radius = 8.8f * s, center = c, style = stroke)
        drawCircle(color = tint, radius = 1.15f * s, center = Offset(12f * s, 7.6f * s))
        drawLine(
            color = tint,
            start = Offset(12f * s, 11.2f * s),
            end = Offset(12f * s, 16.6f * s),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun RecapSparkIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = tint.copy(alpha = 0.85f), radius = 8.6f * s, center = Offset(12f * s, 12f * s), style = stroke)
        // Rising audio/watch pulse bars inside circle
        drawLine(tint, Offset(8.4f * s, 14.5f * s), Offset(8.4f * s, 11.8f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(12.0f * s, 15.2f * s), Offset(12.0f * s, 8.6f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(15.6f * s, 14.5f * s), Offset(15.6f * s, 10.6f * s), stroke.width, StrokeCap.Round)
    }
}

@Composable
fun HelpShieldIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = tint, radius = 8.8f * s, center = Offset(12f * s, 12f * s), style = stroke)
        val q = Path().apply {
            moveTo(9.6f * s, 9.5f * s)
            cubicTo(9.6f * s, 7.2f * s, 14.4f * s, 7.2f * s, 14.4f * s, 9.6f * s)
            cubicTo(14.4f * s, 11.4f * s, 12f * s, 11.6f * s, 12f * s, 13.5f * s)
        }
        drawPath(q, color = tint, style = stroke)
        drawCircle(color = tint, radius = 1.05f * s, center = Offset(12f * s, 16.5f * s))
    }
}

@Composable
fun CopyClipIcon(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(8.6f * s, 8.6f * s),
            size = Size(10.6f * s, 11.2f * s),
            cornerRadius = CornerRadius(2.2f * s, 2.2f * s),
            style = stroke
        )
        val backPath = Path().apply {
            moveTo(6.2f * s, 15.2f * s)
            lineTo(5.6f * s, 15.2f * s)
            cubicTo(4.7f * s, 15.2f * s, 4.2f * s, 14.7f * s, 4.2f * s, 13.8f * s)
            lineTo(4.2f * s, 5.8f * s)
            cubicTo(4.2f * s, 4.9f * s, 4.7f * s, 4.2f * s, 5.6f * s, 4.2f * s)
            lineTo(13.8f * s, 4.2f * s)
            cubicTo(14.7f * s, 4.2f * s, 15.4f * s, 4.7f * s, 15.4f * s, 5.6f * s)
            lineTo(15.4f * s, 6.2f * s)
        }
        drawPath(backPath, color = tint.copy(alpha = 0.78f), style = stroke)
    }
}

@Composable
fun BugCodeIcon(
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
    ) {
        val s = this.size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(7.2f * s, 7.6f * s),
            size = Size(9.6f * s, 11.2f * s),
            cornerRadius = CornerRadius(4.5f * s, 4.5f * s),
            style = stroke
        )
        drawLine(tint, Offset(9.2f * s, 5.0f * s), Offset(10.6f * s, 7.4f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(14.8f * s, 5.0f * s), Offset(13.4f * s, 7.4f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(4.4f * s, 11.4f * s), Offset(7.0f * s, 11.4f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(17.0f * s, 11.4f * s), Offset(19.6f * s, 11.4f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(4.8f * s, 15.8f * s), Offset(7.2f * s, 15.0f * s), stroke.width, StrokeCap.Round)
        drawLine(tint, Offset(19.2f * s, 15.8f * s), Offset(16.8f * s, 15.0f * s), stroke.width, StrokeCap.Round)
    }
}

@Composable
fun FolderOpenIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Folder"
) {
    Box(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val path = Path().apply {
                    moveTo(3.6f * s, 6.2f * s)
                    cubicTo(3.6f * s, 5.2f * s, 4.3f * s, 4.6f * s, 5.3f * s, 4.6f * s)
                    lineTo(9.4f * s, 4.6f * s)
                    lineTo(11.3f * s, 7.0f * s)
                    lineTo(18.7f * s, 7.0f * s)
                    cubicTo(19.7f * s, 7.0f * s, 20.4f * s, 7.7f * s, 20.4f * s, 8.7f * s)
                    lineTo(20.4f * s, 17.6f * s)
                    cubicTo(20.4f * s, 18.6f * s, 19.7f * s, 19.4f * s, 18.7f * s, 19.4f * s)
                    lineTo(5.3f * s, 19.4f * s)
                    cubicTo(4.3f * s, 19.4f * s, 3.6f * s, 18.6f * s, 3.6f * s, 17.6f * s)
                    close()
                }
                onDrawBehind {
                    drawPath(path, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun ShuffleIcon(
    active: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current
) {
    val label = if (active) "Shuffle on" else "Shuffle off"
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = label }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val p1 = Path().apply {
                    moveTo(3.8f * s, 17.0f * s)
                    cubicTo(9.2f * s, 17.0f * s, 14.8f * s, 7.0f * s, 20.0f * s, 7.0f * s)
                }
                val p2 = Path().apply {
                    moveTo(3.8f * s, 7.0f * s)
                    cubicTo(9.2f * s, 7.0f * s, 14.8f * s, 17.0f * s, 20.0f * s, 17.0f * s)
                }
                val headTop = Path().apply {
                    moveTo(17.2f * s, 4.4f * s)
                    lineTo(20.2f * s, 7.0f * s)
                    lineTo(17.2f * s, 9.6f * s)
                }
                val headBot = Path().apply {
                    moveTo(17.2f * s, 14.4f * s)
                    lineTo(20.2f * s, 17.0f * s)
                    lineTo(17.2f * s, 19.6f * s)
                }
                onDrawBehind {
                    drawPath(p1, color = tint, style = stroke)
                    drawPath(p2, color = tint, style = stroke)
                    drawPath(headTop, color = tint, style = stroke)
                    drawPath(headBot, color = tint, style = stroke)
                    if (active) {
                        drawCircle(tint, radius = 1.4f * s, center = Offset(12f * s, 20.8f * s))
                    }
                }
            }
    )
}

@Composable
fun RepeatIcon(
    active: Boolean,
    repeatOne: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LocalContentColor.current
) {
    val label = when {
        repeatOne -> "Repeat one"
        active -> "Repeat all"
        else -> "Repeat off"
    }
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = label }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val topLoop = Path().apply {
                    moveTo(4.2f * s, 11.4f * s)
                    lineTo(4.2f * s, 9.2f * s)
                    cubicTo(4.2f * s, 7.5f * s, 5.5f * s, 6.4f * s, 7.2f * s, 6.4f * s)
                    lineTo(19.2f * s, 6.4f * s)
                }
                val botLoop = Path().apply {
                    moveTo(19.8f * s, 12.6f * s)
                    lineTo(19.8f * s, 14.8f * s)
                    cubicTo(19.8f * s, 16.5f * s, 18.5f * s, 17.6f * s, 16.8f * s, 17.6f * s)
                    lineTo(4.8f * s, 17.6f * s)
                }
                val topHead = Path().apply {
                    moveTo(16.6f * s, 3.8f * s)
                    lineTo(19.6f * s, 6.4f * s)
                    lineTo(16.6f * s, 9.0f * s)
                }
                val botHead = Path().apply {
                    moveTo(7.4f * s, 15.0f * s)
                    lineTo(4.4f * s, 17.6f * s)
                    lineTo(7.4f * s, 20.2f * s)
                }
                onDrawBehind {
                    drawPath(topLoop, color = tint, style = stroke)
                    drawPath(botLoop, color = tint, style = stroke)
                    drawPath(topHead, color = tint, style = stroke)
                    drawPath(botHead, color = tint, style = stroke)
                    if (repeatOne) {
                        drawLine(tint, Offset(12f * s, 9.4f * s), Offset(12f * s, 14.6f * s), stroke.width, StrokeCap.Round)
                    } else if (active) {
                        drawCircle(tint, radius = 1.4f * s, center = Offset(12f * s, 21.0f * s))
                    }
                }
            }
    )
}

@Composable
fun SmallLockIcon(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Locked"
) {
    Box(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shackle = Path().apply {
                    moveTo(8.2f * s, 10.6f * s)
                    lineTo(8.2f * s, 7.6f * s)
                    cubicTo(8.2f * s, 4.9f * s, 15.8f * s, 4.9f * s, 15.8f * s, 7.6f * s)
                    lineTo(15.8f * s, 10.6f * s)
                }
                onDrawBehind {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(5.2f * s, 10.6f * s),
                        size = Size(13.6f * s, 9.6f * s),
                        cornerRadius = CornerRadius(2.4f * s, 2.4f * s),
                        style = stroke
                    )
                    drawPath(shackle, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun FlameStreakIcon(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val outer = Path().apply {
                    moveTo(12.2f * s, 2.8f * s)
                    cubicTo(15.8f * s, 6.4f * s, 18.6f * s, 9.6f * s, 18.6f * s, 13.8f * s)
                    cubicTo(18.6f * s, 18.1f * s, 15.6f * s, 21.0f * s, 12.0f * s, 21.0f * s)
                    cubicTo(8.4f * s, 21.0f * s, 5.4f * s, 18.1f * s, 5.4f * s, 13.8f * s)
                    cubicTo(5.4f * s, 11.4f * s, 6.8f * s, 9.0f * s, 8.2f * s, 7.6f * s)
                    cubicTo(8.6f * s, 9.6f * s, 9.8f * s, 10.6f * s, 10.6f * s, 10.4f * s)
                    cubicTo(10.8f * s, 7.8f * s, 11.4f * s, 5.2f * s, 12.2f * s, 2.8f * s)
                    close()
                }
                onDrawBehind {
                    drawPath(outer, color = tint.copy(alpha = 0.22f))
                    drawPath(outer, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun ClockWindowIcon(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    drawCircle(tint, radius = 8.4f * s, center = Offset(12f * s, 12f * s), style = stroke)
                    drawLine(tint, Offset(12f * s, 7.6f * s), Offset(12f * s, 12.2f * s), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(12f * s, 12.2f * s), Offset(15.4f * s, 14.2f * s), stroke.width, StrokeCap.Round)
                }
            }
    )
}

@Composable
fun TrophyRankIcon(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = 1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cup = Path().apply {
                    moveTo(7.2f * s, 4.5f * s)
                    lineTo(16.8f * s, 4.5f * s)
                    lineTo(16.0f * s, 11.4f * s)
                    cubicTo(15.7f * s, 13.8f * s, 14.0f * s, 15.2f * s, 12f * s, 15.2f * s)
                    cubicTo(10.0f * s, 15.2f * s, 8.3f * s, 13.8f * s, 8.0f * s, 11.4f * s)
                    close()
                }
                onDrawBehind {
                    drawPath(cup, color = tint, style = stroke)
                    drawLine(tint, Offset(12f * s, 15.4f * s), Offset(12f * s, 19.6f * s), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(8.6f * s, 19.8f * s), Offset(15.4f * s, 19.8f * s), stroke.width, StrokeCap.Round)
                }
            }
    )
}

@Composable
fun QrScanIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "Scan card"
) {
    Box(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val corners = Path().apply {
                    moveTo(4.2f * s, 8.2f * s); lineTo(4.2f * s, 4.8f * s); lineTo(7.8f * s, 4.8f * s)
                    moveTo(16.2f * s, 4.8f * s); lineTo(19.8f * s, 4.8f * s); lineTo(19.8f * s, 8.2f * s)
                    moveTo(4.2f * s, 15.8f * s); lineTo(4.2f * s, 19.2f * s); lineTo(7.8f * s, 19.2f * s)
                    moveTo(16.2f * s, 19.2f * s); lineTo(19.8f * s, 19.2f * s); lineTo(19.8f * s, 15.8f * s)
                }
                onDrawBehind {
                    drawPath(corners, color = tint, style = stroke)
                    drawLine(tint, Offset(7.2f * s, 12f * s), Offset(16.8f * s, 12f * s), stroke.width, StrokeCap.Round)
                }
            }
    )
}

@Composable
fun UserProfileIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = "My Profile"
) {
    Box(
        modifier = modifier
            .size(size)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it }
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val shoulders = Path().apply {
                    moveTo(5.2f * s, 19.6f * s)
                    cubicTo(5.8f * s, 15.6f * s, 8.6f * s, 14.0f * s, 12.0f * s, 14.0f * s)
                    cubicTo(15.4f * s, 14.0f * s, 18.2f * s, 15.6f * s, 18.8f * s, 19.6f * s)
                }
                onDrawBehind {
                    drawCircle(tint, radius = 3.8f * s, center = Offset(12f * s, 8.0f * s), style = stroke)
                    drawPath(shoulders, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun EditPencilIcon(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val body = Path().apply {
                    moveTo(4.5f * s, 19.5f * s)
                    lineTo(6.0f * s, 15.0f * s)
                    lineTo(16.6f * s, 4.4f * s)
                    lineTo(19.6f * s, 7.4f * s)
                    lineTo(9.0f * s, 18.0f * s)
                    close()
                }
                onDrawBehind {
                    drawPath(body, color = tint, style = stroke)
                }
            }
    )
}

@Composable
fun DiagonalTrendArrowIcon(
    upRight: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val s = this.size.minDimension / 24f
                val stroke = Stroke(width = 2.1f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    if (upRight) {
                        drawLine(tint, Offset(12f * s, 18f * s), Offset(12f * s, 6f * s), stroke.width, StrokeCap.Round)
                        drawLine(tint, Offset(7.2f * s, 10.6f * s), Offset(12f * s, 5.8f * s), stroke.width, StrokeCap.Round)
                        drawLine(tint, Offset(16.8f * s, 10.6f * s), Offset(12f * s, 5.8f * s), stroke.width, StrokeCap.Round)
                    } else {
                        drawLine(tint, Offset(12f * s, 6f * s), Offset(12f * s, 18f * s), stroke.width, StrokeCap.Round)
                        drawLine(tint, Offset(7.2f * s, 13.4f * s), Offset(12f * s, 18.2f * s), stroke.width, StrokeCap.Round)
                        drawLine(tint, Offset(16.8f * s, 13.4f * s), Offset(12f * s, 18.2f * s), stroke.width, StrokeCap.Round)
                    }
                }
            }
    )
}

/**
 * 8-rank pre-rendered animated tier badge wrapper (Wood -> Silver -> Platinum -> Gold -> Emerald -> Diamond -> Ruby -> Crimson).
 */
@Composable
fun TierBadgeIcon(
    tierOrdinal: Int,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    unlocked: Boolean = true,
    animateShine: Boolean = false,
    isDarkSurface: Boolean = true,
    contentDescription: String? = null
) {
    val rank = XiTrueRank.entries.getOrElse(tierOrdinal.coerceIn(0, XiTrueRank.entries.lastIndex)) { XiTrueRank.WOOD }
    XiTrueAnimatedBadge(
        rank = rank,
        size = size,
        modifier = modifier
            .then(if (!unlocked) Modifier.graphicsLayer { alpha = 0.40f } else Modifier)
            .let { if (contentDescription != null) it.semantics { this.contentDescription = contentDescription } else it },
        isActive = animateShine || unlocked,
        showIdleEffects = animateShine && unlocked,
        enableTapReplay = unlocked,
        allowCrimsonEmbers = false
    )
}
