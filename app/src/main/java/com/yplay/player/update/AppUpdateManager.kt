package com.yplay.player.update

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.StatFs
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yplay.player.BuildConfig
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.playback.optSafeString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val manager = AppUpdateManager.get(applicationContext)
        val manifest = manager.checkForUpdates(force = true, notifyIfAvailable = true)
        return if (manifest != null || manager.state.value !is UpdateState.Failed) {
            Result.success()
        } else {
            Result.retry()
        }
    }
}

/**
 * Coordinates periodic & manual in-app updates:
 * version.json (GitHub Pages + ETag) -> fallback GitHub Releases API -> OkHttp Range resume ->
 * SHA-256 + signing cert + versionCode verification -> PackageInstaller install.
 */
class AppUpdateManager private constructor(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    @Volatile
    private var downloadJob: Job? = null

    fun isBetaOptIn(): Boolean = prefs.getBoolean(KEY_INCLUDE_BETA, true)

    fun setBetaOptIn(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_INCLUDE_BETA, enabled)
            .remove(KEY_SKIPPED_VERSION_CODE)
            .apply()
    }

    fun getSkippedVersionCode(): Long = prefs.getLong(KEY_SKIPPED_VERSION_CODE, -1L)

    fun skipVersion(manifest: UpdateManifest) {
        prefs.edit().putLong(KEY_SKIPPED_VERSION_CODE, manifest.versionCode).apply()
        _state.value = UpdateState.UpToDate(BuildConfig.VERSION_NAME, if (isBetaOptIn()) "beta" else "stable")
    }

    fun dismissForLater() {
        val cur = _state.value
        if (cur is UpdateState.Available || cur is UpdateState.Failed) {
            _state.value = UpdateState.Idle
        }
    }

    fun scheduleBackgroundChecks() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    fun checkOnLaunchIfDue() {
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        if (now - last < ONE_HOUR_MS) return
        scope.launch {
            checkForUpdates(force = false, notifyIfAvailable = false)
        }
    }

    fun checkManually() {
        scope.launch {
            checkForUpdates(force = true, notifyIfAvailable = false)
        }
    }

    fun checkForUpdates(force: Boolean, notifyIfAvailable: Boolean): UpdateManifest? {
        if (!force) {
            val now = System.currentTimeMillis()
            val last = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - last < ONE_HOUR_MS) return null
        }

        _state.value = UpdateState.Checking
        prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()

        val includeBeta = isBetaOptIn()
        val skippedCode = if (force) -1L else getSkippedVersionCode()
        val currentCode = BuildConfig.VERSION_CODE.toLong()

        val fromPages = fetchPrimaryVersionJson(useConditionalHeaders = !force)
        val candidate = fromPages ?: fetchFromGitHubReleasesFallback(includeBeta)

        if (candidate == null) {
            if (force) {
                _state.value = UpdateState.Failed(
                    manifest = null,
                    reason = "Could not reach release metadata. Check your network and try again."
                )
            } else {
                _state.value = UpdateState.Idle
            }
            return null
        }

        val eligible = UpdatePolicy.isEligibleUpdate(
            manifest = candidate,
            currentVersionCode = currentCode,
            deviceSdkInt = Build.VERSION.SDK_INT,
            includeBeta = includeBeta,
            skippedVersionCode = skippedCode
        )
        if (!eligible) {
            if (force) {
                _state.value = UpdateState.UpToDate(
                    currentVersionName = BuildConfig.VERSION_NAME,
                    channel = if (includeBeta) "Open Beta" else "Stable"
                )
            } else {
                _state.value = UpdateState.Idle
            }
            return null
        }

        val meteredConfirm = isMeteredNetwork() && (candidate.sizeBytes <= 0L || candidate.sizeBytes > METERED_PROMPT_THRESHOLD_BYTES)
        _state.value = UpdateState.Available(candidate, requiresMeteredConfirm = meteredConfirm)
        if (notifyIfAvailable) {
            UpdateNotificationHelper.showUpdateReadyNotification(appContext, candidate)
        }
        return candidate
    }

    fun startDownloadAndInstall(manifest: UpdateManifest, allowMetered: Boolean = false) {
        if (!allowMetered && isMeteredNetwork()) {
            _state.value = UpdateState.Available(manifest, requiresMeteredConfirm = true)
            return
        }
        if (!AppUpdateInstaller.canRequestPackageInstalls(appContext)) {
            _state.value = UpdateState.NeedsUnknownAppsPermission(manifest)
            return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            runDownloadVerifyAndInstall(manifest, hashRetriesLeft = 1)
        }
    }

    fun resumePendingAfterPermission(manifest: UpdateManifest) {
        if (AppUpdateInstaller.canRequestPackageInstalls(appContext)) {
            startDownloadAndInstall(manifest, allowMetered = true)
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = UpdateState.Idle
    }

    internal fun onInstallFailed(reason: String) {
        val current = (_state.value as? UpdateState.Installing)?.manifest
        _state.value = UpdateState.Failed(
            manifest = current,
            reason = reason,
            canRetry = true,
            releasePageUrl = current?.releasePageUrl ?: UpdateManifest.DEFAULT_RELEASES_PAGE
        )
    }

    internal fun onInstallSucceeded() {
        _state.value = UpdateState.UpToDate(BuildConfig.VERSION_NAME, if (isBetaOptIn()) "Open Beta" else "Stable")
    }

    private suspend fun runDownloadVerifyAndInstall(manifest: UpdateManifest, hashRetriesLeft: Int) {
        if (!UpdatePolicy.isHttpsUrl(manifest.apkUrl)) {
            _state.value = UpdateState.Failed(manifest, "Update URL must use HTTPS.", canRetry = false)
            return
        }

        val updatesDir = AppUpdateInstaller.updatesDir(appContext)
        val partFile = File(updatesDir, "yplay-${manifest.versionCode}.apk.part")
        val finalFile = File(updatesDir, "yplay-${manifest.versionCode}.apk")

        val availableBytes = runCatching { StatFs(updatesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val requiredBytes = (manifest.sizeBytes.takeIf { it > 0L } ?: 65_000_000L) * 2L
        if (availableBytes < requiredBytes) {
            _state.value = UpdateState.Failed(
                manifest = manifest,
                reason = "Not enough free storage to download update (${availableBytes / (1024 * 1024)} MB free).",
                canRetry = false,
                releasePageUrl = manifest.releasePageUrl
            )
            return
        }

        val resumeFrom = if (partFile.isFile) partFile.length() else 0L
        val reqBuilder = Request.Builder()
            .url(manifest.apkUrl)
            .get()
            .header("User-Agent", SharedHttpClient.DEFAULT_USER_AGENT)
        if (resumeFrom > 0L) {
            reqBuilder.header("Range", "bytes=$resumeFrom-")
        }

        try {
            SharedHttpClient.instance.client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    if (resp.code == 416 && resumeFrom > 0L) {
                        partFile.delete()
                    }
                    _state.value = UpdateState.Failed(
                        manifest = manifest,
                        reason = "Server returned HTTP ${resp.code} while downloading update.",
                        canRetry = true,
                        releasePageUrl = manifest.releasePageUrl
                    )
                    return
                }
                val isPartial = resp.code == 206
                val appendOffset = if (isPartial) resumeFrom else 0L
                val body = resp.body ?: throw IllegalStateException("Empty update stream")
                val totalLen = when {
                    isPartial && body.contentLength() > 0L -> appendOffset + body.contentLength()
                    body.contentLength() > 0L -> body.contentLength()
                    else -> manifest.sizeBytes
                }

                var written = appendOffset
                var windowStartMs = System.currentTimeMillis()
                var windowBytes = 0L
                var currentSpeed = 0L

                FileOutputStream(partFile, isPartial).use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            written += n
                            windowBytes += n
                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStartMs
                            if (elapsed >= 400L) {
                                currentSpeed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                windowStartMs = now
                                windowBytes = 0L
                                _state.value = UpdateState.Downloading(manifest, written, totalLen, currentSpeed)
                            }
                        }
                        out.flush()
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) return
            val pct = if (manifest.sizeBytes > 0L && partFile.isFile) {
                ((partFile.length() * 100L) / manifest.sizeBytes).toInt().coerceIn(0, 99)
            } else 0
            _state.value = UpdateState.Failed(
                manifest = manifest,
                reason = if (pct > 0) "Connection lost at $pct% (${t.message})." else "Download failed: ${t.message}",
                canRetry = true,
                releasePageUrl = manifest.releasePageUrl
            )
            return
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        _state.value = UpdateState.Verifying(manifest)
        when (val verified = AppUpdateInstaller.verifyApkBeforeInstall(appContext, finalFile, manifest.sha256)) {
            ApkVerifyResult.Valid -> {
                _state.value = UpdateState.Installing(manifest, pendingUserAction = true)
                val sessionRes = AppUpdateInstaller.startSessionInstall(appContext, finalFile, manifest)
                if (sessionRes.isFailure) {
                    val opened = AppUpdateInstaller.fallbackOpenApkWithFileProvider(appContext, finalFile)
                    if (!opened) {
                        _state.value = UpdateState.Failed(
                            manifest = manifest,
                            reason = sessionRes.exceptionOrNull()?.message ?: "Unable to start system installer.",
                            canRetry = true,
                            releasePageUrl = manifest.releasePageUrl
                        )
                    }
                }
            }
            is ApkVerifyResult.HashMismatch -> {
                finalFile.delete()
                partFile.delete()
                if (hashRetriesLeft > 0) {
                    runDownloadVerifyAndInstall(manifest, hashRetriesLeft - 1)
                } else {
                    _state.value = UpdateState.Failed(
                        manifest = manifest,
                        reason = "Checksum verification failed. Deleted corrupted file.",
                        canRetry = true,
                        releasePageUrl = manifest.releasePageUrl
                    )
                }
            }
            is ApkVerifyResult.Invalid -> {
                finalFile.delete()
                partFile.delete()
                _state.value = UpdateState.Failed(
                    manifest = manifest,
                    reason = verified.reason,
                    canRetry = !verified.hardStop,
                    releasePageUrl = manifest.releasePageUrl
                )
            }
        }
    }

    private fun fetchPrimaryVersionJson(useConditionalHeaders: Boolean): UpdateManifest? {
        for (url in PRIMARY_VERSION_URLS) {
            if (!UpdatePolicy.isHttpsUrl(url)) continue
            val reqBuilder = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header("User-Agent", "YPlay-Android/${BuildConfig.VERSION_NAME}")
            if (useConditionalHeaders) {
                prefs.getString(KEY_ETAG, null)?.takeIf { it.isNotBlank() }?.let {
                    reqBuilder.header("If-None-Match", it)
                }
            }
            val parsed = runCatching {
                SharedHttpClient.instance.client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 304) return@use null
                    if (!resp.isSuccessful) return@use null
                    resp.header("ETag")?.let { prefs.edit().putString(KEY_ETAG, it).apply() }
                    val raw = resp.body?.string().orEmpty()
                    UpdatePolicy.parseVersionJson(raw, Build.SUPPORTED_ABIS.toList())
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun fetchFromGitHubReleasesFallback(includeBeta: Boolean): UpdateManifest? {
        for ((apiUrl, releasesPage) in FALLBACK_GITHUB_RELEASES) {
            val req = Request.Builder()
                .url(apiUrl)
                .get()
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "YPlay-Android/${BuildConfig.VERSION_NAME}")
                .build()
            val manifest = runCatching {
                SharedHttpClient.instance.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string().orEmpty().trim()
                    if (!raw.startsWith("[")) return@use null
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val rel = arr.optJSONObject(i) ?: continue
                        if (rel.optBoolean("draft", false)) continue
                        val pre = rel.optBoolean("prerelease", false)
                        if (!includeBeta && pre) continue
                        val tag = rel.optSafeString("tag_name")
                        val verName = tag.removePrefix("v").removePrefix("V")
                        val body = rel.optSafeString("body")
                        val codeFromBody = Regex("""versionCode\s*[:=]?\s*(\d+)""", RegexOption.IGNORE_CASE)
                            .find(body)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                        val assets = rel.optJSONArray("assets") ?: continue
                        val names = ArrayList<String>(assets.length())
                        for (j in 0 until assets.length()) {
                            names += assets.optJSONObject(j)?.optSafeString("name").orEmpty()
                        }
                        val chosenIdx = UpdatePolicy.pickPreferredApkIndex(names, Build.SUPPORTED_ABIS.toList())
                        if (chosenIdx < 0) continue
                        val assetObj = assets.optJSONObject(chosenIdx) ?: continue
                        val apkUrl = assetObj.optSafeString("browser_download_url")
                        if (!UpdatePolicy.isHttpsUrl(apkUrl)) continue
                        val digestHeader = assetObj.optSafeString("digest")
                        val sha256 = if (digestHeader.startsWith("sha256:", true)) {
                            digestHeader.substringAfter(":").lowercase()
                        } else {
                            UpdatePolicy.extractSha256FromText(body, names[chosenIdx])
                        }
                        val notes = body.lines()
                            .map { it.trim().removePrefix("- ").removePrefix("* ") }
                            .filter { it.isNotEmpty() && !it.startsWith("#") }
                            .take(4)
                        return@use UpdateManifest(
                            channel = if (pre) "beta" else "stable",
                            versionName = verName,
                            versionCode = codeFromBody,
                            apkUrl = apkUrl,
                            sha256 = sha256,
                            sizeBytes = assetObj.optLong("size", 0L),
                            minSdk = 29,
                            mandatory = false,
                            notes = notes,
                            releasePageUrl = rel.optSafeString("html_url").ifBlank { releasesPage }
                        )
                    }
                    null
                }
            }.getOrNull()
            if (manifest != null) return manifest
        }
        return null
    }

    private fun isMeteredNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
    }

    companion object {
        private const val PREFS_NAME = "yplay_update_prefs"
        private const val KEY_INCLUDE_BETA = "include_beta"
        private const val KEY_SKIPPED_VERSION_CODE = "skipped_version_code"
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
        private const val KEY_ETAG = "version_json_etag"
        private const val UNIQUE_WORK_NAME = "YPlayPeriodicUpdateCheck"
        private const val ONE_HOUR_MS = 60L * 60L * 1000L
        private const val METERED_PROMPT_THRESHOLD_BYTES = 5L * 1024L * 1024L

        private val PRIMARY_VERSION_URLS = listOf(
            "https://yuan-desu-ultea.github.io/Y-Play/version.json",
            "https://yuan-desu-ultea.github.io/Y-Play-v2/version.json"
        )
        private val FALLBACK_GITHUB_RELEASES = listOf(
            "https://api.github.com/repos/yuan-desu-ultea/Y-Play/releases?per_page=8" to
                "https://github.com/yuan-desu-ultea/Y-Play/releases",
            "https://api.github.com/repos/yuan-desu-ultea/Y-Play-v2/releases?per_page=8" to
                "https://github.com/yuan-desu-ultea/Y-Play-v2/releases"
        )

        @Volatile
        private var instance: AppUpdateManager? = null

        fun get(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
