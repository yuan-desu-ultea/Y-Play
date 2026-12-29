package com.yplay.player

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Rational
import androidx.core.content.FileProvider
import com.yplay.player.xitrue.XiTrueQrCodec
import com.yplay.player.xitrue.XiTrueTempCleanupWorker
import java.io.File
import java.io.FileOutputStream
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.yplay.player.diagnostics.DiagnosticsManager
import com.yplay.player.extract.WebViewNetworkSniffer
import com.yplay.player.media.DeviceMediaScanner
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.playback.AunixPlaybackService
import com.yplay.player.ui.MainComposeRoot
import com.yplay.player.ui.state.HostActivityCallbacks
import com.yplay.player.ui.state.OrientationController
import com.yplay.player.ui.state.YPlayController
import com.yplay.player.update.AppUpdateInstaller
import com.yplay.player.update.AppUpdateManager
import com.yplay.player.update.UpdateNotificationHelper
import com.yplay.player.update.UpdateState
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class MainActivity : AppCompatActivity() {

    private lateinit var nativeStageContainer: FrameLayout
    private lateinit var nativeSurfaceView: SurfaceView
    private lateinit var nativeTextureView: TextureView
    private lateinit var nativeMediaEngine: NativeMediaEngine
    lateinit var composeController: YPlayController
        private set

    private var lastIsDarkTheme = true
    private var inPlayerContext = false
    private var playerIsPlaying = false
    @Volatile
    private var backgroundPlayActive = false
    @Volatile
    private var audioOnlyActive = false
    private var lastVideoWidth = 16
    private var lastVideoHeight = 9
    private var awaitingUnknownAppsPermission = false
    private var onCameraPermissionResult: ((Boolean) -> Unit)? = null
    private var onRecordAudioPermissionResult: ((Boolean) -> Unit)? = null
    private val orientationController by lazy {
        OrientationController { event, detail ->
            DiagnosticsManager.get(applicationContext).recordTrace("Orientation", event, detail)
        }
    }

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AunixPlaybackService.ACTION_PLAYER_COMMAND) return
            val cmd = intent.getStringExtra(AunixPlaybackService.EXTRA_COMMAND) ?: return
            runOnUiThread { composeController.handlePlaybackCommand(cmd) }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        composeController.setHasMediaPermission(hasMediaAccess())
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        composeController.setHasCameraPermission(granted)
        onCameraPermissionResult?.invoke(granted)
        onCameraPermissionResult = null
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        composeController.setHasRecordAudioPermission(granted)
        onRecordAudioPermissionResult?.invoke(granted)
        onRecordAudioPermissionResult = null
    }

    private val pickXiTrueLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        importIncomingXiTrueUriAsync(uri)
    }

    private val pickVideosLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        Thread {
            val entries = uris.mapNotNull { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                DeviceMediaScanner.registerSafUri(this, uri)
            }
            if (entries.isNotEmpty()) {
                runOnUiThread { composeController.onSafVideosPicked(entries) }
            }
        }.start()
    }

    private val pickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        Thread {
            runCatching {
                contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val collectedUris = collectTreeVideoUris(treeUri, maxFiles = 120, maxDepth = 2)
            val entries = collectedUris.mapNotNull { DeviceMediaScanner.registerSafUri(this, it) }
            if (entries.isNotEmpty()) {
                runOnUiThread { composeController.onSafVideosPicked(entries) }
            }
        }.start()
    }

    private val pickSubtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        Thread {
            val name = queryDisplayName(uri) ?: "subtitles.vtt"
            val text = readTextLimited(uri, maxBytes = 2 * 1024 * 1024)
            if (text != null) {
                runOnUiThread { composeController.onLocalSubtitleLoaded(name, text) }
            }
        }.start()
    }

    private val pickDownloadFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val label = docId.substringAfter(':').ifBlank { docId }.ifBlank { "Custom Folder" }
        composeController.settingsStore.setCustomDownloadFolder(treeUri.toString(), label)
        composeController.showToast("Downloads folder: $label")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        nativeStageContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            clipChildren = true
            clipToPadding = true
        }
        nativeSurfaceView = SurfaceView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        nativeTextureView = TextureView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.INVISIBLE
        }
        nativeStageContainer.addView(nativeSurfaceView)
        nativeStageContainer.addView(nativeTextureView)

        val snifferHost = object : FrameLayout(this) {
            override fun dispatchTouchEvent(ev: android.view.MotionEvent?): Boolean = false
        }.apply {
            // Give WebViewNetworkSniffer a real mobile viewport so lazy-loaded players & IntersectionObserver fire.
            layoutParams = FrameLayout.LayoutParams(
                resources.displayMetrics.widthPixels.coerceAtLeast(360),
                (resources.displayMetrics.heightPixels / 2).coerceAtLeast(640)
            )
            alpha = 0f
            isClickable = false
            isFocusable = false
            isFocusableInTouchMode = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        (window.decorView as? ViewGroup)?.addView(snifferHost)
        WebViewNetworkSniffer.setHostContainer(snifferHost)

        nativeMediaEngine = NativeMediaEngine(
            context = this,
            stageContainer = nativeStageContainer,
            textureView = nativeTextureView,
            surfaceView = nativeSurfaceView
        ) { }

        val app = application as AunixApplication
        composeController = YPlayController(
            appContext = applicationContext,
            streamResolver = app.streamResolver,
            mediaEngine = nativeMediaEngine,
            host = buildHostCallbacks()
        )
        composeController.setHasMediaPermission(hasMediaAccess())
        composeController.setHasCameraPermission(hasCameraAccess())
        composeController.setHasRecordAudioPermission(hasRecordAudioAccess())

        // Phone host chrome stays strictly portrait unless player fullscreen explicitly requests landscape (or exiting fullscreen PiP)
        val curUi = composeController.ui.value
        val allowLandscape = isInPictureInPictureMode ||
            (curUi.isPlayerOpen && curUi.isFullscreen && curUi.activeItem != null)
        if (!allowLandscape &&
            resources.configuration.smallestScreenWidthDp < 600 &&
            requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        ) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        setContent {
            MainComposeRoot(
                controller = composeController,
                mediaEngine = nativeMediaEngine,
                onApplySystemBars = { isDark -> applySystemBarTheme(isDark) },
                onRequestInstallPermission = { awaitingUnknownAppsPermission = true }
            )
        }

        ContextCompat.registerReceiver(
            this,
            commandReceiver,
            IntentFilter(AunixPlaybackService.ACTION_PLAYER_COMMAND),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        handleIncomingIntent(intent)
        app.streamResolver.warmUpAsync()
        AppUpdateManager.get(applicationContext).checkOnLaunchIfDue()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (awaitingUnknownAppsPermission && AppUpdateInstaller.canRequestPackageInstalls(this)) {
            awaitingUnknownAppsPermission = false
            val st = AppUpdateManager.get(applicationContext).state.value
            if (st is UpdateState.NeedsUnknownAppsPermission) {
                AppUpdateManager.get(applicationContext).resumePendingAfterPermission(st.manifest)
            }
        }
        composeController.setAppForeground(true)
        nativeMediaEngine.setBackgroundVideoSuspended(false)
        composeController.setHasMediaPermission(hasMediaAccess())
        composeController.setHasCameraPermission(hasCameraAccess())
        composeController.setHasRecordAudioPermission(hasRecordAudioAccess())

        // Phone host chrome stays strictly portrait unless player fullscreen explicitly requests landscape (or exiting fullscreen PiP)
        val curUi = composeController.ui.value
        val allowLandscape = isInPictureInPictureMode ||
            (curUi.isPlayerOpen && curUi.isFullscreen && curUi.activeItem != null)
        if (!allowLandscape &&
            resources.configuration.smallestScreenWidthDp < 600 &&
            requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        ) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        window.decorView.post { readClipboardIfAllowed() }
    }

    override fun onPause() {
        val isPlayingNow = composeController.playbackSnapshot.value.isPlaying || playerIsPlaying
        val keepPlayingInBackground = composeController.settings.value.backgroundPlay && isPlayingNow
        if (!isInPictureInPictureMode && !keepPlayingInBackground && isPlayingNow) {
            nativeMediaEngine.control("pause")
        }
        super.onPause()
    }

    override fun onStop() {
        composeController.setAppForeground(false)
        val isPlayingNow = composeController.playbackSnapshot.value.isPlaying || playerIsPlaying
        val bgAllowed = composeController.settings.value.backgroundPlay
        if (!isChangingConfigurations && !isInPictureInPictureMode) {
            nativeMediaEngine.setBackgroundVideoSuspended(true)
            if (isPlayingNow && !bgAllowed) {
                nativeMediaEngine.control("pause")
            }
        }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val isPlayingNow = composeController.playbackSnapshot.value.isPlaying || (inPlayerContext && playerIsPlaying)
        val audioOnly = composeController.ui.value.audioOnly
        val inPlayer = composeController.ui.value.isPlayerOpen
        if (!isInPictureInPictureMode && inPlayer && isPlayingNow && !audioOnly && supportsPip()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                enterPlayerPip(true, lastVideoWidth, lastVideoHeight)
            }
        }
    }

    override fun onDestroy() {
        WebViewNetworkSniffer.setHostContainer(null)
        runCatching { unregisterReceiver(commandReceiver) }
        runCatching { nativeMediaEngine.release() }
        AunixPlaybackService.stop(this)
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        composeController.onPipModeChanged(isInPictureInPictureMode)
        if (!isInPictureInPictureMode) {
            updatePipParams(inPlayerContext, playerIsPlaying, lastVideoWidth, lastVideoHeight)
            val curUi = composeController.ui.value
            if (curUi.isPlayerOpen && curUi.isFullscreen && curUi.activeItem != null) {
                applyFullscreenState(true, curUi.orientationMode)
            } else {
                WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
                applySystemBarTheme(lastIsDarkTheme)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        DiagnosticsManager.get(applicationContext).recordTrace(
            "Orientation",
            "config_changed",
            "ori=${newConfig.orientation} wDp=${newConfig.screenWidthDp} hDp=${newConfig.screenHeightDp}"
        )
        val curUi = composeController.ui.value
        val nonFullscreenPhoneLandscape = newConfig.smallestScreenWidthDp < 600 &&
            newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            !isInPictureInPictureMode &&
            (!curUi.isPlayerOpen || !curUi.isFullscreen || curUi.activeItem == null)
        if (nonFullscreenPhoneLandscape) {
            exitFullscreenIfNeeded(curUi.isFullscreen)
        }
        applySystemBarTheme(lastIsDarkTheme)
    }

    private fun hasMediaAccess(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= 34 -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                    PackageManager.PERMISSION_GRANTED
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) ==
                    PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }

    private fun requestMediaPermissions() {
        val perms = ArrayList<String>()
        when {
            Build.VERSION.SDK_INT >= 34 -> {
                perms += Manifest.permission.READ_MEDIA_VIDEO
                perms += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> {
                perms += Manifest.permission.READ_MEDIA_VIDEO
            }
            else -> {
                perms += Manifest.permission.READ_EXTERNAL_STORAGE
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun applySystemBarTheme(isDark: Boolean) {
        lastIsDarkTheme = isDark
        val barStyle = if (isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        runCatching { enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.isStatusBarContrastEnforced = false
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark
        runCatching {
            val bgColor = Color.parseColor(if (isDark) "#000000" else "#F3F4F7")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setTaskDescription(
                    android.app.ActivityManager.TaskDescription.Builder()
                        .setPrimaryColor(bgColor)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                setTaskDescription(android.app.ActivityManager.TaskDescription(null, null, bgColor))
            }
        }
    }

    private fun applyFullscreenState(fullscreen: Boolean, orientationMode: String) {
        val decision = orientationController.onEnterOrUpdateFullscreen(
            fullscreen = fullscreen,
            orientationMode = orientationMode,
            currentActivityOrientation = requestedOrientation
        )
        applyOrientationDecision(decision)
    }

    private fun exitFullscreenIfNeeded(wasFullscreen: Boolean) {
        val phoneLandscape = resources.configuration.smallestScreenWidthDp < 600 &&
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
            !isInPictureInPictureMode
        val decision = orientationController.onMinimizeOrClose(
            wasFullscreen = wasFullscreen,
            currentActivityOrientation = requestedOrientation,
            inLandscapeConfig = phoneLandscape
        )
        applyOrientationDecision(decision)
    }

    private fun applyOrientationDecision(decision: OrientationController.Decision) {
        if (decision.shouldApplySystemBars) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            if (decision.hideSystemBars) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                applySystemBarTheme(lastIsDarkTheme)
            }
        }
        decision.requestedOrientation?.let { target ->
            if (requestedOrientation != target) {
                requestedOrientation = target
            }
        }
    }

    private fun supportsPip(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun updatePipParams(inPlayer: Boolean, playing: Boolean, width: Int, height: Int) {
        inPlayerContext = inPlayer
        playerIsPlaying = playing
        if (width > 0 && height > 0) {
            lastVideoWidth = width
            lastVideoHeight = height
        }
        if (!supportsPip()) return
        runCatching {
            val autoPip = inPlayer && playing && !audioOnlyActive
            setPictureInPictureParams(buildPipParams(playing, lastVideoWidth, lastVideoHeight, autoEnter = autoPip))
        }
    }

    private fun enterPlayerPip(playing: Boolean, width: Int, height: Int) {
        if (!supportsPip()) return
        if (width > 0 && height > 0) {
            lastVideoWidth = width
            lastVideoHeight = height
        }
        inPlayerContext = true
        playerIsPlaying = playing
        runCatching {
            enterPictureInPictureMode(
                buildPipParams(playing, lastVideoWidth, lastVideoHeight, autoEnter = playing)
            )
        }
    }

    private fun buildPipParams(playing: Boolean, width: Int, height: Int, autoEnter: Boolean): PictureInPictureParams {
        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(9)
        val ratio = safeW.toFloat() / safeH.toFloat()
        val clampedRatio = when {
            ratio < 0.42f -> Rational(42, 100)
            ratio > 2.35f -> Rational(235, 100)
            else -> Rational(safeW, safeH)
        }
        val actions = listOf(
            pipAction(301, R.drawable.ic_notif_rew10, "Back 10s", "seek_back"),
            pipAction(
                302,
                if (playing) R.drawable.ic_notification_pause else R.drawable.ic_notification_play,
                if (playing) "Pause" else "Play",
                if (playing) "pause" else "play"
            ),
            pipAction(303, R.drawable.ic_notif_fwd10, "Forward 10s", "seek_fwd")
        )
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(clampedRatio)
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    private fun pipAction(reqCode: Int, iconRes: Int, title: String, cmd: String): RemoteAction {
        val intent = Intent(AunixPlaybackService.ACTION_PLAYER_COMMAND)
            .setPackage(packageName)
            .putExtra(AunixPlaybackService.EXTRA_COMMAND, cmd)
        val pending = PendingIntent.getBroadcast(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(Icon.createWithResource(this, iconRes), title, title, pending)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val triggerUpdateInstall = intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_TRIGGER_UPDATE_INSTALL, false)
        val openUpdateSheet = intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_UPDATE_SHEET, false)
        if (triggerUpdateInstall || openUpdateSheet) {
            intent.removeExtra(UpdateNotificationHelper.EXTRA_TRIGGER_UPDATE_INSTALL)
            intent.removeExtra(UpdateNotificationHelper.EXTRA_OPEN_UPDATE_SHEET)
            AppUpdateManager.get(applicationContext).openUpdateFromNotification(triggerInstall = triggerUpdateInstall)
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                if (sharedText.startsWith("yplay://xt1/", true) || sharedText.contains("YXT1.")) {
                    composeController.openIncomingXiTrueText(sharedText)
                    return
                }
                val url = extractFirstHttpUrl(sharedText) ?: sharedText
                if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                    composeController.handleIncomingShareOrView(url, null)
                    return
                }
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    routeIncomingUri(streamUri, intent.type)
                }
            }
            Intent.ACTION_VIEW -> {
                val dataUri = intent.data ?: return
                val raw = dataUri.toString()
                when {
                    raw.startsWith("yplay://xt1/", true) -> composeController.openIncomingXiTrueText(raw)
                    raw.startsWith("http://", true) || raw.startsWith("https://", true) ->
                        composeController.handleIncomingShareOrView(raw, null)
                    else -> routeIncomingUri(dataUri, intent.type)
                }
            }
        }
    }

    private fun routeIncomingUri(uri: Uri, mimeHint: String?) {
        val mime = (mimeHint ?: contentResolver.getType(uri)).orEmpty().lowercase()
        val name = queryDisplayName(uri).orEmpty().lowercase()
        if (mime.contains("html") || name.endsWith(".html") || name.endsWith(".htm") || mime.startsWith("image/")) {
            importIncomingXiTrueUriAsync(uri)
        } else {
            Thread({
                val entry = DeviceMediaScanner.registerSafUri(this, uri)
                if (entry != null) {
                    runOnUiThread { composeController.handleIncomingShareOrView(null, entry) }
                }
            }, "YPlay-UriIntake").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun importIncomingXiTrueUriAsync(uri: Uri) {
        Thread({
            val mime = contentResolver.getType(uri).orEmpty().lowercase()
            val name = queryDisplayName(uri).orEmpty().lowercase()
            if (mime.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")) {
                val bmp = runCatching {
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                val decoded = bmp?.let { b ->
                    try {
                        XiTrueQrCodec.decodeBitmap(b)
                    } finally {
                        if (!b.isRecycled) b.recycle()
                    }
                }
                runOnUiThread {
                    if (!decoded.isNullOrBlank()) {
                        composeController.openIncomingXiTrueText(decoded)
                    } else {
                        composeController.showToast("No XiTrue QR code found in image")
                    }
                }
                return@Thread
            }

            val htmlText = readTextLimited(uri, maxBytes = 512 * 1024)
            if (htmlText != null) {
                val dir = File(cacheDir, "xt_temp").apply { mkdirs() }
                val temp = File(dir, "in_${System.currentTimeMillis()}.html")
                runCatching {
                    FileOutputStream(temp).use { it.write(htmlText.toByteArray(StandardCharsets.UTF_8)) }
                }
                XiTrueTempCleanupWorker.scheduleSweep(applicationContext)
                runOnUiThread { composeController.openIncomingXiTrueText(htmlText, temp.absolutePath) }
            } else {
                runOnUiThread { composeController.showToast("Unable to read XiTrue file") }
            }
        }, "YPlay-XiTrueImport").apply {
            isDaemon = true
            start()
        }
    }

    private fun hasCameraAccess(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun hasRecordAudioAccess(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun readClipboardIfAllowed() {
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            composeController.refreshClipboardDetection(text)
        }
    }

    private fun buildHostCallbacks(): HostActivityCallbacks = object : HostActivityCallbacks {
        override fun requestMediaPermission() = requestMediaPermissions()
        override fun requestCameraPermission(onResult: (Boolean) -> Unit) {
            if (hasCameraAccess()) {
                composeController.setHasCameraPermission(true)
                onResult(true)
                return
            }
            onCameraPermissionResult = onResult
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
        override fun requestRecordAudioPermission(onResult: (Boolean) -> Unit) {
            if (hasRecordAudioAccess()) {
                composeController.setHasRecordAudioPermission(true)
                onResult(true)
                return
            }
            onRecordAudioPermissionResult = onResult
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        override fun pickLocalVideos() = pickVideosLauncher.launch(arrayOf("video/*", "audio/*"))
        override fun pickLocalFolder() = pickFolderLauncher.launch(null)
        override fun pickSubtitleFile() = pickSubtitleLauncher.launch(arrayOf("text/vtt", "application/x-subrip", "text/plain", "*/*"))
        override fun pickDownloadFolder() = pickDownloadFolderLauncher.launch(null)
        override fun pickXiTrueFile() = pickXiTrueLauncher.launch(arrayOf("text/html", "application/xhtml+xml", "image/*", "*/*"))
        override fun applySystemBars(isDark: Boolean) = applySystemBarTheme(isDark)
        override fun applyFullscreen(fullscreen: Boolean, orientationMode: String) = applyFullscreenState(fullscreen, orientationMode)
        override fun exitFullscreenIfNeeded(wasFullscreen: Boolean) = this@MainActivity.exitFullscreenIfNeeded(wasFullscreen)
        override fun enterPip(playing: Boolean, width: Int, height: Int) = enterPlayerPip(playing, width, height)
        override fun updatePipParams(inPlayer: Boolean, playing: Boolean, width: Int, height: Int) =
            this@MainActivity.updatePipParams(inPlayer, playing, width, height)
        override fun setBackgroundPlay(enabled: Boolean) { backgroundPlayActive = enabled }
        override fun setAudioOnlyFlag(enabled: Boolean) {
            audioOnlyActive = enabled
            updatePipParams(inPlayerContext, playerIsPlaying, lastVideoWidth, lastVideoHeight)
        }
        override fun openExternalUrl(url: String, preferredPackage: String): Boolean =
            launchExternalUrlFilteringSelf(url, preferredPackage)
        override fun shareTextLink(title: String, url: String) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, url)
            }
            runCatching { startActivity(Intent.createChooser(send, title)) }
        }
        override fun shareHtmlFile(title: String, file: File) {
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { startActivity(Intent.createChooser(send, title)) }
        }
        override fun shareImageFile(title: String, file: File) {
            val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { startActivity(Intent.createChooser(send, title)) }
        }
        override fun copyText(label: String, text: String) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    private fun launchExternalUrlFilteringSelf(url: String, preferredPackage: String): Boolean {
        val target = url.trim()
        if (target.isBlank()) return false
        val uri = runCatching { Uri.parse(target) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "mailto") {
            val mailIntent = Intent(Intent.ACTION_SENDTO, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { startActivity(mailIntent) }.isSuccess
        }
        if (scheme !in setOf("https", "http", "instagram")) return false
        if (preferredPackage.isNotBlank()) {
            val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(preferredPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { startActivity(targeted) }.isSuccess) return true
        }
        val base = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                base,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(base, PackageManager.MATCH_DEFAULT_ONLY)
        }.mapNotNull { it.activityInfo?.packageName }.filter { it != packageName && it != "android" }.distinct()
        for (pkg in candidates) {
            if (runCatching { startActivity(Intent(base).setPackage(pkg)) }.isSuccess) return true
        }
        return runCatching { startActivity(base) }.isSuccess
    }

    private fun collectTreeVideoUris(treeUri: Uri, maxFiles: Int, maxDepth: Int): List<Uri> {
        val result = ArrayList<Uri>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return result
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)
        while (queue.isNotEmpty() && result.size < maxFiles) {
            val (docId, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_MIME_TYPE)
            runCatching {
                contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext() && result.size < maxFiles) {
                        if (idIdx < 0 || mimeIdx < 0) continue
                        val childId = cursor.getString(idIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR && depth < maxDepth) {
                            queue.add(childId to (depth + 1))
                        } else if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                            result += DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun readTextLimited(uri: Uri, maxBytes: Int): String? = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read <= 0) break
                baos.write(buf, 0, read)
                total += read
            }
            String(baos.toByteArray(), StandardCharsets.UTF_8)
        }
    }.getOrNull()

    private fun extractFirstHttpUrl(text: String): String? =
        Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
            .find(text)
            ?.value
            ?.trimEnd('.', ',', ';', ')', ']')
}
