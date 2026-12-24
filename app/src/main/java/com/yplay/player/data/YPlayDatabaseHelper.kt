package com.yplay.player.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Immutable
data class MediaItemRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val sourceUrl: String,
    val resolvedUrl: String = "",
    val thumbUrl: String = "",
    val mimeType: String = "",
    val durationSec: Long = 0L,
    val isLocal: Boolean = false,
    val folder: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class WatchProgressRecord(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val sourceUrl: String,
    val thumbUrl: String = "",
    val positionMs: Long,
    val durationMs: Long,
    val isLocal: Boolean,
    val isLive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class RecentStreamRecord(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val extractorName: String,
    val thumbUrl: String = "",
    val durationSec: Long = 0L,
    val isLive: Boolean = false,
    val playedAt: Long = System.currentTimeMillis()
)

@Immutable
data class PlaylistRecord(
    val id: String,
    val name: String,
    val sourceUrl: String = "",
    val itemCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class PlaylistEntryRecord(
    val playlistId: String,
    val position: Int,
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val sourceUrl: String,
    val thumbUrl: String = "",
    val durationSec: Long = 0L,
    val isLocal: Boolean = false
)

@Immutable
data class ExtensionRepoRecord(
    val url: String,
    val name: String,
    val description: String = "",
    val enabled: Boolean = true,
    val itemsJson: String = "[]",
    val syncedAt: Long = 0L
) {
    fun itemCount(): Int = runCatching { JSONArray(itemsJson).length() }.getOrDefault(0)
}

class YPlayDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS media_items (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                source_url TEXT NOT NULL DEFAULT '',
                resolved_url TEXT NOT NULL DEFAULT '',
                thumb_url TEXT NOT NULL DEFAULT '',
                mime_type TEXT NOT NULL DEFAULT '',
                duration_sec INTEGER NOT NULL DEFAULT 0,
                is_local INTEGER NOT NULL DEFAULT 0,
                folder TEXT NOT NULL DEFAULT '',
                width INTEGER NOT NULL DEFAULT 0,
                height INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS watch_progress (
                media_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                source_url TEXT NOT NULL,
                thumb_url TEXT NOT NULL DEFAULT '',
                position_ms INTEGER NOT NULL DEFAULT 0,
                duration_ms INTEGER NOT NULL DEFAULT 0,
                is_local INTEGER NOT NULL DEFAULT 0,
                is_live INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS recent_streams (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                source_url TEXT NOT NULL,
                extractor_name TEXT NOT NULL DEFAULT '',
                thumb_url TEXT NOT NULL DEFAULT '',
                duration_sec INTEGER NOT NULL DEFAULT 0,
                is_live INTEGER NOT NULL DEFAULT 0,
                played_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                source_url TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist_entries (
                playlist_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                media_id TEXT NOT NULL,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                source_url TEXT NOT NULL,
                thumb_url TEXT NOT NULL DEFAULT '',
                duration_sec INTEGER NOT NULL DEFAULT 0,
                is_local INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (playlist_id, position)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                searched_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS extension_repos (
                url TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                enabled INTEGER NOT NULL DEFAULT 1,
                items_json TEXT NOT NULL DEFAULT '[]',
                synced_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_counters (
                day_key TEXT NOT NULL,
                source_category TEXT NOT NULL,
                watch_seconds INTEGER NOT NULL DEFAULT 0,
                audio_seconds INTEGER NOT NULL DEFAULT 0,
                video_seconds INTEGER NOT NULL DEFAULT 0,
                bg_seconds INTEGER NOT NULL DEFAULT 0,
                taps_count INTEGER NOT NULL DEFAULT 0,
                plays_count INTEGER NOT NULL DEFAULT 0,
                pauses_count INTEGER NOT NULL DEFAULT 0,
                completed_count INTEGER NOT NULL DEFAULT 0,
                peak_hour INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (day_key, source_category)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_burned_cards (
                card_id TEXT PRIMARY KEY,
                burned_at_epoch_ms INTEGER NOT NULL DEFAULT 0,
                expiry_epoch_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_saved_cards (
                card_id TEXT PRIMARY KEY,
                owner_name TEXT NOT NULL,
                rank_name TEXT NOT NULL,
                rank_score INTEGER NOT NULL DEFAULT 0,
                payload_json TEXT NOT NULL,
                issued_at_ms INTEGER NOT NULL DEFAULT 0,
                saved_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_clock_guard (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                max_epoch_ms INTEGER NOT NULL DEFAULT 0,
                max_elapsed_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_profile_state (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                lifetime_audible_seconds INTEGER NOT NULL DEFAULT 0,
                lifetime_peak_points INTEGER NOT NULL DEFAULT 0,
                highest_rank_ordinal INTEGER NOT NULL DEFAULT 0,
                member_since_ms INTEGER NOT NULL DEFAULT 0,
                videos_played_total INTEGER NOT NULL DEFAULT 0,
                searches_total INTEGER NOT NULL DEFAULT 0,
                playlists_created_total INTEGER NOT NULL DEFAULT 0,
                used_pip INTEGER NOT NULL DEFAULT 0,
                used_stream_link INTEGER NOT NULL DEFAULT 0,
                used_eq INTEGER NOT NULL DEFAULT 0,
                used_ab_loop INTEGER NOT NULL DEFAULT 0,
                used_frame_capture INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS xitrue_completed_tasks (
                task_key TEXT PRIMARY KEY,
                rank_ordinal INTEGER NOT NULL,
                points INTEGER NOT NULL DEFAULT 0,
                completed_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS yplay_diag (
                id TEXT PRIMARY KEY,
                bug_code TEXT NOT NULL,
                category TEXT NOT NULL,
                feature_area TEXT NOT NULL,
                summary TEXT NOT NULL,
                detail TEXT NOT NULL DEFAULT '',
                device_json TEXT NOT NULL DEFAULT '{}',
                created_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS twins_dismissed_suggestions (
                url_norm TEXT PRIMARY KEY,
                dismissed_at_ms INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        seedDefaultPlaylistsIfEmpty(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
        if (oldVersion < 3) {
            runCatching {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO xitrue_counters
                    (day_key, source_category, watch_seconds, audio_seconds, video_seconds, bg_seconds, taps_count, plays_count, pauses_count, completed_count, peak_hour, updated_at)
                    SELECT day_key, source_domain, watch_seconds, audio_seconds, video_seconds, 0, sessions_count, sessions_count, 0, completed_count, peak_hour, updated_at
                    FROM xithru_stats
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS xithru_stats")
            }
        }
        if (oldVersion < 4) {
            runCatching {
                val now = System.currentTimeMillis()
                var sumWatch = 0L
                var sumPlays = 0
                var minTs = now
                db.rawQuery(
                    "SELECT COALESCE(SUM(watch_seconds),0), COALESCE(SUM(plays_count),0), COALESCE(MIN(NULLIF(updated_at,0)), ?) FROM xitrue_counters",
                    arrayOf(now.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        sumWatch = c.getLong(0).coerceAtLeast(0L)
                        sumPlays = c.getInt(1).coerceAtLeast(0)
                        minTs = c.getLong(2).takeIf { it > 0L } ?: now
                    }
                }
                val searchCnt = db.rawQuery("SELECT COUNT(*) FROM search_history", null).use { c ->
                    if (c.moveToFirst()) c.getInt(0) else 0
                }
                val userPlaylists = db.rawQuery(
                    "SELECT COUNT(*) FROM playlists WHERE id NOT IN ('pl_favorites', 'pl_watch_later')",
                    null
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                val baselinePts = XiTrueEngine.watchPointsForSeconds(sumWatch)
                val baselineRank = XiTrueRank.forPoints(baselinePts).ordinal
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO xitrue_profile_state
                    (id, lifetime_audible_seconds, lifetime_peak_points, highest_rank_ordinal, member_since_ms, videos_played_total, searches_total, playlists_created_total, updated_at)
                    VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(sumWatch, baselinePts, baselineRank, minTs, sumPlays, searchCnt, userPlaylists, now)
                )
            }
        }
    }

    private fun seedDefaultPlaylistsIfEmpty(db: SQLiteDatabase) {
        val cursor = db.rawQuery("SELECT COUNT(*) FROM playlists", null)
        val count = cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (count == 0) {
            val now = System.currentTimeMillis()
            val defaults = listOf("Favorites", "Watch Later")
            defaults.forEachIndexed { idx, name ->
                val cv = ContentValues().apply {
                    put("id", "pl_${name.lowercase().replace(' ', '_')}")
                    put("name", name)
                    put("source_url", "")
                    put("created_at", now + idx)
                    put("updated_at", now + idx)
                }
                db.insertWithOnConflict("playlists", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
    }

    companion object {
        const val DATABASE_NAME = "yplay.db"
        const val DATABASE_VERSION = 5
    }
}

class YPlayDataRepository private constructor(private val appContext: Context) {

    private val dbHelper = YPlayDatabaseHelper(appContext)
    private val prefs = appContext.getSharedPreferences("yplay_prefs", Context.MODE_PRIVATE)

    private val _watchProgress = MutableStateFlow<List<WatchProgressRecord>>(emptyList())
    val watchProgress: StateFlow<List<WatchProgressRecord>> = _watchProgress.asStateFlow()

    private val _recentStreams = MutableStateFlow<List<RecentStreamRecord>>(emptyList())
    val recentStreams: StateFlow<List<RecentStreamRecord>> = _recentStreams.asStateFlow()

    private val _savedStreams = MutableStateFlow<List<MediaItemRecord>>(emptyList())
    val savedStreams: StateFlow<List<MediaItemRecord>> = _savedStreams.asStateFlow()

    private val _playlists = MutableStateFlow<List<PlaylistRecord>>(emptyList())
    val playlists: StateFlow<List<PlaylistRecord>> = _playlists.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _repos = MutableStateFlow<List<ExtensionRepoRecord>>(emptyList())
    val repos: StateFlow<List<ExtensionRepoRecord>> = _repos.asStateFlow()

    private val _xitrueBuckets = MutableStateFlow<List<XiTrueStatBucket>>(emptyList())
    val xitrueBuckets: StateFlow<List<XiTrueStatBucket>> = _xitrueBuckets.asStateFlow()

    private val _xitrueProfile = MutableStateFlow(XiTrueProfileSnapshot())
    val xitrueProfile: StateFlow<XiTrueProfileSnapshot> = _xitrueProfile.asStateFlow()

    private val _savedXtCards = MutableStateFlow<List<XiTrueSavedCard>>(emptyList())
    val savedXtCards: StateFlow<List<XiTrueSavedCard>> = _savedXtCards.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticEntry>> = _diagnostics.asStateFlow()

    private val _lastBackupMs = MutableStateFlow(prefs.getLong(KEY_LAST_BACKUP_MS, 0L))
    val lastBackupMs: StateFlow<Long> = _lastBackupMs.asStateFlow()

    init {
        refreshAll()
    }

    @Synchronized
    fun refreshAll() {
        _watchProgress.value = queryWatchProgress()
        _recentStreams.value = queryRecentStreams()
        _savedStreams.value = querySavedStreams()
        _playlists.value = queryPlaylists()
        _searchHistory.value = querySearchHistory()
        _repos.value = queryRepos()
        _xitrueBuckets.value = queryXiTrueStats()
        _xitrueProfile.value = queryXiTrueProfile()
        _savedXtCards.value = querySavedXtCards()
        _diagnostics.value = queryDiagnostics()
    }

    fun getResumePositionMs(mediaId: String): Long {
        if (mediaId.isBlank()) return 0L
        return _watchProgress.value.firstOrNull { it.mediaId == mediaId }?.positionMs ?: 0L
    }

    @Synchronized
    fun upsertWatchProgress(record: WatchProgressRecord) {
        val cv = ContentValues().apply {
            put("media_id", record.mediaId)
            put("title", record.title)
            put("subtitle", record.subtitle)
            put("source_url", record.sourceUrl)
            put("thumb_url", record.thumbUrl)
            put("position_ms", record.positionMs.coerceAtLeast(0L))
            put("duration_ms", record.durationMs.coerceAtLeast(0L))
            put("is_local", if (record.isLocal) 1 else 0)
            put("is_live", if (record.isLive) 1 else 0)
            put("updated_at", record.updatedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict("watch_progress", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _watchProgress.value = queryWatchProgress()
    }

    @Synchronized
    fun clearWatchHistory() {
        val db = dbHelper.writableDatabase
        db.delete("watch_progress", null, null)
        db.delete("recent_streams", null, null)
        _watchProgress.value = emptyList()
        _recentStreams.value = emptyList()
    }

    @Synchronized
    fun clearXiTrueCounters() {
        dbHelper.writableDatabase.delete("xitrue_counters", null, null)
        _xitrueBuckets.value = emptyList()
    }

    @Synchronized
    fun resetXiTrueAllForTest() {
        val db = dbHelper.writableDatabase
        db.delete("xitrue_counters", null, null)
        db.delete("xitrue_completed_tasks", null, null)
        db.delete("xitrue_profile_state", null, null)
        _xitrueBuckets.value = emptyList()
        _xitrueProfile.value = queryXiTrueProfile()
    }

    @Synchronized
    fun recordXiTrueDelta(
        dayKey: String,
        sourceCategory: String,
        deltaWatchSec: Long = 0L,
        isAudioOnly: Boolean = false,
        deltaBgSec: Long = 0L,
        deltaTaps: Int = 0,
        deltaPlays: Int = 0,
        deltaPauses: Int = 0,
        deltaCompleted: Int = 0,
        peakHour: Int = XiTrueEngine.hourOfDayFromMs()
    ) {
        val cleanDomain = sourceCategory.ifBlank { "Web Stream" }
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        ensureProfileRowLocked(db, now)
        db.execSQL(
            """
            INSERT OR IGNORE INTO xitrue_counters
            (day_key, source_category, watch_seconds, audio_seconds, video_seconds, bg_seconds, taps_count, plays_count, pauses_count, completed_count, peak_hour, updated_at)
            VALUES (?, ?, 0, 0, 0, 0, 0, 0, 0, 0, ?, ?)
            """.trimIndent(),
            arrayOf<Any>(dayKey, cleanDomain, peakHour, now)
        )
        val safeSec = deltaWatchSec.coerceAtLeast(0L)
        val safePlays = deltaPlays.coerceAtLeast(0)
        val audioInc = if (isAudioOnly) safeSec else 0L
        val videoInc = if (!isAudioOnly) safeSec else 0L
        db.execSQL(
            """
            UPDATE xitrue_counters
            SET watch_seconds = watch_seconds + ?,
                audio_seconds = audio_seconds + ?,
                video_seconds = video_seconds + ?,
                bg_seconds = bg_seconds + ?,
                taps_count = taps_count + ?,
                plays_count = plays_count + ?,
                pauses_count = pauses_count + ?,
                completed_count = completed_count + ?,
                peak_hour = ?,
                updated_at = ?
            WHERE day_key = ? AND source_category = ?
            """.trimIndent(),
            arrayOf<Any>(
                safeSec,
                audioInc,
                videoInc,
                deltaBgSec.coerceAtLeast(0L),
                deltaTaps.coerceAtLeast(0),
                safePlays,
                deltaPauses.coerceAtLeast(0),
                deltaCompleted.coerceAtLeast(0),
                peakHour,
                now,
                dayKey,
                cleanDomain
            )
        )
        if (safeSec > 0L || safePlays > 0) {
            db.execSQL(
                """
                UPDATE xitrue_profile_state
                SET lifetime_audible_seconds = lifetime_audible_seconds + ?,
                    videos_played_total = videos_played_total + ?,
                    updated_at = ?
                WHERE id = 1
                """.trimIndent(),
                arrayOf<Any>(safeSec, safePlays, now)
            )
        }
        val buckets = queryXiTrueStats()
        _xitrueBuckets.value = buckets
        reconcileTasksAndRankLocked(db, buckets, now)
        _xitrueProfile.value = queryXiTrueProfile()
    }

    @Synchronized
    fun recordXiTrueAction(action: XiTrueActionType) {
        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        ensureProfileRowLocked(db, now)
        when (action) {
            XiTrueActionType.VIDEO_PLAYED -> db.execSQL(
                "UPDATE xitrue_profile_state SET videos_played_total = videos_played_total + 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.SEARCH -> db.execSQL(
                "UPDATE xitrue_profile_state SET searches_total = searches_total + 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.PLAYLIST_CREATED -> db.execSQL(
                "UPDATE xitrue_profile_state SET playlists_created_total = playlists_created_total + 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.PIP -> db.execSQL(
                "UPDATE xitrue_profile_state SET used_pip = 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.STREAM_LINK -> db.execSQL(
                "UPDATE xitrue_profile_state SET used_stream_link = 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.EQ -> db.execSQL(
                "UPDATE xitrue_profile_state SET used_eq = 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.AB_LOOP -> db.execSQL(
                "UPDATE xitrue_profile_state SET used_ab_loop = 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.FRAME_CAPTURE -> db.execSQL(
                "UPDATE xitrue_profile_state SET used_frame_capture = 1, updated_at = ? WHERE id = 1",
                arrayOf<Any>(now)
            )
            XiTrueActionType.SHARE_XT -> {
                val profBefore = queryXiTrueProfileLocked(db)
                val currentOrd = XiTrueRank.forPoints(
                    profBefore.lifetimePeakPoints,
                    minRankOrdinal = profBefore.highestRankOrdinal
                ).ordinal
                val targetShareSpec = XiTrueEngine.tasksForRank(XiTrueRank.entries[currentOrd])
                    .firstOrNull { it.rule == XtTaskRule.SHARE_XT && !profBefore.completedTaskKeys.contains(it.taskKey) }
                    ?: XiTrueRank.entries.getOrNull(currentOrd + 1)?.let { nextRank ->
                        XiTrueEngine.tasksForRank(nextRank)
                            .firstOrNull { it.rule == XtTaskRule.SHARE_XT && !profBefore.completedTaskKeys.contains(it.taskKey) }
                    }
                if (targetShareSpec != null) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO xitrue_completed_tasks (task_key, rank_ordinal, points, completed_at_ms) VALUES (?, ?, ?, ?)",
                        arrayOf<Any>(targetShareSpec.taskKey, targetShareSpec.rank.ordinal, targetShareSpec.points, now)
                    )
                }
            }
        }
        val buckets = _xitrueBuckets.value.ifEmpty { queryXiTrueStats() }
        reconcileTasksAndRankLocked(db, buckets, now)
        _xitrueProfile.value = queryXiTrueProfile()
    }

    private fun ensureProfileRowLocked(db: SQLiteDatabase, now: Long) {
        db.execSQL(
            """
            INSERT OR IGNORE INTO xitrue_profile_state (id, member_since_ms, updated_at)
            VALUES (1, ?, ?)
            """.trimIndent(),
            arrayOf<Any>(now, now)
        )
    }

    private fun reconcileTasksAndRankLocked(
        db: SQLiteDatabase,
        buckets: List<XiTrueStatBucket>,
        now: Long
    ) {
        val activeDays = HashSet<String>()
        for (b in buckets) {
            if (b.watchSeconds > 0L || b.playsCount > 0) activeDays.add(b.dayKey)
        }
        val bestStreak = XiTrueEngine.computeLongestStreakDays(activeDays)
        var changed = true
        var guard = 0
        while (changed && guard < 8) {
            changed = false
            guard++
            val prof = queryXiTrueProfileLocked(db)
            val watchPts = XiTrueEngine.watchPointsForSeconds(prof.lifetimeAudibleSeconds)
            val rawPts = maxOf(watchPts + prof.completedTaskPointsTotal, prof.lifetimePeakPoints)
            val rank = XiTrueRank.forPoints(rawPts, minRankOrdinal = prof.highestRankOrdinal)
            val maxAllowedOrdinal = (rank.ordinal + 1).coerceAtMost(XiTrueRank.CRIMSON.ordinal)

            for (spec in XiTrueEngine.ALL_TASKS) {
                if (spec.rank.ordinal > maxAllowedOrdinal) continue
                if (spec.rule == XtTaskRule.SHARE_XT) continue
                if (prof.completedTaskKeys.contains(spec.taskKey)) continue
                val satisfied = when (spec.rule) {
                    XtTaskRule.VIDEOS_MIN -> prof.videosPlayedTotal >= spec.targetValue
                    XtTaskRule.STREAK_MIN -> bestStreak >= spec.targetValue
                    XtTaskRule.PLAYLISTS_MIN -> prof.playlistsCreatedTotal >= spec.targetValue
                    XtTaskRule.SEARCH_USED -> prof.searchesTotal >= spec.targetValue
                    XtTaskRule.PIP_USED -> prof.usedPip
                    XtTaskRule.STREAM_LINK_USED -> prof.usedStreamLink
                    XtTaskRule.EQ_USED -> prof.usedEq
                    XtTaskRule.AB_LOOP_USED -> prof.usedAbLoop
                    XtTaskRule.FRAME_CAPTURE_USED -> prof.usedFrameCapture
                    XtTaskRule.SHARE_XT -> false
                }
                if (satisfied) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO xitrue_completed_tasks (task_key, rank_ordinal, points, completed_at_ms) VALUES (?, ?, ?, ?)",
                        arrayOf<Any>(spec.taskKey, spec.rank.ordinal, spec.points, now)
                    )
                    changed = true
                }
            }
            val refreshed = queryXiTrueProfileLocked(db)
            val newWatchPts = XiTrueEngine.watchPointsForSeconds(refreshed.lifetimeAudibleSeconds)
            val newPoints = maxOf(newWatchPts + refreshed.completedTaskPointsTotal, refreshed.lifetimePeakPoints)
            val newOrd = maxOf(XiTrueRank.forPoints(newPoints, refreshed.highestRankOrdinal).ordinal, refreshed.highestRankOrdinal)
            if (newPoints != refreshed.lifetimePeakPoints || newOrd != refreshed.highestRankOrdinal) {
                db.execSQL(
                    "UPDATE xitrue_profile_state SET lifetime_peak_points = ?, highest_rank_ordinal = ?, updated_at = ? WHERE id = 1",
                    arrayOf<Any>(newPoints, newOrd, now)
                )
            }
        }
    }

    @Synchronized
    fun isCardBurned(cardId: String): Boolean {
        if (cardId.isBlank()) return true
        return dbHelper.readableDatabase.rawQuery(
            "SELECT 1 FROM xitrue_burned_cards WHERE card_id = ? LIMIT 1",
            arrayOf(cardId)
        ).use { it.moveToFirst() }
    }

    @Synchronized
    fun burnCard(cardId: String, expiryMs: Long, nowEpochMs: Long = System.currentTimeMillis()) {
        if (cardId.isBlank()) return
        val cv = ContentValues().apply {
            put("card_id", cardId)
            put("burned_at_epoch_ms", nowEpochMs)
            put("expiry_epoch_ms", expiryMs)
        }
        dbHelper.writableDatabase.insertWithOnConflict("xitrue_burned_cards", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun saveXtCardToCollection(card: XiTrueSavedCard) {
        val cv = ContentValues().apply {
            put("card_id", card.cardId)
            put("owner_name", card.ownerName)
            put("rank_name", card.rankName)
            put("rank_score", card.rankScore)
            put("payload_json", card.payloadJson)
            put("issued_at_ms", card.issuedAtMs)
            put("saved_at_ms", card.savedAtMs)
        }
        dbHelper.writableDatabase.insertWithOnConflict("xitrue_saved_cards", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _savedXtCards.value = querySavedXtCards()
    }

    @Synchronized
    fun deleteSavedXtCard(cardId: String) {
        dbHelper.writableDatabase.delete("xitrue_saved_cards", "card_id = ?", arrayOf(cardId))
        _savedXtCards.value = querySavedXtCards()
    }

    @Synchronized
    fun checkAndAdvanceMonotonicClock(
        nowEpochMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime()
    ): Boolean {
        val db = dbHelper.writableDatabase
        var maxEpoch = 0L
        db.rawQuery("SELECT max_epoch_ms FROM xitrue_clock_guard WHERE id = 1", null).use { c ->
            if (c.moveToFirst()) maxEpoch = c.getLong(0)
        }
        if (maxEpoch > 0L && nowEpochMs + 120_000L < maxEpoch) {
            return false
        }
        val nextMax = maxOf(maxEpoch, nowEpochMs)
        val cv = ContentValues().apply {
            put("id", 1)
            put("max_epoch_ms", nextMax)
            put("max_elapsed_ms", nowElapsedMs)
        }
        db.insertWithOnConflict("xitrue_clock_guard", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        return true
    }

    @Synchronized
    fun loadDismissedSuggestions(): Set<String> {
        return runCatching {
            val out = mutableSetOf<String>()
            dbHelper.readableDatabase.rawQuery("SELECT url_norm FROM twins_dismissed_suggestions", null).use { c ->
                while (c.moveToNext()) {
                    val u = c.getString(0)
                    if (!u.isNullOrBlank()) out.add(u)
                }
            }
            out
        }.getOrDefault(emptySet())
    }

    fun dismissSuggestion(urlNorm: String) {
        if (urlNorm.isBlank()) return
        runCatching {
            val cv = ContentValues().apply {
                put("url_norm", urlNorm)
                put("dismissed_at_ms", System.currentTimeMillis())
            }
            dbHelper.writableDatabase.insertWithOnConflict(
                "twins_dismissed_suggestions",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    fun undoDismissSuggestion(urlNorm: String) {
        if (urlNorm.isBlank()) return
        runCatching {
            dbHelper.writableDatabase.delete("twins_dismissed_suggestions", "url_norm = ?", arrayOf(urlNorm))
        }
    }

    fun insertDiagnostic(entry: DiagnosticEntry) {
        val cv = ContentValues().apply {
            put("id", entry.id)
            put("bug_code", entry.bugCode)
            put("category", entry.category)
            put("feature_area", entry.featureArea)
            put("summary", entry.summary)
            put("detail", entry.detail)
            put("device_json", entry.deviceJson)
            put("created_at", entry.createdAt)
        }
        val db = dbHelper.writableDatabase
        db.insertWithOnConflict("yplay_diag", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        db.execSQL("DELETE FROM yplay_diag WHERE id NOT IN (SELECT id FROM yplay_diag ORDER BY created_at DESC LIMIT 40)")
        _diagnostics.value = queryDiagnostics()
    }

    @Synchronized
    fun clearDiagnostics() {
        dbHelper.writableDatabase.delete("yplay_diag", null, null)
        _diagnostics.value = emptyList()
    }

    @Synchronized
    fun clearWatchPositionsOnly() {
        dbHelper.writableDatabase.delete("watch_progress", null, null)
        _watchProgress.value = emptyList()
    }

    @Synchronized
    fun recordStreamPlay(record: RecentStreamRecord) {
        val cv = ContentValues().apply {
            put("id", record.id)
            put("title", record.title)
            put("source_url", record.sourceUrl)
            put("extractor_name", record.extractorName)
            put("thumb_url", record.thumbUrl)
            put("duration_sec", record.durationSec.coerceAtLeast(0L))
            put("is_live", if (record.isLive) 1 else 0)
            put("played_at", record.playedAt)
        }
        val db = dbHelper.writableDatabase
        // Deduplicate by source_url so replayed streams never appear twice in Stream history
        if (record.sourceUrl.isNotBlank()) {
            db.delete("recent_streams", "source_url = ?", arrayOf(record.sourceUrl))
        }
        db.insertWithOnConflict("recent_streams", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        // Cap to latest 60 items cleanly
        db.execSQL(
            "DELETE FROM recent_streams WHERE id NOT IN (SELECT id FROM recent_streams ORDER BY played_at DESC LIMIT 60)"
        )
        _recentStreams.value = queryRecentStreams()
    }

    @Synchronized
    fun deleteRecentStreams(ids: Set<String>) {
        if (ids.isEmpty()) return
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { id ->
                db.delete("recent_streams", "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _recentStreams.value = queryRecentStreams()
    }

    @Synchronized
    fun clearAllRecentStreams() {
        dbHelper.writableDatabase.delete("recent_streams", null, null)
        _recentStreams.value = emptyList()
    }

    @Synchronized
    fun saveStreamItem(item: MediaItemRecord) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("title", item.title)
            put("subtitle", item.subtitle)
            put("source_url", item.sourceUrl)
            put("resolved_url", item.resolvedUrl)
            put("thumb_url", item.thumbUrl)
            put("mime_type", item.mimeType)
            put("duration_sec", item.durationSec)
            put("is_local", if (item.isLocal) 1 else 0)
            put("folder", item.folder)
            put("width", item.width)
            put("height", item.height)
            put("updated_at", item.updatedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict("media_items", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _savedStreams.value = querySavedStreams()
    }

    @Synchronized
    fun createPlaylist(name: String, sourceUrl: String = ""): PlaylistRecord {
        val clean = name.trim().ifBlank { "Untitled Playlist" }
        val id = "pl_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("id", id)
            put("name", clean)
            put("source_url", sourceUrl.trim())
            put("created_at", now)
            put("updated_at", now)
        }
        dbHelper.writableDatabase.insertWithOnConflict("playlists", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _playlists.value = queryPlaylists()
        recordXiTrueAction(XiTrueActionType.PLAYLIST_CREATED)
        return PlaylistRecord(id = id, name = clean, sourceUrl = sourceUrl.trim(), itemCount = 0, updatedAt = now)
    }

    @Synchronized
    fun renamePlaylist(playlistId: String, newName: String) {
        val clean = newName.trim().ifBlank { return }
        val cv = ContentValues().apply {
            put("name", clean)
            put("updated_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.update("playlists", cv, "id = ?", arrayOf(playlistId))
        _playlists.value = queryPlaylists()
    }

    @Synchronized
    fun deletePlaylist(playlistId: String) {
        val db = dbHelper.writableDatabase
        db.delete("playlist_entries", "playlist_id = ?", arrayOf(playlistId))
        db.delete("playlists", "id = ?", arrayOf(playlistId))
        _playlists.value = queryPlaylists()
    }

    @Synchronized
    fun addEntryToPlaylist(playlistId: String, entry: PlaylistEntryRecord) {
        val db = dbHelper.writableDatabase
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_entries WHERE playlist_id = ?",
            arrayOf(playlistId)
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

        val cv = ContentValues().apply {
            put("playlist_id", playlistId)
            put("position", nextPos)
            put("media_id", entry.mediaId)
            put("title", entry.title)
            put("subtitle", entry.subtitle)
            put("source_url", entry.sourceUrl)
            put("thumb_url", entry.thumbUrl)
            put("duration_sec", entry.durationSec)
            put("is_local", if (entry.isLocal) 1 else 0)
        }
        db.insertWithOnConflict("playlist_entries", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        val touch = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
        db.update("playlists", touch, "id = ?", arrayOf(playlistId))
        _playlists.value = queryPlaylists()
    }

    @Synchronized
    fun replacePlaylistEntries(playlistId: String, entries: List<PlaylistEntryRecord>) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete("playlist_entries", "playlist_id = ?", arrayOf(playlistId))
            entries.forEachIndexed { idx, entry ->
                val cv = ContentValues().apply {
                    put("playlist_id", playlistId)
                    put("position", idx)
                    put("media_id", entry.mediaId)
                    put("title", entry.title)
                    put("subtitle", entry.subtitle)
                    put("source_url", entry.sourceUrl)
                    put("thumb_url", entry.thumbUrl)
                    put("duration_sec", entry.durationSec)
                    put("is_local", if (entry.isLocal) 1 else 0)
                }
                db.insertWithOnConflict("playlist_entries", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val touch = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
            db.update("playlists", touch, "id = ?", arrayOf(playlistId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _playlists.value = queryPlaylists()
    }

    fun getPlaylistEntries(playlistId: String): List<PlaylistEntryRecord> {
        val out = ArrayList<PlaylistEntryRecord>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT playlist_id, position, media_id, title, subtitle, source_url, thumb_url, duration_sec, is_local FROM playlist_entries WHERE playlist_id = ? ORDER BY position ASC",
            arrayOf(playlistId)
        ).use { c ->
            while (c.moveToNext()) {
                out += PlaylistEntryRecord(
                    playlistId = c.getString(0),
                    position = c.getInt(1),
                    mediaId = c.getString(2),
                    title = c.getString(3),
                    subtitle = c.getString(4),
                    sourceUrl = c.getString(5),
                    thumbUrl = c.getString(6),
                    durationSec = c.getLong(7),
                    isLocal = c.getInt(8) != 0
                )
            }
        }
        return out
    }

    @Synchronized
    fun recordSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val cv = ContentValues().apply {
            put("query", clean)
            put("searched_at", System.currentTimeMillis())
        }
        dbHelper.writableDatabase.insertWithOnConflict("search_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _searchHistory.value = querySearchHistory()
        recordXiTrueAction(XiTrueActionType.SEARCH)
    }

    @Synchronized
    fun clearSearchHistory() {
        dbHelper.writableDatabase.delete("search_history", null, null)
        _searchHistory.value = emptyList()
    }

    @Synchronized
    fun upsertRepo(repo: ExtensionRepoRecord) {
        val cv = ContentValues().apply {
            put("url", repo.url)
            put("name", repo.name)
            put("description", repo.description)
            put("enabled", if (repo.enabled) 1 else 0)
            put("items_json", repo.itemsJson)
            put("synced_at", repo.syncedAt)
        }
        dbHelper.writableDatabase.insertWithOnConflict("extension_repos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        _repos.value = queryRepos()
    }

    @Synchronized
    fun deleteRepo(url: String) {
        dbHelper.writableDatabase.delete("extension_repos", "url = ?", arrayOf(url))
        _repos.value = queryRepos()
    }

    fun exportBackupJson(
        includePlaylists: Boolean,
        includeHistory: Boolean,
        includeSettings: Boolean
    ): String {
        val root = JSONObject()
        root.put("schema", "yplay_backup_v1")
        root.put("exportedAtMs", System.currentTimeMillis())
        if (includeSettings) {
            root.put("settings", JSONObject(SettingsStore.get(appContext).exportJson()))
        }
        if (includeHistory) {
            val progArr = JSONArray()
            _watchProgress.value.forEach { w ->
                progArr.put(JSONObject().apply {
                    put("mediaId", w.mediaId)
                    put("title", w.title)
                    put("subtitle", w.subtitle)
                    put("sourceUrl", w.sourceUrl)
                    put("thumbUrl", w.thumbUrl)
                    put("positionMs", w.positionMs)
                    put("durationMs", w.durationMs)
                    put("isLocal", w.isLocal)
                    put("isLive", w.isLive)
                    put("updatedAt", w.updatedAt)
                })
            }
            root.put("watchProgress", progArr)

            val recArr = JSONArray()
            _recentStreams.value.forEach { r ->
                recArr.put(JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("sourceUrl", r.sourceUrl)
                    put("extractorName", r.extractorName)
                    put("thumbUrl", r.thumbUrl)
                    put("durationSec", r.durationSec)
                    put("isLive", r.isLive)
                    put("playedAt", r.playedAt)
                })
            }
            root.put("recentStreams", recArr)
        }
        if (includePlaylists) {
            val plArr = JSONArray()
            _playlists.value.forEach { pl ->
                val entries = getPlaylistEntries(pl.id)
                val eArr = JSONArray()
                entries.forEach { e ->
                    eArr.put(JSONObject().apply {
                        put("mediaId", e.mediaId)
                        put("title", e.title)
                        put("subtitle", e.subtitle)
                        put("sourceUrl", e.sourceUrl)
                        put("thumbUrl", e.thumbUrl)
                        put("durationSec", e.durationSec)
                        put("isLocal", e.isLocal)
                    })
                }
                plArr.put(JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("sourceUrl", pl.sourceUrl)
                    put("entries", eArr)
                })
            }
            root.put("playlists", plArr)
        }
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_BACKUP_MS, now).apply()
        _lastBackupMs.value = now
        return root.toString(2)
    }

    @Synchronized
    fun importBackupJson(
        rawJson: String,
        includePlaylists: Boolean,
        includeHistory: Boolean,
        includeSettings: Boolean
    ): Boolean {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return false
        if (includeSettings) {
            root.optJSONObject("settings")?.let { s ->
                SettingsStore.get(appContext).importJson(s.toString())
            }
        }
        if (includeHistory) {
            root.optJSONArray("watchProgress")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("mediaId").ifBlank { continue }
                    upsertWatchProgress(
                        WatchProgressRecord(
                            mediaId = id,
                            title = o.optString("title", "Video"),
                            subtitle = o.optString("subtitle", ""),
                            sourceUrl = o.optString("sourceUrl", ""),
                            thumbUrl = o.optString("thumbUrl", ""),
                            positionMs = o.optLong("positionMs", 0L),
                            durationMs = o.optLong("durationMs", 0L),
                            isLocal = o.optBoolean("isLocal", false),
                            isLive = o.optBoolean("isLive", false),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
            root.optJSONArray("recentStreams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { continue }
                    val url = o.optString("sourceUrl").ifBlank { continue }
                    recordStreamPlay(
                        RecentStreamRecord(
                            id = id,
                            title = o.optString("title", "Stream"),
                            sourceUrl = url,
                            extractorName = o.optString("extractorName", ""),
                            thumbUrl = o.optString("thumbUrl", ""),
                            durationSec = o.optLong("durationSec", 0L),
                            isLive = o.optBoolean("isLive", false),
                            playedAt = o.optLong("playedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }
        if (includePlaylists) {
            root.optJSONArray("playlists")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val plId = o.optString("id").ifBlank { "pl_" + UUID.randomUUID().toString().take(8) }
                    val plName = o.optString("name", "Playlist")
                    val cv = ContentValues().apply {
                        put("id", plId)
                        put("name", plName)
                        put("source_url", o.optString("sourceUrl", ""))
                        put("created_at", System.currentTimeMillis())
                        put("updated_at", System.currentTimeMillis())
                    }
                    dbHelper.writableDatabase.insertWithOnConflict("playlists", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                    val entriesArr = o.optJSONArray("entries") ?: continue
                    val list = ArrayList<PlaylistEntryRecord>(entriesArr.length())
                    for (j in 0 until entriesArr.length()) {
                        val eo = entriesArr.optJSONObject(j) ?: continue
                        list += PlaylistEntryRecord(
                            playlistId = plId,
                            position = j,
                            mediaId = eo.optString("mediaId", "item_$j"),
                            title = eo.optString("title", "Video"),
                            subtitle = eo.optString("subtitle", ""),
                            sourceUrl = eo.optString("sourceUrl", ""),
                            thumbUrl = eo.optString("thumbUrl", ""),
                            durationSec = eo.optLong("durationSec", 0L),
                            isLocal = eo.optBoolean("isLocal", false)
                        )
                    }
                    replacePlaylistEntries(plId, list)
                }
            }
        }
        refreshAll()
        return true
    }

    private fun queryWatchProgress(): List<WatchProgressRecord> {
        val out = ArrayList<WatchProgressRecord>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT media_id, title, subtitle, source_url, thumb_url, position_ms, duration_ms, is_local, is_live, updated_at FROM watch_progress ORDER BY updated_at DESC LIMIT 30",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += WatchProgressRecord(
                    mediaId = c.getString(0),
                    title = c.getString(1),
                    subtitle = c.getString(2),
                    sourceUrl = c.getString(3),
                    thumbUrl = c.getString(4),
                    positionMs = c.getLong(5),
                    durationMs = c.getLong(6),
                    isLocal = c.getInt(7) != 0,
                    isLive = c.getInt(8) != 0,
                    updatedAt = c.getLong(9)
                )
            }
        }
        return out
    }

    private fun queryRecentStreams(): List<RecentStreamRecord> {
        val out = ArrayList<RecentStreamRecord>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, title, source_url, extractor_name, thumb_url, duration_sec, is_live, played_at FROM recent_streams ORDER BY played_at DESC LIMIT 40",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += RecentStreamRecord(
                    id = c.getString(0),
                    title = c.getString(1),
                    sourceUrl = c.getString(2),
                    extractorName = c.getString(3),
                    thumbUrl = c.getString(4),
                    durationSec = c.getLong(5),
                    isLive = c.getInt(6) != 0,
                    playedAt = c.getLong(7)
                )
            }
        }
        return out
    }

    private fun querySavedStreams(): List<MediaItemRecord> {
        val out = ArrayList<MediaItemRecord>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, title, subtitle, source_url, resolved_url, thumb_url, mime_type, duration_sec, is_local, folder, width, height, updated_at FROM media_items ORDER BY updated_at DESC LIMIT 100",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += MediaItemRecord(
                    id = c.getString(0),
                    title = c.getString(1),
                    subtitle = c.getString(2),
                    sourceUrl = c.getString(3),
                    resolvedUrl = c.getString(4),
                    thumbUrl = c.getString(5),
                    mimeType = c.getString(6),
                    durationSec = c.getLong(7),
                    isLocal = c.getInt(8) != 0,
                    folder = c.getString(9),
                    width = c.getInt(10),
                    height = c.getInt(11),
                    updatedAt = c.getLong(12)
                )
            }
        }
        return out
    }

    private fun queryPlaylists(): List<PlaylistRecord> {
        val out = ArrayList<PlaylistRecord>()
        dbHelper.readableDatabase.rawQuery(
            """
            SELECT p.id, p.name, p.source_url, COUNT(e.media_id) AS item_cnt, p.updated_at
            FROM playlists p
            LEFT JOIN playlist_entries e ON p.id = e.playlist_id
            GROUP BY p.id, p.name, p.source_url, p.updated_at
            ORDER BY p.updated_at DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += PlaylistRecord(
                    id = c.getString(0),
                    name = c.getString(1),
                    sourceUrl = c.getString(2),
                    itemCount = c.getInt(3),
                    updatedAt = c.getLong(4)
                )
            }
        }
        return out
    }

    private fun querySearchHistory(): List<String> {
        val out = ArrayList<String>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT query FROM search_history ORDER BY searched_at DESC LIMIT 20",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += c.getString(0)
            }
        }
        return out
    }

    private fun queryRepos(): List<ExtensionRepoRecord> {
        val out = ArrayList<ExtensionRepoRecord>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT url, name, description, enabled, items_json, synced_at FROM extension_repos ORDER BY synced_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += ExtensionRepoRecord(
                    url = c.getString(0),
                    name = c.getString(1),
                    description = c.getString(2),
                    enabled = c.getInt(3) != 0,
                    itemsJson = c.getString(4),
                    syncedAt = c.getLong(5)
                )
            }
        }
        return out
    }

    private fun queryXiTrueProfile(): XiTrueProfileSnapshot {
        val db = dbHelper.readableDatabase
        return queryXiTrueProfileLocked(db)
    }

    private fun queryXiTrueProfileLocked(db: SQLiteDatabase): XiTrueProfileSnapshot {
        val doneKeys = HashSet<String>()
        var taskPts = 0
        db.rawQuery("SELECT task_key, points FROM xitrue_completed_tasks", null).use { tc ->
            while (tc.moveToNext()) {
                doneKeys += tc.getString(0)
                taskPts += tc.getInt(1).coerceAtLeast(0)
            }
        }
        return db.rawQuery(
            """
            SELECT lifetime_audible_seconds, lifetime_peak_points, highest_rank_ordinal, member_since_ms,
                   videos_played_total, searches_total, playlists_created_total,
                   used_pip, used_stream_link, used_eq, used_ab_loop, used_frame_capture
            FROM xitrue_profile_state WHERE id = 1 LIMIT 1
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                XiTrueProfileSnapshot(
                    lifetimeAudibleSeconds = c.getLong(0).coerceAtLeast(0L),
                    lifetimePeakPoints = c.getInt(1).coerceAtLeast(0),
                    highestRankOrdinal = c.getInt(2).coerceIn(0, XiTrueRank.entries.lastIndex),
                    memberSinceMs = c.getLong(3).coerceAtLeast(0L),
                    videosPlayedTotal = c.getInt(4).coerceAtLeast(0),
                    searchesTotal = c.getInt(5).coerceAtLeast(0),
                    playlistsCreatedTotal = c.getInt(6).coerceAtLeast(0),
                    usedPip = c.getInt(7) != 0,
                    usedStreamLink = c.getInt(8) != 0,
                    usedEq = c.getInt(9) != 0,
                    usedAbLoop = c.getInt(10) != 0,
                    usedFrameCapture = c.getInt(11) != 0,
                    completedTaskKeys = doneKeys,
                    completedTaskPointsTotal = taskPts
                )
            } else {
                XiTrueProfileSnapshot(completedTaskKeys = doneKeys, completedTaskPointsTotal = taskPts)
            }
        }
    }

    private fun queryXiTrueStats(): List<XiTrueStatBucket> {
        val out = ArrayList<XiTrueStatBucket>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT day_key, source_category, watch_seconds, audio_seconds, video_seconds, bg_seconds, taps_count, plays_count, pauses_count, completed_count, peak_hour, updated_at FROM xitrue_counters ORDER BY day_key DESC LIMIT 180",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += XiTrueStatBucket(
                    dayKey = c.getString(0),
                    sourceCategory = c.getString(1),
                    watchSeconds = c.getLong(2),
                    audioSeconds = c.getLong(3),
                    videoSeconds = c.getLong(4),
                    bgSeconds = c.getLong(5),
                    tapsCount = c.getInt(6),
                    playsCount = c.getInt(7),
                    pausesCount = c.getInt(8),
                    completedCount = c.getInt(9),
                    peakHour = c.getInt(10),
                    updatedAt = c.getLong(11)
                )
            }
        }
        return out
    }

    private fun querySavedXtCards(): List<XiTrueSavedCard> {
        val out = ArrayList<XiTrueSavedCard>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT card_id, owner_name, rank_name, rank_score, payload_json, issued_at_ms, saved_at_ms FROM xitrue_saved_cards ORDER BY saved_at_ms DESC LIMIT 40",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += XiTrueSavedCard(
                    cardId = c.getString(0),
                    ownerName = c.getString(1),
                    rankName = c.getString(2),
                    rankScore = c.getInt(3),
                    payloadJson = c.getString(4),
                    issuedAtMs = c.getLong(5),
                    savedAtMs = c.getLong(6)
                )
            }
        }
        return out
    }

    private fun queryDiagnostics(): List<DiagnosticEntry> {
        val out = ArrayList<DiagnosticEntry>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT id, bug_code, category, feature_area, summary, detail, device_json, created_at FROM yplay_diag ORDER BY created_at DESC LIMIT 40",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out += DiagnosticEntry(
                    id = c.getString(0),
                    bugCode = c.getString(1),
                    category = c.getString(2),
                    featureArea = c.getString(3),
                    summary = c.getString(4),
                    detail = c.getString(5),
                    deviceJson = c.getString(6),
                    createdAt = c.getLong(7)
                )
            }
        }
        return out
    }

    companion object {
        private const val KEY_LAST_BACKUP_MS = "last_backup_ms"

        @Volatile
        private var instance: YPlayDataRepository? = null

        fun get(context: Context): YPlayDataRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: YPlayDataRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
