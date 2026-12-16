# Changelog

## [1.3.5-BETA] — 2026-12-16 (`versionCode 10` — In-App Small / Universal Package Selector, 10-Band Float EQ, Navigation & Visual Refinements)

### Added
- **In-App Small vs Universal Package Selector (`AppUpdateManager` / `UpdatePolicy` / `UpdateSheetHost`):** Both `version.json` (`abiUrls`) and GitHub Releases API fallback now expose selectable **Small (Device ABI)** (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) and **Universal (All ABIs)** packages with live MB sizes and verified SHA-256 checksums directly inside the update sheet. Added a `Default update package` preference (`Ask`, `Small`, `Universal`) and `Switch APK package` action in **Settings -> Open Beta & Updates** (`allowSameVersionPackageSwitch`), with per-ABI `.apk.part` download paths so switching packages never corrupts resumed bytes.
- **32-Bit Float 10-Band Preamp Equalizer (`YPlayParametricEqProcessor` / `EqualizerPanel`):** Replaced Android framework `Equalizer`/`BassBoost` with a persistent Media3 `BaseAudioProcessor` pipeline running 10 RBJ peaking biquads (`31 Hz–16 kHz`, `±12 dB`, `25ms` ramp smoothing), manual preamp (`-12..+12 dB`), `Auto headroom` limiter + TPDF dither, underrun bypass guard, 8 presets (`Flat`, `Bass`, `Vocal`, `Treble`, `Rock`, `Pop`, `Classical`, `Podcast`) + Custom slot, and a live response-curve UI.
- **XiTrue XT Card Upgrades & Instagram Story PNG Share (`XiTrueCardScreen` / `XiTrueSharePictureRenderer`):** Added thin sans-serif user name, numeric `"Tier #N · XT"` badge, active source + hour window summary (`mostActiveLine`), privacy-aware square `Top played` thumbnail (hidden in Incognito), left-grouped `WATCH / STREAK / PLAYS`, bold `"Card skins"` heading with lock icons + inline unlock hint tooltip, animated `Session mix` donut infographic, and `1080×1920` Story / `1080×1350` Feed offline PNG export with QR link verification.
- **Dedicated Navigation Stacks & Device Adaptation (`OrientationController` / `DeviceTier`):** Wired Navigation Compose per-tab back stacks (`saveState`/`restoreState`) with miniplayer close orientation invariance, `singleTask` launch isolation for external links, `DeviceTier` extraction probe throttling on low-RAM phones, and a streamlined `LiveAudioStage` (`"Lyrics & captions"` and live session mic moved into `More`).

### Fixed
- **Updater & Intent Bugs:** Prevented flat `"abiUrls"` entries in `version.json` from inheriting universal `sha256`/`sizeBytes`; scoped `.apk.part` downloads by ABI tag; handled `EXTRA_OPEN_UPDATE_SHEET` / `EXTRA_TRIGGER_UPDATE_INSTALL` in `MainActivity.handleIncomingIntent()`; expanded `UpdateSheetHost` (`skipPartiallyExpanded = true`) so action buttons stay visible above the fold on smaller screens; and allowed `dismissForLater()` to recover cleanly from `NeedsUnknownAppsPermission`.
- **Home & Audio Polish:** Centered compact morph-animated carousel dots (`YPillDotIndicator`), enforced uniform `192.dp` carousel card dimensions across all 3 cards, removed the boxed icon next to `Y PLAY` in root chrome, and removed the floating 36-bar FFT strip and bottom cue box from default `LiveAudioStage` for cleaner visual hierarchy.

## [1.3.0-BETA] — 2026-12-15 (`versionCode 9` — XiTrue XT Card Vault, Live Audio FFT Stage, YouTube Feed, `FixedScale` & Sniffer Hardening)

### Added
- **XiTrue System (`XiTrueEngine` / `yplay.db` v3, offline-only):** Replaced legacy `XithruAnalytics` (`xithru_stats` migrated into anonymous `xitrue_counters`) storing duration, audio/video split, background seconds, taps, plays, pauses, completions, and coarse normalized categories only (never titles, links, or watch history, with `android:allowBackup="false"` and `@xml/data_extraction_rules`). Added 5 rank tiers (`Rookie -> Pulse -> Surge -> Apex -> Legend`) unlocking visual card/HUD skins without gating core playback.
- **Offline Shareable `.html` XT Cards, QR Scanner & Burn Vault (`PayloadCodec` / `XiTrueQrCodec` / `XiTrueCardViewerScreen`):** Generates single-file offline `.html` XT Cards with inline CSS cover and inline SVG QR (`PlainPlaceholderCodec` with `version` field), silent expiry options (`One-time view`, `24 hr`, `1 hr`), CameraX + gallery/file QR scanner (`XiTrueQrScannerScreen`), `FLAG_SECURE` locked offline `WebView` (`textContent` data hydration, network/file access blocked), per-device burned card ledger, monotonic clock guard, `"Save to collection"` toggle, and 24h WorkManager `xt_temp/` cleanup (`XiTrueTempCleanupWorker`), plus gyroscope parallax (`TYPE_ROTATION_VECTOR`) with reduced-motion fallback.
- **Home 3-Card Swipe Carousel (`HomeCarousel`) & Proportional `FixedScale`:** Root density scaler referenced to a `360dp` canvas (`0.9x–1.3x`, shorter side in landscape, clamped font scale `0.9–1.15`, `480dp` tablet centering) paired with a 3-card swipeable Home carousel (XiTrue teaser, What Y Play Does, Profile card), lifecycle/visibility-aware `3.5s` auto-advance (`4s` touch pause, off-screen/TalkBack/reduced-motion pause with Prev/Next controls), and tappable `YPillDotIndicator`.
- **Live Audio Mode (`LiveAudioStage` & `AudioVisualizerBridge`) & Hairline `2.dp` EQ Sliders:** Dedicated stage below Player chrome featuring `36` `2.dp` FFT stems (`Visualizer` session capture with calm/procedural fallback), bass-reactive cover art glow + optional beat haptics, `2.dp` hairline waveform scrubber, clickable synced lyrics/captions, track crossfade ramp (`0–6s`), `1.4f` thin `EqualizerIcon` bars, and shared `YHairlineSlider` across EQ bands and Settings.
- **Region-Aware `YouTubeFeedScreen`, Spotify Import & Cross-Device `MediaSniffer`:** Added `Trending`, `Music`, `Gaming`, and `Live` region kiosk feeds (`YouTubeFeedRepository`), public Spotify playlist/album/track embed resolution matched to YouTube streams (`SpotifyPlaylistImporter`), nested `yplay-repo-v1` playlist parsing, offscreen laid-out `1080x1920` Chromium `WebViewNetworkSniffer` fallback with cookie sync and nested iframe/resource hooks, and `MediaSniffer` `GENERIC_JSON_URL` extraction.

### Changed & Fixed
- **Redesigned Flat UI Hierarchy (`YTokens` & `YPlayComponents`):** Standardized spacing (`4/8/12/16/24dp`), nesting radii (`28/16/12dp`), sentence-case labels, `YFlatListRow` hairline lists across Home/Up Next/YT Feed, redesigned Stream (`"Paste a link"`, clipboard banner `"Play copied link?"`, flat chips `YT Feed`, `Playlists`, `Downloads`, `Local`, top-right server dropdown), and moved Extension Repos to `Settings > Sources`.
- **Media3 Stability & Lint Hardening:** Fixed `BassBoost` zero-strength clamping when disabled/`0%`, added embedded `onCues` emission and queue `aspectMode` preservation across track transitions, translated `MediaExtractor` sample flags to `MediaCodec.BufferInfo` flags in `MediaDownloadEngine`, enforced `UpdatePolicy` flat/nested `"abiUrls"` parsing, added `displayCutoutPadding()` and bottom-safe toast positioning (`MainComposeRoot`), and updated `web/` app/maskable icons.

## [1.2.0-BETA] — 2026-12-12 (`versionCode 8` — Frosted Glass UI, Hybrid Stage, Xithru Recap & Auto Diagnostics)

### Added
- **Hidden-by-Default 3D Hologram Developer Card Overlay (`HoloDevCardOverlayHost`):** Stays collapsed (`0%` continuous CPU frames) until any `(i)` icon in the top bar or Developer Hub is pressed, then dims the viewport to dark black (`#000000` at 94% alpha), plays a radial Dot-Matrix wave intro into the double-sided card (`Flip` to view `What's New`, developer avatar, GitHub `@yuan-desu-ultea`, and IG DM), and reverses back out on close.
- **On-Device Xithru Recap (`XithruAnalytics` / `yplay.db` v2):** Aggregates local watch/audio-only playtime, top platform source, daily activity streaks, and listening persona offline on SQLite (`xithru_stats`), surfaced through `XithruHomePill`, a 3-slide `XithruRecapSheetHost`, and native PNG share card export (`FileProvider`).
- **Auto Crash Vault, Feature Failure Hooks & Searchable Help (`DiagnosticsManager` / `HelpQueryKnowledgeBase`):** Installs an `UncaughtExceptionHandler` (`last_crash.json`) and logs sanitized extractor, playback, and download failures to `yplay_diag` under a persistent random `YP-XXXX-XXXX` Bug Code (`https` query params, `Cookie`, and `Bearer` headers stripped). Added live query search (`HelpAndSupportDocsScreen`) plus pre-filled bug/query templates for Instagram Direct (`ig.me/m/yuanxieng`), GitHub Issues, `mailto:`, and `.json` export.
- **Hybrid `SurfaceView` / `TextureView` Stage & Player Gestures:** Uses zero-copy hardware `SurfaceView` for standard `Fit`/`Fill` scanout and switches dynamically to `TextureView` for pinch-to-zoom (`1.0x–2.5x`), pan, and `Stretch` framing, paired with `PixelCopy` `Frame Shot`, `Hold 2x` speed boost, `Repeat` (`Off / All / One`), countdown Sleep timer presets (`15m`, `30m`, `60m`, `End of video`), locked-control tap hints, and `YHaptics` tactile feedback.
- **Ahead-of-Time Baseline Profile & Worker Budgeting:** Added `baseline-prof.txt` with `androidx.profileinstaller` (`1.4.1`), capped background executors via `Dispatchers.IO.limitedParallelism(2)`, and lowered `PreResolveQueue` threads to `Thread.MIN_PRIORITY`.

### Changed & Fixed
- **Frosted Glass + Static Dot-Matrix Theme & Functional Icons:** Restyled Crimson Dark and Ice Frost Light screens (`AuroraBackground`, `YMatteCard`, `YHeroCard`) using `Modifier.drawWithCache` dot lattices (`0%` idle redraw frames) while keeping the Cinema `Player` HUD intact; added procedural 1.8dp Canvas icons (`InfoCircleIcon`, `RecapSparkIcon`, `HelpShieldIcon`, `CopyClipIcon`, `BugCodeIcon`) to chrome and Developer Hub actions and removed duplicate GitHub/control bars.
- **Scrubber, `MediaSession` & Settings Parity:** Fixed `SettingsStore` coercion so `hudHideDelayMs <= 0L` persists cleanly (`Never`), switched timebar dragging to release-commit seeking, added async WebP artwork + `Next`/`Prev` actions and `notifLockScreen` visibility control to `YPlayPlaybackService`, prioritized manual captions over auto-generated tracks in `StreamPicker.pickBestSubtitle`, and wired `prefer60fps`, `preferredCodec`, `captionsLanguage`, `simultaneousDownloads`, and independent edge-swipe toggles.
- **Cleanup:** Pruned unused legacy keys (`appLanguage`, `biometricLock`, `notifExtractorRules`) and removed Discord references from dialogs and manifest queries.

## [1.1.13-BETA] — 2026-12-11 (`versionCode 7` — Android 10–16 Target, Zero-Pause Switching, Brand Refresh & Thermal Optimization)

### Added
- **Android 10 through Android 16 Compatibility (`minSdk 29`, `targetSdk 36`):** Enabled `enableEdgeToEdge()`, API 30–36 `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, API 33–36 `TaskDescription.Builder`, predictive back navigation opt-in (`android:enableOnBackInvokedCallback="true"`), and responsive PiP params across Android 10–16.
- **Full Downloads Manager & Configurator Sheet:** Added `DownloadsScreen` (`All` / `Active` / `Saved` filters, WebP thumbnails, Cancel / Play / Share / Retry / Remove actions), JSON disk queue persistence (`DownloadRepository`), and `DownloadConfigSheetHost` (custom filename, `MP4` resolution or `MP3` / `Opus` / `M4A` `96–320 kbps`, cover art embedding toggle, and custom SAF folder output).
- **Updated Brand Iconography & Zero-Emoji Vector Chrome:** Replaced adaptive launcher icons, `YPlayBrandMark`, and docs logo (`docs/yplay-logo.svg` / `png`) with the matte obsidian squircle and crisp white-and-red mark; added `UiChromeIcons` (`1.8dp` Canvas stroke icons and spring-driven `ChevronIcon` / `AspectFitIcon` morphs) and removed all Unicode/emoji UI glyphs.
- **Interactive Server Picker & Built-In User Guide:** Added `ServerBackendPickerSheet` (`Native`, `Piped`, `Invidious`, `Cobalt`, `Custom`) with per-backend explanations, expanded region country presets (`effectiveCountryCode`), and added a 4-section **How to Use Y Play** guide (`SettingsSubPage.DOCS`).

### Changed & Fixed
- **Zero-Pause Quality Switching & `TextureView` Surface Stability:** Replaced destructive quality switches with `switchCandidatesSeamlessly` (current resolution keeps playing until the new quality loads), kept standby `SurfaceTexture` attached via `View.INVISIBLE` instead of `View.GONE` to prevent Codec2 surface recreation stalls, tuned `DefaultLoadControl` (`20s–65s` buffer, `150ms` start, `30s` back-buffer), and reused parked surface-bound players when pre-warming.
- **Player HUD Responsiveness, Light Contrast & Loading Stage:** Fixed `.pointerInput` gesture cancellation from position recomposition keys, expanded Player toolstrip buttons into full-tile targets on a single balanced horizontal row (`1.0x`, `EQ`, `Subs`, `A-B Loop`, `Sleep`, `Fit`), placed the primary action pills (`+ Playlist`, `Download`, `Autoplay`, `Frame Shot`, `Share`, `Close`) in a single-line horizontal strip, added a custom Canvas `HeadphonesIcon` to the top `Audio` pill, removed redundant `"Local"` corner overlays from thumbnails, fixed `QualityBadgeIcon` contrast on light surfaces, upgraded `Up Next` with WebP thumbnails, and added a player stage loading/error overlay without black screens.
- **CPU / Thermal Load Reduction & Clean Navigation Chrome:** Replaced the continuous GPU aurora animation with `Modifier.drawWithCache`, coalesced `MainActivity.updatePipParams` and `YPlayPlaybackService` Binder IPC calls, throttled subtitle/progress polling (`250ms`/`400ms`), moved `Downloads` / `Themes` / `Docs` out of top corners into clean menus, removed Settings header search duplication, moved Saved Streams & Device Videos to `Library` so `Home` keeps Continue Watching clean, and added a bottom fade scrim + higher-opacity frosted obsidian `NavPillBar` to stop scrollable text bleed-through.

## [1.2.12-beta] — 2026-12-10 (`versionCode 6` — Native Jetpack Compose Remake & In-App Self-Updater)

### Added
- **Pure Native Android Jetpack Compose UI:** Replaced the WebView HTML interface and local HTTP proxy completely with native Compose screens (`Stream`, `Home`, `Library`, `Playlists`, `Search`, `Settings`, and 14 dedicated `Set-*` sub-pages) rendered over an AMOLED matte `#000000` / light `#F3F4F7` crimson-aurora theme with configurable accent presets.
- **Physics-Driven Spring Icon Morph System:** Implemented `YSpring` (`Snappy`, `Smooth`, `Bouncy`, `dt <= 33ms`, automatic snap when animation scale is `0`) and 17 procedural Canvas morph icons (`PlayPauseIcon`, `VolumeIcon`, `BrightnessIcon`, `Skip10Icon`, `CaptionsIcon`, `QualityBadgeIcon`, `FullscreenIcon`, `PipIcon`, `GestureLockIcon`, `SpeedIcon`, `AbLoopIcon`, `SleepTimerIcon`, `LinkStatusIcon`, `DownloadIcon`, `EqualizerIcon`, `SearchCloseIcon`, and `NavPillBar`).
- **End-to-End In-App Beta Self-Updater:** Added `UpdatePolicy`, `UpdateCheckWorker` (6h `WorkManager` + 1h launch check), OkHttp `Range`-resumable APK downloader, metered network confirmation, strict SHA-256 + signing certificate + `versionCode` checks, and `PackageInstaller` self-update flow (`MY_PACKAGE_REPLACED` cleanup and notification).
- **Native SQLite Persistence & Safe Gesture Preview:** Added `YPlayDatabaseHelper` (`media_items`, `watch_progress`, `recent_streams`, `playlists`, `playlist_entries`, `search_history`, `extension_repos`), `SettingsStore`, private per-site `CookieStore`, `DownloadRepository` (`MP4`/`MP3`/`Opus`/`M4A` with cover embedding), caption sync offset (`-/+ ms`), A-B loop repeat, sleep timer, and an interactive safe-margin gesture zone preview.

### Changed & Removed
- **Zero Loopback Proxy & Startup Off Main Thread:** Removed `LocalHttpServer`, `MediaDiskCache`, `HlsManifestRewriter`, `HttpRangeParser`, `AndroidBridge`, and `assets/index.html` from the Android runtime; unified HTTP/2 pooled networking via `SharedHttpClient`, added standby warm `ExoPlayer` swapping (`< 300ms` warm first-frame start), binary-searched subtitle cue sync across seeks/speed changes, structured link failure classification (`No video found`, `Site blocked`, `Needs sign-in`, `Network`), and preserved `RoomDatabase` / `WorkManager` constructors (`WorkDatabase_Impl`) under R8 full mode.

## [1.2.11-beta] — 2026-12-09 (`versionCode 4` — Beta Open Test: Server Refresh & UI Upgrade)

### Added
- **Native Media3 Playback Engine & Disk Cache:** Replaced dual-hop WebView proxy playback on Android with hardware-accelerated Media3 rendering (`200 MB` persistent LRU disk cache, 250ms initial playback buffer, automatic fallback across ranked media sources, and 6-band hardware equalizer + bass boost), reducing pre-resolved/cached time-to-first-frame below `200ms`.
- **Expanded Social & Page Extractors:** Added tiered routing across `X`, `TikTok`, `Pinterest`, `Reddit`, `Instagram`, HTML/OpenGraph media sniffing, headless network stream detection, `NewPipe`, and `yt-dlp`.
- **Lazy YouTube Playlist Import & Queue Pre-Resolution:** Import playlists in `25`-item pages (`Load more`) and warm the next two queued URLs in the background for instant track switching.
- **Server Refresh Action:** Added explicit cache bypass (`Refresh`) on both Android and Web companion servers when an upstream stream URL expires.
- **HSV Accent Color Wheel & HUD Safe Margin:** Added a full hue/saturation/brightness color picker in Settings plus configurable HUD & gesture safe margin presets (`Off`, `12px`, `20px`, `32px`) that inset player overlays/gesture bars and protect outer screen edges from accidental swipe collisions.
- **In-App Open Beta Updater & Developer Social Links:** Added an Open Beta opt-in switch (`Join Open Beta`) and GitHub Releases update checker in Settings, along with clickable Instagram (`@yuanxieng`) and Discord (`@gojyuta`) links that launch the respective apps directly without WebView stream hijacking.

### Changed & Fixed
- **AMOLED UI, Settings Safe Area & Light Mode Polish:** Switched default dark canvas to pure black (`#000000`) and light canvas to `#F3F4F7` with `#C61826` Carmine accent, added `"Y"` accent brand styling with `BETA` badge, removed the redundant `+ Open` header shortcut, moved the Quick Stream card exclusively to the Stream page (`Home` shows `Continue` & `Library`), eliminated background page overlap while the native player is open, fixed `#settingsStickyBar` top status-bar safe-area padding overlap, disabled accidental long-press text selection across non-input app UI, added a bottom-safe toast strip above the navigation bar, and unified `34×34` rounded icon tiles across all Settings cards (collapsed by default).
- **Bridge Null-Safety & Local Loopback Handling:** Fixed JSON null parsing across Android playback, downloads, and playlist endpoints so null optional tracks cannot trigger malformed requests, and preserved `http://` scheme for localhost/LAN streams.
- **Web Companion Parity (`web/`):** Upgraded the Node companion server (`1.2.11-beta`) and offline service worker shell (`yplay-web-shell-v1.2.11`) with X/Reddit/HTML media sniffing, lazy playlists, cache-refresh bypass, and pre-resolve support.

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
