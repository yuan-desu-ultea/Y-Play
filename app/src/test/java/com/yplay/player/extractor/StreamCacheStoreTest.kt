package com.yplay.player.extractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class StreamCacheStoreTest {

    @Test
    fun `persists resolved payload across store instances and enforces ttl and invalidation`() {
        val dir = Files.createTempDirectory("yplay_stream_cache_test").toFile()
        try {
            val baseTime = 1_700_000_000_000L
            val ttl = 20L * 60L * 1000L
            val writer = StreamCacheStore(dir, ttlMs = ttl, maxEntries = 4)

            val payload = ResolvedStreamPayload(
                sourceUrl = "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
                title = "Big Buck Bunny",
                uploader = "Blender",
                duration = 596L,
                thumbnail = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
                extractor = "NewPipe:YouTube",
                qualities = listOf(
                    QualityChoice(
                        id = "137",
                        label = "1080p HD",
                        height = 1080,
                        type = "paired",
                        ext = "mp4",
                        url = "https://cdn.example.com/video_1080.mp4",
                        audioUrl = "https://cdn.example.com/audio_128.m4a",
                        hasAudio = true,
                        headers = mapOf("User-Agent" to "YPlay-Test"),
                        fps = 60,
                        codec = "vp09"
                    )
                ),
                defaultQualityIndex = 0,
                audioTracks = listOf(
                    AudioChoice(
                        id = "140",
                        label = "Audio HD (M4A 128k)",
                        ext = "m4a",
                        bitrateKbps = 128,
                        codec = "mp4a.40.2",
                        trackName = "Original",
                        locale = "en",
                        url = "https://cdn.example.com/audio_128.m4a",
                        headers = mapOf("Referer" to "https://www.youtube.com/")
                    )
                ),
                subtitle = SubtitleChoice(
                    lang = "en",
                    ext = "vtt",
                    url = "https://cdn.example.com/en.vtt"
                ),
                resolvedAtMs = baseTime,
                isLive = true
            )

            val key = "https://www.youtube.com/watch?v=aqz-KE-bpKQ|auto"
            writer.put(key, payload)

            // Re-instantiate store from disk to simulate cold app restart
            val reader = StreamCacheStore(dir, ttlMs = ttl, maxEntries = 4)
            val hit = reader.get(key, nowMs = baseTime + 5_000L)
            assertNotNull(hit)
            assertEquals("Big Buck Bunny", hit!!.title)
            assertTrue(hit.isLive)
            assertEquals(1, hit.qualities.size)
            assertEquals("https://cdn.example.com/audio_128.m4a", hit.qualities[0].audioUrl)
            assertEquals(60, hit.qualities[0].fps)
            assertEquals("vp09", hit.qualities[0].codec)
            assertEquals("Audio HD (M4A 128k)", hit.audioTracks[0].label)
            assertEquals("en", hit.subtitle?.lang)

            val stats = reader.getStats()
            assertEquals(1, stats.entryCount)
            assertTrue(stats.diskBytes > 0L)
            assertFalse(payload.copy(isLive = false).isLive)

            // Expired entry returns null and is removed
            val expired = reader.get(key, nowMs = baseTime + ttl + 1L)
            assertNull(expired)
            assertNull(reader.get(key, nowMs = baseTime + 1_000L))

            // Explicit URL invalidation clears fresh entry
            reader.put(key, payload)
            assertNotNull(reader.get(key, nowMs = baseTime + 1_000L))
            reader.invalidateByUrl("https://www.youtube.com/watch?v=aqz-KE-bpKQ")
            assertNull(reader.get(key, nowMs = baseTime + 1_000L))
        } finally {
            dir.deleteRecursively()
        }
    }
}
