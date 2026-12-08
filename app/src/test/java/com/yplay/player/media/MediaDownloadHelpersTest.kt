package com.yplay.player.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Base64

class MediaDownloadHelpersTest {

    @Test
    fun `sanitizeFileName strips forbidden chars trims dots caps length and falls back`() {
        assertEquals(
            "Big Buck Bunny 1080p",
            MediaDownloadHelpers.sanitizeFileName("  ..Big/Buck:Bunny*?<1080p>..  ")
        )
        assertEquals(
            "Fallback_Name",
            MediaDownloadHelpers.sanitizeFileName("///:::...", fallback = "Fallback_Name")
        )
        val veryLong = "A".repeat(120)
        assertEquals(80, MediaDownloadHelpers.sanitizeFileName(veryLong).length)
    }

    @Test
    fun `buildOggCoverArtBlockBase64 produces valid RFC 7845 cover block`() {
        val sampleJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x11, 0x22, 0xFF.toByte(), 0xD9.toByte())
        val b64 = MediaDownloadHelpers.buildOggCoverArtBlockBase64(sampleJpeg, 640, 360)
        val raw = Base64.getDecoder().decode(b64)
        val buf = ByteBuffer.wrap(raw)

        assertEquals(3, buf.int) // Picture type 3 = Cover (front)
        val mimeLen = buf.int
        assertEquals("image/jpeg".length, mimeLen)
        val mimeBytes = ByteArray(mimeLen)
        buf.get(mimeBytes)
        assertEquals("image/jpeg", String(mimeBytes, StandardCharsets.US_ASCII))
        assertEquals(0, buf.int) // Description length
        assertEquals(640, buf.int)
        assertEquals(360, buf.int)
        assertEquals(24, buf.int)
        assertEquals(0, buf.int)
        val picLen = buf.int
        assertEquals(sampleJpeg.size, picLen)
        val picOut = ByteArray(picLen)
        buf.get(picOut)
        assertArrayEquals(sampleJpeg, picOut)
        assertEquals(0, buf.remaining())
    }

    @Test
    fun `buildAudioFfmpegArgs builds expected codec bitrate and cover flags`() {
        val mp3Cover = MediaDownloadHelpers.buildAudioFfmpegArgs(
            ffmpegBin = "/bin/libffmpeg.so",
            inputAudioPath = "/tmp/in.bin",
            outputPath = "/tmp/out.mp3",
            format = "mp3",
            bitrateKbps = 320,
            coverJpegPath = "/tmp/cover.jpg",
            oggCoverBase64 = null,
            titleTag = "Test Song",
            artistTag = "YPlay Artist"
        )
        assertTrue(mp3Cover.contains("libmp3lame"))
        assertTrue(mp3Cover.contains("320k"))
        assertTrue(mp3Cover.contains("-disposition:v:0"))
        assertTrue(mp3Cover.contains("attached_pic"))
        assertTrue(mp3Cover.contains("title=Test Song"))
        assertTrue(mp3Cover.contains("artist=YPlay Artist"))
        assertFalse(mp3Cover.contains("-vn"))

        val m4aNoCover = MediaDownloadHelpers.buildAudioFfmpegArgs(
            ffmpegBin = "/bin/libffmpeg.so",
            inputAudioPath = "/tmp/in.bin",
            outputPath = "/tmp/out.m4a",
            format = "m4a",
            bitrateKbps = 192,
            coverJpegPath = null,
            oggCoverBase64 = null,
            titleTag = "",
            artistTag = ""
        )
        assertTrue(m4aNoCover.contains("-vn"))
        assertTrue(m4aNoCover.contains("aac"))
        assertTrue(m4aNoCover.contains("192k"))
        assertTrue(m4aNoCover.contains("+faststart"))
        assertFalse(m4aNoCover.contains("attached_pic"))

        val opusWithCover = MediaDownloadHelpers.buildAudioFfmpegArgs(
            ffmpegBin = "/bin/libffmpeg.so",
            inputAudioPath = "/tmp/in.bin",
            outputPath = "/tmp/out.opus",
            format = "opus",
            bitrateKbps = 128,
            coverJpegPath = "/tmp/cover.jpg",
            oggCoverBase64 = "AAAA_B64_BLOCK",
            titleTag = "Opus Track",
            artistTag = "Creator"
        )
        assertTrue(opusWithCover.contains("-vn"))
        assertTrue(opusWithCover.contains("libopus"))
        assertTrue(opusWithCover.contains("128k"))
        assertTrue(opusWithCover.contains("-vbr"))
        assertTrue(opusWithCover.contains("METADATA_BLOCK_PICTURE=AAAA_B64_BLOCK"))
    }
}
