package com.yplay.player.twins

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only metadata record of a completed TWINS watch session.
 * Never uploaded to Supabase and NEVER stores chat text, passwords, or room keys.
 */
@Immutable
data class TwinsSessionRecord(
    val id: String,
    val roomName: String,
    val roomCode: String,
    val mode: String, // "Wi-Fi LAN" | "Online E2EE"
    val peerCount: Int,
    val durationSec: Long,
    val endedAtMs: Long = System.currentTimeMillis()
)

class TwinsSessionHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<TwinsSessionRecord> {
        val raw = prefs.getString(KEY_ITEMS, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TwinsSessionRecord(
                            id = o.optString("id"),
                            roomName = o.optString("name", "TWINS Room"),
                            roomCode = o.optString("code"),
                            mode = o.optString("mode", "Wi-Fi LAN"),
                            peerCount = o.optInt("peers", 1).coerceAtLeast(1),
                            durationSec = o.optLong("dur", 0L).coerceAtLeast(0L),
                            endedAtMs = o.optLong("ts", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.endedAtMs }
        }.getOrDefault(emptyList())
    }

    fun record(entry: TwinsSessionRecord) {
        val updated = (listOf(entry) + loadAll().filterNot { it.id == entry.id }).take(MAX_HISTORY)
        save(updated)
    }

    fun deleteById(id: String) {
        save(loadAll().filterNot { it.id == id })
    }

    fun clearAll() {
        prefs.edit().remove(KEY_ITEMS).apply()
    }

    private fun save(items: List<TwinsSessionRecord>) {
        val arr = JSONArray()
        items.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.roomName)
                    .put("code", e.roomCode)
                    .put("mode", e.mode)
                    .put("peers", e.peerCount)
                    .put("dur", e.durationSec)
                    .put("ts", e.endedAtMs)
            )
        }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "twins_session_history"
        private const val KEY_ITEMS = "records_v1"
        private const val MAX_HISTORY = 40
    }
}
