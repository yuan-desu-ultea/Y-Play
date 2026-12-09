package com.yplay.player

import android.app.Application
import com.yplay.player.extractor.OkHttpDownloader
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.server.LocalHttpServer

class YPlayApplication : Application() {

    lateinit var streamResolver: StreamResolver
        private set

    lateinit var localHttpServer: LocalHttpServer
        private set

    override fun onCreate() {
        super.onCreate()
        OkHttpDownloader.instance.initCache(applicationContext.cacheDir)
        streamResolver = StreamResolver(applicationContext)
        localHttpServer = LocalHttpServer(applicationContext, streamResolver)
        localHttpServer.start()
        streamResolver.warmUpAsync()
    }

    override fun onTerminate() {
        runCatching { localHttpServer.stop() }
        runCatching { NativeMediaCache.release() }
        super.onTerminate()
    }
}
