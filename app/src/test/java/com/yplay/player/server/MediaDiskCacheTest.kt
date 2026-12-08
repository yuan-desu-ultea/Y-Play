package com.yplay.player.server

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class MediaDiskCacheTest {

    @Test
    fun `commits complete entries preserves contentType and evicts oldest on capacity overflow`() {
        val dir = Files.createTempDirectory("yplay_media_cache_test").toFile()
        try {
            val cache = MediaDiskCache(
                cacheDir = dir,
                maxEntryBytes = 1024L,
                maxTotalBytes = 12L,
                ttlMs = 60_000L
            )

            val k1 = cache.keyFor("https://cdn.example.com/aud1", "audio/mp4")
            val w1 = cache.beginWrite(k1, "audio/mp4")!!
            val data1 = "12345678".toByteArray()
            w1.writeChunk(data1, 0, data1.size)
            w1.commit(data1.size.toLong())

            val e1 = cache.findComplete(k1)
            assertNotNull(e1)
            assertEquals("audio/mp4", e1!!.contentType)
            assertEquals(8L, e1.totalLength)
            assertArrayEquals(data1, e1.dataFile.readBytes())

            // Exceeding maxTotalBytes=12 with another 8-byte entry should evict k1 cleanly
            Thread.sleep(15)
            val k2 = cache.keyFor("https://cdn.example.com/aud2", "audio/webm")
            val w2 = cache.beginWrite(k2, "audio/webm")!!
            val data2 = "ABCDEFGH".toByteArray()
            w2.writeChunk(data2, 0, data2.size)
            w2.commit(data2.size.toLong())

            assertNotNull(cache.findComplete(k2))
            assertNull(cache.findComplete(k1))

            val stats = cache.getStats()
            assertEquals(1, stats.entryCount)
            assertEquals(8L, stats.totalBytes)

            cache.clear()
            assertEquals(0, cache.getStats().entryCount)
            assertEquals(0L, cache.getStats().totalBytes)
        } finally {
            dir.deleteRecursively()
        }
    }
}
