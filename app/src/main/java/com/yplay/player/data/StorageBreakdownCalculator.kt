package com.yplay.player.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.util.Locale

data class StorageBreakdown(
    val totalBytes: Long,
    val freeBytes: Long,
    val videoBytes: Long,
    val audioBytes: Long,
    val cacheBytes: Long,
    val othersBytes: Long
) {
    val usedBytes: Long
        get() = (totalBytes - freeBytes).coerceAtLeast(0L)

    fun fraction(bytes: Long): Float {
        if (totalBytes <= 0L || bytes <= 0L) return 0f
        return (bytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }
}

object StorageBreakdownCalculator {

    /**
     * Pure calculation so unit tests can verify accounting math without Android StatFs.
     * `othersBytes` never goes negative even if reported media sums overlap.
     */
    fun compute(
        totalBytes: Long,
        freeBytes: Long,
        videoBytes: Long,
        audioBytes: Long,
        cacheBytes: Long
    ): StorageBreakdown {
        val safeTotal = totalBytes.coerceAtLeast(0L)
        val safeFree = freeBytes.coerceIn(0L, safeTotal)
        val safeVideo = videoBytes.coerceAtLeast(0L)
        val safeAudio = audioBytes.coerceAtLeast(0L)
        val safeCache = cacheBytes.coerceAtLeast(0L)
        val used = (safeTotal - safeFree).coerceAtLeast(0L)
        val others = (used - safeVideo - safeAudio - safeCache).coerceAtLeast(0L)
        return StorageBreakdown(
            totalBytes = safeTotal,
            freeBytes = safeFree,
            videoBytes = safeVideo,
            audioBytes = safeAudio,
            cacheBytes = safeCache,
            othersBytes = others
        )
    }

    /** Computes real on-device storage breakdown using StatFs and known AUNIX download/cache files. */
    fun measureDevice(
        context: Context,
        downloadJobs: List<DownloadJobState>,
        deviceVideoBytes: Long
    ): StorageBreakdown {
        val statPath = runCatching { Environment.getDataDirectory().path }.getOrElse { context.filesDir.path }
        val (totalBytes, freeBytes) = runCatching {
            val s = StatFs(statPath)
            s.totalBytes to s.availableBytes
        }.getOrDefault(0L to 0L)

        val dlVideoBytes = downloadJobs
            .filter { it.mode != "audio" }
            .sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val dlAudioBytes = downloadJobs
            .filter { it.mode == "audio" }
            .sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val videoBytes = maxOf(dlVideoBytes, deviceVideoBytes.coerceAtLeast(0L))
        val cacheBytes = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let { dirSizeBytes(it) } ?: 0L)

        return compute(
            totalBytes = totalBytes,
            freeBytes = freeBytes,
            videoBytes = videoBytes,
            audioBytes = dlAudioBytes,
            cacheBytes = cacheBytes
        )
    }

    private fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        runCatching {
            dir.walkTopDown().maxDepth(4).forEach { f ->
                if (f.isFile) total += f.length().coerceAtLeast(0L)
            }
        }
        return total
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.0f MB", bytes / mb)
            else -> String.format(Locale.US, "%d KB", (bytes / kb).toLong().coerceAtLeast(1L))
        }
    }

    fun formatBytesShortGb(bytes: Long): String {
        if (bytes <= 0L) return "0 GB"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return if (gb >= 10.0) String.format(Locale.US, "%.0f GB", gb)
        else if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
        else formatBytes(bytes)
    }

    fun formatSpeed(bytesPerSec: Double, unit: String): String {
        if (bytesPerSec <= 0.0) return "—"
        return if (unit.equals("Mbps", ignoreCase = true)) {
            val mbps = (bytesPerSec * 8.0) / 1_000_000.0
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            val mbs = bytesPerSec / (1024.0 * 1024.0)
            String.format(Locale.US, "%.1f MB/s", mbs)
        }
    }
}
