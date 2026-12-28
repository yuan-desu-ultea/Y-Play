package com.yplay.player

import com.yplay.player.data.StorageBreakdownCalculator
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
}
