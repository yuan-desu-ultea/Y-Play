# Changelog

All notable changes to **Y Play** are documented in this file.

## [1.2.0] - 2026-12-08 (`versionCode 3`)

### Security & Privacy Hardening
- **Zero Hardcoded Server Lists & Secret Protections:** Removed hardcoded external Piped/Invidious server URLs from client and server defaults in favor of user-configured endpoints and gitignored local configuration (`web/servers.local.json` / `YPLAY_PIPED_SERVERS` / `YPLAY_INVIDIOUS_SERVERS`). Added [SECURITY.md](SECURITY.md), [.env.example](.env.example), [web/servers.example.json](web/servers.example.json), and strict [.gitignore](.gitignore) rules for API keys, secret keys, keystores, and server lists.

### Added
- **Android 10+ Support (`minSdk = 29` – `targetSdk = 35`):** Full compatibility down to Android 10 (`Q`), including API-guarded `PictureInPictureParams` + `onUserLeaveHint()` fallback for Android 10/11 and per-ABI release splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, plus `universal`).
- **Standalone Web App (`web/`):** Added [web/yplay_server.mjs](web/yplay_server.mjs), [web/index.html](web/index.html), PWA [web/manifest.webmanifest](web/manifest.webmanifest), offline shell [web/sw.js](web/sw.js), [web/icon.svg](web/icon.svg), and [web/Start Y Play Web.bat](web/Start%20Y%20Play%20Web.bat) with full feature parity (`yt-dlp` + `Piped`/`Invidious` fallback, Range/HLS proxy, `/api/repo/fetch`, `/api/cache*`, `/api/download`).
- **Streaming Server Selector:** Added server routing options (`Native`, `Piped`, `Invidious`, `Companion`) with quick switching in the Stream view and endpoint presets in Settings.
- **Mihon / Tachiyomi-Style Extension Repos & Repo Playlists:** Added JSON manifest (`yplay-repo-v1`), GitHub video folder, Piped API feed, and `.m3u` / `.m3u8` repository management in Settings plus browsable Repo Playlists in the Stream tab via server-side `/api/repo/fetch`.
- **YouTube `LIVE` Stream Detection & Indicators:** Populated `isLive` across `NewPipe` (`StreamType.LIVE_STREAM`), `yt-dlp` (`is_live` / `live_status`), `Piped` (`livestream`), and `Invidious` (`liveNow`), rendering pulsing red `● LIVE` pills and live scrubber behavior.
- **Cache & Storage Management Service:** Added `/api/cache`, `/api/cache/clear`, and `/api/cache/config` backed by real `StreamCacheStore`, `MediaDiskCache`, `OkHttpDownloader`, and `DeviceMediaScanner` stats with configurable MB limits and TTL.
- **Loading Screens:** Added `#appBootLoader` cold-boot overlay and `#playerLoadingOverlay` while extracting/buffering network streams.
- **About, Services & Help Documentation:** Added version readout (`v1.2.0`), interactive Changelog sheet, Services diagnostics, Help & Docs viewer, and Developer credits (**YUAN XIENG** — Instagram `@yuanxieng`, Discord `@gojyuta` with tap-to-copy).

### Changed
- **Performance & Thermal Optimization:**
  - Replaced 407 KB runtime `tailwindcss.js` JIT (`MutationObserver`) with static precompiled `<style id="twStatic">`.
  - Deferred heavy `YoutubeDL` + `FFmpeg` unpacking out of cold startup (`warmUpAsync()` initializes lightweight `NewPipe` first).
  - Replaced unbounded `Executors.newCachedThreadPool()` in `LocalHttpServer` with bounded `ThreadPoolExecutor(2, 16, 45s, LinkedBlockingQueue(128))`.
  - Throttled `playerTick()` / `drawAudioOnlyStage()` (~20fps, stopped when hidden/idle) and deduplicated unchanged `YPlayPlaybackService` foreground/notification IPC.
- **System Navigation & Edge-to-Edge Insets:** Exported synchronous `getSafeAreaInsetsJson()` via `AndroidBridge` and applied `max(env(safe-area-inset-*), var(--safe-*))` across headers, scroll containers, bottom pill, HUD, sheets, and toast banners to eliminate status/navigation bar overlap; refined Back, Home PiP, and Recents bar colors.
- **Visual Polish (Dark & Light Modes):**
  - Added frosted backdrop blur, brushed metallic rim gradient, subtle accent edge glow, and layered depth shadow to `#bottomNavPill`.
  - Colored active bottom navigation, top tab, and toggled HUD icons with `--primary-accent`.
  - Tokenized Light Mode Player HUD (`.hud-pill`, `.hud-play-btn`), Player Top Strip, Drawer, Meta container, and `#scrubTimePill`.
  - Fixed `#playerLoadingOverlay` (`z-index: 44`) and `#streamErrorNotice` (`z-index: 45`) masking and `#playerTitle` long-URL wrapping.

### Removed
- **Video-Only Enforcement / No External Browser Mode:** Disabled WebView popups, blocked external browser escape from media links, sandboxed `#webEmbedFrame`, and removed open-in-browser fallback buttons and arbitrary HTML site browsing.
- **Recommendations UI:** Removed `#homeRecCarousel` and `Recommended Next` (`playerRecList`) from Home and Player screens.

## [1.1.0] - 2026-12-08

### Added
- **Download Manager & Audio Conversion:** Added MP3 / Opus / M4A transcoding with bitrate presets (`64–320 kbps`), multi-resolution HD MP4 muxing via FFmpeg, filename renaming/presets, SAF custom folder selection, and embedded video thumbnail cover art.
- **Continue Watching Streams:** Persisted playback progress and resume support for YouTube and network streams alongside local videos.

## [1.0.0] - 2026-12-07

### Added
- Initial Android WebView + `LocalHttpServer` + `NewPipeExtractor` + `youtubedl-android` video & audio streaming player with floating pill navigation, custom HLS proxy, 6-band Web Audio equalizer, gesture controls, and PiP support.
