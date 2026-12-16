<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play &mdash; Android Media Player &amp; Downloader</h1>

<p align="center">
  <strong>Native Android 10&ndash;16 Video &amp; Audio Player</strong> built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code>, and bundled FFmpeg.<br />
  <code>360dp</code> FixedScale UI &bull; Live Audio FFT Stage &bull; YouTube Feed &amp; Spotify Sync &bull; Offline MP3 / Opus / M4A / MP4 &bull; On-Device XiTrue XT Cards
</p>

<p align="center">
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA">
    <img src="https://img.shields.io/badge/Open%20Beta-v1.3.5--BETA-C61826?style=for-the-badge" alt="Open Beta v1.3.5-BETA" />
  </a>
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases">
    <img src="https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/total?style=for-the-badge&color=1F2937&labelColor=0F172A&label=Downloads" alt="GitHub total downloads" />
  </a>
  <a href="https://developer.android.com">
    <img src="https://img.shields.io/badge/Android-10--16%20(API%2029--36)-1F2937?style=for-the-badge&logo=android&logoColor=3DDC84" alt="Android 10 to 16" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-1F2937?style=for-the-badge&logo=kotlin&logoColor=7F52FF" alt="Kotlin and Jetpack Compose" />
  </a>
  <a href="https://github.com/yuan-desu-ultea/Y-Play/stargazers">
    <img src="https://img.shields.io/github/stars/yuan-desu-ultea/Y-Play?style=for-the-badge&color=1F2937&labelColor=0F172A" alt="GitHub stars" />
  </a>
  <a href="https://github.com/yuan-desu-ultea/Y-Play/watchers">
    <img src="https://img.shields.io/github/watchers/yuan-desu-ultea/Y-Play?style=for-the-badge&color=1F2937&labelColor=0F172A" alt="GitHub watchers" />
  </a>
</p>

<p align="center">
  <strong>Latest Release:</strong> <code>v1.3.5-BETA</code> (Build <code>10</code>) &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk"><strong>Download APK (Small · ARM64)</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk"><strong>Universal APK</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA">All Releases</a> &nbsp;&bull;&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;&bull;&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;&bull;&nbsp;
  <a href="#features">Features</a> &nbsp;&bull;&nbsp;
  <a href="#developer--links">Developer</a>
</p>

> [!TIP]
> **Easy Download (`v1.3.5-BETA` — choose Small or Universal inside the app or below):**
> - **Small — ARM64 Phones (Recommended, `64.1 MB`):** [**Direct Download (`yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk)
> - **Universal — All Android Devices (`202.8 MB`):** [**Direct Download (`yplay-v1.3.5-BETA-universal-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk)
> - **In-App Updates & Package Switch:** Open **Settings -> Check for updates** or **Switch APK package** to pick **Small** vs **Universal** and install directly inside Y Play. [**Open `v1.3.5-BETA` Release**](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA)

---

## Visual Theme & Architecture at a Glance

| Pillar | What It Ships |
| --- | --- |
| **Proportional `360dp` UI + Uniform Carousel** | Root `FixedScale` layout scaling (`0.9x–1.3x`, `480dp` tablet cap), Navigation Compose per-tab state preservation, `singleTask` external-link isolation, Crimson Dark & Ice Frost Light palettes, uniform 3-card swipe carousel with compact centered dots, and zero Unicode emojis. |
| **32-Bit Float 10-Band EQ + Live Audio Mode** | Persistent Media3 `BaseAudioProcessor` (`YPlayParametricEqProcessor`) with 10 RBJ bands (`31 Hz–16 kHz`), manual preamp + auto-headroom limiter, 8 presets, streamlined `LiveAudioStage` (`2.dp` waveform scrubber, cover pulse, crossfade `0–6s`), and live response curve UI. |
| **XiTrue XT Cards + Offline Vault + Story Share** | Anonymous local SQLite counters (`yplay.db` v3, `allowBackup="false"`), 5 rank skins (`Rookie -> Legend`), inline unlock hints, animated `Session mix` donut chart, top-played card preview (hidden in Incognito), `.html` + SVG QR vault, CameraX scanner, and Story/Feed PNG export. |
| **Cross-Device Sniffer, YT Feed & Self-Updater** | Low-RAM `DeviceTier` scaling, laid-out `1080x1920` `WebViewNetworkSniffer`, region-aware `YouTube Feed`, Spotify embed-to-YouTube playlist import, `MP4`/`MP3`/`Opus`/`M4A` conversion, and in-app **Small vs Universal** APK chooser with SHA-256 + signing verification. |
| **Hidden 3D Hologram `(i)` Card & Auto Bug Vault** | Collapsed at rest (`0%` idle CPU) until `(i)` opens a `94%` dark-black overlay with dot-matrix intro, flip changelog & GitHub profile, sanitized `YP-XXXX-XXXX` Bug Code crash/error logs, and searchable Help Docs. |

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_dark.png" alt="Home carousel dark theme" width="220" /><br />
      <sub><strong>Home Carousel (Crimson Dark)</strong><br />Uniform 3-card deck, compact centered dots &amp; Discover</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_light.png" alt="Home light theme" width="220" /><br />
      <sub><strong>Home &amp; Continue (Ice Frost Light)</strong><br />Progress cards, frosted glass surface &amp; floating pill nav</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_dark.png" alt="Stream tab dark theme" width="220" /><br />
      <sub><strong>Quick Stream</strong><br />Paste banner, flat chip strip &amp; top-right server selector</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_audio_mode_dark.png" alt="Live Audio Mode dark theme" width="220" /><br />
      <sub><strong>Audio Now Playing</strong><br />Streamlined cover stage, waveform scrubber &amp; controls</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_eq_dark.png" alt="32-bit float 10-band equalizer dark theme" width="220" /><br />
      <sub><strong>10-Band Float Preamp EQ</strong><br />RBJ response curve, Auto headroom &amp; 8 presets</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_player_dark.png" alt="Hybrid player HUD dark theme" width="220" /><br />
      <sub><strong>Hybrid Media3 Player</strong><br />SurfaceView scanout, Lock, Speed, EQ, A-B &amp; Fit cycle</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_xitrue_dark.png" alt="XiTrue XT Card sheet" width="220" /><br />
      <sub><strong>XiTrue XT Card (Offline)</strong><br />Top played art, locked skin hints &amp; animated Session mix pie</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_update_pkg_dark.png" alt="In-app Small vs Universal update package selector" width="220" /><br />
      <sub><strong>In-App Package Selector</strong><br />Pick Small (Device ABI) or Universal before installing</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_dev_holo_back_dark.png" alt="Hologram developer card back" width="220" /><br />
      <sub><strong>Hologram Card (Flipped)</strong><br />Release highlights, GitHub profile &amp; IG Bug Code</sub>
    </td>
  </tr>
</table>

---

## What's New in `v1.3.5-BETA`

- **Direct In-App Small / Universal Package Choice:** Choose **Small** (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) for fast ~64 MB updates or **Universal** (`202.8 MB`) inside the update prompt or **Settings -> Open Beta & Updates**, with per-variant SHA-256 verification and safe `.apk.part` resume isolation.
- **32-Bit Float 10-Band Preamp EQ:** Custom `YPlayParametricEqProcessor` across `31 Hz–16 kHz` with 25ms zipper-free ramping, manual preamp gain, auto-headroom limiter, underrun bypass protection, and 8 presets.
- **Home, Audio & XiTrue Visual Refinements:** Centered compact morph dots and equal `192dp` cards on Home, clean `Y PLAY` top wordmark, uncluttered Audio Now Playing stage, and upgraded XiTrue XT Card (`Tier #N · XT`, active source/time window, square `Top played` art, left stats, locked swatch hints, and animated `Session mix` donut chart).
- **Navigation, Orientation & Updater Fixes:** Navigation Compose multi-tab stacks (`saveState`/`restoreState`), `OrientationController` preventing miniplayer close rotation glitches, `singleTask` link handling, update notification action routing in `MainActivity`, and full-height expanded update sheets (`skipPartiallyExpanded = true`).

Full change history is in [CHANGELOG.md](CHANGELOG.md).

---

## Features

- **Multi-Source Streaming:** Resolve YouTube, YouTube Live, playlists, X/Twitter, TikTok, Pinterest, Reddit, Instagram, GitHub/direct MP4, and HLS/M3U links directly inside the in-app player without leaving for a browser.
- **Selectable Extraction Backends & Cookies:** Switch between Native (`NewPipeExtractor` + `yt-dlp` + WebView sniffer), Piped, Invidious, Cobalt, or custom instances, with local per-site cookies for authenticated sources.
- **Player Stage & 10-Band Audio Toolkit:** Dual-stage `SurfaceView`/`TextureView`, pinch zoom (`1.0x–2.5x`), `Hold 2x` long-press boost, left/right brightness & volume swipes, back-swipe safe margins, playback speed (`0.5x`–`3x`), 10-band float Parametric Equalizer + preamp presets, A-B loop markers, sleep timer presets, subtitle sync (`-/+ ms`), `Frame Shot`, gesture lock, and PiP.
- **Offline Downloads & Audio Conversion:** Save MP4 at chosen resolutions or convert to `MP3`, `Opus`, or `M4A` (`96–320 kbps`) with custom filenames, embedded video thumbnail cover art, concurrent queue limits (`1–3`), and MediaStore or SAF custom folder output.
- **Library, Playlists & Extension Repos:** Scan local device video folders with cached WebP thumbnails, manage custom playlists, subscribe to `yplay-repo-v1` JSON or `.m3u`/`.m3u8` feeds, and launch `YMiniPlayerBar` or screen-off background audio via `MediaSession`.
- **On-Device XiTrue & Privacy Controls:** Local-only XiTrue rank & usage stats, Story/Feed PNG sharing, offline `.html` / SVG QR XT Cards, CameraX scanner, Incognito mode, pause watch history toggle, one-tap resets, and sanitized diagnostic Bug Codes (`YP-XXXX-XXXX`).

---

## Downloads (Open Beta)

Signed R8-minified packages for **`v1.3.5-BETA`** (`versionCode 10`) — click any link below to download directly, or update inside Y Play and pick **Small** or **Universal** in the prompt:

| Variant | Direct Download | Size | SHA-256 |
| --- | --- | --- | --- |
| **Small — ARM64 (Recommended)** | [yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk) | `67,238,869 B` (`~64.1 MB`) | `3053c9b4ba6cea64c14395edb5437638f1073c279b3fd4021a73a9ed450a65b9` |
| **Small — ARMv7 (32-bit)** | [yplay-v1.3.5-BETA-armeabi-v7a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-armeabi-v7a-release-signed.apk) | `60,582,887 B` (`~57.8 MB`) | `fe31c41ced96d5adaaccd2f25b2e3664bb91ba87e3a3eb41370b7bab387247c2` |
| **Small — x86_64** | [yplay-v1.3.5-BETA-x86_64-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-x86_64-release-signed.apk) | `70,237,114 B` (`~67.0 MB`) | `c749fc02f9a2d837dcaa114efcc854d91e2010ded7cce534ee64c8a2f0cc3d63` |
| **Small — x86** | [yplay-v1.3.5-BETA-x86-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-x86-release-signed.apk) | `65,829,791 B` (`~62.8 MB`) | `259087ccb9be9e041cfc133bee6d4889d4e18367561fb5505cc0e8253bab190d` |
| **Universal (All ABIs)** | [yplay-v1.3.5-BETA-universal-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk) | `212,685,767 B` (`~202.8 MB`) | `94f618ff3a664ba7926ca442d48e618e2107246b1267748f1cee3839c250d62f` |
| **Web Companion (PWA Archive)** | [yplay-v1.3.5-BETA-web-pwa.zip](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-web-pwa.zip) | `281,229 B` (`~274.6 KB`) | `bbe4c0eb1baca11f49fcb9ae70e4a53bb963c839d31f5d47ced9a423e68abeb9` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android devices run **ARM64 (`arm64-v8a`)**. Open the downloaded `.apk`, allow installs from your browser/file manager once, and turn on **Settings -> Join Open Beta** to choose between Small or Universal builds and install future updates directly inside Y Play.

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

## Developer & Links

**Yuan Xieng** — AI-Skilled Android & Systems Developer

- **Focus:** AI-assisted mobile engineering, Kotlin/Jetpack Compose architecture, low-CPU graphics rendering (`360dp` `FixedScale`, cached dot-matrix lattices, physics springs), and Media3 playback pipelines.
- **Media & Offline Systems:** Hardware `SurfaceView`/`TextureView` rendering, 20Hz live FFT audio stage (`Visualizer`), `NewPipeExtractor`, `youtubedl-android` + FFmpeg conversions, and local SQLite `XiTrue` + auto Bug Code vaults.
- **Quality & Release Workflow:** Automated JVM + Compose emulator testing, headless R8 release smoke checks, strict secret scanning, and signed multi-ABI APK releases.
- **Quick Links:** [Latest APK Downloads (`v1.3.5-BETA`)](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA) &bull; [GitHub (`@yuan-desu-ultea`)](https://github.com/yuan-desu-ultea) &bull; [Instagram (`@yuanxieng`)](https://www.instagram.com/yuanxieng/) &bull; [Report Bug / Issues](https://github.com/yuan-desu-ultea/Y-Play/issues)

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
