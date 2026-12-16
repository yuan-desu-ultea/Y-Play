package com.yplay.player.ui.icons

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import com.yplay.player.data.YPlaySettings
import com.yplay.player.ui.theme.YTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class YSpringTest {

    @Test
    fun displaySizePresetsNormalizeAndScaleDeterministically() {
        assertEquals("v_small", YPlaySettings.normalizeUiScalePreset("v_small"))
        assertEquals("v_small", YPlaySettings.normalizeUiScalePreset("xs"))
        assertEquals("small", YPlaySettings.normalizeUiScalePreset("SMALL"))
        assertEquals("large", YPlaySettings.normalizeUiScalePreset("l"))
        assertEquals("default", YPlaySettings.normalizeUiScalePreset("unknown_value"))

        assertEquals(0.84f, YTokens.presetMultiplier("v_small"), 0.0001f)
        assertEquals(0.92f, YTokens.presetMultiplier("small"), 0.0001f)
        assertEquals(1.00f, YTokens.presetMultiplier("default"), 0.0001f)
        assertEquals(1.10f, YTokens.presetMultiplier("large"), 0.0001f)

        assertEquals("V Small", YTokens.presetDisplayLabel("v_small"))
        assertEquals("Small", YTokens.presetDisplayLabel("small"))
        assertEquals("Default", YTokens.presetDisplayLabel("default"))
        assertEquals("Large", YTokens.presetDisplayLabel("large"))
    }

    @Test
    fun snapsImmediatelyWhenReducedMotionOrScaleZero() {
        for (feel in YSpringFeel.entries) {
            val solver = YSpringSolver(value = 0f, feel = feel)
            solver.setTarget(1f, immediateSnap = true)
            assertEquals(1f, solver.value, 0.0001f)
            assertEquals(0f, solver.velocity, 0.0001f)
            assertTrue(solver.isSettled)
        }
    }

    @Test
    fun frameStepClampsAt33msWithoutUnstableExplosionAndSettlesIdle() {
        for (feel in YSpringFeel.entries) {
            val solver = YSpringSolver(value = 0f, target = 1f, feel = feel)
            // Feed huge 500ms frame spikes; clamped to 33ms so spring remains bounded and converges
            repeat(180) {
                solver.step(dtSeconds = 0.5f, immediateSnap = false)
                assertTrue("Overshoot remained bounded for $feel: ${solver.value}", solver.value in -0.5f..1.6f)
            }
            assertTrue("Expected spring $feel to settle cleanly (val=${solver.value}, vel=${solver.velocity})", solver.isSettled)
            assertEquals(1f, solver.value, 0.001f)
            assertEquals(0f, solver.velocity, 0.001f)
        }
    }

    @Test
    fun rapidTwentyTapReversalsNeverJumpAndLandOnFinalTarget() {
        val solver = YSpringSolver(value = 0f, feel = YSpringFeel.Snappy)
        var target = 0f
        repeat(20) {
            target = if (target == 0f) 1f else 0f
            solver.setTarget(target)
            // Advance 2 frames mid-flight before reversing again (simulates spam-tapping at ~60fps)
            var prev = solver.value
            repeat(2) {
                val next = solver.step(0.016f)
                assertTrue("Value jumped discontinuously: prev=$prev next=$next", abs(next - prev) < 0.35f)
                prev = next
            }
        }
        // Let settle after the 20th tap
        repeat(180) { solver.step(0.016f) }
        assertTrue(solver.isSettled)
        assertEquals(target, solver.value, 0.001f)
    }

    @Test
    fun resolveFeelAndAdaptiveSpecHonorMotionMode() {
        assertEquals(YSpringFeel.Snappy, YSpring.resolveFeel(YSpringFeel.Smooth, "snappy"))
        assertEquals(YSpringFeel.Smooth, YSpring.resolveFeel(YSpringFeel.Smooth, "smooth"))
        assertEquals(YSpringFeel.Bouncy, YSpring.resolveFeel(YSpringFeel.Bouncy, "snappy"))

        assertTrue(YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, motionMode = "off") is SnapSpec)
        assertTrue(YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, motionMode = "smooth", reduced = true) is SnapSpec)
        assertTrue(YSpring.adaptiveSpec<Float>(YSpringFeel.Smooth, motionMode = "snappy", reduced = false) is SpringSpec)
    }
}
