package com.yplay.player.extractor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import android.webkit.WebSettings
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yplay.player.data.CookieStore
import com.yplay.player.data.SettingsStore
import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.extract.DeviceTierProfile
import com.yplay.player.extract.ExtractorAttempt
import com.yplay.player.extract.InstagramExtractor
import com.yplay.player.extract.LinkRouter
import com.yplay.player.extract.MediaCandidate
import com.yplay.player.extract.MediaExtractor
import com.yplay.player.extract.MediaKind
import com.yplay.player.extract.MediaSniffer
import com.yplay.player.extract.PinterestExtractor
import com.yplay.player.extract.PreResolveQueue
import com.yplay.player.extract.RedditExtractor
import com.yplay.player.extract.SniffResult
import com.yplay.player.extract.TikTokExtractor
import com.yplay.player.extract.WebVideoPlatformsExtractor
import com.yplay.player.extract.WebViewNetworkSniffer
import com.yplay.player.extract.XTwitterExtractor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class ResolvedStreamPayload(
    val sourceUrl: String,
    val title: String,
    val uploader: String,
    val duration: Long,
    val thumbnail: String,
    val extractor: String,
    val qualities: List<QualityChoice>,
    val defaultQualityIndex: Int,
    val audioTracks: List<AudioChoice> = emptyList(),
    val subtitle: SubtitleChoice?,
    val availableSubtitles: List<SubtitleChoice> = emptyList(),
    val resolvedAtMs: Long = System.currentTimeMillis(),
    val isLive: Boolean = false,
    val resolveLatencyMs: Long = 0L,
    val cachedHit: Boolean = false,
    val attempts: List<ExtractorAttempt> = emptyList()
)

fun ResolvedStreamPayload.toMediaCandidates(audioOnly: Boolean = false): List<MediaCandidate> {
    if (audioOnly && audioTracks.isNotEmpty()) {
        return audioTracks.mapIndexed { idx, a ->
            MediaCandidate(
                url = a.url,
                kind = MediaKind.AUDIO,
                mime = if (a.ext == "opus" || a.ext == "webm") "audio/webm" else "audio/mp4",
                score = 100 - idx,
                headers = a.headers,
                qualityLabel = a.label
            )
        }
    }
    if (qualities.isEmpty() && audioTracks.isNotEmpty()) {
        return audioTracks.mapIndexed { idx, a ->
            MediaCandidate(
                url = a.url,
                kind = MediaKind.AUDIO,
                mime = if (a.ext == "opus" || a.ext == "webm") "audio/webm" else "audio/mp4",
                score = 100 - idx,
                headers = a.headers,
                qualityLabel = a.label
            )
        }
    }
    val ordered = ArrayList<QualityChoice>(qualities.size)
    val defIdx = defaultQualityIndex.coerceIn(0, (qualities.size - 1).coerceAtLeast(0))
    if (qualities.isNotEmpty()) ordered += qualities[defIdx]
    qualities.forEachIndexed { idx, q -> if (idx != defIdx) ordered += q }

    return ordered.mapIndexed { idx, q ->
        val kind = when {
            q.type == "hls" || q.ext.equals("m3u8", ignoreCase = true) -> MediaKind.HLS
            q.type == "dash" || q.ext.equals("mpd", ignoreCase = true) -> MediaKind.DASH
            else -> MediaKind.VIDEO
        }
        val mime = when (kind) {
            MediaKind.HLS -> "application/vnd.apple.mpegurl"
            MediaKind.DASH -> "application/dash+xml"
            MediaKind.VIDEO -> if (q.ext.equals("webm", ignoreCase = true)) "video/webm" else "video/mp4"
            MediaKind.AUDIO -> "audio/mp4"
        }
        MediaCandidate(
            url = q.url,
            kind = kind,
            mime = mime,
            score = 100 - idx,
            headers = q.headers,
            qualityLabel = q.label,
            height = q.height,
            audioUrl = q.audioUrl
        )
    }
}

data class ResolverHealth(
    val newpipeReady: Boolean,
    val ytdlpReady: Boolean,
    val ytdlpVersion: String,
    val ytdlpError: String?
)

class StreamResolver(private val appContext: Context) {

    private val newPipeInitialized = AtomicBoolean(false)
    private val ytdlpInitialized = AtomicBoolean(false)
    private val ytdlpLock = Any()

    @Volatile
    private var lastYtdlpError: String? = null

    private val cache = ConcurrentHashMap<String, ResolvedStreamPayload>()
    private val diskCache = StreamCacheStore(
        cacheDir = File(appContext.cacheDir, "yplay_stream_cache"),
        ttlMs = CACHE_TTL_MS,
        maxEntries = MAX_CACHE_ENTRIES
    )

    @Volatile
    private var runtimeStreamTtlMs: Long = CACHE_TTL_MS

    private val deviceTier by lazy { DeviceTierProfile.detect(appContext) }

    val preResolveQueue: PreResolveQueue by lazy {
        PreResolveQueue(
            resolver = this,
            maxLookahead = deviceTier.preResolveLookahead,
            maxThreads = deviceTier.preResolveThreads
        )
    }

    private val linkRouter: LinkRouter by lazy {
        val ytdlpFallbackPlugin = object : MediaExtractor {
            override val name: String = "yt-dlp"
            override fun canHandle(url: String): Boolean = StreamPicker.isHttpUrl(url)
            override suspend fun extract(url: String): SniffResult? {
                val processId = "yp_${System.nanoTime()}"
                return try {
                    ytdlpSniffFallback(url, null, processId)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                    throw ce
                }
            }
        }
        val deviceUa = runCatching { WebSettings.getDefaultUserAgent(appContext) }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: MediaSniffer.DEFAULT_UA
        val cookieStore = CookieStore.get(appContext)
        val guestCookieProvider: (String) -> String? = { url ->
            if (SettingsStore.get(appContext).current.allowOptionalSiteCookies) {
                cookieStore.cookieHeaderForUrl(url)
            } else {
                null
            }
        }
        val xExtractor = XTwitterExtractor(appContext, ::ytdlpSniffFallback)
        val ttExtractor = TikTokExtractor(appContext, ::ytdlpSniffFallback)
        val pinExtractor = PinterestExtractor(appContext, ::ytdlpSniffFallback)
        val rdExtractor = RedditExtractor(appContext, ::ytdlpSniffFallback)
        // Delegate yt-dlp fallback to LinkRouter so Instagram only runs yt-dlp once.
        val igExtractor = InstagramExtractor(appContext, ::ytdlpSniffFallback, invokeFallbackInternally = false)
        val mediaSnifferPlugin = MediaSniffer(
            userAgent = deviceUa,
            probeLimit = deviceTier.mediaSnifferProbeLimit,
            cookieProvider = guestCookieProvider
        )

        fun gated(plugin: MediaExtractor, enabledCheck: () -> Boolean) = object : MediaExtractor {
            override val name: String = plugin.name
            override fun canHandle(url: String): Boolean = enabledCheck() && plugin.canHandle(url)
            override suspend fun extract(url: String): SniffResult? = plugin.extract(url)
        }

        LinkRouter(
            extractors = listOf(
                gated(xExtractor) { SettingsStore.get(appContext).current.enableX },
                gated(ttExtractor) { SettingsStore.get(appContext).current.enableTikTok },
                gated(pinExtractor) { SettingsStore.get(appContext).current.enablePinterest },
                gated(rdExtractor) { SettingsStore.get(appContext).current.enableReddit },
                gated(igExtractor) { SettingsStore.get(appContext).current.enableInstagram },
                WebVideoPlatformsExtractor(appContext, ::ytdlpSniffFallback),
                mediaSnifferPlugin,
                ytdlpFallbackPlugin,
                object : MediaExtractor {
                    private val delegate = WebViewNetworkSniffer(
                        appContext = appContext,
                        timeoutMs = deviceTier.webViewSniffTimeoutMs
                    )
                    override val name: String = delegate.name
                    override fun canHandle(url: String): Boolean =
                        SettingsStore.get(appContext).current.webViewSnifferEnabled && delegate.canHandle(url)
                    override suspend fun extract(url: String): SniffResult? = delegate.extract(url)
                }
            ),
            perExtractorTimeoutMs = deviceTier.extractorTimeoutMs,
            urlUnwrapper = { u ->
                if (u.contains("://t.co/", ignoreCase = true)) {
                    SharedHttpClient.instance.resolveFinalUrl(u)
                } else {
                    u
                }
            }
        )
    }

    fun warmUpAsync() {
        Thread({
            // Keep cold boot cool: initialize only lightweight NewPipe at startup.
            // Heavy Python/yt-dlp/FFmpeg unpack runs lazily when first needed.
            ensureNewPipeInitialized()
        }, "YPlay-ResolverWarmup").apply {
            isDaemon = true
            start()
        }
    }

    fun warmUpYtDlpEngine(): Boolean {
        return ensureYtDlpInitialized()
    }

    fun getMemoryCacheCount(): Int = cache.size

    fun getStreamCacheStats(): StreamCacheStats = diskCache.getStats()

    fun clearStreamCaches() {
        cache.clear()
        diskCache.clear()
    }

    fun updateStreamCacheConfig(ttlMs: Long, maxEntries: Int) {
        runtimeStreamTtlMs = ttlMs.coerceAtLeast(60_000L)
        diskCache.updateConfig(runtimeStreamTtlMs, maxEntries)
    }

    fun getHealth(): ResolverHealth {
        val npOk = ensureNewPipeInitialized()
        val unpacked = File(appContext.noBackupFilesDir, "youtubedl-android/packages/python").isDirectory
        val ready = ytdlpInitialized.get() || npOk || unpacked
        val version = if (ytdlpInitialized.get()) readYtDlpVersion() else ""
        return ResolverHealth(
            newpipeReady = npOk,
            ytdlpReady = ready,
            ytdlpVersion = version,
            ytdlpError = lastYtdlpError
        )
    }

    fun updateYtDlp(): Pair<String, String> {
        ensureYtDlpInitialized()
        if (!ytdlpInitialized.get()) {
            throw IllegalStateException(lastYtdlpError ?: "yt-dlp engine is still initializing")
        }
        val status = YoutubeDL.getInstance().updateYoutubeDL(
            appContext,
            YoutubeDL.UpdateChannel._STABLE
        )
        cache.clear()
        diskCache.clear()
        val version = readYtDlpVersion()
        SettingsStore.get(appContext).update { it.copy(lastExtractorSyncMs = System.currentTimeMillis()) }
        val statusText = when (status) {
            YoutubeDL.UpdateStatus.DONE -> "updated"
            YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "up_to_date"
            null -> "unknown"
        }
        return statusText to version
    }

    /**
     * Checks daily on unmetered/connected devices if yt-dlp binary needs a quiet update (B6).
     */
    fun syncYtDlpIfStaleAsync() {
        val store = SettingsStore.get(appContext)
        val ageMs = System.currentTimeMillis() - store.current.lastExtractorSyncMs
        if (ageMs < YTDLP_DAILY_SYNC_MS) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return) ?: return
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) && deviceTier.isLowRam) return

        Thread({
            runCatching {
                val unpacked = File(appContext.noBackupFilesDir, "youtubedl-android/packages/python").isDirectory
                if (!unpacked && deviceTier.isLowRam) return@runCatching
                val (_, ver) = updateYtDlp()
                DiagnosticsManager.get(appContext).recordTrace("Extractor", "ytdlp_daily_sync", "ver=$ver")
            }
        }, "YPlay-YtDlpSync").apply {
            isDaemon = true
            start()
        }
    }

    fun resolve(
        rawUrl: String,
        forceRefresh: Boolean = false,
        preferredClient: String = "auto",
        serverMode: String = "native",
        serverUrl: String = "",
        allowWebViewFallback: Boolean = true
    ): ResolvedStreamPayload {
        val trimmedUrl = rawUrl.trim()
        require(StreamPicker.isHttpUrl(trimmedUrl)) {
            "Only http:// and https:// URLs can be resolved."
        }
        val cleanUrl = if (StreamPicker.isInstagramUrl(trimmedUrl)) {
            StreamPicker.normalizeInstagramUrl(trimmedUrl)
        } else {
            trimmedUrl
        }

        val startMs = System.currentTimeMillis()
        val settings = SettingsStore.get(appContext).current
        val (effectiveRegion, effectiveLang) = resolveRegionAndLang(settings.useDeviceRegion, settings.youtubeRegion, settings.contentLanguage)
        val clientKey = preferredClient.trim().lowercase().ifBlank { "auto" }
        val srvMode = serverMode.trim().lowercase().ifBlank { "native" }
        val srvUrl = serverUrl.trim().trimEnd('/')
        val activeDns = SharedHttpClient.instance.dnsResolver
        val cacheKey = "$cleanUrl|$clientKey|$srvMode|$srvUrl|$effectiveRegion|$effectiveLang|" +
            "${activeDns.activeModeId()}|${activeDns.activeCustomHost()}|${settings.allowOptionalSiteCookies}"
        if (forceRefresh) {
            cache.keys.filter { it.startsWith("$cleanUrl|") || it.startsWith("$trimmedUrl|") }
                .forEach { cache.remove(it) }
            diskCache.invalidateByUrl(cleanUrl)
            if (cleanUrl != trimmedUrl) diskCache.invalidateByUrl(trimmedUrl)
        } else {
            val now = System.currentTimeMillis()
            val cached = cache[cacheKey]
            if (cached != null && (now - cached.resolvedAtMs) < runtimeStreamTtlMs) {
                return cached.copy(
                    cachedHit = true,
                    resolveLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                )
            }
            val diskHit = diskCache.get(cacheKey, now)
            if (diskHit != null) {
                val hydrated = diskHit.copy(
                    cachedHit = true,
                    resolveLatencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                )
                cache[cacheKey] = hydrated
                hydrated.qualities.firstOrNull()?.url?.let { SharedHttpClient.instance.preconnectHost(it) }
                return hydrated
            }
        }

        val rawPayload = try {
            when {
                srvMode == "cobalt" && StreamPicker.isHttpUrl(srvUrl) -> {
                    runCatching { resolveViaCobalt(cleanUrl, srvUrl) }
                        .getOrElse {
                            if (StreamPicker.isYouTubeUrl(cleanUrl)) resolveYouTubeWithFallback(cleanUrl, clientKey, effectiveRegion, effectiveLang)
                            else resolveViaLinkRouter(cleanUrl, srvMode, effectiveRegion, allowWebViewFallback)
                        }
                }
                srvMode == "piped" && StreamPicker.isYouTubeUrl(cleanUrl) && StreamPicker.isHttpUrl(srvUrl) -> {
                    runCatching { resolveViaPiped(cleanUrl, srvUrl, effectiveRegion) }
                        .getOrElse { resolveYouTubeWithFallback(cleanUrl, clientKey, effectiveRegion, effectiveLang) }
                }
                srvMode == "invidious" && StreamPicker.isYouTubeUrl(cleanUrl) && StreamPicker.isHttpUrl(srvUrl) -> {
                    runCatching { resolveViaInvidious(cleanUrl, srvUrl, effectiveRegion) }
                        .getOrElse { resolveYouTubeWithFallback(cleanUrl, clientKey, effectiveRegion, effectiveLang) }
                }
                srvMode == "ytdlp_only" -> resolveViaYtDlp(cleanUrl, countryCode = effectiveRegion)
                StreamPicker.isYouTubeUrl(cleanUrl) -> resolveYouTubeWithFallback(cleanUrl, clientKey, effectiveRegion, effectiveLang)
                else -> resolveViaLinkRouter(cleanUrl, srvMode, effectiveRegion, allowWebViewFallback)
            }
        } catch (t: Throwable) {
            if (t !is InterruptedException && t !is kotlinx.coroutines.CancellationException) {
                DiagnosticsManager.get(appContext).recordFeatureFailure(
                    area = "Extractor",
                    summary = t.message?.ifBlank { t::class.java.simpleName } ?: "Stream resolution failed",
                    detail = "mode=$srvMode url=$cleanUrl"
                )
            }
            throw t
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val tunedDefaultIdx = StreamPicker.pickDefaultQualityIndex(
            qualities = rawPayload.qualities,
            prefer60fps = settings.prefer60fps,
            preferredCodec = settings.preferredCodec
        )
        val payload = rawPayload.copy(
            defaultQualityIndex = tunedDefaultIdx,
            resolveLatencyMs = elapsed,
            cachedHit = false
        )

        val now = System.currentTimeMillis()
        if (cache.size > MAX_CACHE_ENTRIES) {
            val cutoff = now - runtimeStreamTtlMs
            cache.entries.removeIf { it.value.resolvedAtMs < cutoff }
            if (cache.size > MAX_CACHE_ENTRIES) {
                cache.clear()
            }
        }
        cache[cacheKey] = payload
        diskCache.put(cacheKey, payload)
        payload.qualities.firstOrNull()?.url?.let { SharedHttpClient.instance.preconnectHost(it) }
        return payload
    }

    private fun resolveViaLinkRouter(
        cleanUrl: String,
        srvMode: String,
        region: String = "US",
        allowWebViewFallback: Boolean = true
    ): ResolvedStreamPayload {
        if (srvMode == "ytdlp_only") return resolveViaYtDlp(cleanUrl, countryCode = region)
        val outcome = linkRouter.routeBlocking(cleanUrl, allowWebViewFallback)
        val result = outcome.result
            ?: throw IllegalStateException(
                outcome.attempts.lastOrNull { it.reason.isNotBlank() }?.reason
                    ?: outcome.userMessage()
            )
        return sniffResultToPayload(cleanUrl, result, outcome.attempts)
    }

    private fun resolveViaCobalt(url: String, cobaltBase: String): ResolvedStreamPayload {
        val bodyJson = JSONObject().apply {
            put("url", url)
        }.toString()
        val req = Request.Builder()
            .url("${cobaltBase.trimEnd('/')}/")
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", SharedHttpClient.DEFAULT_USER_AGENT)
            .build()
        val raw = SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            val txt = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Cobalt returned HTTP ${resp.code}")
            txt
        }
        val root = JSONObject(raw)
        val status = root.optString("status").lowercase()
        if (status == "error") {
            throw IllegalStateException(root.optJSONObject("error")?.optString("code") ?: "Cobalt failed")
        }
        val headers = StreamPicker.sanitizeStreamHeaders(null, url)
        val qualities = ArrayList<QualityChoice>()
        when (status) {
            "redirect", "tunnel", "stream" -> {
                val mediaUrl = root.optString("url")
                if (StreamPicker.isHttpUrl(mediaUrl)) {
                    qualities += QualityChoice(
                        id = "cobalt-0",
                        label = "Cobalt Stream",
                        height = 1080,
                        type = if (mediaUrl.contains(".m3u8", true)) "hls" else "video",
                        ext = if (mediaUrl.contains(".m3u8", true)) "m3u8" else "mp4",
                        url = mediaUrl,
                        hasAudio = true,
                        headers = headers
                    )
                }
            }
            "picker" -> {
                val picker = root.optJSONArray("picker")
                if (picker != null) {
                    for (i in 0 until picker.length()) {
                        val obj = picker.optJSONObject(i) ?: continue
                        val pUrl = obj.optString("url")
                        if (!StreamPicker.isHttpUrl(pUrl)) continue
                        qualities += QualityChoice(
                            id = "cobalt-$i",
                            label = "Cobalt #${i + 1}",
                            height = 720,
                            type = "video",
                            ext = "mp4",
                            url = pUrl,
                            hasAudio = true,
                            headers = headers
                        )
                    }
                }
            }
        }
        if (qualities.isEmpty()) throw IllegalStateException("Cobalt returned no playable stream URL")
        return ResolvedStreamPayload(
            sourceUrl = url,
            title = root.optString("filename").substringBeforeLast('.').ifBlank { "Cobalt Stream" },
            uploader = "Cobalt",
            duration = 0L,
            thumbnail = "",
            extractor = "Cobalt",
            qualities = qualities,
            defaultQualityIndex = 0,
            audioTracks = emptyList(),
            subtitle = null
        )
    }

    private fun ytdlpSniffFallback(url: String, referer: String?): SniffResult? =
        ytdlpSniffFallback(url, referer, processId = "yp_${System.nanoTime()}")

    private fun ytdlpSniffFallback(url: String, referer: String?, processId: String): SniffResult? {
        return runCatching {
            val payload = resolveViaYtDlp(url = url, referer = referer, processId = processId)
            val candidates = payload.toMediaCandidates()
            if (candidates.isEmpty()) null
            else SniffResult(
                pageUrl = url,
                title = payload.title,
                thumbnail = payload.thumbnail.ifBlank { null },
                candidates = candidates,
                uploader = payload.uploader,
                durationSec = payload.duration,
                isLive = payload.isLive,
                extractorName = payload.extractor
            )
        }.getOrNull()
    }

    private fun sniffResultToPayload(
        sourceUrl: String,
        sniff: SniffResult,
        attempts: List<ExtractorAttempt>
    ): ResolvedStreamPayload {
        val qualities = ArrayList<QualityChoice>()
        val audioTracks = ArrayList<AudioChoice>()
        sniff.candidates.forEachIndexed { idx, c ->
            when (c.kind) {
                MediaKind.AUDIO -> {
                    audioTracks += AudioChoice(
                        id = "aud-$idx",
                        label = c.qualityLabel.ifBlank { "Audio" },
                        ext = "m4a",
                        bitrateKbps = 128,
                        codec = "mp4a",
                        trackName = "",
                        locale = "",
                        url = c.url,
                        headers = c.headers
                    )
                }
                else -> {
                    val type = when (c.kind) {
                        MediaKind.HLS -> "hls"
                        MediaKind.DASH -> "dash"
                        else -> "video"
                    }
                    val ext = when (c.kind) {
                        MediaKind.HLS -> "m3u8"
                        MediaKind.DASH -> "mpd"
                        else -> if (c.mime?.contains("webm", ignoreCase = true) == true) "webm" else "mp4"
                    }
                    qualities += QualityChoice(
                        id = "cand-$idx",
                        label = c.qualityLabel.ifBlank {
                            if (c.height > 0) "${c.height}p ${ext.uppercase()}"
                            else if (c.kind == MediaKind.HLS) "Auto HLS"
                            else ext.uppercase()
                        },
                        height = c.height,
                        type = type,
                        ext = ext,
                        url = c.url,
                        audioUrl = c.audioUrl,
                        hasAudio = true,
                        headers = c.headers
                    )
                }
            }
        }
        return ResolvedStreamPayload(
            sourceUrl = sourceUrl,
            title = sniff.title?.ifBlank { null } ?: "Stream Video",
            uploader = sniff.uploader,
            duration = sniff.durationSec,
            thumbnail = sniff.thumbnail.orEmpty(),
            extractor = sniff.extractorName,
            qualities = qualities,
            defaultQualityIndex = StreamPicker.pickDefaultQualityIndex(qualities),
            audioTracks = audioTracks,
            subtitle = null,
            isLive = sniff.isLive,
            attempts = attempts
        )
    }

    private fun extractYouTubeId(url: String): String? {
        return Regex(
            """(?:youtube(?:-nocookie)?\.com/(?:watch\?(?:[^#]*&)?v=|shorts/|live/|embed/|v/)|youtu\.be/)([A-Za-z0-9_-]{11})""",
            RegexOption.IGNORE_CASE
        ).find(url)?.groupValues?.getOrNull(1)
    }

    private fun resolveViaPiped(url: String, pipedBase: String, region: String = "US"): ResolvedStreamPayload {
        val vidId = extractYouTubeId(url) ?: throw IllegalStateException("Invalid YouTube URL")
        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(
            "$pipedBase/streams/$vidId?region=$region",
            allowErrorBody = true
        ) ?: throw IllegalStateException("Piped server unreachable")
        val root = JSONObject(fetched.second)
        if (root.has("error") && !root.has("title")) {
            throw IllegalStateException(root.optString("message", root.optString("error", "Piped error")))
        }
        val headers = StreamPicker.sanitizeStreamHeaders(null, url)
        val candidates = ArrayList<StreamCandidate>()

        val vStreams = root.optJSONArray("videoStreams")
        if (vStreams != null) {
            for (i in 0 until vStreams.length()) {
                val obj = vStreams.optJSONObject(i) ?: continue
                val sUrl = obj.optString("url")
                if (sUrl.isBlank()) continue
                val videoOnly = obj.optBoolean("videoOnly", true)
                val height = obj.optInt("height", parseHeight(obj.optString("quality")))
                val mime = obj.optString("mimeType").lowercase()
                val ext = if (mime.contains("webm")) "webm" else "mp4"
                candidates += StreamCandidate(
                    id = "piped-v-$i",
                    ext = ext,
                    height = height,
                    width = obj.optInt("width", 0),
                    fps = obj.optInt("fps", 0),
                    tbr = obj.optDouble("bitrate", 0.0) / 1000.0,
                    vcodec = obj.optString("codec").ifBlank { "avc1" },
                    acodec = if (videoOnly) "none" else "mp4a",
                    url = sUrl,
                    headers = headers
                )
            }
        }
        val aStreams = root.optJSONArray("audioStreams")
        if (aStreams != null) {
            for (i in 0 until aStreams.length()) {
                val obj = aStreams.optJSONObject(i) ?: continue
                val sUrl = obj.optString("url")
                if (sUrl.isBlank()) continue
                val mime = obj.optString("mimeType").lowercase()
                val ext = if (mime.contains("webm")) "webm" else "m4a"
                val kbps = obj.optDouble("bitrate", 128000.0) / 1000.0
                candidates += StreamCandidate(
                    id = "piped-a-$i",
                    ext = ext,
                    abr = kbps,
                    tbr = kbps,
                    vcodec = "none",
                    acodec = obj.optString("codec").ifBlank { "mp4a" },
                    url = sUrl,
                    headers = headers,
                    audioTrackName = obj.optString("audioTrackName"),
                    audioLocale = obj.optString("audioTrackLocale"),
                    isDefaultAudio = obj.optBoolean("audioTrackType", true)
                )
            }
        }
        val hlsUrl = root.optString("hls").ifBlank { null }
        val isLive = root.optBoolean("livestream", false)
        val qualities = StreamPicker.selectYtDlpQualities(
            candidates = candidates,
            fallbackUrl = hlsUrl,
            fallbackExt = "m3u8",
            fallbackHeaders = headers,
            isLive = isLive
        )
        val audioTracks = StreamPicker.selectAudioTracks(candidates)
        if (qualities.isEmpty() && audioTracks.isEmpty()) {
            throw IllegalStateException("Piped returned no playable streams")
        }
        val subCands = ArrayList<SubtitleCandidate>()
        val subsArr = root.optJSONArray("subtitles")
        if (subsArr != null) {
            for (i in 0 until subsArr.length()) {
                val obj = subsArr.optJSONObject(i) ?: continue
                val sUrl = obj.optString("url")
                if (!StreamPicker.isHttpUrl(sUrl)) continue
                val mime = obj.optString("mimeType").lowercase()
                val ext = when {
                    mime.contains("vtt") -> "vtt"
                    mime.contains("srt") -> "srt"
                    mime.contains("ttml") -> "ttml"
                    else -> obj.optString("ext").ifBlank { "vtt" }
                }
                subCands += SubtitleCandidate(
                    lang = obj.optString("code").ifBlank { obj.optString("name").ifBlank { "en" } },
                    ext = ext,
                    url = sUrl,
                    autoGenerated = obj.optBoolean("autoGenerated", false),
                    headers = headers
                )
            }
        }
        val rankedSubs = StreamPicker.rankSubtitles(subCands, SettingsStore.get(appContext).current.captionsLanguage)
        return ResolvedStreamPayload(
            sourceUrl = url,
            title = root.optString("title").ifBlank { "YouTube Video" },
            uploader = root.optString("uploader"),
            duration = root.optLong("duration", 0L).coerceAtLeast(0L),
            thumbnail = root.optString("thumbnailUrl"),
            extractor = "Piped",
            qualities = qualities,
            defaultQualityIndex = StreamPicker.pickDefaultQualityIndex(qualities),
            audioTracks = audioTracks,
            subtitle = rankedSubs.firstOrNull(),
            availableSubtitles = rankedSubs,
            isLive = isLive
        )
    }

    private fun resolveViaInvidious(url: String, invBase: String, region: String = "US"): ResolvedStreamPayload {
        val vidId = extractYouTubeId(url) ?: throw IllegalStateException("Invalid YouTube URL")
        val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(
            "$invBase/api/v1/videos/$vidId?region=$region",
            allowErrorBody = true
        ) ?: throw IllegalStateException("Invidious server unreachable")
        val root = JSONObject(fetched.second)
        if (root.has("error")) {
            throw IllegalStateException(root.optString("error", "Invidious error"))
        }
        val headers = StreamPicker.sanitizeStreamHeaders(null, url)
        val candidates = ArrayList<StreamCandidate>()
        fun collectInv(arr: JSONArray?, prog: Boolean) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sUrl = obj.optString("url")
                if (sUrl.isBlank()) continue
                val type = obj.optString("type").lowercase()
                val isAud = type.startsWith("audio/")
                val ext = if (type.contains("webm")) "webm" else if (isAud) "m4a" else "mp4"
                val height = parseHeight(obj.optString("resolution"))
                val kbps = obj.optDouble("bitrate", 0.0) / 1000.0
                candidates += StreamCandidate(
                    id = obj.optString("itag").ifBlank { "inv-$i" },
                    ext = ext,
                    height = if (isAud) 0 else height,
                    fps = obj.optInt("fps", 0),
                    abr = if (isAud) kbps else 0.0,
                    tbr = kbps,
                    vcodec = if (isAud) "none" else "avc1",
                    acodec = if (prog || isAud) "mp4a" else "none",
                    url = sUrl,
                    headers = headers
                )
            }
        }
        collectInv(root.optJSONArray("formatStreams"), prog = true)
        collectInv(root.optJSONArray("adaptiveFormats"), prog = false)
        val hlsUrl = root.optString("hlsUrl").ifBlank { null }
        val isLive = root.optBoolean("liveNow", false)
        val qualities = StreamPicker.selectYtDlpQualities(
            candidates = candidates,
            fallbackUrl = hlsUrl,
            fallbackExt = "m3u8",
            fallbackHeaders = headers,
            isLive = isLive
        )
        val audioTracks = StreamPicker.selectAudioTracks(candidates)
        if (qualities.isEmpty() && audioTracks.isEmpty()) {
            throw IllegalStateException("Invidious returned no playable streams")
        }
        val thumbs = root.optJSONArray("videoThumbnails")
        val thumb = (0 until (thumbs?.length() ?: 0)).firstNotNullOfOrNull { idx ->
            thumbs?.optJSONObject(idx)?.optString("url")?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val subCands = ArrayList<SubtitleCandidate>()
        val capArr = root.optJSONArray("captions")
        if (capArr != null) {
            for (i in 0 until capArr.length()) {
                val obj = capArr.optJSONObject(i) ?: continue
                val rawCapUrl = obj.optString("url")
                if (rawCapUrl.isBlank()) continue
                val fullCapUrl = if (rawCapUrl.startsWith("http", ignoreCase = true)) rawCapUrl else "${invBase.trimEnd('/')}$rawCapUrl"
                if (!StreamPicker.isHttpUrl(fullCapUrl)) continue
                subCands += SubtitleCandidate(
                    lang = obj.optString("language_code").ifBlank { obj.optString("label").ifBlank { "en" } },
                    ext = "vtt",
                    url = fullCapUrl,
                    autoGenerated = obj.optString("label").contains("auto", ignoreCase = true),
                    headers = headers
                )
            }
        }
        val rankedSubs = StreamPicker.rankSubtitles(subCands, SettingsStore.get(appContext).current.captionsLanguage)
        return ResolvedStreamPayload(
            sourceUrl = url,
            title = root.optString("title").ifBlank { "YouTube Video" },
            uploader = root.optString("author"),
            duration = root.optLong("lengthSeconds", 0L).coerceAtLeast(0L),
            thumbnail = thumb,
            extractor = "Invidious",
            qualities = qualities,
            defaultQualityIndex = StreamPicker.pickDefaultQualityIndex(qualities),
            audioTracks = audioTracks,
            subtitle = rankedSubs.firstOrNull(),
            availableSubtitles = rankedSubs,
            isLive = isLive
        )
    }

    private fun resolveInstagramWithFallback(initialUrl: String): ResolvedStreamPayload {
        val igHeaders = mapOf(
            "User-Agent" to SharedHttpClient.DEFAULT_USER_AGENT,
            "Accept-Language" to "en-US,en;q=0.9",
            "Referer" to "https://www.instagram.com/"
        )
        var targetUrl = initialUrl
        if (targetUrl.contains("/share/", ignoreCase = true) || targetUrl.contains("instagr.am", ignoreCase = true)) {
            val redirected = SharedHttpClient.instance.resolveFinalUrl(targetUrl, igHeaders)
            if (StreamPicker.isHttpUrl(redirected) && !redirected.contains("/accounts/login", ignoreCase = true)) {
                targetUrl = StreamPicker.normalizeInstagramUrl(redirected)
            }
        }

        val errors = ArrayList<String>()
        val ytdlpTargets = LinkedHashSet<String>().apply {
            add(targetUrl)
            add(targetUrl.replace("/reel/", "/p/"))
        }
        for (candidateUrl in ytdlpTargets) {
            try {
                val payload = resolveViaYtDlp(
                    url = candidateUrl,
                    referer = "https://www.instagram.com/"
                )
                if (payload.qualities.isNotEmpty() || payload.audioTracks.isNotEmpty()) {
                    return payload.copy(sourceUrl = initialUrl)
                }
            } catch (t: Throwable) {
                errors += "yt-dlp($candidateUrl): ${t.message ?: t.javaClass.simpleName}"
            }
        }

        // Direct OkHttp embed/HTML fallback when Instagram blocks or rate-limits yt-dlp
        val htmlTargets = StreamPicker.buildInstagramEmbedUrls(targetUrl)
        for (pageUrl in htmlTargets) {
            val fetched = SharedHttpClient.instance.fetchTextFollowingRedirects(pageUrl, igHeaders) ?: continue
            val (finalUrl, html) = fetched
            val parsed = StreamPicker.extractInstagramMediaFromHtml(targetUrl, html) ?: continue
            val streamHeaders = StreamPicker.sanitizeStreamHeaders(igHeaders, finalUrl)
            val quality = QualityChoice(
                id = "ig-mp4",
                label = "HD MP4",
                height = 720,
                type = "video",
                ext = "mp4",
                url = parsed.videoUrl,
                hasAudio = true,
                headers = streamHeaders
            )
            return ResolvedStreamPayload(
                sourceUrl = initialUrl,
                title = parsed.title,
                uploader = parsed.uploader,
                duration = 0L,
                thumbnail = parsed.thumbnailUrl,
                extractor = "Instagram",
                qualities = listOf(quality),
                defaultQualityIndex = 0,
                audioTracks = emptyList(),
                subtitle = null
            )
        }

        throw IllegalStateException(
            errors.joinToString(" | ").ifBlank { "Unable to extract Instagram video. Post may be private or require login." }
        )
    }

    private fun resolveYouTubeWithFallback(
        url: String,
        preferredClient: String,
        region: String = "US",
        lang: String = "en"
    ): ResolvedStreamPayload {
        val errors = ArrayList<String>()

        if (preferredClient == "android_vr") {
            try {
                val vrPayload = resolveViaYtDlp(url, "youtube:player_client=android_vr,mweb,web", countryCode = region)
                if (vrPayload.qualities.isNotEmpty() || vrPayload.audioTracks.isNotEmpty()) {
                    return vrPayload.copy(extractor = "yt-dlp:AndroidVR")
                }
            } catch (t: Throwable) {
                errors += "AndroidVR: ${t.message ?: t.javaClass.simpleName}"
            }
        }

        try {
            val payload = resolveViaNewPipe(url, region, lang)
            if (payload.qualities.isNotEmpty() || payload.audioTracks.isNotEmpty()) {
                return payload
            }
        } catch (t: Throwable) {
            errors += "NewPipe: ${t.message ?: t.javaClass.simpleName}"
            Log.w(TAG, "NewPipe YouTube extraction failed, trying yt-dlp client fallbacks", t)
        }

        if (preferredClient != "android_vr") {
            try {
                val vrPayload = resolveViaYtDlp(url, "youtube:player_client=android_vr,mweb", countryCode = region)
                if (vrPayload.qualities.isNotEmpty() || vrPayload.audioTracks.isNotEmpty()) {
                    return vrPayload.copy(extractor = "yt-dlp:AndroidVR")
                }
            } catch (t: Throwable) {
                errors += "AndroidVR: ${t.message ?: t.javaClass.simpleName}"
            }
        }

        return try {
            resolveViaYtDlp(url, "youtube:player_client=ios,tv", countryCode = region)
        } catch (ytErr: Throwable) {
            errors += "yt-dlp: ${ytErr.message ?: ytErr.javaClass.simpleName}"
            throw IllegalStateException(
                errors.joinToString(" | ").ifBlank { "Unable to extract playable YouTube stream." },
                ytErr
            )
        }
    }

    private fun resolveViaNewPipe(url: String, region: String = "US", lang: String = "en"): ResolvedStreamPayload {
        check(ensureNewPipeInitialized()) { "NewPipe extractor initialization failed." }
        syncNewPipeLocale(lang, region)
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val isLive = info.streamType == StreamType.LIVE_STREAM ||
            info.streamType == StreamType.AUDIO_LIVE_STREAM ||
            info.streamType.name.contains("LIVE", ignoreCase = true)
        val headers = StreamPicker.sanitizeStreamHeaders(null, url)

        val candidates = ArrayList<StreamCandidate>()

        for (vs in info.videoStreams.orEmpty()) {
            if (!vs.isUrl) continue
            val streamUrl = vs.content.orEmpty()
            if (streamUrl.isBlank()) continue
            val height = if (vs.height > 0) vs.height else parseHeight(vs.getResolution())
            val ext = vs.format?.suffix ?: "mp4"
            candidates += StreamCandidate(
                id = if (vs.itag > 0) "np-prog-${vs.itag}" else "np-prog-${height}p",
                ext = ext,
                height = height,
                width = vs.width,
                fps = vs.fps,
                tbr = vs.bitrate.toDouble().coerceAtLeast(0.0) / 1000.0,
                vcodec = vs.codec.orEmpty().ifBlank { "avc1" },
                acodec = if (vs.isVideoOnly()) "none" else "mp4a",
                protocol = if (vs.deliveryMethod == DeliveryMethod.HLS) "m3u8" else "https",
                url = streamUrl,
                headers = headers,
                isHls = vs.deliveryMethod == DeliveryMethod.HLS
            )
        }

        for (vs in info.videoOnlyStreams.orEmpty()) {
            if (!vs.isUrl) continue
            if (vs.deliveryMethod == DeliveryMethod.DASH && vs.content.isNullOrBlank()) continue
            val streamUrl = vs.content.orEmpty()
            if (streamUrl.isBlank()) continue
            val height = if (vs.height > 0) vs.height else parseHeight(vs.getResolution())
            val ext = vs.format?.suffix ?: "mp4"
            candidates += StreamCandidate(
                id = if (vs.itag > 0) "np-hd-${vs.itag}" else "np-hd-${height}p",
                ext = ext,
                height = height,
                width = vs.width,
                fps = vs.fps,
                tbr = vs.bitrate.toDouble().coerceAtLeast(0.0) / 1000.0,
                vcodec = vs.codec.orEmpty().ifBlank { if (ext == "mp4") "avc1" else "vp9" },
                acodec = "none",
                protocol = if (vs.deliveryMethod == DeliveryMethod.HLS) "m3u8" else "https",
                url = streamUrl,
                headers = headers,
                isHls = vs.deliveryMethod == DeliveryMethod.HLS
            )
        }

        for (aus in info.audioStreams.orEmpty()) {
            if (!aus.isUrl) continue
            val streamUrl = aus.content.orEmpty()
            if (streamUrl.isBlank()) continue
            val ext = aus.format?.suffix ?: "m4a"
            val kbps = if (aus.averageBitrate > 0) aus.averageBitrate.toDouble() else aus.bitrate / 1000.0
            val trackType = aus.audioTrackType
            val isDefault = trackType == null || trackType == AudioTrackType.ORIGINAL
            candidates += StreamCandidate(
                id = if (aus.itag > 0) "np-aud-${aus.itag}" else "np-aud",
                ext = ext,
                abr = kbps,
                tbr = kbps,
                vcodec = "none",
                acodec = aus.codec.orEmpty().ifBlank { if (ext == "m4a") "mp4a" else "opus" },
                protocol = "https",
                url = streamUrl,
                headers = headers,
                audioTrackName = aus.audioTrackName.orEmpty(),
                audioLocale = aus.audioLocale?.language.orEmpty(),
                isDefaultAudio = isDefault
            )
        }

        val hlsUrl = info.hlsUrl.orEmpty()
        if (hlsUrl.isNotBlank()) {
            candidates += StreamCandidate(
                id = "np-hls",
                ext = "m3u8",
                height = 720,
                vcodec = "avc1",
                acodec = "mp4a",
                protocol = "m3u8",
                url = hlsUrl,
                manifestUrl = hlsUrl,
                headers = headers,
                isHls = true
            )
        }

        val qualities = StreamPicker.selectYtDlpQualities(
            candidates = candidates,
            fallbackUrl = hlsUrl.ifBlank { null },
            fallbackExt = "m3u8",
            fallbackHeaders = headers,
            isLive = isLive
        )
        val audioTracks = StreamPicker.selectAudioTracks(candidates)

        val subtitleCandidates = info.subtitles.orEmpty().mapNotNull { sub ->
            if (!sub.isUrl || sub.content.isNullOrBlank()) return@mapNotNull null
            val fmt = sub.format
            val ext = when (fmt) {
                MediaFormat.VTT -> "vtt"
                MediaFormat.SRT -> "srt"
                MediaFormat.TTML -> "ttml"
                else -> sub.extension?.lowercase().orEmpty()
            }
            if (ext !in setOf("vtt", "srt", "ttml", "srv3", "srv2", "srv1", "json3", "xml")) return@mapNotNull null
            SubtitleCandidate(
                lang = sub.languageTag.orEmpty().ifBlank { "en" },
                ext = ext,
                url = sub.content,
                autoGenerated = sub.isAutoGenerated,
                headers = headers
            )
        }

        val bestThumb = info.thumbnails.orEmpty()
            .maxByOrNull { it.height }
            ?.url
            .orEmpty()
        val rankedSubs = StreamPicker.rankSubtitles(subtitleCandidates, SettingsStore.get(appContext).current.captionsLanguage)

        return ResolvedStreamPayload(
            sourceUrl = url,
            title = info.name.orEmpty().ifBlank { "YouTube Video" },
            uploader = info.uploaderName.orEmpty(),
            duration = info.duration.coerceAtLeast(0L),
            thumbnail = bestThumb,
            extractor = "NewPipe:YouTube",
            qualities = qualities,
            defaultQualityIndex = StreamPicker.pickDefaultQualityIndex(qualities),
            audioTracks = audioTracks,
            subtitle = rankedSubs.firstOrNull(),
            availableSubtitles = rankedSubs,
            isLive = isLive
        )
    }

    private fun resolveViaYtDlp(
        url: String,
        extractorArgs: String? = null,
        referer: String? = null,
        countryCode: String? = null,
        processId: String = "yp_${System.nanoTime()}"
    ): ResolvedStreamPayload {
        ensureYtDlpInitialized()
        if (!ytdlpInitialized.get()) {
            throw IllegalStateException(
                lastYtdlpError ?: "Embedded yt-dlp engine could not initialize."
            )
        }

        var acquiredDnsProxy = false
        val localProxyPort = if (SharedHttpClient.instance.dnsResolver.isFilteringOrCustomActive()) {
            runCatching { YPlayLocalDnsProxy.shared.acquirePort() }.getOrDefault(-1).also {
                if (it > 0) acquiredDnsProxy = true
            }
        } else {
            -1
        }
        val tempCookieFile = if (SettingsStore.get(appContext).current.allowOptionalSiteCookies) {
            runCatching { CookieStore.get(appContext).exportNetscapeCookieFile(url, appContext.cacheDir) }.getOrNull()
        } else {
            null
        }
        try {
            val request = YoutubeDLRequest(url)
                .addOption("--dump-single-json")
                .addOption("--no-playlist")
                .addOption("--no-warnings")
                .addOption("--socket-timeout", "15")
                .addOption("--user-agent", SharedHttpClient.DEFAULT_USER_AGENT)
            if (tempCookieFile != null && tempCookieFile.isFile) {
                request.addOption("--cookies", tempCookieFile.absolutePath)
            }
            if (localProxyPort > 0) {
                request.addOption("--proxy", "http://127.0.0.1:$localProxyPort")
            }
            if (!countryCode.isNullOrBlank()) {
                request.addOption("--geo-bypass-country", countryCode)
            }
            if (!referer.isNullOrBlank()) {
                request.addOption("--referer", referer)
            }
            if (!extractorArgs.isNullOrBlank()) {
                request.addOption("--extractor-args", extractorArgs)
            }

            val response = YoutubeDL.getInstance().execute(request, processId)
            val stdout = response.out.trim()
            if (stdout.isEmpty()) {
                val err = response.err.trim()
                throw IllegalStateException(
                    err.ifBlank { "yt-dlp returned empty output (exit ${response.exitCode})." }
                )
            }

            val jsonStart = stdout.indexOf('{')
            val root = JSONObject(if (jsonStart >= 0) stdout.substring(jsonStart) else stdout)

        val entries = root.optJSONArray("entries")
        val target = if (entries != null && entries.length() > 0) {
            entries.optJSONObject(0) ?: root
        } else {
            root
        }

        val fallbackUrl = target.optString("url").ifBlank { target.optString("manifest_url") }
        val rootHeaders = jsonMapToHeaders(target.optJSONObject("http_headers"), url, fallbackUrl.ifBlank { null })
        val candidates = ArrayList<StreamCandidate>()

        fun appendFormatArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fUrl = obj.optString("url")
                val fManifest = obj.optString("manifest_url")
                if (fUrl.isBlank() && fManifest.isBlank()) continue
                val mediaTarget = fUrl.ifBlank { fManifest }
                val fHeaders = jsonMapToHeaders(obj.optJSONObject("http_headers"), url, mediaTarget)
                    .ifEmpty { rootHeaders }
                val protocol = obj.optString("protocol")
                val ext = obj.optString("ext", "mp4")
                val isHls = protocol.contains("m3u8", ignoreCase = true) ||
                    fUrl.contains(".m3u8", ignoreCase = true) ||
                    fManifest.contains(".m3u8", ignoreCase = true)
                val formatNote = obj.optString("format_note")
                val lang = obj.optString("language")
                val isDub = formatNote.contains("dub", ignoreCase = true) ||
                    formatNote.contains("descriptive", ignoreCase = true)
                candidates += StreamCandidate(
                    id = obj.optString("format_id"),
                    ext = ext,
                    height = obj.optInt("height", 0),
                    width = obj.optInt("width", 0),
                    fps = obj.optDouble("fps", 0.0).toInt(),
                    tbr = obj.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                    abr = obj.optDouble("abr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                    vcodec = obj.optString("vcodec"),
                    acodec = obj.optString("acodec"),
                    protocol = protocol,
                    url = fUrl,
                    manifestUrl = fManifest,
                    headers = fHeaders,
                    isHls = isHls,
                    audioTrackName = formatNote,
                    audioLocale = lang,
                    isDefaultAudio = !isDub
                )
            }
        }

        appendFormatArray(target.optJSONArray("formats"))
        appendFormatArray(target.optJSONArray("requested_formats"))

        val fallbackExt = target.optString("ext", "mp4")
        val liveStatus = target.optString("live_status")
        val isLive = target.optBoolean("is_live", false) ||
            liveStatus.equals("is_live", ignoreCase = true)

        val qualities = StreamPicker.selectYtDlpQualities(
            candidates = candidates,
            fallbackUrl = fallbackUrl.ifBlank { null },
            fallbackExt = fallbackExt,
            fallbackHeaders = rootHeaders,
            isLive = isLive
        )
        val audioTracks = StreamPicker.selectAudioTracks(candidates)

        if (qualities.isEmpty() && audioTracks.isEmpty()) {
            throw IllegalStateException("No playable video or audio format was returned for this link.")
        }

        val subtitleCandidates = ArrayList<SubtitleCandidate>()
        collectYtDlpSubtitles(target.optJSONObject("subtitles"), false, rootHeaders, subtitleCandidates)
        collectYtDlpSubtitles(target.optJSONObject("automatic_captions"), true, rootHeaders, subtitleCandidates)

        val rankedSubs = StreamPicker.rankSubtitles(subtitleCandidates, SettingsStore.get(appContext).current.captionsLanguage)
        return ResolvedStreamPayload(
            sourceUrl = url,
            title = target.optString("title")
                .ifBlank { target.optString("fulltitle") }
                .ifBlank { "Streamed Video" },
            uploader = target.optString("uploader")
                .ifBlank { target.optString("channel") },
            duration = target.optLong("duration", 0L).coerceAtLeast(0L),
            thumbnail = target.optString("thumbnail"),
            extractor = target.optString("extractor_key")
                .ifBlank { target.optString("extractor") }
                .ifBlank { "yt-dlp" },
            qualities = qualities,
            defaultQualityIndex = StreamPicker.pickDefaultQualityIndex(qualities),
            audioTracks = audioTracks,
            subtitle = rankedSubs.firstOrNull(),
            availableSubtitles = rankedSubs,
            isLive = isLive
        )
        } finally {
            if (tempCookieFile != null) {
                runCatching { tempCookieFile.delete() }
            }
            if (acquiredDnsProxy) {
                YPlayLocalDnsProxy.shared.releaseLease()
            }
        }
    }

    private fun collectYtDlpSubtitles(
        subObj: JSONObject?,
        autoGenerated: Boolean,
        defaultHeaders: Map<String, String>,
        out: MutableList<SubtitleCandidate>
    ) {
        if (subObj == null) return
        val langs = subObj.keys()
        while (langs.hasNext()) {
            val lang = langs.next()
            val tracks = subObj.optJSONArray(lang) ?: continue
            for (i in 0 until tracks.length()) {
                val track = tracks.optJSONObject(i) ?: continue
                val subUrl = track.optString("url")
                if (subUrl.isBlank()) continue
                val ext = track.optString("ext").lowercase()
                out += SubtitleCandidate(
                    lang = lang,
                    ext = ext,
                    url = subUrl,
                    autoGenerated = autoGenerated,
                    headers = defaultHeaders
                )
            }
        }
    }

    private fun jsonMapToHeaders(
        obj: JSONObject?,
        pageUrl: String,
        targetMediaUrl: String? = null
    ): Map<String, String> {
        val raw = LinkedHashMap<String, String>()
        if (obj != null) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (v.isNotBlank()) raw[k] = v
            }
        }
        return StreamPicker.sanitizeStreamHeaders(raw, pageUrl, targetMediaUrl)
    }

    private fun resolveRegionAndLang(useDeviceRegion: Boolean, configuredRegion: String, configuredLang: String): Pair<String, String> {
        val rawRegion = if (useDeviceRegion) {
            Locale.getDefault().country.ifBlank { configuredRegion }
        } else {
            configuredRegion
        }
        val cleanRegion = rawRegion.trim().uppercase(Locale.US).take(2).ifBlank { "US" }
        val cleanLang = configuredLang.trim().lowercase(Locale.US).take(5).ifBlank { "en" }
        return cleanRegion to cleanLang
    }

    @Volatile
    private var appliedRegionLang: Pair<String, String>? = null

    private fun syncNewPipeLocale(lang: String, region: String) {
        val target = lang to region
        if (appliedRegionLang == target) return
        synchronized(this) {
            if (appliedRegionLang == target) return
            runCatching {
                NewPipe.setupLocalization(Localization(lang, region), ContentCountry(region))
                appliedRegionLang = target
            }
        }
    }

    private fun ensureNewPipeInitialized(): Boolean {
        if (newPipeInitialized.get()) return true
        return synchronized(this) {
            if (newPipeInitialized.get()) return@synchronized true
            try {
                val st = SettingsStore.get(appContext).current
                val (region, lang) = resolveRegionAndLang(st.useDeviceRegion, st.youtubeRegion, st.contentLanguage)
                NewPipe.init(
                    SharedHttpClient.instance,
                    Localization(lang, region),
                    ContentCountry(region)
                )
                appliedRegionLang = lang to region
                newPipeInitialized.set(true)
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to init NewPipe", t)
                false
            }
        }
    }

    private fun ensureYtDlpInitialized(): Boolean {
        if (ytdlpInitialized.get()) return true
        synchronized(ytdlpLock) {
            if (ytdlpInitialized.get()) return true
            return try {
                YoutubeDL.getInstance().init(appContext)
                runCatching { FFmpeg.getInstance().init(appContext) }
                    .onFailure { Log.w(TAG, "FFmpeg init warning", it) }
                ytdlpInitialized.set(true)
                lastYtdlpError = null
                val ver = readYtDlpVersion()
                Log.i(TAG, "YoutubeDL initialized: $ver")
                true
            } catch (t: Throwable) {
                lastYtdlpError = t.message ?: t.javaClass.simpleName
                Log.e(TAG, "Failed to init YoutubeDL", t)
                false
            }
        }
    }

    private fun readYtDlpVersion(): String {
        val v1 = runCatching { YoutubeDL.getInstance().versionName(appContext) }.getOrNull().orEmpty()
        if (v1.isNotBlank()) return v1
        return runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull().orEmpty()
    }

    private fun parseHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        val digits = Regex("""(\d{3,4})""").find(resolution)?.groupValues?.getOrNull(1) ?: return 0
        return digits.toIntOrNull() ?: 0
    }

    companion object {
        private const val TAG = "YPlayStreamResolver"
        private const val CACHE_TTL_MS = 20 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 64
        private const val YTDLP_DAILY_SYNC_MS = 24 * 60 * 60 * 1000L
    }
}
