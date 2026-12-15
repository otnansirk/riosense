# RioSense GitHub Release vs Tagging Workflow

Follow this workflow whenever the user asks to tag or release RioSense:

1. **Automated Release via GitHub Actions (Primary):**
   - `.github/workflows/release.yml` automatically triggers on every `v*` tag push (`git push origin v<versionName>`).
   - It restores the consistent signing keystore (`ANDROID_KEYSTORE_BASE64` repo secret so OTA updates never fail signature checks), builds `output/RioSense-release.apk` with R8, creates the GitHub Release in English, and attaches `RioSense-release.apk`.
   - Before pushing a release tag: bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit (English message), push the branch, then create & push the `v<versionName>` tag.

2. **Local Build / Curated Release Fallback:**
   - Only build locally (`./build-apk.sh release`) or use the GitHub Releases API script (`scratch/create_release.py`) when the user specifically asks for an immediate local release, smoke test, or custom curated release notes without waiting for CI.
   - Ensure the uploaded asset filename is always exactly `RioSense-release.apk` so `AppUpdateManager.kt` (`releases.atom`) detects and downloads updates properly inside Head Unit Settings.

3. **Tag-Only Requests:**
   - Only if `.github/workflows/release.yml` is intentionally bypassed or the user asks for an internal non-`v*` tag, do not create a GitHub Release or upload an APK.

4. **English Only for All Releases:**
   - Always write GitHub Release titles, release descriptions/notes, and release bump commit messages strictly in clean, concise **English** (never Indonesian) so the repository and GitHub Releases stay clean and consistent.
