# Y Play

Video and audio player for Android 10+ and the web. Plays local media, streams video links directly inside the built-in player, detects live broadcasts, downloads audio/video with custom tags, and loads playlists from user-added extension repos.

---

## Downloads

Prebuilt APKs and web packages are attached to the **Releases** page:

- **Android phones (modern ARM64):** `yplay-arm64-v8a-release-signed.apk`
- **Older 32-bit ARM phones:** `yplay-armeabi-v7a-release-signed.apk`
- **Universal APK (all Android ABIs):** `yplay-universal-release-signed.apk`
- **Single-file Web App:** `yplay-v1.2.0-standalone.html`
- **Web App + Companion Server:** `yplay-web-v1.2.0.zip`

---

## Features

- **In-App Video Playback:** Opens supported links (`YouTube`, `Instagram`, `X`, `TikTok`, `Vimeo`, `.mp4`, `.m3u8`) directly in the player. Non-video web pages are blocked instead of opening a browser.
- **Live Streams:** Detects live broadcasts and displays a live indicator in the player and cards.
- **Streaming Servers:** Switch between the built-in extractor (`NewPipe` + on-demand `yt-dlp`), `Piped`, `Invidious`, or a custom local companion server.
- **Extension Repos & Playlists:** Load playlists from JSON manifests (`yplay-repo-v1`), public GitHub video folders, or `.m3u` URLs from Settings and play them in the Stream tab.
- **Downloads & Conversion:** Save `MP3`, `Opus`, or `M4A` (64–320 kbps) with thumbnail cover art embedded, or muxed `MP4`, with custom filenames and target folders.
- **Playback Controls & UI:** Dark and light themes, custom accent colors, 6-band equalizer, bass boost, double-tap/slide gestures, Picture-in-Picture (Android 10+), background audio, and cache limits/cleanup.

---

## Credits & Upstream Projects

- **Developer:** **YUAN XIENG** (`@yuanxieng` on Instagram, `@gojyuta` on Discord)
- **Built with:** `NewPipeExtractor` (`v0.27.1`), `yt-dlp` (`youtubedl-android v0.18.1`), `FFmpeg`, `hls.js`, and `OkHttp` (`4.12.0`).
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
