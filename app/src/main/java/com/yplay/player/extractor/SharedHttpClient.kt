package com.yplay.player.extractor

import com.yplay.player.extract.ExtractFailureReason
import com.yplay.player.extract.ExtractGateException
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Single process-wide pooled HTTP/2 client used across extractors, NewPipe, Media3 streams,
 * subtitle fetching, custom downloads, and native release updates.
 */
class SharedHttpClient private constructor() : Downloader() {

    @Volatile
    private var cacheInitialized = false

    private val warmedHosts = ConcurrentHashMap<String, Long>()

    val dnsResolver: YPlayDnsResolver = YPlayDnsResolver()

    @Volatile
    var client: OkHttpClient = buildClient(null)
        private set

    @Volatile
    var cookieHeaderProvider: ((String) -> String?)? = null

    fun setDnsConfig(modeId: String, customHost: String = "") {
        val changed = dnsResolver.setConfig(modeId, customHost)
        if (changed) {
            runCatching { client.connectionPool.evictAll() }
            warmedHosts.clear()
        }
    }

    fun setDnsMode(modeId: String) {
        setDnsConfig(modeId, dnsResolver.activeCustomHost())
    }

    fun initCache(cacheRootDir: File) {
        if (cacheInitialized) return
        synchronized(this) {
            if (cacheInitialized) return
            val httpCacheDir = File(cacheRootDir, "yplay_http_cache")
            if (!httpCacheDir.exists()) {
                httpCacheDir.mkdirs()
            }
            val diskCache = Cache(httpCacheDir, HTTP_CACHE_MAX_BYTES)
            client = buildClient(diskCache)
            cacheInitialized = true
        }
    }

    private fun buildClient(diskCache: Cache?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .dns(dnsResolver)
            .connectionPool(ConnectionPool(8, 3, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
        if (diskCache != null) {
            builder.cache(diskCache)
        }
        return builder.build()
    }

    /** Warms TCP/TLS/HTTP2 connection to the media CDN host before playback starts. */
    fun preconnectHost(url: String) {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return
        val scheme = uri.scheme?.lowercase() ?: return
        val host = uri.host?.lowercase() ?: return
        if (scheme != "http" && scheme != "https") return
        val now = System.currentTimeMillis()
        val prev = warmedHosts[host] ?: 0L
        if (now - prev < 30_000L) return
        warmedHosts[host] = now
        val portPart = if (uri.port > 0) ":${uri.port}" else ""
        val originUrl = "$scheme://$host$portPart/"
        val req = okhttp3.Request.Builder()
            .url(originUrl)
            .head()
            .header("User-Agent", DEFAULT_USER_AGENT)
            .build()
        client.newCall(req).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {}
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                response.close()
            }
        })
    }

    fun getHttpCacheStats(): Pair<Long, Long> {
        val disk = client.cache ?: return 0L to HTTP_CACHE_MAX_BYTES
        val cur = runCatching { disk.size() }.getOrDefault(0L)
        return cur to disk.maxSize()
    }

    fun clearHttpCache() {
        runCatching { client.cache?.evictAll() }
    }

    fun mergeSiteCookies(url: String, headers: Map<String, String>): Map<String, String> {
        if (headers.keys.any { it.equals("Cookie", ignoreCase = true) }) return headers
        val cookie = cookieHeaderProvider?.invoke(url)?.trim()?.takeIf { it.isNotEmpty() } ?: return headers
        return HashMap<String, String>(headers.size + 1).apply {
            putAll(headers)
            put("Cookie", cookie)
        }
    }

    fun fetchTextFollowingRedirects(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 2 * 1024 * 1024,
        allowErrorBody: Boolean = false,
        throwOnGateStatus: Boolean = false
    ): Pair<String, String>? {
        val merged = mergeSiteCookies(url, headers)
        val reqBuilder = okhttp3.Request.Builder().url(url).get()
        var hasUa = false
        for ((k, v) in merged) {
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            reqBuilder.header(k, v)
        }
        if (!hasUa) {
            reqBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        return try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (throwOnGateStatus) {
                    when (resp.code) {
                        401 -> throw ExtractGateException(ExtractFailureReason.NEEDS_SIGN_IN, 401, "HTTP 401 login required")
                        429 -> throw ExtractGateException(ExtractFailureReason.RATE_LIMITED, 429, "HTTP 429 rate limited")
                        403 -> throw ExtractGateException(ExtractFailureReason.SITE_BLOCKED, 403, "HTTP 403 blocked")
                    }
                }
                if (!resp.isSuccessful && !allowErrorBody) return@use null
                val finalUrl = resp.request.url.toString()
                val body = resp.body ?: return@use finalUrl to ""
                val bytes = body.source().let { src ->
                    src.request(maxBytes.toLong())
                    val buf = src.buffer
                    val count = minOf(buf.size, maxBytes.toLong()).toInt()
                    buf.clone().readByteArray(count.toLong())
                }
                finalUrl to String(bytes, Charsets.UTF_8)
            }
        } catch (g: ExtractGateException) {
            throw g
        } catch (_: Throwable) {
            null
        }
    }

    fun resolveFinalUrl(url: String, headers: Map<String, String> = emptyMap()): String {
        val merged = mergeSiteCookies(url, headers)
        fun buildReq(head: Boolean): okhttp3.Request {
            val reqBuilder = okhttp3.Request.Builder().url(url)
            if (head) reqBuilder.head() else reqBuilder.get()
            var hasUa = false
            for ((k, v) in merged) {
                if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                reqBuilder.header(k, v)
            }
            if (!hasUa) reqBuilder.header("User-Agent", DEFAULT_USER_AGENT)
            return reqBuilder.build()
        }
        val headResult = runCatching {
            client.newCall(buildReq(head = true)).execute().use { resp ->
                if (resp.code in setOf(400, 403, 405, 501)) null else resp.request.url.toString()
            }
        }.getOrNull()
        if (!headResult.isNullOrBlank()) return headResult

        return runCatching {
            client.newCall(buildReq(head = false)).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(url)
    }

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val requestHeaders = request.headers()
        val dataToSend = request.dataToSend()

        val headersBuilder = Headers.Builder()
        var hasUserAgent = false
        var hasCookie = false
        var contentTypeValue: String? = null

        for ((headerName, values) in requestHeaders) {
            if (headerName.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
            }
            if (headerName.equals("Cookie", ignoreCase = true)) {
                hasCookie = true
            }
            if (headerName.equals("Content-Type", ignoreCase = true)) {
                contentTypeValue = values.firstOrNull()
            }
            for (value in values) {
                headersBuilder.add(headerName, value)
            }
        }
        if (!hasUserAgent) {
            headersBuilder.add("User-Agent", DEFAULT_USER_AGENT)
        }
        if (!hasCookie) {
            cookieHeaderProvider?.invoke(url)?.trim()?.takeIf { it.isNotEmpty() }?.let { cookie ->
                headersBuilder.add("Cookie", cookie)
            }
        }

        val body = when {
            dataToSend != null -> {
                val mediaType = (contentTypeValue ?: "application/x-www-form-urlencoded").toMediaTypeOrNull()
                dataToSend.toRequestBody(mediaType)
            }
            httpMethod.equals("POST", ignoreCase = true) ||
                httpMethod.equals("PUT", ignoreCase = true) ||
                httpMethod.equals("PATCH", ignoreCase = true) -> {
                ByteArray(0).toRequestBody(contentTypeValue?.toMediaTypeOrNull())
            }
            else -> null
        }

        val okRequest = okhttp3.Request.Builder()
            .url(url)
            .method(httpMethod, body)
            .headers(headersBuilder.build())
            .build()

        client.newCall(okRequest).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }
            val responseBody = response.body?.string().orEmpty()
            val latestUrl = response.request.url.toString()
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                responseBody,
                latestUrl
            )
        }
    }

    companion object {
        private const val HTTP_CACHE_MAX_BYTES = 64L * 1024L * 1024L
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        val instance: SharedHttpClient by lazy { SharedHttpClient() }
    }
}
