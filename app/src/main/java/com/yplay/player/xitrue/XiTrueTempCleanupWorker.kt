package com.yplay.player.xitrue

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Hidden 24-hour temp file sweep: purges imported or shared `.html` temp files under
 * `cacheDir/xt_temp/` older than 24h, even if an imported card was never opened.
 */
class XiTrueTempCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        purgeExpiredTempFiles(applicationContext)
        return Result.success()
    }

    companion object {
        private const val DIR_NAME = "xt_temp"
        private const val SHARED_MEDIA_DIR = "shared_media"
        private const val PERIODIC_WORK_NAME = "yplay_xt_temp_cleanup_24h"
        private const val DELAYED_WORK_NAME = "yplay_xt_temp_sweep_delay"
        const val MAX_TEMP_AGE_MS = 24L * 60L * 60L * 1000L

        fun purgeExpiredTempFiles(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
            var deleted = 0
            listOf(DIR_NAME, SHARED_MEDIA_DIR).forEach { folder ->
                val dir = File(context.cacheDir, folder)
                if (!dir.exists()) return@forEach
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && (nowMs - file.lastModified()) >= MAX_TEMP_AGE_MS) {
                        if (runCatching { file.delete() }.getOrDefault(false)) deleted++
                    }
                }
            }
            return deleted
        }

        fun scheduleSweep(context: Context) {
            val appCtx = context.applicationContext
            val periodic = PeriodicWorkRequestBuilder<XiTrueTempCleanupWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodic
            )
            val oneShot = OneTimeWorkRequestBuilder<XiTrueTempCleanupWorker>()
                .setInitialDelay(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(appCtx).enqueueUniqueWork(
                DELAYED_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                oneShot
            )
        }
    }
}
