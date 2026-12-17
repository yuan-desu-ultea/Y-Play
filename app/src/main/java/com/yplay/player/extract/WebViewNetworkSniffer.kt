package com.yplay.player.extract

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.yplay.player.data.CookieStore
import com.yplay.player.data.SettingsStore
import com.yplay.player.extractor.SharedHttpClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.lang.ref.WeakReference
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/**
 * Cross-device hardened WebView network sniffer (B4):
 * - Attaches a transparent 1px WebView to the active root ViewGroup when hosted in Activity
 * - Polls every 500ms after page finish instead of arbitrary early cutoffs
 * - Hooks JS fetch / XHR / MediaSource URL.createObjectURL & skips blob:/data:
 * - Guest-first cookies unless user explicitly enabled allowOptionalSiteCookies
 * - Strips Range / Accept-Encoding / X-Requested-With / Sec-Fetch-* from captured headers
 * - Cleans up WebView under withContext(NonCancellable + Dispatchers.Main)
 */
class WebViewNetworkSniffer(
    private val appContext: Context,
    private val timeoutMs: Long = DEFAULT_SNIFF_TIMEOUT_MS
) : MediaExtractor {

    override val name: String = "WebViewSniffer"

    override fun canHandle(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    override suspend fun extract(url: String): SniffResult? {
        val result = withTimeoutOrNull(timeoutMs) {
            sniffInAttachedWebView(url.trim())
        }
        return result?.takeIf { it.candidates.isNotEmpty() }
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private suspend fun sniffInAttachedWebView(targetUrl: String): SniffResult? {
        val deferred = CompletableDeferred<SniffResult?>()
        val mainHandler = Handler(Looper.getMainLooper())
        val captured = CopyOnWriteArrayList<MediaCandidate>()
        var webViewRef: WebView? = null
        var pageTitle: String? = null
        var pollRunnable: Runnable? = null
        var lastCaptureMs = AtomicLong(0L)
        var lastHttpErrorCode = 0
        var finishedLoading = false
        val startedMs = System.currentTimeMillis()
        val allowCookies = SettingsStore.get(appContext).current.allowOptionalSiteCookies

        mainHandler.post {
            try {
                val realUa = runCatching { WebSettings.getDefaultUserAgent(appContext) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: MediaSniffer.DEFAULT_UA
                val wv = WebView(appContext)
                webViewRef = wv

                val cm = CookieManager.getInstance()
                if (allowCookies) {
                    cm.setAcceptCookie(true)
                    runCatching { cm.setAcceptThirdPartyCookies(wv, true) }
                    CookieStore.get(appContext).cookieHeaderForUrl(targetUrl)?.let { cookieHeader ->
                        cookieHeader.split(';').forEach { pair ->
                            val p = pair.trim()
                            if (p.contains('=')) runCatching { cm.setCookie(targetUrl, p) }
                        }
                        runCatching { cm.flush() }
                    }
                } else {
                    // Guest mode: do not pre-inject site session cookies
                    cm.setAcceptCookie(false)
                    runCatching { cm.setAcceptThirdPartyCookies(wv, false) }
                }

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportMultipleWindows(false)
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    userAgentString = realUa
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                }

                val host = hostContainerRef?.get()
                if (host != null && host.isAttachedToWindow) {
                    wv.alpha = 0f
                    wv.isClickable = false
                    wv.isFocusable = false
                    host.addView(wv, ViewGroup.LayoutParams(1, 1))
                } else {
                    wv.measure(
                        View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                    )
                    wv.layout(0, 0, 1080, 1920)
                }
                runCatching { wv.onResume() }

                val targetHost = runCatching { URI(targetUrl).host?.lowercase().orEmpty() }.getOrElse { "" }

                fun addCapturedUrl(
                    rawUrl: String,
                    hdrs: Map<String, String> = emptyMap(),
                    bonus: Int = 15,
                    mimeHint: String? = null
                ) {
                    val reqUrl = rawUrl.trim()
                    val low = reqUrl.lowercase()
                    if (!reqUrl.startsWith("http") || low.startsWith("blob:") || low.startsWith("data:")) return
                    val kind = kindOf(reqUrl, mimeHint) ?: return
                    if (HtmlMediaParser.JUNK.containsMatchIn(low) || HtmlMediaParser.AD.containsMatchIn(low)) return

                    val candHost = runCatching { URI(reqUrl).host?.lowercase().orEmpty() }.getOrElse { "" }
                    val sameSite = targetHost.isNotEmpty() && (candHost == targetHost || candHost.endsWith(".$targetHost"))

                    val outHdrs = sanitizeCapturedHeaders(
                        raw = hdrs,
                        realUa = realUa,
                        referer = targetUrl,
                        sameSiteCookies = if (allowCookies && sameSite) runCatching { cm.getCookie(reqUrl) }.getOrNull() else null
                    )
                    val score = HtmlMediaParser.score(low, kind, bonus)
                    if (captured.none { it.url == reqUrl }) {
                        captured.add(MediaCandidate(reqUrl, kind, mimeHint, score, outHdrs))
                        lastCaptureMs.set(System.currentTimeMillis())
                    }
                }

                val bridge = object {
                    @JavascriptInterface
                    fun onCandidate(url: String?, mime: String?) {
                        if (!url.isNullOrBlank()) addCapturedUrl(url, emptyMap(), 22, mime)
                    }
                }
                wv.addJavascriptInterface(bridge, "YPlaySniff")

                val poll = object : Runnable {
                    override fun run() {
                        if (deferred.isCompleted) return
                        val elapsed = System.currentTimeMillis() - startedMs
                        val lastHit = lastCaptureMs.get()
                        val hasPriority = captured.any { it.kind == MediaKind.HLS || it.kind == MediaKind.DASH }
                        val quietSinceHit = lastHit > 0L && (System.currentTimeMillis() - lastHit) >= 1_000L

                        if ((captured.isNotEmpty() && (hasPriority && quietSinceHit || (finishedLoading && quietSinceHit))) ||
                            elapsed >= timeoutMs - 400L
                        ) {
                            val ranked = captured.distinctBy { it.url }.sortedByDescending { it.score }
                            if (ranked.isNotEmpty()) {
                                deferred.complete(
                                    SniffResult(
                                        pageUrl = targetUrl,
                                        title = pageTitle,
                                        thumbnail = null,
                                        candidates = ranked,
                                        extractorName = name
                                    )
                                )
                            } else if (lastHttpErrorCode in setOf(401, 403, 429)) {
                                val reason = when (lastHttpErrorCode) {
                                    401 -> ExtractFailureReason.NEEDS_SIGN_IN
                                    429 -> ExtractFailureReason.RATE_LIMITED
                                    else -> ExtractFailureReason.SITE_BLOCKED
                                }
                                deferred.completeExceptionally(
                                    ExtractGateException(reason, lastHttpErrorCode, "WebView HTTP $lastHttpErrorCode")
                                )
                            } else {
                                deferred.complete(null)
                            }
                            return
                        }

                        // Poll DOM / PerformanceResourceTiming every 500ms
                        wv.evaluateJavascript(DOM_PROBE_SCRIPT) { jsonRes ->
                            runCatching {
                                val trimmed = jsonRes?.trim().orEmpty()
                                if (trimmed.isNotEmpty() && trimmed != "null") {
                                    val arr = if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                                        JSONArray(org.json.JSONTokener(trimmed).nextValue().toString())
                                    } else {
                                        JSONArray(trimmed)
                                    }
                                    for (i in 0 until arr.length()) {
                                        addCapturedUrl(arr.optString(i), emptyMap(), 24)
                                    }
                                }
                            }
                        }
                        mainHandler.postDelayed(this, SNIFF_POLL_INTERVAL_MS)
                    }
                }
                pollRunnable = poll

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
                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view?.evaluateJavascript(HOOK_INJECT_SCRIPT, null)
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (request?.isForMainFrame == true) {
                            lastHttpErrorCode = errorResponse?.statusCode ?: 0
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString()?.trim().orEmpty()
                        if (reqUrl.startsWith("http")) {
                            val reqHost = request?.url?.host?.trim().orEmpty()
                            if (request?.isForMainFrame == false && reqHost.isNotEmpty() &&
                                SharedHttpClient.instance.dnsResolver.isHostKnownBlocked(reqHost)
                            ) {
                                return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                            }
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
                        finishedLoading = true
                        view?.evaluateJavascript(HOOK_INJECT_SCRIPT, null)
                    }
                }

                mainHandler.postDelayed(poll, SNIFF_POLL_INTERVAL_MS)
                wv.loadUrl(targetUrl)
            } catch (t: Throwable) {
                Log.w("YPlayWvSniffer", "WebView sniffer failed", t)
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        return try {
            deferred.await()
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                pollRunnable?.let { mainHandler.removeCallbacks(it) }
                runCatching {
                    webViewRef?.onPause()
                    webViewRef?.stopLoading()
                    (webViewRef?.parent as? ViewGroup)?.removeView(webViewRef)
                    webViewRef?.destroy()
                }
                webViewRef = null
            }
        }
    }

    companion object {
        private const val DEFAULT_SNIFF_TIMEOUT_MS = 12_000L
        private const val SNIFF_POLL_INTERVAL_MS = 500L

        @Volatile
        private var hostContainerRef: WeakReference<ViewGroup>? = null

        fun setHostContainer(container: ViewGroup?) {
            hostContainerRef = container?.let { WeakReference(it) }
        }

        private val STRIPPED_REQUEST_HEADERS = setOf(
            "range",
            "accept-encoding",
            "x-requested-with",
            "host",
            "connection",
            "content-length"
        )

        internal fun sanitizeCapturedHeaders(
            raw: Map<String, String>,
            realUa: String,
            referer: String,
            sameSiteCookies: String?
        ): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for ((k, v) in raw) {
                if (k.isBlank() || v.isBlank()) continue
                val low = k.lowercase()
                if (low in STRIPPED_REQUEST_HEADERS || low.startsWith("sec-fetch-") || low == "cookie") continue
                out[k] = v
            }
            if (out.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                out["User-Agent"] = realUa
            }
            if (out.keys.none { it.equals("Referer", ignoreCase = true) }) {
                out["Referer"] = referer
            }
            runCatching { URI(referer) }.getOrNull()?.let { u ->
                if (out.keys.none { it.equals("Origin", ignoreCase = true) }) {
                    out["Origin"] = "${u.scheme}://${u.authority}"
                }
            }
            if (!sameSiteCookies.isNullOrBlank()) {
                out["Cookie"] = sameSiteCookies
            }
            return out
        }

        private const val HOOK_INJECT_SCRIPT = """
            (function() {
              if (window.__ypSniffHooked) return;
              window.__ypSniffHooked = true;
              function report(u, m) {
                try {
                  if (typeof u === 'string' && u.indexOf('http') === 0 && window.YPlaySniff) {
                    window.YPlaySniff.onCandidate(u, m || '');
                  }
                } catch(e) {}
              }
              if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function(input) {
                  try { report(typeof input === 'string' ? input : (input && input.url), ''); } catch(e) {}
                  return origFetch.apply(this, arguments);
                };
              }
              if (window.XMLHttpRequest) {
                var origOpen = XMLHttpRequest.prototype.open;
                XMLHttpRequest.prototype.open = function(method, url) {
                  try { report(url, ''); } catch(e) {}
                  return origOpen.apply(this, arguments);
                };
              }
              if (window.URL && URL.createObjectURL) {
                var origObj = URL.createObjectURL;
                URL.createObjectURL = function(obj) {
                  var res = origObj.apply(this, arguments);
                  try {
                    var vids = document.querySelectorAll('video, source');
                    for (var i = 0; i < vids.length; i++) {
                      var s = vids[i].src || vids[i].getAttribute('data-src');
                      if (s && s.indexOf('http') === 0) report(s, '');
                    }
                  } catch(e) {}
                  return res;
                };
              }
            })();
        """

        private const val DOM_PROBE_SCRIPT = """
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
        """
    }
}
