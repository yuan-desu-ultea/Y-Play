package com.yplay.player.data

import androidx.compose.runtime.Immutable
import java.net.URI
import java.util.Calendar
import java.util.Locale

@Immutable
data class XithruStatBucket(
    val dayKey: String,
    val sourceDomain: String,
    val watchSeconds: Long,
    val audioSeconds: Long,
    val videoSeconds: Long,
    val sessionsCount: Int,
    val completedCount: Int,
    val peakHour: Int,
    val updatedAt: Long
)

@Immutable
data class DiagnosticEntry(
    val id: String,
    val bugCode: String,
    val category: String, // "CRASH" | "FEATURE_FAIL"
    val featureArea: String, // "App" | "Extractor" | "Player" | "Downloads" | "Updates"
    val summary: String,
    val detail: String,
    val deviceJson: String,
    val createdAt: Long
)

@Immutable
data class XithruSummary(
    val totalMinutes: Long,
    val videoMinutes: Long,
    val audioMinutes: Long,
    val audioSharePct: Int,
    val todayMinutes: Long,
    val topSource: String,
    val topHour: Int,
    val peakWindowLabel: String,
    val streakDays: Int,
    val sessionsCount: Int,
    val completedCount: Int,
    val offlineVaultCount: Int,
    val playlistsCount: Int,
    val personaTitle: String,
    val personaTagline: String
) {
    fun formattedTotalTime(): String {
        val h = totalMinutes / 60L
        val m = totalMinutes % 60L
        return if (h > 0L) "${h}h ${m}m" else "${m}m"
    }
}

object XithruAnalytics {

    fun dayKeyFromMs(ms: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        return "%04d-%02d-%02d".format(
            Locale.US,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun hourOfDayFromMs(ms: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        return cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
    }

    fun normalizeSourceLabel(
        sourceUrl: String,
        extractorName: String = "",
        isLocal: Boolean = false
    ): String {
        if (isLocal) return "Local Vault"
        val host = runCatching { URI(sourceUrl.trim()).host?.lowercase().orEmpty() }.getOrElse { "" }
        return when {
            host.contains("youtu") || extractorName.contains("youtube", true) || extractorName.contains("newpipe", true) -> "YouTube"
            host.contains("instagram") || host.contains("instagr.am") -> "Instagram"
            host.contains("x.com") || host.contains("twitter") -> "X / Twitter"
            host.contains("tiktok") -> "TikTok"
            host.contains("reddit") || host.contains("redd.it") -> "Reddit"
            host.contains("pinterest") || host.contains("pin.it") -> "Pinterest"
            extractorName.isNotBlank() -> extractorName.substringBefore(':').take(20)
            host.isNotBlank() -> host.removePrefix("www.").take(24)
            else -> "Web Stream"
        }
    }

    fun peakWindowLabel(hour: Int): String = when (hour.coerceIn(0, 23)) {
        in 5..11 -> "Morning Focus"
        in 12..16 -> "Afternoon Flow"
        in 17..20 -> "Evening Wind-Down"
        else -> "Late Night Session"
    }

    fun computeSummary(
        buckets: List<XithruStatBucket>,
        offlineVaultCount: Int,
        playlistsCount: Int,
        todayKey: String = dayKeyFromMs()
    ): XithruSummary {
        var totalSec = 0L
        var videoSec = 0L
        var audioSec = 0L
        var todaySec = 0L
        var sessions = 0
        var completed = 0
        val sourceTotals = LinkedHashMap<String, Long>()
        val hourTotals = LongArray(24)
        val activeDays = HashSet<String>()

        for (b in buckets) {
            totalSec += b.watchSeconds
            videoSec += b.videoSeconds
            audioSec += b.audioSeconds
            if (b.dayKey == todayKey) todaySec += b.watchSeconds
            sessions += b.sessionsCount
            completed += b.completedCount
            if (b.watchSeconds > 0L) activeDays += b.dayKey
            sourceTotals[b.sourceDomain] = (sourceTotals[b.sourceDomain] ?: 0L) + b.watchSeconds
            val h = b.peakHour.coerceIn(0, 23)
            hourTotals[h] += b.watchSeconds
        }

        val totalMin = (totalSec / 60L).coerceAtLeast(0L)
        val videoMin = (videoSec / 60L).coerceAtLeast(0L)
        val audioMin = (audioSec / 60L).coerceAtLeast(0L)
        val todayMin = (todaySec / 60L).coerceAtLeast(0L)
        val audioPct = if (totalSec > 0L) ((audioSec * 100.0) / totalSec).toInt().coerceIn(0, 100) else 0
        val topSource = sourceTotals.entries.maxByOrNull { it.value }?.key ?: "Ready to Play"
        val topHour = hourTotals.indices.maxByOrNull { hourTotals[it] } ?: hourOfDayFromMs()
        val windowLabel = peakWindowLabel(topHour)
        val streak = computeStreakDays(activeDays, todayKey)

        val (persona, tagline) = resolvePersona(
            totalMin = totalMin,
            audioPct = audioPct,
            topHour = topHour,
            offlineVaultCount = offlineVaultCount,
            playlistsCount = playlistsCount,
            topSource = topSource
        )

        return XithruSummary(
            totalMinutes = totalMin,
            videoMinutes = videoMin,
            audioMinutes = audioMin,
            audioSharePct = audioPct,
            todayMinutes = todayMin,
            topSource = topSource,
            topHour = topHour,
            peakWindowLabel = windowLabel,
            streakDays = streak,
            sessionsCount = sessions,
            completedCount = completed,
            offlineVaultCount = offlineVaultCount,
            playlistsCount = playlistsCount,
            personaTitle = persona,
            personaTagline = tagline
        )
    }

    internal fun computeStreakDays(activeDays: Set<String>, todayKey: String): Int {
        if (activeDays.isEmpty()) return 0
        val parts = todayKey.split('-')
        if (parts.size != 3) return 0
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, parts[0].toIntOrNull() ?: return 0)
            set(Calendar.MONTH, (parts[1].toIntOrNull() ?: return 0) - 1)
            set(Calendar.DAY_OF_MONTH, parts[2].toIntOrNull() ?: return 0)
        }
        val todayStr = dayKeyFromMs(cal.timeInMillis)
        if (!activeDays.contains(todayStr)) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (streak < 365) {
            val k = dayKeyFromMs(cal.timeInMillis)
            if (!activeDays.contains(k)) break
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    private fun resolvePersona(
        totalMin: Long,
        audioPct: Int,
        topHour: Int,
        offlineVaultCount: Int,
        playlistsCount: Int,
        topSource: String
    ): Pair<String, String> = when {
        totalMin < 3L -> "Fresh Session" to "Play streams or local videos to unlock your Xithru card."
        audioPct >= 60 -> "Background Audiophile" to "Over half your playtime runs screen-off in audio mode."
        topHour >= 21 || topHour < 5 -> "Night Owl Streamer" to "Your peak playback hours light up after dark."
        offlineVaultCount >= 5 -> "Offline Collector" to "You keep a curated offline library ready without buffering."
        playlistsCount >= 4 -> "Queue Architect" to "Structured playlists power your continuous playback flow."
        topSource == "Local Vault" -> "Cinema Keeper" to "High-bitrate local playback drives most of your watch time."
        else -> "Daily Explorer" to "Balanced discovery across live streams, quick links, and queues."
    }
}
