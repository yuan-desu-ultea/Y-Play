package com.yplay.player.ui.icons

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

enum class YSpringFeel(
    val stiffness: Float,
    val damping: Float,
    val dampingRatio: Float
) {
    /** Player HUD and gesture feedback. */
    Snappy(stiffness = 260f, damping = 24f, dampingRatio = 0.74f),

    /** Nav, cards, and sheets. */
    Smooth(stiffness = 170f, damping = 18f, dampingRatio = 0.69f),

    /** Success moments only (Found, Done). */
    Bouncy(stiffness = 180f, damping = 9f, dampingRatio = 0.34f)
}

/**
 * Shared spring specs and pure deterministic stepper implementing:
 * acceleration = -k * (x - target) - c * velocity (mass = 1), clamped dt <= 33ms.
 */
object YSpring {
    const val MAX_DT_SEC = 0.033f
    const val SETTLE_VALUE_EPSILON = 0.0005f
    const val SETTLE_VEL_EPSILON = 0.0005f

    fun <T> spec(
        feel: YSpringFeel = YSpringFeel.Smooth,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = feel.dampingRatio,
        stiffness = feel.stiffness,
        visibilityThreshold = visibilityThreshold
    )
}

/**
 * Pure Kotlin frame stepper matching Y Play's shared spring equation so icon transitions
 * can be verified directly on JVM under rapid 20-tap interruptions, clamped 33ms frames,
 * settled stop rules, and animation scale 0 instant snapping.
 */
class YSpringSolver(
    var value: Float = 0f,
    var velocity: Float = 0f,
    var target: Float = value,
    val feel: YSpringFeel = YSpringFeel.Smooth
) {
    val isSettled: Boolean
        get() = abs(target - value) <= YSpring.SETTLE_VALUE_EPSILON &&
            abs(velocity) <= YSpring.SETTLE_VEL_EPSILON

    fun setTarget(newTarget: Float, immediateSnap: Boolean = false) {
        target = newTarget
        if (immediateSnap) {
            value = newTarget
            velocity = 0f
        }
    }

    fun step(dtSeconds: Float, immediateSnap: Boolean = false): Float {
        if (immediateSnap) {
            value = target
            velocity = 0f
            return value
        }
        if (isSettled) {
            value = target
            velocity = 0f
            return value
        }
        val dt = dtSeconds.coerceIn(0f, YSpring.MAX_DT_SEC)
        val acc = -feel.stiffness * (value - target) - feel.damping * velocity
        velocity += acc * dt
        value += velocity * dt
        if (isSettled) {
            value = target
            velocity = 0f
        }
        return value
    }
}

object YIconDefaults {
    val GridSize = 24.dp
    val TouchTarget = 48.dp
    const val StrokeWidthDp = 1.8f
}

val YMorphProgressKey = SemanticsPropertyKey<Float>("YMorphProgress")
var SemanticsPropertyReceiver.yMorphProgress by YMorphProgressKey

val LocalForceReducedMotion = compositionLocalOf { false }

fun readSystemAnimatorScale(context: Context): Float {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
}

@Composable
@ReadOnlyComposable
fun rememberReducedMotion(forceReduced: Boolean = false): Boolean {
    if (forceReduced || LocalForceReducedMotion.current) return true
    if (LocalInspectionMode.current) return false
    val ctx = LocalContext.current
    return readSystemAnimatorScale(ctx) <= 0f
}

@Composable
fun rememberSpringFloat(
    targetValue: Float,
    feel: YSpringFeel = YSpringFeel.Smooth,
    visibilityThreshold: Float = 0.001f,
    forceImmediate: Boolean = false
): Float {
    val snapNow = rememberReducedMotion(forceImmediate)
    val animated by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = if (snapNow) snap() else YSpring.spec(feel, visibilityThreshold),
        label = "ySpring_${feel.name}"
    )
    return if (snapNow) targetValue else animated
}

fun Modifier.yIconSemantics(label: String, progress: Float? = null): Modifier = semantics {
    contentDescription = label
    if (progress != null) yMorphProgress = progress
}

internal fun performIconTick(haptic: androidx.compose.ui.hapticfeedback.HapticFeedback, heavy: Boolean = false) {
    val type = if (heavy) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
    runCatching { haptic.performHapticFeedback(type) }
}
