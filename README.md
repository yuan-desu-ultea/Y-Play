# Y Play (`v1.2.11 BETA — Open Test`)

Video and audio player for Android 10+ and the web. Plays local media, streams social and web video links directly inside the built-in native player, pre-resolves queued tracks, detects live broadcasts, downloads audio/video with custom tags, and loads playlists from user-added extension repos.

> [!NOTE]
> Currently published under the **Open Beta Test** channel (`1.2.11-beta` — *Server Refresh & UI Upgrade*). Please report playback or link extraction edge cases on GitHub Issues.

---

## Downloads

Prebuilt APKs and web packages are attached to the **Releases** page:

- **Android phones (modern ARM64):** `yplay-v1.2.11-beta-arm64-v8a-release-signed.apk`
- **Older 32-bit ARM phones:** `yplay-v1.2.11-beta-armeabi-v7a-release-signed.apk`
- **Android 64-bit emulator / ChromeOS / x86_64:** `yplay-v1.2.11-beta-x86_64-release-signed.apk`
- **Android 32-bit x86:** `yplay-v1.2.11-beta-x86-release-signed.apk`
- **Universal APK (all Android ABIs):** `yplay-v1.2.11-beta-universal-release-signed.apk`
- **Single-file Web App:** `yplay-v1.2.11-beta-standalone.html`
- **Web App + Companion Server:** `yplay-web-v1.2.11-beta.zip`
- **Clean Source Archive:** `yplay-source-v1.2.11-beta.zip`

---

## Features

- **In-App Native Player (`Media3`):** Plays resolved streams directly in hardware-accelerated video/audio rendering with a 200 MB LRU disk cache, 2-track lookahead pre-resolution, and automatic fallback across ranked media sources.
- **Broad Link Extraction:** Resolves `YouTube` videos and lazy-paged playlists (`25` items per page), `X`, `TikTok`, `Pinterest`, `Reddit`, `Instagram`, HTML/OpenGraph media tags, `.mp4`, `.m3u8`, and `.mpd` directly inside the player. Non-video web pages are blocked cleanly.
- **Server Refresh & Caching:** Bypass cached URLs on demand (`Server Refresh`) when upstream CDN links expire.
- **Live Streams:** Detects live broadcasts and displays a live indicator in the player and cards.
- **Streaming Servers:** Switch between the built-in native engine (`NewPipe` + `MediaSniffer` + `WebView` sniffer + `yt-dlp`), `Piped`, `Invidious`, or a custom local companion server.
- **Extension Repos & Playlists:** Load playlists from JSON manifests (`yplay-repo-v1`), public GitHub video folders, or `.m3u` URLs from Settings and play them in the Stream tab.
- **Downloads & Conversion:** Save `MP3`, `Opus`, or `M4A` (64–320 kbps) with thumbnail cover art embedded, or muxed `MP4`, with custom filenames and target folders.
- **UI & Customization:** AMOLED pure-black dark theme (`#000000`) and crisp light theme (`#F3F4F7`) with `#C61826` default Carmine accent, HSV color wheel + presets, compact single-row quick stream launcher, collapsible Settings cards, 6-band equalizer, bass boost, double-tap/slide gestures, and Picture-in-Picture (Android 10+).

---

## Credits & Upstream Projects

- **Developer:** **YUAN XIENG** (`@yuanxieng` on Instagram, `@gojyuta` on Discord)
- **Built with:** `AndroidX Media3` (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `yt-dlp` (`youtubedl-android v0.18.1`), `FFmpeg`, `hls.js`, and `OkHttp` (`4.12.0`).
- **Ecosystem & Inspiration:** Supports `Piped` / `Invidious` endpoints and `Mihon`-style repo JSON manifests; audio/video stream separation inspired by `YMusic` and `Namida`.

---

## Building & Running

### Android App (`minSdk 29` – `targetSdk 35`)
Requires JDK 17 and Android SDK (`compileSdk 36`):

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain
```

### Standalone Web App (`web/`)
Requires Node.js 18+. Optional `yt-dlp` and `ffmpeg` on `PATH` enable local extraction and audio conversion:

```powershell
node web/yplay_server.mjs
```

Open `http://127.0.0.1:4173` in Chrome or Edge (can also be launched with [Start Y Play Web.bat](web/Start%20Y%20Play%20Web.bat)).

### Repo Manifest Schema (`yplay-repo-v1`)

```json
{
  "schema": "yplay-repo-v1",
  "name": "Example Repo",
  "playlists": [
    {
      "id": "featured",
      "title": "Playlist Title",
      "items": [
        {
          "title": "Stream Title",
          "url": "https://www.youtube.com/watch?v=...",
          "isLive": false,
          "thumb": "https://..."
        }
      ]
    }
  ]
}
```

---

## Local Configuration & Security

Keep API keys, signing keystores (`*.keystore`, `*.jks`), `.env`, `local.properties`, and private server lists (`web/servers.local.json`) local—they are excluded by [.gitignore](.gitignore). See [SECURITY.md](SECURITY.md) for templates and environment variables.
