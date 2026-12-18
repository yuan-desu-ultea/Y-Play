package com.yplay.player.extract

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Runtime device-capability profile (B6) for low-end / Android 10-16 cross-device stability.
 * Scales probe parallelism down (10 -> 3) and doubles timeouts on low-RAM or constrained CPUs.
 */
data class DeviceExtractionTier(
    val isLowRam: Boolean,
    val cpuCores: Int,
    val mediaSnifferProbeLimit: Int,
    val extractorTimeoutMs: Long,
    val webViewSniffTimeoutMs: Long,
    val preResolveLookahead: Int,
    val preResolveThreads: Int
)

object DeviceTierProfile {
    @Volatile
    private var cachedLowEnd: Boolean? = null

    fun isLowEndDevice(context: Context): Boolean {
        cachedLowEnd?.let { return it }
        val app = context.applicationContext
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val totalMem = runCatching {
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            mi.totalMem
        }.getOrDefault(4L * 1024L * 1024L * 1024L)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return (lowRam || cores <= 4 || totalMem in 1L..2_400_000_000L).also { cachedLowEnd = it }
    }

    /**
     * Resolves actual runtime thermal/GPU tier:
     * Under "auto", Android 10-13 (API 29-33) or <=4-core devices step down to "balanced"
     * and Android 10-11 low-RAM / <=4-core devices step down to "lite" to stop jank & heat.
     */
    fun resolvePerfMode(setting: String, context: Context): String {
        val norm = setting.trim().lowercase()
        if (norm == "balanced" || norm == "lite") return norm
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val sdk = Build.VERSION.SDK_INT
        return when {
            lowRam || (sdk <= Build.VERSION_CODES.R && cores <= 4) -> "lite"
            sdk <= Build.VERSION_CODES.TIRAMISU || cores <= 4 -> "balanced"
            else -> "balanced_high"
        }
    }

    fun detect(context: Context): DeviceExtractionTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val constrained = lowRam || cores <= 4 || Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU
        return if (constrained) {
            DeviceExtractionTier(
                isLowRam = lowRam,
                cpuCores = cores,
                mediaSnifferProbeLimit = 3,
                extractorTimeoutMs = 24_000L,
                webViewSniffTimeoutMs = 24_000L,
                preResolveLookahead = 1,
                preResolveThreads = 1
            )
        } else {
            DeviceExtractionTier(
                isLowRam = false,
                cpuCores = cores,
                mediaSnifferProbeLimit = 6,
                extractorTimeoutMs = 12_000L,
                webViewSniffTimeoutMs = 12_000L,
                preResolveLookahead = 2,
                preResolveThreads = 2
            )
        }
    }
}
