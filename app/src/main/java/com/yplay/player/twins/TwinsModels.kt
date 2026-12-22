package com.yplay.player.twins

import androidx.compose.runtime.Immutable

/**
 * Shared metadata attached when a user drops a video link or search result into TWINS chat.
 * Allows every peer in the room to render the thumbnail + title + duration card immediately.
 */
@Immutable
data class TwinsLinkPreview(
    val url: String,
    val title: String,
    val source: String = "Stream",
    val durationSec: Long = 0L,
    val thumbUrl: String = "",
    val qualityLabel: String = ""
)

@Immutable
data class TwinsChatMessage(
    val id: String,
    val senderName: String,
    val senderInitials: String,
    val isHost: Boolean = false,
    val isSelf: Boolean = false,
    val text: String = "",
    val linkPreview: TwinsLinkPreview? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class TwinsJoinRequest(
    val id: String,
    val peerName: String,
    val remoteAddress: String
)

data class TwinsSyncEvent(
    val action: String, // "play" | "pause" | "seek" | "load"
    val positionMs: Long = 0L,
    val mediaUrl: String = "",
    val mediaTitle: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class TwinsRoomState(
    val active: Boolean = false,
    val isHost: Boolean = false,
    val roomCode: String = "",
    val roomName: String = "Movie Night",
    val hostAddress: String = "",
    val port: Int = 0,
    val maxPeople: Int = 6,
    val peerCount: Int = 1,
    val countdownSeconds: Int = 0,
    val isLockedInRoom: Boolean = false,
    val saltBase64: String = "",
    val messages: List<TwinsChatMessage> = emptyList(),
    val queue: List<TwinsLinkPreview> = emptyList(),
    val pendingRequests: List<TwinsJoinRequest> = emptyList(),
    val error: String = ""
) {
    /** QR payload intentionally excludes the password so it must be shared separately. */
    fun toQrPayload(): String = "yplay://twins?code=$roomCode&host=$hostAddress&port=$port&salt=$saltBase64&max=$maxPeople"
}

/**
 * Transport abstraction so zero-backend LAN sockets work offline today,
 * while an E2EE Internet relay (miles away) can plug in later without changing UI code.
 */
interface TwinsTransport {
    fun sendChat(message: TwinsChatMessage)
    fun sendSync(event: TwinsSyncEvent)
    fun leave()
}
