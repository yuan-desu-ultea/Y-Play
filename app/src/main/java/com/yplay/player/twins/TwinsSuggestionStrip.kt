package com.yplay.player.twins

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yplay.player.ui.components.YProgressThumbnail
import com.yplay.player.ui.components.formatDurationSec
import com.yplay.player.ui.theme.LocalYPlayPalette
import kotlin.math.abs
import kotlin.math.roundToInt

/** Pure-Kotlin axis lock helper (100% JVM unit-testable). */
object TwinsSuggestionGestureMath {
    const val HORIZONTAL_LOCK_SLOPE = 1.4f

    enum class LockAxis { NONE, HORIZONTAL, VERTICAL }

    fun classifyAxis(dx: Float, dy: Float, slopPx: Float): LockAxis {
        val ax = abs(dx)
        val ay = abs(dy)
        if (ax < slopPx && ay < slopPx) return LockAxis.NONE
        return if (ax > ay * HORIZONTAL_LOCK_SLOPE) LockAxis.HORIZONTAL else LockAxis.VERTICAL
    }
}

/**
 * 3-Way Swipe recommendation strip for TWINS chat:
 * - Swipe Left (`< 0`): Delete recommendation with animated trash bin (scale 0.7x -> 1.15x, lid tilt -28°).
 * - Swipe Right (`> 0`): Add to room queue with animated badge & duplicate protection.
 * - Swipe Up (`offsetY < 0`): Collapse strip to a slim centered `32dp × 3dp` `Suggestions` grabber handle.
 *
 * Strict axis lock (`dragSlop = 10dp`, `abs(dx) > abs(dy) * 1.4`) keeps vertical scrolling & edge-back safe.
 */
@Composable
fun TwinsSuggestionStrip(
    suggestions: List<TwinsLinkPreview>,
    queuedUrlsNorm: Set<String>,
    collapsed: Boolean,
    onCollapsedChange: (Boolean) -> Unit,
    onSendSuggestion: (TwinsLinkPreview) -> Unit,
    onDismissSuggestion: (TwinsLinkPreview) -> Unit,
    onEnqueueSuggestion: (TwinsLinkPreview) -> Unit
) {
    val p = LocalYPlayPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val slopPx = with(density) { 10.dp.toPx() }
    val actionThresholdPx = with(density) { 78.dp.toPx() }
    val collapseThresholdPx = with(density) { 42.dp.toPx() }

    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = !collapsed && suggestions.isNotEmpty(),
            enter = slideInVertically(
                initialOffsetY = { it / 2 },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { -it / 2 },
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)
            ) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.bg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                suggestions.take(2).forEach { sug ->
                    val normUrl = remember(sug.url) { TwinsSyncMath.normalizeMediaUrl(sug.url) }
                    val alreadyQueued = normUrl in queuedUrlsNorm
                    var offsetX by remember(sug.url) { mutableFloatStateOf(0f) }
                    var offsetY by remember(sug.url) { mutableFloatStateOf(0f) }
                    var isDragging by remember(sug.url) { mutableStateOf(false) }
                    var lockAxis by remember(sug.url) { mutableStateOf(TwinsSuggestionGestureMath.LockAxis.NONE) }
                    var tickFired by remember(sug.url) { mutableStateOf(false) }

                    // Follow finger 1:1 while dragging; spring smoothly only on release (zero rubbery lag)
                    val animX by animateFloatAsState(
                        targetValue = offsetX,
                        animationSpec = if (isDragging) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                        label = "sug_x"
                    )
                    val animY by animateFloatAsState(
                        targetValue = offsetY,
                        animationSpec = if (isDragging) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                        label = "sug_y"
                    )

                    val pastDelete = offsetX <= -actionThresholdPx
                    val pastQueue = offsetX >= actionThresholdPx
                    val binScale by animateFloatAsState(
                        targetValue = if (pastDelete) 1.15f else if (offsetX < -16f) 0.92f else 0.7f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                        label = "bin_scale"
                    )
                    val lidTilt by animateFloatAsState(
                        targetValue = if (pastDelete) -28f else 0f,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                        label = "bin_lid"
                    )
                    val queueScale by animateFloatAsState(
                        targetValue = if (pastQueue) 1.15f else 0.85f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                        label = "queue_scale"
                    )

                    val trackColor = when {
                        offsetX < -8f -> Color(0xFFC61826)
                        offsetX > 8f -> if (alreadyQueued) Color(0xFF2B2D38) else Color(0xFF1F7A3E)
                        else -> p.surface
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(trackColor)
                    ) {
                        // Swipe Right background (Queue)
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 12.dp)
                                .graphicsLayer {
                                    scaleX = queueScale
                                    scaleY = queueScale
                                    alpha = (offsetX / 48f).coerceIn(0f, 1f)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            TwinsQueueNavIcon(tint = Color.White, size = 14.dp)
                            Text(
                                text = if (alreadyQueued) "Queued" else "Queue",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Swipe Left background (Animated trash bin w/ lid tilt -28°)
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp)
                                .graphicsLayer {
                                    scaleX = binScale
                                    scaleY = binScale
                                    alpha = (-offsetX / 48f).coerceIn(0f, 1f)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Canvas(modifier = Modifier.size(16.dp)) {
                                val w = size.width
                                val h = size.height
                                val sw = 1.7.dp.toPx()
                                rotate(degrees = lidTilt, pivot = Offset(w * 0.22f, h * 0.28f)) {
                                    drawLine(Color.White, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), sw, StrokeCap.Round)
                                    drawLine(Color.White, Offset(w * 0.36f, h * 0.16f), Offset(w * 0.64f, h * 0.16f), sw, StrokeCap.Round)
                                }
                                val body = Path().apply {
                                    moveTo(w * 0.24f, h * 0.32f)
                                    lineTo(w * 0.30f, h * 0.86f)
                                    lineTo(w * 0.70f, h * 0.86f)
                                    lineTo(w * 0.76f, h * 0.32f)
                                }
                                drawPath(body, Color.White, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                            Text("Remove", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }

                        // Foreground card
                        Row(
                            modifier = Modifier
                                .offset { IntOffset(animX.roundToInt(), animY.roundToInt()) }
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(p.surfaceSolid)
                                .border(1.dp, p.border, RoundedCornerShape(11.dp))
                                .pointerInput(sug.url, collapsed) {
                                    var totalDx = 0f
                                    var totalDy = 0f
                                    detectDragGestures(
                                        onDragStart = {
                                            isDragging = true
                                            totalDx = 0f
                                            totalDy = 0f
                                            tickFired = false
                                            lockAxis = TwinsSuggestionGestureMath.LockAxis.NONE
                                        },
                                        onDragEnd = {
                                            isDragging = false
                                            when {
                                                lockAxis == TwinsSuggestionGestureMath.LockAxis.HORIZONTAL && offsetX <= -actionThresholdPx -> {
                                                    onDismissSuggestion(sug)
                                                }
                                                lockAxis == TwinsSuggestionGestureMath.LockAxis.HORIZONTAL && offsetX >= actionThresholdPx -> {
                                                    onEnqueueSuggestion(sug)
                                                }
                                                lockAxis == TwinsSuggestionGestureMath.LockAxis.VERTICAL && offsetY <= -collapseThresholdPx -> {
                                                    onCollapsedChange(true)
                                                }
                                            }
                                            offsetX = 0f
                                            offsetY = 0f
                                            lockAxis = TwinsSuggestionGestureMath.LockAxis.NONE
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            offsetX = 0f
                                            offsetY = 0f
                                            lockAxis = TwinsSuggestionGestureMath.LockAxis.NONE
                                        },
                                        onDrag = { change, dragAmount ->
                                            totalDx += dragAmount.x
                                            totalDy += dragAmount.y
                                            if (lockAxis == TwinsSuggestionGestureMath.LockAxis.NONE) {
                                                lockAxis = TwinsSuggestionGestureMath.classifyAxis(totalDx, totalDy, slopPx)
                                            }
                                            when (lockAxis) {
                                                TwinsSuggestionGestureMath.LockAxis.HORIZONTAL -> {
                                                    change.consume()
                                                    offsetY = 0f
                                                    offsetX = (offsetX + dragAmount.x).coerceIn(-actionThresholdPx * 1.45f, actionThresholdPx * 1.45f)
                                                    val past = abs(offsetX) >= actionThresholdPx
                                                    if (past && !tickFired) {
                                                        tickFired = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    } else if (!past) {
                                                        tickFired = false
                                                    }
                                                }
                                                TwinsSuggestionGestureMath.LockAxis.VERTICAL -> {
                                                    offsetX = 0f
                                                    if (totalDy < 0f) {
                                                        change.consume()
                                                        offsetY = (offsetY + dragAmount.y * 0.72f).coerceAtMost(0f)
                                                    }
                                                }
                                                TwinsSuggestionGestureMath.LockAxis.NONE -> Unit
                                            }
                                        }
                                    )
                                }
                                .clickable { onSendSuggestion(sug) }
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YProgressThumbnail(
                                sourceUrl = sug.url,
                                thumbUrl = sug.thumbUrl,
                                cornerRadius = 7.dp,
                                modifier = Modifier.width(46.dp).height(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sug.title,
                                    color = p.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildString {
                                    append(sug.source)
                                    if (sug.durationSec > 0L) append(" · ${formatDurationSec(sug.durationSec)}")
                                    if (alreadyQueued) append(" · Queued")
                                }
                                Text(sub, color = p.textSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TwinsPlusIcon(tint = p.textSecondary, size = 15.dp)
                        }
                    }
                }
            }
        }

        // Slim centered grabber handle (32dp × 3dp) + faint Suggestions text when hidden
        if (collapsed && suggestions.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var sumY = 0f
                        detectVerticalDragGestures(
                            onDragStart = { sumY = 0f },
                            onVerticalDrag = { _, dy ->
                                sumY += dy
                                if (sumY > 24f) onCollapsedChange(false)
                            }
                        )
                    }
                    .clickable { onCollapsedChange(false) }
                    .padding(top = 5.dp, bottom = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(p.textMuted.copy(alpha = 0.5f))
                )
                Text(
                    text = "Suggestions",
                    color = p.textMuted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
