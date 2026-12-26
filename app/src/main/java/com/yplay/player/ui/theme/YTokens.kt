package com.yplay.player.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
    val Space11: Dp = 11.dp
    val Space12: Dp = 12.dp
    val Space14: Dp = 14.dp
    val Space16: Dp = 16.dp
    val Space24: Dp = 24.dp

    val RadiusIconBadge: Dp = 11.dp
    val RadiusChip: Dp = 12.dp
    val RadiusInner: Dp = 16.dp
    val RadiusCardSm: Dp = 18.dp
    val RadiusCard: Dp = 22.dp
    val RadiusCardLg: Dp = 26.dp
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
 * using the REAL full-display short side (never the temporary PiP window bounds),
 * combined with user display-size preset (v_small, small, default, large) and clamped font scale.
 */
@Composable
fun FixedScale(
    uiScalePreset: String = "default",
    isPipMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val d = LocalDensity.current
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val lastStableShortSideDp = remember { mutableFloatStateOf(YTokens.ReferenceCanvasWidthDp) }

    val displayShortSidePx = remember(context, config.orientation, config.densityDpi, config.smallestScreenWidthDp, isPipMode) {
        readFullDisplayShortSidePx(context)
    }
    val resolvedShortSideDp = resolveStableShortSideDp(
        displayShortSidePx = displayShortSidePx,
        density = d.density,
        configSmallestScreenWidthDp = config.smallestScreenWidthDp,
        lastStableShortSideDp = lastStableShortSideDp.floatValue,
        isPipMode = isPipMode
    )
    if (!isPipMode && resolvedShortSideDp > 0f) {
        lastStableShortSideDp.floatValue = resolvedShortSideDp
    }

    val baseScale = (resolvedShortSideDp / YTokens.ReferenceCanvasWidthDp).coerceIn(0.86f, 1.28f)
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

internal fun resolveStableShortSideDp(
    displayShortSidePx: Int,
    density: Float,
    configSmallestScreenWidthDp: Int,
    lastStableShortSideDp: Float,
    isPipMode: Boolean
): Float {
    if (isPipMode && lastStableShortSideDp > 0f) return lastStableShortSideDp
    val fromDisplay = if (displayShortSidePx > 0 && density > 0f) {
        displayShortSidePx / density
    } else {
        0f
    }
    val fromConfig = configSmallestScreenWidthDp.toFloat()
    val best = when {
        fromDisplay >= 280f -> fromDisplay
        fromConfig >= 280f -> fromConfig
        lastStableShortSideDp >= 280f -> lastStableShortSideDp
        else -> YTokens.ReferenceCanvasWidthDp
    }
    return best.coerceAtLeast(280f)
}

private fun readFullDisplayShortSidePx(context: Context): Int {
    val wm = context.findWindowManager() ?: return 0
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            minOf(bounds.width(), bounds.height())
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            minOf(dm.widthPixels, dm.heightPixels)
        }
    }.getOrDefault(0)
}

private tailrec fun Context.findWindowManager(): WindowManager? = when (this) {
    is ContextWrapper -> {
        (getSystemService(Context.WINDOW_SERVICE) as? WindowManager) ?: baseContext.findWindowManager()
    }
    else -> getSystemService(Context.WINDOW_SERVICE) as? WindowManager
}
