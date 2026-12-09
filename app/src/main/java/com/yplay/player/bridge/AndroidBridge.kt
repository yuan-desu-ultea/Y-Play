package com.yplay.player.bridge

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Base64
import android.webkit.JavascriptInterface
import com.yplay.player.BuildConfig
import com.yplay.player.MainActivity
import com.yplay.player.YPlayApplication
import com.yplay.player.extractor.OkHttpDownloader
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.media.DeviceMediaScanner
import com.yplay.player.media.DownloadRequestSpec
import com.yplay.player.media.MediaDownloadEngine
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.playback.YPlayPlaybackService
import com.yplay.player.playback.optSafeString
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

class AndroidBridge(private val activity: MainActivity) {

    private val app: YPlayApplication
        get() = activity.application as YPlayApplication

    private val audioManager: AudioManager
        get() = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @JavascriptInterface
    fun getServerBaseUrl(): String {
        return app.localHttpServer.baseUrl
    }

    @JavascriptInterface
    fun hasMediaPermission(): Boolean {
        return activity.hasMediaAccess()
    }

    @JavascriptInterface
    fun requestMediaPermission() {
        activity.runOnUiThread {
            activity.requestMediaPermissionsFromJs()
        }
    }

    @JavascriptInterface
    fun getDeviceVideosJson(): String {
        val entries = DeviceMediaScanner.scanAllVideos(activity)
        return DeviceMediaScanner.toJsonArrayString(entries, app.localHttpServer.baseUrl)
    }

    @JavascriptInterface
    fun rescanMedia(): String {
        val entries = DeviceMediaScanner.scanAllVideos(activity)
        return DeviceMediaScanner.toJsonArrayString(entries, app.localHttpServer.baseUrl)
    }

    @JavascriptInterface
    fun pickVideos() {
        activity.runOnUiThread {
            activity.launchVideoPicker()
        }
    }

    @JavascriptInterface
    fun pickFolder() {
        activity.runOnUiThread {
            activity.launchFolderPicker()
        }
    }

    @JavascriptInterface
    fun pickSubtitle() {
        activity.runOnUiThread {
            activity.launchSubtitlePicker()
        }
    }

    @JavascriptInterface
    fun getVolume(): Int {
        val am = audioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((cur * 100f) / max).roundToInt().coerceIn(0, 100)
    }

    @JavascriptInterface
    fun setVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val am = audioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    @JavascriptInterface
    fun getBrightness(): Int {
        val current = activity.window.attributes.screenBrightness
        if (current >= 0f) {
            return (current * 100f).roundToInt().coerceIn(1, 100)
        }
        val sys = runCatching {
            Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        return ((sys * 100f) / 255f).roundToInt().coerceIn(5, 100)
    }

    @JavascriptInterface
    fun setBrightness(percent: Int) {
        val clamped = percent.coerceIn(2, 100)
        activity.runOnUiThread {
            val lp = activity.window.attributes
            lp.screenBrightness = clamped / 100f
            activity.window.attributes = lp
        }
    }

    @JavascriptInterface
    fun resetBrightnessToSystem() {
        activity.runOnUiThread {
            val lp = activity.window.attributes
            lp.screenBrightness = -1.0f
            activity.window.attributes = lp
        }
    }

    @JavascriptInterface
    fun setFullscreen(fullscreen: Boolean, orientationMode: String) {
        activity.runOnUiThread {
            activity.applyFullscreenState(fullscreen, orientationMode)
        }
    }

    @JavascriptInterface
    fun enterPip(playing: Boolean, width: Int, height: Int): Boolean {
        activity.runOnUiThread {
            activity.enterPlayerPip(playing, width, height)
        }
        return activity.supportsPip()
    }

    @JavascriptInterface
    fun setAutoPipState(inPlayer: Boolean, playing: Boolean, width: Int, height: Int) {
        activity.runOnUiThread {
            activity.updatePipParams(inPlayer, playing, width, height)
        }
    }

    @JavascriptInterface
    fun syncPlaybackState(
        title: String,
        subtitle: String,
        playing: Boolean,
        positionSec: Double,
        durationSec: Double
    ) {
        val posMs = (positionSec * 1000.0).toLong().coerceAtLeast(0L)
        val durMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
        YPlayPlaybackService.update(
            context = activity,
            title = title.ifBlank { "Y Play" },
            subtitle = subtitle.ifBlank { "Playing video" },
            playing = playing,
            posMs = posMs,
            durMs = durMs
        )
    }

    @JavascriptInterface
    fun setBackgroundPlay(enabled: Boolean) {
        activity.runOnUiThread {
            activity.setBackgroundPlayActive(enabled)
        }
    }

    @JavascriptInterface
    fun setAudioOnlyActive(audioOnly: Boolean) {
        activity.runOnUiThread {
            activity.setAudioOnlyActive(audioOnly)
        }
    }

    @JavascriptInterface
    fun stopPlaybackService() {
        YPlayPlaybackService.stop(activity)
        activity.runOnUiThread {
            activity.setBackgroundPlayActive(false)
            activity.setAudioOnlyActive(false)
            activity.updatePipParams(inPlayer = false, playing = false, width = 16, height = 9)
        }
    }

    @JavascriptInterface
    fun pickDownloadFolder() {
        activity.runOnUiThread {
            activity.launchDownloadFolderPicker()
        }
    }

    @JavascriptInterface
    fun getDownloadFolderInfo(): String {
        return activity.getSavedDownloadFolderJson()
    }

    @JavascriptInterface
    fun startCustomDownload(specJson: String) {
        Thread({
            try {
                val obj = JSONObject(specJson)
                val savedPrefs = JSONObject(activity.getSavedDownloadFolderJson())
                val spec = DownloadRequestSpec(
                    id = obj.optSafeString("id").ifBlank { "dl_${System.currentTimeMillis()}" },
                    mode = obj.optSafeString("mode", "audio"),
                    format = obj.optSafeString("format", "m4a"),
                    audioBitrateKbps = obj.optInt("bitrateKbps", 128),
                    videoUrl = obj.optSafeString("videoUrl"),
                    audioUrl = obj.optSafeString("audioUrl").ifBlank { null },
                    isHls = obj.optBoolean("isHls", false),
                    fileName = obj.optSafeString("fileName", "YPlay_Media"),
                    saveTarget = obj.optSafeString("saveTarget", "music"),
                    customTreeUri = obj.optSafeString("customTreeUri").ifBlank {
                        savedPrefs.optSafeString("uri").ifBlank { null }
                    },
                    embedCover = obj.optBoolean("embedCover", true),
                    thumbnailUrl = obj.optSafeString("thumbnailUrl").ifBlank { null },
                    metadataTitle = obj.optSafeString("metadataTitle"),
                    metadataArtist = obj.optSafeString("metadataArtist")
                )

                val res = MediaDownloadEngine.executeDownload(activity, spec) { stage, pct, message ->
                    val prog = JSONObject().apply {
                        put("id", spec.id)
                        put("stage", stage)
                        put("pct", pct)
                        put("msg", message)
                    }.toString()
                    activity.dispatchJs("window.__yplayOnDownloadProgress?.($prog);")
                }

                val outJson = JSONObject().apply {
                    put("ok", res.ok)
                    put("id", res.id)
                    put("name", res.name)
                    put("folder", res.folder)
                    put("format", res.format)
                    put("audioOnly", res.audioOnly)
                    put("error", res.error)
                }.toString()
                notifyOfflineSave(outJson)
            } catch (t: Throwable) {
                val errJson = JSONObject()
                    .put("ok", false)
                    .put("error", t.message ?: "Invalid download request")
                    .toString()
                notifyOfflineSave(errJson)
            }
        }, "YPlay-CustomDownload").apply {
            isDaemon = true
            start()
        }
    }

    @JavascriptInterface
    fun saveStreamOffline(streamUrl: String, title: String, ext: String, audioOnly: Boolean) {
        if (!StreamPicker.isHttpUrl(streamUrl)) {
            val errJson = JSONObject().put("ok", false).put("error", "Invalid stream URL").toString()
            notifyOfflineSave(errJson)
            return
        }
        Thread({
            val resultJson = performMediaStoreSave(streamUrl, title, ext, audioOnly)
            notifyOfflineSave(resultJson)
        }, "YPlay-OfflineSave").apply {
            isDaemon = true
            start()
        }
    }

    private fun performMediaStoreSave(
        streamUrl: String,
        title: String,
        ext: String,
        audioOnly: Boolean
    ): String {
        return try {
            val req = Request.Builder().url(streamUrl.trim()).get().build()
            OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return JSONObject()
                        .put("ok", false)
                        .put("error", "HTTP ${resp.code} while downloading stream")
                        .toString()
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("mpegurl")) {
                    return JSONObject()
                        .put("ok", false)
                        .put("error", "Adaptive HLS playlists cannot be saved directly — switch quality or Audio-Only first")
                        .toString()
                }
                val body = resp.body ?: return JSONObject()
                    .put("ok", false)
                    .put("error", "Empty media stream")
                    .toString()

                val safeExt = ext.lowercase().trim().ifBlank {
                    when {
                        audioOnly && contentType.contains("webm") -> "webm"
                        audioOnly -> "m4a"
                        contentType.contains("webm") -> "webm"
                        else -> "mp4"
                    }
                }
                val mimeType = when {
                    audioOnly && safeExt == "webm" -> "audio/webm"
                    audioOnly && safeExt == "opus" -> "audio/opus"
                    audioOnly && safeExt == "mp3" -> "audio/mpeg"
                    audioOnly -> "audio/mp4"
                    safeExt == "webm" -> "video/webm"
                    else -> "video/mp4"
                }
                val safeTitle = title
                    .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
                    .trim('_')
                    .take(48)
                    .ifBlank { "YPlay" }
                val filename = "${safeTitle}_${System.currentTimeMillis()}.$safeExt"
                val relDir = if (audioOnly) {
                    "${Environment.DIRECTORY_MUSIC}/YPlay"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/YPlay"
                }

                val values = ContentValues().apply {
                    if (audioOnly) {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Audio.Media.RELATIVE_PATH, relDir)
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    } else {
                        put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                        put(MediaStore.Video.Media.RELATIVE_PATH, relDir)
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }

                val collection = if (audioOnly) {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                val resolver = activity.contentResolver
                val uri = resolver.insert(collection, values) ?: return JSONObject()
                    .put("ok", false)
                    .put("error", "MediaStore insert failed")
                    .toString()

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        val buffer = ByteArray(64 * 1024)
                        val stream = body.byteStream()
                        while (true) {
                            val read = stream.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                        out.flush()
                    } ?: run {
                        resolver.delete(uri, null, null)
                        return JSONObject()
                            .put("ok", false)
                            .put("error", "Could not open output file")
                            .toString()
                    }

                    values.clear()
                    values.put(
                        if (audioOnly) MediaStore.Audio.Media.IS_PENDING else MediaStore.Video.Media.IS_PENDING,
                        0
                    )
                    resolver.update(uri, values, null, null)
                } catch (writeErr: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw writeErr
                }

                JSONObject()
                    .put("ok", true)
                    .put("name", filename)
                    .put("folder", relDir)
                    .put("audioOnly", audioOnly)
                    .toString()
            }
        } catch (t: Throwable) {
            JSONObject()
                .put("ok", false)
                .put("error", t.message ?: "Offline save failed")
                .toString()
        }
    }

    private fun notifyOfflineSave(jsonResult: String) {
        activity.dispatchJs("window.__yplayOnOfflineSaveStatus?.($jsonResult);")
    }

    @JavascriptInterface
    fun setSystemBarTheme(isDark: Boolean) {
        activity.runOnUiThread {
            activity.applySystemBarTheme(isDark)
        }
    }

    @JavascriptInterface
    fun saveCapturedFrame(dataUrl: String, title: String): String {
        return try {
            val base64Part = dataUrl.substringAfter("base64,", "")
            if (base64Part.isBlank()) {
                return JSONObject().put("ok", false).put("error", "Empty image data").toString()
            }
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val safeTitle = title
                .replace(Regex("""[^a-zA-Z0-9._-]+"""), "_")
                .trim('_')
                .take(40)
                .ifBlank { "YPlay" }
            val filename = "${safeTitle}_${System.currentTimeMillis()}.png"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/YPlay"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver = activity.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return JSONObject().put("ok", false).put("error", "MediaStore insert failed").toString()

            resolver.openOutputStream(uri)?.use { os ->
                os.write(bytes)
                os.flush()
            } ?: run {
                resolver.delete(uri, null, null)
                return JSONObject().put("ok", false).put("error", "Unable to write image").toString()
            }

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            JSONObject()
                .put("ok", true)
                .put("name", filename)
                .put("path", "Pictures/YPlay/$filename")
                .toString()
        } catch (t: Throwable) {
            JSONObject()
                .put("ok", false)
                .put("error", t.message ?: "Failed to save screenshot")
                .toString()
        }
    }

    @JavascriptInterface
    fun openExternalUrl(url: String) {
        if (!StreamPicker.isHttpUrl(url)) return
        // Video links remain strictly inside Y Play's in-app video resolver/player rather than full browser mode.
        val payload = JSONObject().apply {
            put("kind", "stream")
            put("url", url.trim())
        }.toString()
        activity.dispatchJs("window.__yplayOpenIncomingMedia?.($payload);")
    }

    @JavascriptInterface
    fun getSafeAreaInsetsJson(): String {
        return activity.getSafeAreaInsetsJson()
    }

    @JavascriptInterface
    fun getAppInfoJson(): String {
        return JSONObject().apply {
            put("versionName", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("androidRelease", Build.VERSION.RELEASE ?: "10+")
            put("sdkInt", Build.VERSION.SDK_INT)
            put("deviceModel", listOfNotNull(Build.MANUFACTURER, Build.MODEL).joinToString(" ").trim())
            put("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a")
        }.toString()
    }

    @JavascriptInterface
    fun getCacheStatsJson(): String {
        return app.localHttpServer.getCacheStatsJson()
    }

    @JavascriptInterface
    fun clearCache(scope: String): String {
        return app.localHttpServer.clearCaches(scope)
    }

    @JavascriptInterface
    fun updateCacheConfig(mediaLimitMb: Int, streamTtlMin: Int): String {
        return app.localHttpServer.updateCacheSettings(mediaLimitMb, streamTtlMin)
    }

    @JavascriptInterface
    fun warmUpEngine(): Boolean {
        return app.streamResolver.warmUpYtDlpEngine()
    }

    @JavascriptInterface
    fun copyToClipboard(label: String, text: String): Boolean {
        return runCatching {
            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label.ifBlank { "Y Play" }, text))
            true
        }.getOrDefault(false)
    }

    @JavascriptInterface
    fun getPendingLaunchMediaJson(): String? {
        return activity.consumePendingLaunchMediaJson()
    }

    @JavascriptInterface
    fun supportsNativeMedia(): Boolean = true

    @JavascriptInterface
    fun playNativeMedia(specJson: String): Boolean {
        activity.playNativeMedia(specJson)
        return true
    }

    @JavascriptInterface
    fun updateNativeStageRect(leftDp: Float, topDp: Float, widthDp: Float, heightDp: Float, visible: Boolean) {
        activity.updateNativeStageRect(leftDp, topDp, widthDp, heightDp, visible)
    }

    @JavascriptInterface
    fun controlNativeMedia(command: String, arg: String?): Boolean {
        activity.controlNativeMedia(command, arg)
        return true
    }

    @JavascriptInterface
    fun selectNativeCandidate(index: Int): Boolean {
        activity.selectNativeCandidate(index)
        return true
    }

    @JavascriptInterface
    fun updateNativeEqualizer(enabled: Boolean, bassPct: Int, bandsJson: String) {
        activity.updateNativeEqualizer(enabled, bassPct, bandsJson)
    }

    @JavascriptInterface
    fun stopNativeMedia() {
        activity.stopNativeMediaAndPark()
    }

    @JavascriptInterface
    fun preResolveUrls(urlsJson: String, serverMode: String, serverUrl: String): Int {
        return runCatching {
            val arr = JSONArray(urlsJson)
            val urls = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) {
                val u = arr.optString(i).trim()
                if (u.isNotBlank()) urls += u
            }
            app.streamResolver.preResolveQueue.enqueueNext(
                urls = urls,
                serverMode = serverMode.ifBlank { "native" },
                serverUrl = serverUrl
            )
        }.getOrDefault(0)
    }

    @JavascriptInterface
    fun getNativeCacheStatsJson(): String {
        return NativeMediaCache.getStats(activity.applicationContext).toString()
    }

    @JavascriptInterface
    fun clearNativeCache(): String {
        return NativeMediaCache.clear(activity.applicationContext).toString()
    }

    /**
     * Launches external apps or browsers directly, bypassing WebView navigation interception
     * and filtering out this app's own deep-link handlers when falling back to https URLs.
     */
    @JavascriptInterface
    fun openExternalUrl(url: String, preferredPackage: String = ""): Boolean {
        val target = url.trim()
        if (target.isBlank()) return false
        val uri = runCatching { Uri.parse(target) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme !in EXTERNAL_ALLOWED_SCHEMES) return false
        if ((scheme == "http" || scheme == "https") && uri.host.isNullOrBlank()) return false

        val pkg = preferredPackage.trim()
        if (pkg.isNotEmpty()) {
            val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { activity.startActivity(targeted) }.isSuccess) {
                return true
            }
        }

        val baseIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pm = activity.packageManager
        val resolved = resolveDefaultActivity(pm, baseIntent)
        val resolvedPkg = resolved?.activityInfo?.packageName
        if (!resolvedPkg.isNullOrBlank() && resolvedPkg != activity.packageName && resolvedPkg != "android") {
            if (runCatching { activity.startActivity(baseIntent) }.isSuccess) {
                return true
            }
        }

        val candidatePackages = queryActivityPackages(pm, baseIntent)
            .filter { it != activity.packageName && it != "android" }
        for (candidatePkg in candidatePackages) {
            val candidateIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(candidatePkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { activity.startActivity(candidateIntent) }.isSuccess) {
                return true
            }
        }

        return if (resolvedPkg != activity.packageName) {
            runCatching { activity.startActivity(baseIntent) }.isSuccess
        } else {
            false
        }
    }

    private fun resolveDefaultActivity(pm: PackageManager, intent: Intent): ResolveInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
    }

    private fun queryActivityPackages(pm: PackageManager, intent: Intent): List<String> {
        val list = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull().orEmpty()
        return list.mapNotNull { it.activityInfo?.packageName }.distinct()
    }

    companion object {
        private val EXTERNAL_ALLOWED_SCHEMES = setOf("https", "http", "instagram", "discord")
    }
}
