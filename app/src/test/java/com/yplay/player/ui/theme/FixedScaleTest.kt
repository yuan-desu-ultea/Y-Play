package com.yplay.player.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class FixedScaleTest {

    @Test
    fun pipMode_retainsLastNormalShortSideDp() {
        val result = resolveStableShortSideDp(
            displayShortSidePx = 480,
            density = 2.75f,
            configSmallestScreenWidthDp = 175,
            lastStableShortSideDp = 392.7f,
            isPipMode = true
        )
        assertEquals(392.7f, result, 0.01f)
    }

    @Test
    fun exitingPip_ignoresStaleSmallConfigAndUsesFullDisplayWidth() {
        val result = resolveStableShortSideDp(
            displayShortSidePx = 1080,
            density = 2.75f,
            configSmallestScreenWidthDp = 180,
            lastStableShortSideDp = 392.7f,
            isPipMode = false
        )
        assertEquals(1080f / 2.75f, result, 0.01f)
    }

    @Test
    fun missingDisplayMetrics_fallsBackToLastStableWidthInsteadOfShrinking() {
        val result = resolveStableShortSideDp(
            displayShortSidePx = 0,
            density = 2.75f,
            configSmallestScreenWidthDp = 180,
            lastStableShortSideDp = 411f,
            isPipMode = false
        )
        assertEquals(411f, result, 0.01f)
    }
}
