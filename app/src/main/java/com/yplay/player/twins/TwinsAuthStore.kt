package com.yplay.player.twins

import android.content.Context
import androidx.compose.runtime.Immutable
import com.yplay.player.extractor.SharedHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Local session identity persisted in app-private storage (`MODE_PRIVATE`, `allowBackup=false`).
 * Raw [userId] is NEVER shown to other users unless they are an accepted friend.
 */
@Immutable
data class TwinsAuthSession(
    val userId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val friendCode: String = "",
    val displayName: String = "You",
    val avatarUrl: String = ""
) {
    val isSignedIn: Boolean get() = userId.isNotBlank() && accessToken.count { it == '.' } == 2
}

enum class TwinsFriendStatus { PENDING, ACCEPTED, BLOCKED }

/**
 * Privacy-gated friend card shown inside TWINS invites and party lists.
 * Enforces: `userId` stays hidden (`null`) until friendship is explicitly ACCEPTED.
 */
@Immutable
data class TwinsFriend(
    private val internalUid: String,
    val displayName: String,
    val avatarUrl: String = "",
    val status: TwinsFriendStatus = TwinsFriendStatus.PENDING
) {
    val initials: String
        get() = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"

    /** Returns `null` for non-accepted contacts so internal user IDs never leak. */
    fun visibleUserIdOrNull(): String? = if (status == TwinsFriendStatus.ACCEPTED) internalUid else null

    /** Only accepted friends can be invited directly to a private TWINS party by name & PFP. */
    fun canInviteToParty(): Boolean = status == TwinsFriendStatus.ACCEPTED
}

class TwinsAuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun loadSession(): TwinsAuthSession {
        return TwinsAuthSession(
            userId = prefs.getString(KEY_UID, "").orEmpty(),
            accessToken = prefs.getString(KEY_ACCESS, "").orEmpty(),
            refreshToken = prefs.getString(KEY_REFRESH, "").orEmpty(),
            friendCode = prefs.getString(KEY_FRIEND_CODE, "").orEmpty(),
            displayName = prefs.getString(KEY_NAME, "You").orEmpty().ifBlank { "You" },
            avatarUrl = prefs.getString(KEY_AVATAR, "").orEmpty()
        )
    }

    fun saveSession(session: TwinsAuthSession) {
        prefs.edit()
            .putString(KEY_UID, session.userId)
            .putString(KEY_ACCESS, session.accessToken)
            .putString(KEY_REFRESH, session.refreshToken)
            .putString(KEY_FRIEND_CODE, session.friendCode)
            .putString(KEY_NAME, session.displayName)
            .putString(KEY_AVATAR, session.avatarUrl)
            .apply()
    }

    fun signOut() {
        prefs.edit().clear().apply()
    }

    /**
     * Step 1 of Sign Up: creates the account and triggers Supabase's native 6-digit email OTP.
     * Returns `true` when email OTP verification is required before entering TWINS.
     */
    fun signUpWithEmailOtp(
        config: TwinsSupabaseConfig,
        email: String,
        password: String,
        displayName: String
    ): Result<Boolean> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email address" }
        require(password.length >= 6) { "Password must be at least 6 characters" }
        val cleanName = displayName.trim().take(24).ifBlank { "You" }

        val body = """{"email":${jsonStr(cleanEmail)},"password":${jsonStr(password)},"data":{"display_name":${jsonStr(cleanName)}}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/signup")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            val json = JSONObject(raw)
            val token = json.optString("access_token")
            if (token.isNotBlank()) {
                val uid = json.optJSONObject("user")?.optString("id").orEmpty()
                val session = TwinsAuthSession(
                    userId = uid,
                    accessToken = token,
                    refreshToken = json.optString("refresh_token"),
                    friendCode = "YP-${TwinsCrypto.generateRoomCode(4)}",
                    displayName = cleanName
                )
                saveSession(session)
                upsertPrivateProfile(config, session)
                false // Signed in immediately (email confirm disabled on server)
            } else {
                true // 6-digit OTP email sent; user must verify via verifyEmailOtp()
            }
        }
    }

    /** Step 2 of Sign Up: verifies the 6-digit email OTP and unlocks the private TWINS profile. */
    fun verifyEmailOtp(
        config: TwinsSupabaseConfig,
        email: String,
        otpCode: String,
        displayName: String
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val cleanEmail = email.trim().lowercase()
        val cleanOtp = otpCode.filter { it.isDigit() }
        require(cleanOtp.length == 6) { "Enter the 6-digit verification code" }
        val body = """{"type":"signup","email":${jsonStr(cleanEmail)},"token":${jsonStr(cleanOtp)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/verify")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            val json = JSONObject(raw)
            val uid = json.optJSONObject("user")?.optString("id").orEmpty()
            val token = json.optString("access_token")
            require(uid.isNotBlank() && token.isNotBlank()) { "Verification did not return a session" }
            val session = TwinsAuthSession(
                userId = uid,
                accessToken = token,
                refreshToken = json.optString("refresh_token"),
                friendCode = "YP-${TwinsCrypto.generateRoomCode(4)}",
                displayName = displayName.trim().take(24).ifBlank { "You" }
            )
            saveSession(session)
            upsertPrivateProfile(config, session)
            session
        }
    }

    /** Signs in an existing verified email + password account. */
    fun signInWithPassword(
        config: TwinsSupabaseConfig,
        email: String,
        password: String
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email address" }
        require(password.isNotBlank()) { "Enter your password" }
        val body = """{"email":${jsonStr(cleanEmail)},"password":${jsonStr(password)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/token?grant_type=password")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            val json = JSONObject(raw)
            val userObj = json.optJSONObject("user")
            val uid = userObj?.optString("id").orEmpty()
            val token = json.optString("access_token")
            val savedName = userObj?.optJSONObject("user_metadata")?.optString("display_name")
                ?.takeIf { it.isNotBlank() } ?: cleanEmail.substringBefore('@').take(24)
            require(uid.isNotBlank() && token.isNotBlank()) { "Invalid login response" }
            val existing = loadSession()
            val session = TwinsAuthSession(
                userId = uid,
                accessToken = token,
                refreshToken = json.optString("refresh_token"),
                friendCode = existing.friendCode.ifBlank { "YP-${TwinsCrypto.generateRoomCode(4)}" },
                displayName = savedName,
                avatarUrl = existing.avatarUrl
            )
            saveSession(session)
            upsertPrivateProfile(config, session)
            session
        }
    }

    /** Resends the 6-digit signup OTP email. */
    fun resendSignupOtp(config: TwinsSupabaseConfig, email: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email address" }
        val body = """{"type":"signup","email":${jsonStr(cleanEmail)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/resend")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not resend OTP (HTTP ${resp.code})")
        }
    }

    /** Sends a password-reset email via Supabase Auth. */
    fun sendPasswordReset(config: TwinsSupabaseConfig, email: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email address" }
        val body = """{"email":${jsonStr(cleanEmail)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/recover")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not send reset email (HTTP ${resp.code})")
        }
    }

    private fun upsertPrivateProfile(config: TwinsSupabaseConfig, session: TwinsAuthSession) {
        runCatching {
            val body = """{"uid":${jsonStr(session.userId)},"display_name":${jsonStr(session.displayName)},"avatar_url":${jsonStr(session.avatarUrl)},"friend_code":${jsonStr(session.friendCode)}}"""
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_profiles")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(body.toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().close()
        }
    }

    private fun extractAuthError(raw: String, code: Int): String = runCatching {
        val o = JSONObject(raw)
        o.optString("msg").ifBlank { o.optString("error_description").ifBlank { "Auth error ($code)" } }
    }.getOrDefault("Auth error ($code)")

    /**
     * Signs in anonymously via Supabase Auth, stores the signed `uid` locally, and creates/updates
     * the private `twins_profiles` row (readable only by self or accepted friends via RLS).
     */
    fun signInAndSaveProfile(
        config: TwinsSupabaseConfig,
        displayName: String,
        avatarUrl: String = ""
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Supabase not configured" }
        val existing = loadSession()
        val session = if (existing.isSignedIn) {
            existing.copy(
                displayName = displayName.trim().take(24).ifBlank { "You" },
                avatarUrl = avatarUrl.trim().take(512)
            )
        } else {
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/auth/v1/signup")
                .addHeader("apikey", config.anonKey)
                .post("{}".toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (raw.contains("anonymous_provider_disabled")) {
                        error("Enable Allow anonymous sign-ins in Supabase Auth")
                    }
                    error("Auth failed (HTTP ${resp.code})")
                }
                val json = JSONObject(raw)
                val uid = json.optJSONObject("user")?.optString("id").orEmpty()
                val token = json.optString("access_token")
                val refresh = json.optString("refresh_token")
                require(uid.isNotBlank() && token.isNotBlank()) { "Invalid auth response" }
                TwinsAuthSession(
                    userId = uid,
                    accessToken = token,
                    refreshToken = refresh,
                    friendCode = "YP-${TwinsCrypto.generateRoomCode(4)}",
                    displayName = displayName.trim().take(24).ifBlank { "You" },
                    avatarUrl = avatarUrl.trim().take(512)
                )
            }
        }
        saveSession(session)
        // Best-effort profile upsert (strictly owned by auth.uid() via RLS)
        runCatching {
            val body = JSONObject()
                .put("uid", session.userId)
                .put("display_name", session.displayName)
                .put("avatar_url", session.avatarUrl)
                .put("friend_code", session.friendCode)
                .toString()
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_profiles")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer ${session.accessToken}")
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(body.toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().close()
        }
        session
    }

    companion object {
        private val EMAIL_RE = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

        fun isValidEmail(email: String): Boolean = EMAIL_RE.matches(email.trim())

        internal fun jsonStr(raw: String): String {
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

        private const val PREFS_NAME = "twins_auth_prefs"
        private const val KEY_UID = "uid"
        private const val KEY_ACCESS = "access_token"
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_FRIEND_CODE = "friend_code"
        private const val KEY_NAME = "display_name"
        private const val KEY_AVATAR = "avatar_url"
    }
}
