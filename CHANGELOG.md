# Changelog

## [1.2.0] — 2026-12-08 (`versionCode 3`)

### Added
- **Android 10+ Support:** Lowered minimum SDK to API 29 (`Android 10`) with compatible PiP handling, system Back/Home/Recents support, and split release APKs by CPU ABI.
- **Standalone Web App (`web/`):** Added offline-capable PWA shell, local Node companion server (`yt-dlp`, `Piped`/`Invidious`, Range & HLS proxy), and browser downloads.
- **Streaming Server Selector & Extension Repos:** Switch extraction backends (`Native`, `Piped`, `Invidious`, `Companion`) and add JSON, GitHub, or `.m3u` playlist repos in Settings.
- **Live Stream Detection:** Shows a live indicator for active broadcasts across player HUD, stream info, and cards.
- **Loading Overlay & Cache Controls:** Added a player loading overlay while streams resolve/buffer and a cache manager with disk cap (`64–512 MB`), URL TTL (`10–60m`), and clear controls.
- **In-App Info:** Added version info, changelog, backend status, help guide, and developer credits (`YUAN XIENG`).

### Changed & Fixed
- **Video-Only Links:** Prevented non-video pages from opening an external browser or full webpage view inside the player.
- **Performance & Battery:** Removed runtime Tailwind JIT compilation, deferred heavy extractor unpacking until needed, bounded HTTP proxy threads, paused idle canvas loops, and reduced background notification updates.
- **Layout & Light Mode:** Fixed status/navigation bar inset overlap, improved light mode styling across the player HUD and metadata sheet, updated active accent icons, and added blur/depth styling to the bottom nav pill.
- **Security:** Removed hardcoded external server URLs and added `.gitignore` / template files so keys, keystores, and private server lists remain local.

### Removed
- Removed the Home and Player recommendations sections.

## [1.1.0] — 2026-12-08

- Added audio conversion (`MP3`, `Opus`, `M4A` with bitrates and embedded thumbnail cover art), muxed video quality downloads, custom filenames, and folder selection.
- Added Continue Watching resume support for YouTube and network streams.

## [1.0.0] — 2026-12-07

- Initial release with local library playback, `NewPipeExtractor` + `yt-dlp` streaming, HLS proxy, 6-band equalizer, gestures, and PiP.
