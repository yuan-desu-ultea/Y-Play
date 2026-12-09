package com.yplay.player

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.util.Rational
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.yplay.player.bridge.AndroidBridge
import com.yplay.player.media.DeviceMediaScanner
import com.yplay.player.playback.NativeMediaEngine
import com.yplay.player.playback.YPlayPlaybackService
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var rootContainer: FrameLayout
    private lateinit var nativeStageContainer: FrameLayout
    private lateinit var nativeTextureView: TextureView
    private lateinit var nativeMediaEngine: NativeMediaEngine
    private lateinit var assetLoader: WebViewAssetLoader
    private lateinit var bridge: AndroidBridge

    @Volatile
    private var nativeStageVisible = false

    @Volatile
    private var webPageLoaded = false

    @Volatile
    private var pendingLaunchJson: String? = null

    private var lastIsDarkTheme = true
    private var inPlayerContext = false
    private var playerIsPlaying = false
    @Volatile
    private var backgroundPlayActive = false
    @Volatile
    private var audioOnlyActive = false
    private var lastVideoWidth = 16
    private var lastVideoHeight = 9

    @Volatile
    private var handlingBackEval = false

    @Volatile
    private var safeTopDp = 0

    @Volatile
    private var safeRightDp = 0

    @Volatile
    private var safeBottomDp = 0

    @Volatile
    private var safeLeftDp = 0

    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (!webPageLoaded) {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
                return
            }
            if (handlingBackEval) return
            handlingBackEval = true
            webView.evaluateJavascript(
                "typeof window.__yplayHandleBack==='function'?window.__yplayHandleBack():'exit'"
            ) { result ->
                handlingBackEval = false
                if (result != "\"handled\"") {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        }
    }

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != YPlayPlaybackService.ACTION_PLAYER_COMMAND) return
            val cmd = intent.getStringExtra(YPlayPlaybackService.EXTRA_COMMAND) ?: return
            val safeCmd = JSONObject.quote(cmd)
            dispatchJs("window.__yplayOnNativeCommand?.($safeCmd);")
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        dispatchJs("window.__yplayOnPermissionsUpdated?.();")
    }

    private val pickVideosLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        Thread {
            val entries = uris.mapNotNull { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                DeviceMediaScanner.registerSafUri(this, uri)
            }
            if (entries.isNotEmpty()) {
                val baseUrl = (application as YPlayApplication).localHttpServer.baseUrl
                val json = DeviceMediaScanner.toJsonArrayString(entries, baseUrl)
                runOnUiThread {
                    dispatchJs("window.__yplayOnSafVideosAdded?.($json);")
                }
            }
        }.start()
    }

    private val pickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri == null) return@registerForActivityResult
        Thread {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val collectedUris = collectTreeVideoUris(treeUri, maxFiles = 120, maxDepth = 2)
            val entries = collectedUris.mapNotNull { DeviceMediaScanner.registerSafUri(this, it) }
            if (entries.isNotEmpty()) {
                val baseUrl = (application as YPlayApplication).localHttpServer.baseUrl
                val json = DeviceMediaScanner.toJsonArrayString(entries, baseUrl)
                runOnUiThread {
                    dispatchJs("window.__yplayOnSafVideosAdded?.($json);")
                }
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
                val qName = JSONObject.quote(name)
                val qText = JSONObject.quote(text)
                runOnUiThread {
                    dispatchJs("window.__yplayOnSubtitleFileLoaded?.($qName, $qText);")
                }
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
        getSharedPreferences("yplay_prefs", Context.MODE_PRIVATE).edit()
            .putString("dl_tree_uri", treeUri.toString())
            .putString("dl_tree_label", label)
            .apply()
        val payload = JSONObject().apply {
            put("hasCustom", true)
            put("uri", treeUri.toString())
            put("label", label)
        }.toString()
        dispatchJs("window.__yplayOnDownloadFolderPicked?.($payload);")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#000000"))
        }

        nativeStageContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
            clipChildren = true
            clipToPadding = true
        }
        nativeTextureView = TextureView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        nativeStageContainer.addView(nativeTextureView)

        assetLoader = WebViewAssetLoader.Builder()
            .setDomain(APP_ASSETS_DOMAIN)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        bridge = AndroidBridge(this)

        nativeMediaEngine = NativeMediaEngine(
            context = this,
            stageContainer = nativeStageContainer,
            textureView = nativeTextureView
        ) { eventJson ->
            dispatchJs("window.__yplayOnNativeMediaEvent?.($eventJson);")
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#000000"))
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
        }

        configureWebView(webView)
        rootContainer.addView(nativeStageContainer)
        rootContainer.addView(webView)
        setContentView(rootContainer)

        applySystemBarTheme(isDark = true)
        installInsetsListener()

        onBackPressedDispatcher.addCallback(this, backPressedCallback)

        ContextCompat.registerReceiver(
            this,
            commandReceiver,
            IntentFilter(YPlayPlaybackService.ACTION_PLAYER_COMMAND),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        queueIncomingIntent(intent, dispatchIfReady = false)

        if (!hasMediaAccess()) {
            requestInitialPermissions()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }

        webView.loadUrl("https://$APP_ASSETS_DOMAIN/assets/index.html")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        queueIncomingIntent(intent, dispatchIfReady = true)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onPause() {
        val keepPlayingInBackground = inPlayerContext && playerIsPlaying && backgroundPlayActive
        if (!isInPictureInPictureMode && !keepPlayingInBackground) {
            webView.onPause()
        }
        super.onPause()
    }

    override fun onStop() {
        if (!isChangingConfigurations && !isInPictureInPictureMode && inPlayerContext && playerIsPlaying) {
            if (!backgroundPlayActive) {
                nativeMediaEngine.control("pause")
                dispatchJs("window.__yplayOnNativeCommand?.('pause');")
            }
        }
        super.onStop()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // On Android 10-11 (API 29-30), setAutoEnterEnabled doesn't exist: enter PiP explicitly when leaving via Home
        if (!isInPictureInPictureMode && inPlayerContext && playerIsPlaying && !audioOnlyActive && supportsPip()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                enterPlayerPip(true, lastVideoWidth, lastVideoHeight)
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(commandReceiver) }
        runCatching { nativeMediaEngine.release() }
        YPlayPlaybackService.stop(this)
        webView.destroy()
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        dispatchJs("window.__yplayOnPipChanged?.($isInPictureInPictureMode);")
        if (!isInPictureInPictureMode) {
            updatePipParams(inPlayerContext, playerIsPlaying, lastVideoWidth, lastVideoHeight)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val handled = super.onKeyDown(keyCode, event)
            window.decorView.postDelayed({
                val vol = bridge.getVolume()
                dispatchJs("window.__yplayOnHardwareVolumeChanged?.($vol);")
            }, 40L)
            return handled
        }
        return super.onKeyDown(keyCode, event)
    }

    fun hasMediaAccess(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= 34 -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) ==
                    PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    ) == PackageManager.PERMISSION_GRANTED
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) ==
                    PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    fun requestMediaPermissionsFromJs() {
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

    private fun requestInitialPermissions() {
        requestMediaPermissionsFromJs()
    }

    fun launchVideoPicker() {
        pickVideosLauncher.launch(arrayOf("video/*"))
    }

    fun launchFolderPicker() {
        pickFolderLauncher.launch(null)
    }

    fun launchSubtitlePicker() {
        pickSubtitleLauncher.launch(
            arrayOf("text/vtt", "application/x-subrip", "text/plain", "*/*")
        )
    }

    fun launchDownloadFolderPicker() {
        pickDownloadFolderLauncher.launch(null)
    }

    fun getSavedDownloadFolderJson(): String {
        val prefs = getSharedPreferences("yplay_prefs", Context.MODE_PRIVATE)
        val uri = prefs.getString("dl_tree_uri", null)
        val label = prefs.getString("dl_tree_label", null)
        return JSONObject().apply {
            put("hasCustom", !uri.isNullOrBlank())
            put("uri", uri.orEmpty())
            put("label", label.orEmpty())
        }.toString()
    }

    fun applySystemBarTheme(isDark: Boolean) {
        lastIsDarkTheme = isDark
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isDark
        controller.isAppearanceLightNavigationBars = !isDark
        val bgColor = Color.parseColor(if (isDark) "#000000" else "#F3F4F7")
        rootContainer.setBackgroundColor(bgColor)
        if (!nativeStageVisible) {
            webView.setBackgroundColor(bgColor)
        }
        @Suppress("DEPRECATION")
        runCatching {
            setTaskDescription(android.app.ActivityManager.TaskDescription(null, null, bgColor))
        }
    }

    fun playNativeMedia(specJson: String) {
        nativeMediaEngine.playFromSpecJson(specJson)
    }

    fun updateNativeStageRect(leftDp: Float, topDp: Float, widthDp: Float, heightDp: Float, visible: Boolean) {
        runOnUiThread {
            val show = visible && widthDp > 2f && heightDp > 2f
            nativeStageVisible = show
            nativeMediaEngine.updateStageRect(leftDp, topDp, widthDp, heightDp, show)
            val bgColor = if (show) Color.TRANSPARENT else Color.parseColor(if (lastIsDarkTheme) "#000000" else "#F3F4F7")
            webView.setBackgroundColor(bgColor)
        }
    }

    fun controlNativeMedia(command: String, arg: String?) {
        nativeMediaEngine.control(command, arg)
    }

    fun selectNativeCandidate(index: Int) {
        nativeMediaEngine.selectCandidate(index)
    }

    fun updateNativeEqualizer(enabled: Boolean, bassPct: Int, bandsJson: String) {
        nativeMediaEngine.updateEqualizer(enabled, bassPct, bandsJson)
    }

    fun stopNativeMediaAndPark() {
        runOnUiThread {
            nativeStageVisible = false
            nativeMediaEngine.stopAndParkWarm()
            webView.setBackgroundColor(Color.parseColor(if (lastIsDarkTheme) "#000000" else "#F3F4F7"))
        }
    }

    fun applyFullscreenState(fullscreen: Boolean, orientationMode: String) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = when (orientationMode.lowercase()) {
                "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            applySystemBarTheme(lastIsDarkTheme)
        }
    }

    fun supportsPip(): Boolean {
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    fun setBackgroundPlayActive(enabled: Boolean) {
        backgroundPlayActive = enabled
    }

    fun setAudioOnlyActive(enabled: Boolean) {
        audioOnlyActive = enabled
        updatePipParams(inPlayerContext, playerIsPlaying, lastVideoWidth, lastVideoHeight)
    }

    fun updatePipParams(inPlayer: Boolean, playing: Boolean, width: Int, height: Int) {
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

    fun enterPlayerPip(playing: Boolean, width: Int, height: Int) {
        if (!supportsPip()) return
        if (width > 0 && height > 0) {
            lastVideoWidth = width
            lastVideoHeight = height
        }
        inPlayerContext = true
        playerIsPlaying = playing
        runCatching {
            val params = buildPipParams(playing, lastVideoWidth, lastVideoHeight, autoEnter = playing)
            enterPictureInPictureMode(params)
        }
    }

    fun consumePendingLaunchMediaJson(): String? {
        val copy = pendingLaunchJson
        pendingLaunchJson = null
        return copy
    }

    private fun buildPipParams(
        playing: Boolean,
        width: Int,
        height: Int,
        autoEnter: Boolean
    ): PictureInPictureParams {
        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(9)
        val ratio = safeW.toFloat() / safeH.toFloat()
        val clampedRatio = when {
            ratio < 0.42f -> Rational(42, 100)
            ratio > 2.35f -> Rational(235, 100)
            else -> Rational(safeW, safeH)
        }

        val actions = listOf(
            pipAction(
                reqCode = 301,
                iconRes = android.R.drawable.ic_media_rew,
                title = "Back 10s",
                cmd = "seek_back"
            ),
            pipAction(
                reqCode = 302,
                iconRes = if (playing) R.drawable.ic_notification_pause else R.drawable.ic_notification_play,
                title = if (playing) "Pause" else "Play",
                cmd = if (playing) "pause" else "play"
            ),
            pipAction(
                reqCode = 303,
                iconRes = android.R.drawable.ic_media_ff,
                title = "Forward 10s",
                cmd = "seek_fwd"
            )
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
        val intent = Intent(YPlayPlaybackService.ACTION_PLAYER_COMMAND)
            .setPackage(packageName)
            .putExtra(YPlayPlaybackService.EXTRA_COMMAND, cmd)
        val pending = PendingIntent.getBroadcast(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(
            Icon.createWithResource(this, iconRes),
            title,
            title,
            pending
        )
    }

    private fun configureWebView(wv: WebView) {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        wv.addJavascriptInterface(bridge, "AndroidBridge")

        wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                // Prevent popup browser windows from video embeds
                return false
            }
        }

        wv.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url.toString()
                if (url.startsWith("https://$APP_ASSETS_DOMAIN/")) {
                    return false
                }
                if (!request.isForMainFrame) {
                    return false
                }
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    val payload = JSONObject().apply {
                        put("kind", "stream")
                        put("url", url)
                    }.toString()
                    dispatchJs("window.__yplayOpenIncomingMedia?.($payload);")
                    return true
                }
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                webPageLoaded = true
                dispatchJs("window.__yplaySetSafeArea?.($safeTopDp, $safeRightDp, $safeBottomDp, $safeLeftDp);")
                ViewCompat.requestApplyInsets(rootContainer)
                pendingLaunchJson?.let { queued ->
                    pendingLaunchJson = null
                    dispatchJs("window.__yplayOpenIncomingMedia?.($queued);")
                }
            }
        }
    }

    fun getSafeAreaInsetsJson(): String {
        return JSONObject().apply {
            put("top", safeTopDp)
            put("right", safeRightDp)
            put("bottom", safeBottomDp)
            put("left", safeLeftDp)
        }.toString()
    }

    private fun installInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            safeTopDp = (bars.top / density).toInt()
            safeRightDp = (bars.right / density).toInt()
            safeBottomDp = (bars.bottom / density).toInt()
            safeLeftDp = (bars.left / density).toInt()
            dispatchJs("window.__yplaySetSafeArea?.($safeTopDp, $safeRightDp, $safeBottomDp, $safeLeftDp);")
            windowInsets
        }
    }

    private fun queueIncomingIntent(intent: Intent?, dispatchIfReady: Boolean) {
        if (intent == null) return
        val action = intent.action ?: return

        val payloadJson: String? = when (action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                val extractedUrl = extractFirstHttpUrl(sharedText) ?: sharedText
                if (extractedUrl.startsWith("http://", true) || extractedUrl.startsWith("https://", true)) {
                    JSONObject().apply {
                        put("kind", "stream")
                        put("url", extractedUrl)
                    }.toString()
                } else null
            }

            Intent.ACTION_VIEW -> {
                val dataUri = intent.data
                val raw = dataUri?.toString().orEmpty()
                if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                    JSONObject().apply {
                        put("kind", "stream")
                        put("url", raw)
                    }.toString()
                } else if (dataUri != null) {
                    val entry = DeviceMediaScanner.registerSafUri(this, dataUri)
                    if (entry != null) {
                        val baseUrl = (application as YPlayApplication).localHttpServer.baseUrl
                        val itemJson = JSONObject(
                            DeviceMediaScanner.toJsonArrayString(listOf(entry), baseUrl)
                                .removePrefix("[")
                                .removeSuffix("]")
                        )
                        JSONObject().apply {
                            put("kind", "local")
                            put("item", itemJson)
                        }.toString()
                    } else null
                } else null
            }

            else -> null
        }

        if (payloadJson == null) return
        if (dispatchIfReady && webPageLoaded) {
            dispatchJs("window.__yplayOpenIncomingMedia?.($payloadJson);")
        } else {
            pendingLaunchJson = payloadJson
        }
    }

    fun dispatchJs(script: String) {
        if (!webPageLoaded) return
        if (Thread.currentThread() === mainLooper.thread) {
            webView.evaluateJavascript(script, null)
        } else {
            webView.post { webView.evaluateJavascript(script, null) }
        }
    }

    private fun collectTreeVideoUris(treeUri: Uri, maxFiles: Int, maxDepth: Int): List<Uri> {
        val result = ArrayList<Uri>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return result
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(rootDocId to 0)

        while (queue.isNotEmpty() && result.size < maxFiles) {
            val (docId, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            runCatching {
                contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext() && result.size < maxFiles) {
                        if (idIdx < 0 || mimeIdx < 0) continue
                        val childId = cursor.getString(idIdx) ?: continue
                        val mime = cursor.getString(mimeIdx) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < maxDepth) {
                                queue.add(childId to (depth + 1))
                            }
                        } else if (mime.startsWith("video/")) {
                            result += DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        }
                    }
                }
            }
        }
        return result
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun readTextLimited(uri: Uri, maxBytes: Int): String? {
        return runCatching {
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
    }

    private fun extractFirstHttpUrl(text: String): String? {
        return Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
            .find(text)
            ?.value
    }

    companion object {
        private const val APP_ASSETS_DOMAIN = "appassets.androidplatform.net"
    }
}
