<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play &mdash; Android Media Player &amp; Downloader</h1>

<p align="center">
  <strong>Native Android 10&ndash;16 Video &amp; Audio Player</strong> built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code>, and bundled FFmpeg.<br />
  <code>360dp</code> FixedScale UI &bull; 8-Rank XiTrue XT Cards (Wood &rarr; Crimson) &bull; Custom DoH DNS &amp; Ad/Popup Blocker &bull; Video+Audio Muxed Downloader
</p>

<p align="center">
  <a href="CHANGELOG.md">
    <img src="https://img.shields.io/badge/Stable%20Release-v1.6.0--Stable-C61826?style=for-the-badge" alt="Stable Release v1.6.0-Stable" />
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
  <strong>Latest Release:</strong> <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.6.0-Stable"><code>v1.6.0-Stable</code></a> (Build <code>14</code>) &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-arm64-v8a-release-signed.apk"><strong>Download APK (Small · ARM64)</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-universal-release-signed.apk"><strong>Universal APK</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/latest">Latest Release</a> &nbsp;&bull;&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;&bull;&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;&bull;&nbsp;
  <a href="#features">Features</a> &nbsp;&bull;&nbsp;
  <a href="#developer--links">Developer</a>
</p>

> [!TIP]
> **Quick Install (`v1.6.0-Stable` · Build `14` · Minor Streaming Bugs Fixed):**
> - **Small — ARM64 Phones (`66.0 MB`):** [**Direct Download (`yplay-v1.6.0-Stable-arm64-v8a-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-arm64-v8a-release-signed.apk)
> - **Universal — All Android Devices (`204.7 MB`):** [**Direct Download (`yplay-v1.6.0-Stable-universal-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-universal-release-signed.apk)
> - **In-App Updates & Package Switch:** Open **Settings -> Check for updates** or **Switch APK package** to pick **Small** vs **Universal** inside Y Play (OTA endpoint: [`version.json`](https://yuan-desu-ultea.github.io/Y-Play/version.json)).

---

## All-Time Downloads & Peak Feature Growth

<!-- RELEASE_GRAPH_START -->
<p align="center">
  <img src="docs/release-evolution-dark.svg" alt="Y Play GitHub Releases all-time download counts and peak feature progression chart" width="960" />
</p>

| Release | Build & Date | Downloads (Live / Synced) | Peak Feature |
| --- | --- | --- | --- |
| [`v1.6.0-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.6.0-Stable) | Build `14` · Dec 19 | ![v1.6.0-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.6.0-Stable/total?style=flat-square&color=C61826&labelColor=09090C&label=Live) (`0` on fresh Build 14 assets) | Minor streaming bugs fixed: proxy deadlock, sniffer probes, IG/social extraction, CandidateFallback & DNS/cookie hardening |
| [`v1.5.0-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.5.0-Stable) | Build `13` · Dec 18 | ![v1.5.0-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.5.0-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`15` synced) | First Stable release: 8-rank XiTrue points/badges, 34x7 heatmap, Custom DoH + Ad/Popup blocker & Video->Audio->Mix downloads |
| [`v1.4.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA) | Build `12` · Dec 17 | ![v1.4.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.4.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | Network Private DNS, 7-tier 3D Material Badges, un-mirrored Seeker spring HUD & orientation lock fixes |
| [`v1.3.5-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA) | Build `11` · Dec 16 | ![v1.3.5-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.5-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`21` synced) | 32-bit float 10-band EQ, Small/Universal OTA, Display Size presets & API 29–33 optimization |
| [`v1.3.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA) | Build `9` · Dec 15 | ![v1.3.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`43` synced) | Offline XiTrue XT Cards (QR / `.html`) & Live Audio FFT Stage |
| [`v1.2.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0-BETA) | Build `8` · Dec 12 | ![v1.2.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`15` synced) | Hybrid `SurfaceView`/`TextureView` stage & hidden 3D Hologram `(i)` Dev Card |
| [`v1.1.13-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.1.13-BETA) | Build `7` · Dec 11 | ![v1.1.13-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.1.13-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | Zero-pause quality switching & offline MP3 / Opus / M4A / MP4 Downloader |
| [`v1.2.12-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.12-beta) | Build `6` · Dec 10 | ![v1.2.12-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.12-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`13` synced) | Pure Jetpack Compose remake & SHA-256 self-updater |
| [`v1.2.11-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.11-beta) | Build `4` · Dec 9 | ![v1.2.11-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.11-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`12` synced) | Native Media3 `<200ms` cache playback & Social Sniffer |
| [`v1.2.0`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0) | Build `3` · Dec 8 | ![v1.2.0 downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`12` synced) | Android 10+ foundation & standalone Web Companion |

> **All-Time GitHub Total:** **`163` downloads** across `10` releases (auto-synced `2026-12-19` via GitHub Actions + live shields).
<!-- RELEASE_GRAPH_END -->

---

## Visual Theme & Architecture at a Glance

| Pillar | What It Ships |
| --- | --- |
| **Proportional `360dp` UI + Display Size Presets** | Root `FixedScale` layout scaling (`0.84x` V Small through `1.10x` Large, `480dp` tablet cap), single-owner stacked Back navigation (`tabBackStack` + `settingsPageStack`), Crimson Dark & Ice Frost Light palettes, uniform 3-card swipe carousel, and wrapped pill rows without clipping. |
| **Android 10–13 Optimization + 3-Page Slider** | `NativePlaybackStatus` isolates `250–500ms` ticks into leaf composables, `HomeCarousel` adds spring rolling counters, `0.3x` parallax drift & `LocalFreezeGlassBlur` while swiping, batched Canvas dots & `drawWithCache` icons, zero-recomposition badge draw loops, and API 29–33 buffer/thermal tuning. |
| **32-Bit Float 10-Band EQ + Live Audio Mode** | Persistent Media3 `BaseAudioProcessor` (`YPlayParametricEqProcessor`) with 10 RBJ bands (`31 Hz–16 kHz`), manual preamp + auto-headroom limiter, 8 presets, streamlined `LiveAudioStage` (`2.dp` waveform scrubber, cover pulse, crossfade `0–6s`), and live response curve UI. |
| **8-Rank XiTrue Engine, Badges & 34×7 Heatmap** | Offline SQLite counters (`yplay.db` v4, `allowBackup="false"`), 8 ranks (**Wood -> Silver -> Platinum -> Gold -> Emerald -> Diamond -> Ruby -> Crimson**), `10 pts/audible hr` (muted = `0`), 32 per-title tasks, pre-rendered 1024px bitmaps + SVG sources, GPU spring idle/Crimson ember effects, 34×7 Canvas heatmap, CameraX scanner, and `1080×1350` PNG / expiring `.html` sharing. |
| **Custom DoH DNS, Ad/Popup Blocker & Muxed Downloads** | Settings **Network** Private DNS selector (`AdGuard DNS` default + Custom DoH host entry), local `127.0.0.1` HTTP/`CONNECT` proxy for Chromium & `yt-dlp`, backend ad/popup redirect blocker while sniffing, sequential Video -> Audio -> FFmpeg/MediaMuxer downloads (`MP4`/`MP3`/`Opus`/`M4A`), YT Feed, Spotify sync & OTA **Small vs Universal** updater. |
| **Hidden 3D Hologram `(i)` Card & Auto Bug Vault** | Collapsed at rest (`0%` idle CPU) until `(i)` opens a `94%` dark-black overlay with dot-matrix intro, flip changelog & GitHub profile, sanitized `YP-XXXX-XXXX` Bug Code crash/error logs, and searchable Help Docs. |

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_dark.png" alt="Home carousel dark theme" width="220" /><br />
      <sub><strong>Home Carousel (Crimson Dark)</strong><br />Pre-rendered badge deck, spring indicators &amp; Discover</sub>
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
      <sub><strong>XiTrue XT Card (8-Rank Offline)</strong><br />Pre-rendered badge, 34&times;7 heatmap &amp; QR app footer</sub>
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

## What's New in `v1.6.0-Stable` (`Build 14` — Minor Streaming Bugs Fixed)

- **Proxy Deadlock & DNS Accuracy (`YPlayLocalDnsProxy`, `YPlayDnsResolver`):** Scaled local proxy workers (`16..48`, `SynchronousQueue`) with `CloseableSocketTask` cleanup, IPv4-first upstream connect (`2500ms`), immediate relay teardown, tighter `2500ms` DoH/DoT timeouts (`4500ms` deadline), and fixed `soaNodataBlock` so single-family timeouts never falsely block domains.
- **Sniffer, Probe & WebView Fixes (`MediaSniffer`, `WebViewNetworkSniffer`, `BackendPopupAdBlocker`, `MainActivity`):** Rejected non-media JSON strings (`.jpg`/`.js`/`.json`), switched `probe()`/`fetch()` to cancellable `readUpTo()` checks, filtered `JUNK`/`AD` against URL paths only, stripped Meta/IG `bytestart`/`byteend` params, expanded lowercase hex unescapes, added `fetch`/`XHR`/JSON hooks, raised trap threshold (`zIndex >= 999`), resized `snifferHost` to a real mobile viewport, and switched WebView DNS checks to cache-only `isHostKnownBlocked()`.
- **Playback Fallback & Error Surfacing (`NativeMediaEngine`, `SniffPlayback`, `YPlayViewModel`, `PlayerScreen`, `UpdateAndShareSheets`):** Attached `CandidateFallback` on warm/prewarm/quality-switch paths, swapped EQ processors on warm swap, added single video-only retry on paired-audio `403`/`404`, excluded permanent HTTP codes from live retries, broke empty-candidate re-resolve loops, moved lazy queue resolve to `Dispatchers.IO`, and surfaced `statusHint` and `shareError` in UI.
- **Social Extractors, Cookies, Routing & Cache (`SocialExtractors`, `StreamResolver`, `LinkRouter`, `CookieStore`, `SharedHttpClient`, `StreamCacheStore`, `SettingsStore`, `site_rules.json`, `AndroidManifest.xml`, `proguard-rules.pro`):** Scoped cookies via `siteRoot()`, added apex + `www.` import/clear and temporary Netscape `--cookies` export for `yt-dlp` (removed `--no-check-certificates`, added `destroyProcessById()` on timeout), unwrapped `t.co`, disabled background WebView sniffing in `PreResolveQueue`, bumped `StreamCacheStore` to `FORMAT_VERSION = 4` (`fps`/`codec`), defaulted `lowRamBuffer` from `isLowRamDevice`, updated `site_rules.json`, added missing `<intent-filter>` hosts, and added `@JavascriptInterface` + line-number ProGuard rules.

Prior release highlights (`v1.5.0-Stable`, Build `13`): 8-rank XiTrue points/badges, 34×7 heatmap, `1080×1350` PNG share, Custom DoH Private DNS & sequential Video -> Audio -> Mix downloads. Full release history is in [CHANGELOG.md](CHANGELOG.md).

---

## Features

- **Multi-Source Streaming:** Resolve YouTube, YouTube Live, playlists, X/Twitter, TikTok, Pinterest, Reddit, Instagram, GitHub/direct MP4, and HLS/M3U links directly inside the in-app player without leaving for a browser.
- **Selectable Extraction Backends & Cookies:** Switch between Native (`NewPipeExtractor` + `yt-dlp` + WebView sniffer), Piped, Invidious, Cobalt, or custom instances, with local per-site cookies for authenticated sources.
- **Player Stage & 10-Band Audio Toolkit:** Dual-stage `SurfaceView`/`TextureView`, pinch zoom (`1.0x–2.5x`), `Hold 2x` long-press boost, left/right brightness & volume swipes, back-swipe safe margins, playback speed (`0.5x`–`3x`), 10-band float Parametric Equalizer + preamp presets, A-B loop markers, sleep timer presets, subtitle sync (`-/+ ms`), `Frame Shot`, gesture lock, and PiP.
- **Offline Video+Audio Muxed Downloads & Audio Conversion:** Sequential Video -> Audio -> FFmpeg/`MediaMuxer` muxing with timeout retries, custom filenames, `MP4` resolution picking or `MP3`/`Opus`/`M4A` (`96–320 kbps`) conversion with embedded cover art, concurrent queue limits (`1–3`), and MediaStore or SAF custom folder output.
- **Custom Private DNS & Ad/Popup Blocker:** Dedicated Settings **Network** panel (`AdGuard DNS` default, Cloudflare, Quad9, Google, NextDNS, or Custom DoH host like `dns.adguard.com`), local `127.0.0.1` proxy enforcement for WebView Sniffer & `yt-dlp`, and backend ad/popup redirect blocking while sniffing streams.
- **Library, Playlists & Extension Repos:** Scan local device video folders with cached WebP thumbnails, manage custom playlists, subscribe to `yplay-repo-v1` JSON or `.m3u`/`.m3u8` feeds, and launch `YMiniPlayerBar` or screen-off background audio via `MediaSession`.
- **On-Device 8-Rank XiTrue & Privacy Controls:** Audible-only watch points (`10 pts/hr`, muted = `0`), 32 per-title tasks across **Wood -> Crimson**, pre-rendered 1024px animated badges, 34×7 Watch Activity Heatmap, `1080×1350` PNG cards, offline `.html` / SVG QR XT Cards, CameraX scanner, Incognito mode, pause watch history toggle, one-tap resets, and sanitized Bug Codes (`YP-XXXX-XXXX`).

---

## Downloads (`v1.6.0-Stable` — Latest GitHub Release)

Signed R8-minified binary packages for **`v1.6.0-Stable`** (`versionCode 14`, Stable release — minor streaming bugs fixed). Click any link below to download directly from [GitHub Releases](https://github.com/yuan-desu-ultea/Y-Play/releases/latest), or update inside Y Play and pick **Small** or **Universal** in the prompt:

| Variant | Direct Download | Size | SHA-256 |
| --- | --- | --- | --- |
| **Small — ARM64 (Recommended)** | [yplay-v1.6.0-Stable-arm64-v8a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-arm64-v8a-release-signed.apk) | `69,193,786 B` (`~66.0 MB`) | `66d4b31d5de560c6f19f336f6a3f05d0312b42b08ced491fbcd125212585c6d2` |
| **Small — ARMv7 (32-bit)** | [yplay-v1.6.0-Stable-armeabi-v7a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-armeabi-v7a-release-signed.apk) | `62,537,804 B` (`~59.6 MB`) | `665af4b75e7c1a7628e37d1abf4bbe455ef9e2ee377b95bc046916555f667b55` |
| **Small — x86_64** | [yplay-v1.6.0-Stable-x86_64-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-x86_64-release-signed.apk) | `72,196,127 B` (`~68.9 MB`) | `c0b8b259b65df4ca8734632fe79a32d469d6d7a96eee307bf2dd944bb4f0d5f7` |
| **Small — x86** | [yplay-v1.6.0-Stable-x86-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-x86-release-signed.apk) | `67,784,708 B` (`~64.6 MB`) | `3aac3c993f9b10686f4c4a66b7d41595e55eb19d2a7dde9793355ff370b6b87d` |
| **Universal (All ABIs)** | [yplay-v1.6.0-Stable-universal-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-universal-release-signed.apk) | `214,640,684 B` (`~204.7 MB`) | `a0e4ea9ef789f4a1977a8213275802ffd40b53b3df80b2decd2fb003fea6b242` |
| **Web Companion (PWA Archive)** | [yplay-v1.6.0-Stable-web-pwa.zip](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.6.0-Stable/yplay-v1.6.0-Stable-web-pwa.zip) | `156,384 B` (`~152.7 KB`) | `3cf2ba5cc75aec26635b77878657f81791af6baa8bcb220f369ab1bc0eab4874` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android devices run **ARM64 (`arm64-v8a`)**. Open the downloaded `.apk`, allow installs from your browser/file manager once, and use **Settings -> Check for updates** to choose between Small or Universal builds directly inside Y Play (`v1.6.0-Stable` ships on both Stable and Open Beta update channels).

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

- **Focus:** AI-assisted mobile engineering, Kotlin / Jetpack Compose architecture, zero-recomposition GPU draw-phase animations (`360dp` `FixedScale`, cached dot lattices, spring physics), and Media3 playback pipelines.
- **Media & Offline Systems:** Hardware `SurfaceView`/`TextureView` rendering, 20Hz live FFT audio stage (`Visualizer`), 32-bit float 10-band EQ, Custom DoH `YPlayLocalDnsProxy` + backend popup/ad blocker, sequential Video -> Audio -> Mix FFmpeg downloads, and local SQLite `XiTrue` (`8` ranks) + auto Bug Code vaults.
- **Quality & Release Workflow:** Automated JVM + Compose emulator testing, `Choreographer` frame-cadence checks, headless R8 release smoke verification, strict secret hygiene, and signed multi-ABI APK splits.
- **Quick Links:** [GitHub Releases & APKs](https://github.com/yuan-desu-ultea/Y-Play/releases) &bull; [`CHANGELOG.md` (`v1.5.0-Stable`)](CHANGELOG.md) &bull; [GitHub Profile (`@yuan-desu-ultea`)](https://github.com/yuan-desu-ultea) &bull; [Instagram (`@yuanxieng`)](https://www.instagram.com/yuanxieng/) &bull; [Report Bug / Issues](https://github.com/yuan-desu-ultea/Y-Play/issues)

<sub><strong>Searchable Topics:</strong> <code>android</code> &bull; <code>kotlin</code> &bull; <code>jetpack-compose</code> &bull; <code>media3</code> &bull; <code>exoplayer</code> &bull; <code>video-player</code> &bull; <code>audio-player</code> &bull; <code>youtube-downloader</code> &bull; <code>yt-dlp</code> &bull; <code>newpipe-extractor</code> &bull; <code>ffmpeg</code> &bull; <code>adblocker</code> &bull; <code>private-dns</code> &bull; <code>equalizer</code> &bull; <code>audio-visualizer</code> &bull; <code>picture-in-picture</code> &bull; <code>hls-player</code> &bull; <code>streaming-app</code> &bull; <code>xitrue</code></sub>

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
