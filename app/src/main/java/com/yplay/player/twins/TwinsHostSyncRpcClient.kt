package com.yplay.player.twins

import com.yplay.player.extractor.SharedHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class TwinsRoomCreateResult(
    val roomId: String,
    val roomCode: String,
    val hostEpoch: Long,
    val seq: Long,
    val hostId: String
)

data class TwinsRoomJoinResult(
    val roomId: String,
    val roomCode: String,
    val roomName: String,
    val hostId: String,
    val hostEpoch: Long,
    val seq: Long,
    val snapshot: TwinsAnchor?,
    val queueVersion: Long
)

class TwinsRoomConflictException(message: String) : IllegalStateException(message)

/**
 * PostgREST RPC client for `supabase/twins_v3_host_sync.sql`.
 * Every privileged mutation is verified by Postgres RLS / SECURITY DEFINER RPCs.
 */
class TwinsHostSyncRpcClient(
    private val config: TwinsSupabaseConfig
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client get() = SharedHttpClient.instance.client

    private fun postRpc(name: String, body: JSONObject, jwt: String): Pair<Int, String> {
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/$name")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { resp ->
            resp.code to resp.body?.string().orEmpty()
        }
    }

    fun fetchServerTimeMs(jwt: String): Result<Long> = runCatching {
        val (code, raw) = postRpc("twins_server_time", JSONObject(), jwt)
        if (code !in 200..299) error("Server time RPC failed (HTTP $code)")
        raw.trim().removeSurrounding("\"").toLong()
    }

    fun createRoom(
        roomCode: String,
        roomName: String,
        password: String,
        maxPeople: Int,
        jwt: String
    ): Result<TwinsRoomCreateResult> = runCatching {
        val body = JSONObject()
            .put("p_room_code", roomCode)
            .put("p_room_name", roomName)
            .put("p_password", password)
            .put("p_max_people", maxPeople)
        val (code, raw) = postRpc("twins_create_room", body, jwt)
        if (code == 409 || raw.contains("23505") || raw.contains("twins_sync_rooms_one_active_host_idx")) {
            throw TwinsRoomConflictException("You are already hosting an active room")
        }
        if (code !in 200..299) error("Create room failed (HTTP $code): $raw")
        val obj = JSONObject(raw)
        TwinsRoomCreateResult(
            roomId = obj.getString("room_id"),
            roomCode = obj.getString("room_code"),
            hostEpoch = obj.optLong("host_epoch", 1L),
            seq = obj.optLong("seq", 0L),
            hostId = obj.getString("host_id")
        )
    }

    fun joinRoom(roomCode: String, password: String, jwt: String): Result<TwinsRoomJoinResult> = runCatching {
        val body = JSONObject().put("p_room_code", roomCode).put("p_password", password)
        val (code, raw) = postRpc("twins_join_room", body, jwt)
        if (code !in 200..299) error("Join failed (HTTP $code): $raw")
        val obj = JSONObject(raw)
        val snapObj = obj.optJSONObject("snapshot")
        TwinsRoomJoinResult(
            roomId = obj.getString("room_id"),
            roomCode = obj.getString("room_code"),
            roomName = obj.optString("room_name", "Movie Night"),
            hostId = obj.getString("host_id"),
            hostEpoch = obj.optLong("host_epoch", 1L),
            seq = obj.optLong("seq", 0L),
            snapshot = snapObj?.let { TwinsAnchorCodec.fromJson(it) },
            queueVersion = obj.optLong("queue_version", 0L)
        )
    }

    fun getRoomPasswordHostOnly(roomId: String, jwt: String): Result<String> = runCatching {
        val (code, raw) = postRpc("twins_get_room_password", JSONObject().put("p_room_id", roomId), jwt)
        if (code !in 200..299) error("Host-only password check failed (HTTP $code)")
        raw.trim().removeSurrounding("\"")
    }

    fun updateSnapshot(anchor: TwinsAnchor, jwt: String): Result<Boolean> = runCatching {
        val body = JSONObject()
            .put("p_room_id", anchor.roomId)
            .put("p_host_epoch", anchor.hostEpoch)
            .put("p_seq", anchor.seq)
            .put("p_snapshot", TwinsAnchorCodec.toJson(anchor))
        val (code, raw) = postRpc("twins_update_snapshot", body, jwt)
        if (code !in 200..299) error("Snapshot update failed (HTTP $code)")
        raw.trim().equals("true", ignoreCase = true)
    }

    fun fetchSnapshot(roomId: String, jwt: String): Result<TwinsAnchor?> = runCatching {
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_sync_rooms?id=eq.$roomId&select=snapshot&limit=1")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Snapshot fetch failed (HTTP ${resp.code})")
            val arr = JSONArray(resp.body?.string().orEmpty())
            if (arr.length() == 0) return@use null
            val snapObj = arr.getJSONObject(0).optJSONObject("snapshot") ?: return@use null
            TwinsAnchorCodec.fromJson(snapObj)
        }
    }

    fun passHost(roomId: String, newHostId: String, jwt: String): Result<Long> = runCatching {
        val body = JSONObject().put("p_room_id", roomId).put("p_new_host_id", newHostId)
        val (code, raw) = postRpc("twins_pass_host", body, jwt)
        if (code !in 200..299) error("Pass host failed (HTTP $code): $raw")
        JSONObject(raw).getLong("host_epoch")
    }

    fun endRoom(roomId: String, jwt: String): Result<Boolean> = runCatching {
        val (code, raw) = postRpc("twins_end_room", JSONObject().put("p_room_id", roomId), jwt)
        if (code !in 200..299) error("End room failed (HTTP $code)")
        raw.trim().equals("true", ignoreCase = true)
    }

    fun leaveRoom(roomId: String, jwt: String): Result<Boolean> = runCatching {
        val (code, raw) = postRpc("twins_leave_room", JSONObject().put("p_room_id", roomId), jwt)
        if (code !in 200..299) error("Leave room failed (HTTP $code)")
        raw.trim().equals("true", ignoreCase = true)
    }

    fun moderateMember(roomId: String, targetUserId: String, action: String, jwt: String): Result<Boolean> = runCatching {
        val body = JSONObject()
            .put("p_room_id", roomId)
            .put("p_target_user_id", targetUserId)
            .put("p_action", action)
        val (code, raw) = postRpc("twins_moderate_member", body, jwt)
        if (code !in 200..299) error("Moderation failed (HTTP $code): $raw")
        raw.trim().equals("true", ignoreCase = true)
    }

    fun deleteMessage(roomId: String, messageId: String, jwt: String): Result<Boolean> = runCatching {
        val body = JSONObject().put("p_room_id", roomId).put("p_message_id", messageId)
        val (code, raw) = postRpc("twins_delete_message", body, jwt)
        if (code !in 200..299) error("Delete message failed (HTTP $code)")
        raw.trim().equals("true", ignoreCase = true)
    }

    fun sendMessage(roomId: String, senderId: String, bodyText: String, linkPreview: TwinsLinkPreview?, jwt: String): Result<Unit> = runCatching {
        val payload = JSONObject()
            .put("room_id", roomId)
            .put("sender_id", senderId)
            .put("body", bodyText.take(1000))
        if (linkPreview != null) {
            payload.put(
                "link_preview",
                JSONObject()
                    .put("url", linkPreview.url)
                    .put("title", linkPreview.title)
                    .put("source", linkPreview.source)
                    .put("duration_sec", linkPreview.durationSec)
                    .put("thumb_url", linkPreview.thumbUrl)
            )
        }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_room_messages")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer $jwt")
            .addHeader("Prefer", "return=minimal")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Message rejected (HTTP ${resp.code})")
        }
    }

    fun appendQueue(roomId: String, item: TwinsLinkPreview, jwt: String): Result<Long> = runCatching {
        val body = JSONObject()
            .put("p_room_id", roomId)
            .put("p_url", item.url)
            .put("p_title", item.title)
            .put("p_source", item.source)
            .put("p_duration_sec", item.durationSec)
            .put("p_thumb_url", item.thumbUrl)
        val (code, raw) = postRpc("twins_append_queue", body, jwt)
        if (code !in 200..299) error("Queue append failed (HTTP $code)")
        JSONObject(raw).getLong("queue_version")
    }

    fun reorderQueue(roomId: String, orderedIds: List<String>, jwt: String): Result<Long> = runCatching {
        val arr = JSONArray()
        orderedIds.forEach { arr.put(it) }
        val body = JSONObject().put("p_room_id", roomId).put("p_item_ids", arr)
        val (code, raw) = postRpc("twins_reorder_queue", body, jwt)
        if (code !in 200..299) error("Queue reorder failed (HTTP $code)")
        raw.trim().toLong()
    }

    fun removeQueue(roomId: String, itemId: String, jwt: String): Result<Long> = runCatching {
        val body = JSONObject().put("p_room_id", roomId).put("p_item_id", itemId)
        val (code, raw) = postRpc("twins_remove_queue", body, jwt)
        if (code !in 200..299) error("Queue remove failed (HTTP $code)")
        raw.trim().toLong()
    }
}
