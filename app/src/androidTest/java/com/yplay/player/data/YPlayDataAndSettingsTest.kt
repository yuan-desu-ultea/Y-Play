package com.yplay.player.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class YPlayDataAndSettingsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun settingsStorePersistsAndClampsValuesAcrossReload() {
        val store = SettingsStore.get(context)
        store.resetAll()
        val updated = store.update {
            it.copy(
                themeMode = "light",
                accentHex = "#2FB882",
                defaultSpeed = 9.0f, // should clamp to 4.0f
                safeGestureMarginDp = 32,
                eqPreampDb = 24f, // should clamp to 12f
                eqAutoHeadroom = true,
                eqBandsDb = listOf(20, 5, 0, -2, -25, 3, 1, 0, 4, -8)
            )
        }
        assertEquals("light", updated.themeMode)
        assertEquals(4.0f, updated.defaultSpeed, 0.001f)
        assertEquals(12f, updated.eqPreampDb, 0.001f)
        assertEquals(listOf(12, 5, 0, -2, -12, 3, 1, 0, 4, -8), updated.eqBandsDb)

        // Legacy 6-band arrays migrate smoothly to 10 bands
        val migrated = store.update { it.copy(eqBandsDb = listOf(6, 3, 0, -2, 4, 5)) }
        assertEquals(listOf(6, 6, 3, 0, 0, -2, -2, 4, 5, 5), migrated.eqBandsDb)
        // Restore updated state for export/import check
        store.update { updated }

        val exported = store.exportJson()
        store.resetAll()
        assertEquals("#C61826", store.current.accentHex)
        assertTrue(store.importJson(exported))
        assertEquals("light", store.current.themeMode)
        assertEquals("#2FB882", store.current.accentHex)
        assertEquals(32, store.current.safeGestureMarginDp)
        store.resetAll()
    }

    @Test
    fun sqliteRepositoryPersistsWatchProgressPlaylistsAndBackupRestore() {
        val repo = YPlayDataRepository.get(context)
        repo.clearWatchHistory()
        repo.clearSearchHistory()

        repo.upsertWatchProgress(
            WatchProgressRecord(
                mediaId = "yt_test_1",
                title = "Lofi beats to study",
                subtitle = "YouTube • 18:40",
                sourceUrl = "https://youtu.be/test1",
                positionMs = 45_000L,
                durationMs = 180_000L,
                isLocal = false
            )
        )
        assertEquals(45_000L, repo.getResumePositionMs("yt_test_1"))
        assertEquals(0.25f, repo.watchProgress.value.first { it.mediaId == "yt_test_1" }.progressFraction, 0.01f)

        val pl = repo.createPlaylist("Road Trip", "")
        repo.addEntryToPlaylist(
            pl.id,
            PlaylistEntryRecord(
                playlistId = pl.id,
                position = 0,
                mediaId = "yt_test_1",
                title = "Lofi beats to study",
                subtitle = "YouTube",
                sourceUrl = "https://youtu.be/test1"
            )
        )
        assertEquals(1, repo.getPlaylistEntries(pl.id).size)

        val backupJson = repo.exportBackupJson(
            includePlaylists = true,
            includeHistory = true,
            includeSettings = true
        )
        assertTrue(repo.lastBackupMs.value > 0L)

        repo.clearWatchHistory()
        repo.deletePlaylist(pl.id)
        assertEquals(0L, repo.getResumePositionMs("yt_test_1"))

        assertTrue(
            repo.importBackupJson(
                rawJson = backupJson,
                includePlaylists = true,
                includeHistory = true,
                includeSettings = false
            )
        )
        assertEquals(45_000L, repo.getResumePositionMs("yt_test_1"))
        assertNotNull(repo.playlists.value.firstOrNull { it.id == pl.id })
        assertEquals(1, repo.getPlaylistEntries(pl.id).size)

        repo.deletePlaylist(pl.id)
        repo.clearWatchHistory()
    }

    @Test
    fun cookieStoreMatchesDomainAndClearsCleanly() {
        val store = CookieStore.get(context)
        store.clearAll()
        store.setCookieHeader("x", "auth_token=abc123; ct0=xyz")
        assertEquals("auth_token=abc123; ct0=xyz", store.cookieHeaderForUrl("https://x.com/user/status/1"))
        assertEquals("auth_token=abc123; ct0=xyz", store.cookieHeaderForUrl("https://twitter.com/i/flow"))
        assertNull(store.cookieHeaderForUrl("https://example.org/video.mp4"))
        assertTrue(store.statuses.value.first { it.siteKey == "x" }.isSignedIn)

        store.clearSite("x")
        assertFalse(store.statuses.value.first { it.siteKey == "x" }.isSignedIn)
        assertNull(store.cookieHeaderForUrl("https://x.com/user/status/1"))
    }

    @Test
    fun settingsStorePreservesNeverHudDelayHapticsAndIgnoresDeprecatedKeys() {
        val store = SettingsStore.get(context)
        store.resetAll()
        val updated = store.update { it.copy(hudHideDelayMs = 0L, hapticFeedback = false) }
        assertEquals(0L, updated.hudHideDelayMs)
        assertFalse(updated.hapticFeedback)

        val imported = store.importJson(
            """{"hudHideDelayMs":0,"hapticFeedback":false,"motionMode":"snappy","appLanguage":"hi","biometricLock":true,"notifExtractorRules":false}"""
        )
        assertTrue(imported)
        assertEquals(0L, store.settings.value.hudHideDelayMs)
        assertFalse(store.settings.value.hapticFeedback)
        assertEquals("snappy", store.settings.value.motionMode)

        val exported = store.exportJson()
        assertFalse(exported.contains("appLanguage"))
        assertFalse(exported.contains("biometricLock"))
        assertFalse(exported.contains("notifExtractorRules"))
        store.resetAll()
    }

    @Test
    fun uiScalePresetAndPerfModeNormalizeAndRoundTripAcrossBackup() {
        val store = SettingsStore.get(context)
        store.resetAll()
        assertEquals("default", store.settings.value.uiScalePreset)

        for ((raw, expected) in listOf("v_small" to "v_small", "small" to "small", "large" to "large", "bogus" to "default")) {
            val saved = store.update { it.copy(uiScalePreset = raw) }
            assertEquals(expected, saved.uiScalePreset)
        }

        assertTrue(store.importJson("""{"uiScalePreset":"xs"}"""))
        assertEquals("v_small", store.settings.value.uiScalePreset)
        assertTrue(store.exportJson().contains(""""uiScalePreset":"v_small""""))

        assertEquals("lite", com.yplay.player.extract.DeviceTierProfile.resolvePerfMode("lite", context))
        assertEquals("balanced", com.yplay.player.extract.DeviceTierProfile.resolvePerfMode("balanced", context))
        val autoMode = com.yplay.player.extract.DeviceTierProfile.resolvePerfMode("auto", context)
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.TIRAMISU) {
            assertTrue("Expected API <= 33 auto perf mode to step down, got $autoMode", autoMode == "balanced" || autoMode == "lite")
        }
        store.resetAll()
    }

    @Test
    fun yplayDatabaseV3PersistsXiTrueCountersAndDiagnosticsVault() {
        val repo = YPlayDataRepository.get(context)
        repo.clearWatchHistory()
        repo.clearXiTrueCounters()
        repo.clearDiagnostics()

        val todayKey = XiTrueEngine.dayKeyFromMs()
        repo.recordXiTrueDelta(
            dayKey = todayKey,
            sourceCategory = "YouTube",
            deltaWatchSec = 180L,
            isAudioOnly = true,
            deltaTaps = 3,
            deltaPlays = 1,
            deltaCompleted = 1
        )
        val bucket = repo.xitrueBuckets.value.firstOrNull { it.dayKey == todayKey && it.sourceCategory == "YouTube" }
        assertNotNull(bucket)
        assertEquals(180L, bucket!!.watchSeconds)
        assertEquals(180L, bucket.audioSeconds)
        assertEquals(1, bucket.playsCount)

        repo.insertDiagnostic(
            DiagnosticEntry(
                id = "qa_diag_1",
                bugCode = "YP-QA00-1234",
                category = "FEATURE_FAIL",
                featureArea = "Extractor",
                summary = "Sample resolver failure",
                detail = "HTTP 403 on CDN segment",
                deviceJson = "{}",
                createdAt = System.currentTimeMillis()
            )
        )
        assertTrue(repo.diagnostics.value.any { it.id == "qa_diag_1" })

        repo.clearDiagnostics()
        assertTrue(repo.diagnostics.value.isEmpty())
        repo.clearWatchHistory()
    }

    @Test
    fun yplayDatabaseV4TracksAudiblePointsOncePerTitleTasksAndMonotonicRank() {
        val repo = YPlayDataRepository.get(context)
        repo.resetXiTrueAllForTest()

        val day1 = XiTrueEngine.previousDayKey(XiTrueEngine.previousDayKey(XiTrueEngine.dayKeyFromMs()))
        val day2 = XiTrueEngine.previousDayKey(XiTrueEngine.dayKeyFromMs())
        val day3 = XiTrueEngine.dayKeyFromMs()

        // 12 audible minutes = 720s -> 2 pts -> 198 pts remaining to Silver (200)
        repo.recordXiTrueDelta(dayKey = day3, sourceCategory = "YouTube", deltaWatchSec = 720L, deltaPlays = 1)
        val newSummary = XiTrueEngine.computeSummary(
            buckets = repo.xitrueBuckets.value,
            todayKey = day3,
            profileState = repo.xitrueProfile.value
        )
        assertEquals(2, newSummary.points)
        assertEquals(XiTrueRank.WOOD, newSummary.rank)
        assertEquals(198, newSummary.nextRank!!.minScore - newSummary.points)

        // Muted playback (deltaWatchSec = 0) earns 0 points
        repo.recordXiTrueDelta(dayKey = day3, sourceCategory = "YouTube", deltaWatchSec = 0L, deltaPlays = 0)
        assertEquals(2, repo.xitrueProfile.value.lifetimePeakPoints)

        // Wood share + Silver share each count strictly once per title (share #3 cannot farm Platinum before hitting 200)
        repo.recordXiTrueAction(XiTrueActionType.SHARE_XT)
        assertTrue(repo.xitrueProfile.value.completedTaskKeys.contains("WOOD_SHARE_XT"))
        assertEquals(2, repo.xitrueProfile.value.lifetimePeakPoints)
        repo.recordXiTrueAction(XiTrueActionType.SHARE_XT)
        assertTrue(repo.xitrueProfile.value.completedTaskKeys.contains("SILVER_SHARE_XT"))
        assertEquals(27, repo.xitrueProfile.value.lifetimePeakPoints) // 2 + 25 = 27
        repo.recordXiTrueAction(XiTrueActionType.SHARE_XT)
        assertEquals(27, repo.xitrueProfile.value.lifetimePeakPoints)

        // Add 10h (36000s total audible across 3 days = 100 watch pts) + 10 videos + PiP -> 200 pts -> SILVER!
        repo.recordXiTrueDelta(dayKey = day1, sourceCategory = "YouTube", deltaWatchSec = 18_000L, deltaPlays = 5)
        repo.recordXiTrueDelta(dayKey = day2, sourceCategory = "YouTube", deltaWatchSec = 17_280L, deltaPlays = 4)
        repo.recordXiTrueAction(XiTrueActionType.PIP)
        val silverProfile = repo.xitrueProfile.value
        assertEquals(XiTrueRank.SILVER.ordinal, silverProfile.highestRankOrdinal)
        assertTrue(silverProfile.lifetimePeakPoints >= 200)

        // Clearing daily watch buckets NEVER drops lifetime rank or peak points
        repo.clearXiTrueCounters()
        assertEquals(XiTrueRank.SILVER.ordinal, repo.xitrueProfile.value.highestRankOrdinal)
        assertTrue(repo.xitrueProfile.value.lifetimePeakPoints >= 200)

        // All 8 badge drawables and SVG sources exist in APK assets/resources
        val svgFiles = context.assets.list("badges-svg").orEmpty().toSet()
        for (r in XiTrueRank.entries) {
            assertTrue("Missing badge bitmap for $r", com.yplay.player.ui.components.BadgeBitmapCache.decodeRawBitmap(context, r, 128) != null)
            assertTrue("Missing SVG for $r", svgFiles.contains("${r.skinId}.svg"))
        }

        // Heatmap builds 34 weeks x 7 days
        val grid = XiTrueEngine.buildHeatmapGrid(repo.xitrueBuckets.value, weeks = 34, todayKey = day3)
        assertEquals(34, grid.columns.size)
        assertEquals(7, grid.columns.first().size)
        assertTrue(grid.columns.flatten().any { it.isToday })

        repo.resetXiTrueAllForTest()
    }
}
