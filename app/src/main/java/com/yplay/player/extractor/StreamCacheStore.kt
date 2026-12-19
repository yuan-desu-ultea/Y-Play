package com.yplay.player.extractor

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

data class StreamCacheStats(
    val entryCount: Int,
    val diskBytes: Long,
    val ttlMs: Long,
    val maxEntries: Int
)

/**
 * Persistent disk cache for resolved stream payloads inside Android's cacheDir.
 * Uses pure Java I/O so it runs identically in Android runtime and JVM unit tests.
 */
class StreamCacheStore(
    private val cacheDir: File,
    private val ttlMs: Long = 20L * 60L * 1000L,
    private val maxEntries: Int = 64
) {

    @Volatile
    private var runtimeTtlMs: Long = ttlMs

    @Volatile
    private var runtimeMaxEntries: Int = maxEntries

    @Synchronized
    fun updateConfig(ttlMs: Long, maxEntries: Int) {
        runtimeTtlMs = ttlMs.coerceAtLeast(60_000L)
        runtimeMaxEntries = maxEntries.coerceIn(8, 256)
        pruneOverflow()
    }

    @Synchronized
    fun getStats(): StreamCacheStats {
        val files = if (cacheDir.isDirectory) {
            cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".bin") } ?: emptyArray()
        } else {
            emptyArray()
        }
        return StreamCacheStats(
            entryCount = files.size,
            diskBytes = files.sumOf { it.length() },
            ttlMs = runtimeTtlMs,
            maxEntries = runtimeMaxEntries
        )
    }

    @Synchronized
    fun get(cacheKey: String, nowMs: Long = System.currentTimeMillis()): ResolvedStreamPayload? {
        val file = fileForKey(cacheKey)
        if (!file.isFile) return null
        val payload = runCatching { decodePayload(file.readBytes()) }.getOrNull()
        if (payload == null) {
            runCatching { file.delete() }
            return null
        }
        if ((nowMs - payload.resolvedAtMs) >= runtimeTtlMs || (nowMs - payload.resolvedAtMs) < 0L) {
            runCatching { file.delete() }
            return null
        }
        runCatching { file.setLastModified(nowMs) }
        return payload
    }

    @Synchronized
    fun put(cacheKey: String, payload: ResolvedStreamPayload) {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val bytes = encodePayload(cacheKey, payload)
        val target = fileForKey(cacheKey)
        val tmp = File(cacheDir, "${target.name}.tmp")
        runCatching {
            tmp.writeBytes(bytes)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            pruneOverflow()
        }.onFailure {
            runCatching { tmp.delete() }
        }
    }

    @Synchronized
    fun invalidateByUrl(url: String) {
        if (!cacheDir.isDirectory) return
        val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".bin") } ?: return
        for (f in files) {
            val payload = runCatching { decodePayload(f.readBytes()) }.getOrNull()
            if (payload == null || payload.sourceUrl == url) {
                runCatching { f.delete() }
            }
        }
    }

    @Synchronized
    fun clear() {
        if (!cacheDir.isDirectory) return
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun pruneOverflow() {
        val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".bin") } ?: return
        if (files.size <= runtimeMaxEntries) return
        val sorted = files.sortedBy { it.lastModified() }
        val toRemove = sorted.size - runtimeMaxEntries
        for (i in 0 until toRemove) {
            runCatching { sorted[i].delete() }
        }
    }

    private fun fileForKey(key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format("%02x", b))
            }
        }
        return File(cacheDir, "$hex.bin")
    }

    private fun encodePayload(cacheKey: String, p: ResolvedStreamPayload): ByteArray {
        val baos = ByteArrayOutputStream(2048)
        DataOutputStream(baos).use { out ->
            out.writeInt(FORMAT_VERSION)
            out.writeUTF(cacheKey)
            out.writeUTF(p.sourceUrl)
            out.writeUTF(p.title)
            out.writeUTF(p.uploader)
            out.writeLong(p.duration)
            out.writeUTF(p.thumbnail)
            out.writeUTF(p.extractor)
            out.writeInt(p.defaultQualityIndex)
            out.writeLong(p.resolvedAtMs)
            out.writeBoolean(p.isLive)

            out.writeInt(p.qualities.size)
            for (q in p.qualities) {
                out.writeUTF(q.id)
                out.writeUTF(q.label)
                out.writeInt(q.height)
                out.writeUTF(q.type)
                out.writeUTF(q.ext)
                out.writeUTF(q.url)
                out.writeBoolean(q.audioUrl != null)
                if (q.audioUrl != null) out.writeUTF(q.audioUrl)
                out.writeBoolean(q.hasAudio)
                out.writeInt(q.fps)
                out.writeUTF(q.codec)
                writeHeaders(out, q.headers)
            }

            out.writeInt(p.audioTracks.size)
            for (a in p.audioTracks) {
                out.writeUTF(a.id)
                out.writeUTF(a.label)
                out.writeUTF(a.ext)
                out.writeInt(a.bitrateKbps)
                out.writeUTF(a.codec)
                out.writeUTF(a.trackName)
                out.writeUTF(a.locale)
                out.writeUTF(a.url)
                writeHeaders(out, a.headers)
            }

            out.writeBoolean(p.subtitle != null)
            p.subtitle?.let { sub ->
                out.writeUTF(sub.lang)
                out.writeUTF(sub.ext)
                out.writeUTF(sub.url)
                out.writeBoolean(sub.autoGenerated)
                out.writeUTF(sub.label)
                writeHeaders(out, sub.headers)
            }
            out.writeInt(p.availableSubtitles.size)
            for (sub in p.availableSubtitles) {
                out.writeUTF(sub.lang)
                out.writeUTF(sub.ext)
                out.writeUTF(sub.url)
                out.writeBoolean(sub.autoGenerated)
                out.writeUTF(sub.label)
                writeHeaders(out, sub.headers)
            }
        }
        return baos.toByteArray()
    }

    private fun decodePayload(bytes: ByteArray): ResolvedStreamPayload? {
        DataInputStream(ByteArrayInputStream(bytes)).use { inp ->
            val ver = inp.readInt()
            if (ver != FORMAT_VERSION) return null
            inp.readUTF() // cacheKey
            val sourceUrl = inp.readUTF()
            val title = inp.readUTF()
            val uploader = inp.readUTF()
            val duration = inp.readLong()
            val thumbnail = inp.readUTF()
            val extractor = inp.readUTF()
            val defaultQualityIndex = inp.readInt()
            val resolvedAtMs = inp.readLong()
            val isLive = inp.readBoolean()

            val qCount = inp.readInt().coerceIn(0, 128)
            val qualities = ArrayList<QualityChoice>(qCount)
            for (i in 0 until qCount) {
                val id = inp.readUTF()
                val label = inp.readUTF()
                val height = inp.readInt()
                val type = inp.readUTF()
                val ext = inp.readUTF()
                val url = inp.readUTF()
                val hasAudUrl = inp.readBoolean()
                val audioUrl = if (hasAudUrl) inp.readUTF() else null
                val hasAudio = inp.readBoolean()
                val fps = inp.readInt()
                val codec = inp.readUTF()
                val headers = readHeaders(inp)
                qualities += QualityChoice(
                    id = id,
                    label = label,
                    height = height,
                    type = type,
                    ext = ext,
                    url = url,
                    audioUrl = audioUrl,
                    hasAudio = hasAudio,
                    headers = headers,
                    fps = fps,
                    codec = codec
                )
            }

            val aCount = inp.readInt().coerceIn(0, 128)
            val audioTracks = ArrayList<AudioChoice>(aCount)
            for (i in 0 until aCount) {
                val id = inp.readUTF()
                val label = inp.readUTF()
                val ext = inp.readUTF()
                val bitrateKbps = inp.readInt()
                val codec = inp.readUTF()
                val trackName = inp.readUTF()
                val locale = inp.readUTF()
                val url = inp.readUTF()
                val headers = readHeaders(inp)
                audioTracks += AudioChoice(
                    id = id,
                    label = label,
                    ext = ext,
                    bitrateKbps = bitrateKbps,
                    codec = codec,
                    trackName = trackName,
                    locale = locale,
                    url = url,
                    headers = headers
                )
            }

            val hasSub = inp.readBoolean()
            val subtitle = if (hasSub) {
                val lang = inp.readUTF()
                val ext = inp.readUTF()
                val url = inp.readUTF()
                val autoGen = inp.readBoolean()
                val label = inp.readUTF()
                val headers = readHeaders(inp)
                SubtitleChoice(lang = lang, ext = ext, url = url, headers = headers, autoGenerated = autoGen, label = label)
            } else {
                null
            }
            val subCount = inp.readInt().coerceIn(0, 64)
            val availableSubtitles = ArrayList<SubtitleChoice>(subCount)
            for (i in 0 until subCount) {
                val lang = inp.readUTF()
                val ext = inp.readUTF()
                val url = inp.readUTF()
                val autoGen = inp.readBoolean()
                val label = inp.readUTF()
                val headers = readHeaders(inp)
                availableSubtitles += SubtitleChoice(lang = lang, ext = ext, url = url, headers = headers, autoGenerated = autoGen, label = label)
            }

            return ResolvedStreamPayload(
                sourceUrl = sourceUrl,
                title = title,
                uploader = uploader,
                duration = duration,
                thumbnail = thumbnail,
                extractor = extractor,
                qualities = qualities,
                defaultQualityIndex = defaultQualityIndex,
                audioTracks = audioTracks,
                subtitle = subtitle,
                availableSubtitles = availableSubtitles,
                resolvedAtMs = resolvedAtMs,
                isLive = isLive
            )
        }
    }

    private fun writeHeaders(out: DataOutputStream, headers: Map<String, String>) {
        out.writeInt(headers.size)
        for ((k, v) in headers) {
            out.writeUTF(k)
            out.writeUTF(v)
        }
    }

    private fun readHeaders(inp: DataInputStream): Map<String, String> {
        val count = inp.readInt().coerceIn(0, 64)
        val map = LinkedHashMap<String, String>(count)
        for (i in 0 until count) {
            val k = inp.readUTF()
            val v = inp.readUTF()
            map[k] = v
        }
        return map
    }

    companion object {
        // Bumped to 4 to automatically invalidate pre-fix poisoned cache entries.
        private const val FORMAT_VERSION = 4
    }
}
