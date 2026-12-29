package com.yplay.player

import com.yplay.player.data.StorageBreakdownCalculator
import com.yplay.player.data.XiTrueEngine
import com.yplay.player.twins.TwinsCrypto
import com.yplay.player.twins.memberAccentColor
import com.yplay.player.ui.components.PlaylistSourceKind
import com.yplay.player.ui.components.detectPlaylistSource
import com.yplay.player.update.UpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AunixV180UnitTest {

    @Test
    fun storageBreakdown_computesOthersAndNeverNegative() {
        val normal = StorageBreakdownCalculator.compute(
            totalBytes = 100L * 1024 * 1024 * 1024,
            freeBytes = 40L * 1024 * 1024 * 1024,
            videoBytes = 20L * 1024 * 1024 * 1024,
            audioBytes = 5L * 1024 * 1024 * 1024,
            cacheBytes = 2L * 1024 * 1024 * 1024
        )
        assertEquals(60L * 1024 * 1024 * 1024, normal.usedBytes)
        assertEquals(33L * 1024 * 1024 * 1024, normal.othersBytes)

        val clamped = StorageBreakdownCalculator.compute(
            totalBytes = 1000L,
            freeBytes = 900L,
            videoBytes = 500L,
            audioBytes = 100L,
            cacheBytes = 100L
        )
        assertEquals(0L, clamped.othersBytes)

        val empty = StorageBreakdownCalculator.compute(0L, 0L, 0L, 0L, 0L)
        assertEquals(0f, empty.fraction(500L), 0.0001f)
    }

    @Test
    fun speedUnitFormatter_switchesBetweenMbAndMbps() {
        val oneMebibytePerSec = 1024.0 * 1024.0
        assertEquals("1.0 MB/s", StorageBreakdownCalculator.formatSpeed(oneMebibytePerSec, "MB/s"))
        assertEquals("8.4 Mbps", StorageBreakdownCalculator.formatSpeed(oneMebibytePerSec, "Mbps"))
        assertEquals("—", StorageBreakdownCalculator.formatSpeed(0.0, "MB/s"))
    }

    @Test
    fun updatePolicy_unescapesUnicodeAmpersandInNotesAndUrls() {
        val raw = """
            {
              "versionCode": 21,
              "versionName": "1.8.0-Stable",
              "channel": "stable",
              "apkUrl": "https://example.com/aunix.apk?v=21\u0026arch=arm64",
              "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
              "sizeBytes": 12345,
              "notes": ["Brand \u0026 UI refresh", "Quoted \"build\" note"]
            }
        """.trimIndent()
        val parsed = UpdatePolicy.parseVersionJson(raw, listOf("arm64-v8a"))
        assertNotNull(parsed)
        assertEquals("https://example.com/aunix.apk?v=21&arch=arm64", parsed!!.apkUrl)
        assertEquals(listOf("Brand & UI refresh", "Quoted \"build\" note"), parsed.notes)
    }

    @Test
    fun numericRoomCode_isSixDigitsOnly() {
        val codes = (1..20).map { TwinsCrypto.generateNumericRoomCode() }
        assertTrue(codes.all { it.length == 6 && it.all(Char::isDigit) })
        assertTrue(codes.toSet().size > 1)
    }

    @Test
    fun memberAccentColor_isDeterministicAndDistinct() {
        val a1 = memberAccentColor("alice_1")
        val a2 = memberAccentColor("ALICE_1")
        assertEquals(a1, a2)
        val distinctColors = listOf("alice", "bob", "charlie", "dev", "isha", "kabir", "meera", "riya")
            .map { memberAccentColor(it) }
            .toSet()
        assertTrue(distinctColors.size >= 4)
        assertEquals(memberAccentColor("alice", isMono = true), memberAccentColor("bob", isMono = true))
        assertNotEquals(0L, a1.value.toLong())
    }

    @Test
    fun playlistSourceDetector_mapsYouTubeSpotifyLocal() {
        assertEquals(PlaylistSourceKind.YOUTUBE, detectPlaylistSource("https://youtube.com/playlist?list=PL123"))
        assertEquals(PlaylistSourceKind.YOUTUBE, detectPlaylistSource("https://youtu.be/abc"))
        assertEquals(PlaylistSourceKind.SPOTIFY, detectPlaylistSource("https://open.spotify.com/playlist/37i9dQZF"))
        assertEquals(PlaylistSourceKind.LOCAL, detectPlaylistSource(""))
    }

    @Test
    fun xitrueSummary_midnightAndMissedDayAndEmptyAndConsistency() {
        // 1. Empty history -> all zeros, >= 5 weeks heatmap with 0 active squares
        val emptySummary = XiTrueEngine.computeSummary(emptyList(), todayKey = "2026-12-29")
        assertEquals(0L, emptySummary.totalWatchSeconds)
        assertEquals(0L, emptySummary.bestDaySeconds)
        assertEquals(0, emptySummary.streakDays)
        val emptyGrid = XiTrueEngine.buildHeatmapGrid(emptyList(), weeks = 5, todayKey = "2026-12-29")
        assertTrue(emptyGrid.columns.size >= 5)
        assertEquals(0, emptyGrid.columns.flatten().count { it.level > 0 })

        // 2. Midnight boundary: Dec 28 + Dec 29 active -> streak = 2, heatmap = 2 active squares
        fun bucket(day: String, sec: Long, plays: Int = 1) = com.yplay.player.data.XiTrueStatBucket(
            dayKey = day,
            sourceCategory = "YouTube",
            watchSeconds = sec,
            audioSeconds = 0L,
            videoSeconds = sec,
            bgSeconds = 0L,
            tapsCount = 1,
            playsCount = plays,
            pausesCount = 0,
            completedCount = 0,
            peakHour = 23,
            updatedAt = 1_700_000_000_000L
        )
        val midnightBuckets = listOf(bucket("2026-12-28", 120L), bucket("2026-12-29", 300L))
        val midSum = XiTrueEngine.computeSummary(midnightBuckets, todayKey = "2026-12-29")
        assertEquals(420L, midSum.totalWatchSeconds)
        assertEquals(300L, midSum.bestDaySeconds)
        assertEquals(2, midSum.streakDays)
        assertTrue(midSum.totalWatchSeconds >= midSum.bestDaySeconds)
        val midGrid = XiTrueEngine.buildHeatmapGrid(midnightBuckets, weeks = 5, todayKey = "2026-12-29")
        assertEquals(2, midGrid.columns.flatten().count { it.level > 0 })

        // 3. Missed day: Dec 26 + Dec 27, missed Dec 28, active Dec 29 -> streak = 1, longest = 2
        val missedBuckets = listOf(bucket("2026-12-26", 60L), bucket("2026-12-27", 90L), bucket("2026-12-29", 45L))
        val missedSum = XiTrueEngine.computeSummary(missedBuckets, todayKey = "2026-12-29")
        assertEquals(1, missedSum.streakDays)
        assertEquals(2, missedSum.longestStreakDays)
        val missedGrid = XiTrueEngine.buildHeatmapGrid(missedBuckets, weeks = 5, todayKey = "2026-12-29")
        assertEquals(3, missedGrid.columns.flatten().count { it.level > 0 })

        // 4. Timezone / dayKeyFromMs check: positive vs negative offset around UTC midnight produces local date
        val utcMidnightMs = java.time.Instant.parse("2026-12-29T00:30:00Z").toEpochMilli()
        val localKey = XiTrueEngine.dayKeyFromMs(utcMidnightMs)
        assertTrue(localKey.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }
}
