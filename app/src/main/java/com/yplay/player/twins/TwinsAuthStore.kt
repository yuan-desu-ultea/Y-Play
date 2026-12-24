package com.yplay.player.twins

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.yplay.player.data.UserIdentityVault
import com.yplay.player.extractor.SharedHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Local session identity persisted in app-private storage (`MODE_PRIVATE`, `allowBackup=false`)
 * with Android Keystore AES-256-GCM sealing for access & refresh tokens.
 * Raw [userId] is NEVER shown to other users unless they are an accepted friend.
 */
@Immutable
data class TwinsAuthSession(
    val userId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val friendCode: String = "",
    val displayName: String = "You",
    val username: String = "",
    val usernameUpdatedAtIso: String = "",
    val avatarUrl: String = "",
    val updatedAtMs: Long = 0L,
    val tierLevel: Int = 1
) {
    val isSignedIn: Boolean get() = userId.isNotBlank() && accessToken.count { it == '.' } == 2
}

@Immutable
data class TwinsNotificationItem(
    val id: String,
    val kind: String,
    val title: String,
    val body: String,
    val createdAtIso: String,
    val read: Boolean = false
)

enum class TwinsFriendStatus { PENDING, ACCEPTED, BLOCKED }

/**
 * Privacy-gated friend card shown inside TWINS invites and party lists.
 * Enforces: `userId` stays hidden (`null`) until friendship is explicitly ACCEPTED.
 */
@Immutable
data class TwinsFriend(
    private val internalUid: String,
    val displayName: String,
    val username: String = "",
    val avatarUrl: String = "",
    val status: TwinsFriendStatus = TwinsFriendStatus.PENDING,
    val isIncoming: Boolean = true,
    val streakDays: Int = 0,
    val tierLevel: Int = 1
) {
    val initials: String
        get() = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"

    /** Returns `null` for non-accepted contacts so internal user IDs never leak to UI. */
    fun visibleUserIdOrNull(): String? = if (status == TwinsFriendStatus.ACCEPTED) internalUid else null

    /** Backend-only UID for accept/reject API mutations — never display this in UI. */
    internal fun internalUidForBackend(): String = internalUid

    /** Only accepted friends can be invited directly to a private TWINS party by name & PFP. */
    fun canInviteToParty(): Boolean = status == TwinsFriendStatus.ACCEPTED
}

data class UsernameCheckResult(
    val available: Boolean,
    val reason: String // "available" | "invalid" | "reserved" | "taken" | "held" | "held_by_you"
)

class TwinsAuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val webpMedia = "image/webp".toMediaType()

    private fun sealToken(value: String): String {
        if (value.isBlank()) return ""
        return UserIdentityVault.sealString(KEYSTORE_TOKEN_ALIAS, value)?.let { "$SEAL_PREFIX$it" } ?: value
    }

    private fun unsealToken(stored: String): String {
        if (stored.isBlank()) return ""
        if (!stored.startsWith(SEAL_PREFIX)) return stored
        return UserIdentityVault.unsealString(KEYSTORE_TOKEN_ALIAS, stored.removePrefix(SEAL_PREFIX)).orEmpty()
    }

    fun loadSession(): TwinsAuthSession {
        val rawAccess = prefs.getString(KEY_ACCESS, "").orEmpty()
        val rawRefresh = prefs.getString(KEY_REFRESH, "").orEmpty()
        val access = unsealToken(rawAccess)
        val refresh = unsealToken(rawRefresh)
        // Transparent one-time upgrade of legacy plaintext tokens to Keystore AES-GCM
        if (rawAccess.isNotBlank() && !rawAccess.startsWith(SEAL_PREFIX)) {
            prefs.edit()
                .putString(KEY_ACCESS, sealToken(access))
                .putString(KEY_REFRESH, sealToken(refresh))
                .apply()
        }
        return TwinsAuthSession(
            userId = prefs.getString(KEY_UID, "").orEmpty(),
            accessToken = access,
            refreshToken = refresh,
            friendCode = prefs.getString(KEY_FRIEND_CODE, "").orEmpty(),
            displayName = prefs.getString(KEY_NAME, "You").orEmpty().ifBlank { "You" },
            username = prefs.getString(KEY_USERNAME, "").orEmpty(),
            usernameUpdatedAtIso = prefs.getString(KEY_USERNAME_UPDATED_AT, "").orEmpty(),
            avatarUrl = prefs.getString(KEY_AVATAR, "").orEmpty(),
            updatedAtMs = prefs.getLong(KEY_UPDATED_AT_MS, 0L),
            tierLevel = prefs.getInt(KEY_TIER_LEVEL, 1).coerceAtLeast(1)
        )
    }

    fun saveSession(session: TwinsAuthSession) {
        prefs.edit()
            .putString(KEY_UID, session.userId)
            .putString(KEY_ACCESS, sealToken(session.accessToken))
            .putString(KEY_REFRESH, sealToken(session.refreshToken))
            .putString(KEY_FRIEND_CODE, session.friendCode)
            .putString(KEY_NAME, session.displayName)
            .putString(KEY_USERNAME, session.username)
            .putString(KEY_USERNAME_UPDATED_AT, session.usernameUpdatedAtIso)
            .putString(KEY_AVATAR, session.avatarUrl)
            .putLong(KEY_UPDATED_AT_MS, session.updatedAtMs)
            .putInt(KEY_TIER_LEVEL, session.tierLevel.coerceAtLeast(1))
            .apply()
    }

    fun signOut() {
        prefs.edit().clear().apply()
    }

    fun signUpWithEmailOtp(
        config: TwinsSupabaseConfig,
        email: String,
        password: String,
        displayName: String
    ): Result<Boolean> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email" }
        require(!DisposableEmailBlocker.isDisposable(cleanEmail)) { "Use a permanent email address" }
        require(password.length >= 6) { "Min 6 characters" }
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
                false
            } else {
                val userObj = json.optJSONObject("user") ?: json
                val identities = userObj.optJSONArray("identities")
                if (identities != null && identities.length() == 0) {
                    error("Account already exists")
                }
                true
            }
        }
    }

    /** Passwordless Email OTP sign-in step 1. */
    fun sendLoginOtp(config: TwinsSupabaseConfig, email: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email" }
        require(!DisposableEmailBlocker.isDisposable(cleanEmail)) { "Use a permanent email address" }
        val body = """{"email":${jsonStr(cleanEmail)},"create_user":false}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/otp")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
    }

    /** Verifies signup, email login, or password recovery 6-digit OTP codes. */
    fun verifyEmailOtp(
        config: TwinsSupabaseConfig,
        email: String,
        otpCode: String,
        displayName: String,
        type: String = "signup"
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        val cleanOtp = otpCode.filter { it.isDigit() }
        require(cleanOtp.length == 6) { "Enter the 6-digit code" }
        val body = """{"type":${jsonStr(type)},"email":${jsonStr(cleanEmail)},"token":${jsonStr(cleanOtp)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/verify")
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
            require(uid.isNotBlank() && token.isNotBlank()) { "Invalid code" }
            val remote = fetchOwnProfile(config, uid, token)
            val session = TwinsAuthSession(
                userId = uid,
                accessToken = token,
                refreshToken = json.optString("refresh_token"),
                friendCode = remote?.friendCode?.ifBlank { null } ?: "YP-${TwinsCrypto.generateRoomCode(4)}",
                displayName = remote?.displayName?.ifBlank { null } ?: displayName.trim().take(24).ifBlank { "You" },
                username = remote?.username.orEmpty(),
                usernameUpdatedAtIso = remote?.usernameUpdatedAtIso.orEmpty(),
                avatarUrl = remote?.avatarUrl.orEmpty(),
                updatedAtMs = System.currentTimeMillis(),
                tierLevel = remote?.tierLevel ?: 1
            )
            saveSession(session)
            if (type == "signup") upsertPrivateProfile(config, session)
            session
        }
    }

    /** Sign in using either Email or `@username` (safe Edge Function never leaks emails). */
    fun signInWithIdentifier(
        config: TwinsSupabaseConfig,
        identifier: String,
        password: String
    ): Result<TwinsAuthSession> {
        val clean = identifier.trim()
        return if ('@' in clean && !clean.startsWith("@")) {
            signInWithPassword(config, clean, password)
        } else {
            signInWithUsername(config, clean, password)
        }
    }

    fun signInWithUsername(
        config: TwinsSupabaseConfig,
        username: String,
        password: String
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanUser = username.trim().removePrefix("@").lowercase()
        require(isValidUsername(cleanUser)) { "Enter a valid username" }
        require(password.isNotBlank()) { "Enter your password" }
        val body = """{"username":${jsonStr(cleanUser)},"password":${jsonStr(password)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/functions/v1/auth-login-by-username")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            parseLoginSession(config, raw, fallbackName = cleanUser)
        }
    }

    fun signInWithPassword(
        config: TwinsSupabaseConfig,
        email: String,
        password: String
    ): Result<TwinsAuthSession> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email" }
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
            parseLoginSession(config, raw, fallbackName = cleanEmail.substringBefore('@').take(24))
        }
    }

    private fun parseLoginSession(config: TwinsSupabaseConfig, raw: String, fallbackName: String): TwinsAuthSession {
        val json = JSONObject(raw)
        val userObj = json.optJSONObject("user")
        val uid = userObj?.optString("id").orEmpty()
        val token = json.optString("access_token")
        val savedName = userObj?.optJSONObject("user_metadata")?.optString("display_name")
            ?.takeIf { it.isNotBlank() } ?: fallbackName
        require(uid.isNotBlank() && token.isNotBlank()) { "Invalid login response" }
        val existing = loadSession()
        val remote = fetchOwnProfile(config, uid, token)
        val session = TwinsAuthSession(
            userId = uid,
            accessToken = token,
            refreshToken = json.optString("refresh_token"),
            friendCode = remote?.friendCode?.ifBlank { null }
                ?: existing.friendCode.takeIf { existing.userId == uid && it.isNotBlank() }
                ?: "YP-${TwinsCrypto.generateRoomCode(4)}",
            displayName = remote?.displayName?.ifBlank { null } ?: savedName,
            username = remote?.username.orEmpty(),
            usernameUpdatedAtIso = remote?.usernameUpdatedAtIso.orEmpty(),
            avatarUrl = remote?.avatarUrl.orEmpty(),
            updatedAtMs = System.currentTimeMillis(),
            tierLevel = remote?.tierLevel ?: 1
        )
        saveSession(session)
        if (remote == null) upsertPrivateProfile(config, session)
        return session
    }

    fun resendSignupOtp(config: TwinsSupabaseConfig, email: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email" }
        val body = """{"type":"signup","email":${jsonStr(cleanEmail)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/resend")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
    }

    /** Step 1 of Reset Password: sends recovery OTP code (`{{ .Token }}`) via email only. */
    fun sendPasswordReset(config: TwinsSupabaseConfig, email: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        val cleanEmail = email.trim().lowercase()
        require(isValidEmail(cleanEmail)) { "Enter a valid email" }
        require(!DisposableEmailBlocker.isDisposable(cleanEmail)) { "Use a permanent email address" }
        val body = """{"email":${jsonStr(cleanEmail)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/recover")
            .addHeader("apikey", config.anonKey)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
    }

    /** Step 3 of Reset Password: sets new password using the verified recovery session JWT. */
    fun updatePassword(config: TwinsSupabaseConfig, accessToken: String, newPassword: String): Result<Unit> = runCatching {
        require(config.isConfigured) { "Service unavailable" }
        require(newPassword.length >= 6) { "Min 6 characters" }
        val body = """{"password":${jsonStr(newPassword)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/auth/v1/user")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer $accessToken")
            .put(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
    }

    // ---- Username Check, Hold & Atomic Save ----

    fun checkUsernameAvailable(config: TwinsSupabaseConfig, candidate: String): Result<UsernameCheckResult> = runCatching {
        val clean = candidate.trim().removePrefix("@").lowercase()
        if (!isValidUsername(clean)) return@runCatching UsernameCheckResult(false, "invalid")
        require(config.isConfigured) { "Service unavailable" }
        val session = loadSession()
        val authHeader = if (session.isSignedIn) "Bearer ${session.accessToken}" else "Bearer ${config.anonKey}"
        val body = """{"p_candidate":${jsonStr(clean)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/is_username_available")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", authHeader)
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            val o = JSONObject(raw)
            UsernameCheckResult(o.optBoolean("available", false), o.optString("reason", "taken"))
        }
    }

    fun claimUsernameHold(config: TwinsSupabaseConfig, candidate: String, lockSeconds: Int = 60): Result<UsernameCheckResult> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val clean = candidate.trim().removePrefix("@").lowercase()
        val body = """{"p_candidate":${jsonStr(clean)},"p_lock_seconds":${lockSeconds.coerceIn(15, 120)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/claim_username_hold")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            val o = JSONObject(raw)
            UsernameCheckResult(o.optBoolean("available", false), o.optString("reason", "held"))
        }
    }

    fun saveUsernameAtomic(config: TwinsSupabaseConfig, candidate: String): Result<TwinsAuthSession> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val clean = candidate.trim().removePrefix("@")
        require(isValidUsername(clean)) { "3–24 chars: letters, digits, . or _" }
        val body = """{"p_candidate":${jsonStr(clean)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/save_username_atomic")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = extractAuthError(raw, resp.code)
                when {
                    msg.contains("USERNAME_COOLDOWN:") -> error(msg)
                    raw.contains("23505") -> error("Username taken")
                    msg.contains("USERNAME_RESERVED") -> error("Unavailable")
                    else -> error(msg)
                }
            }
            val o = JSONObject(raw)
            val updated = session.copy(
                username = o.optString("username", clean),
                usernameUpdatedAtIso = o.optString("username_updated_at"),
                updatedAtMs = System.currentTimeMillis()
            )
            saveSession(updated)
            updated
        }
    }

    fun updateDisplayName(config: TwinsSupabaseConfig, displayName: String): Result<TwinsAuthSession> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val clean = displayName.trim().take(24).ifBlank { "You" }
        val body = """{"display_name":${jsonStr(clean)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?uid=eq.${session.userId}")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
        val updated = session.copy(displayName = clean, updatedAtMs = System.currentTimeMillis())
        saveSession(updated)
        updated
    }

    /** Uploads flattened 256x256 WebP avatar to `avatars/<uid>/avatar.webp` with upsert & updates profile path. */
    fun uploadAvatarWebp(config: TwinsSupabaseConfig, webpBytes: ByteArray): Result<TwinsAuthSession> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val relPath = "${session.userId}/avatar.webp"
        val uploadReq = Request.Builder()
            .url("${config.cleanBaseUrl}/storage/v1/object/avatars/$relPath")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("x-upsert", "true")
            .post(webpBytes.toRequestBody(webpMedia))
            .build()
        SharedHttpClient.instance.client.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
        val nowMs = System.currentTimeMillis()
        val patchBody = """{"avatar_url":${jsonStr(relPath)}}"""
        val patchReq = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?uid=eq.${session.userId}")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .patch(patchBody.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(patchReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
        val updated = session.copy(avatarUrl = relPath, updatedAtMs = nowMs)
        saveSession(updated)
        updated
    }

    /** Removes the user's avatar from Storage (`avatars/<uid>/avatar.webp`) and clears `twins_profiles.avatar_url`. */
    fun removeAvatar(config: TwinsSupabaseConfig): Result<TwinsAuthSession> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val relPath = "${session.userId}/avatar.webp"
        val delReq = Request.Builder()
            .url("${config.cleanBaseUrl}/storage/v1/object/avatars/$relPath")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .delete()
            .build()
        SharedHttpClient.instance.client.newCall(delReq).execute().close()
        val patchBody = """{"avatar_url":""}"""
        val patchReq = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?uid=eq.${session.userId}")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .patch(patchBody.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(patchReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
        val updated = session.copy(avatarUrl = "", updatedAtMs = System.currentTimeMillis())
        saveSession(updated)
        updated
    }

    fun deleteAccount(config: TwinsSupabaseConfig): Result<Unit> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/functions/v1/delete-account")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post("{}".toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
        }
        signOut()
    }

    private data class RemoteProfile(
        val friendCode: String,
        val displayName: String,
        val username: String,
        val usernameUpdatedAtIso: String,
        val avatarUrl: String,
        val tierLevel: Int
    )

    private fun fetchOwnProfile(config: TwinsSupabaseConfig, uid: String, jwt: String): RemoteProfile? {
        return runCatching {
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?uid=eq.$uid&select=friend_code,display_name,username,username_updated_at,avatar_url,tier_level&limit=1")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
                val row = arr.optJSONObject(0) ?: return@use null
                RemoteProfile(
                    friendCode = row.optString("friend_code"),
                    displayName = row.optString("display_name"),
                    username = if (row.isNull("username")) "" else row.optString("username"),
                    usernameUpdatedAtIso = if (row.isNull("username_updated_at")) "" else row.optString("username_updated_at"),
                    avatarUrl = row.optString("avatar_url"),
                    tierLevel = row.optInt("tier_level", 1).coerceAtLeast(1)
                )
            }
        }.getOrNull()
    }

    private fun upsertPrivateProfile(config: TwinsSupabaseConfig, session: TwinsAuthSession): Result<Unit> = runCatching {
        val safeAvatar = TwinsSupabaseTransport.sanitizeRemoteAvatar(session.avatarUrl)
        val body = """{"uid":${jsonStr(session.userId)},"display_name":${jsonStr(session.displayName)},"avatar_url":${jsonStr(safeAvatar)},"friend_code":${jsonStr(session.friendCode)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Profile sync failed (${resp.code})")
        }
    }

    /** Refreshes JWT ONLY when expiring within 60 seconds (zero redundant network churn). */
    fun refreshSessionIfNeeded(config: TwinsSupabaseConfig, force: Boolean = false): TwinsAuthSession {
        val cur = loadSession()
        if (!cur.isSignedIn || cur.refreshToken.isBlank() || !config.isConfigured) return cur
        if (!force && !isJwtExpiringSoon(cur.accessToken, skewSeconds = 60L)) return cur
        return runCatching {
            val body = """{"refresh_token":${jsonStr(cur.refreshToken)}}"""
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", config.anonKey)
                .post(body.toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching cur
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token")
                val newRefresh = json.optString("refresh_token").ifBlank { cur.refreshToken }
                if (newAccess.count { it == '.' } != 2) return@runCatching cur
                val updated = cur.copy(accessToken = newAccess, refreshToken = newRefresh)
                saveSession(updated)
                updated
            }
        }.getOrDefault(cur)
    }

    /** Fetches accepted & pending friend relationships (names/usernames/PFPs/streaks/badges hidden until accepted). */
    fun fetchFriends(config: TwinsSupabaseConfig): Result<List<TwinsFriend>> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in to load friends" }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?select=owner_uid,friend_uid,status,streak_days")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()
        val rows = SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not load friends (HTTP ${resp.code})")
            JSONArray(resp.body?.string().orEmpty())
        }
        data class Link(val uid: String, val status: TwinsFriendStatus, val incoming: Boolean, val streak: Int)
        val links = buildList {
            for (i in 0 until rows.length()) {
                val o = rows.optJSONObject(i) ?: continue
                val owner = o.optString("owner_uid")
                val friend = o.optString("friend_uid")
                val isIncoming = friend == session.userId
                val other = if (owner == session.userId) friend else owner
                val st = when (o.optString("status")) {
                    "accepted" -> TwinsFriendStatus.ACCEPTED
                    "blocked" -> TwinsFriendStatus.BLOCKED
                    else -> TwinsFriendStatus.PENDING
                }
                if (other.isNotBlank() && st != TwinsFriendStatus.BLOCKED) {
                    add(Link(other, st, isIncoming, o.optInt("streak_days", 0).coerceAtLeast(0)))
                }
            }
        }
        if (links.isEmpty()) return@runCatching emptyList()

        val profReq = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?select=uid,display_name,username,avatar_url,tier_level")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()
        data class ProfInfo(val name: String, val username: String, val avatar: String, val tier: Int)
        val profMap = mutableMapOf<String, ProfInfo>()
        runCatching {
            SharedHttpClient.instance.client.newCall(profReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val uid = p.optString("uid")
                    if (uid.isNotBlank()) {
                        profMap[uid] = ProfInfo(
                            name = p.optString("display_name", "Friend"),
                            username = if (p.isNull("username")) "" else p.optString("username"),
                            avatar = p.optString("avatar_url"),
                            tier = p.optInt("tier_level", 1).coerceAtLeast(1)
                        )
                    }
                }
            }
        }

        links.map { link ->
            val info = profMap[link.uid]
            val accepted = link.status == TwinsFriendStatus.ACCEPTED
            TwinsFriend(
                internalUid = link.uid,
                displayName = if (accepted) (info?.name ?: "Friend") else if (link.incoming) "New request" else "Sent request",
                username = if (accepted) (info?.username.orEmpty()) else "",
                avatarUrl = if (accepted) (info?.avatar.orEmpty()) else "",
                status = link.status,
                isIncoming = link.incoming,
                streakDays = if (accepted) link.streak else 0,
                tierLevel = if (accepted) (info?.tier ?: 1) else 1
            )
        }
    }

    /** Sends a friend request by either `@username` or `YP-XXXX` friend code. */
    fun sendFriendRequestByIdentifier(config: TwinsSupabaseConfig, raw: String): Result<String> {
        val clean = raw.trim()
        return if (clean.uppercase().startsWith("YP-") && clean.length in 6..16) {
            sendFriendRequestByCode(config, clean)
        } else {
            sendFriendRequestByUsername(config, clean)
        }
    }

    fun sendFriendRequestByUsername(config: TwinsSupabaseConfig, rawUsername: String): Result<String> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val clean = rawUsername.trim().removePrefix("@").lowercase()
        require(isValidUsername(clean)) { "Enter a valid username" }
        val body = """{"p_username":${jsonStr(clean)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/request_friend_by_username")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            when (raw.trim().trim('"')) {
                "already_friends" -> "Already friends"
                "already_pending" -> "Already pending"
                else -> "Request sent"
            }
        }
    }

    fun sendFriendRequestByCode(config: TwinsSupabaseConfig, rawCode: String): Result<String> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val code = rawCode.trim().uppercase()
        require(code.length in 6..16) { "Enter a valid friend code" }
        val body = """{"p_code":${jsonStr(code)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/request_friend_by_code")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error(extractAuthError(raw, resp.code))
            when (raw.trim().trim('"')) {
                "already_friends" -> "Already friends"
                "already_pending" -> "Already pending"
                else -> "Request sent"
            }
        }
    }

    fun recordFriendWatchStreak(config: TwinsSupabaseConfig, friendUid: String): Result<Int> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val body = """{"p_friend_uid":${jsonStr(friendUid)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/record_friend_watch_streak")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching 0
            resp.body?.string()?.trim()?.toIntOrNull() ?: 0
        }
    }

    fun blockFriend(config: TwinsSupabaseConfig, otherUid: String): Result<Unit> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val body = """{"status":"blocked"}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?or=(and(owner_uid.eq.${session.userId},friend_uid.eq.$otherUid),and(owner_uid.eq.$otherUid,friend_uid.eq.${session.userId}))")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not block user")
        }
    }

    fun acceptFriend(config: TwinsSupabaseConfig, otherUid: String): Result<Unit> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val body = """{"status":"accepted"}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?owner_uid=eq.$otherUid&friend_uid=eq.${session.userId}")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .patch(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not accept request")
        }
    }

    fun removeOrRejectFriend(config: TwinsSupabaseConfig, otherUid: String): Result<Unit> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?or=(and(owner_uid.eq.${session.userId},friend_uid.eq.$otherUid),and(owner_uid.eq.$otherUid,friend_uid.eq.${session.userId}))")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .delete()
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not remove friend")
        }
    }

    fun fetchUnreadNotifications(config: TwinsSupabaseConfig): Result<List<TwinsNotificationItem>> = runCatching {
        val session = refreshSessionIfNeeded(config)
        if (!session.isSignedIn || !config.isConfigured) return@runCatching emptyList()
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/notifications?read_at=is.null&order=created_at.desc&limit=5")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            val arr = JSONArray(resp.body?.string().orEmpty())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        TwinsNotificationItem(
                            id = o.optString("id"),
                            kind = o.optString("kind"),
                            title = o.optString("title"),
                            body = o.optString("body"),
                            createdAtIso = o.optString("created_at"),
                            read = !o.isNull("read_at")
                        )
                    )
                }
            }
        }
    }

    fun markNotificationRead(config: TwinsSupabaseConfig, notifId: String): Result<Unit> = runCatching {
        val session = refreshSessionIfNeeded(config)
        if (!session.isSignedIn || !config.isConfigured) return@runCatching
        val body = """{"read_at":${jsonStr(java.time.Instant.now().toString())}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/notifications?id=eq.$notifId")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .patch(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().close()
    }

    private fun extractAuthError(raw: String, code: Int): String = runCatching {
        val o = JSONObject(raw)
        o.optString("msg")
            .ifBlank { o.optString("error_description") }
            .ifBlank { o.optString("message") }
            .ifBlank { o.optString("error") }
            .ifBlank { "Error ($code)" }
    }.getOrDefault("Error ($code)")

    companion object {
        private val EMAIL_RE = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        private val USERNAME_RE = Regex("^[a-zA-Z0-9._]{3,24}$")
        private const val KEYSTORE_TOKEN_ALIAS = "yplay_twins_tok_aes_v1"
        private const val SEAL_PREFIX = "enc1:"

        fun isValidEmail(email: String): Boolean = EMAIL_RE.matches(email.trim())
        fun isValidUsername(username: String): Boolean =
            USERNAME_RE.matches(username.trim().removePrefix("@"))

        /** Parses JWT `exp` claim locally without any network round-trip. */
        fun isJwtExpiringSoon(jwt: String, skewSeconds: Long = 60L, nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
            val parts = jwt.split('.')
            if (parts.size != 3) return true
            return runCatching {
                val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
                val exp = JSONObject(String(payloadBytes, StandardCharsets.UTF_8)).optLong("exp", 0L)
                if (exp <= 0L) false else exp <= nowEpochSec + skewSeconds
            }.getOrDefault(false)
        }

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
        private const val KEY_USERNAME = "username"
        private const val KEY_USERNAME_UPDATED_AT = "username_updated_at"
        private const val KEY_AVATAR = "avatar_url"
        private const val KEY_UPDATED_AT_MS = "updated_at_ms"
        private const val KEY_TIER_LEVEL = "tier_level"
    }
}
