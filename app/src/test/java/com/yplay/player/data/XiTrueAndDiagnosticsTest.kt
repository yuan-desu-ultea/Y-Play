package com.yplay.player.data

import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.ui.screens.HelpQueryKnowledgeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiTrueAndDiagnosticsTest {

    @Test
    fun `source normalization categorizes local and social platforms cleanly`() {
        assertEquals("Local Vault", XiTrueEngine.normalizeSourceLabel("content://media/video/1", isLocal = true))
        assertEquals("YouTube", XiTrueEngine.normalizeSourceLabel("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("Instagram", XiTrueEngine.normalizeSourceLabel("https://instagr.am/reel/abc"))
        assertEquals("X / Twitter", XiTrueEngine.normalizeSourceLabel("https://x.com/user/status/42"))
        assertEquals("TikTok", XiTrueEngine.normalizeSourceLabel("https://www.tiktok.com/@creator/video/1"))
        assertEquals("Reddit", XiTrueEngine.normalizeSourceLabel("https://redd.it/xyz123"))
        assertEquals("Pinterest", XiTrueEngine.normalizeSourceLabel("https://pin.it/999"))
        assertEquals("vimeo.com", XiTrueEngine.normalizeSourceLabel("https://www.vimeo.com/12345"))
    }

    @Test
    fun `xitrue summary aggregates rank score, streak, bg time, and anonymous source bars`() {
        val buckets = listOf(
            XiTrueStatBucket(
                dayKey = "2026-12-10",
                sourceCategory = "YouTube",
                watchSeconds = 6000L,
                audioSeconds = 4800L,
                videoSeconds = 1200L,
                bgSeconds = 2400L,
                tapsCount = 12,
                playsCount = 5,
                pausesCount = 2,
                completedCount = 3,
                peakHour = 14,
                updatedAt = 100L
            ),
            XiTrueStatBucket(
                dayKey = "2026-12-11",
                sourceCategory = "YouTube",
                watchSeconds = 9000L,
                audioSeconds = 7200L,
                videoSeconds = 1800L,
                bgSeconds = 3600L,
                tapsCount = 15,
                playsCount = 7,
                pausesCount = 1,
                completedCount = 4,
                peakHour = 14,
                updatedAt = 200L
            ),
            XiTrueStatBucket(
                dayKey = "2026-12-12",
                sourceCategory = "Instagram",
                watchSeconds = 3000L,
                audioSeconds = 600L,
                videoSeconds = 2400L,
                bgSeconds = 0L,
                tapsCount = 4,
                playsCount = 2,
                pausesCount = 0,
                completedCount = 1,
                peakHour = 19,
                updatedAt = 300L
            )
        )

        val summary = XiTrueEngine.computeSummary(
            buckets = buckets,
            offlineVaultCount = 4,
            playlistsCount = 2,
            todayKey = "2026-12-12"
        )

        // 18000s = 300m = 5h; 3 streak + 5 hours + 3 activeDays = score 11 (Rookie -> Pulse starts at 15)
        assertEquals(300L, summary.totalMinutes)
        assertEquals(210L, summary.audioMinutes)
        assertEquals(90L, summary.videoMinutes)
        assertEquals(100L, summary.backgroundMinutes)
        assertEquals(70, summary.audioSharePct)
        assertEquals(50L, summary.todayMinutes)
        assertEquals("YouTube", summary.topSource)
        assertEquals(14, summary.topHour)
        assertEquals(3, summary.streakDays)
        assertEquals(3, summary.activeDaysCount)
        assertEquals(11, summary.rankScore)
        assertEquals(XiTrueRank.ROOKIE, summary.rank)
        assertEquals(XiTrueRank.PULSE, summary.nextRank)
        assertEquals("Background Audiophile", summary.personaTitle)
    }

    @Test
    fun `rank thresholds ascend cleanly through Legend`() {
        assertEquals(XiTrueRank.ROOKIE, XiTrueRank.forScore(0))
        assertEquals(XiTrueRank.ROOKIE, XiTrueRank.forScore(14))
        assertEquals(XiTrueRank.PULSE, XiTrueRank.forScore(15))
        assertEquals(XiTrueRank.SURGE, XiTrueRank.forScore(50))
        assertEquals(XiTrueRank.APEX, XiTrueRank.forScore(120))
        assertEquals(XiTrueRank.LEGEND, XiTrueRank.forScore(250))
    }

    @Test
    fun `streak calculation stops at gap day and handles empty activity`() {
        assertEquals(0, XiTrueEngine.computeStreakDays(emptySet(), "2026-12-12"))
        val active = setOf("2026-12-09", "2026-12-11", "2026-12-12")
        assertEquals(2, XiTrueEngine.computeStreakDays(active, "2026-12-12"))
    }

    @Test
    fun `bug code formatting produces deterministic uppercase YP prefix`() {
        val code = DiagnosticsManager.formatBugCodeFromUuid("a1b2c3d4-e5f6-4789-abcd-ef0123456789")
        assertEquals("YP-A1B2-C3D4", code)
        assertEquals("YP-ABYY-PPPP", DiagnosticsManager.formatBugCodeFromUuid("ab"))
    }

    @Test
    fun `diagnostic sanitizer strips query params bearer tokens and cookies`() {
        val raw = "Failed GET https://cdn.example.com/stream.m3u8?token=supersecret&sig=xyz Cookie: session=abc Authorization: Bearer hdrSecret Bearer secret123"
        val sanitized = DiagnosticsManager.sanitizeText(raw)
        assertFalse(sanitized.contains("supersecret"))
        assertFalse(sanitized.contains("session=abc"))
        assertFalse(sanitized.contains("hdrSecret"))
        assertFalse(sanitized.contains("secret123"))
        assertTrue(sanitized.contains("https://cdn.example.com/stream.m3u8?[redacted]"))
        assertTrue(sanitized.contains("Cookie=[redacted]"))
    }

    @Test
    fun `help query search ranks matching troubleshooting guides first`() {
        val howTo = HelpQueryKnowledgeBase.search("how to use this")
        assertTrue(howTo.isNotEmpty())
        assertEquals("how_to_use", howTo.first().id)

        val broken = HelpQueryKnowledgeBase.search("this is not working")
        assertTrue(broken.isNotEmpty())
        assertEquals("not_working", broken.first().id)

        val gestures = HelpQueryKnowledgeBase.search("pinch zoom 2x")
        assertTrue(gestures.isNotEmpty())
        assertEquals("gestures_2x", gestures.first().id)

        val all = HelpQueryKnowledgeBase.search("")
        assertEquals(HelpQueryKnowledgeBase.entries.size, all.size)
    }
}
