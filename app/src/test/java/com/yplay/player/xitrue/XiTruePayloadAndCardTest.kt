package com.yplay.player.xitrue

import com.yplay.player.data.XiTrueEngine
import com.yplay.player.data.XiTrueStatBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiTruePayloadAndCardTest {

    private fun samplePayload(
        cardId: String = "xt_test_001",
        issuedMs: Long = 1_700_000_000_000L,
        expiresMs: Long = 1_700_003_600_000L,
        expiryMode: XiTrueExpiryMode = XiTrueExpiryMode.HOURS_1
    ) = XiTrueCardPayload(
        version = XiTrueCardPayload.CURRENT_PAYLOAD_VERSION,
        cardId = cardId,
        ownerName = "Yuan",
        rankName = "Surge",
        rankScore = 64,
        totalMinutes = 1420L,
        audioSharePct = 55,
        streakDays = 14,
        activeDays = 27,
        tapsCount = 410,
        topSources = listOf("YouTube" to 0.72f, "Local Vault" to 0.28f),
        personaTitle = "Night Owl Streamer",
        skinId = "crimson_mesh",
        issuedAtEpochMs = issuedMs,
        expiresAtEpochMs = expiresMs,
        expiryMode = expiryMode
    )

    @Test
    fun htmlCoverContainsNoNetworkResourcesAndExtractsCleanly() {
        val p = samplePayload()
        val encodedToken = PlainPlaceholderCodec.encode(p)
        assertTrue(encodedToken.startsWith("YXT1."))

        val html = XiTrueCardHtmlGenerator.generateCoverHtml(p)
        assertTrue(html.contains("Open in Y Play"))
        assertTrue(html.contains("Get Y Play"))
        assertTrue(html.contains("<svg"))
        assertFalse(html.contains("<script src="))
        assertFalse(html.contains("<link rel=\"stylesheet\""))

        val extracted = XiTrueCardHtmlGenerator.extractTokenOrDeepLink(html)
        assertEquals(encodedToken, extracted)
        val decoded = PlainPlaceholderCodec.decode("yplay://xt1/$extracted")
        assertEquals(PayloadDecodeResult.Ok(p), decoded)
    }

    @Test
    fun evaluatorRefusesBurnedExpiredClockCheatedAndFutureVersionCards() {
        val issued = 1_700_000_000_000L
        val validUntil = issued + 3_600_000L
        val payload = samplePayload(
            cardId = "xt_burn_1",
            issuedMs = issued,
            expiresMs = validUntil,
            expiryMode = XiTrueExpiryMode.ONE_TIME
        )
        val encoded = PlainPlaceholderCodec.encode(payload)

        // Valid before expiry, not burned, monotonic clock intact
        val ok = XiTrueCardEvaluator.evaluate(
            rawTokenOrHtml = encoded,
            nowEpochMs = issued + 60_000L,
            clockGuardValid = true,
            isBurned = { false }
        )
        assertTrue(ok is XiTrueOpenVerdict.Valid)

        // Burned one-time card cannot reopen
        val burned = XiTrueCardEvaluator.evaluate(
            rawTokenOrHtml = encoded,
            nowEpochMs = issued + 60_000L,
            clockGuardValid = true,
            isBurned = { it == "xt_burn_1" }
        )
        assertEquals(XiTrueOpenVerdict.Refused("This card has expired"), burned)

        // Expired silently after 1h / 24h deadline
        val expired = XiTrueCardEvaluator.evaluate(
            rawTokenOrHtml = encoded,
            nowEpochMs = validUntil + 1_000L,
            clockGuardValid = true,
            isBurned = { false }
        )
        assertEquals(XiTrueOpenVerdict.Refused("This card has expired"), expired)

        // Clock rolled backward refused cleanly
        val tampered = XiTrueCardEvaluator.evaluate(
            rawTokenOrHtml = encoded,
            nowEpochMs = issued + 60_000L,
            clockGuardValid = false,
            isBurned = { false }
        )
        assertEquals(XiTrueOpenVerdict.Refused("This card has expired"), tampered)

        // Newer schema version prompts user to update Y Play
        val newerJson = payload.copy(version = 99).toJsonString()
        val newer = XiTrueCardEvaluator.evaluate(
            rawTokenOrHtml = newerJson,
            nowEpochMs = issued + 60_000L,
            clockGuardValid = true,
            isBurned = { false }
        )
        assertTrue(newer is XiTrueOpenVerdict.Refused && newer.message.contains("Update Y Play"))
    }

    @Test
    fun sharePictureConfigRespectsDimensionsStatCapAndPublicQrUrl() {
        assertEquals(1080, ShareAspectFormat.STORY_9_16.widthPx)
        assertEquals(1920, ShareAspectFormat.STORY_9_16.heightPx)
        assertEquals(1080, ShareAspectFormat.FEED_4_5.widthPx)
        assertEquals(1350, ShareAspectFormat.FEED_4_5.heightPx)
        assertEquals(
            "https://github.com/yuan-desu-ultea/Y-Play/releases?utm_source=xt_card",
            XiTrueSharePictureRenderer.GET_YPLAY_URL
        )

        val cfg = XiTrueShareConfig(
            selectedStats = listOf(
                ShareStatOption.WATCH,
                ShareStatOption.STREAK,
                ShareStatOption.PLAYS,
                ShareStatOption.AUDIO_PCT,
                ShareStatOption.SCORE,
                ShareStatOption.BEST_DAY
            ),
            profileHandle = "@yuan",
            isLightTheme = true
        )
        assertEquals(3, cfg.normalizedStats().size)
        assertEquals(
            listOf(ShareStatOption.WATCH, ShareStatOption.STREAK, ShareStatOption.PLAYS),
            cfg.normalizedStats()
        )
        assertEquals("@yuan", cfg.profileHandle)
        assertTrue(cfg.isLightTheme)

        val activeSummary = XiTrueEngine.computeSummary(
            buckets = listOf(
                XiTrueStatBucket(
                    dayKey = "2026-12-16",
                    sourceCategory = "YouTube",
                    watchSeconds = 5400L,
                    audioSeconds = 1800L,
                    videoSeconds = 3600L,
                    bgSeconds = 600L,
                    tapsCount = 12,
                    playsCount = 4,
                    pausesCount = 1,
                    completedCount = 2,
                    peakHour = 21,
                    updatedAt = 1_700_000_000_000L
                )
            ),
            offlineVaultCount = 1,
            playlistsCount = 1,
            todayKey = "2026-12-16"
        )
        val bestDayCfg = cfg.copy(
            selectedStats = listOf(
                ShareStatOption.WATCH,
                ShareStatOption.BEST_DAY,
                ShareStatOption.SCORE
            )
        )
        val pairs = XiTrueSharePictureRenderer.buildStatPairs(activeSummary, bestDayCfg)
        assertEquals(3, pairs.size)
        assertEquals("Best day" to "90m", pairs[1])
        assertTrue(pairs[2].second.endsWith("pts"))
        assertEquals(ShareAspectFormat.FEED_4_5, ShareAspectFormat.valueOf("FEED_4_5"))
        assertEquals(ShareAspectFormat.FEED_4_5, XiTrueShareConfig().format)
    }

    @Test
    fun peakHourWindowAndMostActiveSummaryReflectUsage() {
        assertEquals("8 PM–10 PM", XiTrueEngine.formatHourWindow(20))
        val emptySummary = XiTrueEngine.computeSummary(
            buckets = emptyList(),
            offlineVaultCount = 0,
            playlistsCount = 0,
            todayKey = "2026-12-16"
        )
        assertTrue(emptySummary.mostActiveLine().contains("Ready to track"))

        val activeSummary = XiTrueEngine.computeSummary(
            buckets = listOf(
                XiTrueStatBucket(
                    dayKey = "2026-12-16",
                    sourceCategory = "YouTube",
                    watchSeconds = 5400L,
                    audioSeconds = 1800L,
                    videoSeconds = 3600L,
                    bgSeconds = 600L,
                    tapsCount = 12,
                    playsCount = 4,
                    pausesCount = 1,
                    completedCount = 2,
                    peakHour = 21,
                    updatedAt = 1_700_000_000_000L
                )
            ),
            offlineVaultCount = 1,
            playlistsCount = 1,
            todayKey = "2026-12-16"
        )
        val line = activeSummary.mostActiveLine()
        assertTrue(line.contains("YouTube"))
        assertTrue(line.contains("9 PM–11 PM"))
        assertTrue(line.contains("1h 30m"))
    }
}
