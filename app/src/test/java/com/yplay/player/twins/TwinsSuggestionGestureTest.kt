package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Test

class TwinsSuggestionGestureTest {
    @Test
    fun classifyAxis_enforcesSlopAndHorizontalLockSlope() {
        assertEquals(
            TwinsSuggestionGestureMath.LockAxis.NONE,
            TwinsSuggestionGestureMath.classifyAxis(dx = 6f, dy = 4f, slopPx = 10f)
        )
        assertEquals(
            TwinsSuggestionGestureMath.LockAxis.HORIZONTAL,
            TwinsSuggestionGestureMath.classifyAxis(dx = 20f, dy = 10f, slopPx = 10f)
        )
        assertEquals(
            TwinsSuggestionGestureMath.LockAxis.VERTICAL,
            TwinsSuggestionGestureMath.classifyAxis(dx = 12f, dy = 10f, slopPx = 10f)
        )
        assertEquals(
            TwinsSuggestionGestureMath.LockAxis.VERTICAL,
            TwinsSuggestionGestureMath.classifyAxis(dx = 4f, dy = -18f, slopPx = 10f)
        )
    }
}
