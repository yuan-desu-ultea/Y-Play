package com.yplay.player.extract

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.yplay.player.data.CookieStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Cross-device hardened WebView network sniffer for JS-rendered pages whose static HTML hides streams.
 * Uses real device WebView Chromium User-Agent, phone viewport layout (for IntersectionObserver lazy players),
 * iframe/performance resource inspection, and cookie synchronization across Android 10-16 OEM WebViews.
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
        var settledFinish: Runnable? = null

        mainHandler.post {
            try {
                val realUa = runCatching { WebSettings.getDefaultUserAgent(appContext) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: MediaSniffer.DEFAULT_UA
                val wv = WebView(appContext)
                webViewRef = wv

                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                runCatching { cm.setAcceptThirdPartyCookies(wv, true) }
                CookieStore.get(appContext).cookieHeaderForUrl(targetUrl)?.let { cookieHeader ->
                    cookieHeader.split(';').forEach { pair ->
                        val p = pair.trim()
                        if (p.contains('=')) runCatching { cm.setCookie(targetUrl, p) }
                    }
                    runCatching { cm.flush() }
                }

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportMultipleWindows(false)
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    userAgentString = realUa
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }
                // Non-zero phone viewport ensures responsive JS players & IntersectionObserver mount cleanly across OEM WebViews.
                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                )
                wv.layout(0, 0, 1080, 1920)
                runCatching { wv.onResume() }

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
                fun scheduleFinish(delayMs: Long) {
                    settledFinish?.let { mainHandler.removeCallbacks(it) }
                    settledFinish = finishRunnable
                    mainHandler.postDelayed(finishRunnable, delayMs)
                }

                fun addCapturedUrl(
                    rawUrl: String,
                    hdrs: Map<String, String> = emptyMap(),
                    bonus: Int = 15,
                    mimeHint: String? = null
                ) {
                    val reqUrl = rawUrl.trim()
                    if (!reqUrl.startsWith("http")) return
                    val kind = kindOf(reqUrl, mimeHint) ?: return
                    val low = reqUrl.lowercase()
                    if (HtmlMediaParser.JUNK.containsMatchIn(low) || HtmlMediaParser.AD.containsMatchIn(low)) return
                    val outHdrs = LinkedHashMap<String, String>(hdrs)
                    if (outHdrs.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                        outHdrs["User-Agent"] = realUa
                    }
                    if (outHdrs.keys.none { it.equals("Referer", ignoreCase = true) }) {
                        outHdrs["Referer"] = targetUrl
                    }
                    runCatching { URI(targetUrl) }.getOrNull()?.let { u ->
                        if (outHdrs.keys.none { it.equals("Origin", ignoreCase = true) }) {
                            outHdrs["Origin"] = "${u.scheme}://${u.authority}"
                        }
                    }
                    val mergedCookies = listOfNotNull(
                        runCatching { cm.getCookie(reqUrl) }.getOrNull()?.takeIf { it.isNotBlank() },
                        runCatching { cm.getCookie(targetUrl) }.getOrNull()?.takeIf { it.isNotBlank() }
                    ).distinct().joinToString("; ")
                    if (mergedCookies.isNotBlank() && outHdrs.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                        outHdrs["Cookie"] = mergedCookies
                    }
                    val score = HtmlMediaParser.score(low, kind, bonus)
                    captured.add(MediaCandidate(reqUrl, kind, mimeHint, score, outHdrs))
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

                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString()?.trim().orEmpty()
                        if (reqUrl.startsWith("http")) {
                            val hdrs = LinkedHashMap<String, String>()
                            var acceptMime: String? = null
                            request?.requestHeaders?.forEach { (k, v) ->
                                if (!k.isNullOrBlank() && !v.isNullOrBlank()) {
                                    hdrs[k] = v
                                    if (k.equals("Accept", ignoreCase = true)) {
                                        val lowV = v.lowercase()
                                        if (lowV.contains("mpegurl")) acceptMime = "application/vnd.apple.mpegurl"
                                        else if (lowV.contains("dash+xml")) acceptMime = "application/dash+xml"
                                    }
                                }
                            }
                            addCapturedUrl(reqUrl, hdrs, 18, acceptMime)
                            val k = kindOf(reqUrl, acceptMime)
                            if (k == MediaKind.HLS || k == MediaKind.DASH) {
                                // Let sub-variants / audio settle briefly instead of cutting off mid-manifest load
                                scheduleFinish(1400L)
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
                        // Nudge lazy HTML5 players + gather video tags, same-origin iframe sources, and Resource Timing URLs.
                        view?.evaluateJavascript(
                            """
                            (function() {
                              var out = [];
                              function collectFrom(doc) {
                                if (!doc) return;
                                var vids = doc.querySelectorAll('video, audio, source');
                                for (var i = 0; i < vids.length; i++) {
                                  var el = vids[i];
                                  try { if (el.tagName === 'VIDEO' && el.paused) { el.muted = true; el.play(); } } catch(e) {}
                                  var src = el.currentSrc || el.src || el.getAttribute('data-src');
                                  if (src && src.indexOf('http') === 0) out.push(src);
                                }
                                try {
                                  var perf = doc.defaultView && doc.defaultView.performance;
                                  if (perf && perf.getEntriesByType) {
                                    var res = perf.getEntriesByType('resource') || [];
                                    for (var j = 0; j < res.length; j++) {
                                      var n = res[j].name || '';
                                      if (n.indexOf('http') === 0 && (n.indexOf('.m3u8') !== -1 || n.indexOf('.mpd') !== -1 || n.indexOf('.mp4') !== -1 || n.indexOf('mime=video') !== -1)) {
                                        out.push(n);
                                      }
                                    }
                                  }
                                } catch(e) {}
                                var frames = doc.querySelectorAll('iframe');
                                for (var k = 0; k < frames.length; k++) {
                                  try { collectFrom(frames[k].contentDocument); } catch(e) {}
                                }
                              }
                              collectFrom(document);
                              return JSON.stringify(out);
                            })();
                            """.trimIndent()
                        ) { jsonRes ->
                            runCatching {
                                val unquoted = jsonRes.trim().let {
                                    if (it.startsWith("\"") && it.endsWith("\"")) {
                                        JSONArray(org.json.JSONTokener(it).nextValue().toString())
                                    } else {
                                        JSONArray(it)
                                    }
                                }
                                for (i in 0 until unquoted.length()) {
                                    addCapturedUrl(unquoted.optString(i), emptyMap(), 24)
                                }
                            }
                        }
                        if (captured.isNotEmpty()) {
                            scheduleFinish(1600L)
                        } else {
                            scheduleFinish(2800L)
                        }
                    }
                }

                scheduleFinish(SNIFF_TIMEOUT_MS - 600L)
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
                settledFinish?.let { mainHandler.removeCallbacks(it) }
                runCatching {
                    webViewRef?.onPause()
                    webViewRef?.stopLoading()
                    webViewRef?.destroy()
                }
                webViewRef = null
            }
        }
    }

    companion object {
        private const val SNIFF_TIMEOUT_MS = 12_000L
    }
}
