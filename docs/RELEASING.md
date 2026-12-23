# Releasing Y Play (Android)

Follow these exact steps in order so self-updating builds remain verifiable and never point users to a missing APK.

## Prerequisites
- Always keep the **same `applicationId` (`com.yplay.player`)** and **same signing keystore**. Android's `PackageInstaller` rejects in-place upgrades if the certificate differs.
- Strictly increment `versionCode` in `app/build.gradle.kts` for every public build. The in-app updater compares integer `versionCode`, not `versionName`.
- Never embed GitHub tokens or secrets in the APK or repository.

## Release Steps
1. **Run automated checks**
   ```powershell
   .\gradlew.bat testDebugUnitTest lintDebug assembleRelease --console=plain
   ```
2. **Sign all split APKs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, `universal`)** using the project signing key via `zipalign -f -p 4` + `apksigner sign`, then verify each APK with `apksigner verify --print-certs`.
3. **Compute SHA-256 digests** for each signed APK:
   ```powershell
   Get-FileHash yplay-*-release-signed.apk -Algorithm SHA256
   ```
4. **Upload signed APKs to GitHub Releases** under the release tag (mark `--prerelease` for beta builds, `--latest` for stable builds). Include the SHA-256 hashes and `versionCode: N` in the release notes.
5. **Update `scripts/update-release-chart.mjs` (`PEAK_META`)** with the release's build number, date, SVG label, and table summary.
6. **Update `version.json` LAST** (on the `gh-pages` branch, **UTF-8 without BOM** — never use PowerShell 5.1 `Set-Content -Encoding UTF8`) after the APK URLs are live:
   ```json
   {
     "channel": "stable",
     "versionName": "1.7.2-Stable",
     "versionCode": 17,
     "apkUrl": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.7.2-Stable/yplay-v1.7.2-Stable-universal-release-signed.apk",
     "sha256": "a2fe663a8096d75facf4b485e36e88129f6599a09b1b3de89da3c02724c3763f",
     "sizeBytes": 210858482,
     "minSdk": 29,
     "mandatory": false,
     "notes": [
       "Smooth Home carousel: zero-recomposition GPU drag, spring fling & paused auto-advance on scroll",
       "Exact-location Back stack with directional slide transitions & Settings scroll restoration",
       "Decluttered Settings pills, Player HUD TWINS Chat layout & PiP exit scale fix"
     ],
     "abiUrls": {
       "arm64-v8a": {
         "url": "https://github.com/yuan-desu-ultea/Y-Play/releases/download/v1.7.2-Stable/yplay-v1.7.2-Stable-arm64-v8a-release-signed.apk",
         "sha256": "5a771a9e252135bb98f9390e4c19265907cd38be423af70890e2df0fdb62b021",
         "sizeBytes": 65411584
       }
     }
   }
   ```
7. **Update `gh-pages/index.html`**, `sitemap.xml` `<lastmod>`, GitHub repo description, and verify all 4 GitHub Pages URLs return HTTP `200` after Pages finishes building.
