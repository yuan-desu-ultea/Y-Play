package com.yplay.player.media

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class DeviceVideoEntry(
    val id: String,
    val mediaStoreId: Long?,
    val uri: Uri,
    val title: String,
    val channel: String,
    val dateLabel: String,
    val durationSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int
)

/**
 * Discovers device videos via MediaStore (API 31+) and SAF picked URIs,
 * generating compact cached thumbnails for the local loopback media server.
 */
object DeviceMediaScanner {
    private val safEntries = ConcurrentHashMap<String, DeviceVideoEntry>()
    private val mediaStoreMap = ConcurrentHashMap<Long, DeviceVideoEntry>()
    private val thumbCache = ConcurrentHashMap<String, ByteArray>()

    fun registerSafUri(context: Context, uri: Uri): DeviceVideoEntry? {
        val meta = readOpenableMeta(context, uri)
        val name = meta.first
        val size = meta.second
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = context.contentResolver.getType(uri) ?: ""
        val isMedia = mime.startsWith("video/") || mime.startsWith("audio/") ||
            ext in setOf("mp4", "webm", "mkv", "mov", "m4v", "avi", "ogg", "mp3", "m4a", "opus", "aac", "flac")
        if (!isMedia) return null

        // Persist permission if provider supports it; otherwise copy transient ContentProvider streams
        // (such as WhatsApp MediaProvider) into bounded private cache so grants never expire mid-playback.
        val hasPersistableGrant = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            true
        }.getOrDefault(false) && !uri.authority.orEmpty().contains("whatsapp", ignoreCase = true)

        val effectiveUri = if (hasPersistableGrant) {
            uri
        } else {
            copyTransientUriToPrivateCache(context, uri, ext.ifBlank { if (mime.startsWith("audio/")) "m4a" else "mp4" }) ?: uri
        }

        val durationMs = extractDurationMs(context, effectiveUri)
        val token = "saf_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val mbText = String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024.0))
        val entry = DeviceVideoEntry(
            id = token,
            mediaStoreId = null,
            uri = effectiveUri,
            title = name.substringBeforeLast('.').ifBlank { "Device Media" },
            channel = "Device • $mbText",
            dateLabel = "On device",
            durationSec = (durationMs / 1000L).coerceAtLeast(0L),
            sizeBytes = size,
            width = 0,
            height = 0
        )
        safEntries[token] = entry
        return entry
    }

    private fun copyTransientUriToPrivateCache(context: Context, uri: Uri, ext: String): Uri? {
        return runCatching {
            val dir = java.io.File(context.cacheDir, "shared_media").apply { mkdirs() }
            pruneSharedMediaCache(dir, maxBytes = 150L * 1024L * 1024L)
            val safeExt = ext.filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
            val dest = java.io.File(dir, "shared_${UUID.randomUUID().toString().replace("-", "").take(12)}.$safeExt")
            context.contentResolver.openInputStream(uri)?.use { input ->
                java.io.FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    val maxFileBytes = 250L * 1024L * 1024L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxFileBytes) {
                            dest.delete()
                            return null
                        }
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            } ?: return null
            if (dest.length() <= 0L) {
                dest.delete()
                return null
            }
            Uri.fromFile(dest)
        }.getOrNull()
    }

    private fun pruneSharedMediaCache(dir: java.io.File, maxBytes: Long) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        var total = 0L
        for (f in files) {
            if (f.lastModified() < cutoff) {
                f.delete()
            } else {
                total += f.length()
            }
        }
        if (total <= maxBytes) return
        for (f in files) {
            if (!f.exists()) continue
            val len = f.length()
            if (f.delete()) {
                total -= len
                if (total <= maxBytes) break
            }
        }
    }

    fun findByLocalId(idParam: String): DeviceVideoEntry? {
        safEntries[idParam]?.let { return it }
        val rawNum = idParam.removePrefix("ms_").toLongOrNull() ?: return null
        return mediaStoreMap[rawNum]
    }

    fun scanAllVideos(context: Context): List<DeviceVideoEntry> {
        val result = ArrayList<DeviceVideoEntry>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val df = SimpleDateFormat("MMM d", Locale.US)

        try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                mediaStoreMap.clear()
                while (cursor.moveToNext()) {
                    val msId = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol) ?: ""
                    val rawTitle = cursor.getString(titleCol) ?: displayName
                    val title = displayName.substringBeforeLast('.').ifBlank { rawTitle.ifBlank { "Video #$msId" } }
                    val durMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val modifiedSec = cursor.getLong(dateCol).coerceAtLeast(0L)
                    val folder = cursor.getString(bucketCol)?.ifBlank { null } ?: "Device"
                    val mbText = String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, msId)
                    val dateLabel = if (modifiedSec > 0L) df.format(Date(modifiedSec * 1000L)) else "On device"

                    val entry = DeviceVideoEntry(
                        id = "ms_$msId",
                        mediaStoreId = msId,
                        uri = uri,
                        title = title,
                        channel = "$folder • $mbText",
                        dateLabel = dateLabel,
                        durationSec = durMs / 1000L,
                        sizeBytes = sizeBytes,
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol)
                    )
                    mediaStoreMap[msId] = entry
                    result.add(entry)
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet; user can still open files via SAF picker
        } catch (_: Exception) {
        }

        // Put user-picked SAF entries first if not duplicated
        val combined = ArrayList<DeviceVideoEntry>(safEntries.size + result.size)
        combined.addAll(safEntries.values.sortedByDescending { it.id })
        combined.addAll(result)
        return combined
    }

    fun getThumbCacheStats(): Pair<Int, Long> {
        val count = thumbCache.size
        val bytes = thumbCache.values.sumOf { it.size.toLong() }
        return count to bytes
    }

    fun clearThumbCache() {
        thumbCache.clear()
    }

    fun loadThumbnailJpeg(context: Context, idParam: String): ByteArray? {
        thumbCache[idParam]?.let { return it }
        val entry = findByLocalId(idParam) ?: return null
        val bmp: Bitmap? = try {
            context.contentResolver.loadThumbnail(entry.uri, Size(320, 180), null)
        } catch (_: Exception) {
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, entry.uri)
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                retriever.release()
                frame
            } catch (_: Exception) {
                null
            }
        }
        if (bmp == null) return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
        val bytes = out.toByteArray()
        if (thumbCache.size > 160) thumbCache.clear()
        thumbCache[idParam] = bytes
        return bytes
    }

    private fun readOpenableMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
        var size = 0L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) c.getString(nIdx)?.let { name = it }
                    if (sIdx >= 0) size = c.getLong(sIdx).coerceAtLeast(0L)
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }

    private fun extractDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}
