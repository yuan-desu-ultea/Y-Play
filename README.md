# Y Play — Android 10+ & Standalone Web Media Player (`v1.2.0`)

**Y Play** is a lightweight, thermal-optimized local and network video/audio player supporting **Android 10+ (`minSdk 29` – `targetSdk 35`)** and a **standalone Progressive Web App (`web/`)** backed by a companion Node streaming server.

---

## Developer & Mentions

- **Developer:** **YUAN XIENG**
  - Instagram: `@yuanxieng`
  - Discord: `@gojyuta`

### Services, Libraries & Architectural Mentions
- **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (`v0.27.1`)** — Fast native YouTube / live broadcast metadata and stream extraction on Android.
- **[yt-dlp](https://github.com/yt-dlp/yt-dlp) & [youtubedl-android](https://github.com/yausername/youtubedl-android) (`v0.18.1`)** — Lazy-initialized fallback extractor and multi-platform social video support (`YouTube`, `Instagram`, `X`, `TikTok`, `Vimeo`, etc.).
- **FFmpeg** (via `youtubedl-android` on Android; optional `ffmpeg` on Web server) — HD audio+video muxing, `MP3` / `Opus` / `M4A` conversion, and embedded thumbnail cover art.
- **[hls.js](https://github.com/video-dev/hls.js/)** — Adaptive `.m3u8` / LIVE HLS playback inside WebView and modern browsers.
- **[OkHttp](https://square.github.io/okhttp/) (`4.12.0`) & AndroidX WebKit (`1.13.0`)** — Pooled networking, HTTP disk cache, and scoped local asset serving.
- **Piped & Invidious APIs** — Selectable backend streaming servers and resilient public instance fallback.
- **Mihon / Tachiyomi-style Extension Repos** — Community JSON manifest, GitHub repository video folder, and `.m3u` / `.m3u8` playlist integration.
- **Stream Separation & Audio/Video Architecture Inspiration:** YMusic & Namida split audio/video resolution, Range HTTP local proxy caching, and background audio service design.

---

## Key Features (`v1.2.0`)

### 1. Video-Only In-App Player (No Browser Escape)
- Strict URL classification keeps video links strictly inside Y Play's player — arbitrary HTML websites never open a full interactive browser inside an iframe or kick out to external browsers.
- WebView blocks `window.open()` / popups and routes supported media links into `__yplayOpenIncomingMedia`.
- Clean `#appBootLoader` and `#playerLoadingOverlay` spinners with stage updates and cancellation while resolving/buffering.

### 2. Thermal, Battery & Memory Optimizations
- Zero runtime Tailwind CSS JIT overhead (`tailwindcss.js` + `MutationObserver` removed in favor of static precompiled utility CSS).
- Deferred `yt-dlp` / `FFmpeg` unpacking on Android cold start (fast NewPipe startup first; lazy unpacking on demand).
- Bounded HTTP proxy thread pools (`ThreadPoolExecutor(2, 16)` on Android; bounded resolve/proxy concurrency on Node).
- Throttled frontend canvas / ticker loops (`~20fps`, paused when hidden/idle) and deduplicated foreground media notification IPC.

### 3. Android 10+ Support, Insets & System Navigation
- Compatible across **Android 10 through Android 15** (`minSdk = 29`, `targetSdk = 35`), including ABI split APKs (`arm64-v8a` ~56 MiB, `armeabi-v7a` ~50 MiB, `x86_64`, `x86`, and `universal`).
- API-guarded Picture-in-Picture (`onUserLeaveHint()` fallback for API 29–30; seamless/auto-enter for API 31+), Back stack unwinding, Home background audio, and Recents theme bars.
- Synchronous `getSafeAreaInsetsJson()` prevents status bar and navigation bar overlap across headers, scrolling views, bottom pill, HUD, and modals.

### 4. Redesigned UI (Dark & Light Modes)
- Frosted metallic `#bottomNavPill` with `backdrop-filter: blur(18px)`, brushed rim gradient, subtle accent outer glow, and layered depth shadow in both Dark and Light modes.
- Accent primary color tinting across active bottom nav, top tabs, and active HUD icons.
- Full **Light Mode** fix across `#playerShell`, `#playerTopStrip`, `#playerMetaWrap`, `#playerDrawerPanel`, and `.hud-pill` / `#scrubTimePill`.
- Removed Home & Player recommendations sections (`#homeRecCarousel` and `Recommended Next`).

### 5. Streaming Servers, Extension Repos, YouTube LIVE, Cache & Downloads
- **Streaming Server Selector:** Switch between `Native` (NewPipe + lazy yt-dlp), `Piped`, `Invidious`, or `Companion` server URLs.
- **YouTube `LIVE` Indicator:** Automatic live stream detection (`StreamType.LIVE_STREAM` / `is_live` / `livestream` / `liveNow`) with pulsing red `● LIVE` badges on player HUD, header, and stream cards.
- **Extension Repos (Mihon / Tachiyomi Style):** Add/sync/toggle/remove JSON repo manifests, GitHub video repositories, Piped feeds, or M3U playlists in **Settings › Extension Repos** and browse them directly inside the **Stream** tab.
- **Cache & Storage Service:** Inspect real-time metadata, media disk, HTTP, and thumbnail caches; adjust disk cap (`64M`–`512M`) and metadata TTL (`10m`–`60m`); clear caches selectively or completely.
- **Custom Downloads:** Save **MP3 / Opus / M4A** (with custom bitrates & embedded video thumbnail cover art) or muxed HD **MP4**, with preset/custom filenames and Android folder selection (`Music/YPlay`, `Movies/YPlay`, `Downloads/YPlay`, or SAF folder).
- **In-App Info & Docs:** Version info (`v1.2.0`), Changelog, Services diagnostics, Developer handles (tap-to-copy), and interactive Help & Docs guide inside Settings.

---

## Project Structure

```text
Y Player/
├── app/
│   ├── build.gradle.kts                   # Android 10+ (minSdk 29), ABI splits, R8 minification
│   └── src/main/
│       ├── AndroidManifest.xml            # Scoped video intents, media permissions, PiP activity
│       ├── assets/                        # Bundled offline WebView UI (index.html, hls.min.js, PWA icons)
│       └── java/com/yplay/player/
│           ├── MainActivity.kt            # Edge-to-edge insets, PiP (API 29-35), Back/Home nav, SAF pickers
│           ├── bridge/AndroidBridge.kt    # Sync insets, app info, cache controls, download & SAF bridge
│           ├── extractor/                 # NewPipe + lazy yt-dlp StreamResolver, StreamPicker, StreamCacheStore, OkHttp
│           ├── media/                     # DeviceMediaScanner & FFmpeg MediaDownloadEngine
│           ├── playback/                  # YPlayPlaybackService foreground MediaSession (throttled IPC)
│           └── server/                    # LocalHttpServer (Range/HLS proxy, /api/repo/fetch, /api/cache)
├── web/
│   ├── index.html                         # Standalone Progressive Web App UI (synced with Android)
│   ├── yplay_server.mjs                   # Node.js companion server (yt-dlp + Piped/Invidious + Range/HLS proxy)
│   ├── manifest.webmanifest               # Installable PWA manifest
│   ├── sw.js                              # Offline shell Service Worker
│   ├── icon.svg                           # App icon
│   ├── vendor/hls.min.js                  # Local HLS playback engine
│   ├── servers.example.json               # Safe template (keep real list in gitignored servers.local.json)
│   └── Start Y Play Web.bat               # One-click Windows launcher
├── .env.example                           # Safe env template (keep real .env private)
├── CHANGELOG.md
├── README.md
└── SECURITY.md
```

---

## Security & Secrets (Never Commit Private Data)

> [!CAUTION]
> Keep **API keys, secret keys, signing keystores, private streaming server lists, and local environment files** strictly private. Do **not** upload or commit them to GitHub.

- **Protected automatically via [.gitignore](.gitignore):** `.env*`, `*secret*`, `*credentials*`, `*.jks`, `*.keystore`, `keystore.properties`, `local.properties`, `google-services.json`, `servers.json`, `servers.local.json`, `web/servers.local.json`, and `repos.local.json`.
- **Private Streaming Server Configuration:** Configure custom Piped / Invidious / Companion URLs inside the app Settings (stored locally on your device) or in gitignored `web/servers.local.json` / `.env` (using [web/servers.example.json](web/servers.example.json) and [.env.example](.env.example) as templates). See [SECURITY.md](SECURITY.md) for full guidelines.

---

## Building & Running

### Android App (`minSdk 29` / Android 10+)
Requirements: Android SDK (`compileSdk 36`), JDK 17.
```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain
```
Split release APKs (unsigned) are output under `app/build/outputs/apk/release/`. Sign aligned release APKs with `zipalign` and `apksigner` before device installation.

### Standalone Web App (`web/`)
Requirements: Node.js 18+ (tested on Node `v24.19.0`), optional `yt-dlp` and `ffmpeg` on `PATH`.
```powershell
node web/yplay_server.mjs
```
Or double-click [web/Start Y Play Web.bat](web/Start%20Y%20Play%20Web.bat) and open `http://127.0.0.1:4173`. To use private Piped/Invidious server lists, copy [web/servers.example.json](web/servers.example.json) to `web/servers.local.json` (gitignored).

### Extension Repo JSON Schema (`yplay-repo-v1`)
```json
{
  "schema": "yplay-repo-v1",
  "name": "My Stream Repo",
  "author": "Creator",
  "playlists": [
    {
      "id": "featured",
      "title": "Featured Streams",
      "items": [
        {
          "title": "Example Live Radio",
          "url": "https://www.youtube.com/watch?v=...",
          "isLive": true,
          "thumb": "https://..."
        }
      ]
    }
  ]
}
```
