package com.yplay.player.update

data class UpdateManifest(
    val channel: String,
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val minSdk: Int,
    val mandatory: Boolean,
    val notes: List<String>,
    val releasePageUrl: String = DEFAULT_RELEASES_PAGE
) {
    companion object {
        const val DEFAULT_RELEASES_PAGE = "https://github.com/yuan-desu-ultea/Y-Play/releases"
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersionName: String, val channel: String) : UpdateState
    data class Available(
        val manifest: UpdateManifest,
        val requiresMeteredConfirm: Boolean = false
    ) : UpdateState

    data class Downloading(
        val manifest: UpdateManifest,
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }

    data class Verifying(val manifest: UpdateManifest) : UpdateState
    data class Installing(val manifest: UpdateManifest, val pendingUserAction: Boolean = false) : UpdateState
    data class NeedsUnknownAppsPermission(val manifest: UpdateManifest) : UpdateState
    data class Failed(
        val manifest: UpdateManifest?,
        val reason: String,
        val canRetry: Boolean = true,
        val releasePageUrl: String = UpdateManifest.DEFAULT_RELEASES_PAGE
    ) : UpdateState
}
