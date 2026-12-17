package com.yplay.player.xitrue

import android.content.Context
import java.io.File

/**
 * Generates self-contained offline `.html` XiTrue cover files (inline CSS, inline SVG QR,
 * plain `PayloadCodec` token, zero external network assets) and extracts tokens cleanly.
 */
object XiTrueCardHtmlGenerator {

    private val PAYLOAD_SCRIPT_RE = Regex(
        """<script[^>]*id=["']yplay-xt-payload["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val DEEP_LINK_RE = Regex("""yplay://xt1/[A-Za-z0-9_.-]+""")
    private val TOKEN_RE = Regex("""YXT1\.[A-Za-z0-9_-]+""")

    fun generateCoverHtml(
        payload: XiTrueCardPayload,
        codec: PayloadCodec = PlainPlaceholderCodec
    ): String {
        val token = codec.encode(payload)
        val deepLink = "yplay://xt1/$token"
        val qrSvg = XiTrueQrCodec.buildInlineSvg(deepLink, moduleHex = "#F6F7FB", bgHex = "#0B0B0E")
        val safeOwner = escapeHtml(payload.ownerName)
        val safeRank = escapeHtml(payload.rankName)

        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="referrer" content="no-referrer">
<title>XiTrue Card — $safeOwner</title>
<style>
  :root { color-scheme: dark; }
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    min-height: 100vh;
    background: radial-gradient(circle at 86% 12%, #29070B 0%, #000000 58%);
    color: #F6F7FB;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: max(32px, env(safe-area-inset-top)) max(26px, env(safe-area-inset-right)) max(32px, env(safe-area-inset-bottom)) max(26px, env(safe-area-inset-left));
  }
  .cover {
    position: relative;
    overflow: hidden;
    width: 100%;
    max-width: 364px;
    border-radius: 28px;
    padding: 26px;
    background: linear-gradient(155deg, #17080B 0%, #0B0B0D 60%, #140709 100%);
    border: 1px solid rgba(198,24,38,0.28);
    box-shadow: 0 24px 64px rgba(0,0,0,0.85);
    display: flex;
    flex-direction: column;
    gap: 16px;
  }
  .cover::before {
    content: "";
    position: absolute;
    inset: 0;
    pointer-events: none;
    background-image: radial-gradient(rgba(251,84,104,0.46) 1.3px, transparent 1.3px);
    background-size: 11px 11px;
    -webkit-mask-image: radial-gradient(circle at 96% 4%, #000 0%, rgba(0,0,0,0.45) 36%, transparent 62%);
    mask-image: radial-gradient(circle at 96% 4%, #000 0%, rgba(0,0,0,0.45) 36%, transparent 62%);
  }
  .cover > * { position: relative; z-index: 1; }
  .brand { display: flex; align-items: center; justify-content: space-between; }
  .logo { font-weight: 800; font-size: 16px; letter-spacing: 0.04em; }
  .logo .y { color: #C61826; }
  .rank {
    font-size: 12px;
    font-weight: 600;
    color: #F2505D;
    background: rgba(198,24,38,0.18);
    border-radius: 12px;
    padding: 4px 10px;
  }
  h1 { font-size: 22px; font-weight: 700; line-height: 1.25; }
  .sub { font-size: 14px; color: #9DA4B2; line-height: 1.45; }
  .qr {
    align-self: center;
    width: 184px;
    height: 184px;
    padding: 12px;
    border-radius: 16px;
    background: #0B0B0E;
    border: 1px solid rgba(255,255,255,0.08);
  }
  .qr svg { width: 100%; height: 100%; display: block; }
  .btn {
    display: block;
    text-align: center;
    text-decoration: none;
    background: #C61826;
    color: #FFFFFF;
    font-weight: 600;
    font-size: 15px;
    padding: 14px 18px;
    border-radius: 16px;
  }
  .foot { font-size: 12px; color: #7B8393; text-align: center; }
  .foot a { color: #F6F7FB; text-decoration: none; }
</style>
</head>
<body>
  <main class="cover">
    <div class="brand">
      <div class="logo"><span class="y">Y</span> PLAY &middot; XiTrue</div>
      <span class="rank">$safeRank</span>
    </div>
    <div>
      <h1>$safeOwner's XT Card</h1>
      <p class="sub">This hologram card opens only inside Y Play on-device.</p>
    </div>
    <div class="qr">$qrSvg</div>
    <a class="btn" href="$deepLink">Open in Y Play</a>
    <p class="foot">Don't have the app? <a href="https://github.com/yuan-desu-ultea/Y-Play/releases">Get Y Play</a></p>
  </main>
  <script id="yplay-xt-payload" type="application/json">${escapeHtml(token)}</script>
</body>
</html>
"""
    }

    fun writeShareHtmlTempFile(context: Context, payload: XiTrueCardPayload): File {
        val dir = File(context.cacheDir, "xt_temp").apply { mkdirs() }
        val safeId = payload.cardId.replace(Regex("""[^a-zA-Z0-9_-]"""), "").take(16).ifBlank { "card" }
        val out = File(dir, "XiTrue_$safeId.html")
        out.writeText(generateCoverHtml(payload), Charsets.UTF_8)
        XiTrueTempCleanupWorker.scheduleSweep(context.applicationContext)
        return out
    }

    fun extractTokenOrDeepLink(rawInput: String): String? {
        val s = rawInput.trim()
        if (s.isBlank()) return null
        PAYLOAD_SCRIPT_RE.find(s)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        DEEP_LINK_RE.find(s)?.value?.let { return it }
        TOKEN_RE.find(s)?.value?.let { return it }
        if (s.startsWith("{") && s.contains("\"cardId\"")) return s
        return null
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
