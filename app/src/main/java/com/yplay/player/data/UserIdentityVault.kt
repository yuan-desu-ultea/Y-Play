package com.yplay.player.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Immutable
data class UserIdentityInfo(
    val userIdTag: String,
    val isHardwareSealed: Boolean,
    val survivesReinstall: Boolean
)

/**
 * Generates and locally seals an immutable device-scoped User ID (`YP-XXXX-XXXX-XXXX`):
 * - Derived via SHA-256 from Android's app-signing-scoped `ANDROID_ID` (SSAID) + APK signing certificate digest,
 *   so it survives both app updates and uninstall/reinstall on the same device with the same signing key,
 *   while requiring zero permissions and zero central servers.
 * - Sealed inside private preferences using an Android Keystore `AES/GCM/NoPadding` key (`yplay_id_aes_v1`)
 *   to detect casual tampering on-device.
 */
object UserIdentityVault {
    private const val PREFS_NAME = "yplay_identity_vault"
    private const val KEY_SEALED_BLOB = "sealed_identity_v1"
    private const val KEY_FALLBACK_SEED = "local_seed_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "yplay_id_aes_v1"

    fun derivePublicUserId(seedInput: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("YPlay::Identity::V1::$seedInput".toByteArray(StandardCharsets.UTF_8))
        val hex = digest.take(6).joinToString("") { "%02X".format(it) }
        return "YP-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    @SuppressLint("HardwareIds")
    fun loadOrCreateIdentity(context: Context): UserIdentityInfo {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val androidId = runCatching {
            Settings.Secure.getString(appCtx.contentResolver, Settings.Secure.ANDROID_ID)?.trim().orEmpty()
        }.getOrDefault("")
        val certSha = readSigningCertDigestHex(appCtx)

        val validHardwareId = androidId.length >= 8 && !androidId.equals("9774d56d682e549c", ignoreCase = true)
        val expectedUid = if (validHardwareId) {
            derivePublicUserId("${androidId.lowercase()}::${certSha.lowercase()}")
        } else {
            val savedSeed = prefs.getString(KEY_FALLBACK_SEED, null)?.takeIf { it.isNotBlank() } ?: run {
                val random = ByteArray(16).also { SecureRandom().nextBytes(it) }
                val gen = Base64.encodeToString(random, Base64.NO_WRAP)
                prefs.edit().putString(KEY_FALLBACK_SEED, gen).apply()
                gen
            }
            derivePublicUserId("fallback::$savedSeed::${certSha.lowercase()}")
        }

        val sealedBlob = prefs.getString(KEY_SEALED_BLOB, null)
        if (!sealedBlob.isNullOrBlank()) {
            val unsealed = unsealIdentityJson(sealedBlob)
            if (unsealed != null && unsealed.optString("uid") == expectedUid) {
                return UserIdentityInfo(
                    userIdTag = expectedUid,
                    isHardwareSealed = true,
                    survivesReinstall = validHardwareId
                )
            }
        }

        val payload = JSONObject().apply {
            put("v", 1)
            put("uid", expectedUid)
            put("sig", certSha.take(12))
            put("ts", System.currentTimeMillis())
        }.toString()
        val encrypted = sealIdentityJson(payload)
        if (!encrypted.isNullOrBlank()) {
            prefs.edit().putString(KEY_SEALED_BLOB, encrypted).apply()
        }
        return UserIdentityInfo(
            userIdTag = expectedUid,
            isHardwareSealed = !encrypted.isNullOrBlank(),
            survivesReinstall = validHardwareId
        )
    }

    @Suppress("DEPRECATION")
    private fun readSigningCertDigestHex(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signers = info.signingInfo?.apkContentsSigners
                signers?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return@runCatching "unsigned"
            MessageDigest.getInstance("SHA-256")
                .digest(certBytes)
                .joinToString("") { "%02x".format(it) }
        }.getOrDefault("unsigned")
    }

    private fun getOrCreateAesKey(alias: String = KEY_ALIAS): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    }.getOrNull()

    /** Reusable Keystore AES-256-GCM string encryption helper for sensitive tokens. */
    fun sealString(alias: String, plainText: String): String? = runCatching {
        val key = getOrCreateAesKey(alias) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        Base64.encodeToString(iv, Base64.NO_WRAP) + "." + Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }.getOrNull()

    /** Decrypts a string previously sealed with [sealString]; returns `null` if tampered or unreadable. */
    fun unsealString(alias: String, blob: String): String? = runCatching {
        val parts = blob.split('.', limit = 2)
        if (parts.size != 2) return null
        val key = getOrCreateAesKey(alias) ?: return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }.getOrNull()

    private fun sealIdentityJson(jsonText: String): String? = sealString(KEY_ALIAS, jsonText)

    private fun unsealIdentityJson(blob: String): JSONObject? =
        unsealString(KEY_ALIAS, blob)?.let { runCatching { JSONObject(it) }.getOrNull() }
}
