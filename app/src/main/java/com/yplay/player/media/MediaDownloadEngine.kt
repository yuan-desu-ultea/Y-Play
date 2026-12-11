package com.yplay.player.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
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
    val metadataArtist: String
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
    val error: String = ""
)

object MediaDownloadHelpers {

    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\r\n\t]+""")

    fun sanitizeFileName(rawName: String, fallback: String = "YPlay_Media"): String {
        val cleaned = rawName
            .replace(INVALID_FILENAME_CHARS, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .trim()
        return cleaned.take(80).ifBlank { fallback }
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
        val hasSeparateCoverInput = (fmt == "mp3" || fmt == "m4a") && !coverJpegPath.isNullOrBlank()
        if (hasSeparateCoverInput) {
            cmd += "-i"
            cmd += coverJpegPath!!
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
                // m4a / AAC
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
    private val ffmpegInitialized = AtomicBoolean(false)
    private val ffmpegLock = Any()

    fun ensureFFmpegReady(context: Context): Boolean {
        if (ffmpegInitialized.get()) return true
        synchronized(ffmpegLock) {
            if (ffmpegInitialized.get()) return true
            return try {
                FFmpeg.getInstance().init(context.applicationContext)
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

            onProgress("init", 5, "Preparing FFmpeg & download pipeline...")
            if (!ensureFFmpegReady(appCtx)) {
                return DownloadResult(
                    ok = false,
                    id = spec.id,
                    error = "Embedded FFmpeg binary could not initialize."
                )
            }

            val outputTempFile = File(workDir, "output.$outExt")

            if (isAudio) {
                val srcAudioUrl = spec.audioUrl?.takeIf { StreamPicker.isHttpUrl(it) }
                    ?: spec.videoUrl.takeIf { StreamPicker.isHttpUrl(it) }
                    ?: return DownloadResult(ok = false, id = spec.id, error = "No downloadable audio URL.")

                onProgress("fetch", 15, "Downloading audio track...")
                val audioInputArg = if (spec.isHls && srcAudioUrl.contains(".m3u8", true)) {
                    srcAudioUrl
                } else {
                    val tempAud = File(workDir, "in_audio.bin")
                    downloadUrlToFile(srcAudioUrl, tempAud) { dlPct ->
                        onProgress("fetch", 15 + (dlPct * 0.45).toInt(), "Downloading audio (${dlPct}%)...")
                    }
                    tempAud.absolutePath
                }

                var coverPath: String? = null
                var oggCoverBase64: String? = null
                if (spec.embedCover && !spec.thumbnailUrl.isNullOrBlank()) {
                    onProgress("cover", 62, "Preparing cover artwork...")
                    val coverFile = File(workDir, "cover.jpg")
                    val dims = prepareCoverArtJpeg(spec.thumbnailUrl, coverFile)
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

                onProgress("encode", 72, "Encoding ${outExt.uppercase()} (${spec.audioBitrateKbps} kbps)...")
                val ffmpegBin = resolveFfmpegBinary(appCtx)
                val args = MediaDownloadHelpers.buildAudioFfmpegArgs(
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
                runFfmpeg(appCtx, args)
            } else {
                val vUrl = spec.videoUrl.takeIf { StreamPicker.isHttpUrl(it) }
                    ?: return DownloadResult(ok = false, id = spec.id, error = "No downloadable video URL.")
                val pairedAudioUrl = spec.audioUrl?.takeIf { StreamPicker.isHttpUrl(it) }
                val ffmpegBin = resolveFfmpegBinary(appCtx)

                if (spec.isHls || vUrl.contains(".m3u8", true)) {
                    onProgress("fetch", 25, "Capturing & muxing HLS video stream...")
                    val hlsArgs = listOf(
                        ffmpegBin, "-y",
                        "-i", vUrl,
                        "-c", "copy",
                        "-bsf:a", "aac_adtstoasc",
                        "-movflags", "+faststart",
                        outputTempFile.absolutePath
                    )
                    try {
                        runFfmpeg(appCtx, hlsArgs)
                    } catch (_: Throwable) {
                        runFfmpeg(
                            appCtx,
                            listOf(
                                ffmpegBin, "-y",
                                "-i", vUrl,
                                "-c:v", "copy",
                                "-c:a", "aac",
                                "-movflags", "+faststart",
                                outputTempFile.absolutePath
                            )
                        )
                    }
                } else if (!pairedAudioUrl.isNullOrBlank()) {
                    onProgress("fetch", 15, "Downloading HD video track...")
                    val tempVid = File(workDir, "in_video.bin")
                    downloadUrlToFile(vUrl, tempVid) { p ->
                        onProgress("fetch", 15 + (p * 0.40).toInt(), "Downloading video (${p}%)...")
                    }

                    onProgress("fetch", 58, "Downloading audio track...")
                    val tempAud = File(workDir, "in_audio.bin")
                    downloadUrlToFile(pairedAudioUrl, tempAud) { p ->
                        onProgress("fetch", 58 + (p * 0.20).toInt(), "Downloading audio (${p}%)...")
                    }

                    onProgress("mux", 82, "Muxing HD video & audio into MP4...")
                    val fastCopyArgs = listOf(
                        ffmpegBin, "-y",
                        "-i", tempVid.absolutePath,
                        "-i", tempAud.absolutePath,
                        "-map", "0:v:0",
                        "-map", "1:a:0",
                        "-c:v", "copy",
                        "-c:a", "copy",
                        "-shortest",
                        "-movflags", "+faststart",
                        outputTempFile.absolutePath
                    )
                    try {
                        runFfmpeg(appCtx, fastCopyArgs)
                    } catch (_: Throwable) {
                        // Fallback if source audio is WebM/Opus inside MP4 container
                        runFfmpeg(
                            appCtx,
                            listOf(
                                ffmpegBin, "-y",
                                "-i", tempVid.absolutePath,
                                "-i", tempAud.absolutePath,
                                "-map", "0:v:0",
                                "-map", "1:a:0",
                                "-c:v", "copy",
                                "-c:a", "aac",
                                "-b:a", "192k",
                                "-shortest",
                                "-movflags", "+faststart",
                                outputTempFile.absolutePath
                            )
                        )
                    }
                } else {
                    onProgress("fetch", 20, "Downloading video stream...")
                    val tempVid = File(workDir, "in_video.bin")
                    downloadUrlToFile(vUrl, tempVid) { p ->
                        onProgress("fetch", 20 + (p * 0.65).toInt(), "Downloading video (${p}%)...")
                    }
                    onProgress("mux", 88, "Optimizing MP4 metadata...")
                    try {
                        runFfmpeg(
                            appCtx,
                            listOf(
                                ffmpegBin, "-y",
                                "-i", tempVid.absolutePath,
                                "-c", "copy",
                                "-movflags", "+faststart",
                                outputTempFile.absolutePath
                            )
                        )
                    } catch (_: Throwable) {
                        tempVid.copyTo(outputTempFile, overwrite = true)
                    }
                }
            }

            if (!outputTempFile.exists() || outputTempFile.length() == 0L) {
                return DownloadResult(
                    ok = false,
                    id = spec.id,
                    error = "Processed media file was empty."
                )
            }

            onProgress("save", 94, "Saving $finalFileName...")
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

    private fun resolveFfmpegBinary(context: Context): String {
        val bin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        check(bin.exists()) { "libffmpeg.so binary missing from nativeLibraryDir" }
        return bin.absolutePath
    }

    private fun runFfmpeg(context: Context, args: List<String>) {
        val ydlBase = File(context.noBackupFilesDir, "youtubedl-android")
        val ldPaths = listOf(
            File(ydlBase, "packages/ffmpeg/usr/lib").absolutePath,
            File(ydlBase, "packages/python/usr/lib").absolutePath,
            context.applicationInfo.nativeLibraryDir
        ).joinToString(":")

        val pb = ProcessBuilder(args)
        pb.redirectErrorStream(true)
        pb.environment()["LD_LIBRARY_PATH"] = ldPaths
        val process = pb.start()

        val logBuf = StringBuilder()
        process.inputStream.bufferedReader().use { reader ->
            var line = reader.readLine()
            while (line != null) {
                if (logBuf.length < 4096) {
                    logBuf.append(line).append('\n')
                }
                line = reader.readLine()
            }
        }
        val finished = process.waitFor(10, TimeUnit.MINUTES)
        if (!finished) {
            process.destroyForcibly()
            throw IllegalStateException("FFmpeg timed out during conversion.")
        }
        val exitCode = process.exitValue()
        if (exitCode != 0) {
            val tail = logBuf.toString().trim().takeLast(320)
            throw IllegalStateException("FFmpeg failed (exit $exitCode): $tail")
        }
    }

    private fun downloadUrlToFile(
        url: String,
        destFile: File,
        onPercent: (Int) -> Unit
    ) {
        val req = Request.Builder().url(url).get().build()
        SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} while downloading stream.")
            }
            val body = resp.body ?: throw IllegalStateException("Empty stream body.")
            val total = body.contentLength()
            var written = 0L
            var lastPct = -1
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        written += read
                        if (total > 0L) {
                            val pct = ((written * 100L) / total).toInt().coerceIn(0, 100)
                            if (pct >= lastPct + 5 || pct == 100) {
                                lastPct = pct
                                onPercent(pct)
                            }
                        }
                    }
                    out.flush()
                }
            }
        }
    }

    private fun prepareCoverArtJpeg(thumbnailUrl: String, destFile: File): Pair<Int, Int>? {
        return try {
            val rawBytes: ByteArray = if (thumbnailUrl.startsWith("data:image/", ignoreCase = true)) {
                val b64 = thumbnailUrl.substringAfter("base64,", "")
                if (b64.isBlank()) return null
                Base64.decode(b64, Base64.DEFAULT)
            } else if (StreamPicker.isHttpUrl(thumbnailUrl)) {
                val req = Request.Builder().url(thumbnailUrl).get().build()
                SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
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
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                fileName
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
