package com.yplay.player.extract

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Last-resort hidden WebView network sniffer for JS-rendered pages whose static HTML hides streams.
 * Intercepts live network requests for .m3u8, .mpd, .mp4, and .webm along with Referer/Origin/Cookie/UA.
 */
class WebViewNetworkSniffer(private val appContext: Context) : MediaExtractor {

    override val name: String = "WebViewSniffer"

    override fun canHandle(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    override suspend fun extract(url: String): SniffResult? {
        val result = withTimeoutOrNull(SNIFF_TIMEOUT_MS) {
            sniffInHiddenWebView(url.trim())
        }
        return result?.takeIf { it.candidates.isNotEmpty() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffInHiddenWebView(targetUrl: String): SniffResult? {
        val deferred = CompletableDeferred<SniffResult?>()
        val mainHandler = Handler(Looper.getMainLooper())
        val captured = CopyOnWriteArrayList<MediaCandidate>()
        var webViewRef: WebView? = null
        var pageTitle: String? = null
        var finishRunnableRef: Runnable? = null

        mainHandler.post {
            try {
                val wv = WebView(appContext)
                webViewRef = wv
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportMultipleWindows(false)
                    userAgentString = MediaSniffer.DEFAULT_UA
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }

                wv.webChromeClient = object : WebChromeClient() {
                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: android.os.Message?
                    ): Boolean = false

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) pageTitle = title.trim()
                    }
                }

                val finishRunnable = Runnable {
                    if (!deferred.isCompleted) {
                        val ranked = captured.distinctBy { it.url }.sortedByDescending { it.score }
                        deferred.complete(
                            if (ranked.isEmpty()) null
                            else SniffResult(
                                pageUrl = targetUrl,
                                title = pageTitle,
                                thumbnail = null,
                                candidates = ranked,
                                extractorName = name
                            )
                        )
                    }
                }
                finishRunnableRef = finishRunnable

                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString()?.trim().orEmpty()
                        if (reqUrl.startsWith("http")) {
                            val kind = kindOf(reqUrl, null)
                            val low = reqUrl.lowercase()
                            if (kind != null && !HtmlMediaParser.JUNK.containsMatchIn(low) && !HtmlMediaParser.AD.containsMatchIn(low)) {
                                val hdrs = LinkedHashMap<String, String>()
                                request?.requestHeaders?.forEach { (k, v) ->
                                    if (!k.isNullOrBlank() && !v.isNullOrBlank()) hdrs[k] = v
                                }
                                if (hdrs.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                                    hdrs["User-Agent"] = MediaSniffer.DEFAULT_UA
                                }
                                if (hdrs.keys.none { it.equals("Referer", ignoreCase = true) }) {
                                    hdrs["Referer"] = targetUrl
                                }
                                runCatching { URI(targetUrl) }.getOrNull()?.let { u ->
                                    if (hdrs.keys.none { it.equals("Origin", ignoreCase = true) }) {
                                        hdrs["Origin"] = "${u.scheme}://${u.authority}"
                                    }
                                }
                                runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { ck ->
                                        if (hdrs.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                                            hdrs["Cookie"] = ck
                                        }
                                    }

                                val score = HtmlMediaParser.score(low, kind, 15)
                                val cand = MediaCandidate(reqUrl, kind, null, score, hdrs)
                                captured.add(cand)
                                if (kind == MediaKind.HLS || kind == MediaKind.DASH || captured.size >= 3) {
                                    mainHandler.postDelayed(finishRunnable, 450L)
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val u = request?.url?.toString().orEmpty()
                        return !(u.startsWith("http://") || u.startsWith("https://"))
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        mainHandler.postDelayed(finishRunnable, 1800L)
                    }
                }

                mainHandler.postDelayed(finishRunnable, SNIFF_TIMEOUT_MS - 500L)
                wv.loadUrl(targetUrl)
            } catch (t: Throwable) {
                Log.w("YPlayWvSniffer", "WebView sniffer failed", t)
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        return try {
            deferred.await()
        } finally {
            withContext(Dispatchers.Main) {
                finishRunnableRef?.let { mainHandler.removeCallbacks(it) }
                runCatching {
                    webViewRef?.stopLoading()
                    webViewRef?.destroy()
                }
                webViewRef = null
            }
        }
    }

    companion object {
        private const val SNIFF_TIMEOUT_MS = 8_500L
    }
}
