<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play (<code>v1.1.13-BETA</code>)</h1>

<p align="center">
  Native Android video and audio player built with Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, and bundled FFmpeg.
</p>

<p align="center">
  <strong>Android 10–16</strong> (<code>minSdk 29</code>, <code>targetSdk 36</code>) &nbsp;•&nbsp;
  <strong>Build <code>7</code></strong> &nbsp;•&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;•&nbsp;
  <a href="#downloads-open-beta">Downloads</a> &nbsp;•&nbsp;
  <a href="#building-from-source">Build</a>
</p>

> [!NOTE]
> **Open Beta (`v1.1.13-BETA`):** Release APK binaries are signed with Android's default debug keystore (signer SHA-256 below) so testers can install in-place beta upgrades and verify SHA-256 checksums end-to-end. Re-sign with a private release keystore before public store distribution.

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_dark.png" alt="Stream tab dark theme" width="230" /><br />
      <sub><strong>Quick Stream (Dark)</strong><br />Link analyzer, server switcher, and extension repos</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_light.png" alt="Stream tab light theme" width="230" /><br />
      <sub><strong>Quick Stream (Light)</strong><br />Light frost theme with synced accent highlights</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_player_dark.png" alt="Native player dark theme" width="230" /><br />
      <sub><strong>Native Media3 Player</strong><br />Live subtitles, slim scrubber, 6 morph HUD tools, and queue</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_dark.png" alt="Home library dark theme" width="230" /><br />
      <sub><strong>Local Library &amp; Playlists</strong><br />Device storage scanner, folders, and custom playlists</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_settings_dark.png" alt="Settings and in-app updater" width="230" /><br />
      <sub><strong>Settings &amp; Self-Updater</strong><br />Open Beta opt-in and SHA-256 verified APK updates</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_gestures_light.png" alt="Gestures and safe margins configuration" width="230" /><br />
      <sub><strong>Gestures &amp; Safe Margins</strong><br />Back-swipe guard rails and live edge zone preview</sub>
    </td>
  </tr>
</table>

---

## What's New in `v1.1.13-BETA`

- **Android 10–16 Support (`minSdk 29`, `targetSdk 36`):** Full edge-to-edge system bar handling (`enableEdgeToEdge()`), API 30+ `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, API 33+ `TaskDescription.Builder`, predictive back opt-in (`enableOnBackInvokedCallback`), and adaptive PiP across Android 10 through Android 16.
- **Zero-Pause Quality Switching & `TextureView` Surface Fix:** Keeps the active stream playing continuously until the target resolution (`2160p`/`1080p`/`720p`/Audio) buffers its first frame cleanly, and eliminates black-frame/surface recreation stalls by keeping standby player containers bound without detaching `SurfaceTexture`.
- **Thermal & CPU Efficiency + 120fps Vector Icons:** Static cached aurora gradient (`Modifier.drawWithCache`), throttled Binder IPC / progress polling, settled zero-overhead `YSpring` Canvas morph icons (`1.8dp` vector chrome with zero emojis), and a bottom navigation scrim with brushed border contrast.
- **Full Downloads Manager & Configurator:** Persistent offline download queue with file renaming, `MP4` resolution or `MP3` / `Opus` / `M4A` (`96–320 kbps`) bitrate selection, video thumbnail cover embedding, WebP card thumbnails, and MediaStore / custom SAF folder output.
- **Clean Home, Dedicated Library, Docs & Server Picker:** Home focuses on Continue Watching and top-level navigation shortcuts; Library holds full WebP-thumbnailed streams and device folders; Stream provides an interactive server info picker (`Native`, `Piped`, `Invidious`, `Cobalt`, `Custom`); Settings includes a single search bar, clarified header title, and a built-in 4-section user guide.

Full change history is in [CHANGELOG.md](CHANGELOG.md).

---

## Features

- **Multi-Source Link Streaming:** Resolve YouTube, YouTube Live, playlists, X/Twitter, TikTok, Pinterest, Reddit, Instagram, GitHub/direct MP4, and HLS/M3U links directly inside the in-app player without opening an external browser tab.
- **Streaming Servers & Cookies:** Switch between Native extractor (`NewPipeExtractor`), Invidious/Piped instances, and custom server pools, with optional local cookie import for authenticated sources.
- **Downloads & Conversion:** Save video at available resolutions or extract audio (`MP3`, `Opus`, `M4A`) with bitrate selection, file renaming, and video thumbnail cover art embedding via `youtubedl-android` + bundled FFmpeg.
- **Player Toolkit:** Speed control (`0.5x`–`3x`), 6-band Equalizer presets, A-B loop markers, countdown sleep timer, frame capture (`Frame Shot`), gesture lock, and orientation/aspect fit modes.
- **Mihon-Style Extension Repos & M3U:** Subscribe to GitHub-hosted JSON repo manifests (`yplay-repo-v1`), raw video feeds, or `.m3u` / `.m3u8` playlists directly on the Stream tab.

---

## Downloads (Open Beta)

Signed R8-minified APK packages for `v1.1.13-BETA` (`versionCode 7`):

| Variant | Filename | Size | SHA-256 |
| --- | --- | --- | --- |
| **ARM64 (Recommended)** | `yplay-v1.1.13-BETA-arm64-v8a-release-signed.apk` | `64,448,058 B` (`~61.5 MB`) | `387375b9fac727edb32e67404fe6302a34c681ab64d9e41cc3e55379efff4363` |
| **ARMv7 (32-bit)** | `yplay-v1.1.13-BETA-armeabi-v7a-release-signed.apk` | `57,796,168 B` (`~55.1 MB`) | `140713dcd9f5b936e021ac816eae3966291d8a322a42f8c86ac7a47f20bbdc50` |
| **x86_64** | `yplay-v1.1.13-BETA-x86_64-release-signed.apk` | `67,442,213 B` (`~64.3 MB`) | `25fe308070102fab0548b75c4213e5023d00895b2a223fd25690f3104e84df8d` |
| **x86** | `yplay-v1.1.13-BETA-x86-release-signed.apk` | `63,038,992 B` (`~60.1 MB`) | `27459b0a0d1ff27c446bc3f1e2c348b66dbe252b35a86b255506abf7339f3873` |
| **Universal (All ABIs)** | `yplay-v1.1.13-BETA-universal-release-signed.apk` | `209,837,107 B` (`~200.1 MB`) | `733a02b6180d0ba6ee6787549319519d119ae975404fe7ecb015f46f254dfb34` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android phones run on **ARM64 (`arm64-v8a`)**. Only use `universal` if you need a single sideloadable file across multiple device architectures.

---

## Building from Source

### Requirements
- JDK 17
- Android SDK (compile SDK `36`, target SDK `36`, minimum SDK `29`)
- Gradle wrapper included in repository (`gradlew.bat` / `./gradlew`)

### Commands (Windows PowerShell)

```powershell
# Unit tests, Android Lint, and R8 release builds (split ABIs + universal)
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain

# Full verification including instrumented UI & playback tests on an attached device/emulator
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease connectedDebugAndroidTest --console=plain
```

Signed Open Beta APKs are written under `app/build/outputs/apk/release/signed/` (and unsigned release APKs under `app/build/outputs/apk/release/`; see [docs/RELEASING.md](docs/RELEASING.md) for signing and GitHub Release upload steps). Legacy standalone Node/browser companion files remain archived under `web/`.

---

## Repo Manifest Schema (`yplay-repo-v1`)

Extension repos added in **Stream -> + Add Repo** support raw M3U playlists or JSON manifests matching:

```json
{
  "schema": "yplay-repo-v1",
  "name": "Example Repo",
  "version": "1.0.0",
  "playlists": [
    {
      "id": "demo-list",
      "name": "Sample Streams",
      "items": [
        {
          "title": "Sample Video",
          "url": "https://example.com/stream.m3u8",
          "source": "HLS",
          "duration": "03:45"
        }
      ]
    }
  ]
}
```

---

## Local Configuration & Security

API keys, secret tokens, keystores (`*.jks`, `*.keystore`), and private streaming server lists stay local and are excluded by [.gitignore](.gitignore). See [SECURITY.md](SECURITY.md) before pushing forks or public releases:

- Copy [.env.example](.env.example) to `.env` for local server lists or tokens.
- Copy [web/servers.example.json](web/servers.example.json) to `web/servers.local.json` for local JSON instances.

---

## Developer & Upstream Stack

- **Developer:** **YUAN XIENG** — Instagram [@yuanxieng](https://www.instagram.com/yuanxieng/) • Discord `@gojyuta`
- **Built with:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`).
