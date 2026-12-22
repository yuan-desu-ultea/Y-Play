package com.yplay.player.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.extractor.YPlayLocalDnsProxy
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DownloadRequestSpec(
    val id: String,
    val mode: String, // "audio" | "video"
    val format: String, // "mp3" | "opus" | "m4a" | "mp4"
    val audioBitrateKbps: Int, // 64..320
    val videoUrl: String,
    val audioUrl: String?,
    val isHls: Boolean,
    val fileName: String,
    val saveTarget: String, // "music" | "movies" | "downloads" | "custom"
    val customTreeUri: String?,
    val embedCover: Boolean,
    val thumbnailUrl: String?,
    val metadataTitle: String,
    val metadataArtist: String,
    val headers: Map<String, String> = emptyMap(),
    val audioHeaders: Map<String, String> = headers,
    val hasEmbeddedAudio: Boolean = false
)

data class DownloadResult(
    val ok: Boolean,
    val id: String,
    val name: String = "",
    val folder: String = "",
    val format: String = "",
    val audioOnly: Boolean = false,
    val savedUri: String = "",
    val fileSizeBytes: Long = 0L,
    val error: String = "",
    val expiredHttpStatus: Int = 0
)

class HttpStreamExpiredException(val statusCode: Int, message: String) : IOException(message)

internal data class HlsMasterPlan(
    val videoPlaylistUrl: String?,
    val audioPlaylistUrl: String?
)

internal data class HlsMediaPlan(
    val initSegmentUrl: String?,
    val segmentUrls: List<String>,
    val isEncrypted: Boolean
)

object MediaDownloadHelpers {

    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\r\n\t]+""")
    private val BANDWIDTH_ATTR = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
    private val AUDIO_GROUP_ATTR = Regex("""AUDIO="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val TYPE_AUDIO = Regex("""TYPE=AUDIO""", RegexOption.IGNORE_CASE)
    private val GROUP_ID_ATTR = Regex("""GROUP-ID="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val URI_ATTR = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val DEFAULT_YES = Regex("""DEFAULT=YES""", RegexOption.IGNORE_CASE)
    private val KEY_METHOD = Regex("""METHOD=([A-Z0-9-]+)""", RegexOption.IGNORE_CASE)

    const val DEFAULT_RANGE_CHUNK_BYTES: Long = 8L * 1024L * 1024L

    fun sanitizeFileName(rawName: String, fallback: String = "YPlay_Media"): String {
        val cleaned = rawName
            .replace(INVALID_FILENAME_CHARS, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .trim()
        return cleaned.take(80).ifBlank { fallback }
    }

    internal fun parseContentRangeTotal(headerValue: String?): Long? {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isEmpty() || !raw.contains('/')) return null
        val totalPart = raw.substringAfterLast('/').trim()
        if (totalPart == "*") return null
        return totalPart.toLongOrNull()?.takeIf { it > 0L }
    }

    internal fun planNextRangeChunk(
        writtenBytes: Long,
        knownTotalBytes: Long?,
        chunkSizeBytes: Long = DEFAULT_RANGE_CHUNK_BYTES
    ): LongRange? {
        if (writtenBytes < 0L || chunkSizeBytes <= 0L) return null
        if (knownTotalBytes != null && writtenBytes >= knownTotalBytes) return null
        val end = if (knownTotalBytes != null) {
            minOf(writtenBytes + chunkSizeBytes - 1L, knownTotalBytes - 1L)
        } else {
            writtenBytes + chunkSizeBytes - 1L
        }
        return if (end >= writtenBytes) writtenBytes..end else null
    }

    internal fun isHlsMasterPlaylist(playlistText: String): Boolean =
        playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)

    internal fun parseHlsMaster(playlistText: String, baseUrl: String): HlsMasterPlan {
        val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val audioByGroup = LinkedHashMap<String, String>()
        var bestAudioFallback: String? = null

        for (line in lines) {
            if (!line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) continue
            if (!TYPE_AUDIO.containsMatchIn(line)) continue
            val uriRaw = URI_ATTR.find(line)?.groupValues?.get(1) ?: continue
            val resolved = resolveRelativeUrl(baseUrl, uriRaw) ?: continue
            val group = GROUP_ID_ATTR.find(line)?.groupValues?.get(1).orEmpty()
            if (bestAudioFallback == null || DEFAULT_YES.containsMatchIn(line)) {
                bestAudioFallback = resolved
            }
            if (group.isNotEmpty() && (!audioByGroup.containsKey(group) || DEFAULT_YES.containsMatchIn(line))) {
                audioByGroup[group] = resolved
            }
        }

        var bestBw = -1L
        var bestVideoUrl: String? = null
        var bestAudioGroup: String? = null

        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) continue
            val bw = BANDWIDTH_ATTR.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val audioGroup = AUDIO_GROUP_ATTR.find(line)?.groupValues?.get(1)
            val nextUrl = lines.subList(i + 1, lines.size).firstOrNull { !it.startsWith("#") } ?: continue
            val resolved = resolveRelativeUrl(baseUrl, nextUrl) ?: continue
            if (bestVideoUrl == null || bw > bestBw) {
                bestBw = bw
                bestVideoUrl = resolved
                bestAudioGroup = audioGroup
            }
        }

        val matchedAudio = bestAudioGroup?.let { audioByGroup[it] } ?: bestAudioFallback
        return HlsMasterPlan(videoPlaylistUrl = bestVideoUrl, audioPlaylistUrl = matchedAudio)
    }

    internal fun parseHlsMediaSegments(playlistText: String, baseUrl: String): HlsMediaPlan {
        val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var initUrl: String? = null
        var encrypted = false
        val segments = ArrayList<String>(64)

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val method = KEY_METHOD.find(line)?.groupValues?.get(1)?.uppercase().orEmpty()
                    if (method.isNotEmpty() && method != "NONE") {
                        encrypted = true
                    }
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uriRaw = URI_ATTR.find(line)?.groupValues?.get(1)
                    if (uriRaw != null) {
                        initUrl = resolveRelativeUrl(baseUrl, uriRaw)
                    }
                }
                !line.startsWith("#") -> {
                    resolveRelativeUrl(baseUrl, line)?.let { segments += it }
                }
            }
        }
        return HlsMediaPlan(initSegmentUrl = initUrl, segmentUrls = segments, isEncrypted = encrypted)
    }

    private fun resolveRelativeUrl(baseUrl: String, ref: String): String? {
        val clean = ref.trim()
        if (clean.isEmpty()) return null
        return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrNull()
    }

    /**
     * Builds an RFC 7845 / FLAC Picture Block (`METADATA_BLOCK_PICTURE`) so cover JPEG artwork
     * embeds cleanly inside Ogg-Opus audio files.
     */
    fun buildOggCoverArtBlockBase64(jpegBytes: ByteArray, width: Int, height: Int): String {
        val mimeBytes = "image/jpeg".toByteArray(StandardCharsets.US_ASCII)
        val totalSize = 4 + 4 + mimeBytes.size + 4 + 4 + 4 + 4 + 4 + 4 + jpegBytes.size
        val buf = ByteBuffer.allocate(totalSize)
        buf.putInt(3) // Picture type 3 = Cover (front)
        buf.putInt(mimeBytes.size)
        buf.put(mimeBytes)
        buf.putInt(0) // Empty description length
        buf.putInt(width.coerceAtLeast(1))
        buf.putInt(height.coerceAtLeast(1))
        buf.putInt(24) // Color depth
        buf.putInt(0) // Non-indexed palette
        buf.putInt(jpegBytes.size)
        buf.put(jpegBytes)
        return java.util.Base64.getEncoder().encodeToString(buf.array())
    }

    fun buildAudioFfmpegArgs(
        ffmpegBin: String,
        inputAudioPath: String,
        outputPath: String,
        format: String,
        bitrateKbps: Int,
        coverJpegPath: String?,
        oggCoverBase64: String?,
        titleTag: String,
        artistTag: String
    ): List<String> {
        val cmd = ArrayList<String>(32)
        cmd += ffmpegBin
        cmd += "-y"
        cmd += "-i"
        cmd += inputAudioPath

        val fmt = format.lowercase()
        val validCoverPath = coverJpegPath?.takeIf { it.isNotBlank() }
        val hasSeparateCoverInput = (fmt == "mp3" || fmt == "m4a") && validCoverPath != null
        if (hasSeparateCoverInput && validCoverPath != null) {
            cmd += "-i"
            cmd += validCoverPath
        }

        when (fmt) {
            "mp3" -> {
                if (hasSeparateCoverInput) {
                    cmd += listOf(
                        "-map", "0:a:0",
                        "-map", "1:0",
                        "-c:a", "libmp3lame",
                        "-b:a", "${bitrateKbps}k",
                        "-c:v", "copy",
                        "-id3v2_version", "3",
                        "-metadata:s:v", "title=Album cover",
                        "-metadata:s:v", "comment=Cover (front)",
                        "-disposition:v:0", "attached_pic"
                    )
                } else {
                    cmd += listOf("-vn", "-c:a", "libmp3lame", "-b:a", "${bitrateKbps}k", "-id3v2_version", "3")
                }
            }

            "opus" -> {
                cmd += listOf("-vn", "-c:a", "libopus", "-b:a", "${bitrateKbps}k", "-vbr", "on")
                if (!oggCoverBase64.isNullOrBlank()) {
                    cmd += listOf("-metadata", "METADATA_BLOCK_PICTURE=$oggCoverBase64")
                }
            }

            else -> {
                if (hasSeparateCoverInput) {
                    cmd += listOf(
                        "-map", "0:a:0",
                        "-map", "1:0",
                        "-c:a", "aac",
                        "-b:a", "${bitrateKbps}k",
                        "-c:v", "copy",
                        "-disposition:v:0", "attached_pic",
                        "-movflags", "+faststart"
                    )
                } else {
                    cmd += listOf("-vn", "-c:a", "aac", "-b:a", "${bitrateKbps}k", "-movflags", "+faststart")
                }
            }
        }

        if (titleTag.isNotBlank()) {
            cmd += listOf("-metadata", "title=$titleTag")
        }
        if (artistTag.isNotBlank()) {
            cmd += listOf("-metadata", "artist=$artistTag")
        }
        cmd += outputPath
        return cmd
    }
}

object MediaDownloadEngine {

    private const val TAG = "YPlayDownloadEngine"
    private const val MAX_CHUNK_RETRIES = 3
    private val ffmpegInitialized = AtomicBoolean(false)
    private val ffmpegLock = Any()

    private val downloadHttpClient: OkHttpClient by lazy {
        SharedHttpClient.instance.client.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .build()
    }

    fun ensureFFmpegReady(context: Context): Boolean {
        if (ffmpegInitialized.get()) return true
        synchronized(ffmpegLock) {
            if (ffmpegInitialized.get()) return true
            return try {
                val appCtx = context.applicationContext
                val nativeBin = File(appCtx.applicationInfo.nativeLibraryDir, "libffmpeg.so")
                runCatching { FFmpeg.getInstance().init(appCtx) }
                if (!nativeBin.exists() || !nativeBin.canExecute()) {
                    // Only unpack heavy python/yt-dlp bundle when bundled native libffmpeg.so isn't directly runnable
                    runCatching { YoutubeDL.getInstance().init(appCtx) }
                }
                ffmpegInitialized.set(true)
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to init FFmpeg", t)
                false
            }
        }
    }

    fun executeDownload(
        context: Context,
        spec: DownloadRequestSpec,
        isCancelled: () -> Boolean = { false },
        onProgress: (stage: String, pct: Int, message: String) -> Unit
    ): DownloadResult {
        val appCtx = context.applicationContext
        val workDir = File(appCtx.cacheDir, "yplay_dl_${UUID.randomUUID().toString().take(8)}")
        workDir.mkdirs()

        return try {
            val isAudio = spec.mode == "audio"
            val outExt = when {
                isAudio && spec.format.lowercase() == "mp3" -> "mp3"
                isAudio && spec.format.lowercase() == "opus" -> "opus"
                isAudio -> "m4a"
                else -> "mp4"
            }
            val baseName = MediaDownloadHelpers.sanitizeFileName(
                spec.fileName.substringBeforeLast('.'),
                fallback = "YPlay_${System.currentTimeMillis()}"
            )
            val finalFileName = "$baseName.$outExt"

            onProgress("init", 3, "Preparing download pipeline...")
            if (!ensureFFmpegReady(appCtx)) {
                return DownloadResult(
                    ok = false,
                    id = spec.id,
                    error = "Embedded FFmpeg binary could not initialize."
                )
            }
            checkCancelled(isCancelled)

            val outputTempFile = File(workDir, "output.$outExt")
            val ffmpegBin = resolveFfmpegBinary(appCtx)

            if (isAudio) {
                val srcAudioUrl = spec.audioUrl?.takeIf { StreamPicker.isHttpUrl(it) }
                    ?: spec.videoUrl.takeIf { StreamPicker.isHttpUrl(it) }
                    ?: return DownloadResult(ok = false, id = spec.id, error = "No downloadable audio URL.")
                val audHeaders = if (srcAudioUrl == spec.audioUrl) spec.audioHeaders else spec.headers

                val tempAud = File(workDir, "in_audio.bin")
                onProgress("audio", 12, "Downloading audio track...")
                val audioInputArg = if (spec.isHls || looksLikeHlsUrl(srcAudioUrl)) {
                    val nativeOk = downloadHlsStreamToFile(
                        manifestUrl = srcAudioUrl,
                        preferAudioOnly = true,
                        headers = audHeaders,
                        destFile = tempAud,
                        isCancelled = isCancelled,
                        onProgressPct = { dlPct ->
                            onProgress("audio", 12 + (dlPct * 0.48).toInt(), "Downloading audio (${dlPct}%)...")
                        }
                    ).first
                    if (nativeOk) tempAud.absolutePath else srcAudioUrl
                } else {
                    downloadUrlWithResume(srcAudioUrl, tempAud, audHeaders, isCancelled) { dlPct ->
                        onProgress("audio", 12 + (dlPct * 0.48).toInt(), "Downloading audio (${dlPct}%)...")
                    }
                    tempAud.absolutePath
                }

                var coverPath: String? = null
                var oggCoverBase64: String? = null
                if (spec.embedCover && !spec.thumbnailUrl.isNullOrBlank()) {
                    onProgress("cover", 64, "Preparing cover artwork...")
                    val coverFile = File(workDir, "cover.jpg")
                    val dims = prepareCoverArtJpeg(spec.thumbnailUrl, coverFile, spec.headers)
                    if (dims != null) {
                        coverPath = coverFile.absolutePath
                        if (outExt == "opus") {
                            oggCoverBase64 = MediaDownloadHelpers.buildOggCoverArtBlockBase64(
                                coverFile.readBytes(),
                                dims.first,
                                dims.second
                            )
                        }
                    }
                }

                checkCancelled(isCancelled)
                onProgress("encode", 74, "Converting to ${outExt.uppercase()} (${spec.audioBitrateKbps} kbps)...")
                val isRemoteFallback = audioInputArg.startsWith("http", ignoreCase = true)
                val args = if (isRemoteFallback) {
                    buildRemoteHlsFfmpegAudioArgs(ffmpegBin, audioInputArg, outputTempFile.absolutePath, outExt, spec, coverPath, oggCoverBase64, audHeaders)
                } else {
                    MediaDownloadHelpers.buildAudioFfmpegArgs(
                        ffmpegBin = ffmpegBin,
                        inputAudioPath = audioInputArg,
                        outputPath = outputTempFile.absolutePath,
                        format = outExt,
                        bitrateKbps = spec.audioBitrateKbps.coerceIn(48, 320),
                        coverJpegPath = coverPath,
                        oggCoverBase64 = oggCoverBase64,
                        titleTag = spec.metadataTitle,
                        artistTag = spec.metadataArtist
                    )
                }
                try {
                    runFfmpeg(appCtx, args, isCancelled)
                } catch (ffErr: Throwable) {
                    val srcFile = File(audioInputArg)
                    if (!isRemoteFallback && outExt == "m4a" && srcFile.isFile &&
                        runCatching { remuxSingleAudioToM4a(srcFile, outputTempFile) }.getOrDefault(false)
                    ) {
                        Log.w(TAG, "FFmpeg fallback used Android MediaMuxer for M4A", ffErr)
                    } else {
                        throw ffErr
                    }
                }
            } else {
                executeVideoDownloadSequentialMux(
                    appCtx = appCtx,
                    spec = spec,
                    ffmpegBin = ffmpegBin,
                    workDir = workDir,
                    outputTempFile = outputTempFile,
                    isCancelled = isCancelled,
                    onProgress = onProgress
                )
            }

            if (!outputTempFile.exists() || outputTempFile.length() == 0L) {
                return DownloadResult(
                    ok = false,
                    id = spec.id,
                    error = "Processed media file was empty."
                )
            }

            checkCancelled(isCancelled)
            onProgress("save", 95, "Saving $finalFileName...")
            val outSizeBytes = outputTempFile.length()
            val mimeType = when (outExt) {
                "mp3" -> "audio/mpeg"
                "opus" -> "audio/opus"
                "m4a" -> "audio/mp4"
                else -> "video/mp4"
            }
            val (savedFolder, savedUriStr) = persistOutputFile(
                context = appCtx,
                sourceFile = outputTempFile,
                fileName = finalFileName,
                mimeType = mimeType,
                saveTarget = spec.saveTarget,
                customTreeUri = spec.customTreeUri,
                isAudio = isAudio
            )

            onProgress("done", 100, "Saved to $savedFolder")
            DownloadResult(
                ok = true,
                id = spec.id,
                name = finalFileName,
                folder = savedFolder,
                format = outExt,
                audioOnly = isAudio,
                savedUri = savedUriStr,
                fileSizeBytes = outSizeBytes
            )
        } catch (expired: HttpStreamExpiredException) {
            Log.w(TAG, "Stream expired during download HTTP ${expired.statusCode}", expired)
            DownloadResult(
                ok = false,
                id = spec.id,
                error = expired.message ?: "Stream link expired (HTTP ${expired.statusCode})",
                expiredHttpStatus = expired.statusCode
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Download error", t)
            DownloadResult(
                ok = false,
                id = spec.id,
                error = t.message ?: "Download failed"
            )
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /**
     * Strict sequential 3-step video download & mix pipeline:
     * Step 1/3 — Download Video stream completely to local disk (`in_video.bin`).
     * Step 2/3 — Download separate Audio stream completely to local disk (`in_audio.bin`) when needed.
     * Step 3/3 — Mix/mux locally (`ffmpeg -c:v copy -c:a copy -> MediaMuxer -> aac` fallback) with zero remote IO.
     */
    private fun executeVideoDownloadSequentialMux(
        appCtx: Context,
        spec: DownloadRequestSpec,
        ffmpegBin: String,
        workDir: File,
        outputTempFile: File,
        isCancelled: () -> Boolean,
        onProgress: (stage: String, pct: Int, message: String) -> Unit
    ) {
        val vUrl = spec.videoUrl.takeIf { StreamPicker.isHttpUrl(it) }
            ?: throw IllegalStateException("No downloadable video URL.")
        val explicitPairedAudio = spec.audioUrl?.takeIf { StreamPicker.isHttpUrl(it) && it != vUrl }
        val isHlsSource = spec.isHls || looksLikeHlsUrl(vUrl)

        val tempVid = File(workDir, "in_video.bin")
        val tempAud = File(workDir, "in_audio.bin")
        var hasSeparateLocalAudio = false

        if (isHlsSource) {
            onProgress("video", 6, "Step 1/3: Downloading video...")
            val (videoOk, hlsAudioUrl) = downloadHlsStreamToFile(
                manifestUrl = vUrl,
                preferAudioOnly = false,
                headers = spec.headers,
                destFile = tempVid,
                isCancelled = isCancelled,
                onProgressPct = { dlPct ->
                    onProgress("video", 6 + (dlPct * 0.39).toInt(), "Step 1/3: Downloading video (${dlPct}%)...")
                }
            )
            if (!videoOk) {
                // Fallback for AES-128 encrypted HLS playlists: bounded remote ffmpeg with reconnect + local DNS proxy
                checkCancelled(isCancelled)
                onProgress("video", 20, "Step 1/3: Downloading encrypted HLS video & audio...")
                runEncryptedHlsFfmpegFallback(appCtx, ffmpegBin, vUrl, outputTempFile, spec.headers, isCancelled)
                return
            }

            val resolvedAudioUrl = explicitPairedAudio ?: hlsAudioUrl
            if (!resolvedAudioUrl.isNullOrBlank()) {
                checkCancelled(isCancelled)
                onProgress("audio", 46, "Step 2/3: Downloading audio...")
                if (looksLikeHlsUrl(resolvedAudioUrl)) {
                    val (audOk, _) = downloadHlsStreamToFile(
                        manifestUrl = resolvedAudioUrl,
                        preferAudioOnly = true,
                        headers = spec.audioHeaders,
                        destFile = tempAud,
                        isCancelled = isCancelled,
                        onProgressPct = { dlPct ->
                            onProgress("audio", 46 + (dlPct * 0.34).toInt(), "Step 2/3: Downloading audio (${dlPct}%)...")
                        }
                    )
                    hasSeparateLocalAudio = audOk && tempAud.length() > 0L
                } else {
                    downloadUrlWithResume(resolvedAudioUrl, tempAud, spec.audioHeaders, isCancelled) { dlPct ->
                        onProgress("audio", 46 + (dlPct * 0.34).toInt(), "Step 2/3: Downloading audio (${dlPct}%)...")
                    }
                    hasSeparateLocalAudio = tempAud.length() > 0L
                }
            } else {
                onProgress("audio", 78, "Step 2/3: Audio already bundled with stream...")
            }
        } else {
            onProgress("video", 6, "Step 1/3: Downloading video...")
            downloadUrlWithResume(vUrl, tempVid, spec.headers, isCancelled) { p ->
                val scaledMax = if (explicitPairedAudio != null) 0.39 else 0.72
                onProgress("video", 6 + (p * scaledMax).toInt(), "Step 1/3: Downloading video (${p}%)...")
            }

            if (explicitPairedAudio != null) {
                checkCancelled(isCancelled)
                onProgress("audio", 46, "Step 2/3: Downloading audio...")
                downloadUrlWithResume(explicitPairedAudio, tempAud, spec.audioHeaders, isCancelled) { p ->
                    onProgress("audio", 46 + (p * 0.34).toInt(), "Step 2/3: Downloading audio (${p}%)...")
                }
                hasSeparateLocalAudio = tempAud.isFile && tempAud.length() > 0L
            } else {
                onProgress("audio", 78, "Step 2/3: Audio already bundled with video...")
            }
        }

        checkCancelled(isCancelled)
        onProgress("mux", 82, if (hasSeparateLocalAudio) "Step 3/3: Mixing video & audio..." else "Step 3/3: Finalizing MP4...")

        if (hasSeparateLocalAudio) {
            mixLocalVideoAndAudio(appCtx, ffmpegBin, tempVid, tempAud, outputTempFile, isHlsSource, isCancelled)
        } else {
            finalizeSingleVideoFile(appCtx, ffmpegBin, tempVid, outputTempFile, isHlsSource, isCancelled)
        }
    }

    private fun mixLocalVideoAndAudio(
        appCtx: Context,
        ffmpegBin: String,
        vidFile: File,
        audFile: File,
        outFile: File,
        fromHls: Boolean,
        isCancelled: () -> Boolean
    ) {
        val fastCopyArgs = buildList {
            add(ffmpegBin); add("-y")
            add("-i"); add(vidFile.absolutePath)
            add("-i"); add(audFile.absolutePath)
            addAll(listOf("-map", "0:v:0", "-map", "1:a:0", "-c:v", "copy", "-c:a", "copy"))
            if (fromHls) {
                add("-bsf:a"); add("aac_adtstoasc")
            }
            addAll(listOf("-shortest", "-movflags", "+faststart", outFile.absolutePath))
        }
        try {
            runFfmpeg(appCtx, fastCopyArgs, isCancelled)
            return
        } catch (_: Throwable) {
            checkCancelled(isCancelled)
        }

        if (fromHls) {
            // Secondary lossless copy without bitstream filter (e.g. fMP4 HLS)
            val plainCopyArgs = listOf(
                ffmpegBin, "-y",
                "-i", vidFile.absolutePath,
                "-i", audFile.absolutePath,
                "-map", "0:v:0",
                "-map", "1:a:0",
                "-c:v", "copy",
                "-c:a", "copy",
                "-shortest",
                "-movflags", "+faststart",
                outFile.absolutePath
            )
            try {
                runFfmpeg(appCtx, plainCopyArgs, isCancelled)
                return
            } catch (_: Throwable) {
                checkCancelled(isCancelled)
            }
        }

        if (runCatching { remuxVideoAudioWithMediaMuxer(vidFile, audFile, outFile) }.getOrDefault(false)) {
            return
        }

        checkCancelled(isCancelled)
        runFfmpeg(
            appCtx,
            listOf(
                ffmpegBin, "-y",
                "-i", vidFile.absolutePath,
                "-i", audFile.absolutePath,
                "-map", "0:v:0",
                "-map", "1:a:0",
                "-c:v", "copy",
                "-c:a", "aac",
                "-b:a", "192k",
                "-shortest",
                "-movflags", "+faststart",
                outFile.absolutePath
            ),
            isCancelled
        )
    }

    private fun finalizeSingleVideoFile(
        appCtx: Context,
        ffmpegBin: String,
        vidFile: File,
        outFile: File,
        fromHlsTs: Boolean,
        isCancelled: () -> Boolean
    ) {
        val copyArgs = buildList {
            add(ffmpegBin); add("-y")
            add("-i"); add(vidFile.absolutePath)
            add("-c"); add("copy")
            if (fromHlsTs) { add("-bsf:a"); add("aac_adtstoasc") }
            add("-movflags"); add("+faststart")
            add(outFile.absolutePath)
        }
        try {
            runFfmpeg(appCtx, copyArgs, isCancelled)
        } catch (_: Throwable) {
            checkCancelled(isCancelled)
            if (fromHlsTs) {
                runFfmpeg(
                    appCtx,
                    listOf(
                        ffmpegBin, "-y",
                        "-i", vidFile.absolutePath,
                        "-c:v", "copy",
                        "-c:a", "aac",
                        "-b:a", "192k",
                        "-movflags", "+faststart",
                        outFile.absolutePath
                    ),
                    isCancelled
                )
            } else {
                vidFile.copyTo(outFile, overwrite = true)
            }
        }
    }

    private fun runEncryptedHlsFfmpegFallback(
        appCtx: Context,
        ffmpegBin: String,
        hlsUrl: String,
        outFile: File,
        headers: Map<String, String>,
        isCancelled: () -> Boolean
    ) {
        val headerStr = formatFfmpegHeaders(headers)
        var acquiredProxy = false
        val proxyPort = if (SharedHttpClient.instance.dnsResolver.isFilteringOrCustomActive()) {
            runCatching { YPlayLocalDnsProxy.shared.acquirePort() }.getOrDefault(-1).also {
                if (it > 0) acquiredProxy = true
            }
        } else {
            -1
        }
        try {
            val baseFlags = buildList {
                add(ffmpegBin); add("-y")
                add("-rw_timeout"); add("25000000")
                add("-reconnect"); add("1")
                add("-reconnect_streamed"); add("1")
                add("-reconnect_delay_max"); add("5")
                if (proxyPort > 0) {
                    add("-http_proxy"); add("http://127.0.0.1:$proxyPort")
                }
                if (headerStr.isNotBlank()) { add("-headers"); add(headerStr) }
                add("-i"); add(hlsUrl)
            }
            try {
                runFfmpeg(
                    appCtx,
                    baseFlags + listOf("-c", "copy", "-bsf:a", "aac_adtstoasc", "-movflags", "+faststart", outFile.absolutePath),
                    isCancelled
                )
            } catch (_: Throwable) {
                checkCancelled(isCancelled)
                runFfmpeg(
                    appCtx,
                    baseFlags + listOf("-c:v", "copy", "-c:a", "aac", "-movflags", "+faststart", outFile.absolutePath),
                    isCancelled
                )
            }
        } finally {
            if (acquiredProxy) {
                YPlayLocalDnsProxy.shared.releaseLease()
            }
        }
    }

    /**
     * Downloads HLS playlist + all segments natively over [SharedHttpClient] (`OkHttp` + custom DNS
     * + cookies + per-segment retries). Returns `Pair(success, separateAudioPlaylistUrlOrNull)`.
     */
    private fun downloadHlsStreamToFile(
        manifestUrl: String,
        preferAudioOnly: Boolean,
        headers: Map<String, String>,
        destFile: File,
        isCancelled: () -> Boolean,
        onProgressPct: (Int) -> Unit
    ): Pair<Boolean, String?> {
        val cleanHeaders = sanitizeDownloadHeaders(headers, manifestUrl)
        val rootText = fetchTextWithRetries(manifestUrl, cleanHeaders, isCancelled) ?: return false to null
        var targetPlaylistUrl = manifestUrl
        var targetPlaylistText = rootText
        var separateAudioUrl: String? = null

        if (MediaDownloadHelpers.isHlsMasterPlaylist(rootText)) {
            val master = MediaDownloadHelpers.parseHlsMaster(rootText, manifestUrl)
            val chosen = if (preferAudioOnly) {
                master.audioPlaylistUrl ?: master.videoPlaylistUrl
            } else {
                separateAudioUrl = master.audioPlaylistUrl
                master.videoPlaylistUrl
            }
            if (chosen.isNullOrBlank()) return false to null
            targetPlaylistUrl = chosen
            targetPlaylistText = fetchTextWithRetries(chosen, cleanHeaders, isCancelled) ?: return false to null
        }

        val mediaPlan = MediaDownloadHelpers.parseHlsMediaSegments(targetPlaylistText, targetPlaylistUrl)
        if (mediaPlan.isEncrypted || mediaPlan.segmentUrls.isEmpty()) {
            return false to null
        }

        val allParts = buildList {
            mediaPlan.initSegmentUrl?.let { add(it) }
            addAll(mediaPlan.segmentUrls)
        }
        val totalParts = allParts.size
        var lastPct = -1

        FileOutputStream(destFile).use { out ->
            for (idx in allParts.indices) {
                checkCancelled(isCancelled)
                val segUrl = allParts[idx]
                streamUrlBytesWithRetries(segUrl, cleanHeaders, isCancelled) { bytes ->
                    out.write(bytes)
                }
                val pct = (((idx + 1) * 100) / totalParts).coerceIn(0, 100)
                if (pct >= lastPct + 3 || idx == allParts.lastIndex) {
                    lastPct = pct
                    onProgressPct(pct)
                }
            }
            out.flush()
        }
        return (destFile.isFile && destFile.length() > 0L) to separateAudioUrl
    }

    /**
     * Downloads [url] using sequential 8 MB HTTP Range chunks with automatic retry & byte-offset resume,
     * eliminating slow CDN throttling timeouts (`SocketTimeoutException`) on `googlevideo` and direct MP4s.
     */
    private fun downloadUrlWithResume(
        url: String,
        destFile: File,
        headers: Map<String, String>,
        isCancelled: () -> Boolean,
        onPercent: (Int) -> Unit
    ) {
        val cleanHeaders = sanitizeDownloadHeaders(headers, url)
        var written = 0L
        var totalBytes: Long? = null
        var lastReportedPct = -1
        var chunkModeSupported: Boolean? = null

        fun report(nowWritten: Long, knownTotal: Long?) {
            if (knownTotal != null && knownTotal > 0L) {
                val pct = ((nowWritten * 100L) / knownTotal).toInt().coerceIn(0, 100)
                if (pct >= lastReportedPct + 3 || pct == 100) {
                    lastReportedPct = pct
                    onPercent(pct)
                }
            }
        }

        FileOutputStream(destFile).use { out ->
            var done = false
            var attempt = 0
            while (!done) {
                checkCancelled(isCancelled)
                val reqRange = if (chunkModeSupported != false) {
                    MediaDownloadHelpers.planNextRangeChunk(written, totalBytes)
                } else {
                    if (written > 0L) written..Long.MAX_VALUE else null
                }

                val rb = Request.Builder().url(url).get()
                cleanHeaders.forEach { (k, v) -> rb.header(k, v) }
                if (reqRange != null) {
                    val rangeHeader = if (reqRange.last == Long.MAX_VALUE) {
                        "bytes=${reqRange.first}-"
                    } else {
                        "bytes=${reqRange.first}-${reqRange.last}"
                    }
                    rb.header("Range", rangeHeader)
                }

                try {
                    var chunkBytesRead = 0L
                    var fallbackWithoutRange = false
                    downloadHttpClient.newCall(rb.build()).execute().use { resp ->
                        val code = resp.code
                        if (code == 403 || code == 410) {
                            throw HttpStreamExpiredException(code, "Stream URL expired (HTTP $code)")
                        }
                        if (code == 416) {
                            val knownTotal = totalBytes
                            if (written > 0L && (knownTotal == null || written >= knownTotal)) {
                                done = true
                                return@use
                            }
                            if (written == 0L && chunkModeSupported != false) {
                                chunkModeSupported = false
                                fallbackWithoutRange = true
                                return@use
                            }
                        }
                        if (!resp.isSuccessful) {
                            throw IOException("HTTP $code while downloading stream.")
                        }
                        val body = resp.body ?: throw IOException("Empty stream body.")

                        if (code == 206) {
                            chunkModeSupported = true
                            val parsedTotal = MediaDownloadHelpers.parseContentRangeTotal(resp.header("Content-Range"))
                            if (parsedTotal != null) totalBytes = parsedTotal
                        } else {
                            // Server ignored Range and returned 200 OK
                            chunkModeSupported = false
                            val cl = body.contentLength().takeIf { it > 0L }
                            if (cl != null) totalBytes = cl
                            if (written > 0L) {
                                out.channel.position(0L)
                                out.channel.truncate(0L)
                                written = 0L
                            }
                        }

                        body.byteStream().use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                checkCancelled(isCancelled)
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                written += read
                                chunkBytesRead += read
                                report(written, totalBytes)
                            }
                            out.flush()
                        }
                    }
                    if (done) break
                    if (fallbackWithoutRange) continue
                    attempt = 0 // Reset retries after successful chunk/stream read

                    val requestedSpan = if (reqRange != null && reqRange.last < Long.MAX_VALUE) {
                        (reqRange.last - reqRange.first + 1L)
                    } else {
                        Long.MAX_VALUE
                    }
                    val knownTotal = totalBytes
                    done = when {
                        chunkModeSupported == false -> true
                        knownTotal != null -> written >= knownTotal || chunkBytesRead <= 0L
                        else -> chunkBytesRead < requestedSpan || chunkBytesRead <= 0L
                    }
                } catch (e: HttpStreamExpiredException) {
                    throw e
                } catch (io: IOException) {
                    if (isCancelled()) throw io
                    attempt++
                    if (attempt > MAX_CHUNK_RETRIES) {
                        throw IllegalStateException("Download timed out or dropped (${io.message ?: "network error"})", io)
                    }
                    Log.w(TAG, "Chunk retry $attempt/$MAX_CHUNK_RETRIES at byte $written: ${io.message}")
                    Thread.sleep(attempt * 900L)
                }
            }
            if (lastReportedPct < 100) onPercent(100)
        }
    }

    private fun fetchTextWithRetries(
        url: String,
        cleanHeaders: Map<String, String>,
        isCancelled: () -> Boolean
    ): String? {
        for (attempt in 0..2) {
            checkCancelled(isCancelled)
            val rb = Request.Builder().url(url).get()
            cleanHeaders.forEach { (k, v) -> rb.header(k, v) }
            val result = runCatching {
                downloadHttpClient.newCall(rb.build()).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 410) {
                        throw HttpStreamExpiredException(resp.code, "Playlist link expired (HTTP ${resp.code})")
                    }
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrElse { t ->
                if (t is HttpStreamExpiredException) throw t
                null
            }
            if (!result.isNullOrBlank()) return result
            Thread.sleep((attempt + 1) * 500L)
        }
        return null
    }

    private fun streamUrlBytesWithRetries(
        url: String,
        cleanHeaders: Map<String, String>,
        isCancelled: () -> Boolean,
        consumer: (ByteArray) -> Unit
    ) {
        var lastErr: Throwable? = null
        for (attempt in 0..2) {
            checkCancelled(isCancelled)
            val rb = Request.Builder().url(url).get()
            cleanHeaders.forEach { (k, v) -> rb.header(k, v) }
            try {
                downloadHttpClient.newCall(rb.build()).execute().use { resp ->
                    if (resp.code == 403 || resp.code == 410) {
                        throw HttpStreamExpiredException(resp.code, "Segment link expired (HTTP ${resp.code})")
                    }
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    val bytes = resp.body?.bytes() ?: throw IOException("Empty segment")
                    consumer(bytes)
                    return
                }
            } catch (e: HttpStreamExpiredException) {
                throw e
            } catch (t: Throwable) {
                lastErr = t
                if (attempt < 2) Thread.sleep((attempt + 1) * 600L)
            }
        }
        throw IllegalStateException("HLS segment timed out (${lastErr?.message ?: "network error"})", lastErr)
    }

    private fun sanitizeDownloadHeaders(raw: Map<String, String>, url: String): Map<String, String> {
        val pageRef = raw.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
        val cleaned = StreamPicker.sanitizeStreamHeaders(raw, pageUrl = pageRef, targetMediaUrl = url)
        val out = LinkedHashMap<String, String>(cleaned.size + 1)
        cleaned.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true)) {
                out[k] = v
            }
        }
        if (out.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            out["User-Agent"] = SharedHttpClient.DEFAULT_USER_AGENT
        }
        return out
    }

    private fun looksLikeHlsUrl(url: String): Boolean {
        val low = url.lowercase()
        val path = low.substringBefore('#').substringBefore('?')
        return path.endsWith(".m3u8") || low.contains("format=m3u8") || low.contains("/manifest(format=m3u8")
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled() || Thread.currentThread().isInterrupted) {
            throw InterruptedIOException("Download cancelled")
        }
    }

    private fun buildRemoteHlsFfmpegAudioArgs(
        ffmpegBin: String,
        hlsUrl: String,
        outputPath: String,
        format: String,
        spec: DownloadRequestSpec,
        coverPath: String?,
        oggCoverBase64: String?,
        headers: Map<String, String>
    ): List<String> {
        val base = MediaDownloadHelpers.buildAudioFfmpegArgs(
            ffmpegBin = ffmpegBin,
            inputAudioPath = hlsUrl,
            outputPath = outputPath,
            format = format,
            bitrateKbps = spec.audioBitrateKbps.coerceIn(48, 320),
            coverJpegPath = coverPath,
            oggCoverBase64 = oggCoverBase64,
            titleTag = spec.metadataTitle,
            artistTag = spec.metadataArtist
        )
        val headerStr = formatFfmpegHeaders(headers)
        val extra = buildList {
            add(ffmpegBin); add("-y")
            add("-rw_timeout"); add("25000000")
            add("-reconnect"); add("1")
            add("-reconnect_streamed"); add("1")
            add("-reconnect_delay_max"); add("5")
            if (headerStr.isNotBlank()) { add("-headers"); add(headerStr) }
        }
        return extra + base.drop(2)
    }

    private fun resolveFfmpegBinary(context: Context): String {
        val nativeBin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (nativeBin.exists() && nativeBin.canExecute()) return nativeBin.absolutePath
        val unpackedBin = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg")
        if (unpackedBin.exists()) return unpackedBin.absolutePath
        if (nativeBin.exists()) return nativeBin.absolutePath
        throw IllegalStateException("libffmpeg.so binary missing from nativeLibraryDir")
    }

    private fun runFfmpeg(context: Context, args: List<String>, isCancelled: () -> Boolean = { false }) {
        val ydlBase = File(context.noBackupFilesDir, "youtubedl-android")
        val ldPaths = listOf(
            File(ydlBase, "packages/ffmpeg/usr/lib").absolutePath,
            File(ydlBase, "packages/python/usr/lib").absolutePath,
            context.applicationInfo.nativeLibraryDir,
            "/system/lib64",
            "/system/lib"
        ).distinct().joinToString(":")

        val pb = ProcessBuilder(args)
        pb.redirectErrorStream(true)
        pb.environment()["LD_LIBRARY_PATH"] = ldPaths
        pb.environment()["PATH"] = listOf(
            File(ydlBase, "packages/ffmpeg/usr/bin").absolutePath,
            pb.environment()["PATH"].orEmpty()
        ).filter { it.isNotBlank() }.joinToString(":")
        val process = pb.start()

        val logBuf = StringBuilder()
        // Drain stdout/stderr asynchronously so waitFor() enforces hard watchdog deadlines even if stalled
        val drainThread = Thread({
            runCatching {
                process.inputStream.bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        synchronized(logBuf) {
                            if (logBuf.length < 4096) logBuf.append(line).append('\n')
                        }
                        line = reader.readLine()
                    }
                }
            }
        }, "YPlay-FFmpegDrain").apply {
            isDaemon = true
            start()
        }

        val deadlineMs = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(6)
        while (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
            if (isCancelled() || Thread.currentThread().isInterrupted) {
                process.destroyForcibly()
                runCatching { drainThread.join(500) }
                throw InterruptedIOException("Cancelled during FFmpeg processing.")
            }
            if (System.currentTimeMillis() > deadlineMs) {
                process.destroyForcibly()
                runCatching { drainThread.join(500) }
                throw IllegalStateException("FFmpeg timed out during processing.")
            }
        }
        runCatching { drainThread.join(1000) }
        val exitCode = process.exitValue()
        if (exitCode != 0) {
            val tail = synchronized(logBuf) { logBuf.toString().trim().takeLast(320) }
            throw IllegalStateException("FFmpeg failed (exit $exitCode): $tail")
        }
    }

    private fun formatFfmpegHeaders(headers: Map<String, String>): String {
        if (headers.isEmpty()) return ""
        return headers.entries.joinToString("\r\n", postfix = "\r\n") { (k, v) -> "$k: $v" }
    }

    private fun remuxSingleAudioToM4a(srcFile: File, destFile: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(srcFile.absolutePath)
            var audioTrack = -1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/") && (mime.contains("mp4a") || mime.contains("aac"))) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack < 0) return false
            extractor.selectTrack(audioTrack)
            muxer = MediaMuxer(destFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(extractor.getTrackFormat(audioTrack))
            muxer.start()
            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            copyExtractorSamples(extractor, dstTrack, muxer, buf, info)
            muxer.stop()
            destFile.isFile && destFile.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun remuxVideoAudioWithMediaMuxer(vidFile: File, audFile: File, destFile: File): Boolean {
        val vEx = MediaExtractor()
        val aEx = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            vEx.setDataSource(vidFile.absolutePath)
            aEx.setDataSource(audFile.absolutePath)
            val vTrack = (0 until vEx.trackCount).firstOrNull {
                vEx.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")
            } ?: return false
            val aTrack = (0 until aEx.trackCount).firstOrNull {
                val m = aEx.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                m.startsWith("audio/") && (m.contains("mp4a") || m.contains("aac"))
            } ?: return false
            vEx.selectTrack(vTrack)
            aEx.selectTrack(aTrack)
            muxer = MediaMuxer(destFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstV = muxer.addTrack(vEx.getTrackFormat(vTrack))
            val dstA = muxer.addTrack(aEx.getTrackFormat(aTrack))
            muxer.start()
            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            copyExtractorSamples(vEx, dstV, muxer, buf, info)
            copyExtractorSamples(aEx, dstA, muxer, buf, info)
            muxer.stop()
            destFile.isFile && destFile.length() > 0L
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { vEx.release() }
            runCatching { aEx.release() }
        }
    }

    private fun copyExtractorSamples(
        extractor: MediaExtractor,
        dstTrack: Int,
        muxer: MediaMuxer,
        buf: ByteBuffer,
        info: MediaCodec.BufferInfo
    ) {
        while (true) {
            val sz = extractor.readSampleData(buf, 0)
            if (sz < 0) break
            info.offset = 0
            info.size = sz
            info.presentationTimeUs = extractor.sampleTime
            val sampleFlags = extractor.sampleFlags
            var codecFlags = 0
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
            }
            info.flags = codecFlags
            muxer.writeSampleData(dstTrack, buf, info)
            extractor.advance()
        }
    }

    private fun prepareCoverArtJpeg(thumbnailUrl: String, destFile: File, headers: Map<String, String> = emptyMap()): Pair<Int, Int>? {
        return try {
            val rawBytes: ByteArray = if (thumbnailUrl.startsWith("data:image/", ignoreCase = true)) {
                val b64 = thumbnailUrl.substringAfter("base64,", "")
                if (b64.isBlank()) return null
                Base64.decode(b64, Base64.DEFAULT)
            } else if (StreamPicker.isHttpUrl(thumbnailUrl)) {
                val rb = Request.Builder().url(thumbnailUrl).get()
                sanitizeDownloadHeaders(headers, thumbnailUrl).forEach { (k, v) -> rb.header(k, v) }
                downloadHttpClient.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    resp.body?.bytes() ?: return null
                }
            } else {
                return null
            }

            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
            val maxDim = 960
            val finalBmp = if (bmp.width > maxDim || bmp.height > maxDim) {
                val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
                val targetW = (bmp.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (bmp.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bmp, targetW, targetH, true).also {
                    if (it !== bmp) bmp.recycle()
                }
            } else {
                bmp
            }

            val baos = ByteArrayOutputStream()
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, baos)
            val w = finalBmp.width
            val h = finalBmp.height
            finalBmp.recycle()
            destFile.writeBytes(baos.toByteArray())
            w to h
        } catch (_: Throwable) {
            null
        }
    }

    private fun persistOutputFile(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        saveTarget: String,
        customTreeUri: String?,
        isAudio: Boolean
    ): Pair<String, String> {
        if (saveTarget == "custom" && !customTreeUri.isNullOrBlank()) {
            val treeUri = Uri.parse(customTreeUri)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
            val baseWithoutExt = fileName.substringBeforeLast('.')
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                baseWithoutExt
            ) ?: throw IllegalStateException("Cannot write into chosen custom folder. Pick folder again.")

            context.contentResolver.openOutputStream(createdUri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            } ?: throw IllegalStateException("Failed to open destination folder stream.")

            val label = treeDocId.substringAfter(':').ifBlank { "Custom Folder" }
            return label to createdUri.toString()
        }

        val (collection, relDir, pendingKey, nameKey, mimeKey, pathKey) = when (saveTarget) {
            "downloads" -> MediaStoreTarget(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${Environment.DIRECTORY_DOWNLOADS}/YPlay",
                MediaStore.Downloads.IS_PENDING,
                MediaStore.Downloads.DISPLAY_NAME,
                MediaStore.Downloads.MIME_TYPE,
                MediaStore.Downloads.RELATIVE_PATH
            )

            "movies" -> MediaStoreTarget(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "${Environment.DIRECTORY_MOVIES}/YPlay",
                MediaStore.Video.Media.IS_PENDING,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.RELATIVE_PATH
            )

            else -> if (isAudio) {
                MediaStoreTarget(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MUSIC}/YPlay",
                    MediaStore.Audio.Media.IS_PENDING,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.MIME_TYPE,
                    MediaStore.Audio.Media.RELATIVE_PATH
                )
            } else {
                MediaStoreTarget(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "${Environment.DIRECTORY_MOVIES}/YPlay",
                    MediaStore.Video.Media.IS_PENDING,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.MIME_TYPE,
                    MediaStore.Video.Media.RELATIVE_PATH
                )
            }
        }

        val values = ContentValues().apply {
            put(nameKey, fileName)
            put(mimeKey, mimeType)
            put(pathKey, relDir)
            put(pendingKey, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("MediaStore insert failed for $relDir")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            } ?: run {
                resolver.delete(uri, null, null)
                throw IllegalStateException("Could not write to $relDir")
            }

            values.clear()
            values.put(pendingKey, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }

        return relDir to uri.toString()
    }

    private data class MediaStoreTarget(
        val collection: Uri,
        val relativeDir: String,
        val pendingKey: String,
        val nameKey: String,
        val mimeKey: String,
        val pathKey: String
    )
}
