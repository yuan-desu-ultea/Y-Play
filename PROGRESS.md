# AUNIX UI Rebuild — `PROGRESS.md`

**Source of Truth:** `AUNIX_UI_SPEC.md` → `mockups/source/*.html` + `mockups/*.png` → existing app logic & backend.
**App Package / Signing:** `com.yplay.player` (preserved; never modified).

---

## 1. Implementation Plan

### Phase 0 — Design System, Icons, Shared Scaffold & Priority Bugs
- [x] **Icons & Fonts:** Bundled `Inter`, `Plus Jakarta Sans`, `JetBrains Mono` in `res/font/`; converted 97 SVGs (`icons/*.svg`, `icons/settings/*.svg`) to Android Vector Drawables (`res/drawable/yp_*.xml`); ported `YMorphIcon.kt`.
- [x] **Design Tokens:** Updated `YPlayTheme.kt` (`#000000` Home / `#0C0B0D` elsewhere, `#19171B` surface, `#F5F3F5`/`#B8B2BB` text, `#C61826` primary, `#22C55E`/`#3B82F6`/`#D39660`; light `#F5F5F7`/`#FFFFFF`/`#111113`/`#55525A`), typography (`28/17/15/12sp`), `24.dp` card radius, single soft primary glow (`AuroraBackground.kt`).
- [x] **Fix 1 (No Top Bar) & Fix 2 (No Broken Controls):** Removed `YTopChromeBar` and solid top bars across all screens; added transparent `YScreenHeader`; removed header download button everywhere except `Stream`; fixed empty crimson pill in `TwinsStepHeader`.
- [x] **Nav Pill:** Label on active tab only, outline→filled spring morph (`yp_home`/`yp_stream`/`yp_settings`), visible strictly on `Home`, `Stream`, `Settings` (root), `Downloads`, `Library`.
- [x] **Priority Bugs (§4):**
  - [x] Zero uncaught crashes in emulator crash logcat (`adb logcat -b crash`).
  - [x] `"Lobby"` letter-by-letter wrapping fixed in `TwinsUiSheet.kt` (one-line `"Room chat · N"`, `Queue · N`, `More` menu holding room code / Open Lobby / Resync, `Close`).
  - [x] Player controls overlap & edge clipping fixed in `PlayerScreen.kt` (landscape `48dp` L/R + `24dp` T + `32dp` B safe margins, `SpaceEvenly` center transport, Portrait gestures restricted to 2x hold only).
  - [x] `"4 log"` / `"6 log"` plurals fixed in `SettingsScreens.kt` (`1 log` / `N logs` / `N issues to report`).

### Phase 1 — Screen-by-Screen Rebuild
| # | Screen | Mockup | Status |
|---|---|---|---|
| 1 | Onboarding (5 pages immersive) | §7 Onboarding | Done & verified (`01_onboarding_slide1.png`, `01_onboarding_slide2.png`) |
| 2 | Home | `HomeV3` (412dp) | Done & verified (`02_home_v3_fixed.png`) |
| 3 | Stream | `Stream` (390dp) | Done & verified (`03_stream.png`) |
| 4 | Settings (root + §6 groups) | `Settings` (390dp) | Done & verified (`04_settings.png`) |
| 5 | Settings Sub-pages | `Gestures` (390dp) | Done & verified (`05_gestures.png`) |
| 6 | Downloads | `Downloads` (390dp) | Done & verified (`06_downloads.png`) |
| 7 | Library (+ Playlists + Songs) | `Library` (390dp) | Done & verified (`07_library.png`) |
| 8 | Profile | `Profile` (390dp) | Done & verified (square PFP card, YouTube row removed: `qa_rebuild_v2/01_profile.png`) |
| 9 | XiTrue Card (data fix + tests + UI + Share PNG) | §7 XiTrue card | Done & verified (unit tests + `AUNIX` Share Card PNG updated) |
| 10 | YouTube | `YouTube` (390dp) | Done & verified (`Sign in` / `Signed in` header pill + search button: `qa_rebuild_v2/04_youtube.png`) |
| 11-16 | TWINS Hub, Create, Join, AddFriend, Notifications, Sign-In | `Twins`, `CreateRoom`, `JoinRoom`, `AddFriend`, `Notifications`, §7 Sign-In | Done & verified (bell icon improved: `qa_rebuild_v2/02_twins.png`; `AES-256` badge removed in `TwinsCreateRoomView`) |
| 17-18 | Player Portrait & Landscape + Chat | `Player`, `PlayerChat`, `PlayerLand`, `PlayerLandChat` | Done |
| 19 | Remaining non-mockup screens + Dev Card | §9 | Preserved & themed (`HoloDevCardOverlayHost` updated to `AUNIX` + `#0C0B0D`/`#19171B`/`#C61826`) |

---

## 2. XiTrue Data Audit
- **Root Cause Found:**
  1. `XiTrueEngine.computeSummary()` previously marked a day as active in `streakDays` when `playsCount > 0` even if `watchSeconds < 60L`, whereas `buildHeatmapGrid()` only lit up cells when `watchSeconds / 60L >= 1L` — causing `streak = 3` while the heatmap showed only `1` active square.
  2. `totalWatchSeconds` previously took `maxOf(bucketWatch, lifetimeAudibleSeconds)`, which could exceed `perDayWatch.values.sum()` and diverge from `bestDaySeconds`.
- **Fix Applied (`XiTrueEngine.kt`):**
  - Single source of truth: `totalWatchSeconds`, `todayWatchSeconds`, `bestDaySeconds`, `streakDays`, `longestStreakDays`, and heatmap active cells all derive strictly from `perDayWatch` (local-time daily watch records where `watchSeconds > 0L`).
  - `buildHeatmapGrid(..., weeks = 5, joinDateMs = summary.memberSinceMs)` starts from join date with a minimum of 5 weeks.
  - Added unit tests in `AunixV180UnitTest.kt` covering empty history, midnight boundary, missed day, and local timezone date derivation (`144 / 144` tests passing).

## 3. Choices & Notes
- Preserved `com.yplay.player` applicationId, debug/release signing key, Room DB schema, and Supabase backend contracts.
- Kept existing `YouTube` cookie sign-in flow rather than removing it (per rule: ask before removing current YouTube sign-in, since YouTube Data API lacks Home feed & watch history).

## 4. Blocked Items
- **TWINS §8 QR Short-Lived Invite Token & "Hide My Room" Switch:** Requires adding a `hide_room` column / invite-token RPC to the Supabase Postgres schema (`twins_create_room`, `twins_join_room`). Per Rule 6 ("Do not change the applicationId, signing, stored user data or database schema without asking"), deferred pending user approval for DB migration.
- **YouTube Cookie Sign-In Replacement (Google OAuth + YouTube Data API):** Deferred pending user approval, as switching away from cookie sign-in removes personalized Home feed and Watch History access.
