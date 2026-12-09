package com.yplay.player.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckUtilsTest {

    @Test
    fun compareVersionsFollowsSemVerAndBetaOrdering() {
        assertTrue(ReleaseUpdateChecker.compareVersions("1.2.11", "1.2.11-beta") > 0)
        assertTrue(ReleaseUpdateChecker.compareVersions("1.2.12-beta", "1.2.11") > 0)
        assertTrue(ReleaseUpdateChecker.compareVersions("v1.2.11-beta.2", "1.2.11-beta.1") > 0)
        assertEquals(0, ReleaseUpdateChecker.compareVersions("v1.2.11-beta", "1.2.11-beta"))
    }

    @Test
    fun selectBestReleaseFiltersPrereleasesWhenBetaOptOut() {
        val candidates = listOf(
            ReleaseCandidate(
                tagName = "v1.2.11-beta",
                version = "1.2.11-beta",
                name = "v1.2.11 Beta",
                prerelease = true,
                htmlUrl = "https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.11-beta",
                publishedAt = "2026-12-09T10:00:00Z",
                notes = "Beta release",
                repo = "yuan-desu-ultea/Y-Play"
            ),
            ReleaseCandidate(
                tagName = "v1.2.10",
                version = "1.2.10",
                name = "v1.2.10",
                prerelease = false,
                htmlUrl = "https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.10",
                publishedAt = "2026-12-08T10:00:00Z",
                notes = "Stable release",
                repo = "yuan-desu-ultea/Y-Play"
            )
        )

        val betaOptIn = ReleaseUpdateChecker.selectBestRelease(candidates, "1.2.11-beta", includeBeta = true)
        assertEquals("1.2.11-beta", betaOptIn.latestVersion)
        assertFalse(betaOptIn.hasUpdate)
        assertTrue(betaOptIn.isPrerelease)

        val stableOnly = ReleaseUpdateChecker.selectBestRelease(candidates, "1.2.11-beta", includeBeta = false)
        assertEquals("1.2.10", stableOnly.latestVersion)
        assertFalse(stableOnly.hasUpdate)
        assertFalse(stableOnly.isPrerelease)

        val olderCurrentBetaOptIn = ReleaseUpdateChecker.selectBestRelease(candidates, "1.2.10", includeBeta = true)
        assertEquals("1.2.11-beta", olderCurrentBetaOptIn.latestVersion)
        assertTrue(olderCurrentBetaOptIn.hasUpdate)
    }
}
