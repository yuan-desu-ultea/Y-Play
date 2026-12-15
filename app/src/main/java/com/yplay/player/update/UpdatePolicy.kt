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
        skippedVersionCode: Long
    ): Boolean {
        if (!isHttpsUrl(manifest.apkUrl)) return false
        if (manifest.minSdk > deviceSdkInt) return false
        if (manifest.versionCode <= currentVersionCode) return false
        val isBeta = manifest.channel.equals("beta", ignoreCase = true) ||
            manifest.versionName.contains("beta", ignoreCase = true) ||
            manifest.versionName.contains("alpha", ignoreCase = true) ||
            manifest.versionName.contains("rc", ignoreCase = true)
        if (!includeBeta && isBeta) return false
        if (!manifest.mandatory && manifest.versionCode == skippedVersionCode) return false
        return true
    }

    fun parseVersionJson(rawJson: String, supportedAbis: List<String> = emptyList()): UpdateManifest? {
        val text = rawJson.trim()
        if (!text.startsWith("{")) return null
        val versionCode = readJsonLong(text, "versionCode") ?: return null
        val versionName = readJsonString(text, "versionName").orEmpty()
        var apkUrl = readJsonString(text, "apkUrl").orEmpty()
        var sha256 = readJsonString(text, "sha256").orEmpty().trim().lowercase()
        var sizeBytes = (readJsonLong(text, "sizeBytes") ?: 0L).coerceAtLeast(0L)

        // Prefer per-ABI download from optional "abiUrls": { "arm64-v8a": "https://..." } or { "arm64-v8a": { "apkUrl": "..." } }
        if (supportedAbis.isNotEmpty()) {
            for (abi in supportedAbis) {
                val abiBlock = readNestedObjectBlock(text, abi)
                val abiUrl = abiBlock?.let { blk ->
                    readJsonString(blk, "apkUrl")?.takeIf { isHttpsUrl(it) }
                        ?: readJsonString(blk, "url")?.takeIf { isHttpsUrl(it) }
                } ?: readJsonString(text, abi)?.takeIf { isHttpsUrl(it) }
                if (abiUrl != null) {
                    apkUrl = abiUrl
                    if (abiBlock != null) {
                        readJsonString(abiBlock, "sha256")?.trim()?.lowercase()?.takeIf { it.length == 64 }?.let { sha256 = it }
                        readJsonLong(abiBlock, "sizeBytes")?.takeIf { it > 0L }?.let { sizeBytes = it }
                    }
                    break
                }
            }
        }

        if (versionName.isBlank() || !isHttpsUrl(apkUrl)) return null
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
            apkUrl = apkUrl,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            minSdk = minSdk,
            mandatory = mandatory,
            notes = notes,
            releasePageUrl = releasePage
        )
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

    private fun unescapeJson(raw: String): String = raw
        .replace("\\\"", "\"")
        .replace("\\\\", "\\")
        .replace("\\/", "/")
        .replace("\\n", "\n")
}
