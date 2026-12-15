package com.yplay.player.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {

    private fun manifest(
        channel: String = "beta",
        versionName: String = "1.2.12-beta",
        versionCode: Long = 5L,
        apkUrl: String = "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.2.12-beta/app.apk",
        minSdk: Int = 29,
        mandatory: Boolean = false
    ) = UpdateManifest(
        channel = channel,
        versionName = versionName,
        versionCode = versionCode,
        apkUrl = apkUrl,
        sha256 = "a".repeat(64),
        sizeBytes = 19_300_000L,
        minSdk = minSdk,
        mandatory = mandatory,
        notes = listOf("Faster start")
    )

    @Test
    fun enforcesHttpsVersionCodeMinSdkBetaFilterAndSkipLogic() {
        val beta = manifest()

        // HTTP rejected even if versionCode is higher
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta.copy(apkUrl = "http://example.com/app.apk"),
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L
            )
        )

        // Compare by versionCode, not versionName
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta.copy(versionCode = 4L, versionName = "9.9.9"),
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L
            )
        )

        // Stable channel excludes beta builds
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta,
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = false,
                skippedVersionCode = -1L
            )
        )

        // Respects skip version unless mandatory
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta,
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = 5L
            )
        )
        assertTrue(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta.copy(mandatory = true),
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = 5L
            )
        )

        // MinSdk enforced
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta.copy(minSdk = 33),
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L
            )
        )

        // Eligible beta build passes cleanly
        assertTrue(
            UpdatePolicy.isEligibleUpdate(
                manifest = beta,
                currentVersionCode = 4L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L
            )
        )
    }

    @Test
    fun parsesVersionJsonAndPicksAbiApk() {
        val raw = """
            {
              "channel": "beta",
              "versionName": "1.2.12-beta",
              "versionCode": 13,
              "apkUrl": "https://example.com/Y-Play-1.2.12-beta.apk",
              "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
              "sizeBytes": 19300000,
              "minSdk": 29,
              "mandatory": false,
              "notes": ["Faster start for links", "Better TikTok detection"]
            }
        """.trimIndent()
        val parsed = UpdatePolicy.parseVersionJson(raw)
        assertNotNull(parsed)
        assertEquals(13L, parsed!!.versionCode)
        assertEquals("beta", parsed.channel)
        assertEquals(2, parsed.notes.size)
        assertEquals("Faster start for links", parsed.notes[0])

        assertNull(UpdatePolicy.parseVersionJson(raw.replace("https://", "http://")))

        val assets = listOf(
            "yplay-v1.2.12-beta-armeabi-v7a-release-signed.apk",
            "yplay-v1.2.12-beta-arm64-v8a-release-signed.apk",
            "yplay-v1.2.12-beta-universal-release-signed.apk"
        )
        assertEquals(1, UpdatePolicy.pickPreferredApkIndex(assets, listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals(2, UpdatePolicy.pickPreferredApkIndex(assets, listOf("x86_64")))

        val abiRaw = """
            {
              "channel": "beta",
              "versionName": "1.3.0-BETA",
              "versionCode": 9,
              "apkUrl": "https://example.com/universal.apk",
              "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
              "sizeBytes": 20000000,
              "minSdk": 29,
              "abiUrls": {
                "arm64-v8a": "https://example.com/arm64.apk"
              }
            }
        """.trimIndent()
        val pickedArm64 = UpdatePolicy.parseVersionJson(abiRaw, listOf("arm64-v8a"))
        assertEquals("https://example.com/arm64.apk", pickedArm64?.apkUrl)
    }
}
