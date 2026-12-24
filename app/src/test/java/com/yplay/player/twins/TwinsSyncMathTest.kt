package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsSyncMathTest {
    @Test
    fun clockOffsetAndExpectedPosition_compensateNetworkLatency() {
        val offset = TwinsSyncMath.estimateClockOffsetMs(clientSendMs = 1_000L, peerMs = 1_600L, clientRecvMs = 1_200L)
        assertEquals(500L, offset)
        val expected = TwinsSyncMath.expectedPositionMs(
            eventPositionMs = 10_000L,
            eventSentAtMs = 5_000L,
            nowAdjustedMs = 5_800L,
            isPlaying = true
        )
        assertEquals(10_800L, expected)
    }

    @Test
    fun decideCorrection_respectsDeadbandNudgeAndHardSeekThresholds() {
        assertEquals(TwinsSyncMath.Correction.None, TwinsSyncMath.decideCorrection(10_000L, 10_200L))
        assertEquals(TwinsSyncMath.Correction.NudgeRate(TwinsSyncMath.NUDGE_FAST_RATE), TwinsSyncMath.decideCorrection(10_000L, 10_900L))
        assertEquals(TwinsSyncMath.Correction.NudgeRate(TwinsSyncMath.NUDGE_SLOW_RATE), TwinsSyncMath.decideCorrection(10_900L, 10_000L))
        assertEquals(TwinsSyncMath.Correction.HardSeek(13_000L), TwinsSyncMath.decideCorrection(10_000L, 13_000L))
    }

    @Test
    fun remainingCountdownSeconds_countsDownCleanlyFromTargetClock() {
        assertEquals(5, TwinsSyncMath.remainingCountdownSeconds(15_000L, 10_100L))
        assertEquals(1, TwinsSyncMath.remainingCountdownSeconds(15_000L, 14_200L))
        assertEquals(0, TwinsSyncMath.remainingCountdownSeconds(15_000L, 15_000L))
    }

    @Test
    fun normalizeMediaUrl_canonicalizesYoutubeAndStripsTracking() {
        val a = TwinsSyncMath.normalizeMediaUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abc&t=12")
        val b = TwinsSyncMath.normalizeMediaUrl("https://youtu.be/dQw4w9WgXcQ?si=xyz")
        val c = TwinsSyncMath.normalizeMediaUrl("https://m.youtube.com/shorts/dQw4w9WgXcQ")
        assertEquals("youtube:dQw4w9WgXcQ", a)
        assertEquals(a, b)
        assertEquals(a, c)
        assertTrue(TwinsAuthStore.isValidUsername("@alex.play_1"))
        assertTrue(!TwinsAuthStore.isValidUsername("a"))
        assertTrue(!TwinsAuthStore.isValidUsername("bad space"))
    }
}
