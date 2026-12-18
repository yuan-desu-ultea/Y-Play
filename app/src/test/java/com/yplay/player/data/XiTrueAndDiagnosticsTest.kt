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

        // 18000s = 300m = 5h; 3 streak + 5 hours + 3 activeDays = score 11 (Wood -> Silver starts at 15)
        assertEquals(300L, summary.totalMinutes)
        assertEquals(210L, summary.audioMinutes)
        assertEquals(90L, summary.videoMinutes)
        assertEquals(100L, summary.backgroundMinutes)
        assertEquals(70, summary.audioSharePct)
        assertEquals(50L, summary.todayMinutes)
        assertEquals("YouTube", summary.topSource)
        assertEquals(14, summary.topHour)
        assertEquals(3, summary.streakDays)
        assertEquals(3, summary.longestStreakDays)
        assertEquals("2026-12-10", summary.firstActiveDayKey)
        assertEquals(3, summary.activeDaysCount)
        // 300 mins = 5 hours audible watch * 10 pts/hr = 50 points
        assertEquals(50, summary.points)
        assertEquals(50, summary.rankScore)
        assertEquals(XiTrueRank.WOOD, summary.rank)
        assertEquals(XiTrueRank.SILVER, summary.nextRank)
        assertEquals("Background Audiophile", summary.personaTitle)

        // Default 34-week x 7-day Watch Activity Heatmap (238 cells)
        val heatmap = XiTrueEngine.buildHeatmapGrid(buckets, todayKey = "2026-12-12")
        assertEquals(34, heatmap.columns.size)
        assertEquals(7, heatmap.columns[0].size)
        val activeCells = heatmap.columns.flatten().filter { it.level > 0 }
        assertEquals(3, activeCells.size)
        assertTrue(heatmap.columns.flatten().any { it.isToday })

        val records = XiTrueEngine.buildRecentDailyRecords(buckets)
        assertEquals(3, records.size)
        assertEquals("2026-12-12", records.first().dayKey)

        // Highest watch & best day formatting (300m / 5.0h total, 150m / 2h 30m best day 2026-12-11)
        assertEquals(150L, summary.bestDayMinutes)
        assertEquals("5h 0m", summary.formattedTotalTime())
        assertEquals("2h 30m", summary.formattedBestDayHoursAndMinutes())

        val achievements = XiTrueEngine.computeAchievements(summary)
        assertEquals(4, achievements.size)
        assertTrue(achievements.first { it.id == "first_video" }.unlocked)
        assertFalse(achievements.first { it.id == "streak_7" }.unlocked)

        val nextPerks = XiTrueEngine.nextTierBenefitsFor(summary)
        assertEquals(2, nextPerks?.nextTierNumber)
        assertEquals("Silver", nextPerks?.nextRankName)
        assertEquals(150, nextPerks?.pointsRemaining) // 200 - 50

        val missions = XiTrueEngine.nextTierMissionsFor(summary)
        assertEquals(4, missions.size)
        assertTrue(missions.all { it.pointsReward == 25 })
    }

    @Test
    fun `10h audible watch plus 4 Silver tasks equals exact 200 points for Silver`() {
        val buckets = listOf(
            XiTrueStatBucket(
                dayKey = "2026-12-12",
                sourceCategory = "YouTube",
                watchSeconds = 36_000L, // 10h * 10 = 100 pts
                audioSeconds = 0L,
                videoSeconds = 36_000L,
                bgSeconds = 0L,
                tapsCount = 10,
                playsCount = 10,
                pausesCount = 0,
                completedCount = 10,
                peakHour = 20,
                updatedAt = 1_700_000_000_000L
            )
        )
        val prof = XiTrueProfileSnapshot(
            lifetimeAudibleSeconds = 36_000L,
            videosPlayedTotal = 10,
            usedPip = true,
            completedTaskKeys = setOf("SILVER_STREAK_3", "SILVER_VIDEOS_10", "SILVER_PIP", "SILVER_SHARE_XT"),
            completedTaskPointsTotal = 100
        )
        val summary = XiTrueEngine.computeSummary(buckets, todayKey = "2026-12-12", profileState = prof)
        assertEquals(100, summary.watchPoints)
        assertEquals(100, summary.taskPoints)
        assertEquals(200, summary.points)
        assertEquals(XiTrueRank.SILVER, summary.rank)
        assertEquals(XiTrueRank.PLATINUM, summary.nextRank)
    }

    @Test
    fun `stable user id generation is deterministic and collision-resistant across device seeds`() {
        val idA1 = UserIdentityVault.derivePublicUserId("a1b2c3d4e5f60708::deadbeef")
        val idA2 = UserIdentityVault.derivePublicUserId("a1b2c3d4e5f60708::deadbeef")
        val idB = UserIdentityVault.derivePublicUserId("9999888877776666::deadbeef")
        val idCloneCert = UserIdentityVault.derivePublicUserId("a1b2c3d4e5f60708::cafebabe")

        assertEquals(idA1, idA2)
        assertTrue(Regex("""^YP-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$""").matches(idA1))
        assertFalse(idA1 == idB)
        assertFalse(idA1 == idCloneCert)
    }

    @Test
    fun `all 8 rank thresholds ascend in Wood-Silver-Platinum-Gold-Emerald-Diamond-Ruby-Crimson order`() {
        assertEquals(8, XiTrueRank.entries.size)
        assertEquals(32, XiTrueEngine.ALL_TASKS.size)
        assertTrue(XiTrueRank.PLATINUM.ordinal < XiTrueRank.GOLD.ordinal)

        assertEquals(XiTrueRank.WOOD, XiTrueRank.forScore(0))
        assertEquals(XiTrueRank.WOOD, XiTrueRank.forScore(199))
        assertEquals(XiTrueRank.SILVER, XiTrueRank.forScore(200))
        assertEquals(XiTrueRank.PLATINUM, XiTrueRank.forScore(600))
        assertEquals(XiTrueRank.GOLD, XiTrueRank.forScore(1350))
        assertEquals(XiTrueRank.EMERALD, XiTrueRank.forScore(2500))
        assertEquals(XiTrueRank.DIAMOND, XiTrueRank.forScore(4600))
        assertEquals(XiTrueRank.RUBY, XiTrueRank.forScore(8400))
        assertEquals(XiTrueRank.CRIMSON, XiTrueRank.forScore(13600))

        // Rank monotonicity floor never drops
        assertEquals(XiTrueRank.PLATINUM, XiTrueRank.forPoints(10, minRankOrdinal = XiTrueRank.PLATINUM.ordinal))
        // Legacy Purple Ruby skin/rank migrates cleanly to Crimson
        assertEquals(XiTrueRank.CRIMSON, XiTrueRank.fromNameOrLegacy("Purple Ruby"))
        assertEquals(XiTrueRank.CRIMSON, XiTrueRank.fromNameOrLegacy("purple_ruby"))
    }

    @Test
    fun `streak calculation stops at gap day and handles empty activity`() {
        assertEquals(0, XiTrueEngine.computeStreakDays(emptySet(), "2026-12-12"))
        val active = setOf("2026-12-09", "2026-12-11", "2026-12-12")
        assertEquals(2, XiTrueEngine.computeStreakDays(active, "2026-12-12"))
        assertEquals(3, XiTrueEngine.computeLongestStreakDays(setOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-08")))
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
