package com.yplay.player.ui.icons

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val haptic = LocalHapticFeedback.current
    var prevTab by remember { mutableIntStateOf(selectedTab.ordinal) }
    LaunchedEffect(selectedTab) {
        if (selectedTab.ordinal != prevTab) {
            prevTab = selectedTab.ordinal
            performIconTick(haptic, heavy = false)
        }
    }

    val p0 = rememberSpringFloat(if (selectedTab == MainNavTab.HOME) 1f else 0f, YSpringFeel.Smooth)
    val p1 = rememberSpringFloat(if (selectedTab == MainNavTab.STREAM) 1f else 0f, YSpringFeel.Smooth)
    val p2 = rememberSpringFloat(if (selectedTab == MainNavTab.SETTINGS) 1f else 0f, YSpringFeel.Smooth)
    val weights = listOf(p0, p1, p2)

    val outerShape = RoundedCornerShape(32.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(64.dp)
            .shadow(elevation = if (palette.isDark) 16.dp else 10.dp, shape = outerShape)
            .clip(outerShape)
            .background(palette.navOuter)
            .border(1.dp, palette.navBorder, outerShape)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainNavTab.entries.forEachIndexed { idx, tab ->
                val isSelected = tab == selectedTab
                val prog = weights[idx]
                val pillShape = RoundedCornerShape(24.dp)
                val pillBg = palette.accentSoft.copy(alpha = palette.accentSoft.alpha * prog)
                val fgColor = if (isSelected) palette.accentText else palette.textSecondary

                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .defaultMinSize(minWidth = YIconDefaults.TouchTarget)
                        .clip(pillShape)
                        .background(pillBg)
                        .semantics { selected = isSelected }
                        .yIconSemantics(if (isSelected) "${tab.label}, selected" else tab.label, prog)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab) }
                        .padding(horizontal = lerp(16f, 20f, prog).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val reduced = rememberReducedMotion()
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = if (reduced) {
                            expandHorizontally(snap()) + fadeIn(snap())
                        } else {
                            expandHorizontally(YSpring.spec(YSpringFeel.Smooth)) + fadeIn(YSpring.spec(YSpringFeel.Smooth))
                        },
                        exit = if (reduced) {
                            shrinkHorizontally(snap()) + fadeOut(snap())
                        } else {
                            shrinkHorizontally(YSpring.spec(YSpringFeel.Smooth)) + fadeOut(YSpring.spec(YSpringFeel.Smooth))
                        }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NavTabCanvasIcon(tab = tab, tint = fgColor, modifier = Modifier.size(20.dp))
                            Box(modifier = Modifier.size(7.dp))
                        }
                    }
                    Text(
                        text = tab.label,
                        color = fgColor,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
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
    Canvas(modifier = modifier) {
        val s = size.minDimension / 24f
        val stroke = Stroke(width = YIconDefaults.StrokeWidthDp * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            MainNavTab.HOME -> {
                val p = Path().apply {
                    moveTo(4f * s, 11f * s)
                    lineTo(12f * s, 4f * s)
                    lineTo(20f * s, 11f * s)
                    lineTo(20f * s, 20f * s)
                    lineTo(4f * s, 20f * s)
                    close()
                }
                drawPath(p, color = tint, style = stroke)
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

/** Brand Y Play mark matching Logo.dc.html & UpdateSheet.dc.html geometry. */
@Composable
fun YPlayBrandMark(
    modifier: Modifier = Modifier,
    accent: Color = LocalYPlayPalette.current.accent,
    triangleColor: Color = Color.White
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 100f
        val stroke = Stroke(width = 15f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val yPath = Path().apply {
            moveTo(22f * s, 20f * s)
            lineTo(50f * s, 54f * s)
            lineTo(78f * s, 20f * s)
            moveTo(50f * s, 54f * s)
            lineTo(50f * s, 84f * s)
        }
        drawPath(yPath, color = accent, style = stroke)

        val tri = Path().apply {
            moveTo(43f * s, 18f * s)
            lineTo(43f * s, 32f * s)
            lineTo(57f * s, 25f * s)
            close()
        }
        drawPath(tri, color = triangleColor)
    }
}
