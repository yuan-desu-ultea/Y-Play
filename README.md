<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play (<code>v1.2.12-beta</code>)</h1>

<p align="center">
  Native Android video and audio player built with Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, and bundled FFmpeg.
</p>

<p align="center">
  <strong>Android 10–15</strong> (<code>minSdk 29</code>, <code>targetSdk 35</code>) &nbsp;•&nbsp;
  <strong>Build <code>6</code></strong> &nbsp;•&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;•&nbsp;
  <a href="#downloads-open-beta">Downloads</a> &nbsp;•&nbsp;
  <a href="#building-from-source">Build</a>
</p>

> [!NOTE]
> **Open Beta (`v1.2.12-beta`):** Release APK binaries are signed with Android's default debug keystore (signer SHA-256 below) so testers can verify builds and test the in-app updater end-to-end. Re-sign with a private release keystore before distributing outside Open Beta.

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

## What's New in `v1.2.12-beta`

- **100% Native Jetpack Compose UI:** Replaces the WebView shell and embedded loopback proxy (`LocalHttpServer`) with direct Compose screens, nested navigation, SQLite persistence (`YPlayDatabaseHelper`), and live Dark / Light themes with customizable accents.
- **Physics-Driven Icon System:** 17 custom Canvas-drawn icons driven by spring state machines (`YSpring` — Play/Pause, Volume, Brightness, Skip 10s, Captions, Quality badge, Fullscreen, PiP, Gesture lock, Speed, A-B loop, Sleep timer, Link status, Download ring, 6-band Equalizer, Search/Close, and expanding Nav Pill).
- **Direct Media3 Playback Engine:** Streams and local files play through hardware Media3 with warm standby player handoff, a 200 MB LRU media cache (`SimpleCache`), binary-searched VTT/SRT subtitle sync, audio-only mode, Picture-in-Picture, and live stream detection.
- **In-App Self-Updater & Open Beta Toggle:** Checks release feeds, verifies downloaded APK SHA-256 hashes and signing certificates before launching Android's package installer, and lets testers opt into Open Beta builds directly from Settings.
- **Gesture Safe-Margin Controls:** Configurable left/right back-swipe guard (`Off` / `12 dp` / `20 dp` / `32 dp`), vertical edge strip width (`72 dp` / `92 dp` / `116 dp`), double-tap skip intervals, and an optional live zone overlay inside the player.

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

Signed R8-minified APK packages for `v1.2.12-beta` (`versionCode 6`):

| Variant | Filename | Size | SHA-256 |
| --- | --- | --- | --- |
| **ARM64 (Recommended)** | `yplay-v1.2.12-beta-arm64-v8a-release-signed.apk` | `64,349,586 B` (`~61.4 MB`) | `4372ed2e88b030a2a00f37ad1fb5702433a9a871663c3f04ba365e1dde39812f` |
| **ARMv7 (32-bit)** | `yplay-v1.2.12-beta-armeabi-v7a-release-signed.apk` | `57,697,696 B` (`~55.0 MB`) | `6ad561c1d8f6ab99f39c49a50b1755324dbcfb7165fa35e192900a6231c565f4` |
| **x86_64** | `yplay-v1.2.12-beta-x86_64-release-signed.apk` | `67,343,741 B` (`~64.2 MB`) | `a67ad3fcf9ffca22cd4ae462ab09a9dc683642934a5e94fabe3236d554217610` |
| **x86** | `yplay-v1.2.12-beta-x86-release-signed.apk` | `62,936,424 B` (`~60.0 MB`) | `6d2528d80edcc252f25dab613719f0cab974abf8b703a021e726fe859343d8ff` |
| **Universal (All ABIs)** | `yplay-v1.2.12-beta-universal-release-signed.apk` | `209,734,539 B` (`~200.0 MB`) | `480d7f9308aef79c15b6f91890785d9a14c9eb8efbb424108422ca79f1d1bcb9` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android phones run on **ARM64 (`arm64-v8a`)**. Only use `universal` if you need a single sideloadable file across multiple device architectures.

---

## Building from Source

### Requirements
- JDK 17
- Android SDK (compile SDK `36`, target SDK `35`, minimum SDK `29`)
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
