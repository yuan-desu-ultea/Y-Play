package com.yplay.player.twins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsLanAndQrTest {

    @Test
    fun qrPayload_roundTripsWithoutExposingPassword() {
        val original = TwinsRoomState(
            active = true,
            isHost = true,
            transportMode = TwinsTransportMode.LAN,
            roomCode = "YP84K2",
            hostAddress = "192.168.1.42",
            port = 44556,
            saltBase64 = "MDEyMzQ1Njc4OWFiY2RlZg==",
            maxPeople = 8
        )
        val qr = original.toQrPayload()
        assertFalse(qr.contains("password"))
        val parsed = TwinsRoomState.parseQrPayload(qr)
        assertNotNull(parsed)
        assertEquals("YP84K2", parsed?.code)
        assertEquals(TwinsTransportMode.LAN, parsed?.mode)
        assertEquals("192.168.1.42", parsed?.hostAddress)
        assertEquals(44556, parsed?.port)
        assertEquals("MDEyMzQ1Njc4OWFiY2RlZg==", parsed?.saltBase64)
        assertEquals(8, parsed?.maxPeople)
    }

    @Test
    fun qrPayload_rejectsNonTwinsUrls() {
        assertNull(TwinsRoomState.parseQrPayload("https://example.com"))
        assertNull(TwinsRoomState.parseQrPayload("yplay://xt1?id=abc"))
    }

    @Test
    fun lanEngine_manualJoinWithEmptySalt_succeedsViaSaltHandshake() {
        val host = TwinsLanEngine()
        val guest = TwinsLanEngine()
        try {
            host.hostRoom(
                roomName = "Test Room",
                password = "secret-password",
                maxPeople = 4,
                displayName = "Yuan",
                presetCode = "AB12CD"
            )
            // Wait up to 3s for ServerSocket bind
            val deadline = System.currentTimeMillis() + 3_000L
            while (!host.state.value.active && System.currentTimeMillis() < deadline) {
                Thread.sleep(30L)
            }
            assertTrue("Host room should bind cleanly", host.state.value.active)
            val port = host.state.value.port
            assertTrue(port > 0)

            // Manual join with EMPTY saltBase64 — tests pre-auth salt_req -> salt_res handshake!
            guest.joinRoom(
                hostAddress = "127.0.0.1",
                port = port,
                saltBase64 = "",
                password = "secret-password",
                displayName = "Nitin",
                roomCode = "AB12CD"
            )
            val joinDeadline = System.currentTimeMillis() + 4_000L
            while (!guest.state.value.active && guest.state.value.error.isBlank() && System.currentTimeMillis() < joinDeadline) {
                Thread.sleep(40L)
            }
            assertTrue("Guest should join via salt handshake; err=${guest.state.value.error}", guest.state.value.active)
            assertEquals("Test Room", guest.state.value.roomName)
            assertTrue("Host peerCount should increment to 2", host.state.value.peerCount >= 2)
            assertEquals("Host should list both host and guest", listOf("Yuan", "Nitin"), host.state.value.members.map { it.displayName })
            assertEquals("Guest should immediately see both host and guest from welcome frame", listOf("Yuan", "Nitin"), guest.state.value.members.map { it.displayName })
            assertEquals(2, guest.state.value.peerCount)
        } finally {
            guest.leave()
            host.leave()
        }
    }

    @Test
    fun lanEngine_wrongPassword_isRejected() {
        val host = TwinsLanEngine()
        val guest = TwinsLanEngine()
        try {
            host.hostRoom(
                roomName = "Locked",
                password = "right-password",
                maxPeople = 4,
                displayName = "Yuan",
                presetCode = "CD34EF"
            )
            val deadline = System.currentTimeMillis() + 3_000L
            while (!host.state.value.active && System.currentTimeMillis() < deadline) Thread.sleep(30L)
            guest.joinRoom(
                hostAddress = "127.0.0.1",
                port = host.state.value.port,
                saltBase64 = "",
                password = "wrong-password",
                displayName = "Intruder",
                roomCode = "CD34EF"
            )
            val errDeadline = System.currentTimeMillis() + 4_000L
            while (!guest.state.value.active && guest.state.value.error.isBlank() && System.currentTimeMillis() < errDeadline) {
                Thread.sleep(40L)
            }
            assertFalse("Wrong password must not join", guest.state.value.active)
            assertTrue("Should surface clear rejection error", guest.state.value.error.isNotBlank())
            assertFalse(
                "Error must not be a JSON stub NPE: ${guest.state.value.error}",
                guest.state.value.error.contains("Cannot invoke")
            )
        } finally {
            guest.leave()
            host.leave()
        }
    }

    @Test
    fun sanitizeRemoteAvatar_stripsLocalFilePaths() {
        assertEquals("", TwinsSupabaseTransport.sanitizeRemoteAvatar("/data/user/0/com.yplay.player/files/avatar.jpg"))
        assertEquals("", TwinsSupabaseTransport.sanitizeRemoteAvatar("file:///sdcard/me.png"))
        assertEquals("https://example.com/a.jpg", TwinsSupabaseTransport.sanitizeRemoteAvatar("https://example.com/a.jpg"))
    }
}
