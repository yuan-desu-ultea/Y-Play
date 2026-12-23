package com.yplay.player.update

import java.net.URI

/**
 * Pure Kotlin update eligibility, HTTPS enforcement, ABIs selection, and version.json parsing rules.
 * Kept free of Android framework stubs so unit tests cover all edge cases directly on JVM.
 */
object UpdatePolicy {

    fun isHttpsUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true && !uri.host.isNullOrBlank()
    }

    fun isEligibleUpdate(
        manifest: UpdateManifest,
        currentVersionCode: Long,
        deviceSdkInt: Int,
        includeBeta: Boolean,
        skippedVersionCode: Long,
        allowSameVersionPackageSwitch: Boolean = false
    ): Boolean {
        if (!isHttpsUrl(manifest.apkUrl)) return false
        if (manifest.minSdk > deviceSdkInt) return false
        val versionTooOld = if (allowSameVersionPackageSwitch) {
            manifest.versionCode < currentVersionCode
        } else {
            manifest.versionCode <= currentVersionCode
        }
        if (versionTooOld) return false
        val isBeta = manifest.channel.equals("beta", ignoreCase = true) ||
            manifest.versionName.contains("beta", ignoreCase = true) ||
            manifest.versionName.contains("alpha", ignoreCase = true) ||
            manifest.versionName.contains("rc", ignoreCase = true)
        if (!includeBeta && isBeta) return false
        if (!allowSameVersionPackageSwitch && !manifest.mandatory && manifest.versionCode == skippedVersionCode) return false
        return true
    }

    fun parseVersionJson(rawJson: String, supportedAbis: List<String> = emptyList()): UpdateManifest? {
        val text = rawJson.trimStart('\uFEFF').trim()
        if (!text.startsWith("{")) return null
        val versionCode = readJsonLong(text, "versionCode") ?: return null
        val versionName = readJsonString(text, "versionName").orEmpty()
        val topApkUrl = readJsonString(text, "apkUrl").orEmpty()
        val topSha256 = readJsonString(text, "sha256").orEmpty().trim().lowercase()
        val topSizeBytes = (readJsonLong(text, "sizeBytes") ?: 0L).coerceAtLeast(0L)

        var smallVariant: UpdateApkVariant? = null
        // Match first supported non-universal ABI from "abiUrls": { "arm64-v8a": "https://..." } or { "arm64-v8a": { "apkUrl": "..." } }
        if (supportedAbis.isNotEmpty()) {
            for (abi in supportedAbis) {
                val abiBlock = readNestedObjectBlock(text, abi)
                val abiUrl = abiBlock?.let { blk ->
                    readJsonString(blk, "apkUrl")?.takeIf { isHttpsUrl(it) }
                        ?: readJsonString(blk, "url")?.takeIf { isHttpsUrl(it) }
                } ?: readJsonString(text, abi)?.takeIf { isHttpsUrl(it) }
                if (abiUrl != null) {
                    val isUni = abi.equals("universal", ignoreCase = true)
                    // Never inherit universal SHA-256/sizeBytes onto a distinct ABI URL when metadata isn't inside abiBlock
                    val abiSha = when {
                        abiBlock != null -> readJsonString(abiBlock, "sha256")?.trim()?.lowercase()
                            ?.takeIf { it.length == 64 }.orEmpty()
                        abiUrl == topApkUrl -> topSha256
                        else -> ""
                    }
                    val abiSize = when {
                        abiBlock != null -> (readJsonLong(abiBlock, "sizeBytes") ?: 0L).coerceAtLeast(0L)
                        abiUrl == topApkUrl -> topSizeBytes
                        else -> 0L
                    }
                    smallVariant = UpdateApkVariant(
                        isUniversal = isUni,
                        label = if (isUni) "Universal" else "Small ($abi)",
                        abiTag = abi,
                        apkUrl = abiUrl,
                        sha256 = abiSha,
                        sizeBytes = abiSize,
                        recommended = !isUni
                    )
                    break
                }
            }
        }

        val topLooksSingleAbi = isHttpsUrl(topApkUrl) && supportedAbis.any { abi ->
            !abi.equals("universal", ignoreCase = true) && topApkUrl.contains(abi, ignoreCase = true)
        } && !topApkUrl.contains("universal", ignoreCase = true)

        val universalVariant = if (isHttpsUrl(topApkUrl) && !topLooksSingleAbi) {
            UpdateApkVariant(
                isUniversal = true,
                label = "Universal",
                abiTag = "universal",
                apkUrl = topApkUrl,
                sha256 = topSha256,
                sizeBytes = topSizeBytes,
                recommended = smallVariant == null
            )
        } else {
            val uniBlock = readNestedObjectBlock(text, "universal")
            val uniUrl = uniBlock?.let { blk ->
                readJsonString(blk, "apkUrl")?.takeIf { isHttpsUrl(it) }
                    ?: readJsonString(blk, "url")?.takeIf { isHttpsUrl(it) }
            } ?: readJsonString(text, "universal")?.takeIf { isHttpsUrl(it) }
            uniUrl?.let { uUrl ->
                val uSha = uniBlock?.let {
                    readJsonString(it, "sha256")?.trim()?.lowercase()?.takeIf { s -> s.length == 64 }
                }.orEmpty()
                val uSize = uniBlock?.let { (readJsonLong(it, "sizeBytes") ?: 0L).coerceAtLeast(0L) } ?: 0L
                UpdateApkVariant(
                    isUniversal = true,
                    label = "Universal",
                    abiTag = "universal",
                    apkUrl = uUrl,
                    sha256 = uSha,
                    sizeBytes = uSize,
                    recommended = smallVariant == null
                )
            }
        }

        val variants = buildList {
            if (smallVariant != null) add(smallVariant)
            if (universalVariant != null && universalVariant.apkUrl != smallVariant?.apkUrl) {
                add(universalVariant)
            }
        }
        val primaryVariant = variants.firstOrNull() ?: if (isHttpsUrl(topApkUrl)) {
            UpdateApkVariant(
                isUniversal = !topLooksSingleAbi,
                label = if (topLooksSingleAbi) "Small" else "Universal",
                abiTag = if (topLooksSingleAbi) "small" else "universal",
                apkUrl = topApkUrl,
                sha256 = topSha256,
                sizeBytes = topSizeBytes,
                recommended = true
            )
        } else {
            return null
        }

        if (versionName.isBlank() || !isHttpsUrl(primaryVariant.apkUrl)) return null
        val channel = readJsonString(text, "channel")?.lowercase()?.takeIf { it.isNotBlank() } ?: "stable"
        val minSdk = (readJsonLong(text, "minSdk") ?: 29L).toInt().coerceAtLeast(21)
        val mandatory = readJsonBoolean(text, "mandatory") ?: false
        val releasePage = readJsonString(text, "releasePageUrl")
            ?.takeIf { isHttpsUrl(it) }
            ?: UpdateManifest.DEFAULT_RELEASES_PAGE
        val notes = readJsonStringArray(text, "notes")
        return UpdateManifest(
            channel = channel,
            versionName = versionName,
            versionCode = versionCode,
            apkUrl = primaryVariant.apkUrl,
            sha256 = primaryVariant.sha256,
            sizeBytes = primaryVariant.sizeBytes,
            minSdk = minSdk,
            mandatory = mandatory,
            notes = notes,
            releasePageUrl = releasePage,
            packageVariants = if (variants.isNotEmpty()) variants else listOf(primaryVariant),
            selectedVariantAbi = primaryVariant.abiTag
        )
    }

    /**
     * Resolves distinct (smallAbiIdx, universalIdx) inside a release asset list so users can pick
     * either the smaller device-specific package or the universal all-ABI APK directly in-app.
     */
    fun pickVariantAssetIndices(assetNames: List<String>, supportedAbis: List<String>): Pair<Int, Int> {
        if (assetNames.isEmpty()) return -1 to -1
        var smallIdx = -1
        for (abi in supportedAbis) {
            if (abi.equals("universal", ignoreCase = true)) continue
            val norm = abi.lowercase()
            val idx = assetNames.indexOfFirst { name ->
                name.endsWith(".apk", ignoreCase = true) &&
                    name.contains(norm, ignoreCase = true) &&
                    !name.contains("universal", ignoreCase = true)
            }
            if (idx >= 0) {
                smallIdx = idx
                break
            }
        }
        val universalIdx = assetNames.indexOfFirst {
            it.endsWith(".apk", ignoreCase = true) && it.contains("universal", ignoreCase = true)
        }.let { explicit ->
            if (explicit >= 0) explicit
            else if (smallIdx < 0) assetNames.indexOfFirst { it.endsWith(".apk", ignoreCase = true) }
            else -1
        }
        return smallIdx to universalIdx
    }

    fun extractSha256FromText(text: String, assetName: String = ""): String {
        if (text.isBlank()) return ""
        val lines = text.lines()
        if (assetName.isNotBlank()) {
            val matchLine = lines.firstOrNull { it.contains(assetName, ignoreCase = true) }
            if (matchLine != null) {
                Regex("""\b([a-fA-F0-9]{64})\b""").find(matchLine)?.groupValues?.get(1)?.let {
                    return it.lowercase()
                }
            }
        }
        val labeled = Regex("""sha-?256\s*[:=]\s*([a-fA-F0-9]{64})""", RegexOption.IGNORE_CASE).find(text)
        return labeled?.groupValues?.get(1)?.lowercase().orEmpty()
    }

    fun pickPreferredApkIndex(assetNames: List<String>, supportedAbis: List<String>): Int {
        if (assetNames.isEmpty()) return -1
        for (abi in supportedAbis) {
            val norm = abi.lowercase()
            val idx = assetNames.indexOfFirst { name ->
                name.endsWith(".apk", ignoreCase = true) && name.contains(norm, ignoreCase = true)
            }
            if (idx >= 0) return idx
        }
        val universalIdx = assetNames.indexOfFirst {
            it.endsWith(".apk", ignoreCase = true) && it.contains("universal", ignoreCase = true)
        }
        if (universalIdx >= 0) return universalIdx
        return assetNames.indexOfFirst { it.endsWith(".apk", ignoreCase = true) }
    }

    private fun readNestedObjectBlock(json: String, key: String): String? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*\{([^}]*)\}""", RegexOption.IGNORE_CASE).find(json)
        return m?.groupValues?.getOrNull(1)
    }

    private fun readJsonString(json: String, key: String): String? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(json) ?: return null
        return unescapeJson(m.groupValues[1])
    }

    private fun readJsonLong(json: String, key: String): Long? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*(\d+)""").find(json) ?: return null
        return m.groupValues[1].toLongOrNull()
    }

    private fun readJsonBoolean(json: String, key: String): Boolean? {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*(true|false)""", RegexOption.IGNORE_CASE).find(json)
            ?: return null
        return m.groupValues[1].equals("true", ignoreCase = true)
    }

    private fun readJsonStringArray(json: String, key: String): List<String> {
        val m = Regex(""""${Regex.escape(key)}"\s*:\s*\[(.*?)]""", RegexOption.DOT_MATCHES_ALL).find(json)
            ?: return emptyList()
        val inner = m.groupValues[1]
        return Regex(""""((?:[^"\\]|\\.)*)"""").findAll(inner)
            .map { unescapeJson(it.groupValues[1]).trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    private fun unescapeJson(raw: String): String =
        Regex("""\\(u[0-9a-fA-F]{4}|["\\/bfnrt])""").replace(raw) { m ->
            when (val esc = m.groupValues[1]) {
                "\"" -> "\""
                "\\" -> "\\"
                "/" -> "/"
                "b" -> "\b"
                "f" -> "\u000C"
                "n" -> "\n"
                "r" -> "\r"
                "t" -> "\t"
                else -> esc.substring(1).toInt(16).toChar().toString()
            }
        }
}
