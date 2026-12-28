package com.yplay.player.ui.icons

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.yplay.player.ui.theme.LocalYPlayPalette

/**
 * 16. Search <-> Close: Ring shrinks to zero while handle stretches into one stroke of the X
 * and the second diagonal grows symmetrically from the center.
 */
@Composable
fun SearchCloseIcon(
    isCloseMode: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    onClick: (() -> Unit)? = null
) {
    val x = rememberSpringFloat(if (isCloseMode) 1f else 0f, YSpringFeel.Smooth)
    val label = if (isCloseMode) "Close search" else "Search"
    val mod = modifier
        .defaultMinSize(minWidth = YIconDefaults.TouchTarget, minHeight = YIconDefaults.TouchTarget)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .yIconSemantics(label, x)

    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(YIconDefaults.GridSize)) {
            val s = size.minDimension / 24f
            val strokeW = YIconDefaults.StrokeWidthDp * s

            // Shrinking search circle
            val ringProgress = (1f - x * 1.15f).coerceIn(0f, 1f)
            if (ringProgress > 0.03f) {
                val cx = lerp(10.8f, 12f, x) * s
                val cy = lerp(10.8f, 12f, x) * s
                drawCircle(
                    color = tint.copy(alpha = ringProgress),
                    radius = 6.2f * s * ringProgress,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokeW)
                )
            }

            // Diagonal 1: Handle (15.4,15.4 -> 19.8,19.8) stretches into X stroke (6.2,6.2 -> 17.8,17.8)
            val d1StartX = lerp(15.4f, 6.2f, x) * s
            val d1StartY = lerp(15.4f, 6.2f, x) * s
            val d1EndX = lerp(19.8f, 17.8f, x) * s
            val d1EndY = lerp(19.8f, 17.8f, x) * s
            drawLine(
                color = tint,
                start = Offset(d1StartX, d1StartY),
                end = Offset(d1EndX, d1EndY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )

            // Diagonal 2 grows outward from center (12, 12)
            if (x > 0.03f) {
                val half = 5.8f * x * s
                val cx = 12f * s
                val cy = 12f * s
                drawLine(
                    color = tint.copy(alpha = x.coerceIn(0f, 1f)),
                    start = Offset(cx + half, cy - half),
                    end = Offset(cx - half, cy + half),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

enum class MainNavTab(val label: String) {
    HOME("Home"),
    STREAM("Stream"),
    SETTINGS("Settings")
}

/**
 * 17. Floating Nav Pill matching Settings.dc.html / Main.dc.html:
 * Only the active item renders its icon alongside label (`p0, p1, p2` width springs),
 * while inactive items shrink to compact text-only pills inside a fixed outer height container
 * so layout never jumps page content.
 */
@Composable
fun NavPillBar(
    selectedTab: MainNavTab,
    onSelect: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalYPlayPalette.current
    val haptics = rememberYHaptics()
    val motionMode = LocalYPlayMotionMode.current
    val reduced = rememberReducedMotion()
    var prevTab by remember { mutableIntStateOf(selectedTab.ordinal) }
    LaunchedEffect(selectedTab) {
        if (selectedTab.ordinal != prevTab) {
            prevTab = selectedTab.ordinal
            haptics.tick()
        }
    }

    val p0 = rememberSpringFloat(if (selectedTab == MainNavTab.HOME) 1f else 0f, YSpringFeel.Playful)
    val p1 = rememberSpringFloat(if (selectedTab == MainNavTab.STREAM) 1f else 0f, YSpringFeel.Playful)
    val p2 = rememberSpringFloat(if (selectedTab == MainNavTab.SETTINGS) 1f else 0f, YSpringFeel.Playful)
    val weights = listOf(p0, p1, p2)

    val outerShape = RoundedCornerShape(30.dp)
    val leadOffset = rememberSpringFloat(selectedTab.ordinal.toFloat(), YSpringFeel.Elastic)
    val trailOffset = rememberSpringFloat(selectedTab.ordinal.toFloat(), YSpringFeel.Smooth)
    val leftSlot = minOf(leadOffset, trailOffset).coerceIn(0f, 2f)
    val rightSlot = maxOf(leadOffset, trailOffset).coerceIn(0f, 2f)

    val isMono = palette.accent == Color.White
    val isLite = palette.surface.alpha >= 0.99f
    BoxWithConstraints(
        modifier = modifier
            .width(276.dp)
            .height(62.dp)
            .let {
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU || isLite) it
                else it.shadow(
                    elevation = if (palette.isDark) 18.dp else 12.dp,
                    shape = outerShape,
                    ambientColor = if (isMono) Color.Black else palette.accent.copy(alpha = 0.28f),
                    spotColor = if (isMono) Color.Black else palette.accent.copy(alpha = 0.42f)
                )
            }
            .clip(outerShape)
            .background(palette.navOuter)
            .border(1.dp, palette.navBorder, outerShape)
            .padding(5.dp)
    ) {
        val innerW = maxWidth
        val slotW = innerW / 3f
        val indStart = slotW * leftSlot
        val indW = slotW * ((rightSlot - leftSlot) + 1f)
        // Elastic sliding pill indicator: subtle crimson glow on Dark/Light, inverted white on Mono OLED
        val indFill = if (isMono) Color.White else palette.accentSoft
        val indBorder = if (isMono) Color.White else palette.accent.copy(alpha = 0.40f)
        Box(
            modifier = Modifier
                .width(indW)
                .height(52.dp)
                .graphicsLayer { translationX = indStart.toPx() }
                .let {
                    if (isMono || isLite || Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU) it
                    else it.shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = palette.accent.copy(alpha = 0.40f),
                        spotColor = palette.accent.copy(alpha = 0.45f)
                    )
                }
                .clip(CircleShape)
                .background(indFill)
                .border(1.dp, indBorder, CircleShape)
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainNavTab.entries.forEachIndexed { idx, tab ->
                val isSelected = tab == selectedTab
                val prog = weights[idx].coerceIn(0f, 1.18f)
                val fgColor = when {
                    isSelected && isMono -> Color.Black
                    isSelected -> palette.accentText
                    else -> palette.textSecondary
                }
                val iconScale = 1f + (prog.coerceIn(0f, 1.15f) * 0.14f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(CircleShape)
                        .semantics { selected = isSelected }
                        .yIconSemantics(if (isSelected) "${tab.label}, selected" else tab.label, prog.coerceIn(0f, 1f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NavTabCanvasIcon(
                        tab = tab,
                        tint = fgColor,
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                                translationY = -1.5f * prog.coerceIn(0f, 1f)
                            }
                    )
                    Text(
                        text = tab.label,
                        color = fgColor,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTabCanvasIcon(
    tab: MainNavTab,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val homePath = remember { Path() }
    Canvas(modifier = modifier) {
        val s = size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            MainNavTab.HOME -> {
                homePath.rewind()
                homePath.moveTo(4f * s, 11f * s)
                homePath.lineTo(12f * s, 4f * s)
                homePath.lineTo(20f * s, 11f * s)
                homePath.lineTo(20f * s, 20f * s)
                homePath.lineTo(4f * s, 20f * s)
                homePath.close()
                drawPath(homePath, color = tint, style = stroke)
            }
            MainNavTab.STREAM -> {
                val c = Offset(12f * s, 12f * s)
                drawCircle(color = tint, radius = 2.0f * s, center = c)
                drawArc(tint, -45f, 90f, false, Offset(c.x - 5.2f * s, c.y - 5.2f * s), Size(10.4f * s, 10.4f * s), style = stroke)
                drawArc(tint, 135f, 90f, false, Offset(c.x - 5.2f * s, c.y - 5.2f * s), Size(10.4f * s, 10.4f * s), style = stroke)
                drawArc(tint, -45f, 90f, false, Offset(c.x - 8.8f * s, c.y - 8.8f * s), Size(17.6f * s, 17.6f * s), style = stroke)
                drawArc(tint, 135f, 90f, false, Offset(c.x - 8.8f * s, c.y - 8.8f * s), Size(17.6f * s, 17.6f * s), style = stroke)
            }
            MainNavTab.SETTINGS -> {
                drawLine(tint, Offset(4f * s, 8f * s), Offset(13f * s, 8f * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(17f * s, 8f * s), Offset(20f * s, 8f * s), stroke.width, StrokeCap.Round)
                drawCircle(tint, 2f * s, Offset(15f * s, 8f * s), style = stroke)
                drawLine(tint, Offset(4f * s, 16f * s), Offset(7f * s, 16f * s), stroke.width, StrokeCap.Round)
                drawLine(tint, Offset(11f * s, 16f * s), Offset(20f * s, 16f * s), stroke.width, StrokeCap.Round)
                drawCircle(tint, 2f * s, Offset(9f * s, 16f * s), style = stroke)
            }
        }
    }
}

/** Brand AUNIX squircle emblem: satin crimson tile + exact 45-deg parallel chevron A x X monogram. */
@Composable
fun YPlayBrandMark(
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFE50924),
    triangleColor: Color = Color.White,
    showBadgeBackdrop: Boolean = true
) {
    Box(
        modifier = modifier.drawWithCache {
            val w = size.minDimension
            val s = w / 108f
            val corner = CornerRadius(29f * s, 29f * s)
            val darkStop = Color(
                red = (accent.red * 0.48f).coerceIn(0f, 1f),
                green = (accent.green * 0.25f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.30f).coerceIn(0f, 1f),
                alpha = 1f
            )
            val backdropBrush = if (showBadgeBackdrop) {
                Brush.linearGradient(
                    colors = listOf(Color(0xFFE02436), accent, darkStop),
                    start = Offset(0f, 0f),
                    end = Offset(w, w)
                )
            } else null
            val sheenBrush = if (showBadgeBackdrop) {
                Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    startY = 0f,
                    endY = w * 0.52f
                )
            } else null
            val rimStroke = Stroke(width = 1.5f * s)

            // Exact 4-polygon dot-free A x X monogram matching ic_launcher_foreground.xml
            val topSpear = Path().apply {
                moveTo(54.00f * s, 27.36f * s)
                lineTo(63.66f * s, 46.91f * s)
                lineTo(54.00f * s, 56.57f * s)
                lineTo(44.34f * s, 46.91f * s)
                close()
            }
            val leftLeg = Path().apply {
                moveTo(42.12f * s, 51.39f * s)
                lineTo(50.65f * s, 59.92f * s)
                lineTo(29.93f * s, 80.64f * s)
                lineTo(27.66f * s, 80.64f * s)
                close()
            }
            val rightLeg = Path().apply {
                moveTo(65.88f * s, 51.39f * s)
                lineTo(80.34f * s, 80.64f * s)
                lineTo(78.07f * s, 80.64f * s)
                lineTo(57.35f * s, 59.92f * s)
                close()
            }
            val bottomChevron = Path().apply {
                moveTo(54.00f * s, 63.27f * s)
                lineTo(71.37f * s, 80.64f * s)
                lineTo(67.32f * s, 80.64f * s)
                lineTo(54.00f * s, 67.32f * s)
                lineTo(40.68f * s, 80.64f * s)
                lineTo(36.63f * s, 80.64f * s)
                close()
            }
            onDrawBehind {
                if (backdropBrush != null) {
                    drawRoundRect(brush = backdropBrush, cornerRadius = corner)
                    if (sheenBrush != null) {
                        drawRoundRect(brush = sheenBrush, size = Size(w, w * 0.52f), cornerRadius = corner)
                    }
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.24f),
                        cornerRadius = corner,
                        style = rimStroke
                    )
                }
                drawPath(topSpear, color = triangleColor)
                drawPath(leftLeg, color = triangleColor)
                drawPath(rightLeg, color = triangleColor)
                drawPath(bottomChevron, color = triangleColor)
            }
        }
    )
}
