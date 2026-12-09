package com.yplay.player.server

import com.yplay.player.BuildConfig
import com.yplay.player.extractor.OkHttpDownloader
import com.yplay.player.playback.optSafeString
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class ReleaseSemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String
)

data class ReleaseCandidate(
    val tagName: String,
    val version: String,
    val name: String,
    val prerelease: Boolean,
    val htmlUrl: String,
    val publishedAt: String,
    val notes: String,
    val repo: String
)

data class ReleaseCheckOutcome(
    val ok: Boolean,
    val currentVersion: String,
    val includeBeta: Boolean,
    val hasUpdate: Boolean,
    val latestVersion: String,
    val tagName: String,
    val isPrerelease: Boolean,
    val releaseUrl: String,
    val releasesPageUrl: String,
    val publishedAt: String,
    val notes: String,
    val repo: String,
    val message: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ok", ok)
        put("currentVersion", currentVersion)
        put("includeBeta", includeBeta)
        put("hasUpdate", hasUpdate)
        put("latestVersion", latestVersion)
        put("tagName", tagName)
        put("isPrerelease", isPrerelease)
        put("releaseUrl", releaseUrl)
        put("releasesPageUrl", releasesPageUrl)
        put("publishedAt", publishedAt)
        put("notes", notes)
        put("repo", repo)
        put("message", message)
    }
}

object ReleaseUpdateChecker {
    private val REPO_SOURCES = listOf(
        "yuan-desu-ultea/Y-Play" to "https://github.com/yuan-desu-ultea/Y-Play/releases",
        "yuan-desu-ultea/Y-Play-v2" to "https://github.com/yuan-desu-ultea/Y-Play-v2/releases"
    )

    private val SEMVER_RE = Regex("^v?(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-([0-9A-Za-z.-]+))?(?:\\+.*)?$")

    fun parseSemVer(raw: String): ReleaseSemVer? {
        val m = SEMVER_RE.matchEntire(raw.trim()) ?: return null
        val major = m.groupValues[1].toIntOrNull() ?: return null
        val minor = m.groupValues[2].toIntOrNull() ?: return null
        val patch = m.groupValues[3].ifBlank { "0" }.toIntOrNull() ?: 0
        val pre = m.groupValues[4].trim().lowercase()
        return ReleaseSemVer(major, minor, patch, pre)
    }

    fun compareVersions(a: String, b: String): Int {
        val va = parseSemVer(a)
        val vb = parseSemVer(b)
        if (va == null && vb == null) return a.trim().compareTo(b.trim(), ignoreCase = true)
        if (va == null) return -1
        if (vb == null) return 1
        if (va.major != vb.major) return va.major.compareTo(vb.major)
        if (va.minor != vb.minor) return va.minor.compareTo(vb.minor)
        if (va.patch != vb.patch) return va.patch.compareTo(vb.patch)
        // SemVer 2.0: stable release has higher precedence than pre-release of same tuple.
        if (va.preRelease.isEmpty() && vb.preRelease.isEmpty()) return 0
        if (va.preRelease.isEmpty()) return 1
        if (vb.preRelease.isEmpty()) return -1
        return comparePreRelease(va.preRelease, vb.preRelease)
    }

    private fun comparePreRelease(a: String, b: String): Int {
        val pa = a.split('.')
        val pb = b.split('.')
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            if (i >= pa.size) return -1
            if (i >= pb.size) return 1
            val sa = pa[i]
            val sb = pb[i]
            val na = sa.toIntOrNull()
            val nb = sb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1
                nb != null -> 1
                else -> sa.compareTo(sb, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun selectBestRelease(
        candidates: List<ReleaseCandidate>,
        currentVersion: String,
        includeBeta: Boolean,
        fallbackPageUrl: String = REPO_SOURCES.first().second,
        fallbackRepo: String = REPO_SOURCES.first().first
    ): ReleaseCheckOutcome {
        val eligible = candidates.filter { candidate ->
            if (!includeBeta && candidate.prerelease) return@filter false
            parseSemVer(candidate.version) != null
        }
        val best = eligible.maxWithOrNull { x, y ->
            compareVersions(x.version, y.version)
        }
        if (best == null) {
            val msg = if (!includeBeta) {
                "No stable release published yet. Enable Join Open Beta to track beta builds."
            } else {
                "No public releases found right now."
            }
            return ReleaseCheckOutcome(
                ok = true,
                currentVersion = currentVersion,
                includeBeta = includeBeta,
                hasUpdate = false,
                latestVersion = "",
                tagName = "",
                isPrerelease = false,
                releaseUrl = fallbackPageUrl,
                releasesPageUrl = fallbackPageUrl,
                publishedAt = "",
                notes = "",
                repo = fallbackRepo,
                message = msg
            )
        }

        val hasUpdate = compareVersions(best.version, currentVersion) > 0
        val label = if (best.prerelease) "Open Beta" else "Stable"
        val msg = if (hasUpdate) {
            "Update available: v${best.version} ($label)"
        } else {
            "Up to date on v$currentVersion ($label)"
        }
        return ReleaseCheckOutcome(
            ok = true,
            currentVersion = currentVersion,
            includeBeta = includeBeta,
            hasUpdate = hasUpdate,
            latestVersion = best.version,
            tagName = best.tagName,
            isPrerelease = best.prerelease,
            releaseUrl = best.htmlUrl.ifBlank { fallbackPageUrl },
            releasesPageUrl = fallbackPageUrl,
            publishedAt = best.publishedAt,
            notes = best.notes,
            repo = best.repo,
            message = msg
        )
    }

    fun parseReleasesJson(rawJson: String, repoLabel: String): List<ReleaseCandidate> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = JSONArray(trimmed)
        val out = ArrayList<ReleaseCandidate>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optBoolean("draft", false)) continue
            val tag = obj.optSafeString("tag_name")
            if (tag.isBlank()) continue
            val version = tag.removePrefix("v").removePrefix("V").trim()
            val htmlUrl = obj.optSafeString("html_url")
            val isPre = obj.optBoolean("prerelease", false) ||
                version.contains("-beta", ignoreCase = true) ||
                version.contains("-alpha", ignoreCase = true) ||
                version.contains("-rc", ignoreCase = true)
            val body = obj.optSafeString("body")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(360)
            out += ReleaseCandidate(
                tagName = tag,
                version = version,
                name = obj.optSafeString("name"),
                prerelease = isPre,
                htmlUrl = htmlUrl,
                publishedAt = obj.optSafeString("published_at"),
                notes = body,
                repo = repoLabel
            )
        }
        return out
    }

    fun checkLatest(
        includeBeta: Boolean,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): ReleaseCheckOutcome {
        var lastError = "Unable to reach GitHub releases right now."
        for ((repoSlug, releasesPage) in REPO_SOURCES) {
            val apiUrl = "https://api.github.com/repos/$repoSlug/releases?per_page=10"
            val req = Request.Builder()
                .url(apiUrl)
                .get()
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "YPlay-Android/$currentVersion")
                .build()
            val responseBody = runCatching {
                OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        lastError = "GitHub releases returned HTTP ${resp.code}"
                        null
                    } else {
                        text
                    }
                }
            }.getOrElse { err ->
                lastError = err.message ?: lastError
                null
            }
            if (responseBody != null) {
                val parsed = runCatching { parseReleasesJson(responseBody, repoSlug) }.getOrNull()
                if (parsed != null) {
                    return selectBestRelease(
                        candidates = parsed,
                        currentVersion = currentVersion,
                        includeBeta = includeBeta,
                        fallbackPageUrl = releasesPage,
                        fallbackRepo = repoSlug
                    )
                }
            }
        }
        return ReleaseCheckOutcome(
            ok = false,
            currentVersion = currentVersion,
            includeBeta = includeBeta,
            hasUpdate = false,
            latestVersion = "",
            tagName = "",
            isPrerelease = false,
            releaseUrl = REPO_SOURCES.first().second,
            releasesPageUrl = REPO_SOURCES.first().second,
            publishedAt = "",
            notes = "",
            repo = REPO_SOURCES.first().first,
            message = lastError
        )
    }
}
