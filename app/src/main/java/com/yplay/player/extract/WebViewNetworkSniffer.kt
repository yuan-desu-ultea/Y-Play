package com.yplay.player.extract

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.yplay.player.data.CookieStore
import com.yplay.player.data.SettingsStore
import com.yplay.player.extractor.SharedHttpClient
import com.yplay.player.extractor.StreamPicker
import com.yplay.player.extractor.YPlayLocalDnsProxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Cross-device hardened WebView network sniffer with integrated backend DNS proxy enforcement
 * (`ProxyController` -> [YPlayLocalDnsProxy] -> [YPlayDnsResolver]) and backend-only Popup, Ad,
 * Overlay, and Stay-on-Site Navigation blocking ([BackendPopupAdBlocker]).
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
        val lastCaptureMs = AtomicLong(0L)
        var lastHttpErrorCode = 0
        var finishedLoading = false
        var initialCrossSiteHops = 0
        var acquiredProxy = false
        val startedMs = System.currentTimeMillis()
        val allowCookies = SettingsStore.get(appContext).current.allowOptionalSiteCookies
        val dnsResolver = SharedHttpClient.instance.dnsResolver

        mainHandler.post {
            try {
                val realUa = runCatching { WebSettings.getDefaultUserAgent(appContext) }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: MediaSniffer.DEFAULT_UA
                val wv = WebView(appContext)
                webViewRef = wv

                val cm = CookieManager.getInstance()
                // Keep ephemeral cookies enabled so sites can issue CSRF/session tokens for manifests.
                cm.setAcceptCookie(true)
                runCatching { cm.setAcceptThirdPartyCookies(wv, true) }
                if (allowCookies) {
                    val hostForCookies = runCatching { URI(targetUrl).host?.lowercase().orEmpty() }.getOrElse { "" }
                    if (hostForCookies.isNotBlank()) {
                        val origin = "https://$hostForCookies"
                        CookieStore.get(appContext).cookieHeaderForUrl(targetUrl)?.let { cookieHeader ->
                            cookieHeader.split(';').forEach { pair ->
                                val p = pair.trim()
                                if (p.contains('=')) {
                                    // Scope cookies to origin + Path=/ so /graphql, /api, and /embed receive them.
                                    runCatching { cm.setCookie(origin, "$p; Path=/; Secure") }
                                }
                            }
                            runCatching { cm.flush() }
                        }
                    }
                }

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    // Multiple windows + false onCreateWindow drops window.open & target="_blank" popups safely.
                    setSupportMultipleWindows(true)
                    javaScriptCanOpenWindowsAutomatically = false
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
                        android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                        android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY)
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
                    val trimmed = rawUrl.trim()
                    val lowRaw = trimmed.lowercase()
                    if (!lowRaw.startsWith("http") || lowRaw.startsWith("blob:") || lowRaw.startsWith("data:")) return
                    // Strip Meta/Instagram bytestart & byteend partial byte-range chunk params.
                    val reqUrl = StreamPicker.stripByteRangeParams(trimmed)
                    val low = reqUrl.lowercase()
                    if (BackendPopupAdBlocker.isBlockedMediaCandidateUrl(reqUrl)) return
                    val kind = kindOf(reqUrl, mimeHint) ?: return

                    val candHost = runCatching { URI(reqUrl).host?.lowercase().orEmpty() }.getOrElse { "" }
                    val sameSite = targetHost.isNotEmpty() && candHost.isNotEmpty() &&
                        BackendPopupAdBlocker.siteRoot(candHost) == BackendPopupAdBlocker.siteRoot(targetHost)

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
                        val quietMs = if (lastHit > 0L) System.currentTimeMillis() - lastHit else 0L
                        val readyPriority = hasPriority && quietMs >= 1_000L
                        // Wait slightly longer for non-adaptive MP4s so short ad/loop clips don't cut off the main video.
                        val readyProgressive = finishedLoading && quietMs >= 2_500L

                        if ((captured.isNotEmpty() && (readyPriority || readyProgressive)) ||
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
                            } else if (wv.url.orEmpty().lowercase().let { it.contains("/accounts/login") || it.contains("accounts.google.com") }) {
                                deferred.completeExceptionally(
                                    ExtractGateException(ExtractFailureReason.NEEDS_SIGN_IN, 401, "Redirected to login page")
                                )
                            } else {
                                deferred.complete(null)
                            }
                            return
                        }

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
                    ): Boolean {
                        // Silently reject all popup / new-window attempts so sniffer stays on page
                        return false
                    }

                    override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onJsPrompt(
                        view: WebView?,
                        url: String?,
                        message: String?,
                        defaultValue: String?,
                        result: JsPromptResult?
                    ): Boolean {
                        result?.cancel()
                        return true
                    }

                    override fun onJsBeforeUnload(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                        result?.confirm()
                        return true
                    }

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
                            val isMain = request?.isForMainFrame == true
                            if (!isMain && BackendPopupAdBlocker.isBlockedSubresourceUrl(reqUrl) { host ->
                                    // Cache-only check avoids stalling Chromium loader threads; YPlayLocalDnsProxy does live lookups.
                                    dnsResolver.isHostKnownBlocked(host)
                                }
                            ) {
                                return blockedStubResponseFor(reqUrl)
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
                        val u = request?.url?.toString()?.trim().orEmpty()
                        val decision = BackendPopupAdBlocker.evaluateNavigation(
                            initialPageUrl = targetUrl,
                            candidateNavUrl = u,
                            isForMainFrame = request?.isForMainFrame ?: true,
                            hasUserGesture = request?.hasGesture() ?: false,
                            pageFinishedLoading = finishedLoading,
                            initialCrossSiteHops = initialCrossSiteHops,
                            dnsBlockedCheck = { host ->
                                // Cache-only check prevents NetworkOnMainThreadException on UI thread.
                                dnsResolver.isHostKnownBlocked(host)
                            }
                        )
                        if (decision != NavigationDecision.ALLOW) {
                            Log.d("YPlayWvSniffer", "Blocked $decision navigation to ${u.take(90)}")
                            return true
                        }
                        if (request?.isForMainFrame == true) {
                            val navHost = runCatching { URI(u).host.orEmpty() }.getOrElse { "" }
                            if (navHost.isNotEmpty() && BackendPopupAdBlocker.siteRoot(navHost) != BackendPopupAdBlocker.siteRoot(targetHost)) {
                                initialCrossSiteHops++
                            }
                        }
                        return false
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        finishedLoading = true
                        view?.evaluateJavascript(HOOK_INJECT_SCRIPT, null)
                    }
                }

                // Arm ProxyController before loadUrl when custom or filtering DNS is active
                val startLoad = {
                    if (!deferred.isCompleted) {
                        mainHandler.postDelayed(poll, SNIFF_POLL_INTERVAL_MS)
                        wv.loadUrl(targetUrl)
                    }
                }

                if (dnsResolver.isFilteringOrCustomActive() &&
                    WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
                ) {
                    val proxyPort = acquireProxyLeaseLocked()
                    if (proxyPort > 0) {
                        acquiredProxy = true
                        val proxyConfig = ProxyConfig.Builder()
                            .addProxyRule("127.0.0.1:$proxyPort")
                            .addBypassRule("localhost")
                            .addBypassRule("127.0.0.1")
                            .build()
                        ProxyController.getInstance().setProxyOverride(
                            proxyConfig,
                            { runnable -> mainHandler.post(runnable) },
                            startLoad
                        )
                    } else {
                        startLoad()
                    }
                } else {
                    startLoad()
                }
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
                if (acquiredProxy) {
                    releaseProxyLeaseLocked(mainHandler)
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_SNIFF_TIMEOUT_MS = 12_000L
        private const val SNIFF_POLL_INTERVAL_MS = 500L

        @Volatile
        private var hostContainerRef: WeakReference<ViewGroup>? = null
        private val proxyLock = Any()
        private val activeProxyUsers = AtomicInteger(0)

        fun setHostContainer(container: ViewGroup?) {
            hostContainerRef = container?.let { WeakReference(it) }
        }

        private fun acquireProxyLeaseLocked(): Int = synchronized(proxyLock) {
            val port = YPlayLocalDnsProxy.shared.acquirePort()
            activeProxyUsers.incrementAndGet()
            port
        }

        private fun releaseProxyLeaseLocked(mainHandler: Handler) = synchronized(proxyLock) {
            YPlayLocalDnsProxy.shared.releaseLease()
            val remaining = activeProxyUsers.decrementAndGet().coerceAtLeast(0)
            if (remaining == 0 && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                runCatching {
                    ProxyController.getInstance().clearProxyOverride(
                        { runnable -> mainHandler.post(runnable) },
                        { }
                    )
                }
            }
        }

        private fun blockedStubResponseFor(url: String): WebResourceResponse {
            val low = url.lowercase().substringBefore('?')
            return if (low.endsWith(".js") || low.endsWith(".mjs")) {
                WebResourceResponse(
                    "application/javascript",
                    "utf-8",
                    200,
                    "OK",
                    mapOf("Cache-Control" to "no-store"),
                    ByteArrayInputStream("/* blocked */".toByteArray())
                )
            } else {
                WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    200,
                    "OK",
                    mapOf("Cache-Control" to "no-store"),
                    ByteArrayInputStream(ByteArray(0))
                )
            }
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
              var pageOrigin = ((location && location.hostname) || '').toLowerCase();
              function rootHost(h) {
                var p = (h || '').split('.').filter(Boolean);
                return p.length >= 2 ? p.slice(-2).join('.') : h;
              }
              function isOffSiteUrl(u) {
                try {
                  if (!u || typeof u !== 'string') return false;
                  if (u.indexOf('intent:') === 0 || u.indexOf('market:') === 0) return true;
                  if (u.indexOf('http') !== 0) return false;
                  var h = new URL(u, location.href).hostname.toLowerCase();
                  return pageOrigin && rootHost(h) !== rootHost(pageOrigin);
                } catch(e) { return false; }
              }
              try {
                Object.defineProperty(window, 'open', {
                  configurable: true,
                  writable: true,
                  value: function() { return null; }
                });
              } catch(e) { try { window.open = function() { return null; }; } catch(_) {} }
              try {
                if (window.Notification) {
                  Notification.requestPermission = function() { return Promise.resolve('denied'); };
                }
              } catch(e) {}
              try {
                var origAnchorClick = HTMLAnchorElement.prototype.click;
                HTMLAnchorElement.prototype.click = function() {
                  var tgt = (this.target || '').toLowerCase();
                  var href = this.getAttribute('href') || this.href || '';
                  if (tgt === '_blank' || isOffSiteUrl(href)) return;
                  return origAnchorClick.apply(this, arguments);
                };
              } catch(e) {}
              try {
                document.addEventListener('click', function(ev) {
                  var a = ev.target && ev.target.closest ? ev.target.closest('a') : null;
                  if (a) {
                    var tgt = (a.target || '').toLowerCase();
                    var href = a.getAttribute('href') || a.href || '';
                    if (tgt === '_blank' || isOffSiteUrl(href)) {
                      ev.preventDefault();
                      ev.stopPropagation();
                    }
                  }
                }, true);
              } catch(e) {}
              function report(u, m) {
                try {
                  if (!u || typeof u !== 'string' || !window.YPlaySniff) return;
                  var abs = new URL(u, location.href).href;
                  if (abs.indexOf('http') === 0) {
                    window.YPlaySniff.onCandidate(abs, m || '');
                  }
                } catch(e) {}
              }
              function scanJsonText(txt) {
                try {
                  if (!txt || txt.length > 524288) return;
                  var un = txt.replace(/\\\//g, '/')
                    .replace(/\\u0026/gi, '&')
                    .replace(/\\u002f/gi, '/')
                    .replace(/\\u003d/gi, '=')
                    .replace(/\\u003f/gi, '?');
                  var rx = /"(?:video_url|playback_url|browser_native_hd_url|browser_native_sd_url|hls_url|hlsManifestUrl|dashManifestUrl|playAddr)"\s*:\s*"(https?:[^"]+)"/gi;
                  var m;
                  while ((m = rx.exec(un)) !== null) {
                    report(m[1], '');
                  }
                } catch(e) {}
              }
              if (window.fetch) {
                var origFetch = window.fetch;
                window.fetch = function(input) {
                  var reqUrl = typeof input === 'string' ? input : (input && input.url);
                  if (reqUrl) report(reqUrl, '');
                  return origFetch.apply(this, arguments).then(function(resp) {
                    try {
                      var ct = (resp.headers && resp.headers.get('content-type')) || '';
                      var lowCt = ct.toLowerCase();
                      var finalU = resp.url || reqUrl || '';
                      if (lowCt.indexOf('video/') === 0 || lowCt.indexOf('audio/') === 0 ||
                          lowCt.indexOf('mpegurl') !== -1 || lowCt.indexOf('dash+xml') !== -1) {
                        report(finalU, ct);
                      } else if (lowCt.indexOf('json') !== -1 && /(?:graphql|\/api\/|embed|media)/i.test(finalU)) {
                        resp.clone().text().then(scanJsonText).catch(function() {});
                      }
                    } catch(e) {}
                    return resp;
                  });
                };
              }
              if (window.XMLHttpRequest) {
                var origOpen = XMLHttpRequest.prototype.open;
                XMLHttpRequest.prototype.open = function(method, url) {
                  try {
                    this.__ypUrl = url;
                    report(url, '');
                    if (!this.__ypHookedXhr) {
                      this.__ypHookedXhr = true;
                      this.addEventListener('load', function() {
                        try {
                          var ct = (this.getResponseHeader && this.getResponseHeader('content-type')) || '';
                          var lowCt = ct.toLowerCase();
                          var finalU = this.responseURL || this.__ypUrl || '';
                          if (lowCt.indexOf('video/') === 0 || lowCt.indexOf('audio/') === 0 ||
                              lowCt.indexOf('mpegurl') !== -1 || lowCt.indexOf('dash+xml') !== -1) {
                            report(finalU, ct);
                          } else if (lowCt.indexOf('json') !== -1 && /(?:graphql|\/api\/|embed|media)/i.test(finalU)) {
                            if (typeof this.responseText === 'string') scanJsonText(this.responseText);
                          }
                        } catch(e) {}
                      });
                    }
                  } catch(e) {}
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
              function neutralizeTraps(doc) {
                try {
                  var metas = doc.querySelectorAll('meta[http-equiv="refresh" i]');
                  for (var m = 0; m < metas.length; m++) { metas[m].remove(); }
                  var els = doc.querySelectorAll('a[target="_blank"], div[style*="z-index"], span[style*="z-index"]');
                  for (var e = 0; e < els.length; e++) {
                    var el = els[e];
                    if (el.tagName === 'A' && (el.getAttribute('target') || '').toLowerCase() === '_blank') {
                      el.removeAttribute('target');
                    }
                    var st = doc.defaultView ? doc.defaultView.getComputedStyle(el) : null;
                    if (st && (st.position === 'fixed' || st.position === 'absolute')) {
                      var zi = parseInt(st.zIndex || '0', 10);
                      var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                      var hasVid = el.querySelector && el.querySelector('video');
                      if (!hasVid && zi >= 999 && rect && rect.width > 240 && rect.height > 180) {
                        el.style.pointerEvents = 'none';
                        el.style.display = 'none';
                      }
                    }
                  }
                } catch(e) {}
              }
              function collectFrom(doc) {
                if (!doc) return;
                neutralizeTraps(doc);
                var playBtns = doc.querySelectorAll('.vjs-big-play-button, .plyr__control--overlaid, .jw-display-icon-container');
                for (var p = 0; p < playBtns.length; p++) {
                  try { if (!window.__ypClickedPlay) { window.__ypClickedPlay = true; playBtns[p].click(); } } catch(e) {}
                }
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
                      if (n.indexOf('http') === 0 && (n.indexOf('.m3u8') !== -1 || n.indexOf('.mpd') !== -1 || n.indexOf('.mp4') !== -1 || n.indexOf('mime=video') !== -1 || n.indexOf('cdninstagram.com') !== -1 || n.indexOf('fbcdn.net') !== -1)) {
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
