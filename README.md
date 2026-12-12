<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play (<code>v1.2.0-BETA</code>)</h1>

<p align="center">
  Native Android video and audio player built with Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, and bundled FFmpeg.
</p>

<p align="center">
  <strong>Android 10–16</strong> (<code>minSdk 29</code>, <code>targetSdk 36</code>) &nbsp;•&nbsp;
  <strong>Build <code>8</code></strong> &nbsp;•&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;•&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;•&nbsp;
  <a href="#features">Features</a> &nbsp;•&nbsp;
  <a href="#downloads-open-beta">Downloads</a> &nbsp;•&nbsp;
  <a href="#developer">Developer</a>
</p>

> [!NOTE]
> **Open Beta (`v1.2.0-BETA`):** Release APK binaries are signed with Android's default debug keystore (signer SHA-256 below) so testers can install in-place beta upgrades and verify SHA-256 checksums end-to-end. Re-sign with a private release keystore before public store distribution.

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_dark.png" alt="Stream tab dark theme" width="220" /><br />
      <sub><strong>Quick Stream (Crimson Dark)</strong><br />Link analyzer, server switcher, and extension repos</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_light.png" alt="Stream tab light theme" width="220" /><br />
      <sub><strong>Quick Stream (Ice Frost Light)</strong><br />Frosted glass cards with cached dot-matrix glow</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_player_dark.png" alt="Native player dark theme" width="220" /><br />
      <sub><strong>Hybrid Media3 Player</strong><br />SurfaceView scanout, pinch zoom, Hold 2x, Repeat &amp; Sleep</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_dark.png" alt="Home and Xithru pill dark theme" width="220" /><br />
      <sub><strong>Home &amp; Library Shortcuts</strong><br />Continue Watching, Playlists, Downloads &amp; Xithru pill</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_xithru_dark.png" alt="Xithru on-device recap sheet" width="220" /><br />
      <sub><strong>Xithru Recap (Offline)</strong><br />3-slide SQLite playtime wrap with PNG card export</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_downloads_dark.png" alt="Downloads manager dark theme" width="220" /><br />
      <sub><strong>Offline Downloads Manager</strong><br />MP4 quality &amp; MP3/Opus/M4A conversion queue</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_dev_rest_dark.png" alt="Developer screen with info triggers" width="220" /><br />
      <sub><strong>Developer Hub &amp; (i) Triggers</strong><br />Hidden card by default; dedicated Canvas icons</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_dev_holo_dark.png" alt="Hologram developer card front" width="220" /><br />
      <sub><strong>Hologram Card (Front)</strong><br />Dark-black scrim, dot-matrix intro wave, 3D tilt</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_dev_holo_back_dark.png" alt="Hologram developer card back" width="220" /><br />
      <sub><strong>Hologram Card (Back)</strong><br />Release changelog, GitHub link &amp; IG DM bug code</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_docs_dark.png" alt="Searchable help and bug report screen" width="220" /><br />
      <sub><strong>Searchable Docs &amp; Bug Vault</strong><br />Query lookup &amp; auto-captured sanitized diagnostics</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_settings_dark.png" alt="Settings and in-app updater" width="220" /><br />
      <sub><strong>Settings &amp; Self-Updater</strong><br />Open Beta opt-in &amp; SHA-256 verified APK upgrades</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_gestures_light.png" alt="Gestures and safe margins configuration" width="220" /><br />
      <sub><strong>Gestures &amp; Safe Margins</strong><br />Back-swipe guard rails &amp; live edge zone preview</sub>
    </td>
  </tr>
</table>

---

## What's New in `v1.2.0-BETA`

- **Frosted Glass + Static Dot-Matrix UI:** Crimson Dark and Ice Frost Light surfaces rendered via `Modifier.drawWithCache` dot lattices (`0%` continuous GPU/CPU redraw overhead on idle/live tabs), while keeping the Cinema `Player` HUD focused on video.
- **Hidden-by-Default 3D Hologram `(i)` Card Overlay:** Collapsed by default; pressing any `(i)` icon in Developer or Settings dims the screen to dark black (`94%`), expands through a radial Dot-Matrix wave, tilts and flips 180° (`What's New`, developer avatar, `@yuan-desu-ultea`, `@yuanxieng`), and collapses back on close.
- **Hybrid `SurfaceView` / `TextureView` Stage & Player Controls:** Zero-copy hardware `SurfaceView` scanout for standard `Fit`/`Fill` playback with dynamic `TextureView` handoff for interactive pinch-to-zoom (`1.0x–2.5x`), pan, `Stretch`, and `Frame Shot` (`PixelCopy`). Added `Hold 2x` speed boost, `Repeat` (`Off / All / One`), countdown Sleep presets (`15m / 30m / 60m / End of video`), locked-screen tap hints, and release-commit scrubber seeking.
- **On-Device Xithru Recap (`xithru_stats`):** Tracks local watch/audio-only minutes, top source, daily streaks, and persona completely offline in `yplay.db` v2 with a Home recap pill, 3-slide swipeable sheet, and shareable PNG export.
- **Auto Crash Capture, Feature Failure Hooks & Searchable Docs:** Records unhandled crashes and sanitized extractor/playback/download errors under a persistent random device Bug Code (`YP-XXXX-XXXX`, stripping query params, `Cookie`, and `Bearer` headers), paired with searchable troubleshooting docs and pre-filled templates for Instagram Direct (`ig.me/m/yuanxieng`), GitHub Issues, Email, and `.json` export.
- **Performance, Haptics & MediaSession Parity:** Bundled `baseline-prof.txt` + `androidx.profileinstaller`, `YHaptics` tactile triggers, bounded background dispatchers (`limitedParallelism(2)`), lock-screen WebP artwork with `Next`/`Prev` notification actions, `prefer60fps` / codec preference / subtitle language selection, and fixed `Never` (`0 ms`) HUD auto-hide persistence.

Full change history is in [CHANGELOG.md](CHANGELOG.md).

---

## Features

- **Multi-Source Streaming:** Resolve YouTube, YouTube Live, playlists, X/Twitter, TikTok, Pinterest, Reddit, Instagram, GitHub/direct MP4, and HLS/M3U links directly inside the in-app player without leaving for a browser.
- **Selectable Extraction Backends & Cookies:** Switch between Native (`NewPipeExtractor` + `yt-dlp` + WebView sniffer), Piped, Invidious, Cobalt, or custom instances, with local per-site cookies for authenticated sources.
- **Player Stage & Toolkit:** Dual-stage `SurfaceView`/`TextureView`, pinch zoom (`1.0x–2.5x`), `Hold 2x` long-press boost, left/right brightness & volume swipes, back-swipe safe margins, playback speed (`0.5x`–`3x`), 6-band Equalizer presets, A-B loop markers, sleep timer presets, subtitle sync (`-/+ ms`), `Frame Shot`, gesture lock, and PiP.
- **Offline Downloads & Audio Conversion:** Save MP4 at chosen resolutions or convert to `MP3`, `Opus`, or `M4A` (`96–320 kbps`) with custom filenames, embedded video thumbnail cover art, concurrent queue limits (`1–3`), and MediaStore or SAF custom folder output.
- **Library, Playlists & Extension Repos:** Scan local device video folders with cached WebP thumbnails, manage custom playlists, subscribe to `yplay-repo-v1` JSON or `.m3u`/`.m3u8` feeds on Stream, and launch `YMiniPlayerBar` or screen-off background audio via `MediaSession`.
- **On-Device Xithru & Privacy Controls:** Local-only Xithru usage recap, Incognito mode, pause watch history toggle, one-tap history wipe, and sanitized diagnostic Bug Codes (`YP-XXXX-XXXX`).

---

## Downloads (Open Beta)

Signed R8-minified APK packages for `v1.2.0-BETA` (`versionCode 8`):

| Variant | Filename | Size | SHA-256 |
| --- | --- | --- | --- |
| **ARM64 (Recommended)** | `yplay-v1.2.0-BETA-arm64-v8a-release-signed.apk` | `64,652,914 B` (`~61.7 MB`) | `61f3c518a5e59346a5b0f4752eb8908c38d3e2688b996c1811f8902088f5916d` |
| **ARMv7 (32-bit)** | `yplay-v1.2.0-BETA-armeabi-v7a-release-signed.apk` | `57,996,928 B` (`~55.3 MB`) | `a6d279a359d4b7a45744f217a5f0ca9de7d760313cebf6ad61f33cbe2ce9eda4` |
| **x86_64** | `yplay-v1.2.0-BETA-x86_64-release-signed.apk` | `67,642,973 B` (`~64.5 MB`) | `b902266a44871aca346cb3c5ccff7f70e68a4e49b40539a76321921083c7a5ae` |
| **x86** | `yplay-v1.2.0-BETA-x86-release-signed.apk` | `63,239,752 B` (`~60.3 MB`) | `de882d469db1926df28e85d99326b3f429101a2d4590d2ec98b7f7ca0d9b7f2c` |
| **Universal (All ABIs)** | `yplay-v1.2.0-BETA-universal-release-signed.apk` | `210,037,867 B` (`~200.3 MB`) | `95e5e5cc41dd75c062e4cedcef1667fbb5a72fea67b16c67a468f977aee19db8` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android devices run on **ARM64 (`arm64-v8a`)**. Use `universal` only when you need one sideloadable package across multiple CPU architectures.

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

## Developer

**Yuan Xieng** — AI-Skilled Android & Systems Developer

- **Focus:** AI-assisted mobile engineering, Android/Kotlin architecture, hardware video playback pipelines, and low-CPU interface performance.
- **Mobile UI & Graphics:** Builds Jetpack Compose UIs with custom `Canvas` vector physics, Baseline Profiles, static dot-matrix caching, and tactile feedback across Android 10–16 (`minSdk 29`–`targetSdk 36`).
- **Media & Systems:** Integrates Media3 (`ExoPlayer`), `SurfaceView`/`TextureView` hybrid switching, `NewPipeExtractor`, `youtubedl-android` + FFmpeg audio/video conversion, and SQLite telemetry (`Xithru` & sanitized crash vaults).
- **AI Workflow:** Uses agentic code review, automated JVM + Compose instrumentation testing, R8 verification on headless emulators, and strict secret hygiene to ship fast iterations reliably.
- **Links:** GitHub [@yuan-desu-ultea](https://github.com/yuan-desu-ultea) • Instagram [@yuanxieng](https://www.instagram.com/yuanxieng/)

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
