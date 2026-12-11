package com.yplay.player.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class AspectScaleTest {

    @Test
    fun containFitMatchesPortraitAndLandscapeContainersWithoutDistortion() {
        // 16:9 video inside tall portrait container (9:16) -> vertical scale shrinks to fit width
        val (sx1, sy1) = computeAspectScale(1080, 1920, 1920, 1080, "contain")
        assertEquals(1f, sx1, 0.001f)
        assertEquals((9f / 16f) / (16f / 9f), sy1, 0.001f)

        // Vertical 9:16 video inside landscape 16:9 container -> horizontal scale shrinks
        val (sx2, sy2) = computeAspectScale(1920, 1080, 1080, 1920, "contain")
        assertEquals((9f / 16f) / (16f / 9f), sx2, 0.001f)
        assertEquals(1f, sy2, 0.001f)
    }

    @Test
    fun coverFillCropsUniformlyWithoutStretching() {
        val (sx, sy) = computeAspectScale(1080, 1920, 1920, 1080, "cover")
        assertEquals((16f / 9f) / (9f / 16f), sx, 0.001f)
        assertEquals(1f, sy, 0.001f)
    }

    @Test
    fun stretchFillUsesFullFrameUnitScale() {
        val (sxFill, syFill) = computeAspectScale(1080, 1920, 1920, 1080, "fill")
        assertEquals(1f, sxFill, 0.001f)
        assertEquals(1f, syFill, 0.001f)

        val (sxStretch, syStretch) = computeAspectScale(1080, 1920, 1920, 1080, "stretch")
        assertEquals(1f, sxStretch, 0.001f)
        assertEquals(1f, syStretch, 0.001f)
    }
}
