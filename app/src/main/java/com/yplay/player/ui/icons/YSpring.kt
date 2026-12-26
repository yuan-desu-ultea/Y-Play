package com.yplay.player.ui.icons

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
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
    Bouncy(stiffness = 180f, damping = 9f, dampingRatio = 0.34f),

    /** Elastic nav-pill indicator stretch/settle & bouncing switches. */
    Elastic(stiffness = 320f, damping = 20.0f, dampingRatio = 0.56f),

    /** Expressive chips, cards, chat bubbles, pin banner, and morph icons. */
    Playful(stiffness = 240f, damping = 16.1f, dampingRatio = 0.52f)
}

/**
 * Shared spring specs and pure deterministic stepper implementing:
 * acceleration = -k * (x - target) - c * velocity (mass = 1), clamped dt <= 33ms.
 */
object YSpring {
    const val MAX_DT_SEC = 0.033f
    const val SETTLE_VALUE_EPSILON = 0.0005f
    const val SETTLE_VEL_EPSILON = 0.0005f

    fun resolveFeel(requested: YSpringFeel, motionMode: String = "smooth"): YSpringFeel {
        return when {
            motionMode.equals("snappy", ignoreCase = true) && requested == YSpringFeel.Smooth -> YSpringFeel.Snappy
            else -> requested
        }
    }

    fun <T> spec(
        feel: YSpringFeel = YSpringFeel.Smooth,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = feel.dampingRatio,
        stiffness = feel.stiffness,
        visibilityThreshold = visibilityThreshold
    )

    fun <T> adaptiveSpec(
        feel: YSpringFeel = YSpringFeel.Smooth,
        motionMode: String = "smooth",
        reduced: Boolean = false,
        visibilityThreshold: T? = null
    ): FiniteAnimationSpec<T> {
        if (reduced || motionMode.equals("off", ignoreCase = true)) return snap()
        return spec(resolveFeel(feel, motionMode), visibilityThreshold)
    }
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

/**
 * Pure-Kotlin dual-spring solver for the elastic sliding Nav Pill indicator.
 * Moving forward drives the leading (end) edge with [YSpringFeel.Elastic] and
 * the trailing (start) edge with [YSpringFeel.Smooth], creating a natural liquid stretch.
 */
class YStretchPillState(initialIndex: Float = 0f) {
    val startSolver = YSpringSolver(value = initialIndex, target = initialIndex, feel = YSpringFeel.Smooth)
    val endSolver = YSpringSolver(value = initialIndex, target = initialIndex, feel = YSpringFeel.Elastic)
    private var lastTarget = initialIndex

    val startEdge: Float get() = minOf(startSolver.value, endSolver.value)
    val endEdge: Float get() = maxOf(startSolver.value, endSolver.value)
    val stretchAmount: Float get() = (endEdge - startEdge).coerceAtLeast(0f)
    val isSettled: Boolean get() = startSolver.isSettled && endSolver.isSettled

    fun setTargetIndex(index: Float, immediateSnap: Boolean = false) {
        lastTarget = index
        startSolver.setTarget(index, immediateSnap)
        endSolver.setTarget(index, immediateSnap)
    }

    fun step(dtSeconds: Float, immediateSnap: Boolean = false): Pair<Float, Float> {
        if (immediateSnap) {
            startSolver.setTarget(lastTarget, true)
            endSolver.setTarget(lastTarget, true)
            return startEdge to endEdge
        }
        val movingRight = lastTarget >= startSolver.value
        val lead = if (movingRight) endSolver else startSolver
        val trail = if (movingRight) startSolver else endSolver
        // Give leading edge 1.15x step responsiveness so stretch appears immediately
        lead.step(dtSeconds * 1.15f)
        trail.step(dtSeconds * 0.85f)
        return startEdge to endEdge
    }
}

/**
 * Pure-Kotlin squash-and-stretch geometry helper for bouncy toggle switches (`40x24dp`).
 * Returns normalized thumb position (`0f..1f`) plus clamped GPU `scaleX` / `scaleY`.
 */
object YSwitchSquashMath {
    data class ThumbTransform(val progress: Float, val scaleX: Float, val scaleY: Float)

    fun compute(progress: Float, velocity: Float): ThumbTransform {
        val clamped = progress.coerceIn(-0.08f, 1.08f)
        val speedFactor = (abs(velocity) * 0.045f).coerceIn(0f, 0.20f)
        return ThumbTransform(
            progress = clamped,
            scaleX = 1.0f + speedFactor,
            scaleY = 1.0f - speedFactor * 0.6f
        )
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
val LocalYPlayMotionMode = compositionLocalOf { "smooth" }
val LocalYPlayHapticsEnabled = compositionLocalOf { true }
val LocalYPlayAmbientEffectsActive = compositionLocalOf { true }
val LocalFreezeGlassBlur = compositionLocalOf { false }

fun readSystemAnimatorScale(context: Context): Float {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
}

/**
 * Reads the cached root reduced-motion composition local without querying Settings.Global on every recompose.
 * Hosts should provide [LocalForceReducedMotion] once using [readSystemAnimatorScale].
 */
@Composable
@ReadOnlyComposable
fun rememberReducedMotion(forceReduced: Boolean = false): Boolean {
    return forceReduced ||
        LocalForceReducedMotion.current ||
        LocalYPlayMotionMode.current.equals("off", ignoreCase = true)
}

@Composable
@ReadOnlyComposable
fun rememberAmbientMotionActive(): Boolean {
    return !rememberReducedMotion() && LocalYPlayAmbientEffectsActive.current
}

@Composable
fun rememberSpringFloat(
    targetValue: Float,
    feel: YSpringFeel = YSpringFeel.Smooth,
    visibilityThreshold: Float = 0.001f,
    forceImmediate: Boolean = false
): Float {
    val snapNow = rememberReducedMotion(forceImmediate)
    val motionMode = LocalYPlayMotionMode.current
    val resolvedFeel = YSpring.resolveFeel(feel, motionMode)
    val animated by animateFloatAsState(
        targetValue = targetValue,
        animationSpec = if (snapNow) snap() else YSpring.spec(resolvedFeel, visibilityThreshold),
        label = "ySpring_${resolvedFeel.name}"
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

@Immutable
class YHaptics(
    private val view: View,
    val enabled: Boolean
) {
    fun tick() {
        if (!enabled) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }

    fun click() {
        if (!enabled) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
    }

    fun hold() {
        if (!enabled) return
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    }

    fun confirm() {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        runCatching { view.performHapticFeedback(code) }
    }

    fun reject() {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        runCatching { view.performHapticFeedback(code) }
    }
}

@Composable
fun rememberYHaptics(): YHaptics {
    val view = LocalView.current
    val enabled = LocalYPlayHapticsEnabled.current
    return remember(view, enabled) { YHaptics(view, enabled) }
}
