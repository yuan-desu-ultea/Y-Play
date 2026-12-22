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
    val status: TwinsFriendStatus = TwinsFriendStatus.PENDING,
    val isIncoming: Boolean = true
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
                // Supabase returns 200 with empty identities when email is already registered
                val userObj = json.optJSONObject("user") ?: json
                val identities = userObj.optJSONArray("identities")
                if (identities != null && identities.length() == 0) {
                    error("Account already exists — switch to Sign In")
                }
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
            val remoteProfile = fetchOwnProfile(config, uid, token)
            val stableCode = remoteProfile?.first?.takeIf { it.isNotBlank() }
                ?: existing.friendCode.takeIf { existing.userId == uid && it.isNotBlank() }
                ?: "YP-${TwinsCrypto.generateRoomCode(4)}"
            val stableName = remoteProfile?.second?.takeIf { it.isNotBlank() } ?: savedName
            val session = TwinsAuthSession(
                userId = uid,
                accessToken = token,
                refreshToken = json.optString("refresh_token"),
                friendCode = stableCode,
                displayName = stableName,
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

    private fun fetchOwnProfile(config: TwinsSupabaseConfig, uid: String, jwt: String): Pair<String, String>? {
        return runCatching {
            val req = Request.Builder()
                .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?uid=eq.$uid&select=friend_code,display_name&limit=1")
                .addHeader("apikey", config.anonKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()
                .build()
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = org.json.JSONArray(resp.body?.string().orEmpty())
                val row = arr.optJSONObject(0) ?: return@use null
                row.optString("friend_code") to row.optString("display_name")
            }
        }.getOrNull()
    }

    private fun upsertPrivateProfile(config: TwinsSupabaseConfig, session: TwinsAuthSession) {
        runCatching {
            val safeAvatar = TwinsSupabaseTransport.sanitizeRemoteAvatar(session.avatarUrl)
            val body = """{"uid":${jsonStr(session.userId)},"display_name":${jsonStr(session.displayName)},"avatar_url":${jsonStr(safeAvatar)},"friend_code":${jsonStr(session.friendCode)}}"""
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

    /** Refreshes an expired JWT silently if a refresh token is stored. */
    fun refreshSessionIfNeeded(config: TwinsSupabaseConfig): TwinsAuthSession {
        val cur = loadSession()
        if (!cur.isSignedIn || cur.refreshToken.isBlank() || !config.isConfigured) return cur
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

    /** Fetches accepted & pending friend relationships (names/PFPs only visible for accepted friends under RLS). */
    fun fetchFriends(config: TwinsSupabaseConfig): Result<List<TwinsFriend>> = runCatching {
        val session = loadSession()
        require(session.isSignedIn && config.isConfigured) { "Sign in to load friends" }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?select=owner_uid,friend_uid,status")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()
        val rows = SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not load friends (HTTP ${resp.code})")
            org.json.JSONArray(resp.body?.string().orEmpty())
        }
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
                if (other.isNotBlank() && st != TwinsFriendStatus.BLOCKED) add(Triple(other, st, isIncoming))
            }
        }
        if (links.isEmpty()) return@runCatching emptyList()

        // Accepted friend profiles are returned by RLS; pending rows stay hidden (name falls back cleanly)
        val profReq = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_profiles?select=uid,display_name,avatar_url")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .get()
            .build()
        val profMap = mutableMapOf<String, Pair<String, String>>()
        runCatching {
            SharedHttpClient.instance.client.newCall(profReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = org.json.JSONArray(resp.body?.string().orEmpty())
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    val uid = p.optString("uid")
                    if (uid.isNotBlank()) profMap[uid] = p.optString("display_name", "Friend") to p.optString("avatar_url")
                }
            }
        }

        links.map { (otherUid, st, isIncoming) ->
            val info = profMap[otherUid]
            TwinsFriend(
                internalUid = otherUid,
                displayName = if (st == TwinsFriendStatus.ACCEPTED) (info?.first ?: "Friend") else if (isIncoming) "Incoming request" else "Sent request",
                avatarUrl = if (st == TwinsFriendStatus.ACCEPTED) (info?.second.orEmpty()) else "",
                status = st,
                isIncoming = isIncoming
            )
        }
    }

    /** Sends a pending friend request using a shareable `YP-XXXX` friend code via privacy-safe RPC. */
    fun sendFriendRequestByCode(config: TwinsSupabaseConfig, rawCode: String): Result<String> = runCatching {
        val session = refreshSessionIfNeeded(config)
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val code = rawCode.trim().uppercase()
        require(code.length in 6..16) { "Enter a valid friend code (e.g. YP-XXXX)" }
        val body = """{"p_code":${jsonStr(code)}}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/rpc/request_friend_by_code")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 404 || raw.contains("PGRST202")) {
                    error("Friend-code lookup isn't enabled on server yet — run updated twins_friends_auth.sql")
                }
                error(extractAuthError(raw, resp.code))
            }
            when (raw.trim().trim('"')) {
                "already_friends" -> "Already friends"
                "already_pending" -> "Friend request already pending"
                else -> "Friend request sent"
            }
        }
    }

    /** Sends a pending friend request by target UUID (when shared inside a room/QR). */
    fun sendFriendRequest(config: TwinsSupabaseConfig, targetUid: String): Result<Unit> = runCatching {
        val session = loadSession()
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val body = """{"owner_uid":${jsonStr(session.userId)},"friend_uid":${jsonStr(targetUid)},"status":"pending"}"""
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .addHeader("Prefer", "return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not send request (HTTP ${resp.code})")
        }
    }

    fun acceptFriend(config: TwinsSupabaseConfig, otherUid: String): Result<Unit> = runCatching {
        val session = loadSession()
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
            if (!resp.isSuccessful) error("Could not accept request (HTTP ${resp.code})")
        }
    }

    fun removeOrRejectFriend(config: TwinsSupabaseConfig, otherUid: String): Result<Unit> = runCatching {
        val session = loadSession()
        require(session.isSignedIn && config.isConfigured) { "Sign in first" }
        val req = Request.Builder()
            .url("${config.cleanBaseUrl}/rest/v1/twins_friends?or=(and(owner_uid.eq.${session.userId},friend_uid.eq.$otherUid),and(owner_uid.eq.$otherUid,friend_uid.eq.${session.userId}))")
            .addHeader("apikey", config.anonKey)
            .addHeader("Authorization", "Bearer ${session.accessToken}")
            .delete()
            .build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Could not remove friend (HTTP ${resp.code})")
        }
    }

    private fun extractAuthError(raw: String, code: Int): String = runCatching {
        val o = JSONObject(raw)
        o.optString("msg")
            .ifBlank { o.optString("error_description") }
            .ifBlank { o.optString("message") }
            .ifBlank { o.optString("error") }
            .ifBlank { "Auth error ($code)" }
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
