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
     "versionCode": 10,
     "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-universal-release-signed.apk",
     "sha256": "94f618ff3a664ba7926ca442d48e618e2107246b1267748f1cee3839c250d62f",
     "sizeBytes": 212685767,
     "minSdk": 29,
     "mandatory": false,
     "notes": [
       "Choose Small (device ABI) or Universal (all ABIs) directly inside the in-app updater",
       "32-bit float 10-band preamp Equalizer with RBJ curve and auto-headroom limiter",
       "Minor bugs fixed across Home, Audio Now Playing, XiTrue XT Card & notification updates"
     ],
     "abiUrls": {
       "arm64-v8a": {
         "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.3.5-BETA/yplay-v1.3.5-BETA-arm64-v8a-release-signed.apk",
         "sha256": "3053c9b4ba6cea64c14395edb5437638f1073c279b3fd4021a73a9ed450a65b9",
         "sizeBytes": 67238869
       }
     }
   }
   ```
