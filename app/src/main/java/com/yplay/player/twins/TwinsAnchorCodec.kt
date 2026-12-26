package com.yplay.player.twins

import org.json.JSONObject

/**
 * Pure JSON codec for [TwinsAnchor] shared by `TwinsRealtimeSocket` and `TwinsHostSyncRpcClient`.
 */
object TwinsAnchorCodec {
    fun toJson(anchor: TwinsAnchor): JSONObject = JSONObject()
        .put("room_id", anchor.roomId)
        .put("host_epoch", anchor.hostEpoch)
        .put("seq", anchor.seq)
        .put("host_id", anchor.hostId)
        .put("video_id", anchor.videoId)
        .put("video_source_type", anchor.videoSourceType)
        .put("video_url", anchor.videoUrl)
        .put("video_title", anchor.videoTitle)
        .put("local_size_bytes", anchor.localSizeBytes)
        .put("local_duration_ms", anchor.localDurationMs)
        .put("local_partial_hash", anchor.localPartialHash)
        .put("state", anchor.state.name)
        .put("anchor_pos_ms", anchor.anchorPosMs)
        .put("anchor_server_ms", anchor.anchorServerMs)
        .put("rate", anchor.rate.toDouble())
        .put("countdown_start_server_ms", anchor.countdownStartServerMs)

    fun fromJson(obj: JSONObject): TwinsAnchor? {
        val roomId = obj.optString("room_id")
        if (roomId.isBlank()) return null
        val state = runCatching { TwinsPlaybackState.valueOf(obj.optString("state", "IDLE")) }
            .getOrDefault(TwinsPlaybackState.IDLE)
        return TwinsAnchor(
            roomId = roomId,
            hostEpoch = obj.optLong("host_epoch", 1L),
            seq = obj.optLong("seq", 0L),
            hostId = obj.optString("host_id"),
            videoId = obj.optString("video_id"),
            videoSourceType = obj.optString("video_source_type", "url"),
            videoUrl = obj.optString("video_url"),
            videoTitle = obj.optString("video_title"),
            localSizeBytes = obj.optLong("local_size_bytes", 0L),
            localDurationMs = obj.optLong("local_duration_ms", 0L),
            localPartialHash = obj.optString("local_partial_hash"),
            state = state,
            anchorPosMs = obj.optLong("anchor_pos_ms", 0L),
            anchorServerMs = obj.optLong("anchor_server_ms", 0L),
            rate = obj.optDouble("rate", 1.0).toFloat(),
            countdownStartServerMs = obj.optLong("countdown_start_server_ms", 0L)
        )
    }
}
