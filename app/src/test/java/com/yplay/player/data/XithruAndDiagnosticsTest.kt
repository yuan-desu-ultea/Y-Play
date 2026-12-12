package com.yplay.player.data

import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.ui.screens.HelpQueryKnowledgeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XithruAndDiagnosticsTest {

    @Test
    fun `source normalization categorizes local and social platforms cleanly`() {
        assertEquals("Local Vault", XithruAnalytics.normalizeSourceLabel("content://media/video/1", isLocal = true))
        assertEquals("YouTube", XithruAnalytics.normalizeSourceLabel("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("Instagram", XithruAnalytics.normalizeSourceLabel("https://instagr.am/reel/abc"))
        assertEquals("X / Twitter", XithruAnalytics.normalizeSourceLabel("https://x.com/user/status/42"))
        assertEquals("TikTok", XithruAnalytics.normalizeSourceLabel("https://www.tiktok.com/@creator/video/1"))
        assertEquals("Reddit", XithruAnalytics.normalizeSourceLabel("https://redd.it/xyz123"))
        assertEquals("Pinterest", XithruAnalytics.normalizeSourceLabel("https://pin.it/999"))
        assertEquals("vimeo.com", XithruAnalytics.normalizeSourceLabel("https://www.vimeo.com/12345"))
    }

    @Test
    fun `xithru summary aggregates time streaks audio share and persona`() {
        val buckets = listOf(
            XithruStatBucket(
                dayKey = "2026-12-10",
                sourceDomain = "YouTube",
                watchSeconds = 600L,
                audioSeconds = 480L,
                videoSeconds = 120L,
                sessionsCount = 2,
                completedCount = 1,
                peakHour = 14,
                updatedAt = 100L
            ),
            XithruStatBucket(
                dayKey = "2026-12-11",
                sourceDomain = "YouTube",
                watchSeconds = 900L,
                audioSeconds = 720L,
                videoSeconds = 180L,
                sessionsCount = 3,
                completedCount = 2,
                peakHour = 14,
                updatedAt = 200L
            ),
            XithruStatBucket(
                dayKey = "2026-12-12",
                sourceDomain = "Instagram",
                watchSeconds = 300L,
                audioSeconds = 60L,
                videoSeconds = 240L,
                sessionsCount = 1,
                completedCount = 0,
                peakHour = 19,
                updatedAt = 300L
            )
        )

        val summary = XithruAnalytics.computeSummary(
            buckets = buckets,
            offlineVaultCount = 4,
            playlistsCount = 2,
            todayKey = "2026-12-12"
        )

        assertEquals(30L, summary.totalMinutes)
        assertEquals(21L, summary.audioMinutes)
        assertEquals(9L, summary.videoMinutes)
        assertEquals(70, summary.audioSharePct)
        assertEquals(5L, summary.todayMinutes)
        assertEquals("YouTube", summary.topSource)
        assertEquals(14, summary.topHour)
        assertEquals(3, summary.streakDays)
        assertEquals("Background Audiophile", summary.personaTitle)
    }

    @Test
    fun `streak calculation stops at gap day and handles empty activity`() {
        assertEquals(0, XithruAnalytics.computeStreakDays(emptySet(), "2026-12-12"))
        val active = setOf("2026-12-09", "2026-12-11", "2026-12-12")
        assertEquals(2, XithruAnalytics.computeStreakDays(active, "2026-12-12"))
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
