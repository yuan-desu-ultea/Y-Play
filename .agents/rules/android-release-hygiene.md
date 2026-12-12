---
description: Guardrails for Android R8 release shrinking, Compose player responsiveness, and secret hygiene in Y Play.
---

# Android Release & Compose Responsiveness Rules

1. **Verify Signed R8 Release APKs Directly on Device/Emulator:**
   - Debug tests (`connectedDebugAndroidTest`) do not run R8 full mode. After any release build (`assembleRelease`), install and launch the signed R8 APK via `adb` and inspect `adb logcat` for `NoSuchMethodException`, `ClassNotFoundException`, or `MissingResourceException`.
   - Any library using no-arg reflection (such as `androidx.room.RoomDatabase` subclasses including `WorkDatabase_Impl`) must explicitly retain `void <init>();` in `app/proguard-rules.pro`.

2. **Keep Compose Player Gestures & Surfaces Glitch-Free (API 29–35):**
   - Never pass high-frequency playback ticks (`positionMs`, `durationMs`, frame counters) as keys to `.pointerInput(...)`; read dynamic values through `rememberUpdatedState`.
   - Keep `AndroidView.update` idempotent (`hostContainer === view` guard) so Media3 `TextureView` surfaces do not rebind every progress tick.
   - Avoid infinite 60 FPS `Canvas` redraw loops behind idle screens; use `Modifier.drawWithCache` or explicit reduced-motion gates.

3. **Artifact & Secret Hygiene:**
   - Never commit `*.apk`, `*.jks`, `*.keystore`, `.env*`, or `servers.local.json`. Update `versionCode` in `app/build.gradle.kts` before publishing any updated binary.
