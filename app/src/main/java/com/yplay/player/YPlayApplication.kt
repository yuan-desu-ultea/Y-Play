package com.yplay.player

import android.app.Application
import com.yplay.player.data.CookieStore
import com.yplay.player.data.SettingsStore
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.update.AppUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class YPlayApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore: SettingsStore by lazy { SettingsStore.get(applicationContext) }
    val streamResolver: StreamResolver by lazy { StreamResolver(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        // Move disk cache creation, cookie plumbing, and lightweight NewPipe init off the main UI thread.
        appScope.launch {
            val cookieStore = CookieStore.get(applicationContext)
            SharedHttpClient.instance.cookieHeaderProvider = cookieStore::cookieHeaderForUrl
            SharedHttpClient.instance.initCache(applicationContext.cacheDir)
            streamResolver.getHealth()
            AppUpdateManager.get(applicationContext).scheduleBackgroundChecks()
        }
    }

    override fun onTerminate() {
        runCatching { NativeMediaCache.release() }
        super.onTerminate()
    }
}
