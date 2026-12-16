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
    fun detect(context: Context): DeviceExtractionTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val lowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val constrained = lowRam || cores <= 4 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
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
