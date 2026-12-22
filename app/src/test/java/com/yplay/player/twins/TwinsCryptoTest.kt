package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class TwinsCryptoTest {

    @Test
    fun generateRoomCode_isSixUnambiguousCharsAndRandom() {
        val c1 = TwinsCrypto.generateRoomCode()
        val c2 = TwinsCrypto.generateRoomCode()
        assertEquals(6, c1.length)
        assertTrue(c1.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
        assertNotEquals(c1, c2)
    }

    @Test
    fun encryptDecrypt_roundTripWithSamePassword() {
        val salt = TwinsCrypto.generateSaltBytes()
        val key = TwinsCrypto.deriveKey("crimson99", salt)
        val plain = """{"type":"chat","text":"Watch this"}"""
        val enc1 = TwinsCrypto.encrypt(plain, key)
        val enc2 = TwinsCrypto.encrypt(plain, key)
        assertNotEquals("Random IV should produce distinct ciphertexts", enc1, enc2)
        assertEquals(plain, TwinsCrypto.decrypt(enc1, key))
        assertEquals(plain, TwinsCrypto.decrypt(enc2, key))
    }

    @Test(expected = AEADBadTagException::class)
    fun decrypt_wrongPasswordThrowsBadTag() {
        val salt = TwinsCrypto.generateSaltBytes()
        val hostKey = TwinsCrypto.deriveKey("right-pass", salt)
        val wrongKey = TwinsCrypto.deriveKey("wrong-pass", salt)
        val enc = TwinsCrypto.encrypt("secret message", hostKey)
        TwinsCrypto.decrypt(enc, wrongKey)
    }

    @Test
    fun qrPayload_excludesPassword() {
        val state = TwinsRoomState(
            active = true,
            isHost = true,
            roomCode = "YP84K2",
            hostAddress = "192.168.1.12",
            port = 44556,
            maxPeople = 6,
            saltBase64 = "abc123"
        )
        val qr = state.toQrPayload()
        assertTrue(qr.startsWith("yplay://twins?"))
        assertTrue(qr.contains("code=YP84K2"))
        assertTrue(qr.contains("max=6"))
        assertFalse(qr.contains("password"))
    }
}
