package com.yplay.player

import android.app.Application
import com.yplay.player.data.CookieStore
import com.yplay.player.data.SettingsStore
import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.update.AppUpdateManager
import com.yplay.player.xitrue.XiTrueTempCleanupWorker
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class YPlayApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + bgDispatcher)

    val settingsStore: SettingsStore by lazy { SettingsStore.get(applicationContext) }
    val streamResolver: StreamResolver by lazy { StreamResolver(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        val diagnostics = DiagnosticsManager.get(applicationContext)
        diagnostics.installUncaughtHandler()

        // Wire cookies, DNS config, and HTTP disk cache synchronously before MainActivity handles cold-start intents.
        val cookieStore = CookieStore.get(applicationContext)
        val initialSettings = settingsStore.current
        SharedHttpClient.instance.cookieHeaderProvider = { url ->
            if (settingsStore.current.allowOptionalSiteCookies) cookieStore.cookieHeaderForUrl(url) else null
        }
        SharedHttpClient.instance.setDnsConfig(
            modeId = initialSettings.dnsMode,
            customHost = initialSettings.customDnsHost
        )
        SharedHttpClient.instance.initCache(applicationContext.cacheDir)

        appScope.launch {
            diagnostics.ingestPendingCrashIfAny()
            appScope.launch {
                settingsStore.settings
                    .map { it.dnsMode to it.customDnsHost }
                    .distinctUntilChanged()
                    .collect { (mode, customHost) ->
                        SharedHttpClient.instance.setDnsConfig(mode, customHost)
                    }
            }
            streamResolver.getHealth()
            streamResolver.syncYtDlpIfStaleAsync()
            AppUpdateManager.get(applicationContext).scheduleBackgroundChecks()
            XiTrueTempCleanupWorker.purgeExpiredTempFiles(applicationContext)
            XiTrueTempCleanupWorker.scheduleSweep(applicationContext)
        }
    }

    override fun onTerminate() {
        runCatching { NativeMediaCache.release() }
        super.onTerminate()
    }

    companion object {
        // Bounded 2-worker IO pool leaves 4+ CPU cores free for hardware playback & UI render.
        val bgDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(2)
    }
}
