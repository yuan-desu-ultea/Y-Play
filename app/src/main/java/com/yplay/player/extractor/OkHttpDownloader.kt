package com.yplay.player.extractor

import okhttp3.Cache
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class OkHttpDownloader private constructor() : Downloader() {

    @Volatile
    private var cacheInitialized = false

    @Volatile
    var client: OkHttpClient = buildClient(null)
        private set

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
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
        if (diskCache != null) {
            builder.cache(diskCache)
        }
        return builder.build()
    }

    fun getHttpCacheStats(): Pair<Long, Long> {
        val disk = client.cache ?: return 0L to HTTP_CACHE_MAX_BYTES
        val cur = runCatching { disk.size() }.getOrDefault(0L)
        return cur to disk.maxSize()
    }

    fun clearHttpCache() {
        runCatching { client.cache?.evictAll() }
    }

    fun fetchTextFollowingRedirects(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 2 * 1024 * 1024
    ): Pair<String, String>? {
        val reqBuilder = okhttp3.Request.Builder().url(url).get()
        var hasUa = false
        for ((k, v) in headers) {
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            reqBuilder.header(k, v)
        }
        if (!hasUa) {
            reqBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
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
        }.getOrNull()
    }

    fun resolveFinalUrl(url: String, headers: Map<String, String> = emptyMap()): String {
        val reqBuilder = okhttp3.Request.Builder().url(url).get()
        var hasUa = false
        for ((k, v) in headers) {
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            reqBuilder.header(k, v)
        }
        if (!hasUa) {
            reqBuilder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        return runCatching {
            client.newCall(reqBuilder.build()).execute().use { resp ->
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
        var contentTypeValue: String? = null

        for ((headerName, values) in requestHeaders) {
            if (headerName.equals("User-Agent", ignoreCase = true)) {
                hasUserAgent = true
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

        val instance: OkHttpDownloader by lazy { OkHttpDownloader() }
    }
}
