package com.yplay.player.twins

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Real PBKDF2-HMAC-SHA256 + AES-256-GCM encryption for TWINS rooms.
 * Room passwords never leave the device in plaintext; every frame carries a random 12-byte IV.
 */
object TwinsCrypto {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val KEY_BITS = 256
    private const val PBKDF2_ITERATIONS = 60_000
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val rng = SecureRandom()

    /** Auto-generates an unambiguous 6-character room code (e.g. `YP84K2`). */
    fun generateRoomCode(length: Int = 6): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(CODE_ALPHABET[rng.nextInt(CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    /** Generates a 6-digit numeric TWINS room code matching the approved Create/Join mockups. */
    fun generateNumericRoomCode(length: Int = 6): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(('0' + rng.nextInt(10)))
        }
        return sb.toString()
    }

    fun generateSaltBytes(size: Int = 16): ByteArray = ByteArray(size).also { rng.nextBytes(it) }

    fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(plaintextUtf8: String, key: SecretKeySpec): String {
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextUtf8.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    /** Throws [javax.crypto.AEADBadTagException] if the password/key is wrong or frame was tampered with. */
    fun decrypt(payloadBase64: String, key: SecretKeySpec): String {
        val combined = Base64.getDecoder().decode(payloadBase64)
        require(combined.size > IV_BYTES) { "Malformed encrypted TWINS frame" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ciphertext = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }
}
