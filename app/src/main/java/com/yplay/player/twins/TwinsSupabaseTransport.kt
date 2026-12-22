package com.yplay.player.twins

import com.yplay.player.extractor.SharedHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

/**
 * Configuration for the blind E2EE Supabase relay.
 * Use ONLY the project URL and public ANON key — NEVER embed a `service_role` key in the APK.
 */
data class TwinsSupabaseConfig(
    val projectUrl: String,
    val anonKey: String,
    val accessJwt: String = anonKey
) {
    val isConfigured: Boolean
        get() = projectUrl.startsWith("https://", ignoreCase = true) && anonKey.length >= 20

    val cleanBaseUrl: String
        get() = projectUrl.trim().trimEnd('/')
}

/**
 * Zero-trust E2EE relay transport backed by Supabase PostgREST.
 *
 * Security guarantees:
 * 1. Passwords NEVER leave the device (not even hashed).
 * 2. Room codes are hashed with SHA-256 (`room_hash`) before leaving the device.
 * 3. EVERY message, sender name, link preview, queue item, and sync event is encrypted
 *    locally with AES-256-GCM (random 12-byte IV) BEFORE network transmission.
 * 4. Tampered or wrong-key frames fail `AEADBadTagException` and are silently dropped.
 * 5. Zero extra SDK dependencies — reuses Y Play's shared OkHttp HTTP/2 pool.
 */
class TwinsSupabaseTransport(
    private val config: TwinsSupabaseConfig,
    private val roomCode: String,
    private val roomKey: SecretKeySpec,
    private val onChat: (TwinsChatMessage) -> Unit,
    private val onSync: (TwinsSyncEvent) -> Unit,
    private val onError: (String) -> Unit = {}
) : TwinsTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val roomHash = sha256Hex(roomCode)

    @Volatile private var sessionJwt: String = config.accessJwt
    @Volatile private var lastSeenFrameId: Long = 0L
    @Volatile private var closed: Boolean = false
    private var pollJob: Job? = null

    /** Obtains a signed Supabase anonymous JWT so `to authenticated` RLS policies verify `auth.uid()`. */
    private fun ensureSessionJwt(): String? {
        if (sessionJwt != config.anonKey && sessionJwt.count { it == '.' } == 2) return sessionJwt
        return runCatching {
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/auth/v1/signup")
                .addHeader("apikey", config.anonKey)
                .post("{}".toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val msg = resp.body?.string().orEmpty()
                    onError(
                        if (msg.contains("anonymous_provider_disabled")) {
                            "Enable Anonymous Sign-Ins in Supabase Auth"
                        } else {
                            "Supabase Auth failed (HTTP ${resp.code})"
                        }
                    )
                    return null
                }
                val token = JSONObject(resp.body?.string().orEmpty()).optString("access_token")
                if (token.isNotBlank()) {
                    sessionJwt = token
                    token
                } else null
            }
        }.getOrNull()
    }

    fun startPolling(intervalMs: Long = 1_500L) {
        if (!config.isConfigured) {
            onError("Online relay not configured (missing Supabase URL/anon key)")
            return
        }
        pollJob?.cancel()
        pollJob = scope.launch {
            ensureSessionJwt() ?: return@launch
            while (isActive && !closed) {
                fetchNewFrames()
                delay(intervalMs.coerceIn(750L, 10_000L))
            }
        }
    }

    override fun sendChat(message: TwinsChatMessage) {
        val plain = encodeChatPayload(message)
        enqueueEncryptedFrame(plain)
    }

    override fun sendSync(event: TwinsSyncEvent) {
        val plain = encodeSyncPayload(event)
        enqueueEncryptedFrame(plain)
    }

    override fun leave() {
        closed = true
        pollJob?.cancel()
        pollJob = null
    }

    private fun enqueueEncryptedFrame(plainJson: String) {
        if (closed || !config.isConfigured) return
        scope.launch {
            runCatching {
                val jwt = ensureSessionJwt() ?: return@launch
                val bodyJson = buildEncryptedPostBody(roomHash, plainJson, roomKey)
                val req = Request.Builder()
                    .url("${config.cleanBaseUrl}/rest/v1/twins_frames")
                    .addHeader("apikey", config.anonKey)
                    .addHeader("Authorization", "Bearer $jwt")
                    .addHeader("Prefer", "return=minimal")
                    .post(bodyJson.toRequestBody(jsonMedia))
                    .build()
                SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        onError("Relay send failed (HTTP ${resp.code})")
                    }
                }
            }.onFailure { err ->
                onError(err.message ?: "Relay send failed")
            }
        }
    }

    private fun fetchNewFrames() {
        if (closed || !config.isConfigured) return
        runCatching {
            val jwt = ensureSessionJwt() ?: return
            val url = "${config.cleanBaseUrl}/rest/v1/twins_frames" +
                "?room_hash=eq.$roomHash&id=gt.$lastSeenFrameId&order=id.asc&select=id,cipher_b64&limit=64"
            val req = Request.Builder()
                .url(url)
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val id = row.optLong("id", 0L)
                    if (id > lastSeenFrameId) lastSeenFrameId = id
                    val cipher = row.optString("cipher_b64")
                    if (cipher.isBlank()) continue
                    // Strict fail-closed decryption: ignore any frame that doesn't verify under roomKey
                    val plain = runCatching { TwinsCrypto.decrypt(cipher, roomKey) }.getOrNull() ?: continue
                    dispatchDecryptedPayload(plain)
                }
            }
        }
    }

    private fun dispatchDecryptedPayload(plain: String) {
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "chat" -> {
                val lpObj = obj.optJSONObject("link")
                val preview = lpObj?.let {
                    TwinsLinkPreview(
                        url = it.optString("url"),
                        title = it.optString("title"),
                        source = it.optString("source", "Stream"),
                        durationSec = it.optLong("dur", 0L),
                        thumbUrl = it.optString("thumb"),
                        qualityLabel = it.optString("quality")
                    )
                }
                onChat(
                    TwinsChatMessage(
                        id = obj.optString("id"),
                        senderName = obj.optString("sender", "Guest"),
                        senderInitials = obj.optString("initials", "G"),
                        isHost = obj.optBoolean("isHost", false),
                        isSelf = false,
                        text = obj.optString("text"),
                        linkPreview = preview,
                        timestampMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
            "sync" -> {
                onSync(
                    TwinsSyncEvent(
                        action = obj.optString("action"),
                        positionMs = obj.optLong("pos", 0L),
                        mediaUrl = obj.optString("url"),
                        mediaTitle = obj.optString("title"),
                        timestampMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    companion object {
        /** One-way SHA-256 hash so plaintext room codes are never stored in Supabase. */
        fun sha256Hex(roomCode: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(roomCode.trim().uppercase().toByteArray(Charsets.UTF_8))
            return buildString(digest.size * 2) {
                digest.forEach { b -> append("%02x".format(b)) }
            }
        }

        private fun jsonStr(raw: String): String {
            val sb = StringBuilder(raw.length + 2)
            sb.append('"')
            for (ch in raw) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
                }
            }
            sb.append('"')
            return sb.toString()
        }

        /** Produces strictly opaque JSON containing ONLY `room_hash` and AES-256-GCM `cipher_b64`. */
        fun buildEncryptedPostBody(roomHash: String, plainJson: String, key: SecretKeySpec): String {
            val cipherB64 = TwinsCrypto.encrypt(plainJson, key)
            return """{"room_hash":${jsonStr(roomHash)},"cipher_b64":${jsonStr(cipherB64)}}"""
        }

        fun encodeChatPayload(message: TwinsChatMessage): String {
            val linkPart = message.linkPreview?.let { lp ->
                ""","link":{"url":${jsonStr(lp.url)},"title":${jsonStr(lp.title)},"source":${jsonStr(lp.source)},"dur":${lp.durationSec},"thumb":${jsonStr(lp.thumbUrl)},"quality":${jsonStr(lp.qualityLabel)}}"""
            }.orEmpty()
            return """{"type":"chat","id":${jsonStr(message.id)},"sender":${jsonStr(message.senderName)},"initials":${jsonStr(message.senderInitials)},"isHost":${message.isHost},"text":${jsonStr(message.text)},"ts":${message.timestampMs}$linkPart}"""
        }

        fun encodeSyncPayload(event: TwinsSyncEvent): String {
            return """{"type":"sync","action":${jsonStr(event.action)},"pos":${event.positionMs},"url":${jsonStr(event.mediaUrl)},"title":${jsonStr(event.mediaTitle)},"ts":${event.timestampMs}}"""
        }
    }
}
