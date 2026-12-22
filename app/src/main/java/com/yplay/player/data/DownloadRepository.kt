package com.yplay.player.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import com.yplay.player.R
import com.yplay.player.YPlayApplication
import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.extractor.StreamResolver
import com.yplay.player.media.DownloadRequestSpec
import com.yplay.player.media.DownloadResult
import com.yplay.player.media.MediaDownloadEngine
import com.yplay.player.ui.icons.DownloadMorphPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class DownloadJobState(
    val id: String,
    val title: String,
    val mode: String,
    val format: String,
    val phase: DownloadMorphPhase,
    val progressPct: Int,
    val statusText: String,
    val outputName: String = "",
    val outputFolder: String = "",
    val savedUri: String = "",
    val thumbUrl: String = "",
    val sourceUrl: String = "",
    val bitrateKbps: Int = 0,
    val fileSizeBytes: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val errorText: String = ""
) {
    val morphFraction: Float
        get() = when (phase) {
            DownloadMorphPhase.READY -> 0f
            DownloadMorphPhase.DOWNLOADING -> if (progressPct < 0) -1f else (progressPct / 100f).coerceIn(0f, 1f)
            DownloadMorphPhase.DONE -> 1f
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadRepository private constructor(private val appContext: Context) {

    // Dedicated bounded download pool so startup/extractor background tasks never stall downloads
    private val dlDispatcher = Dispatchers.IO.limitedParallelism(3)
    private val scope = CoroutineScope(SupervisorJob() + dlDispatcher)
    private val _jobs = MutableStateFlow<List<DownloadJobState>>(emptyList())
    val jobs: StateFlow<List<DownloadJobState>> = _jobs.asStateFlow()

    private val runningJobs = ConcurrentHashMap<String, Job>()
    private val storedSpecs = ConcurrentHashMap<String, DownloadRequestSpec>()
    private val storeFile = File(appContext.filesDir, "yplay_downloads.json")

    @Volatile
    private var maxConcurrentCached = 2

    @Volatile
    private var semaphore = Semaphore(2)

    init {
        loadPersistedJobs()
    }

    fun jobForMedia(id: String): DownloadJobState? = _jobs.value.firstOrNull { it.id == id }

    fun enqueue(
        spec: DownloadRequestSpec,
        sourceUrl: String = spec.videoUrl
    ): DownloadJobState {
        storedSpecs[spec.id] = spec
        runningJobs.remove(spec.id)?.cancel()

        val settings = SettingsStore.get(appContext).current
        val existingCreated = _jobs.value.firstOrNull { it.id == spec.id }?.createdAtMs ?: System.currentTimeMillis()
        val thumb = spec.thumbnailUrl.orEmpty()

        if (settings.downloadWifiOnly && !isUnmeteredWifi()) {
            val blocked = DownloadJobState(
                id = spec.id,
                title = spec.metadataTitle,
                mode = spec.mode,
                format = spec.format,
                phase = DownloadMorphPhase.READY,
                progressPct = 0,
                statusText = "Waiting for Wi-Fi (Wi-Fi only rule enabled)",
                thumbUrl = thumb,
                sourceUrl = sourceUrl,
                bitrateKbps = if (spec.mode == "audio") spec.audioBitrateKbps else 0,
                createdAtMs = existingCreated,
                errorText = "Connect to Wi-Fi or turn off 'Wi-Fi only' in Download settings."
            )
            upsertJob(blocked, persist = true)
            return blocked
        }

        if (maxConcurrentCached != settings.simultaneousDownloads.coerceIn(1, 3)) {
            maxConcurrentCached = settings.simultaneousDownloads.coerceIn(1, 3)
            semaphore = Semaphore(maxConcurrentCached)
        }

        val queued = DownloadJobState(
            id = spec.id,
            title = spec.metadataTitle,
            mode = spec.mode,
            format = spec.format,
            phase = DownloadMorphPhase.DOWNLOADING,
            progressPct = 0,
            statusText = "Queued...",
            thumbUrl = thumb,
            sourceUrl = sourceUrl,
            bitrateKbps = if (spec.mode == "audio") spec.audioBitrateKbps else 0,
            createdAtMs = existingCreated
        )
        upsertJob(queued, persist = true)

        val job = scope.launch {
            try {
                val jobCtx = currentCoroutineContext()
                semaphore.withPermit {
                    val progressCb: (String, Int, String) -> Unit = { _, pct, msg ->
                        upsertJob(
                            DownloadJobState(
                                id = spec.id,
                                title = spec.metadataTitle,
                                mode = spec.mode,
                                format = spec.format,
                                phase = DownloadMorphPhase.DOWNLOADING,
                                progressPct = pct.coerceIn(0, 100),
                                statusText = msg,
                                thumbUrl = thumb,
                                sourceUrl = sourceUrl,
                                bitrateKbps = if (spec.mode == "audio") spec.audioBitrateKbps else 0,
                                createdAtMs = existingCreated
                            ),
                            persist = false
                        )
                    }
                    var activeSpec = spec
                    var res: DownloadResult = MediaDownloadEngine.executeDownload(
                        context = appContext,
                        spec = activeSpec,
                        isCancelled = { !jobCtx.isActive },
                        onProgress = progressCb
                    )
                    if (!res.ok && res.expiredHttpStatus in setOf(403, 410) &&
                        StreamPicker.isHttpUrl(sourceUrl) && jobCtx.isActive
                    ) {
                        progressCb("refresh", 4, "Refreshing expired stream link...")
                        val refreshed = refreshExpiredSpec(activeSpec, sourceUrl, settings)
                        if (refreshed != null && jobCtx.isActive) {
                            activeSpec = refreshed
                            storedSpecs[spec.id] = refreshed
                            res = MediaDownloadEngine.executeDownload(
                                context = appContext,
                                spec = activeSpec,
                                isCancelled = { !jobCtx.isActive },
                                onProgress = progressCb
                            )
                        }
                    }
                    if (res.ok) {
                        val doneState = DownloadJobState(
                            id = spec.id,
                            title = spec.metadataTitle,
                            mode = spec.mode,
                            format = res.format.ifBlank { spec.format },
                            phase = DownloadMorphPhase.DONE,
                            progressPct = 100,
                            statusText = "Saved to ${res.folder}",
                            outputName = res.name,
                            outputFolder = res.folder,
                            savedUri = res.savedUri,
                            thumbUrl = thumb,
                            sourceUrl = sourceUrl,
                            bitrateKbps = if (spec.mode == "audio") spec.audioBitrateKbps else 0,
                            fileSizeBytes = res.fileSizeBytes,
                            createdAtMs = existingCreated
                        )
                        upsertJob(doneState, persist = true)
                        if (SettingsStore.get(appContext).current.notifDownloads) {
                            postDownloadCompleteNotification(spec.metadataTitle, res.name, res.folder)
                        }
                    } else {
                        val failReason = res.error.ifBlank { "Unable to save file" }
                        DiagnosticsManager.get(appContext).recordFeatureFailure(
                            area = "Downloads",
                            summary = failReason,
                            detail = "${spec.mode}/${spec.format} title=${spec.metadataTitle}"
                        )
                        upsertJob(
                            DownloadJobState(
                                id = spec.id,
                                title = spec.metadataTitle,
                                mode = spec.mode,
                                format = spec.format,
                                phase = DownloadMorphPhase.READY,
                                progressPct = 0,
                                statusText = "Download failed",
                                thumbUrl = thumb,
                                sourceUrl = sourceUrl,
                                bitrateKbps = if (spec.mode == "audio") spec.audioBitrateKbps else 0,
                                createdAtMs = existingCreated,
                                errorText = failReason
                            ),
                            persist = true
                        )
                    }
                }
            } catch (_: CancellationException) {
                val cur = _jobs.value.firstOrNull { it.id == spec.id }
                if (cur != null && cur.phase == DownloadMorphPhase.DOWNLOADING) {
                    upsertJob(
                        cur.copy(
                            phase = DownloadMorphPhase.READY,
                            progressPct = 0,
                            statusText = "Download cancelled",
                            errorText = "Cancelled"
                        ),
                        persist = true
                    )
                }
            } finally {
                runningJobs.remove(spec.id)
            }
        }
        runningJobs[spec.id] = job
        return queued
    }

    fun cancelJob(id: String) {
        runningJobs.remove(id)?.cancel()
        val cur = _jobs.value.firstOrNull { it.id == id } ?: return
        upsertJob(
            cur.copy(
                phase = DownloadMorphPhase.READY,
                progressPct = 0,
                statusText = "Download cancelled",
                errorText = "Cancelled"
            ),
            persist = true
        )
    }

    fun retryJob(id: String): Boolean {
        val spec = storedSpecs[id] ?: return false
        val src = _jobs.value.firstOrNull { it.id == id }?.sourceUrl?.ifBlank { spec.videoUrl } ?: spec.videoUrl
        enqueue(spec, src)
        return true
    }

    fun removeJob(id: String, deleteSavedFile: Boolean = false) {
        runningJobs.remove(id)?.cancel()
        val removed = _jobs.value.firstOrNull { it.id == id }
        val savedUri = removed?.savedUri?.takeIf { it.isNotBlank() }
        if (deleteSavedFile && savedUri != null) {
            runCatching {
                appContext.contentResolver.delete(Uri.parse(savedUri), null, null)
            }
        }
        storedSpecs.remove(id)
        synchronized(this) {
            _jobs.value = _jobs.value.filterNot { it.id == id }
            persistLocked()
        }
    }

    fun clearCompleted() {
        synchronized(this) {
            _jobs.value = _jobs.value.filter { it.phase == DownloadMorphPhase.DOWNLOADING }
            persistLocked()
        }
    }

    private fun refreshExpiredSpec(
        oldSpec: DownloadRequestSpec,
        sourceUrl: String,
        settings: YPlaySettings
    ): DownloadRequestSpec? {
        return runCatching {
            val resolver = (appContext.applicationContext as? YPlayApplication)?.streamResolver
                ?: StreamResolver(appContext)
            val payload = resolver.resolve(
                rawUrl = sourceUrl,
                forceRefresh = true,
                serverMode = settings.serverMode,
                serverUrl = settings.customServerUrl
            )
            val matchedQ = payload.qualities.firstOrNull()
            val aTrack = payload.audioTracks.firstOrNull()
            val nextVideoUrl = matchedQ?.url ?: aTrack?.url ?: return@runCatching null
            val nextPairedAudio = matchedQ?.audioUrl?.takeIf { it.isNotBlank() }
                ?: if (matchedQ?.hasAudio == false) aTrack?.url else null
            val nextHdrs = matchedQ?.headers?.ifEmpty { null }
                ?: aTrack?.headers?.ifEmpty { null }
                ?: oldSpec.headers
            oldSpec.copy(
                videoUrl = nextVideoUrl,
                audioUrl = nextPairedAudio,
                isHls = matchedQ?.type == "hls",
                headers = nextHdrs,
                audioHeaders = aTrack?.headers?.ifEmpty { null } ?: nextHdrs,
                hasEmbeddedAudio = matchedQ?.hasAudio == true && nextPairedAudio == null
            )
        }.getOrNull()
    }

    @Synchronized
    private fun upsertJob(state: DownloadJobState, persist: Boolean) {
        val list = _jobs.value.toMutableList()
        val idx = list.indexOfFirst { it.id == state.id }
        if (idx >= 0) list[idx] = state else list.add(0, state)
        _jobs.value = list
        if (persist) persistLocked()
    }

    private fun loadPersistedJobs() {
        if (!storeFile.exists()) return
        runCatching {
            val raw = storeFile.readText()
            if (raw.isBlank()) return
            val arr = JSONArray(raw)
            val restored = ArrayList<DownloadJobState>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { continue }
                val phaseStr = obj.optString("phase", "READY")
                val phase = runCatching { DownloadMorphPhase.valueOf(phaseStr) }.getOrDefault(DownloadMorphPhase.READY)
                // Any interrupted in-progress download at cold launch transitions cleanly to failed/retryable.
                val effectivePhase = if (phase == DownloadMorphPhase.DOWNLOADING) DownloadMorphPhase.READY else phase
                val effectiveStatus = if (phase == DownloadMorphPhase.DOWNLOADING) {
                    "Interrupted before completion"
                } else {
                    obj.optString("statusText")
                }
                restored += DownloadJobState(
                    id = id,
                    title = obj.optString("title", "Media"),
                    mode = obj.optString("mode", "video"),
                    format = obj.optString("format", "mp4"),
                    phase = effectivePhase,
                    progressPct = if (effectivePhase == DownloadMorphPhase.DONE) 100 else 0,
                    statusText = effectiveStatus,
                    outputName = obj.optString("outputName"),
                    outputFolder = obj.optString("outputFolder"),
                    savedUri = obj.optString("savedUri"),
                    thumbUrl = obj.optString("thumbUrl"),
                    sourceUrl = obj.optString("sourceUrl"),
                    bitrateKbps = obj.optInt("bitrateKbps", 0),
                    fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                    errorText = obj.optString("errorText")
                )
            }
            _jobs.value = restored
        }.onFailure {
            Log.w(TAG, "Failed loading downloads history", it)
        }
    }

    private fun persistLocked() {
        runCatching {
            val arr = JSONArray()
            for (job in _jobs.value.take(120)) {
                arr.put(
                    JSONObject().apply {
                        put("id", job.id)
                        put("title", job.title)
                        put("mode", job.mode)
                        put("format", job.format)
                        put("phase", job.phase.name)
                        put("progressPct", job.progressPct)
                        put("statusText", job.statusText)
                        put("outputName", job.outputName)
                        put("outputFolder", job.outputFolder)
                        put("savedUri", job.savedUri)
                        put("thumbUrl", job.thumbUrl)
                        put("sourceUrl", job.sourceUrl)
                        put("bitrateKbps", job.bitrateKbps)
                        put("fileSizeBytes", job.fileSizeBytes)
                        put("createdAtMs", job.createdAtMs)
                        put("errorText", job.errorText)
                    }
                )
            }
            val tmp = File(appContext.filesDir, "yplay_downloads.json.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(storeFile)) {
                storeFile.writeText(arr.toString())
                tmp.delete()
            }
        }.onFailure {
            Log.w(TAG, "Failed persisting downloads history", it)
        }
    }

    private fun isUnmeteredWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun postDownloadCompleteNotification(title: String, fileName: String, folder: String) {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_DOWNLOADS,
                "Downloads",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(ch)
        }
        val n = NotificationCompat.Builder(appContext, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Saved: ${title.take(40)}")
            .setContentText("$fileName • $folder")
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(fileName.hashCode(), n) }
    }

    companion object {
        private const val TAG = "DownloadRepo"
        private const val CHANNEL_DOWNLOADS = "yplay_downloads"

        @Volatile
        private var instance: DownloadRepository? = null

        fun get(context: Context): DownloadRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: DownloadRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
