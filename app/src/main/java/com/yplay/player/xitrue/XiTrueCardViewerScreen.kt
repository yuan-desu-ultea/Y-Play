package com.yplay.player.xitrue

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yplay.player.ui.theme.LocalYPlayPalette
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * Locked offline XT Card receiver viewer:
 * - Zero network requests (`blockNetworkLoads = true`, `shouldInterceptRequest` refuses everything)
 * - Zero file/content access (`allowFileAccess = false`, `allowContentAccess = false`)
 * - Data injected safely using `textContent` DOM setters (never innerHTML)
 * - `FLAG_SECURE` enabled while open to prevent OS screenshots
 * - Destroys WebView, clears cache, burns card ID (for one-time or closed session),
 *   and deletes temp `.html` on exit unless explicitly saved beforehand.
 */
@Composable
fun XiTrueCardViewerScreen(
    payload: XiTrueCardPayload?,
    refusalMessage: String?,
    onSaveToCollection: (XiTrueCardPayload) -> Unit,
    onCloseAndBurn: (XiTrueCardPayload?) -> Unit
) {
    val p = LocalYPlayPalette.current
    val context = LocalContext.current
    var savedLocally by remember(payload?.cardId) { mutableStateOf(false) }

    // Enforce FLAG_SECURE for screenshots & restore cleanly on exit
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val hadSecure = ((activity?.window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (!hadSecure) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (!hadSecure) {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (payload == null || !refusalMessage.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = refusalMessage ?: "This card has expired",
                    color = p.textPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Shared XiTrue files outside the app cannot be edited remotely, and burned or timed cards stay locked here.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onCloseAndBurn(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = Color.White)
                ) {
                    Text("Close")
                }
            }
        } else {
            val safeJson = remember(payload) { buildSafeViewerJson(payload) }
            val viewerShellHtml = remember { LOCKED_VIEWER_SHELL_HTML }
            var webViewRef by remember { mutableStateOf<WebView?>(null) }

            DisposableEffect(payload.cardId) {
                onDispose {
                    webViewRef?.let { wv ->
                        runCatching {
                            wv.stopLoading()
                            wv.loadUrl("about:blank")
                            wv.clearHistory()
                            wv.clearCache(true)
                            wv.removeAllViews()
                            wv.destroy()
                        }
                    }
                    webViewRef = null
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.apply {
                                javaScriptEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                @Suppress("DEPRECATION")
                                allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                allowUniversalAccessFromFileURLs = false
                                blockNetworkLoads = true
                                blockNetworkImage = true
                                domStorageEnabled = false
                                databaseEnabled = false
                                cacheMode = WebSettings.LOAD_NO_CACHE
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    // Refuse every sub-resource / network / file fetch inside locked viewer
                                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(
                                        "window.renderXiTrueCard && window.renderXiTrueCard(${JSONObject.quote(safeJson)});",
                                        null
                                    )
                                }
                            }
                            loadDataWithBaseURL("about:blank", viewerShellHtml, "text/html", "utf-8", null)
                            webViewRef = this
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (!savedLocally) {
                                savedLocally = true
                                onSaveToCollection(payload)
                            }
                        },
                        enabled = !savedLocally,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (savedLocally) "Saved" else "Save to collection",
                            color = if (savedLocally) p.success else p.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = { onCloseAndBurn(payload) },
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Close", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun buildSafeViewerJson(p: XiTrueCardPayload): String = JSONObject().apply {
    put("ownerName", p.ownerName)
    put("rankName", p.rankName)
    put("rankScore", p.rankScore)
    put("hoursLabel", String.format(java.util.Locale.US, "%.1fh", p.totalMinutes / 60.0))
    put("audioSharePct", p.audioSharePct)
    put("streakDays", p.streakDays)
    put("activeDays", p.activeDays)
    put("tapsCount", p.tapsCount)
    put("personaTitle", p.personaTitle)
    val srcArr = JSONArray()
    p.topSources.forEach { (name, frac) ->
        srcArr.put(JSONObject().apply {
            put("name", name)
            put("pct", (frac * 100f).toInt().coerceIn(4, 100))
        })
    }
    put("sources", srcArr)
}.toString()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val LOCKED_VIEWER_SHELL_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline';">
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    background: radial-gradient(circle at 20% 10%, #2D070C 0%, #000000 58%);
    color: #F6F7FB;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    min-height: 100vh;
    padding: 20px;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  .card {
    width: 100%;
    max-width: 390px;
    border-radius: 28px;
    padding: 24px;
    background: linear-gradient(155deg, #1B070B 0%, #09090C 64%, #160609 100%);
    border: 1px solid rgba(255,255,255,0.12);
    box-shadow: 0 24px 70px rgba(198,24,38,0.20);
    display: flex;
    flex-direction: column;
    gap: 16px;
  }
  .top { display: flex; align-items: center; justify-content: space-between; }
  .brand { font-weight: 800; font-size: 14px; }
  .brand .y { color: #C61826; }
  .rank {
    background: rgba(198,24,38,0.22);
    color: #FF7E89;
    font-size: 12px;
    font-weight: 700;
    padding: 5px 12px;
    border-radius: 12px;
  }
  .owner { font-size: 22px; font-weight: 800; line-height: 1.2; }
  .persona { font-size: 13px; color: #9DA4B2; margin-top: 4px; }
  .stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
  .stat {
    background: rgba(255,255,255,0.04);
    border-radius: 16px;
    padding: 12px 10px;
  }
  .stat .v { font-size: 17px; font-weight: 700; }
  .stat .k { font-size: 11px; color: #8B93A4; margin-top: 3px; }
  .src-list { display: flex; flex-direction: column; gap: 10px; }
  .src-row { display: flex; flex-direction: column; gap: 4px; }
  .src-hdr { display: flex; justify-content: space-between; font-size: 12px; color: #C9CFDB; }
  .track { height: 5px; border-radius: 99px; background: rgba(255,255,255,0.08); overflow: hidden; }
  .fill { height: 100%; border-radius: 99px; background: linear-gradient(90deg, #C61826, #FF5A67); }
  .note { font-size: 11px; color: #6F7788; line-height: 1.4; }
</style>
</head>
<body>
<article class="card">
  <div class="top">
    <div class="brand"><span class="y">Y</span> PLAY &middot; XT Card</div>
    <span class="rank" id="xt-rank">Rookie</span>
  </div>
  <div>
    <div class="owner" id="xt-owner">Y Play User</div>
    <div class="persona" id="xt-persona">Daily Explorer</div>
  </div>
  <div class="stats">
    <div class="stat"><div class="v" id="xt-hours">0.0h</div><div class="k">Watch</div></div>
    <div class="stat"><div class="v" id="xt-streak">0d</div><div class="k">Streak</div></div>
    <div class="stat"><div class="v" id="xt-audio">0%</div><div class="k">Audio</div></div>
  </div>
  <div class="src-list" id="xt-sources"></div>
  <p class="note">Offline XiTrue snapshot. Protected view does not write history or access network.</p>
</article>
<script>
window.renderXiTrueCard = function(jsonStr) {
  try {
    var d = JSON.parse(jsonStr);
    document.getElementById('xt-owner').textContent = d.ownerName || 'Y Play User';
    document.getElementById('xt-rank').textContent = (d.rankName || 'Rookie') + ' (' + (d.rankScore || 0) + ')';
    document.getElementById('xt-persona').textContent = d.personaTitle || 'Daily Explorer';
    document.getElementById('xt-hours').textContent = d.hoursLabel || '0.0h';
    document.getElementById('xt-streak').textContent = (d.streakDays || 0) + 'd';
    document.getElementById('xt-audio').textContent = (d.audioSharePct || 0) + '%';
    var box = document.getElementById('xt-sources');
    while (box.firstChild) box.removeChild(box.firstChild);
    (d.sources || []).forEach(function(item) {
      var row = document.createElement('div');
      row.className = 'src-row';
      var hdr = document.createElement('div');
      hdr.className = 'src-hdr';
      var left = document.createElement('span');
      left.textContent = item.name || 'Stream';
      var right = document.createElement('span');
      right.textContent = (item.pct || 0) + '%';
      hdr.appendChild(left);
      hdr.appendChild(right);
      var track = document.createElement('div');
      track.className = 'track';
      var fill = document.createElement('div');
      fill.className = 'fill';
      fill.style.width = Math.max(4, Math.min(100, item.pct || 4)) + '%';
      track.appendChild(fill);
      row.appendChild(hdr);
      row.appendChild(track);
      box.appendChild(row);
    });
  } catch (e) {}
};
</script>
</body>
</html>"""
