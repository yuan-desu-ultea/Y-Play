package com.yplay.player.data

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 8-tier XiTrue rank ladder (Wood -> Silver -> Platinum -> Gold -> Emerald -> Diamond -> Ruby -> Crimson).
 * 1 audible hour watched = 10 points (1 point = 360 audible seconds).
 * Muted/silent playback earns 0 points; task rewards apply once per title; rank never drops.
 */
enum class XiTrueRank(
    val displayName: String,
    val minScore: Int,
    val watchTargetHours: Int,
    val taskPoints: Int,
    val unlockLabel: String,
    val skinId: String,
    val mainColorHex: Long,
    val darkColorHex: Long,
    val lightColorHex: Long,
    val symbolLabel: String
) {
    WOOD(
        displayName = "Wood",
        minScore = 0,
        watchTargetHours = 0,
        taskPoints = 0,
        unlockLabel = "Leaf badge & walnut card",
        skinId = "wood",
        mainColorHex = 0xFFE3A56FL,
        darkColorHex = 0xFF8A4A22L,
        lightColorHex = 0xFFFFD9AEL,
        symbolLabel = "Leaf"
    ),
    SILVER(
        displayName = "Silver",
        minScore = 200,
        watchTargetHours = 10,
        taskPoints = 25,
        unlockLabel = "Moon badge & sterling XT card",
        skinId = "silver",
        mainColorHex = 0xFFB9C2CDL,
        darkColorHex = 0xFF6F7A89L,
        lightColorHex = 0xFFF4F7FBL,
        symbolLabel = "Moon"
    ),
    PLATINUM(
        displayName = "Platinum",
        minScore = 600,
        watchTargetHours = 30,
        taskPoints = 50,
        unlockLabel = "Bolt badge & ice HUD accent",
        skinId = "platinum",
        mainColorHex = 0xFF7FBEF5L,
        darkColorHex = 0xFF3A6FC4L,
        lightColorHex = 0xFFD5EFFFL,
        symbolLabel = "Bolt"
    ),
    GOLD(
        displayName = "Gold",
        minScore = 1350,
        watchTargetHours = 75,
        taskPoints = 75,
        unlockLabel = "Crown badge & warm shimmer aura",
        skinId = "gold",
        mainColorHex = 0xFFFFC43DL,
        darkColorHex = 0xFFE08600L,
        lightColorHex = 0xFFFFF0A6L,
        symbolLabel = "Crown"
    ),
    EMERALD(
        displayName = "Emerald",
        minScore = 2500,
        watchTargetHours = 150,
        taskPoints = 100,
        unlockLabel = "Clover octagon badge & emerald glow",
        skinId = "emerald",
        mainColorHex = 0xFF2FD589L,
        darkColorHex = 0xFF047A4CL,
        lightColorHex = 0xFFB6FFDBL,
        symbolLabel = "Clover"
    ),
    DIAMOND(
        displayName = "Diamond",
        minScore = 4600,
        watchTargetHours = 300,
        taskPoints = 150,
        unlockLabel = "Brilliant sparkle badge & ice prism",
        skinId = "diamond",
        mainColorHex = 0xFFD4E8FBL,
        darkColorHex = 0xFF8FB4DAL,
        lightColorHex = 0xFFFFFFFFL,
        symbolLabel = "Sparkle"
    ),
    RUBY(
        displayName = "Ruby",
        minScore = 8400,
        watchTargetHours = 600,
        taskPoints = 200,
        unlockLabel = "Oval heart badge & ruby signature",
        skinId = "ruby",
        mainColorHex = 0xFFFF4D82L,
        darkColorHex = 0xFFC4003FL,
        lightColorHex = 0xFFFFB8D0L,
        symbolLabel = "Heart"
    ),
    CRIMSON(
        displayName = "Crimson",
        minScore = 13600,
        watchTargetHours = 1000,
        taskPoints = 300,
        unlockLabel = "Crimson flame crest & ember aura",
        skinId = "crimson",
        mainColorHex = 0xFFE0182DL,
        darkColorHex = 0xFF5C0008L,
        lightColorHex = 0xFFFF8A6BL,
        symbolLabel = "Flame"
    );

    companion object {
        fun forScore(score: Int): XiTrueRank = forPoints(score, 0)

        fun forPoints(points: Int, minRankOrdinal: Int = 0): XiTrueRank {
            val scoreRank = entries.lastOrNull { points >= it.minScore } ?: WOOD
            val floorOrd = minRankOrdinal.coerceIn(0, entries.lastIndex)
            return if (scoreRank.ordinal >= floorOrd) scoreRank else entries[floorOrd]
        }

        fun fromNameOrLegacy(raw: String?): XiTrueRank {
            val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return when (clean) {
                "wood", "obsidian_holo" -> WOOD
                "silver", "carmine_foil" -> SILVER
                "platinum", "noir_line" -> PLATINUM
                "gold", "crimson_mesh" -> GOLD
                "emerald" -> EMERALD
                "diamond", "royal_sigil" -> DIAMOND
                "ruby", "ruby_core" -> RUBY
                "crimson", "purple ruby", "purple_ruby" -> CRIMSON
                else -> entries.firstOrNull {
                    it.displayName.equals(clean, ignoreCase = true) ||
                        it.skinId.equals(clean, ignoreCase = true)
                } ?: WOOD
            }
        }
    }
}

enum class XiTrueActionType {
    VIDEO_PLAYED,
    SEARCH,
    PLAYLIST_CREATED,
    SHARE_XT,
    PIP,
    STREAM_LINK,
    EQ,
    AB_LOOP,
    FRAME_CAPTURE
}

enum class XtTaskRule {
    VIDEOS_MIN,
    STREAK_MIN,
    PLAYLISTS_MIN,
    SEARCH_USED,
    PIP_USED,
    STREAM_LINK_USED,
    EQ_USED,
    AB_LOOP_USED,
    FRAME_CAPTURE_USED,
    SHARE_XT
}

@Immutable
data class XtTaskSpec(
    val taskKey: String,
    val rank: XiTrueRank,
    val title: String,
    val subtitle: String,
    val points: Int,
    val rule: XtTaskRule,
    val targetValue: Int = 1
)

@Immutable
data class XtRankTaskProgress(
    val spec: XtTaskSpec,
    val currentValue: Int,
    val completed: Boolean
)

@Immutable
data class XiTrueProfileSnapshot(
    val lifetimeAudibleSeconds: Long = 0L,
    val lifetimePeakPoints: Int = 0,
    val highestRankOrdinal: Int = 0,
    val memberSinceMs: Long = 0L,
    val videosPlayedTotal: Int = 0,
    val searchesTotal: Int = 0,
    val playlistsCreatedTotal: Int = 0,
    val usedPip: Boolean = false,
    val usedStreamLink: Boolean = false,
    val usedEq: Boolean = false,
    val usedAbLoop: Boolean = false,
    val usedFrameCapture: Boolean = false,
    val completedTaskKeys: Set<String> = emptySet(),
    val completedTaskPointsTotal: Int = 0
)

@Immutable
data class XiTrueStatBucket(
    val dayKey: String,
    val sourceCategory: String,
    val watchSeconds: Long,
    val audioSeconds: Long,
    val videoSeconds: Long,
    val bgSeconds: Long,
    val tapsCount: Int,
    val playsCount: Int,
    val pausesCount: Int,
    val completedCount: Int,
    val peakHour: Int,
    val updatedAt: Long
)

@Immutable
data class XiTrueSourceShare(
    val sourceName: String,
    val watchSeconds: Long,
    val percent: Int
)

@Immutable
data class XiTrueDailyRecord(
    val dayKey: String,
    val watchSeconds: Long,
    val audioSeconds: Long,
    val videoSeconds: Long,
    val topSource: String
)

@Immutable
data class XiTrueSavedCard(
    val cardId: String,
    val ownerName: String,
    val rankName: String,
    val rankScore: Int,
    val payloadJson: String,
    val issuedAtMs: Long,
    val savedAtMs: Long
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
data class XiTrueSummary(
    val totalWatchSeconds: Long,
    val audioSeconds: Long,
    val videoSeconds: Long,
    val backgroundSeconds: Long,
    val todayWatchSeconds: Long,
    val tapsCount: Int,
    val playsCount: Int,
    val pausesCount: Int,
    val completedCount: Int,
    val activeDaysCount: Int,
    val streakDays: Int,
    val longestStreakDays: Int,
    val firstActiveDayKey: String,
    val topSource: String,
    val topHour: Int,
    val sourceShares: List<XiTrueSourceShare>,
    val offlineVaultCount: Int,
    val playlistsCount: Int,
    val bestDayKey: String,
    val bestDaySeconds: Long,
    val avgMinutesPerActiveDay: Long,
    val points: Int,
    val rankScore: Int,
    val watchPoints: Int,
    val taskPoints: Int,
    val audibleSeconds: Long,
    val videosCount: Int,
    val memberSinceMs: Long,
    val rank: XiTrueRank,
    val nextRank: XiTrueRank?,
    val rankProgress: Float,
    val personaTitle: String,
    val unlockedRewards: List<String>,
    val currentRankBadgesCompleted: Int,
    val currentRankTasksTotal: Int,
    val currentRankTasks: List<XtRankTaskProgress>,
    val nextRankTasks: List<XtRankTaskProgress>,
    val completedTaskKeys: Set<String>
) {
    val totalSeconds: Long get() = totalWatchSeconds
    val totalMinutes: Long get() = totalWatchSeconds / 60L
    val rankProgressFraction: Float get() = rankProgress
    val audioMinutes: Long get() = audioSeconds / 60L
    val videoMinutes: Long get() = videoSeconds / 60L
    val backgroundMinutes: Long get() = backgroundSeconds / 60L
    val todayMinutes: Long get() = todayWatchSeconds / 60L
    val bestDayMinutes: Long get() = bestDaySeconds / 60L
    val audioSharePct: Int
        get() = if (totalWatchSeconds > 0L) ((audioSeconds * 100.0) / totalWatchSeconds.toDouble()).roundToInt().coerceIn(0, 100) else 0
    val videoSharePct: Int
        get() = if (totalWatchSeconds > 0L) (100 - audioSharePct).coerceIn(0, 100) else 0
    val bgSharePct: Int
        get() = if (totalWatchSeconds > 0L) ((backgroundSeconds * 100.0) / totalWatchSeconds.toDouble()).roundToInt().coerceIn(0, 100) else 0

    fun formattedTotalTime(): String {
        val hrs = totalWatchSeconds / 3600L
        val mins = (totalWatchSeconds % 3600L) / 60L
        return if (hrs > 0L) "${hrs}h ${mins}m" else "${mins}m"
    }

    fun formattedHoursDecimal(): String =
        String.format(Locale.US, "%.1fh", totalWatchSeconds / 3600.0)

    fun formattedBestDayHoursAndMinutes(): String {
        if (bestDaySeconds <= 0L) return "0m"
        val hrs = bestDaySeconds / 3600L
        val mins = (bestDaySeconds % 3600L) / 60L
        return if (hrs > 0L) "${hrs}h ${mins}m" else "${mins}m"
    }

    fun formattedSinceMonthYear(): String {
        val ms = memberSinceMs.takeIf { it > 0L } ?: return run {
            val d = runCatching { LocalDate.parse(firstActiveDayKey) }.getOrNull() ?: LocalDate.now()
            "${d.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${d.year}"
        }
        val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        return "${d.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${d.year}"
    }

    fun mostActiveLine(): String {
        if (totalWatchSeconds <= 0L) return "Ready to track your listening rhythm"
        val window = XiTrueEngine.formatHourWindow(topHour)
        val bestMode = if (audioSharePct >= 55) "Audio-first" else "Video-first"
        return "$window · $bestMode on $topSource · ${formattedTotalTime()}"
    }
}

object XiTrueEngine {
    private val dayFmt: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    const val SECONDS_PER_POINT = 360L // 1 hour (3600s) watched = 10 pts

    val ALL_TASKS: List<XtTaskSpec> = listOf(
        // Wood (0 pts/task — onboarding checklist)
        XtTaskSpec("WOOD_FIRST_VIDEO", XiTrueRank.WOOD, "First video", "Start playing your first video or stream", 0, XtTaskRule.VIDEOS_MIN, 1),
        XtTaskSpec("WOOD_FIRST_SEARCH", XiTrueRank.WOOD, "First search", "Search media in AUNIX", 0, XtTaskRule.SEARCH_USED, 1),
        XtTaskSpec("WOOD_FIRST_PLAYLIST", XiTrueRank.WOOD, "First playlist", "Create or import a playlist", 0, XtTaskRule.PLAYLISTS_MIN, 1),
        XtTaskSpec("WOOD_SHARE_XT", XiTrueRank.WOOD, "Share XT", "Share your XT Card once at Wood", 0, XtTaskRule.SHARE_XT, 1),

        // Silver (25 pts/task)
        XtTaskSpec("SILVER_STREAK_3", XiTrueRank.SILVER, "3-day streak", "Watch or listen cleanly 3 days in a row", 25, XtTaskRule.STREAK_MIN, 3),
        XtTaskSpec("SILVER_VIDEOS_10", XiTrueRank.SILVER, "10 videos", "Play 10 total videos or streams", 25, XtTaskRule.VIDEOS_MIN, 10),
        XtTaskSpec("SILVER_PIP", XiTrueRank.SILVER, "PiP mode", "Enter Picture-in-Picture playback", 25, XtTaskRule.PIP_USED, 1),
        XtTaskSpec("SILVER_SHARE_XT", XiTrueRank.SILVER, "Share XT", "Share your XT Card for Silver", 25, XtTaskRule.SHARE_XT, 1),

        // Platinum (50 pts/task)
        XtTaskSpec("PLATINUM_STREAK_5", XiTrueRank.PLATINUM, "5-day streak", "Keep a 5-day streak active", 50, XtTaskRule.STREAK_MIN, 5),
        XtTaskSpec("PLATINUM_VIDEOS_25", XiTrueRank.PLATINUM, "25 videos", "Play 25 total videos or streams", 50, XtTaskRule.VIDEOS_MIN, 25),
        XtTaskSpec("PLATINUM_STREAM_LINK", XiTrueRank.PLATINUM, "Stream link", "Resolve & play a remote stream URL", 50, XtTaskRule.STREAM_LINK_USED, 1),
        XtTaskSpec("PLATINUM_SHARE_XT", XiTrueRank.PLATINUM, "Share XT", "Share your XT Card for Platinum", 50, XtTaskRule.SHARE_XT, 1),

        // Gold (75 pts/task)
        XtTaskSpec("GOLD_STREAK_7", XiTrueRank.GOLD, "7-day streak", "Keep a 7-day streak active", 75, XtTaskRule.STREAK_MIN, 7),
        XtTaskSpec("GOLD_VIDEOS_60", XiTrueRank.GOLD, "60 videos", "Play 60 total videos or streams", 75, XtTaskRule.VIDEOS_MIN, 60),
        XtTaskSpec("GOLD_EQ", XiTrueRank.GOLD, "6-band EQ", "Tune sound with the equalizer", 75, XtTaskRule.EQ_USED, 1),
        XtTaskSpec("GOLD_SHARE_XT", XiTrueRank.GOLD, "Share XT", "Share your XT Card for Gold", 75, XtTaskRule.SHARE_XT, 1),

        // Emerald (100 pts/task)
        XtTaskSpec("EMERALD_STREAK_14", XiTrueRank.EMERALD, "14-day streak", "Keep a 14-day streak active", 100, XtTaskRule.STREAK_MIN, 14),
        XtTaskSpec("EMERALD_VIDEOS_120", XiTrueRank.EMERALD, "120 videos", "Play 120 total videos or streams", 100, XtTaskRule.VIDEOS_MIN, 120),
        XtTaskSpec("EMERALD_AB_LOOP", XiTrueRank.EMERALD, "A-B loop", "Repeat a section using A-B loop", 100, XtTaskRule.AB_LOOP_USED, 1),
        XtTaskSpec("EMERALD_SHARE_XT", XiTrueRank.EMERALD, "Share XT", "Share your XT Card for Emerald", 100, XtTaskRule.SHARE_XT, 1),

        // Diamond (150 pts/task)
        XtTaskSpec("DIAMOND_STREAK_30", XiTrueRank.DIAMOND, "30-day streak", "Keep a 30-day streak active", 150, XtTaskRule.STREAK_MIN, 30),
        XtTaskSpec("DIAMOND_VIDEOS_250", XiTrueRank.DIAMOND, "250 videos", "Play 250 total videos or streams", 150, XtTaskRule.VIDEOS_MIN, 250),
        XtTaskSpec("DIAMOND_FRAME_CAPTURE", XiTrueRank.DIAMOND, "Frame capture", "Save a frame shot from playback", 150, XtTaskRule.FRAME_CAPTURE_USED, 1),
        XtTaskSpec("DIAMOND_SHARE_XT", XiTrueRank.DIAMOND, "Share XT", "Share your XT Card for Diamond", 150, XtTaskRule.SHARE_XT, 1),

        // Ruby (200 pts/task)
        XtTaskSpec("RUBY_STREAK_60", XiTrueRank.RUBY, "60-day streak", "Keep a 60-day streak active", 200, XtTaskRule.STREAK_MIN, 60),
        XtTaskSpec("RUBY_VIDEOS_500", XiTrueRank.RUBY, "500 videos", "Play 500 total videos or streams", 200, XtTaskRule.VIDEOS_MIN, 500),
        XtTaskSpec("RUBY_PLAYLISTS_10", XiTrueRank.RUBY, "10 playlists", "Create or import 10 playlists", 200, XtTaskRule.PLAYLISTS_MIN, 10),
        XtTaskSpec("RUBY_SHARE_XT", XiTrueRank.RUBY, "Share XT", "Share your XT Card for Ruby", 200, XtTaskRule.SHARE_XT, 1),

        // Crimson (300 pts/task)
        XtTaskSpec("CRIMSON_STREAK_100", XiTrueRank.CRIMSON, "100-day streak", "Keep a 100-day streak active", 300, XtTaskRule.STREAK_MIN, 100),
        XtTaskSpec("CRIMSON_VIDEOS_1000", XiTrueRank.CRIMSON, "1000 videos", "Play 1000 total videos or streams", 300, XtTaskRule.VIDEOS_MIN, 1000),
        XtTaskSpec("CRIMSON_PLAYLISTS_25", XiTrueRank.CRIMSON, "25 playlists", "Create or import 25 playlists", 300, XtTaskRule.PLAYLISTS_MIN, 25),
        XtTaskSpec("CRIMSON_SHARE_XT", XiTrueRank.CRIMSON, "Share XT", "Share your XT Card for Crimson", 300, XtTaskRule.SHARE_XT, 1)
    )

    val TASKS_BY_RANK: Map<XiTrueRank, List<XtTaskSpec>> = ALL_TASKS.groupBy { it.rank }

    fun watchPointsForSeconds(audibleSeconds: Long): Int =
        ((audibleSeconds.coerceAtLeast(0L) * 10L) / 3600L).toInt()

    fun tasksForRank(rank: XiTrueRank): List<XtTaskSpec> = TASKS_BY_RANK[rank].orEmpty()

    fun dayKeyFromMs(epochMs: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(dayFmt)
    }

    fun previousDayKey(dayKey: String): String {
        return runCatching { LocalDate.parse(dayKey, dayFmt).minusDays(1L).format(dayFmt) }.getOrDefault(dayKey)
    }

    fun hourOfDayFromMs(epochMs: Long = System.currentTimeMillis()): Int {
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).hour
    }

    fun formatHourWindow(hour: Int): String {
        val start = hour.coerceIn(0, 23)
        val end = (start + 2) % 24
        fun fmt(h: Int): String {
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            val amPm = if (h < 12) "AM" else "PM"
            return "$h12 $amPm"
        }
        return "${fmt(start)}–${fmt(end)}"
    }

    fun normalizeSourceLabel(sourceUrl: String, extractorName: String = "", isLocal: Boolean = false): String {
        if (isLocal || sourceUrl.startsWith("content://") || sourceUrl.startsWith("file://")) return "Local Vault"
        val cleanEx = extractorName.trim()
        if (cleanEx.isNotBlank() && !cleanEx.equals("unknown", true) && !cleanEx.equals("generic", true)) {
            if (cleanEx.contains("youtube", true)) return "YouTube"
            if (cleanEx.contains("instagram", true)) return "Instagram"
            if (cleanEx.contains("tiktok", true)) return "TikTok"
            if (cleanEx.contains("twitter", true) || cleanEx.equals("x", true)) return "X / Twitter"
            if (cleanEx.contains("reddit", true)) return "Reddit"
            if (cleanEx.contains("pinterest", true)) return "Pinterest"
            return cleanEx
        }
        val host = runCatching {
            java.net.URI(sourceUrl).host.orEmpty().lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
        }.getOrDefault("")
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
            host.contains("instagram.com") || host.contains("instagr.am") -> "Instagram"
            host.contains("twitter.com") || host.contains("x.com") -> "X / Twitter"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("reddit.com") || host.contains("redd.it") -> "Reddit"
            host.contains("pinterest.") || host.contains("pin.it") -> "Pinterest"
            host.isNotBlank() -> host
            else -> "Web Stream"
        }
    }

    fun computeRankScore(audibleSeconds: Long, taskPoints: Int): Int {
        return watchPointsForSeconds(audibleSeconds) + taskPoints.coerceAtLeast(0)
    }

    fun computeRank(audibleSeconds: Long, taskPoints: Int, minRankOrdinal: Int = 0): XiTrueRank {
        return XiTrueRank.forPoints(computeRankScore(audibleSeconds, taskPoints), minRankOrdinal)
    }

    private fun currentTaskValue(
        spec: XtTaskSpec,
        profile: XiTrueProfileSnapshot?,
        bestStreak: Int,
        videosTotal: Int,
        playlistsTotal: Int,
        searchesTotal: Int
    ): Int {
        return when (spec.rule) {
            XtTaskRule.VIDEOS_MIN -> videosTotal
            XtTaskRule.STREAK_MIN -> bestStreak
            XtTaskRule.PLAYLISTS_MIN -> playlistsTotal
            XtTaskRule.SEARCH_USED -> if (searchesTotal > 0 || (profile?.completedTaskKeys?.contains(spec.taskKey) == true)) 1 else 0
            XtTaskRule.PIP_USED -> if (profile?.usedPip == true) 1 else 0
            XtTaskRule.STREAM_LINK_USED -> if (profile?.usedStreamLink == true) 1 else 0
            XtTaskRule.EQ_USED -> if (profile?.usedEq == true) 1 else 0
            XtTaskRule.AB_LOOP_USED -> if (profile?.usedAbLoop == true) 1 else 0
            XtTaskRule.FRAME_CAPTURE_USED -> if (profile?.usedFrameCapture == true) 1 else 0
            XtTaskRule.SHARE_XT -> if (profile?.completedTaskKeys?.contains(spec.taskKey) == true) 1 else 0
        }
    }

    fun evaluateTaskList(
        rank: XiTrueRank,
        profile: XiTrueProfileSnapshot?,
        bestStreak: Int,
        videosTotal: Int,
        playlistsTotal: Int,
        searchesTotal: Int
    ): List<XtRankTaskProgress> {
        val completedKeys = profile?.completedTaskKeys.orEmpty()
        return tasksForRank(rank).map { spec ->
            val raw = currentTaskValue(spec, profile, bestStreak, videosTotal, playlistsTotal, searchesTotal)
            val isDone = completedKeys.contains(spec.taskKey) ||
                (spec.rule != XtTaskRule.SHARE_XT && rank == XiTrueRank.WOOD && raw >= spec.targetValue)
            XtRankTaskProgress(
                spec = spec,
                currentValue = raw.coerceAtMost(spec.targetValue),
                completed = isDone
            )
        }
    }

    fun computeSummary(
        buckets: List<XiTrueStatBucket>,
        offlineVaultCount: Int = 0,
        playlistsCount: Int = 0,
        todayKey: String = dayKeyFromMs(),
        profileState: XiTrueProfileSnapshot? = null
    ): XiTrueSummary {
        var bucketWatch = 0L
        var audio = 0L
        var video = 0L
        var bg = 0L
        var today = 0L
        var taps = 0
        var plays = 0
        var pauses = 0
        var completed = 0
        var earliestEpoch = Long.MAX_VALUE
        val activeDays = HashSet<String>()
        val perSource = HashMap<String, Long>()
        val perHour = HashMap<Int, Long>()
        val perDayWatch = HashMap<String, Long>()

        for (b in buckets) {
            bucketWatch += b.watchSeconds.coerceAtLeast(0L)
            audio += b.audioSeconds.coerceAtLeast(0L)
            video += b.videoSeconds.coerceAtLeast(0L)
            bg += b.bgSeconds.coerceAtLeast(0L)
            if (b.dayKey == todayKey) today += b.watchSeconds.coerceAtLeast(0L)
            taps += b.tapsCount.coerceAtLeast(0)
            plays += b.playsCount.coerceAtLeast(0)
            pauses += b.pausesCount.coerceAtLeast(0)
            completed += b.completedCount.coerceAtLeast(0)
            if (b.updatedAt in 1L until earliestEpoch) earliestEpoch = b.updatedAt
            if (b.watchSeconds > 0L) {
                activeDays.add(b.dayKey)
                perSource[b.sourceCategory] = (perSource[b.sourceCategory] ?: 0L) + b.watchSeconds
                val hr = b.peakHour.coerceIn(0, 23)
                perHour[hr] = (perHour[hr] ?: 0L) + b.watchSeconds
                perDayWatch[b.dayKey] = (perDayWatch[b.dayKey] ?: 0L) + b.watchSeconds
            }
        }

        // Single source of truth: derive total, today, best day, streak & heatmap from daily watch records
        val totalWatchSec = perDayWatch.values.sum()
        val audibleSec = totalWatchSec
        val totalWatchPoints = watchPointsForSeconds(audibleSec)
        val taskPts = profileState?.completedTaskPointsTotal ?: 0
        val points = maxOf(totalWatchPoints + taskPts, profileState?.lifetimePeakPoints ?: 0)
        val rank = XiTrueRank.forPoints(points, minRankOrdinal = profileState?.highestRankOrdinal ?: 0)
        val nextRank = XiTrueRank.entries.getOrNull(rank.ordinal + 1)
        val progress = if (nextRank == null) {
            1f
        } else {
            val span = (nextRank.minScore - rank.minScore).coerceAtLeast(1)
            ((points - rank.minScore).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

        val topSource = perSource.entries.maxByOrNull { it.value }?.key ?: "AUNIX"
        val topHour = perHour.entries.maxByOrNull { it.value }?.key ?: 20
        val shares = perSource.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { (name, sec) ->
                val pct = if (bucketWatch > 0L) ((sec * 100.0) / bucketWatch.toDouble()).roundToInt().coerceIn(1, 100) else 0
                XiTrueSourceShare(name, sec, pct)
            }

        val streak = computeStreakDays(activeDays, todayKey)
        val longest = computeLongestStreakDays(activeDays).coerceAtLeast(streak)
        val firstDay = activeDays.minOrNull() ?: todayKey
        val bestDayEntry = perDayWatch.entries.maxByOrNull { it.value }
        val avgMinutes = if (activeDays.isNotEmpty()) ((totalWatchSec / 60L) / activeDays.size.toLong()) else 0L
        val audioPct = if (totalWatchSec > 0L) ((audio * 100.0) / totalWatchSec.toDouble()).roundToInt() else 0
        val videosTotal = maxOf(plays, profileState?.videosPlayedTotal ?: 0)
        val playlistsTotal = maxOf(profileState?.playlistsCreatedTotal ?: 0, 0)
        val searchesTotal = profileState?.searchesTotal ?: 0

        val curTasks = evaluateTaskList(rank, profileState, longest, videosTotal, playlistsTotal, searchesTotal)
        val curDone = curTasks.count { it.completed }
        val targetNextTasks = if (nextRank != null) {
            evaluateTaskList(nextRank, profileState, longest, videosTotal, playlistsTotal, searchesTotal)
        } else curTasks

        val persona = when {
            totalWatchSec < 60L -> "Fresh Starter"
            audioPct >= 65 && bg >= totalWatchSec / 4 -> "Background Audiophile"
            audioPct >= 60 -> "Sonic Minimalist"
            streak >= 14 -> "Relentless Rhythm"
            shares.firstOrNull()?.sourceName == "Local Vault" -> "Offline Archivist"
            topHour >= 22 || topHour < 4 -> "Night Owl Streamer"
            else -> "Daily Explorer"
        }

        val unlocked = XiTrueRank.entries
            .filter { it.ordinal <= rank.ordinal }
            .map { "${it.displayName} — ${it.unlockLabel}" }

        val memberSinceMs = profileState?.memberSinceMs ?: 0L
        val resolvedSince = when {
            memberSinceMs > 0L -> memberSinceMs
            earliestEpoch < Long.MAX_VALUE -> earliestEpoch
            else -> runCatching { LocalDate.parse(firstDay).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(System.currentTimeMillis())
        }

        return XiTrueSummary(
            totalWatchSeconds = totalWatchSec,
            audioSeconds = audio,
            videoSeconds = video,
            backgroundSeconds = bg,
            todayWatchSeconds = today,
            tapsCount = taps,
            playsCount = plays,
            pausesCount = pauses,
            completedCount = completed,
            activeDaysCount = activeDays.size,
            streakDays = streak,
            longestStreakDays = longest,
            firstActiveDayKey = firstDay,
            topSource = topSource,
            topHour = topHour,
            sourceShares = shares,
            offlineVaultCount = offlineVaultCount,
            playlistsCount = playlistsCount,
            bestDayKey = bestDayEntry?.key ?: todayKey,
            bestDaySeconds = bestDayEntry?.value ?: 0L,
            avgMinutesPerActiveDay = avgMinutes,
            points = points,
            rankScore = points,
            watchPoints = totalWatchPoints,
            taskPoints = taskPts,
            audibleSeconds = audibleSec,
            videosCount = videosTotal,
            memberSinceMs = resolvedSince,
            rank = rank,
            nextRank = nextRank,
            rankProgress = progress,
            personaTitle = persona,
            unlockedRewards = unlocked,
            currentRankBadgesCompleted = curDone,
            currentRankTasksTotal = 4,
            currentRankTasks = curTasks,
            nextRankTasks = targetNextTasks,
            completedTaskKeys = profileState?.completedTaskKeys.orEmpty()
        )
    }

    @Immutable
    data class XtAchievement(
        val id: String,
        val title: String,
        val detail: String,
        val progressLabel: String,
        val unlocked: Boolean
    )

    @Immutable
    data class XtNextTierBenefit(
        val nextRankName: String,
        val nextTierNumber: Int,
        val pointsRemaining: Int,
        val nextTargetPoints: Int,
        val watchTargetHours: Int,
        val perks: List<String>
    )

    @Immutable
    data class XtTierMission(
        val title: String,
        val detail: String,
        val currentLabel: String,
        val pointsReward: Int,
        val completed: Boolean
    )

    fun nextTierMissionsFor(summary: XiTrueSummary): List<XtTierMission> {
        val tasks = summary.nextRankTasks
        return tasks.map { prog ->
            val targetStr = if (prog.spec.targetValue > 1) "${prog.currentValue} / ${prog.spec.targetValue}" else if (prog.completed) "Done" else "Pending"
            XtTierMission(
                title = prog.spec.title,
                detail = prog.spec.subtitle,
                currentLabel = targetStr,
                pointsReward = prog.spec.points,
                completed = prog.completed
            )
        }
    }

    fun computeAchievements(summary: XiTrueSummary): List<XtAchievement> {
        val allDone = summary.completedTaskKeys
        return listOf(
            XtAchievement(
                id = "first_video",
                title = "First Spark",
                detail = "Play your first video or stream",
                progressLabel = if (summary.videosCount >= 1) "Unlocked" else "0 / 1 video",
                unlocked = summary.videosCount >= 1 || allDone.contains("WOOD_FIRST_VIDEO")
            ),
            XtAchievement(
                id = "watch_10h",
                title = "Silver Stride",
                detail = "Watch or listen for 10 audible hours",
                progressLabel = if (summary.audibleSeconds >= 36_000L) "Unlocked" else "${summary.audibleSeconds / 3600L}h / 10h",
                unlocked = summary.audibleSeconds >= 36_000L
            ),
            XtAchievement(
                id = "streak_7",
                title = "Weekly Rhythm",
                detail = "Hit a 7-day active playback streak",
                progressLabel = if (summary.longestStreakDays >= 7) "Unlocked" else "${summary.longestStreakDays} / 7 days",
                unlocked = summary.longestStreakDays >= 7
            ),
            XtAchievement(
                id = "task_master",
                title = "Task Collector",
                detail = "Unlock ${summary.currentRankBadgesCompleted}/4 current rank badges",
                progressLabel = "${summary.completedTaskKeys.size} / ${ALL_TASKS.size} tasks",
                unlocked = summary.completedTaskKeys.size >= 4
            )
        )
    }

    fun nextTierBenefitsFor(summary: XiTrueSummary): XtNextTierBenefit? {
        val next = summary.nextRank ?: return null
        val left = (next.minScore - summary.points).coerceAtLeast(1)
        val perks = listOf(
            "${next.displayName} ${next.symbolLabel} badge & animated card skin",
            "+${next.taskPoints} pts per ${next.displayName} mission (${next.watchTargetHours}h watch target)",
            "${next.displayName} watch heatmap & PNG share card tint"
        )
        return XtNextTierBenefit(
            nextRankName = next.displayName,
            nextTierNumber = next.ordinal + 1,
            pointsRemaining = left,
            nextTargetPoints = next.minScore,
            watchTargetHours = next.watchTargetHours,
            perks = perks
        )
    }

    @Immutable
    data class XtHeatmapCell(
        val dayKey: String,
        val watchMinutes: Long,
        val level: Int,
        val isFuture: Boolean,
        val isToday: Boolean
    )

    @Immutable
    data class XtHeatmapGrid(
        val columns: List<List<XtHeatmapCell>>, // columns[week][0..6 Monday..Sunday]
        val startDateLabel: String,
        val endDateLabel: String,
        val maxDayMinutes: Long
    )

    /**
     * Builds a watch activity matrix starting from the join date (with a minimum of 5 weeks)
     * using the exact same daily watch records as total, best day, and streak.
     */
    fun buildHeatmapGrid(
        buckets: List<XiTrueStatBucket>,
        weeks: Int = 34,
        todayKey: String = dayKeyFromMs(),
        joinDateMs: Long = 0L
    ): XtHeatmapGrid {
        val perDaySec = HashMap<String, Long>()
        for (b in buckets) {
            if (b.watchSeconds > 0L) {
                perDaySec[b.dayKey] = (perDaySec[b.dayKey] ?: 0L) + b.watchSeconds
            }
        }
        val today = runCatching { LocalDate.parse(todayKey, dayFmt) }.getOrNull() ?: LocalDate.now()
        val endDowIdx = (today.dayOfWeek.value - 1).coerceIn(0, 6) // Mon=0..Sun=6
        val currentWeekMonday = today.minusDays(endDowIdx.toLong())

        val earliestBucketDay = perDaySec.keys.minOfOrNull { k ->
            runCatching { LocalDate.parse(k, dayFmt) }.getOrDefault(today)
        }
        val joinLocalDate = if (joinDateMs > 0L) {
            Instant.ofEpochMilli(joinDateMs).atZone(ZoneId.systemDefault()).toLocalDate()
        } else null
        val startRef = listOfNotNull(earliestBucketDay, joinLocalDate).minOrNull() ?: today
        val startDowIdx = (startRef.dayOfWeek.value - 1).coerceIn(0, 6)
        val joinMonday = startRef.minusDays(startDowIdx.toLong())
        val weeksFromJoin = (java.time.temporal.ChronoUnit.WEEKS.between(joinMonday, currentWeekMonday).toInt() + 1)
            .coerceIn(weeks.coerceAtLeast(5), 52)
        val firstMonday = currentWeekMonday.minusWeeks((weeksFromJoin - 1).toLong())
        val maxMin = perDaySec.values.maxOfOrNull { it / 60L }?.coerceAtLeast(1L) ?: 1L

        val cols = ArrayList<List<XtHeatmapCell>>(weeksFromJoin)
        val shortFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

        for (w in 0 until weeksFromJoin) {
            val rowCells = ArrayList<XtHeatmapCell>(7)
            val weekStart = firstMonday.plusWeeks(w.toLong())
            for (d in 0 until 7) {
                val date = weekStart.plusDays(d.toLong())
                val key = date.format(dayFmt)
                val sec = perDaySec[key] ?: 0L
                val min = sec / 60L
                val isFuture = date.isAfter(today)
                val level = when {
                    isFuture || sec <= 0L -> 0
                    min >= 90L || (maxMin >= 20L && min >= (maxMin * 3L) / 4L) -> 4
                    min >= 45L || (maxMin >= 15L && min >= maxMin / 2L) -> 3
                    min >= 15L || (maxMin >= 8L && min >= maxMin / 4L) -> 2
                    else -> 1
                }
                rowCells += XtHeatmapCell(
                    dayKey = key,
                    watchMinutes = min,
                    level = level,
                    isFuture = isFuture,
                    isToday = key == todayKey
                )
            }
            cols += rowCells
        }

        return XtHeatmapGrid(
            columns = cols,
            startDateLabel = firstMonday.format(shortFmt),
            endDateLabel = today.format(shortFmt),
            maxDayMinutes = maxMin
        )
    }

    fun buildRecentDailyRecords(
        buckets: List<XiTrueStatBucket>,
        maxDays: Int = 14
    ): List<XiTrueDailyRecord> {
        val grouped = buckets.groupBy { it.dayKey }
        return grouped.entries
            .sortedByDescending { it.key }
            .take(maxDays)
            .map { (day, list) ->
                val watch = list.sumOf { it.watchSeconds.coerceAtLeast(0L) }
                val audio = list.sumOf { it.audioSeconds.coerceAtLeast(0L) }
                val video = list.sumOf { it.videoSeconds.coerceAtLeast(0L) }
                val topSrc = list.groupBy { it.sourceCategory }
                    .maxByOrNull { e -> e.value.sumOf { it.watchSeconds } }
                    ?.key ?: "AUNIX"
                XiTrueDailyRecord(
                    dayKey = day,
                    watchSeconds = watch,
                    audioSeconds = audio,
                    videoSeconds = video,
                    topSource = topSrc
                )
            }
    }

    fun computeStreakDays(activeDayKeys: Set<String>, todayKey: String): Int {
        if (activeDayKeys.isEmpty()) return 0
        var cursor = if (activeDayKeys.contains(todayKey)) todayKey else previousDayKey(todayKey)
        if (!activeDayKeys.contains(cursor)) return 0
        var count = 0
        while (activeDayKeys.contains(cursor)) {
            count++
            val prev = previousDayKey(cursor)
            if (prev == cursor) break
            cursor = prev
        }
        return count
    }

    fun computeLongestStreakDays(activeDayKeys: Set<String>): Int {
        if (activeDayKeys.isEmpty()) return 0
        val sortedDates = activeDayKeys.mapNotNull { runCatching { LocalDate.parse(it, dayFmt) }.getOrNull() }
            .distinct()
            .sorted()
        if (sortedDates.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until sortedDates.size) {
            if (sortedDates[i] == sortedDates[i - 1].plusDays(1L)) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
        }
        return best
    }
}
