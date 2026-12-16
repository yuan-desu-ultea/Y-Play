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
     "versionName": "1.3.5-BETA",
     "versionCode": 11,
     "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk",
     "sha256": "f9a514b06f44ae425b9f12ce5eaa8a83c4285a6465c62fc3adf2fe1c9ef7788a",
     "sizeBytes": 212698055,
     "minSdk": 29,
     "mandatory": false,
     "notes": [
       "Android 10-13 optimization: leaf progress state, batched starfield & non-FBO morph icons",
       "Single-owner Back stack fixes overlapping/stalled Back navigation",
       "Display size presets (V Small, Small, Default, Large) in Settings -> Appearance"
     ],
     "abiUrls": {
       "arm64-v8a": {
         "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk",
         "sha256": "29328ffe243e7dca6b7ee36637752611fa6b860367412e771347b849db89ab7e",
         "sizeBytes": 67251157
       }
     }
   }
   ```
