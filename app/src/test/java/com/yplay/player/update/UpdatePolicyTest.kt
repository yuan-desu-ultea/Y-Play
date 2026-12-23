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
        // Regression check: flat abiUrls entry must NOT inherit universal sha256 or universal sizeBytes
        assertEquals("", pickedArm64?.sha256)
        assertEquals(0L, pickedArm64?.sizeBytes)
        assertEquals(2, pickedArm64?.packageVariants?.size)
        assertEquals("arm64-v8a", pickedArm64?.preferredVariant(UpdatePackageChoice.SMALL)?.abiTag)
        assertEquals("https://example.com/universal.apk", pickedArm64?.preferredVariant(UpdatePackageChoice.UNIVERSAL)?.apkUrl)
    }

    @Test
    fun nestedAbiBlockPreservesPerVariantMetadataAndSameVersionSwitchEligibility() {
        val raw = """
            {
              "channel": "beta",
              "versionName": "1.3.5-BETA",
              "versionCode": 10,
              "apkUrl": "https://example.com/yplay-v1.3.5-BETA-universal-release-signed.apk",
              "sha256": "${"b".repeat(64)}",
              "sizeBytes": 212000000,
              "minSdk": 29,
              "abiUrls": {
                "arm64-v8a": {
                  "apkUrl": "https://example.com/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk",
                  "sha256": "${"c".repeat(64)}",
                  "sizeBytes": 66700000
                }
              }
            }
        """.trimIndent()
        val parsed = UpdatePolicy.parseVersionJson(raw, listOf("arm64-v8a", "armeabi-v7a"))
        assertNotNull(parsed)
        val variants = parsed!!.resolvedVariants()
        assertEquals(2, variants.size)
        assertFalse(variants[0].isUniversal)
        assertTrue(variants[0].recommended)
        assertEquals(66700000L, variants[0].sizeBytes)
        assertEquals("c".repeat(64), variants[0].sha256)

        assertTrue(variants[1].isUniversal)
        assertEquals(212000000L, variants[1].sizeBytes)
        assertEquals("b".repeat(64), variants[1].sha256)

        val switched = parsed.withSelectedVariant(variants[1])
        assertEquals(variants[1].apkUrl, switched.apkUrl)
        assertEquals(2, switched.resolvedVariants().size)

        val (smallIdx, universalIdx) = UpdatePolicy.pickVariantAssetIndices(
            listOf(
                "yplay-v1.3.5-BETA-armeabi-v7a-release-signed.apk",
                "yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk",
                "yplay-v1.3.5-BETA-universal-release-signed.apk"
            ),
            listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(1, smallIdx)
        assertEquals(2, universalIdx)

        // Normal update blocks same versionCode, while explicit package switcher permits same versionCode
        assertFalse(
            UpdatePolicy.isEligibleUpdate(
                manifest = parsed,
                currentVersionCode = 10L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L,
                allowSameVersionPackageSwitch = false
            )
        )
        assertTrue(
            UpdatePolicy.isEligibleUpdate(
                manifest = parsed,
                currentVersionCode = 10L,
                deviceSdkInt = 31,
                includeBeta = true,
                skippedVersionCode = -1L,
                allowSameVersionPackageSwitch = true
            )
        )
    }

    @Test
    fun parseVersionJson_stripsLeadingUtf8Bom() {
        val raw = "\uFEFF" + """
            {
              "versionCode": 17,
              "versionName": "1.7.2-Stable",
              "channel": "stable",
              "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.7.2-Stable/app.apk",
              "sha256": "${"b".repeat(64)}",
              "sizeBytes": 1000,
              "notes": ["Silky carousel", "Exact back stack"]
            }
        """.trimIndent()
        val parsed = UpdatePolicy.parseVersionJson(raw)
        assertNotNull(parsed)
        assertEquals(17L, parsed?.versionCode)
        assertEquals("1.7.2-Stable", parsed?.versionName)
        assertEquals(2, parsed?.notes?.size)
    }

    @Test
    fun parseVersionJson_decodesUnicodeEscapesWithoutCorruptingLiteralBackslashes() {
        val raw = """
            {
              "versionCode": 17,
              "versionName": "1.7.2-Stable",
              "channel": "stable",
              "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.7.2-Stable/app.apk",
              "sha256": "${"b".repeat(64)}",
              "sizeBytes": 1000,
              "notes": [
                "Decluttered Settings \u0026 Home",
                "HTML \u003cstrong\u003eok\u003c/strong\u003e and literal \\u0026"
              ]
            }
        """.trimIndent()
        val parsed = UpdatePolicy.parseVersionJson(raw)
        assertNotNull(parsed)
        assertEquals("Decluttered Settings & Home", parsed?.notes?.get(0))
        assertEquals("HTML <strong>ok</strong> and literal \\u0026", parsed?.notes?.get(1))
    }
}
