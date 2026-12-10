package com.yplay.player.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import com.yplay.player.R
import com.yplay.player.media.DownloadRequestSpec
import com.yplay.player.media.MediaDownloadEngine
import com.yplay.player.ui.icons.DownloadMorphPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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
    val errorText: String = ""
) {
    val morphFraction: Float
        get() = when (phase) {
            DownloadMorphPhase.READY -> 0f
            DownloadMorphPhase.DOWNLOADING -> if (progressPct < 0) -1f else (progressPct / 100f).coerceIn(0f, 1f)
            DownloadMorphPhase.DONE -> 1f
        }
}

class DownloadRepository private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _jobs = MutableStateFlow<List<DownloadJobState>>(emptyList())
    val jobs: StateFlow<List<DownloadJobState>> = _jobs.asStateFlow()

    @Volatile
    private var maxConcurrentCached = 2

    @Volatile
    private var semaphore = Semaphore(2)

    fun jobForMedia(id: String): DownloadJobState? = _jobs.value.firstOrNull { it.id == id }

    fun enqueue(spec: DownloadRequestSpec): DownloadJobState? {
        val settings = SettingsStore.get(appContext).current
        if (settings.downloadWifiOnly && !isUnmeteredWifi()) {
            val blocked = DownloadJobState(
                id = spec.id,
                title = spec.metadataTitle,
                mode = spec.mode,
                format = spec.format,
                phase = DownloadMorphPhase.READY,
                progressPct = 0,
                statusText = "Waiting for Wi-Fi (Wi-Fi only download rule active)",
                errorText = "Connect to Wi-Fi or turn off 'Wi-Fi only' in Download settings."
            )
            upsertJob(blocked)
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
            statusText = "Queued..."
        )
        upsertJob(queued)

        scope.launch {
            semaphore.withPermit {
                val res = MediaDownloadEngine.executeDownload(appContext, spec) { _, pct, msg ->
                    upsertJob(
                        DownloadJobState(
                            id = spec.id,
                            title = spec.metadataTitle,
                            mode = spec.mode,
                            format = spec.format,
                            phase = DownloadMorphPhase.DOWNLOADING,
                            progressPct = pct.coerceIn(0, 100),
                            statusText = msg
                        )
                    )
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
                        outputFolder = res.folder
                    )
                    upsertJob(doneState)
                    if (SettingsStore.get(appContext).current.notifDownloads) {
                        postDownloadCompleteNotification(spec.metadataTitle, res.name, res.folder)
                    }
                } else {
                    upsertJob(
                        DownloadJobState(
                            id = spec.id,
                            title = spec.metadataTitle,
                            mode = spec.mode,
                            format = spec.format,
                            phase = DownloadMorphPhase.READY,
                            progressPct = 0,
                            statusText = "Download failed",
                            errorText = res.error.ifBlank { "Unable to save file" }
                        )
                    )
                }
            }
        }
        return queued
    }

    fun clearCompleted() {
        _jobs.value = _jobs.value.filter { it.phase == DownloadMorphPhase.DOWNLOADING }
    }

    @Synchronized
    private fun upsertJob(state: DownloadJobState) {
        val list = _jobs.value.toMutableList()
        val idx = list.indexOfFirst { it.id == state.id }
        if (idx >= 0) list[idx] = state else list.add(0, state)
        _jobs.value = list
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
