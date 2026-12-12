---
name: android-release-qa
description: >-
  Build, align, sign, and verify Y Play Android R8 release APKs and emulator UI screenshots
  on Windows without stale AVD lock hangs or PNG header corruption.
---

# Android Release & Emulator QA Procedure

Use this workflow when building, signing, or smoke-testing Y Play Android releases.

## 1. Build & Sign Split + Universal Release APKs
1. Run `.\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain`.
2. Align (`zipalign -f 4`) and sign (`apksigner sign` + `apksigner verify --print-certs`) all 5 variants (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, `universal`) into `app/build/outputs/apk/release/signed/`.
3. Record exact byte sizes and lowercase `Get-FileHash -Algorithm SHA256` digests for `README.md` and release notes (`versionCode: N` line included for the in-app updater).

## 2. Clean Headless Emulator Launch (Windows)
1. Terminate stray `qemu-system*`, `emulator*`, and `adb*` processes, then remove `.lock` **directories** with `-Recurse -Force` inside `%USERPROFILE%\.android\avd\Y2K_Device.avd\`.
2. Start `Y2K_Device` headless with `-wipe-data -no-window -no-audio -no-boot-anim -no-snapshot-load` and wait until `sys.boot_completed` equals `1`.

## 3. R8 Release Smoke Check & Screenshot Verification
1. Uninstall prior debug builds (`adb uninstall com.yplay.player`), install `yplay-*-x86_64-release-signed.apk`, clear `logcat`, launch `com.yplay.player/.MainActivity` via `am start -W`, and verify `pidof com.yplay.player` + `0` fatal lines in `logcat -d *:E`.
2. When pulling QA screenshots from emulator, flush file streams (`FileStream.Flush($true)`) and assert PNG magic bytes (`89 50 4E 47`) plus visual inspection before linking in docs.
3. Shut down with `adb emu kill` and wait cleanly for process exit before killing PID so `qcow2` disks stay intact.
