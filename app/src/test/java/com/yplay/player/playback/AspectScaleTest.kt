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

    @Test
    fun allStandardAndAnamorphicFormatsScaleAccuratelyInHud() {
        // Anamorphic 1440x1080 (SAR 4:3 = 1.3333f) resolves to 16:9 (1920x1080)
        val (anaW, anaH) = effectiveDisplayVideoDimensions(1440, 1080, pixelWidthHeightRatio = 4f / 3f)
        assertEquals(1920, anaW)
        assertEquals(1080, anaH)
        val (anaSx, anaSy) = computeAspectScale(1920, 1080, anaW, anaH, "contain")
        assertEquals(1f, anaSx, 0.001f)
        assertEquals(1f, anaSy, 0.001f)

        // Rotated 90deg vertical phone clip reported as 1920x1080 -> 1080x1920 display aspect
        val (rotW, rotH) = effectiveDisplayVideoDimensions(1920, 1080, pixelWidthHeightRatio = 1f, unappliedRotationDegrees = 90)
        assertEquals(1080, rotW)
        assertEquals(1920, rotH)

        // 21:9 ultrawide inside 16:9 portrait HUD stage: letterboxes vertically without cropping
        val (ultraSx, ultraSy) = computeAspectScale(1080, 608, 2560, 1080, "contain")
        assertEquals(1f, ultraSx, 0.001f)
        assertEquals((1080f / 608f) / (2560f / 1080f), ultraSy, 0.002f)

        // 4:3 and 1:1 square inside 16:9 portrait HUD stage: pillarboxes horizontally cleanly
        val (fourThreeSx, fourThreeSy) = computeAspectScale(1080, 608, 1440, 1080, "contain")
        assertEquals((4f / 3f) / (1080f / 608f), fourThreeSx, 0.002f)
        assertEquals(1f, fourThreeSy, 0.001f)

        val (sqSx, sqSy) = computeAspectScale(1080, 608, 1080, 1080, "contain")
        assertEquals(608f / 1080f, sqSx, 0.001f)
        assertEquals(1f, sqSy, 0.001f)

        // 9:16 Reels/Shorts inside 16:9 stage under cover Fill crops top/bottom symmetrically
        val (shortsFillSx, shortsFillSy) = computeAspectScale(1080, 608, 1080, 1920, "cover")
        assertEquals(1f, shortsFillSx, 0.001f)
        assertEquals((1080f / 608f) / (9f / 16f), shortsFillSy, 0.002f)
    }
}
