package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsSupabaseTest {

    @Test
    fun encryptedPostBody_containsZeroPlaintextSecretsOrMetadata() {
        val roomCode = "YP84K2"
        val password = "super-secret-password"
        val salt = TwinsCrypto.generateSaltBytes()
        val key = TwinsCrypto.deriveKey(password, salt)
        val roomHash = TwinsSupabaseTransport.sha256Hex(roomCode)

        val msg = TwinsChatMessage(
            id = "m1",
            senderName = "Nitin",
            senderInitials = "N",
            isHost = true,
            text = "Private meetup link",
            linkPreview = TwinsLinkPreview(
                url = "https://youtu.be/dQw4w9WgXcQ",
                title = "Secret Trailer 4K",
                source = "YouTube",
                durationSec = 212L
            )
        )
        val plain = TwinsSupabaseTransport.encodeChatPayload(msg)
        val wireBody = TwinsSupabaseTransport.buildEncryptedPostBody(roomHash, plain, key)

        assertEquals(64, roomHash.length)
        assertTrue(wireBody.contains("\"room_hash\""))
        assertTrue(wireBody.contains("\"cipher_b64\""))
        // Strictly verify NO plaintext leaks on the wire
        assertFalse(wireBody.contains(roomCode))
        assertFalse(wireBody.contains(password))
        assertFalse(wireBody.contains("Nitin"))
        assertFalse(wireBody.contains("Private meetup link"))
        assertFalse(wireBody.contains("Secret Trailer 4K"))
        assertFalse(wireBody.contains("dQw4w9WgXcQ"))
    }

    @Test
    fun roomHash_isDeterministicAndCaseInsensitive() {
        val h1 = TwinsSupabaseTransport.sha256Hex("yp84k2")
        val h2 = TwinsSupabaseTransport.sha256Hex(" YP84K2 ")
        assertEquals(h1, h2)
    }

    @Test
    fun supabaseConfig_rejectsBlankOrHttpUrls() {
        assertFalse(TwinsSupabaseConfig("", "").isConfigured)
        assertFalse(TwinsSupabaseConfig("http://insecure.supabase.co", "a".repeat(32)).isConfigured)
        assertTrue(TwinsSupabaseConfig("https://example.supabase.co", "a".repeat(32)).isConfigured)
    }
}
