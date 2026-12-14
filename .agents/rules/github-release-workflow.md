# RioSense GitHub Release vs Tagging Workflow

Follow this distinction strictly whenever the user asks to tag or release RioSense:

1. **When the user asks for a "release" (or "publish / upload release / biar bisa didownload dari updater"):**
   - Never stop at `git tag` + `git push`.
   - Complete the entire flow:
     1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
     2. Build `./build-apk.sh release` (R8 minified APK at `output/RioSense-release.apk`) and smoke-test on connected device if available.
     3. Commit app changes, create the annotated/lightweight git tag `v<versionName>`, and push branch + tag to `origin`.
     4. **Immediately create the GitHub Release via GitHub Releases REST API** (using `git credential fill` + `curl` streaming upload, even when `gh` CLI is not installed — see `scratch/create_release.py`) and **attach `output/RioSense-release.apk`** with the exact asset filename `RioSense-release.apk` required by `AppUpdateManager.kt` (`releases.atom`).

2. **When the user explicitly asks only for "tag / tagging":**
   - Only create and push the git tag to `origin` without creating a GitHub Release or uploading the APK binary.

3. **English Only for All Releases:**
   - Always write GitHub Release titles, release descriptions/notes, and release bump commit messages strictly in clean, concise **English** (never Indonesian) so the repository and GitHub Releases stay clean and consistent.
