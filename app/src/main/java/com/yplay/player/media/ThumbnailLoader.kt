package com.yplay.player.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Bounded async thumbnail pipeline that decodes local video frames and remote stream artwork
 * into compressed WebP files on disk (`cacheDir/webp_thumbs/`) plus a small memory LruCache.
 */
object WebpThumbnailCache {

    private const val DISK_DIR = "webp_thumbs"
    private const val MAX_MEMORY_ENTRIES = 64
    private const val TARGET_MAX_WIDTH = 384
    private const val TARGET_MAX_HEIGHT = 216

    private val thumbDispatcher = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "YPlay-WebpThumb").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }.asCoroutineDispatcher()

    private val memoryCache = object : LruCache<String, ImageBitmap>(MAX_MEMORY_ENTRIES) {}

    fun getMemoryCached(key: String): ImageBitmap? = memoryCache.get(key)

    fun clear(context: Context) {
        memoryCache.evictAll()
        runCatching {
            File(context.applicationContext.cacheDir, DISK_DIR).listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun loadOrFetch(
        context: Context,
        sourceUrl: String,
        thumbUrl: String,
        isLocal: Boolean
    ): ImageBitmap? {
        val key = buildKey(sourceUrl, thumbUrl, isLocal) ?: return null
        memoryCache.get(key)?.let { return it }

        return withContext(thumbDispatcher) {
            memoryCache.get(key)?.let { return@withContext it }
            val bmp = loadBitmapFromDiskOrSource(context, key, sourceUrl, thumbUrl, isLocal)
                ?: return@withContext null
            val img = bmp.asImageBitmap()
            memoryCache.put(key, img)
            img
        }
    }

    /** Synchronously decodes/fetches a sampled WebP-backed Bitmap for background services. */
    fun loadBlocking(
        context: Context,
        sourceUrl: String,
        thumbUrl: String,
        isLocal: Boolean
    ): Bitmap? {
        val key = buildKey(sourceUrl, thumbUrl, isLocal) ?: return null
        memoryCache.get(key)?.let { cached ->
            return runCatching { cached.asAndroidBitmap() }.getOrNull()
        }
        val bmp = loadBitmapFromDiskOrSource(context, key, sourceUrl, thumbUrl, isLocal) ?: return null
        memoryCache.put(key, bmp.asImageBitmap())
        return bmp
    }

    private fun loadBitmapFromDiskOrSource(
        context: Context,
        key: String,
        sourceUrl: String,
        thumbUrl: String,
        isLocal: Boolean
    ): Bitmap? {
        val appCtx = context.applicationContext
        val diskDir = File(appCtx.cacheDir, DISK_DIR).apply { mkdirs() }
        val webpFile = File(diskDir, "${sha256Short(key)}.webp")

        if (webpFile.isFile && webpFile.length() > 64L) {
            val decoded = decodeSampledFile(webpFile, TARGET_MAX_WIDTH, TARGET_MAX_HEIGHT)
            if (decoded != null) return decoded
            webpFile.delete()
        }

        val rawBmp: Bitmap = when {
            isLocal -> loadLocalFrame(appCtx, sourceUrl)
            StreamPicker.isHttpUrl(thumbUrl) -> fetchRemoteBitmap(thumbUrl)
            else -> null
        } ?: return null

        val scaled = scaleDownIfNeeded(rawBmp, TARGET_MAX_WIDTH, TARGET_MAX_HEIGHT)
        val webpBytes = encodeWebp(scaled, quality = 78)
        if (webpBytes.isNotEmpty()) {
            runCatching {
                val tmp = File(diskDir, "${webpFile.name}.tmp")
                tmp.writeBytes(webpBytes)
                tmp.renameTo(webpFile)
            }
        }
        return scaled
    }

    internal fun buildKey(sourceUrl: String, thumbUrl: String, isLocal: Boolean): String? {
        return when {
            !isLocal && StreamPicker.isHttpUrl(thumbUrl) -> "remote:${thumbUrl.trim()}"
            isLocal && sourceUrl.isNotBlank() -> "local:${sourceUrl.trim()}"
            else -> null
        }
    }

    internal fun encodeWebp(bmp: Bitmap, quality: Int = 78): ByteArray {
        val out = ByteArrayOutputStream()
        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        return if (runCatching { bmp.compress(fmt, quality.coerceIn(40, 95), out) }.getOrDefault(false)) {
            out.toByteArray()
        } else {
            ByteArray(0)
        }
    }

    private fun loadLocalFrame(context: Context, uriString: String): Bitmap? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val osThumb = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(TARGET_MAX_WIDTH, TARGET_MAX_HEIGHT), null)
        }.getOrNull()
        if (osThumb != null) return osThumb

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    TARGET_MAX_WIDTH,
                    TARGET_MAX_HEIGHT
                )
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun fetchRemoteBitmap(url: String): Bitmap? {
        val req = Request.Builder()
            .url(url.trim())
            .get()
            .header("User-Agent", SharedHttpClient.DEFAULT_USER_AGENT)
            .build()
        return runCatching {
            SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) return@use null
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, TARGET_MAX_WIDTH, TARGET_MAX_HEIGHT)
                opts.inJustDecodeBounds = false
                opts.inPreferredConfig = Bitmap.Config.RGB_565
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }.getOrNull()
    }

    private fun decodeSampledFile(file: File, reqW: Int, reqH: Int): Bitmap? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, reqW, reqH)
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxW: Int, maxH: Int): Bitmap {
        if (bmp.width <= maxW && bmp.height <= maxH) return bmp
        val ratio = minOf(maxW.toFloat() / bmp.width.coerceAtLeast(1), maxH.toFloat() / bmp.height.coerceAtLeast(1))
        val targetW = (bmp.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bmp.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, targetW, targetH, true).also {
            if (it !== bmp) runCatching { bmp.recycle() }
        }
    }

    internal fun computeInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}

@Composable
fun rememberWebpThumbnailState(
    sourceUrl: String,
    thumbUrl: String,
    isLocal: Boolean
): State<ImageBitmap?> {
    val ctx = LocalContext.current.applicationContext
    val key = remember(sourceUrl, thumbUrl, isLocal) {
        WebpThumbnailCache.buildKey(sourceUrl, thumbUrl, isLocal)
    }
    val initial = remember(key) { key?.let { WebpThumbnailCache.getMemoryCached(it) } }
    return produceState(initialValue = initial, key1 = key) {
        if (value == null && key != null) {
            value = WebpThumbnailCache.loadOrFetch(ctx, sourceUrl, thumbUrl, isLocal)
        }
    }
}
