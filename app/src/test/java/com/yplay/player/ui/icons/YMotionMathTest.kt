package com.yplay.player.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class YMotionMathTest {

    @Test
    fun `elastic and playful springs overshoot expressively and settle cleanly`() {
        listOf(YSpringFeel.Elastic, YSpringFeel.Playful).forEach { feel ->
            val solver = YSpringSolver(value = 0f, target = 1f, feel = feel)
            var peak = 0f
            repeat(180) {
                val v = solver.step(0.016f)
                if (v > peak) peak = v
            }
            assertTrue("${feel.name} should overshoot slightly (>1.02), got $peak", peak > 1.02f)
            assertTrue("${feel.name} should settle cleanly at 1.0, got ${solver.value}", abs(solver.value - 1f) < 0.01f)
            assertTrue("${feel.name} velocity should settle", solver.isSettled)
        }
    }

    @Test
    fun `rapid 20-tap interruptions remain finite and converge`() {
        val solver = YSpringSolver(value = 0f, target = 0f, feel = YSpringFeel.Playful)
        for (i in 0 until 20) {
            solver.setTarget(if (i % 2 == 0) 1f else 0f)
            repeat(3) { solver.step(0.016f) }
            assertTrue(solver.value.isFinite())
            assertTrue(solver.velocity.isFinite())
        }
        solver.setTarget(1f)
        repeat(180) { solver.step(0.016f) }
        assertTrue(abs(solver.value - 1f) < 0.01f)
    }

    @Test
    fun `stretch pill leading edge pulls ahead of trailing edge`() {
        val pill = YStretchPillState(initialIndex = 0f)
        pill.setTargetIndex(2f)
        repeat(6) { pill.step(0.016f) }
        assertTrue("Expected elastic stretch > 0.05, got ${pill.stretchAmount}", pill.stretchAmount > 0.05f)

        repeat(220) { pill.step(0.016f) }
        assertTrue(pill.isSettled)
        assertTrue(abs(pill.startEdge - 2f) < 0.01f)
        assertTrue(abs(pill.endEdge - 2f) < 0.01f)
    }

    @Test
    fun `reduced motion snaps stretch pill immediately`() {
        val pill = YStretchPillState(initialIndex = 0f)
        pill.setTargetIndex(2f, immediateSnap = true)
        assertEquals(2f, pill.startEdge, 0.0001f)
        assertEquals(2f, pill.endEdge, 0.0001f)
        assertEquals(0f, pill.stretchAmount, 0.0001f)
    }

    @Test
    fun `switch squash clamps cleanly during fast travel and relaxes at rest`() {
        val fast = YSwitchSquashMath.compute(progress = 0.5f, velocity = 10f)
        assertTrue(fast.scaleX in 1.1f..1.20f)
        assertTrue(fast.scaleY in 0.85f..0.95f)

        val rest = YSwitchSquashMath.compute(progress = 1.0f, velocity = 0f)
        assertEquals(1.0f, rest.scaleX, 0.0001f)
        assertEquals(1.0f, rest.scaleY, 0.0001f)
    }
}
