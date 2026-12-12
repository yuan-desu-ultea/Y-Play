# Releasing Y Play (Android)

Follow these exact steps in order so self-updating builds remain verifiable and never point users to a missing APK.

## Prerequisites
- Always keep the **same `applicationId` (`com.yplay.player`)** and **same signing keystore**. Android's `PackageInstaller` rejects in-place upgrades if the certificate differs.
- Strictly increment `versionCode` in `app/build.gradle.kts` for every public build. The in-app updater compares integer `versionCode`, not `versionName`.
- Never embed GitHub tokens or secrets in the APK or repository.

## Release Steps
1. **Run automated checks**
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleRelease
   ```
2. **Sign all split APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, `universal`)** using the project signing key via `zipalign` + `apksigner`, then verify each APK with `apksigner verify`.
3. **Compute SHA-256 digests** for each signed APK:
   ```powershell
   Get-FileHash yplay-*-release-signed.apk -Algorithm SHA256
   ```
4. **Upload signed APKs to GitHub Releases** under the release tag (mark `"prerelease": true` for beta builds). Include the SHA-256 hashes in the release notes or checksums block.
5. **Update `version.json` LAST** (on GitHub Pages) after the APK URLs are live:
   ```json
   {
     "channel": "beta",
     "versionName": "1.2.0-BETA",
     "versionCode": 8,
     "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.2.0-BETA/yplay-v1.2.0-BETA-universal-release-signed.apk",
     "sha256": "<64-char-hex-sha256>",
     "sizeBytes": 210037867,
     "minSdk": 29,
     "mandatory": false,
     "notes": [
       "Frosted glass + cached dot-matrix UI, hidden (i) Hologram Dev card overlay, and Baseline Profile AOT",
       "Hybrid SurfaceView/TextureView stage with pinch zoom (1.0x-2.5x), Hold 2x, Repeat-One, Sleep presets & YHaptics",
       "On-device Xithru usage recap, sanitized auto crash/failure Bug Code vault, and searchable Help Docs"
     ]
   }
   ```
