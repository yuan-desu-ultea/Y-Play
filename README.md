<p align="center">
  <img src="docs/yplay-logo.svg" alt="Y Play logo" width="88" height="88" />
</p>

<h1 align="center">Y Play &mdash; Android Media Player &amp; Downloader</h1>

<p align="center">
  <strong>Native Android 10&ndash;16 Video &amp; Audio Player</strong> built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code>, and bundled FFmpeg.<br />
  <code>360dp</code> FixedScale UI &bull; Live Audio FFT Stage &bull; YouTube Feed &amp; Spotify Sync &bull; Offline MP3 / Opus / M4A / MP4 &bull; On-Device XiTrue XT Cards
</p>

<p align="center">
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA">
    <img src="https://img.shields.io/badge/Open%20Beta-v1.3.0--BETA-C61826?style=for-the-badge" alt="Open Beta v1.3.0-BETA" />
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
  <strong>Latest Release:</strong> <code>v1.3.0-BETA</code> (Build <code>9</code>) &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-arm64-v8a-release-signed.apk"><strong>Download APK (ARM64)</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA">All Releases</a> &nbsp;&bull;&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;&bull;&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;&bull;&nbsp;
  <a href="#features">Features</a> &nbsp;&bull;&nbsp;
  <a href="#developer--links">Developer</a>
</p>

> [!TIP]
> **Easy Download (`v1.3.0-BETA`):**
> - **Phones (ARM64 — Recommended, `63.6 MB`):** [**Direct Download (`yplay-v1.3.0-BETA-arm64-v8a-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-arm64-v8a-release-signed.apk)
> - **All Android Devices (`Universal`, `202.3 MB`):** [**Direct Download (`yplay-v1.3.0-BETA-universal-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-universal-release-signed.apk)
> - **Release Page & Checksums:** [**Open `v1.3.0-BETA` Release**](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA) &bull; Turn on **Settings -> Join Open Beta** for verified in-app updates, or click **Watch -> Custom -> Releases** above.

---

## Visual Theme & Architecture at a Glance

| Pillar | What It Ships |
| --- | --- |
| **Proportional `360dp` UI + 3-Card Home Carousel** | Root `FixedScale` layout scaling (`0.9x–1.3x`, `480dp` tablet cap), Crimson Dark & Ice Frost Light palettes over cached `drawWithCache` dot lattices, lifecycle-aware 3-card swipe carousel, flat hairline rows, and zero Unicode emojis. |
| **Live Audio Mode + Precision `2.dp` EQ** | Dedicated `LiveAudioStage` with 36 `2.dp` FFT stems (`AudioVisualizerBridge`), bass-reactive artwork pulse + beat haptics, `2.dp` hairline waveform scrubber, clickable synced captions, track crossfade (`0–6s`), and `YHairlineSlider`. |
| **XiTrue 5-Rank XT Cards & Offline `.html` Vault** | Anonymous local SQLite counters (`yplay.db` v3, `allowBackup="false"`, zero titles/links stored), 5 rank skins (`Rookie -> Legend`), gyro foil tilt, offline `.html` + inline SVG QR sharing, silent expiry (`One-time` / `1 hr` / `24 hr`), CameraX QR scanner, locked `FLAG_SECURE` viewer, burn ledger, and 24h temp cleanup. |
| **Cross-Device Media Sniffer, YT Feed & Spotify Sync** | Laid-out `1080x1920` Chromium `WebViewNetworkSniffer` + `MediaSniffer` JSON extraction, region-aware `YouTube Feed` (`Trending`, `Music`, `Gaming`, `Live`), Spotify embed-to-YouTube playlist import, and offline `MP4` / `MP3` / `Opus` / `M4A` conversion. |
| **Hidden 3D Hologram `(i)` Card & Auto Bug Vault** | Collapsed at rest (`0%` idle CPU) until `(i)` opens a `94%` dark-black overlay with dot-matrix intro, flip changelog & GitHub profile, sanitized `YP-XXXX-XXXX` Bug Code crash/error logs, and searchable Help Docs. |

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_dark.png" alt="Home carousel dark theme" width="220" /><br />
      <sub><strong>Home Carousel (Crimson Dark)</strong><br />XiTrue teaser, Feed, Library, Playlists &amp; Downloads</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_home_light.png" alt="Home light theme" width="220" /><br />
      <sub><strong>Home &amp; Continue (Ice Frost Light)</strong><br />Progress cards, frosted glass surface &amp; floating pill nav</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_stream_dark.png" alt="Stream tab dark theme" width="220" /><br />
      <sub><strong>Quick Stream (Redesigned)</strong><br />Paste banner, flat chip strip &amp; top-right server selector</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_yt_feed_dark.png" alt="YouTube Feed dark theme" width="220" /><br />
      <sub><strong>YouTube Feed</strong><br />Region-aware Trending, Music, Gaming &amp; Live</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_player_dark.png" alt="Hybrid player HUD dark theme" width="220" /><br />
      <sub><strong>Hybrid Media3 Player</strong><br />SurfaceView scanout, Lock, Speed, EQ, A-B &amp; Fit cycle</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_audio_mode_dark.png" alt="Live Audio Mode dark theme" width="220" /><br />
      <sub><strong>Live Audio Mode</strong><br />2dp FFT stems, waveform scrubber, lyrics &amp; crossfade</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_xitrue_dark.png" alt="XiTrue XT Card sheet" width="220" /><br />
      <sub><strong>XiTrue XT Card (Offline)</strong><br />5 rank tiers, inline SVG QR, .html export &amp; expiry</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_dev_holo_back_dark.png" alt="Hologram developer card back" width="220" /><br />
      <sub><strong>Hologram Card (Flipped)</strong><br />v1.3.0-BETA highlights, GitHub profile &amp; IG Bug Code</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/qa_settings_dark.png" alt="Settings and in-app updater" width="220" /><br />
      <sub><strong>Settings &amp; Self-Updater</strong><br />Sources hub, Open Beta toggle &amp; SHA-256 verification</sub>
    </td>
  </tr>
</table>

---

## What's New in `v1.3.0-BETA`

- **Redesigned UI Hierarchy & `FixedScale` (`360dp`):** Eliminated nested card clutter in favor of flat hairline list rows (`Home`, `YT Feed`, `Up Next`), sentence-case typography tokens (`4/8/12/16/24dp`), a 3-card lifecycle-aware Home carousel with pill-dot indicator, clipboard link banner (`"Play copied link?"`) on `Stream`, and `Extension Repos` cleanly moved into `Settings > Sources`.
- **XiTrue 5-Rank System & Offline `.html` XT Cards:** Replaced legacy `Xithru` with on-device-only `XiTrue` (`Rookie` -> `Legend` ranks, gyroscope foil tilt, anonymous counters with zero titles/links stored, `allowBackup="false"`), offline `.html` + inline SVG QR card generation (`PayloadCodec`), CameraX/file QR scanner, locked `FLAG_SECURE` viewer, silent expiry (`One-time view` / `1 hr` / `24 hr`), burn ledger, monotonic clock guard, and 24h cleanup worker.
- **Live Audio Mode & Precision `2.dp` EQ Sliders:** Added `LiveAudioStage` below top Player chrome with `AudioVisualizerBridge` 20Hz FFT stems, breathing cover halo + beat haptics, `2.dp` hairline waveform scrubber, tap-to-seek synced captions, crossfade (`0–6s`), slimmed `EqualizerIcon`, and shared `YHairlineSlider`.
- **YouTube Feed, Spotify Playlist Import & Cross-Device Sniffer:** Added region-aware `YouTubeFeedScreen`, public Spotify playlist/album/track embed resolution (`SpotifyPlaylistImporter`), nested `yplay-repo-v1` playlists, laid-out `1080x1920` Chromium `WebViewNetworkSniffer` iframe/resource detection, and `MediaSniffer` `GENERIC_JSON_URL` support.
- **Stability & Lint Fixes:** Fixed `BassBoost` zero clamping, queue `aspectMode` retention across track transitions, `MediaDownloadEngine` `MediaExtractor`-to-`MediaCodec` flag translation, `UpdatePolicy` flat/nested `"abiUrls"` parsing, bottom-safe toast positioning, and display cutout padding (`0` Android Lint errors).

Full change history is in [CHANGELOG.md](CHANGELOG.md).

---

## Features

- **Multi-Source Streaming:** Resolve YouTube, YouTube Live, playlists, X/Twitter, TikTok, Pinterest, Reddit, Instagram, GitHub/direct MP4, and HLS/M3U links directly inside the in-app player without leaving for a browser.
- **Selectable Extraction Backends & Cookies:** Switch between Native (`NewPipeExtractor` + `yt-dlp` + WebView sniffer), Piped, Invidious, Cobalt, or custom instances, with local per-site cookies for authenticated sources.
- **Player Stage & Toolkit:** Dual-stage `SurfaceView`/`TextureView`, pinch zoom (`1.0x–2.5x`), `Hold 2x` long-press boost, left/right brightness & volume swipes, back-swipe safe margins, playback speed (`0.5x`–`3x`), 6-band Equalizer presets, A-B loop markers, sleep timer presets, subtitle sync (`-/+ ms`), `Frame Shot`, gesture lock, and PiP.
- **Offline Downloads & Audio Conversion:** Save MP4 at chosen resolutions or convert to `MP3`, `Opus`, or `M4A` (`96–320 kbps`) with custom filenames, embedded video thumbnail cover art, concurrent queue limits (`1–3`), and MediaStore or SAF custom folder output.
- **Library, Playlists & Extension Repos:** Scan local device video folders with cached WebP thumbnails, manage custom playlists, subscribe to `yplay-repo-v1` JSON or `.m3u`/`.m3u8` feeds on Stream, and launch `YMiniPlayerBar` or screen-off background audio via `MediaSession`.
- **On-Device XiTrue & Privacy Controls:** Local-only XiTrue rank & usage stats, offline `.html` / SVG QR XT Cards, CameraX scanner, Incognito mode, pause watch history toggle, one-tap resets, and sanitized diagnostic Bug Codes (`YP-XXXX-XXXX`).

---

## Downloads (Open Beta)

Signed R8-minified packages for **`v1.3.0-BETA`** (`versionCode 9`) — click any link below to download directly from GitHub Releases:

| Variant | Direct Download | Size | SHA-256 |
| --- | --- | --- | --- |
| **ARM64 (Recommended)** | [yplay-v1.3.0-BETA-arm64-v8a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-arm64-v8a-release-signed.apk) | `66,669,114 B` (`~63.6 MB`) | `d1ff81b0c5be94dac6a57ec3e86525cc5f3ef6f3fd7193cb66cf9dfecdb87b7b` |
| **ARMv7 (32-bit)** | [yplay-v1.3.0-BETA-armeabi-v7a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-armeabi-v7a-release-signed.apk) | `60,013,132 B` (`~57.2 MB`) | `9a9780f17cbc3e3c0b7bcb2baf72f257cd19e97206792c8b66494802c3a526c2` |
| **x86_64** | [yplay-v1.3.0-BETA-x86_64-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-x86_64-release-signed.apk) | `69,671,455 B` (`~66.4 MB`) | `cd0b22e6661b2bb88ca8aa57b6389e4ff3f26fd0cfe571d1779504902d4284e9` |
| **x86** | [yplay-v1.3.0-BETA-x86-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-x86-release-signed.apk) | `65,260,036 B` (`~62.2 MB`) | `53e812f3f0a86130017e2fdcbd8df5ddd747e21af5a13cda2c2284500b727513` |
| **Universal (All ABIs)** | [yplay-v1.3.0-BETA-universal-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-universal-release-signed.apk) | `212,116,012 B` (`~202.3 MB`) | `f02cb9c3f5a8d0d10591478c3f97af40cbafb777bf0311cfa93b6cde7d474bfd` |
| **Web Companion (PWA Archive)** | [yplay-v1.3.0-BETA-web-pwa.zip](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.0-BETA/yplay-v1.3.0-BETA-web-pwa.zip) | `281,229 B` (`~274.6 KB`) | `bbe4c0eb1baca11f49fcb9ae70e4a53bb963c839d31f5d47ced9a423e68abeb` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android devices run on **ARM64 (`arm64-v8a`)**. Open the downloaded `.apk`, allow installs from your browser/file manager once, and turn on **Settings -> Join Open Beta** to verify & install future releases directly inside Y Play.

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
- **Quick Links:** [Latest APK Downloads (`v1.3.0-BETA`)](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA) &bull; [GitHub (`@yuan-desu-ultea`)](https://github.com/yuan-desu-ultea) &bull; [Instagram (`@yuanxieng`)](https://www.instagram.com/yuanxieng/) &bull; [Report Bug / Issues](https://github.com/yuan-desu-ultea/Y-Play/issues)

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
