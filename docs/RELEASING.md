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
     "versionName": "1.1.13-BETA",
     "versionCode": 7,
     "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.1.13-BETA/yplay-v1.1.13-BETA-universal-release-signed.apk",
     "sha256": "<64-char-hex-sha256>",
     "sizeBytes": 209833011,
     "minSdk": 29,
     "mandatory": false,
     "notes": [
       "Android 10-16 targetSdk 36 support with edge-to-edge and predictive back",
       "Zero-pause quality switching, TextureView standby fix, and WebP thumbnails",
       "Full Downloads Manager, 120fps zero-emoji Canvas icons, and built-in User Guide"
     ]
   }
   ```
