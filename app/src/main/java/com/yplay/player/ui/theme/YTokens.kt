package com.yplay.player.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design token source of truth for Y Play Android:
 * spacing (4/8/12/16/24dp), radius (12/16/28dp), icon (20/24dp), typography (12/14/16/22sp),
 * and proportional 360dp reference-canvas root density scaling.
 */
object YTokens {
    val Space4: Dp = 4.dp
    val Space8: Dp = 8.dp
    val Space12: Dp = 12.dp
    val Space16: Dp = 16.dp
    val Space24: Dp = 24.dp

    val RadiusChip: Dp = 12.dp
    val RadiusInner: Dp = 16.dp
    val RadiusOuter: Dp = 28.dp

    val IconSm: Dp = 20.dp
    val IconMd: Dp = 24.dp
    val TouchTargetMin: Dp = 48.dp

    val TextCaption = 12.sp
    val TextBody = 14.sp
    val TextTitle = 16.sp
    val TextDisplay = 22.sp

    val TabletMaxWidth: Dp = 480.dp
    const val ReferenceCanvasWidthDp: Float = 360f

    fun presetMultiplier(preset: String): Float = when (preset.trim().lowercase()) {
        "v_small", "vsmall", "xs" -> 0.84f
        "small", "s" -> 0.92f
        "large", "l" -> 1.10f
        else -> 1.00f
    }

    fun presetDisplayLabel(preset: String): String = when (preset.trim().lowercase()) {
        "v_small", "vsmall", "xs" -> "V Small"
        "small", "s" -> "Small"
        "large", "l" -> "Large"
        else -> "Default"
    }
}

/**
 * Scales the Compose density once at the root against a 360dp reference canvas
 * (using the shorter side in landscape) combined with user display-size preset
 * (v_small, small, default, large) and clamped system font scale.
 */
@Composable
fun FixedScale(
    uiScalePreset: String = "default",
    content: @Composable () -> Unit
) {
    val d = LocalDensity.current
    val containerPx = LocalWindowInfo.current.containerSize
    val shortSideDp = if (containerPx.width > 0 && containerPx.height > 0 && d.density > 0f) {
        (minOf(containerPx.width, containerPx.height) / d.density).coerceAtLeast(240f)
    } else {
        YTokens.ReferenceCanvasWidthDp
    }
    val baseScale = (shortSideDp / YTokens.ReferenceCanvasWidthDp).coerceIn(0.86f, 1.28f)
    val userMult = YTokens.presetMultiplier(uiScalePreset)
    val k = (baseScale * userMult).coerceIn(0.76f, 1.38f)
    val maxFontScale = if (uiScalePreset.equals("large", ignoreCase = true)) 1.10f else 1.12f
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = d.density * k,
            fontScale = d.fontScale.coerceIn(0.9f, maxFontScale)
        )
    ) {
        content()
    }
}
