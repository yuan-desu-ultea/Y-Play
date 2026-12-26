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

    BoxWithConstraints(
        modifier = modifier
            .width(268.dp)
            .height(60.dp)
            .let {
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU || palette.surface.alpha >= 0.99f) it
                else it.shadow(elevation = if (palette.isDark) 14.dp else 10.dp, shape = outerShape)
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
        // Elastic sliding pill indicator behind all 3 tabs
        Box(
            modifier = Modifier
                .width(indW)
                .height(50.dp)
                .graphicsLayer { translationX = indStart.toPx() }
                .clip(CircleShape)
                .background(palette.accentSoft)
                .border(1.dp, palette.accent.copy(alpha = 0.34f), CircleShape)
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(50.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainNavTab.entries.forEachIndexed { idx, tab ->
                val isSelected = tab == selectedTab
                val prog = weights[idx].coerceIn(0f, 1.18f)
                val fgColor = if (isSelected) palette.accentText else palette.textSecondary
                val iconScale = 1f + (prog.coerceIn(0f, 1.15f) * 0.14f)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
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

/** Brand Y Play squircle emblem matching docs/yplay-logo.svg & ic_launcher_foreground.xml. */
@Composable
fun YPlayBrandMark(
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFFFB0B18),
    triangleColor: Color = Color.White,
    showBadgeBackdrop: Boolean = true
) {
    Box(
        modifier = modifier.drawWithCache {
            val w = size.minDimension
            val s = w / 108f
            val corner = CornerRadius(26f * s, 26f * s)
            val backdropBrush = if (showBadgeBackdrop) {
                Brush.radialGradient(
                    colors = listOf(Color(0xFF292B30), Color(0xFF15161A), Color(0xFF070709)),
                    center = Offset(24f * s, 20f * s),
                    radius = 104f * s
                )
            } else null
            val rimStroke = Stroke(width = 1.5f * s)
            val whiteArmStem = Path().apply {
                moveTo(28.6f * s, 28.0f * s)
                lineTo(40.2f * s, 28.0f * s)
                quadraticTo(42.8f * s, 28.0f * s, 44.3f * s, 30.2f * s)
                lineTo(55.4f * s, 45.6f * s)
                quadraticTo(56.8f * s, 44.4f * s, 58.2f * s, 45.2f * s)
                lineTo(62.4f * s, 49.8f * s)
                quadraticTo(63.9f * s, 51.6f * s, 62.6f * s, 53.8f * s)
                lineTo(61.5f * s, 55.8f * s)
                lineTo(61.5f * s, 77.6f * s)
                quadraticTo(61.5f * s, 81.0f * s, 58.0f * s, 81.0f * s)
                lineTo(50.4f * s, 81.0f * s)
                quadraticTo(46.9f * s, 81.0f * s, 46.9f * s, 77.6f * s)
                lineTo(46.9f * s, 56.8f * s)
                lineTo(26.4f * s, 32.2f * s)
                quadraticTo(24.7f * s, 28.0f * s, 28.6f * s, 28.0f * s)
                close()
            }
            val stemBrush = Brush.linearGradient(
                colors = listOf(triangleColor, triangleColor.copy(alpha = 0.90f)),
                start = Offset(28f * s, 28f * s),
                end = Offset(62f * s, 81f * s)
            )
            val redTriTop = Color(
                red = (accent.red * 1.05f).coerceIn(0f, 1f),
                green = (accent.green + 0.16f).coerceIn(0f, 1f),
                blue = (accent.blue + 0.14f).coerceIn(0f, 1f),
                alpha = accent.alpha
            )
            val redTriBot = Color(
                red = (accent.red * 0.82f).coerceIn(0f, 1f),
                green = (accent.green * 0.65f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.75f).coerceIn(0f, 1f),
                alpha = accent.alpha
            )
            val tri = Path().apply {
                moveTo(54.8f * s, 28.0f * s)
                lineTo(79.6f * s, 28.0f * s)
                quadraticTo(83.2f * s, 28.0f * s, 81.4f * s, 31.3f * s)
                lineTo(69.4f * s, 49.1f * s)
                quadraticTo(67.2f * s, 52.0f * s, 64.9f * s, 49.1f * s)
                lineTo(53.0f * s, 31.3f * s)
                quadraticTo(51.2f * s, 28.0f * s, 54.8f * s, 28.0f * s)
                close()
            }
            val triBrush = Brush.verticalGradient(
                colors = listOf(redTriTop, accent, redTriBot),
                startY = 28f * s,
                endY = 51f * s
            )
            onDrawBehind {
                if (backdropBrush != null) {
                    drawRoundRect(brush = backdropBrush, cornerRadius = corner)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f),
                        cornerRadius = corner,
                        style = rimStroke
                    )
                }
                drawPath(whiteArmStem, brush = stemBrush)
                drawPath(tri, brush = triBrush)
            }
        }
    )
}
