<p align="center">
  <img src="docs/aunix-logo.svg" alt="AUNIX logo" width="88" height="88" />
</p>

<h1 align="center">AUNIX &mdash; Android Media Player &amp; Downloader</h1>

<p align="center">
  <strong>Native Android 10&ndash;16 Video &amp; Audio Player, Downloader &amp; Private Watch Party</strong> built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code>, and FFmpeg.<br />
  OLED Dark / Light Hero / Mono OLED &bull; 5-Page Animated Onboarding &bull; TWINS Host-Sync &amp; Chat &bull; 10-Band Float EQ &bull; Custom DoH DNS &amp; AdBlock
</p>

<p align="center">
  <a href="CHANGELOG.md">
    <img src="https://img.shields.io/badge/Stable%20Release-v1.8.1--Stable-C61826?style=for-the-badge" alt="Stable Release v1.8.1-Stable" />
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
  <strong>Latest Release:</strong> <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.8.1-Stable"><code>v1.8.1-Stable</code></a> (Build <code>22</code>) &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-arm64-v8a-release-signed.apk"><strong>Download APK (Small · ARM64)</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-universal-release-signed.apk"><strong>Universal APK</strong></a> &nbsp;&bull;&nbsp;
  <a href="https://github.com/yuan-desu-ultea/Y-Play/releases/latest">Latest Release</a> &nbsp;&bull;&nbsp;
  <a href="https://yuan-desu-ultea.github.io/Y-Play/">Website</a> &nbsp;&bull;&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;&bull;&nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp;&bull;&nbsp;
  <a href="#features">Features</a> &nbsp;&bull;&nbsp;
  <a href="#developer--links">Developer</a>
</p>

> [!TIP]
> **Quick Install (`v1.8.1-Stable` · Build `22` · Full AUNIX Rebrand, 5-Page Onboarding, Radio-List Settings, Iconized Player HUD, `.zip` Backups & Auto-Synced Website):**
> - **Small — ARM64 Phones (`~63.4 MB`):** [**Direct Download (`aunix-v1.8.1-Stable-arm64-v8a-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-arm64-v8a-release-signed.apk)
> - **Universal — All Android Devices (`~202.1 MB`):** [**Direct Download (`aunix-v1.8.1-Stable-universal-release-signed.apk`)**](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-universal-release-signed.apk)
> - **In-App Updates & Package Switch:** Open **Settings -> Check for updates** or **Switch APK package** to pick **Small** vs **Universal** inside **AUNIX** (OTA endpoint: [`version.json`](https://yuan-desu-ultea.github.io/Y-Play/version.json)).

---

## All-Time Downloads & Peak Feature Growth

<!-- RELEASE_GRAPH_START -->
<p align="center">
  <img src="docs/release-evolution-dark.svg" alt="Y Play GitHub Releases all-time download counts and peak feature progression chart" width="960" />
</p>

| Release | Build & Date | Downloads (Live / Synced) | Peak Feature |
| --- | --- | --- | --- |
| [`v1.8.1-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.8.1-Stable) | Build `22` · Dec 29 | ![v1.8.1-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.8.1-Stable/total?style=flat-square&color=C61826&labelColor=09090C&label=Live) (`0` on fresh Build 22 assets) | Full AUNIX rebrand, 5-page animated onboarding, radio-list Settings, iconized Player HUD, .zip backups & automated website release sync |
| [`v1.7.5-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.5-Stable) | Build `20` · Dec 26 | ![v1.7.5-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.5-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`48` synced) | Activated live TWINS backend sync, top-bar refinements & YouTube search placement |
| [`v1.7.4-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.4-Stable) | Build `19` · Dec 26 | ![v1.7.4-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.4-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`6` synced) | Host-authoritative TWINS sync engine, G2 continuous glass cards & motion overhaul |
| [`v1.7.3-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.3-Stable) | Build `18` · Dec 24 | ![v1.7.3-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.3-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | Monochrome visibility overhaul, keyboard-safe chat composer & profile PFP actions |
| [`v1.7.2-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.2-Stable) | Build `17` · Dec 23 | ![v1.7.2-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.2-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`28` synced) | GPU-only Home carousel, unified exact-location Back stack, decluttered Settings pills, Player HUD chat & PiP exit scale fix |
| [`v1.7.1-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.1-Stable) | Build `16` · Dec 22 | ![v1.7.1-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.1-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`17` synced) | TWINS Online E2EE presence heartbeat, wrong-password detection, LAN roster-in-welcome & Add Friend by `YP-XXXX` code |
| [`v1.7.0-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.7.0-Stable) | Build `15` · Dec 22 | ![v1.7.0-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.7.0-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`11` synced) | TWINS E2EE watch rooms, on-device For You YT feed, Mono B&W theme, HEVC 4K seek, BG video data saver, CC/LRC & Stream multi-delete |
| [`v1.6.0-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.6.0-Stable) | Build `14` · Dec 19 | ![v1.6.0-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.6.0-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`28` synced) | Minor streaming bugs fixed: proxy deadlock, sniffer probes, IG/social extraction, CandidateFallback & DNS/cookie hardening |
| [`v1.5.0-Stable`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.5.0-Stable) | Build `13` · Dec 18 | ![v1.5.0-Stable downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.5.0-Stable/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | First Stable release: 8-rank XiTrue points/badges, 34x7 heatmap, Custom DoH + Ad/Popup blocker & Video->Audio->Mix downloads |
| [`v1.4.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.4.0-BETA) | Build `12` · Dec 17 | ![v1.4.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.4.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`17` synced) | Network Private DNS, 7-tier 3D Material Badges, un-mirrored Seeker spring HUD & orientation lock fixes |
| [`v1.3.5-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.5-BETA) | Build `11` · Dec 16 | ![v1.3.5-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.5-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`24` synced) | 32-bit float 10-band EQ, Small/Universal OTA, Display Size presets & API 29–33 optimization |
| [`v1.3.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.3.0-BETA) | Build `9` · Dec 15 | ![v1.3.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.3.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`48` synced) | Offline XiTrue XT Cards (QR / `.html`) & Live Audio FFT Stage |
| [`v1.2.0-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0-BETA) | Build `8` · Dec 12 | ![v1.2.0-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`15` synced) | Hybrid `SurfaceView`/`TextureView` stage & hidden 3D Hologram `(i)` Dev Card |
| [`v1.1.13-BETA`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.1.13-BETA) | Build `7` · Dec 11 | ![v1.1.13-BETA downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.1.13-BETA/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`16` synced) | Zero-pause quality switching & offline MP3 / Opus / M4A / MP4 Downloader |
| [`v1.2.12-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.12-beta) | Build `6` · Dec 10 | ![v1.2.12-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.12-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`13` synced) | Pure Jetpack Compose remake & SHA-256 self-updater |
| [`v1.2.11-beta`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.11-beta) | Build `4` · Dec 9 | ![v1.2.11-beta downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.11-beta/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`14` synced) | Native Media3 `<200ms` cache playback & Social Sniffer |
| [`v1.2.0`](https://github.com/yuan-desu-ultea/Y-Play/releases/tag/v1.2.0) | Build `3` · Dec 8 | ![v1.2.0 downloads](https://img.shields.io/github/downloads/yuan-desu-ultea/Y-Play/v1.2.0/total?style=flat-square&color=1F2937&labelColor=09090C&label=Live) (`12` synced) | Android 10+ foundation & standalone Web Companion |

> **All-Time GitHub Total:** **`329` downloads** across `17` releases (auto-synced `2026-12-29` via GitHub Actions + live shields).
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

### Fresh `v1.8.1-Stable` Captures (Android 14 R8 Release)

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.jpg" alt="AUNIX v1.8.1-Stable Home screen dark OLED" width="220" /><br />
      <sub><strong>Home (Dark OLED)</strong><br />XiTrue, YouTube, TWINS &amp; Library</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/onboarding.jpg" alt="AUNIX 5-page animated onboarding" width="220" /><br />
      <sub><strong>Onboarding (5 Pages)</strong><br />Full-accent animated slides</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/settings.jpg" alt="AUNIX v1.8.1-Stable Settings hub" width="220" /><br />
      <sub><strong>Settings Hub</strong><br /><code>.zip &amp; JSON</code> backup &amp; AdGuard DNS</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/player_portrait.jpg" alt="AUNIX v1.8.1-Stable Player HUD" width="220" /><br />
      <sub><strong>Player HUD (Portrait)</strong><br />Iconized actions &amp; clean dock</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/downloads.jpg" alt="AUNIX Downloads with StatFs storage card" width="220" /><br />
      <sub><strong>Downloads &amp; Storage</strong><br />Real 5-segment StatFs breakdown</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/twins.jpg" alt="AUNIX TWINS Watch Party Hub" width="220" /><br />
      <sub><strong>TWINS Watch Party</strong><br />Host, Jump-in, Friends &amp; Bell</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/xitrue.jpg" alt="AUNIX XiTrue Card with 3D Wood badge" width="220" /><br />
      <sub><strong>XiTrue Card (8 Ranks)</strong><br />3D badge, stats &amp; heatmap</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/audio_eq.jpg" alt="AUNIX 10-band float EQ with radio list" width="220" /><br />
      <sub><strong>10-Band Float EQ</strong><br />Auto headroom &amp; radio presets</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/profile.jpg" alt="AUNIX Profile with square hero avatar" width="220" /><br />
      <sub><strong>Profile &amp; Badges</strong><br />Square hero PFP &amp; tier progress</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/appearance.jpg" alt="AUNIX Appearance radio select lists" width="220" /><br />
      <sub><strong>Appearance Settings</strong><br />Clean radio lists &amp; 6 accents</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/home_light.jpg" alt="AUNIX Light Hero theme" width="220" /><br />
      <sub><strong>Light Hero Theme</strong><br />Dark hero into crisp white</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/home_mono.jpg" alt="AUNIX Mono OLED theme" width="220" /><br />
      <sub><strong>Mono OLED Theme</strong><br />True black &amp; sharp contrast</sub>
    </td>
  </tr>
</table>

---

## What's New in `v1.8.1-Stable` (`Build 22` — Full AUNIX Rebrand, Radio-List Settings, Iconized Player HUD & Auto Web Sync)

- **Full AUNIX Rebrand & Themes:** `AUNIX` identity across UI copy, bundled `Plus Jakarta Sans` / `Inter` / `JetBrains Mono` fonts, satin crimson `A × X` adaptive icon, OLED Dark / Light Hero / Mono OLED themes, Dev Card, and PNG share card renderer.
- **5-Page Onboarding, Profile & XiTrue:** Full-accent animated onboarding with white logo mark only; square-PFP Profile and matching Friend Profile; enlarged left-aligned XiTrue heatmap; simplified Tasks & top-aligned Ranks pager; improved TWINS bell and pull-to-refresh Notifications.
- **Radio Select Lists & `.zip` Backups:** Converted Settings pill groups (Appearance, Streaming, Network/DNS, Audio & EQ, Gestures, Downloads, Language, Updater) to `YSelectOptionList` radio rows, shortened EQ `"Auto"`, and added `.zip` + JSON Backup & Restore.
- **Player HUD Polish & Dimension Guard:** Removed stage `CC`/`EQ` clutter and `"Hold video for 2× speed"`, compacted source pill (`YouTube`), iconized single-line scrollable actions, and guarded `videoHeight >= 100` against placeholder `9p`.
- **Automated Website Sync:** Fixed CI web check (`web/aunix_server.mjs`) and added `.github/workflows/sync-website.yml` + `scripts/sync-website.mjs` so every published/edited GitHub release automatically updates `gh-pages` (`version.json`, `index.html`, `faq.html`, `sitemap.xml`, `assets/site.js`).

## What's New in `v1.7.2-Stable` (`Build 17` — Smooth Carousel, Exact Back, Clean Settings, HUD Chat & PiP Fix)

- **Zero-Recomposition Home Carousel (`HomeCarousel`):** Deferred drag offsets strictly into `graphicsLayer` / `Canvas` draw phase, added tuned spring fling physics (`damping = 0.86`, `stiffness = 380`), draw-phase pill-dot morph, one-shot card reveal, and paused `5s` auto-advance while scrolling Home vertically.
- **Unified Exact-Location Back Stack (`NavHistoryStack`, `YPlayViewModel`, `MainComposeRoot`):** Replaced 3 fragmented stacks with a single bounded `NavEntry` history stack + directional transitions (`navDirection`) so Back always returns to the exact tab, sub-screen, Settings page, and scroll offset.
- **Decluttered Settings & Live Status Pills (`SettingsScreens`, `YPlayComponents`, `HomeAndLibraryScreens`):** Stripped 12+ filler subtitle lines, added crisp inline status dots/pills + press-scale feedback, and kept hidden search keywords intact so Search finds every setting.
- **Player HUD TWINS Chat & PiP Exit Scale Fix (`PlayerScreen`, `TwinsUiSheet`, `YTokens`, `MainActivity`):** Moved `Chat` from beside `Audio` to the bottom hybrid controls row, hid extra hybrid controls while chat is open (full-height Portrait drawer & side-by-side `260dp` Fullscreen panel), and fixed PiP → normal/fullscreen shrinking via real full-display metrics (`maximumWindowMetrics` / `getRealMetrics`) + orientation restoration.
- **OTA BOM Hardening (`UpdatePolicy`):** Strips leading UTF-8 BOM (`\uFEFF`) before parsing `version.json`.

## What's New in `v1.7.1-Stable` (`Build 16` — TWINS Live Presence, Roster Fixes & Add Friend by Code)

- **Online E2EE Presence & Live Member Visibility (`TwinsSupabaseTransport`, `TwinsRoomController`):** Added `12s` presence heartbeats, immediate reply when a new peer joins, explicit `leave` frames, `45s` stale-member pruning, silent JWT `401` refresh + retry on send/poll, blank member ID guards, and local avatar path stripping so device file paths never leave the device.
- **Wrong-Password Detection:** Replaced silent AES-GCM frame drops with an explicit Lobby error message when room passwords don't match (`host` vs `guest` copy).
- **Wi-Fi LAN Roster Sync (`TwinsLanEngine`):** Embedded the full member list directly inside the `welcome` frame so joining guests immediately see everyone in the room, and synchronized socket writes (`writeLock` / `clientWriteLock`) to prevent interleaved encrypted frames.
- **Friends by `YP-XXXX` Code (`TwinsAuthStore`, `TwinsScreens`, `supabase/twins_friends_auth.sql`):** Added the **Add friend by code** card, privacy-safe `request_friend_by_code` RPC SQL, incoming vs outgoing pending request states (`Accept` vs `Pending` + slide-left Reject/Cancel), and persistent server `friend_code` restoration on sign-in.

## What's New in `v1.7.0-Stable` (`Build 15` — TWINS Watch Rooms, For You Feed & Mono B&W)

- **TWINS — by Y Play (`com.yplay.player.twins`):** Password-locked watch rooms with auto-generated 6-char room codes, `PBKDF2WithHmacSHA256` + `AES-256-GCM` encryption, LAN TCP host/client (`Max people` `2–12`), **10s backward countdown + room lock**, shared **`Up next` queue**, Player HUD **`Chat` pill & sliding drawer** (`animateItem()`, auto-scroll, PFPs, rich link previews, **slide-left-to-reject**), overlapping hearts mark, **`N live`** count, and on-device **`Sessions` history**.
- **Blind E2EE Supabase Relay & Auth:** Zero-plaintext Postgres schema (`twins_rooms`, `twins_frames`, `twins_profiles`, `twins_friends`) with strict RLS, SHA-256 `room_hash`, Email + Password + 6-digit OTP verification, and privacy rule hiding raw `userId` until friendship is accepted.
- **Personalized `For You` YouTube Feed & Mono B&W Theme:** On-device interest seeds, fixed Music/Gaming double-fetch, 10-min TTL cache, `PullToRefreshBox`, skeleton rows, compact view counts, and pure `#000000`/`#FFFFFF` **Mono B&W** theme mode.
- **Playback, Subtitles & UI Polish:** HEVC x265 10-bit 4K seeking fix, zero background video data (`C.TRACK_TYPE_VIDEO` disabled in Audio/BG), YouTube CC `fmt=json3`/`srv3` + `.lrc` lyrics separation, Stream dedup + multi-select delete, Library pull-to-refresh, Download file-drop animation, Help star-rating popup, `!!` cleanups, and `signingConfigs.release` support.

Full release history is in [CHANGELOG.md](CHANGELOG.md).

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

## Downloads (`v1.8.1-Stable` — Latest GitHub Release)

Signed R8-minified binary packages for **`v1.8.1-Stable`** (`versionCode 22`, Stable release). Click any link below to download directly from [GitHub Releases](https://github.com/yuan-desu-ultea/Y-Play/releases/latest), or update inside AUNIX and pick **Small** or **Universal** in the prompt:

| Variant | Direct Download | Size | SHA-256 |
| --- | --- | --- | --- |
| **Small — ARM64 (Recommended)** | [aunix-v1.8.1-Stable-arm64-v8a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-arm64-v8a-release-signed.apk) | `66,499,209 B` (`63.4 MB`) | `a3aece269d798870cc4a510331efc8b0bbe04bdccee7fc45b08640464b046da0` |
| **Small — ARMv7 (32-bit)** | [aunix-v1.8.1-Stable-armeabi-v7a-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-armeabi-v7a-release-signed.apk) | `59,843,227 B` (`57.1 MB`) | `b007d548911798cf233793d0f2c1f847651c822edab3bbd53655fbba1ad3f4ed` |
| **Small — x86_64** | [aunix-v1.8.1-Stable-x86_64-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-x86_64-release-signed.apk) | `69,497,454 B` (`66.3 MB`) | `1aba119d65c0a649ce40394e3b78b9444842378068f16b554849a86cedc316` |
| **Small — x86** | [aunix-v1.8.1-Stable-x86-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-x86-release-signed.apk) | `65,090,131 B` (`62.1 MB`) | `953949c73021d2fadee1792bdaf928c1dc602bd1962aa7a8c9148d78b1005bdb` |
| **Universal (All ABIs)** | [aunix-v1.8.1-Stable-universal-release-signed.apk](https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.8.1-Stable/aunix-v1.8.1-Stable-universal-release-signed.apk) | `211,946,107 B` (`202.1 MB`) | `4c948846626b41f9637ec4b3849a21dd73ceee61be9e3f1fbe4d24fbac746317` |

**Test Signer Certificate SHA-256:** `b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b`

> [!TIP]
> Most modern Android devices run **ARM64 (`arm64-v8a`)**. Open the downloaded `.apk`, allow installs from your browser/file manager once, and use **Settings -> Check for updates** to choose between Small or Universal builds directly inside AUNIX (`v1.8.1-Stable` updates in-place over `v1.7.5-Stable` and earlier releases).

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

Signed Stable release APKs are written under `app/build/outputs/apk/release/signed/` (and unsigned release APKs under `app/build/outputs/apk/release/`; see [docs/RELEASING.md](docs/RELEASING.md) for signing and GitHub Release upload steps). Legacy standalone Node/browser companion files remain archived under `web/`.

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

## FAQ

<details>
<summary><strong>What is Y Play?</strong></summary>
<p>Y Play is a free, native Android 10–16 (API 29–36) video &amp; audio player, offline muxed downloader (MP4/MP3/Opus/M4A), YouTube &amp; social link streamer, and encrypted watch-party app built with Kotlin, Jetpack Compose, Media3, <code>NewPipeExtractor</code>, <code>yt-dlp</code>, and FFmpeg.</p>
</details>

<details>
<summary><strong>How does TWINS watch party work privately?</strong></summary>
<p>TWINS creates password-locked watch rooms over either local Wi-Fi LAN or an end-to-end encrypted blind relay (<code>PBKDF2WithHmacSHA256</code> + <code>AES-256-GCM</code>). Room passwords never leave your device, chat auto-burns on close, and raw user IDs stay hidden until a friend request is accepted.</p>
</details>

<details>
<summary><strong>Which APK should I download?</strong></summary>
<p>Most modern Android phones use <strong>Small — ARM64 (<code>arm64-v8a</code>, ~63.4 MB)</strong>. Use <strong>Universal (~202.1 MB)</strong> if you're unsure of your device ABI. Updates work directly inside AUNIX via <strong>Settings &rarr; Check for updates</strong>.</p>
</details>

<details>
<summary><strong>Does Y Play require a Google account or cloud tracking?</strong></summary>
<p>No. Watch history, the personalized <strong>For You</strong> YouTube feed, playlists, EQ presets, and 8-rank XiTrue stats stay strictly on-device (<code>allowBackup="false"</code>). An email + 6-digit OTP account is only needed if you opt into online TWINS E2EE rooms and friend lists.</p>
</details>

---

## Developer & Links

**Yuan Xieng** — AI-Skilled Android & Systems Developer

- **Focus:** AI-assisted mobile engineering, Kotlin / Jetpack Compose architecture, zero-recomposition GPU draw-phase animations (`360dp` `FixedScale`, cached dot lattices, spring physics), and Media3 playback pipelines.
- **Media & Offline Systems:** Hardware `SurfaceView`/`TextureView` rendering, 20Hz live FFT audio stage (`Visualizer`), 32-bit float 10-band EQ, Custom DoH `YPlayLocalDnsProxy` + backend popup/ad blocker, sequential Video -> Audio -> Mix FFmpeg downloads, TWINS E2EE watch rooms, and local SQLite `XiTrue` (`8` ranks) + auto Bug Code vaults.
- **Quality & Release Workflow:** Automated JVM + Compose emulator testing (`144` passing tests across `33` suites), `Choreographer` frame-cadence checks, headless R8 release smoke verification, automated GitHub Pages release sync, strict secret hygiene, and signed multi-ABI APK splits.
- **Quick Links:** [Website & Direct Downloads](https://yuan-desu-ultea.github.io/Y-Play/) &bull; [GitHub Releases & APKs](https://github.com/yuan-desu-ultea/Y-Play/releases) &bull; [`CHANGELOG.md` (`v1.8.1-Stable`)](CHANGELOG.md) &bull; [GitHub Profile (`@yuan-desu-ultea`)](https://github.com/yuan-desu-ultea) &bull; [Instagram (`@yuanxieng`)](https://www.instagram.com/yuanxieng/) &bull; [Report Bug / Issues](https://github.com/yuan-desu-ultea/Y-Play/issues)

<sub><strong>Searchable Topics:</strong> <code>android</code> &bull; <code>kotlin</code> &bull; <code>jetpack-compose</code> &bull; <code>media3</code> &bull; <code>exoplayer</code> &bull; <code>video-player</code> &bull; <code>audio-player</code> &bull; <code>watch-party</code> &bull; <code>e2ee</code> &bull; <code>youtube-client</code> &bull; <code>youtube-downloader</code> &bull; <code>yt-dlp</code> &bull; <code>newpipe-extractor</code> &bull; <code>ffmpeg</code> &bull; <code>adblocker</code> &bull; <code>private-dns</code> &bull; <code>equalizer</code> &bull; <code>picture-in-picture</code> &bull; <code>hls-player</code> &bull; <code>streaming-app</code></sub>

---

## Upstream Stack

- **UI & Graphics:** Jetpack Compose (`2026.05.00` BOM), `androidx.graphics:graphics-shapes` (`1.1.0`), `androidx.profileinstaller` (`1.4.1`)
- **Media & Networking:** AndroidX Media3 (`1.5.1`), `NewPipeExtractor` (`v0.27.1`), `youtubedl-android` (`0.18.1`) + FFmpeg, and OkHttp (`4.12.0`)
