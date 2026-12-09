package com.yplay.player.server

import android.content.Context
import android.util.Log
import com.yplay.player.extract.YouTubePlaylistImporter
import com.yplay.player.extractor.OkHttpDownloader
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.extractor.toMediaCandidates
import com.yplay.player.media.DeviceMediaScanner
import com.yplay.player.playback.NativeMediaCache
import com.yplay.player.playback.optSafeString
import okhttp3.Headers
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class LocalHttpServer(
    private val appContext: Context,
    val resolver: StreamResolver
) {

    private data class ProxyTarget(
        val upstreamUrl: String,
        val headers: Map<String, String>,
        val forcedContentType: String? = null,
        val dedupeKey: String = ""
    )

    private val running = AtomicBoolean(false)
    private val httpClient get() = OkHttpDownloader.instance.client
    private val mediaCache = MediaDiskCache(File(appContext.cacheDir, "yplay_media_cache"))

    private val tokenMap = ConcurrentHashMap<String, ProxyTarget>()
    private val tokenOrder = ConcurrentLinkedQueue<String>()
    private val urlToToken = ConcurrentHashMap<String, String>()

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workers: ExecutorService? = null

    @Volatile
    var port: Int = 0
        private set

    val baseUrl: String
        get() = "http://127.0.0.1:$port"

    fun start(): Int {
        if (running.get() && port > 0) return port
        synchronized(this) {
            if (running.get() && port > 0) return port
            val socket = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            socket.reuseAddress = true
            port = socket.localPort
            serverSocket = socket
            workers = ThreadPoolExecutor(
                2,
                16,
                45L,
                TimeUnit.SECONDS,
                LinkedBlockingQueue(128)
            ) { r ->
                Thread(r, "YPlay-HttpWorker").apply { isDaemon = true }
            }.apply {
                allowCoreThreadTimeOut(true)
            }
            running.set(true)
            Log.i(TAG, "Loopback HTTP server listening on $baseUrl")
            acceptThread = Thread({
                while (running.get()) {
                    try {
                        val client = socket.accept()
                        client.soTimeout = 30_000
                        workers?.execute { handleClient(client) }
                    } catch (e: Throwable) {
                        if (running.get()) {
                            Log.w(TAG, "Accept error", e)
                        }
                    }
                }
            }, "YPlay-HttpAccept").apply {
                isDaemon = true
                start()
            }
            return port
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        workers?.shutdownNow()
        workers = null
    }

    private fun registerProxyToken(
        upstreamUrl: String,
        headers: Map<String, String>,
        forcedContentType: String? = null
    ): String {
        val dedupeKey = "$upstreamUrl|${forcedContentType.orEmpty()}"
        urlToToken[dedupeKey]?.let { existing ->
            if (tokenMap.containsKey(existing)) {
                return existing
            }
        }
        val token = UUID.randomUUID().toString().replace("-", "")
        tokenMap[token] = ProxyTarget(upstreamUrl, headers, forcedContentType, dedupeKey)
        urlToToken[dedupeKey] = token
        tokenOrder.add(token)

        while (tokenMap.size > MAX_PROXY_TOKENS) {
            val oldest = tokenOrder.poll() ?: break
            val removed = tokenMap.remove(oldest)
            if (removed != null && removed.dedupeKey.isNotEmpty()) {
                urlToToken.remove(removed.dedupeKey, oldest)
            }
        }
        return token
    }

    private fun buildStreamProxyUrl(
        upstreamUrl: String,
        headers: Map<String, String>,
        forcedContentType: String? = null
    ): String {
        val token = registerProxyToken(upstreamUrl, headers, forcedContentType)
        return "$baseUrl/api/stream?token=$token"
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            try {
                val input = BufferedInputStream(s.getInputStream(), 16 * 1024)
                val out = s.getOutputStream()

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    sendJsonError(out, 400, "Bad Request")
                    return
                }
                val method = parts[0].uppercase()
                val rawTarget = parts[1]

                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val name = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim()
                        headers[name] = value
                    }
                }

                if (method == "OPTIONS") {
                    writeResponseHeaders(
                        out = out,
                        status = 204,
                        statusText = "No Content",
                        contentType = "text/plain; charset=utf-8",
                        contentLength = 0L
                    )
                    out.flush()
                    return
                }

                val path = rawTarget.substringBefore('?')
                val query = parseQueryParams(rawTarget.substringAfter('?', ""))

                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 262_144) ?: 0
                val bodyBytes = if (contentLength > 0) readExactBytes(input, contentLength) else ByteArray(0)

                when {
                    path == "/api/health" -> handleHealth(out)
                    path == "/api/update/check" && method == "GET" -> handleUpdateCheck(query, out)
                    path == "/api/resolve" && method == "POST" -> handleResolve(bodyBytes, out)
                    path == "/api/update-ytdlp" && method == "POST" -> handleUpdateYtDlp(out)
                    path == "/api/warmup" && method == "POST" -> handleWarmUp(out)
                    path == "/api/cache" && method == "GET" -> handleCacheStats(out)
                    path == "/api/cache/clear" && method == "POST" -> handleCacheClear(bodyBytes, out)
                    path == "/api/cache/config" && method == "POST" -> handleCacheConfig(bodyBytes, out)
                    path == "/api/repo/fetch" && method == "POST" -> handleRepoFetch(bodyBytes, out)
                    path == "/api/playlist" && method == "POST" -> handlePlaylistFetch(bodyBytes, out)
                    path == "/api/preresolve" && method == "POST" -> handlePreResolve(bodyBytes, out)
                    path == "/api/stream" -> handleStreamProxy(query["token"], headers["range"], method, out)
                    path == "/local" -> handleLocalMedia(query["id"], headers["range"], method, out)
                    path == "/thumb" -> handleThumbnail(query["id"], out)
                    else -> sendJsonError(out, 404, "Not found")
                }
            } catch (_: EOFException) {
                // Client closed connection early (normal on video seek/abort)
            } catch (t: Throwable) {
                val msg = t.message.orEmpty()
                if (!msg.contains("Broken pipe", ignoreCase = true) &&
                    !msg.contains("Socket closed", ignoreCase = true) &&
                    !msg.contains("Connection reset", ignoreCase = true)
                ) {
                    Log.w(TAG, "HTTP handler error", t)
                }
            }
        }
    }

    private fun handleHealth(out: OutputStream) {
        val h = resolver.getHealth()
        val versionLabel = when {
            h.ytdlpVersion.isNotBlank() -> h.ytdlpVersion
            h.newpipeReady -> "NewPipe 0.27"
            else -> ""
        }
        val json = JSONObject().apply {
            put("ok", true)
            put("app", "yplay-android")
            put("ytdlp", h.newpipeReady || h.ytdlpReady)
            put("version", versionLabel)
            put("newpipeReady", h.newpipeReady)
            put("ytdlpReady", h.ytdlpReady)
            put("ytdlpVersion", h.ytdlpVersion)
            if (!h.ytdlpError.isNullOrBlank()) {
                put("ytdlpError", h.ytdlpError)
            }
        }.toString()
        sendJson(out, 200, json)
    }

    private fun handleUpdateCheck(query: Map<String, String>, out: OutputStream) {
        val includeBeta = query["beta"] != "0"
        val outcome = ReleaseUpdateChecker.checkLatest(includeBeta = includeBeta)
        sendJson(out, if (outcome.ok) 200 else 502, outcome.toJson().toString())
    }

    private fun handleUpdateYtDlp(out: OutputStream) {
        try {
            val (status, version) = resolver.updateYtDlp()
            mediaCache.clear()
            val json = JSONObject().apply {
                put("ok", true)
                put("status", status)
                put("version", version)
            }.toString()
            sendJson(out, 200, json)
        } catch (t: Throwable) {
            sendJsonError(out, 500, t.message ?: "Failed to update yt-dlp")
        }
    }

    fun getCacheStatsJson(): String {
        val streamStats = resolver.getStreamCacheStats()
        val mediaStats = mediaCache.getStats()
        val exoStats = NativeMediaCache.getStats(appContext)
        val exoBytes = exoStats.optLong("bytes", 0L)
        val (httpBytes, httpMaxBytes) = OkHttpDownloader.instance.getHttpCacheStats()
        val (thumbCount, thumbBytes) = DeviceMediaScanner.getThumbCacheStats()
        val totalBytes = streamStats.diskBytes + mediaStats.totalBytes + exoBytes + httpBytes + thumbBytes
        return JSONObject().apply {
            put("ok", true)
            put("totalBytes", totalBytes)
            put("proxyTokens", tokenMap.size)
            put("streamEntries", streamStats.entryCount)
            put("streamMemEntries", resolver.getMemoryCacheCount())
            put("streamBytes", streamStats.diskBytes)
            put("streamTtlMin", (streamStats.ttlMs / 60_000L).coerceAtLeast(1L))
            put("mediaEntries", mediaStats.entryCount)
            put("mediaBytes", mediaStats.totalBytes)
            put("exoBytes", exoBytes)
            put("exoEntries", exoStats.optInt("entries", 0))
            put("exoMaxMb", (exoStats.optLong("maxBytes", 200L * 1024L * 1024L) / (1024L * 1024L)).coerceAtLeast(32L))
            put("mediaLimitMb", (mediaStats.maxTotalBytes / (1024L * 1024L)).coerceAtLeast(16L))
            put("httpBytes", httpBytes)
            put("httpLimitMb", (httpMaxBytes / (1024L * 1024L)).coerceAtLeast(1L))
            put("thumbCount", thumbCount)
            put("thumbBytes", thumbBytes)
        }.toString()
    }

    fun clearCaches(scope: String = "all"): String {
        val norm = scope.trim().lowercase()
        if (norm == "all" || norm == "streams") {
            resolver.clearStreamCaches()
            tokenMap.clear()
            tokenOrder.clear()
            urlToToken.clear()
        }
        if (norm == "all" || norm == "media") {
            mediaCache.clear()
            NativeMediaCache.clear(appContext)
        }
        if (norm == "all" || norm == "http") {
            OkHttpDownloader.instance.clearHttpCache()
        }
        if (norm == "all" || norm == "thumbs") {
            DeviceMediaScanner.clearThumbCache()
        }
        return getCacheStatsJson()
    }

    fun updateCacheSettings(mediaLimitMb: Int, streamTtlMin: Int): String {
        val bytes = mediaLimitMb.coerceIn(16, 1024).toLong() * 1024L * 1024L
        val ttlMs = streamTtlMin.coerceIn(1, 240).toLong() * 60_000L
        mediaCache.updateLimits(bytes, ttlMs)
        resolver.updateStreamCacheConfig(ttlMs, 64)
        return getCacheStatsJson()
    }

    private fun handleWarmUp(out: OutputStream) {
        val ok = resolver.warmUpYtDlpEngine()
        val json = JSONObject().put("ok", ok).put("version", resolver.getHealth().ytdlpVersion).toString()
        sendJson(out, 200, json)
    }

    private fun handleCacheStats(out: OutputStream) {
        sendJson(out, 200, getCacheStatsJson())
    }

    private fun handleCacheClear(bodyBytes: ByteArray, out: OutputStream) {
        val scope = runCatching {
            JSONObject(String(bodyBytes, StandardCharsets.UTF_8)).optString("scope", "all")
        }.getOrDefault("all")
        sendJson(out, 200, clearCaches(scope))
    }

    private fun handleCacheConfig(bodyBytes: ByteArray, out: OutputStream) {
        val req = runCatching { JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) }.getOrNull()
        val mediaMb = req?.optInt("mediaLimitMb", 128) ?: 128
        val ttlMin = req?.optInt("streamTtlMin", 20) ?: 20
        sendJson(out, 200, updateCacheSettings(mediaMb, ttlMin))
    }

    private fun handleRepoFetch(bodyBytes: ByteArray, out: OutputStream) {
        val targetUrl = runCatching {
            JSONObject(String(bodyBytes, StandardCharsets.UTF_8)).optString("url").trim()
        }.getOrDefault("")
        if (!com.yplay.player.extractor.StreamPicker.isHttpUrl(targetUrl)) {
            sendJsonError(out, 400, "Valid http(s) repo URL is required.")
            return
        }
        val fetched = OkHttpDownloader.instance.fetchTextFollowingRedirects(targetUrl, maxBytes = 4 * 1024 * 1024)
        if (fetched == null) {
            sendJsonError(out, 502, "Unable to reach repo URL.")
            return
        }
        val (finalUrl, bodyText) = fetched
        val json = JSONObject().apply {
            put("ok", true)
            put("finalUrl", finalUrl)
            put("body", bodyText)
        }.toString()
        sendJson(out, 200, json)
    }

    private fun handlePlaylistFetch(bodyBytes: ByteArray, out: OutputStream) {
        val req = runCatching { JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) }.getOrNull()
        val url = req?.optSafeString("url").orEmpty()
        if (!com.yplay.player.extractor.StreamPicker.isYouTubeUrl(url)) {
            sendJsonError(out, 400, "Valid YouTube playlist URL is required.")
            return
        }
        val nextUrl = req?.optSafeString("nextPageUrl")?.takeIf { it.isNotBlank() }
        val nextId = req?.optSafeString("nextPageId")?.takeIf { it.isNotBlank() }
        val limit = req?.optInt("limit", 25) ?: 25
        try {
            val page = YouTubePlaylistImporter.fetchPage(url, nextUrl, nextId, limit)
            val itemsJson = JSONArray()
            for (item in page.items) {
                itemsJson.put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("uploader", item.uploader)
                        put("url", item.url)
                        put("durationSec", item.durationSec)
                        put("thumb", item.thumbnailUrl)
                        put("isLive", item.isLive)
                    }
                )
            }
            val payload = JSONObject().apply {
                put("ok", true)
                put("playlistTitle", page.playlistTitle)
                put("playlistUrl", page.playlistUrl)
                put("totalCount", page.totalCount)
                put("items", itemsJson)
                if (!page.nextPageUrl.isNullOrBlank()) put("nextPageUrl", page.nextPageUrl)
                if (!page.nextPageId.isNullOrBlank()) put("nextPageId", page.nextPageId)
            }.toString()
            sendJson(out, 200, payload)
        } catch (t: Throwable) {
            sendJsonError(out, 502, t.message ?: "Unable to import playlist.")
        }
    }

    private fun handlePreResolve(bodyBytes: ByteArray, out: OutputStream) {
        val req = runCatching { JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) }.getOrNull()
        val arr = req?.optJSONArray("urls")
        val urls = ArrayList<String>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val u = arr.optString(i).trim()
                if (u.isNotBlank()) urls += u
            }
        }
        val srvMode = req?.optString("serverMode", "native")?.trim().orEmpty()
        val srvUrl = req?.optString("serverUrl", "")?.trim().orEmpty()
        val queued = resolver.preResolveQueue.enqueueNext(urls, srvMode, srvUrl)
        sendJson(out, 200, JSONObject().put("ok", true).put("queued", queued).toString())
    }

    private fun handleResolve(bodyBytes: ByteArray, out: OutputStream) {
        var url = ""
        var forceRefresh = false
        var preferredClient = "auto"
        var serverMode = "native"
        var serverUrl = ""
        try {
            val reqJson = JSONObject(String(bodyBytes, StandardCharsets.UTF_8))
            url = reqJson.optString("url").trim()
            forceRefresh = reqJson.optBoolean("refresh", false)
            preferredClient = reqJson.optString("client", "auto").trim()
            serverMode = reqJson.optString("serverMode", "native").trim()
            serverUrl = reqJson.optString("serverUrl", "").trim()
        } catch (_: Throwable) {
        }

        if (url.isBlank()) {
            sendJsonError(out, 400, "Missing \"url\" parameter.")
            return
        }

        try {
            val resolved = resolver.resolve(
                rawUrl = url,
                forceRefresh = forceRefresh,
                preferredClient = preferredClient,
                serverMode = serverMode,
                serverUrl = serverUrl
            )
            val qualitiesJson = JSONArray()
            val formatsJson = JSONArray()
            val audioTracksJson = JSONArray()
            var primaryMediaUrl: String? = null
            var primaryAudioUrl: String? = null
            var primaryIsHls = false

            resolved.qualities.forEachIndexed { index, q ->
                val isHls = q.type == "hls"
                val videoMime = if (isHls) "application/vnd.apple.mpegurl" else mimeTypeForExtension(q.ext, isAudio = false)
                val proxyUrl = buildStreamProxyUrl(q.url, q.headers, videoMime)
                val audioProxyUrl = q.audioUrl?.let { buildStreamProxyUrl(it, q.headers, mimeTypeForAudioUrl(it)) }
                if (index == resolved.defaultQualityIndex || primaryMediaUrl == null) {
                    primaryMediaUrl = proxyUrl
                    primaryAudioUrl = audioProxyUrl
                    primaryIsHls = isHls
                }
                qualitiesJson.put(
                    JSONObject().apply {
                        put("id", q.id)
                        put("label", q.label)
                        put("height", q.height)
                        put("type", q.type)
                        put("ext", q.ext)
                        put("proxyUrl", proxyUrl)
                        if (audioProxyUrl != null) {
                            put("audioProxyUrl", audioProxyUrl)
                        }
                        put("hasAudio", q.hasAudio)
                    }
                )
                formatsJson.put(
                    JSONObject().apply {
                        put("id", q.id)
                        put("label", q.label)
                        put("height", q.height)
                        put("ext", q.ext)
                        put("isHls", isHls)
                        put("streamUrl", proxyUrl)
                        if (audioProxyUrl != null) {
                            put("audioUrl", audioProxyUrl)
                        }
                    }
                )
            }

            var bestAudioProxyUrl: String? = null
            var bestAudioExt: String? = null
            for (aud in resolved.audioTracks) {
                val aMime = mimeTypeForExtension(aud.ext, isAudio = true)
                val aProxy = buildStreamProxyUrl(aud.url, aud.headers, aMime)
                if (bestAudioProxyUrl == null) {
                    bestAudioProxyUrl = aProxy
                    bestAudioExt = aud.ext
                }
                audioTracksJson.put(
                    JSONObject().apply {
                        put("id", aud.id)
                        put("label", aud.label)
                        put("ext", aud.ext)
                        put("bitrateKbps", aud.bitrateKbps)
                        put("codec", aud.codec)
                        put("trackName", aud.trackName)
                        put("locale", aud.locale)
                        put("proxyUrl", aProxy)
                    }
                )
            }

            val audioOnlySource = primaryMediaUrl.isNullOrBlank() && !bestAudioProxyUrl.isNullOrBlank()
            if (primaryMediaUrl.isNullOrBlank()) {
                primaryMediaUrl = bestAudioProxyUrl
            }
            if (primaryMediaUrl.isNullOrBlank()) {
                sendJsonError(out, 502, "No playable stream URL found.")
                return
            }

            val payload = JSONObject().apply {
                put("ok", true)
                put("title", resolved.title)
                put("uploader", resolved.uploader)
                put("duration", resolved.duration)
                put("durationSec", resolved.duration)
                put("thumbnail", resolved.thumbnail)
                if (resolved.thumbnail.isNotBlank()) {
                    put("thumb", resolved.thumbnail)
                }
                put("extractor", resolved.extractor)
                put("mediaUrl", primaryMediaUrl)
                if (primaryAudioUrl != null) {
                    put("audioUrl", primaryAudioUrl)
                }
                if (bestAudioProxyUrl != null) {
                    put("bestAudioUrl", bestAudioProxyUrl)
                    put("bestAudioExt", bestAudioExt ?: "m4a")
                }
                put("audioOnlySource", audioOnlySource)
                put("isLive", resolved.isLive)
                put("isHls", primaryIsHls)
                put("cachedHit", resolved.cachedHit)
                put("resolveLatencyMs", resolved.resolveLatencyMs)
                put("formats", formatsJson)
                put("qualities", qualitiesJson)
                put("audioTracks", audioTracksJson)
                put("defaultQualityIndex", resolved.defaultQualityIndex)
                val attemptsJson = JSONArray()
                for (att in resolved.attempts) {
                    attemptsJson.put(
                        JSONObject().apply {
                            put("plugin", att.plugin)
                            put("ok", att.ok)
                            put("elapsedMs", att.elapsedMs)
                            put("candidates", att.candidateCount)
                            if (att.reason.isNotBlank()) put("reason", att.reason)
                        }
                    )
                }
                put("attempts", attemptsJson)
                val candJson = JSONArray()
                for (cand in resolved.toMediaCandidates()) {
                    candJson.put(
                        JSONObject().apply {
                            put("url", cand.url)
                            put("kind", cand.kind.name)
                            if (!cand.mime.isNullOrBlank()) put("mime", cand.mime)
                            put("score", cand.score)
                            if (cand.qualityLabel.isNotBlank()) put("label", cand.qualityLabel)
                            put("height", cand.height)
                            if (!cand.audioUrl.isNullOrBlank()) put("audioUrl", cand.audioUrl)
                            val hObj = JSONObject()
                            cand.headers.forEach { (hk, hv) -> hObj.put(hk, hv) }
                            put("headers", hObj)
                        }
                    )
                }
                put("directCandidates", candJson)
                resolved.subtitle?.let { sub ->
                    val forcedCt = if (sub.ext == "vtt") "text/vtt; charset=utf-8" else "text/plain; charset=utf-8"
                    put("subtitleUrl", buildStreamProxyUrl(sub.url, sub.headers, forcedCt))
                    put("subtitleLang", sub.lang)
                }
            }
            sendJson(out, 200, payload.toString())
        } catch (t: Throwable) {
            sendJsonError(out, 502, t.message ?: "Stream resolution failed.")
        }
    }

    private fun handleStreamProxy(
        token: String?,
        rangeHeader: String?,
        method: String,
        out: OutputStream
    ) {
        val target = token?.let { tokenMap[it] }
        if (target == null) {
            sendJsonError(out, 404, "Stream token expired or missing.")
            return
        }

        val cacheKey = mediaCache.keyFor(target.upstreamUrl, target.forcedContentType)
        mediaCache.findComplete(cacheKey)?.let { cached ->
            serveFileWithRanges(
                openStream = { FileInputStream(cached.dataFile) },
                seekAndOpenStream = { startPos ->
                    FileInputStream(cached.dataFile).also { it.channel.position(startPos) }
                },
                totalSize = cached.totalLength,
                mimeType = cached.contentType,
                rangeHeader = rangeHeader,
                method = method,
                out = out
            )
            return
        }

        val reqHeaders = Headers.Builder()
        for ((k, v) in target.headers) {
            reqHeaders.add(k, v)
        }
        if (!rangeHeader.isNullOrBlank()) {
            reqHeaders.add("Range", rangeHeader)
        }

        val upstreamReq = Request.Builder()
            .url(target.upstreamUrl)
            .method(if (method == "HEAD") "HEAD" else "GET", null)
            .headers(reqHeaders.build())
            .build()

        httpClient.newCall(upstreamReq).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
                sendJsonError(out, resp.code.coerceIn(400, 599), "Upstream HTTP ${resp.code}")
                return
            }

            val body = resp.body
            val rawUpstreamCt = resp.header("Content-Type")?.takeIf {
                !it.equals("application/octet-stream", ignoreCase = true)
            }
            val upstreamCt = target.forcedContentType ?: rawUpstreamCt
            val finalUrl = resp.request.url.toString()

            val isHlsQuick = HlsManifestRewriter.looksLikeManifest(upstreamCt, finalUrl, "")
            if (isHlsQuick && body != null && method != "HEAD") {
                val manifestBytes = body.bytes()
                val text = String(manifestBytes, StandardCharsets.UTF_8)
                val rewritten = HlsManifestRewriter.rewrite(text, finalUrl) { childUrl ->
                    buildStreamProxyUrl(childUrl, target.headers)
                }.toByteArray(StandardCharsets.UTF_8)

                writeResponseHeaders(
                    out = out,
                    status = 200,
                    statusText = "OK",
                    contentType = "application/vnd.apple.mpegurl; charset=utf-8",
                    contentLength = rewritten.size.toLong()
                )
                out.write(rewritten)
                out.flush()
                return
            }

            // Detect #EXTM3U even if server sent text/plain or octet-stream
            if (body != null && method != "HEAD") {
                val sourceStream = BufferedInputStream(body.byteStream(), 32 * 1024)
                sourceStream.mark(64)
                val sniff = ByteArray(16)
                val sniffLen = sourceStream.read(sniff)
                sourceStream.reset()
                val prefix = if (sniffLen > 0) String(sniff, 0, sniffLen, StandardCharsets.UTF_8) else ""

                if (HlsManifestRewriter.looksLikeManifest(upstreamCt, finalUrl, prefix)) {
                    val rest = readAllLimited(sourceStream, 8 * 1024 * 1024)
                    val text = String(rest, StandardCharsets.UTF_8)
                    val rewritten = HlsManifestRewriter.rewrite(text, finalUrl) { childUrl ->
                        buildStreamProxyUrl(childUrl, target.headers)
                    }.toByteArray(StandardCharsets.UTF_8)

                    writeResponseHeaders(
                        out = out,
                        status = 200,
                        statusText = "OK",
                        contentType = "application/vnd.apple.mpegurl; charset=utf-8",
                        contentLength = rewritten.size.toLong()
                    )
                    out.write(rewritten)
                    out.flush()
                    return
                }

                val contentType = upstreamCt ?: inferContentTypeFromUrl(finalUrl)
                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
                val contentRange = resp.header("Content-Range")
                val acceptRanges = resp.header("Accept-Ranges") ?: "bytes"

                val fullTotalExpected = parseFullCacheableLength(
                    statusCode = resp.code,
                    contentLength = contentLength,
                    contentRange = contentRange,
                    maxEntryBytes = mediaCache.maxEntryBytes
                )
                val cacheWriter = if (fullTotalExpected != null && !contentType.contains("mpegurl", ignoreCase = true)) {
                    mediaCache.beginWrite(cacheKey, contentType)
                } else {
                    null
                }

                try {
                    writeResponseHeaders(
                        out = out,
                        status = resp.code,
                        statusText = resp.message.ifBlank { if (resp.code == 206) "Partial Content" else "OK" },
                        contentType = contentType,
                        contentLength = contentLength,
                        contentRange = contentRange,
                        acceptRanges = acceptRanges
                    )

                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = sourceStream.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        cacheWriter?.writeChunk(buffer, 0, read)
                        copied += read
                    }
                    out.flush()
                    if (fullTotalExpected != null) {
                        if (fullTotalExpected <= 0L || copied == fullTotalExpected) {
                            cacheWriter?.commit(if (fullTotalExpected > 0L) fullTotalExpected else copied)
                        } else {
                            cacheWriter?.abort()
                        }
                    }
                } catch (t: Throwable) {
                    cacheWriter?.abort()
                    throw t
                }
            } else {
                writeResponseHeaders(
                    out = out,
                    status = resp.code,
                    statusText = resp.message.ifBlank { "OK" },
                    contentType = upstreamCt ?: inferContentTypeFromUrl(finalUrl),
                    contentLength = resp.header("Content-Length")?.toLongOrNull() ?: 0L,
                    contentRange = resp.header("Content-Range"),
                    acceptRanges = resp.header("Accept-Ranges") ?: "bytes"
                )
                out.flush()
            }
        }
    }

    private fun handleLocalMedia(
        idParam: String?,
        rangeHeader: String?,
        method: String,
        out: OutputStream
    ) {
        val entry = idParam?.let { DeviceMediaScanner.findByLocalId(it) }
        if (entry == null) {
            sendJsonError(out, 404, "Video not found.")
            return
        }

        val pfd = runCatching {
            appContext.contentResolver.openFileDescriptor(entry.uri, "r")
        }.getOrNull()

        if (pfd == null) {
            sendJsonError(out, 404, "Unable to open media file descriptor.")
            return
        }

        val mimeType = appContext.contentResolver.getType(entry.uri)
            ?.takeIf { it.contains("/") }
            ?: "video/mp4"

        pfd.use { descriptor ->
            val statSize = descriptor.statSize
            val totalSize = if (statSize > 0L) statSize else entry.sizeBytes.coerceAtLeast(0L)
            if (totalSize <= 0L) {
                // Unknown size fallback: stream full file
                FileInputStream(descriptor.fileDescriptor).use { fis ->
                    writeResponseHeaders(
                        out = out,
                        status = 200,
                        statusText = "OK",
                        contentType = mimeType,
                        contentLength = -1L,
                        acceptRanges = "none"
                    )
                    if (method != "HEAD") {
                        copyStreamRange(fis, out, Long.MAX_VALUE)
                    }
                    out.flush()
                }
                return
            }

            when (val range = HttpRangeParser.parse(rangeHeader, totalSize)) {
                RangeParseResult.Unsatisfiable -> {
                    writeResponseHeaders(
                        out = out,
                        status = 416,
                        statusText = "Range Not Satisfiable",
                        contentType = "text/plain; charset=utf-8",
                        contentLength = 0L,
                        contentRange = "bytes */$totalSize",
                        acceptRanges = "bytes"
                    )
                    out.flush()
                }

                RangeParseResult.NoRange -> {
                    writeResponseHeaders(
                        out = out,
                        status = 200,
                        statusText = "OK",
                        contentType = mimeType,
                        contentLength = totalSize,
                        acceptRanges = "bytes"
                    )
                    if (method != "HEAD") {
                        FileInputStream(descriptor.fileDescriptor).use { fis ->
                            copyStreamRange(fis, out, totalSize)
                        }
                    }
                    out.flush()
                }

                is RangeParseResult.Valid -> {
                    writeResponseHeaders(
                        out = out,
                        status = 206,
                        statusText = "Partial Content",
                        contentType = mimeType,
                        contentLength = range.length,
                        contentRange = "bytes ${range.start}-${range.end}/$totalSize",
                        acceptRanges = "bytes"
                    )
                    if (method != "HEAD") {
                        FileInputStream(descriptor.fileDescriptor).use { fis ->
                            fis.channel.position(range.start)
                            copyStreamRange(fis, out, range.length)
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    private fun handleThumbnail(idParam: String?, out: OutputStream) {
        val bytes = idParam?.let { DeviceMediaScanner.loadThumbnailJpeg(appContext, it) }
        if (bytes == null || bytes.isEmpty()) {
            sendJsonError(out, 404, "No thumbnail")
            return
        }
        writeResponseHeaders(
            out = out,
            status = 200,
            statusText = "OK",
            contentType = "image/jpeg",
            contentLength = bytes.size.toLong(),
            cacheControl = "public, max-age=3600"
        )
        out.write(bytes)
        out.flush()
    }

    private fun copyStreamRange(input: InputStream, out: OutputStream, bytesToCopy: Long) {
        val buffer = ByteArray(64 * 1024)
        var remaining = bytesToCopy
        while (remaining > 0L) {
            val chunk = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, chunk)
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun sendJson(out: OutputStream, status: Int, json: String) {
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        writeResponseHeaders(
            out = out,
            status = status,
            statusText = if (status in 200..299) "OK" else "Error",
            contentType = "application/json; charset=utf-8",
            contentLength = bytes.size.toLong()
        )
        out.write(bytes)
        out.flush()
    }

    private fun sendJsonError(out: OutputStream, status: Int, message: String) {
        val json = JSONObject().apply {
            put("ok", false)
            put("error", message)
        }.toString()
        sendJson(out, status, json)
    }

    private fun writeResponseHeaders(
        out: OutputStream,
        status: Int,
        statusText: String,
        contentType: String,
        contentLength: Long,
        contentRange: String? = null,
        acceptRanges: String? = null,
        cacheControl: String = "no-store"
    ) {
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 ").append(status).append(' ').append(statusText).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        if (contentLength >= 0L) {
            sb.append("Content-Length: ").append(contentLength).append("\r\n")
        }
        if (!contentRange.isNullOrBlank()) {
            sb.append("Content-Range: ").append(contentRange).append("\r\n")
        }
        if (!acceptRanges.isNullOrBlank()) {
            sb.append("Accept-Ranges: ").append(acceptRanges).append("\r\n")
        }
        sb.append("Cache-Control: ").append(cacheControl).append("\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n")
        sb.append("Access-Control-Allow-Headers: Content-Type, Range\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
    }

    private fun readAsciiLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream(128)
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                buf.write(b)
            }
            b = input.read()
        }
        return buf.toString(StandardCharsets.US_ASCII.name())
    }

    private fun readExactBytes(input: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(out, offset, count - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == count) out else out.copyOf(offset)
    }

    private fun readAllLimited(input: InputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream(8192)
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            baos.write(buffer, 0, read)
            total += read
        }
        return baos.toByteArray()
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, "UTF-8") }.getOrDefault(key)
            val decodedVal = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            result[decodedKey] = decodedVal
        }
        return result
    }

    private inline fun serveFileWithRanges(
        openStream: () -> FileInputStream,
        seekAndOpenStream: (Long) -> FileInputStream,
        totalSize: Long,
        mimeType: String,
        rangeHeader: String?,
        method: String,
        out: OutputStream
    ) {
        when (val range = HttpRangeParser.parse(rangeHeader, totalSize)) {
            RangeParseResult.Unsatisfiable -> {
                writeResponseHeaders(
                    out = out,
                    status = 416,
                    statusText = "Range Not Satisfiable",
                    contentType = "text/plain; charset=utf-8",
                    contentLength = 0L,
                    contentRange = "bytes */$totalSize",
                    acceptRanges = "bytes"
                )
                out.flush()
            }

            RangeParseResult.NoRange -> {
                writeResponseHeaders(
                    out = out,
                    status = 200,
                    statusText = "OK",
                    contentType = mimeType,
                    contentLength = totalSize,
                    acceptRanges = "bytes"
                )
                if (method != "HEAD") {
                    openStream().use { fis ->
                        copyStreamRange(fis, out, totalSize)
                    }
                }
                out.flush()
            }

            is RangeParseResult.Valid -> {
                writeResponseHeaders(
                    out = out,
                    status = 206,
                    statusText = "Partial Content",
                    contentType = mimeType,
                    contentLength = range.length,
                    contentRange = "bytes ${range.start}-${range.end}/$totalSize",
                    acceptRanges = "bytes"
                )
                if (method != "HEAD") {
                    seekAndOpenStream(range.start).use { fis ->
                        copyStreamRange(fis, out, range.length)
                    }
                }
                out.flush()
            }
        }
    }

    private fun parseFullCacheableLength(
        statusCode: Int,
        contentLength: Long,
        contentRange: String?,
        maxEntryBytes: Long
    ): Long? {
        if (statusCode == 200) {
            return if (contentLength <= 0L || contentLength <= maxEntryBytes) contentLength else null
        }
        if (statusCode == 206 && !contentRange.isNullOrBlank()) {
            val match = Regex("""^bytes\s+0-(\d+)/(\d+)$""", RegexOption.IGNORE_CASE)
                .matchEntire(contentRange.trim())
                ?: return null
            val end = match.groupValues[1].toLongOrNull() ?: return null
            val total = match.groupValues[2].toLongOrNull() ?: return null
            if (total in 1L..maxEntryBytes && end + 1L == total) {
                return total
            }
        }
        return null
    }

    private fun mimeTypeForExtension(ext: String, isAudio: Boolean): String {
        return when (ext.lowercase().trim()) {
            "m4a", "aac", "mp4a" -> "audio/mp4"
            "webm" -> if (isAudio) "audio/webm" else "video/webm"
            "opus", "ogg" -> "audio/ogg"
            "mp3" -> "audio/mpeg"
            "mp4", "m4v" -> if (isAudio) "audio/mp4" else "video/mp4"
            "mkv" -> "video/x-matroska"
            "m3u8" -> "application/vnd.apple.mpegurl"
            else -> if (isAudio) "audio/mp4" else "video/mp4"
        }
    }

    private fun mimeTypeForAudioUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains("mime=audio%2fwebm") || lower.contains("mime=audio/webm") || lower.substringBefore('?').endsWith(".webm") -> "audio/webm"
            lower.contains("mime=audio%2fmp4") || lower.contains("mime=audio/mp4") || lower.substringBefore('?').endsWith(".m4a") -> "audio/mp4"
            lower.substringBefore('?').endsWith(".opus") || lower.substringBefore('?').endsWith(".ogg") -> "audio/ogg"
            lower.substringBefore('?').endsWith(".mp3") -> "audio/mpeg"
            else -> "audio/mp4"
        }
    }

    private fun inferContentTypeFromUrl(url: String): String {
        val clean = url.substringBefore('?').lowercase()
        return when {
            clean.endsWith(".mp4") || clean.endsWith(".m4v") -> "video/mp4"
            clean.endsWith(".m4a") -> "audio/mp4"
            clean.endsWith(".webm") -> "video/webm"
            clean.endsWith(".mkv") -> "video/x-matroska"
            clean.endsWith(".ts") -> "video/mp2t"
            clean.endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            clean.endsWith(".vtt") -> "text/vtt; charset=utf-8"
            clean.endsWith(".srt") -> "text/plain; charset=utf-8"
            else -> "application/octet-stream"
        }
    }

    companion object {
        private const val TAG = "YPlayLocalHttpServer"
        private const val MAX_PROXY_TOKENS = 4096
    }
}
