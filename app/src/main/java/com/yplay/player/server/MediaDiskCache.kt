package com.yplay.player.server

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class CachedMediaEntry(
    val dataFile: File,
    val contentType: String,
    val totalLength: Long
)

data class MediaDiskCacheStats(
    val entryCount: Int,
    val totalBytes: Long,
    val maxTotalBytes: Long,
    val ttlMs: Long
)

/**
 * Bounded disk media cache for progressive audio, short videos, reels, and subtitles
 * stored in Android's cacheDir for instant replay, seek ranges, and proxy stability.
 */
class MediaDiskCache(
    private val cacheDir: File,
    val maxEntryBytes: Long = 24L * 1024L * 1024L,
    private val maxTotalBytes: Long = 128L * 1024L * 1024L,
    private val ttlMs: Long = 30L * 60L * 1000L
) {

    @Volatile
    private var runtimeMaxTotalBytes: Long = maxTotalBytes

    @Volatile
    private var runtimeTtlMs: Long = ttlMs

    @Synchronized
    fun updateLimits(maxTotalBytes: Long, ttlMs: Long) {
        runtimeMaxTotalBytes = maxTotalBytes.coerceIn(16L * 1024L * 1024L, 1024L * 1024L * 1024L)
        runtimeTtlMs = ttlMs.coerceAtLeast(60_000L)
        evictIfNeeded()
    }

    @Synchronized
    fun getStats(): MediaDiskCacheStats {
        val dataFiles = if (cacheDir.isDirectory) {
            cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".data") } ?: emptyArray()
        } else {
            emptyArray()
        }
        return MediaDiskCacheStats(
            entryCount = dataFiles.size,
            totalBytes = dataFiles.sumOf { it.length() },
            maxTotalBytes = runtimeMaxTotalBytes,
            ttlMs = runtimeTtlMs
        )
    }

    inner class PendingCacheWriter(
        private val keyHash: String,
        private val contentType: String,
        private val partFile: File,
        private val maxBytes: Long
    ) {
        private val bos = BufferedOutputStream(FileOutputStream(partFile), 32 * 1024)
        private var writtenBytes = 0L
        private var aborted = false

        fun writeChunk(buffer: ByteArray, offset: Int, length: Int) {
            if (aborted || length <= 0) return
            if (writtenBytes + length > maxBytes) {
                abort()
                return
            }
            runCatching {
                bos.write(buffer, offset, length)
                writtenBytes += length
            }.onFailure {
                abort()
            }
        }

        fun commit(expectedTotalBytes: Long = -1L): Boolean {
            if (aborted) return false
            val ok = runCatching {
                bos.flush()
                bos.close()
                if (writtenBytes <= 0L) return@runCatching false
                if (expectedTotalBytes > 0L && writtenBytes != expectedTotalBytes) {
                    return@runCatching false
                }
                finalizeEntry(keyHash, partFile, contentType, writtenBytes)
                true
            }.getOrDefault(false)
            if (!ok) {
                runCatching { partFile.delete() }
            }
            return ok
        }

        fun abort() {
            if (aborted) return
            aborted = true
            runCatching { bos.close() }
            runCatching { partFile.delete() }
        }
    }

    fun keyFor(upstreamUrl: String, forcedContentType: String?): String {
        val raw = "$upstreamUrl|${forcedContentType.orEmpty()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) append(String.format("%02x", b))
        }
    }

    @Synchronized
    fun findComplete(keyHash: String, nowMs: Long = System.currentTimeMillis()): CachedMediaEntry? {
        val dataFile = File(cacheDir, "$keyHash.data")
        val metaFile = File(cacheDir, "$keyHash.meta")
        if (!dataFile.isFile || !metaFile.isFile) return null

        val lines = runCatching { metaFile.readLines(Charsets.UTF_8) }.getOrNull()
        if (lines == null || lines.size < 3) {
            deleteEntry(keyHash)
            return null
        }
        val contentType = lines[0].trim().ifBlank { "application/octet-stream" }
        val totalLen = lines[1].trim().toLongOrNull() ?: -1L
        val writtenAt = lines[2].trim().toLongOrNull() ?: 0L

        if (totalLen <= 0L || dataFile.length() != totalLen || (nowMs - writtenAt) >= runtimeTtlMs || (nowMs - writtenAt) < 0L) {
            deleteEntry(keyHash)
            return null
        }
        runCatching {
            dataFile.setLastModified(nowMs)
            metaFile.setLastModified(nowMs)
        }
        return CachedMediaEntry(dataFile, contentType, totalLen)
    }

    fun beginWrite(keyHash: String, contentType: String): PendingCacheWriter? {
        if (!cacheDir.exists() && !cacheDir.mkdirs()) return null
        return runCatching {
            val partFile = File.createTempFile(keyHash, ".part", cacheDir)
            PendingCacheWriter(keyHash, contentType, partFile, maxEntryBytes)
        }.getOrNull()
    }

    @Synchronized
    private fun finalizeEntry(
        keyHash: String,
        partFile: File,
        contentType: String,
        writtenBytes: Long
    ) {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val dataFile = File(cacheDir, "$keyHash.data")
        val metaFile = File(cacheDir, "$keyHash.meta")
        val tmpMeta = File(cacheDir, "$keyHash.meta.tmp")
        val now = System.currentTimeMillis()
        tmpMeta.writeText("$contentType\n$writtenBytes\n$now\n", Charsets.UTF_8)
        if (dataFile.exists()) dataFile.delete()
        if (!partFile.renameTo(dataFile)) {
            partFile.copyTo(dataFile, overwrite = true)
            partFile.delete()
        }
        if (metaFile.exists()) metaFile.delete()
        if (!tmpMeta.renameTo(metaFile)) {
            tmpMeta.copyTo(metaFile, overwrite = true)
            tmpMeta.delete()
        }
        evictIfNeeded()
    }

    @Synchronized
    private fun evictIfNeeded() {
        val dataFiles = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".data") } ?: return
        var total = dataFiles.sumOf { it.length() }
        if (total <= runtimeMaxTotalBytes) return
        val oldestFirst = dataFiles.sortedBy { it.lastModified() }
        for (df in oldestFirst) {
            if (total <= runtimeMaxTotalBytes) break
            val hash = df.name.removeSuffix(".data")
            total -= df.length()
            deleteEntry(hash)
        }
    }

    @Synchronized
    fun clear() {
        if (!cacheDir.isDirectory) return
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun deleteEntry(keyHash: String) {
        runCatching { File(cacheDir, "$keyHash.data").delete() }
        runCatching { File(cacheDir, "$keyHash.meta").delete() }
    }
}
