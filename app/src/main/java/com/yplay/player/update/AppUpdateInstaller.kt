package com.yplay.player.update

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.yplay.player.BuildConfig
import com.yplay.player.MainActivity
import com.yplay.player.R
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed interface ApkVerifyResult {
    data object Valid : ApkVerifyResult
    data class HashMismatch(val expected: String, val actual: String) : ApkVerifyResult
    data class Invalid(val reason: String, val hardStop: Boolean) : ApkVerifyResult
}

object AppUpdateInstaller {

    const val UPDATES_SUBDIR = "updates"

    fun updatesDir(context: Context): File = File(context.filesDir, UPDATES_SUBDIR).apply { mkdirs() }

    fun cleanupUpdateApks(context: Context) {
        runCatching {
            updatesDir(context).listFiles()?.forEach { f ->
                if (f.isFile) f.delete()
            }
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }

    fun unknownAppSourcesSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyApkBeforeInstall(
        context: Context,
        apkFile: File,
        expectedSha256: String,
        currentVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
        allowSameVersionPackageSwitch: Boolean = false
    ): ApkVerifyResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerifyResult.Invalid("Downloaded installer file is missing or empty.", hardStop = false)
        }

        if (expectedSha256.isNotBlank()) {
            val actualHash = runCatching { computeSha256Hex(apkFile) }.getOrElse {
                return ApkVerifyResult.Invalid("Unable to verify APK checksum: ${it.message}", hardStop = false)
            }
            if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                return ApkVerifyResult.HashMismatch(expectedSha256.lowercase(), actualHash.lowercase())
            }
        }

        val pm = context.packageManager
        val archiveInfo = readPackageArchiveInfo(pm, apkFile)
            ?: return ApkVerifyResult.Invalid("Downloaded file is not a valid Android APK archive.", hardStop = true)

        if (archiveInfo.packageName != context.packageName) {
            return ApkVerifyResult.Invalid(
                "Package ID mismatch (${archiveInfo.packageName}); refusing install.",
                hardStop = true
            )
        }

        val archiveVersionCode = archiveInfo.longVersionCodeCompat()
        val blockedByVersion = if (allowSameVersionPackageSwitch) {
            archiveVersionCode < currentVersionCode
        } else {
            archiveVersionCode <= currentVersionCode
        }
        if (blockedByVersion) {
            return ApkVerifyResult.Invalid(
                "Installer versionCode ($archiveVersionCode) is not newer than installed ($currentVersionCode).",
                hardStop = true
            )
        }

        val installedInfo = readInstalledPackageInfo(pm, context.packageName)
        val installedDigests = extractSigningDigests(installedInfo)
        val archiveDigests = extractSigningDigests(archiveInfo)
        if (installedDigests.isEmpty() || archiveDigests.isEmpty() || archiveDigests != installedDigests) {
            return ApkVerifyResult.Invalid(
                "APK signing certificate does not match the installed app certificate.",
                hardStop = true
            )
        }

        return ApkVerifyResult.Valid
    }

    fun startSessionInstall(
        context: Context,
        apkFile: File,
        manifest: UpdateManifest
    ): Result<Unit> = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
            }
        }
        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            session.openWrite("yplay_update.apk", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                    session.fsync(out)
                }
            }
            val statusIntent = Intent(context, UpdateInstallerReceiver::class.java).apply {
                action = UpdateInstallerReceiver.ACTION_INSTALL_STATUS
                putExtra(EXTRA_VERSION_NAME, manifest.versionName)
                putExtra(EXTRA_VERSION_CODE, manifest.versionCode)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pending = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags)
            session.commit(pending.intentSender)
        } catch (t: Throwable) {
            runCatching { session.abandon() }
            throw t
        }
    }

    fun fallbackOpenApkWithFileProvider(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun readPackageArchiveInfo(pm: PackageManager, apkFile: File): PackageInfo? {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags))
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, flags.toInt())
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun readInstalledPackageInfo(pm: PackageManager, pkg: String): PackageInfo? {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags))
            } else {
                pm.getPackageInfo(pkg, flags.toInt())
            }
        }.getOrNull()
    }

    private fun PackageInfo.longVersionCodeCompat(): Long {
        return longVersionCode
    }

    private fun extractSigningDigests(info: PackageInfo?): Set<String> {
        val signing = info?.signingInfo ?: return emptySet()
        val signatures = if (signing.hasMultipleSigners()) {
            signing.apkContentsSigners
        } else {
            signing.signingCertificateHistory
        }.orEmpty()
        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.reset()
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    const val EXTRA_VERSION_NAME = "yplay_update_version_name"
    const val EXTRA_VERSION_CODE = "yplay_update_version_code"
}

object UpdateNotificationHelper {

    private const val CHANNEL_ID = "yplay_updates"
    private const val NOTIF_READY_ID = 4201
    private const val NOTIF_UPDATED_ID = 4202

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "App Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifications when a new Y Play update is ready or installed."
        }
        nm.createNotificationChannel(ch)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showUpdateReadyNotification(context: Context, manifest: UpdateManifest) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_UPDATE_SHEET, true)
        }
        val piOpen = PendingIntent.getActivity(
            context,
            4210,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val installIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_TRIGGER_UPDATE_INSTALL, true)
        }
        val piUpdate = PendingIntent.getActivity(
            context,
            4211,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sizeMb = if (manifest.sizeBytes > 0L) {
            " · %.1f MB".format(manifest.sizeBytes / (1024.0 * 1024.0))
        } else ""
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle("Update ready")
            .setContentText("Y Play v${manifest.versionName}$sizeMb")
            .setContentIntent(piOpen)
            .setAutoCancel(true)
            .addAction(
                Notification.Action.Builder(null, "Update", piUpdate).build()
            )
            .addAction(
                Notification.Action.Builder(null, "Later", piOpen).build()
            )
            .build()
        runCatching { nm.notify(NOTIF_READY_ID, n) }
    }

    fun showUpdatedNotification(context: Context) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openPi = PendingIntent.getActivity(
            context,
            4212,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_play)
            .setContentTitle("Y Play updated")
            .setContentText("Now running v${BuildConfig.VERSION_NAME}")
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_UPDATED_ID, n) }
    }

    const val EXTRA_OPEN_UPDATE_SHEET = "yplay_open_update_sheet"
    const val EXTRA_TRIGGER_UPDATE_INSTALL = "yplay_trigger_update_install"
}

class UpdateInstallerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }.onFailure {
                        AppUpdateManager.get(context).onInstallFailed(
                            "System installer confirmation could not open (${it.message})."
                        )
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateInstaller.cleanupUpdateApks(context)
                UpdateNotificationHelper.showUpdatedNotification(context)
                AppUpdateManager.get(context).onInstallSucceeded()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateManager.get(context).onInstallFailed("Update installation cancelled.")
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?: "Installer returned status $status"
                AppUpdateManager.get(context).onInstallFailed("Install failed: $msg")
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.yplay.player.UPDATE_INSTALL_STATUS"
    }
}

class UpdateReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AppUpdateInstaller.cleanupUpdateApks(context)
            UpdateNotificationHelper.showUpdatedNotification(context)
        }
    }
}
