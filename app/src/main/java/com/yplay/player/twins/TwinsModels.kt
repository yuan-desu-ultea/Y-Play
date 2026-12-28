package com.yplay.player.twins

import androidx.compose.runtime.Immutable
import java.net.URLDecoder
import java.net.URLEncoder

enum class TwinsTransportMode(val label: String) {
    LAN("Wi-Fi LAN"),
    ONLINE_E2EE("Online E2EE")
}

enum class TwinsScreenStep {
    MENU,
    AUTH,
    OTP,
    PROFILE,
    FRIENDS,
    INVITE,
    CREATE,
    JOIN,
    LOBBY,
    HISTORY,
    NOTIFICATIONS
}

enum class TwinsMemberStatus(val label: String) {
    HOST("Host"),
    READY("Ready"),
    NOT_READY("Not ready"),
    JOINING("Joining")
}

@Immutable
data class TwinsMember(
    val id: String,
    val displayName: String,
    val initials: String,
    val username: String = "",
    val avatarUrl: String = "",
    val status: TwinsMemberStatus = TwinsMemberStatus.READY,
    val isReady: Boolean = true,
    val tierLevel: Int = 1,
    val streakDays: Int = 0
)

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
    val qualityLabel: String = "",
    val id: String = ""
)

data class PendingHostRoomRequest(
    val mode: TwinsTransportMode,
    val roomName: String,
    val password: String,
    val maxPeople: Int,
    val displayName: String,
    val avatarUrl: String,
    val presetCode: String,
    val autoBurnChat: Boolean,
    val hostControlsOnly: Boolean
)

@Immutable
data class TwinsChatMessage(
    val id: String,
    val senderId: String = "",
    val senderName: String,
    val senderUsername: String = "",
    val senderInitials: String,
    val senderAvatar: String = "",
    val senderTierLevel: Int = 1,
    val isHost: Boolean = false,
    val isSelf: Boolean = false,
    val text: String = "",
    val linkPreview: TwinsLinkPreview? = null,
    val seenByNames: List<String> = emptyList(),
    val seenByAvatars: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

@Immutable
data class TwinsJoinRequest(
    val id: String,
    val peerName: String,
    val remoteAddress: String
)

data class TwinsSyncEvent(
    val action: String, // "play" | "pause" | "seek" | "load" | "rate"
    val positionMs: Long = 0L,
    val mediaUrl: String = "",
    val mediaTitle: String = "",
    val rate: Float = 1.0f,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TwinsQrInvite(
    val code: String,
    val mode: TwinsTransportMode,
    val hostAddress: String = "",
    val port: Int = 0,
    val saltBase64: String = "",
    val maxPeople: Int = 6
)

@Immutable
data class TwinsRoomState(
    val active: Boolean = false,
    val connecting: Boolean = false,
    val isHost: Boolean = false,
    val transportMode: TwinsTransportMode = TwinsTransportMode.LAN,
    val roomCode: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val hostEpoch: Long = 1L,
    val seq: Long = 0L,
    val queueVersion: Long = 0L,
    val sourceUnavailable: Boolean = false,
    val hostSilentPaused: Boolean = false,
    val pendingRoomConflict: PendingHostRoomRequest? = null,
    val showHostExitDialog: Boolean = false,
    val roomName: String = "Movie Night",
    val hostAddress: String = "",
    val port: Int = 0,
    val maxPeople: Int = 6,
    val peerCount: Int = 1,
    val peakPeerCount: Int = 1,
    val startedAtMs: Long = 0L,
    val roomStarted: Boolean = false,
    val countdownSeconds: Int = 0,
    val isLockedInRoom: Boolean = false,
    val autoBurnChat: Boolean = true,
    val hostControlsOnly: Boolean = false,
    val selfReady: Boolean = true,
    val hostPasswordLocal: String = "", // Host memory only — NEVER serialized to QR or network
    val countdownTargetMs: Long = 0L,
    val driftMs: Long = 0L,
    val mutedPeerIds: Set<String> = emptySet(),
    val bannedPeerIds: Set<String> = emptySet(),
    val saltBase64: String = "",
    val members: List<TwinsMember> = emptyList(),
    val messages: List<TwinsChatMessage> = emptyList(),
    val queue: List<TwinsLinkPreview> = emptyList(),
    val pendingRequests: List<TwinsJoinRequest> = emptyList(),
    val statusNote: String = "",
    val error: String = ""
) {
    /** QR payload intentionally EXCLUDES the room password so it must be shared separately. */
    fun toQrPayload(): String {
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        return buildString {
            append("yplay://twins?code=").append(enc(roomCode))
            append("&mode=").append(if (transportMode == TwinsTransportMode.ONLINE_E2EE) "online" else "lan")
            if (hostAddress.isNotBlank()) append("&host=").append(enc(hostAddress))
            if (port > 0) append("&port=").append(port)
            if (saltBase64.isNotBlank()) append("&salt=").append(enc(saltBase64))
            append("&max=").append(maxPeople)
        }
    }

    companion object {
        fun parseQrPayload(raw: String): TwinsQrInvite? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("yplay://twins", ignoreCase = true)) return null
            val query = trimmed.substringAfter('?', "")
            if (query.isBlank()) return null
            val params = mutableMapOf<String, String>()
            query.split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = pair.substring(0, idx).lowercase()
                    val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault(pair.substring(idx + 1))
                    params[k] = v
                }
            }
            val code = params["code"]?.trim()?.uppercase()?.take(6).orEmpty()
            if (code.length < 4) return null
            val mode = if (params["mode"].equals("online", ignoreCase = true)) {
                TwinsTransportMode.ONLINE_E2EE
            } else {
                TwinsTransportMode.LAN
            }
            return TwinsQrInvite(
                code = code,
                mode = mode,
                hostAddress = params["host"].orEmpty().trim(),
                port = params["port"]?.toIntOrNull() ?: 0,
                saltBase64 = params["salt"].orEmpty().trim(),
                maxPeople = (params["max"]?.toIntOrNull() ?: 6).coerceIn(2, 12)
            )
        }
    }
}

/**
 * Transport abstraction so zero-backend LAN sockets work offline today,
 * and the blind E2EE Supabase relay plugs into the exact same UI.
 */
interface TwinsTransport {
    fun sendChat(message: TwinsChatMessage)
    fun sendSync(event: TwinsSyncEvent)
    fun leave()
}
