<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play &mdash; Android Media Player &amp; Downloader</h1>

<p align="center">
  <strong>Native Android 10&ndash;16 Video &amp; Audio Player</strong> built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code>, and bundled FFmpeg.<br />
  <code>360dp</code> FixedScale UI &bull; Live Audio FFT Stage &bull; YouTube Feed &amp; Spotify Sync &bull; Offline MP3 / Opus / M4A / MP4 &bull; On-Device XiTrue XT Cards
</p>

<p align="center">
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA">
    <img src="https://img.shields.io/badge/Open%20Beta-v1.4.0--BETA-C61826?style=for-the-badge" alt="Open Beta v1.4.0-BETA" />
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
  <strong>Latest Release:</strong> <code>v1.4.0-BETA</code> (Build <code>12</code> &bull; Final Open Beta) &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-arm64-v8a-release-signed.apk"><strong>Download APK (Small · ARM64)</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-universal-release-signed.apk"><strong>Universal APK</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA">All Releases</a> &nbsp;&bull;&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;&bull;&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;&bull;&nbsp;
  <a href="#features">Features</a> &nbsp;&bull;&nbsp;
  <a href="#developer--links">Developer</a>
</p>

> [!TIP]
> **Easy Download (`v1.4.0-BETA` — Final Open Beta; choose Small or Universal inside the app or below):**
> - **Small — ARM64 Phones (Recommended, `64.2 MB`):** [**Direct Download (`yplay-v1.4.0-BETA-arm64-v8a-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-arm64-v8a-release-signed.apk)
> - **Universal — All Android Devices (`203.0 MB`):** [**Direct Download (`yplay-v1.4.0-BETA-universal-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-universal-release-signed.apk)
> - **In-App Updates & Package Switch:** Open **Settings -> Open Beta & Updates** -> **Check for updates** or **Switch APK package** to pick **Small** vs **Universal** and install directly inside Y Play. [**Open `v1.4.0-BETA` Release**](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA)

---

## All-Time Downloads & Peak Feature Growth

<!-- RELEASE_GRAPH_START -->
<p align="center">
  <img src="docs/release-evolution-dark.svg" alt="Y Play GitHub Releases all-time download counts and peak feature progression chart" width="960" />
</p>

| Release | Build & Date | Downloads (Live / Synced) | Peak Feature |
| --- | --- | --- | --- |
| [`v1.4.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA) | Build `12` · Dec 17 | ![v1.4.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.4.0-BETA/total?style=flat-square&color=C61826&labelColor=09090C&label=Live) (`0` on fresh Build 12 assets) | Network Private DNS, 7-tier 3D Material Badges, un-mirrored Seeker spring HUD & orientation lock fixes |
| [`v1.3.5-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA) | Build `11` · Dec 16 | ![v1.3.5-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.5-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`14` synced) | 32-bit float 10-band EQ, Small/Universal OTA, Display Size presets & API 29–33 optimization |
| [`v1.3.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA) | Build `9` · Dec 15 | ![v1.3.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`41` synced) | Offline XiTrue XT Cards (QR / `.html`) & Live Audio FFT Stage |
| [`v1.2.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0-BETA) | Build `8` · Dec 12 | ![v1.2.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`15` synced) | Hybrid `SurfaceView`/`TextureView` stage & hidden 3D Hologram `(i)` Dev Card |
| [`v1.1.13-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.1.13-BETA) | Build `7` · Dec 11 | ![v1.1.13-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.1.13-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | Zero-pause quality switching & offline MP3 / Opus / M4A / MP4 Downloader |
| [`v1.2.12-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.12-beta) | Build `6` · Dec 10 | ![v1.2.12-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.12-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`13` synced) | Pure Jetpack Compose remake & SHA-256 self-updater |
| [`v1.2.11-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.11-beta) | Build `4` · Dec 9 | ![v1.2.11-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.11-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`12` synced) | Native Media3 `<200ms` cache playback & Social Sniffer |
| [`v1.2.0`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0) | Build `3` · Dec 8 | ![v1.2.0 downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`12` synced) | Android 10+ foundation & standalone Web Companion |

> **All-Time GitHub Total:** **`123` downloads** across `8` releases (auto-synced `2026-12-17` via GitHub Actions + live shields).
<!-- RELEASE_GRAPH_END -->

---

## Visual Theme & Architecture at a Glance

| Pillar | What It Ships |
| --- | --- |
| **Proportional `360dp` UI + Display Size Presets** | Root `FixedScale` layout scaling (`0.84x` V Small through `1.10x` Large, `480dp` tablet cap), single-owner stacked Back navigation (`tabBackStack` + `settingsPageStack`), Crimson Dark & Ice Frost Light palettes, uniform 3-card swipe carousel, and wrapped pill rows without clipping. |
| **Android 10–13 Optimization + Leaf State** | `NativePlaybackStatus` splits `250–500ms` ticks into leaf composables (`YMiniPlayerBar`, scrubbers, captions), batched Canvas points & `drawWithCache` vector icons, non-FBO morph `CaptionsIcon`, and per-tier API 29–33 buffer/thermal tuning. |
| **32-Bit Float 10-Band EQ + Live Audio Mode** | Persistent Media3 `BaseAudioProcessor` (`YPlayParametricEqProcessor`) with 10 RBJ bands (`31 Hz–16 kHz`), manual preamp + auto-headroom limiter, 8 presets, streamlined `LiveAudioStage` (`2.dp` waveform scrubber, cover pulse, crossfade `0–6s`), and live response curve UI. |
| **XiTrue XT Cards, 3D Badges & Swipe Profile** | Anonymous local SQLite counters (`yplay.db` v3, `allowBackup="false"`), 7 3D beveled material badges (`Wood -> Purple Ruby`) with ambient shine smear, swipeable User Profile pager inside Home Carousel, offline `.html` + SVG QR vault, CameraX scanner, and safe-margined PNG sharing. |
| **Network DNS, Sniffer, YT Feed & Updater** | Settings **Network** category with friendly Private DNS selection (`AdGuard DNS` default), low-RAM `DeviceTier` scaling, laid-out `1080x1920` `WebViewNetworkSniffer`, region-aware `YouTube Feed`, Spotify playlist import, `MP4`/`MP3`/`Opus`/`M4A` conversion, and in-app **Small vs Universal** OTA updates. |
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

## What's New in `v1.4.0-BETA` (`Build 12` — Final Open Beta)

- **Settings `Network` Category & Private DNS (`AdGuard DNS` Default):** Organized DNS selection (showing friendly provider names only, defaulting to `AdGuard DNS` DoH), `Data saver on mobile`, `Audio only on mobile data`, and the `Extractor & stream server` shortcut inside a dedicated **Network** category and sub-page.
- **Un-Mirrored Seeker Icons & Spring Double-Tap HUD:** True counter-clockwise Back and clockwise Forward arcs with tangent arrowheads and configurable `tnum` step numerals (`±46° -> 0°` Snappy spring spin + streak counter), crisp `44dp`-hit `HeadphonesIcon`, `Equalizer` + `Download` quick buttons in Portrait & Landscape HUD top chrome, and active-player click guards.
- **1 ms Miniplayer-Close Orientation Glitch Fix:** Locked compact phones (`< 600dp`) cleanly to Portrait, eliminated `SCREEN_ORIENTATION_UNSPECIFIED` fallbacks on fullscreen exit, and guarded fullscreen transitions so rapid HUD exit + miniplayer close never rotates the app to landscape.
- **7-Tier 3D Material Badges, Swipe Profile & Engine Optimizations:** Added `Wood -> Silver -> Gold -> Platinum -> Diamond -> Ruby -> Purple Ruby` 3D beveled badges with ambient shine smear, moved Profile directly into Home Carousel Card 3, simplified `YTopChromeBar` to a compact circular `<` back button, paused infinite ambient animations while fullscreen Player runs, and removed per-tick allocations in audio visualization & texture layout.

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

Signed R8-minified packages for **`v1.4.0-BETA`** (`versionCode 12` — Final Open Beta) — click any link below to download directly, or update inside Y Play and pick **Small** or **Universal** in the prompt:

| Variant | Direct Download | Size | SHA-256 |
| --- | --- | --- | --- |
| **Small — ARM64 (Recommended)** | [yplay-v1.4.0-BETA-arm64-v8a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-arm64-v8a-release-signed.apk) | `67,369,941 B` (`~64.2 MB`) | `5ace3c1857a00fddc287901ce8bd79115553b4c1ac6430dc1f2d491b7e2fb526` |
| **Small — ARMv7 (32-bit)** | [yplay-v1.4.0-BETA-armeabi-v7a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-armeabi-v7a-release-signed.apk) | `60,713,959 B` (`~57.9 MB`) | `b174e8e466d96b931b808ab5f69b5fa4bc35a67435636468574290baae9253a8` |
| **Small — x86_64** | [yplay-v1.4.0-BETA-x86_64-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-x86_64-release-signed.apk) | `70,368,186 B` (`~67.1 MB`) | `1ec6aeccf17f6ab98f70d9b753fe11c35a55eb2c6c692ab8ac457c4586c9c950` |
| **Small — x86** | [yplay-v1.4.0-BETA-x86-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-x86-release-signed.apk) | `65,960,863 B` (`~62.9 MB`) | `10519c1592c1e5ffc2667fc391fa7c697dc340071ef24dad613e18f7c499adae` |
| **Universal (All ABIs)** | [yplay-v1.4.0-BETA-universal-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-universal-release-signed.apk) | `212,816,839 B` (`~203.0 MB`) | `01559d7bae8880e7f17b348f68bedf9b4cfcd8ed3c871740bc0fdf05c48b455c` |
| **Web Companion (PWA Archive)** | [yplay-v1.4.0-BETA-web-pwa.zip](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.4.0-BETA/yplay-v1.4.0-BETA-web-pwa.zip) | `281,229 B` (`~274.6 KB`) | `bbe4c0eb1baca11f49fcb9ae70e4a53bb963c839d31f5d47ced9a423e68abeb9` |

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
- **Quick Links:** [Latest APK Downloads (`v1.4.0-BETA`)](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA) &bull; [GitHub (`@yuan-desu-ultea`)](https://github.com/yuan-desu-ultea) &bull; [Instagram (`@yuanxieng`)](https://www.instagram.com/yuanxieng/) &bull; [Report Bug / Issues](https://github.com/yuan-desu-ultea/Y-Play/issues)

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
