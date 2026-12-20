# Publishing CLros Phone on F-Droid (`1.2.13beta` / versionCode `76`)

This guide covers **both**:
- **Path A**: Submitting to the **official F-Droid repository** (`fdroiddata` Merge Request)
- **Path B**: Hosting your own **self-hosted F-Droid repository** on **GitHub Pages**

---

## 1. What Is Already Prepared in This Repository

- **Version bump**: `versionName = "1.2.13beta"`, `versionCode = 76` (Accessibility Beta fallback: `1.2.13betaWithAccessability`).
- **Google Services removed**: The unused `com.google.gms.google-services` Gradle plugin and its `googleServices {}` block have been removed from both root and app build files. Zero Firebase or Play Services libraries are used.
- **Dedicated F-Droid build switch (`-PfdroidBuild=true`)**:
  - Exposes `BuildConfig.FDROID_BUILD = true`.
  - **In-app updater disabled**: Skips `AppUpdateManager.init(...)`, `AppUpdateCheckJobService.schedulePeriodicChecks(...)`, launch update checks, update popups, top-bar update icon, and Settings update banner/badge.
  - **Updates card in App Info**: Replaces the in-app downloader card with a clean F-Droid **App updates** card linking out to **GitHub** and **F-Droid** (`https://f-droid.org/packages/mdsfahim.app.clrosphone/` — goes live once F-Droid publishes your listing).
  - **Caller ID / Truecaller completely removed**: Uses source-set isolation (`src/fdroidNoCallerId/java` instead of `src/standardCallerId/java`) so the compiled F-Droid APK contains **zero** Truecaller URLs, User-Agent headers, OTP logic, or secret placeholders. The **Caller ID & spam** row in Settings and Caller ID screen/prompts are hidden.
- **Fastlane metadata & icon**:
  - `fastlane/metadata/android/en-US/title.txt` (`CLros Phone`)
  - `fastlane/metadata/android/en-US/short_description.txt` (79 chars)
  - `fastlane/metadata/android/en-US/full_description.txt`
  - `fastlane/metadata/android/en-US/changelogs/76.txt`
  - `fastlane/metadata/android/en-US/images/icon.png`
- **Screenshots (`fastlane/metadata/android/en-US/images/phoneScreenshots/`)**:
  - Removed `img.h` and removed the standard-build Settings screenshot per your request.
  - Kept and cleanly renamed all **19** remaining PNGs (`01_dialer.png` through `19_splash.png`) with the 8 strongest core screens first (F-Droid clients display up to **8** screenshots).
- **F-Droid recipe template**: `fdroid/mdsfahim.app.clrosphone.yml`.

---

## 2. Important Note on G.729 (`bcg729` / `libmsbcg729.so`)

G.729 is intentionally kept across all builds because users specifically requested it.

For **official F-Droid** review, keep two points in mind:
1. **No prebuilt native binaries**: Official F-Droid's scanner rejects prebuilt `.so` files committed in git (`app/src/main/jniLibs/*/libmsbcg729.so`). To be accepted into official F-Droid, those binaries should be deleted in `prebuild` and compiled from the open-source GPLv3 repositories (`BelledonneCommunications/bcg729` and `msbcg729`) using the Android NDK during F-Droid's build step (or pulled as a pinned source build).
2. **Transparency in the MR**: Explain in your `fdroiddata` Merge Request that G.729 is requested by SIP users and implemented via GPLv3 `bcg729`/`msbcg729` (the main patent families expired in 2017). Mention that reviewers can also confirm whether they prefer compiling `bcg729` via `srclibs` in the recipe.

> Self-hosted F-Droid repos can build immediately with `-PfdroidBuild=true` even before wiring the `bcg729` source build.

---

## 3. Path A — Submit to Official F-Droid (`fdroiddata`)

1. **Verify your F-Droid build locally**:
   ```bash
   ./gradlew -PfdroidBuild=true -PonlyUniversalApk=true :app:assembleRelease
   ```
   Confirm the built APK has no update checks, no Caller ID row in Settings, and no Truecaller URLs.

2. **Push and tag the release on GitHub**:
   ```bash
   git tag -a v1.2.13beta -m "CLros Phone 1.2.13beta (F-Droid ready)"
   git push origin main --tags
   ```

3. **Fork and clone `fdroiddata` on GitLab**:
   - Visit `https://gitlab.com/fdroid/fdroiddata`, click **Fork**, and clone your fork.

4. **Add the app recipe**:
   ```bash
   cp fdroid/mdsfahim.app.clrosphone.yml metadata/mdsfahim.app.clrosphone.yml
   ```
   Update the `prebuild` / `build` section with the exact `bcg729`/`msbcg729` source build steps requested by F-Droid CI (and ensure `rm -f src/main/jniLibs/*/libmsbcg729.so` runs before building from source).

5. **Run F-Droid validation checks** (requires `fdroidserver`):
   ```bash
   fdroid readmeta
   fdroid rewritemeta mdsfahim.app.clrosphone
   fdroid lint mdsfahim.app.clrosphone
   fdroid build -v -l mdsfahim.app.clrosphone
   ```

6. **Open a Merge Request on GitLab (`fdroid/fdroiddata`)**:
   - Complete the MR checklist truthfully.
   - Note:
     - **License**: GPL-3.0-only
     - **Google Services**: Completely removed
     - **Truecaller / Caller ID**: Completely stripped in `-PfdroidBuild=true` via source-set isolation
     - **In-app updater**: Disabled in `-PfdroidBuild=true`
     - **AntiFeatures**: `NonFreeNet` (optional user-configured BanglaCall / Weblink balance & CDR portals)
     - **G.729**: Requested by SIP users; built from GPLv3 `bcg729`/`msbcg729`

7. **Wait for review & inclusion**:
   - Once merged and built by F-Droid's servers, `https://f-droid.org/packages/mdsfahim.app.clrosphone/` will automatically go live and match the button inside **Settings → App info**!

---

## 4. Path B — Self-Hosted F-Droid Repository (GitHub Pages)

A self-hosted repo lets users install and receive automatic F-Droid updates right away while official F-Droid reviews your MR.

1. **Create a dedicated signing keystore** (keep it private—NEVER commit it to git):
   ```bash
   keytool -genkey -v -keystore clros-fdroid.jks -alias fdroid \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
   Save its base64 string and passwords as GitHub Actions Secrets (`FDROID_KEYSTORE_B64`, `FDROID_KEYSTORE_PASS`, `FDROID_KEY_ALIAS`, `FDROID_KEY_PASS`).

2. **Build the F-Droid APK**:
   ```bash
   ./gradlew -PfdroidBuild=true -PonlyUniversalApk=true :app:assembleRelease
   ```
   Sign with your release key (remember: keep the same signing key forever so updates install cleanly without reinstalling).

3. **Initialize a repo branch (`gh-pages`) with `fdroidserver`**:
   ```bash
   mkdir -p fdroid-repo/repo
   cp app/build/outputs/apk/release/*universal*.apk fdroid-repo/repo/
   cd fdroid-repo
   fdroid init
   # Copy fastlane/metadata/android/en-US/ into metadata/mdsfahim.app.clrosphone/en-US/
   fdroid update --create-metadata
   ```

4. **Publish `fdroid-repo/` to GitHub Pages**:
   - Enable **Settings → Pages → Deploy from branch (`gh-pages`)** on `mdsfahim/clros-sip` (or a dedicated repo such as `mdsfahim/clros-fdroid-repo`).
   - Run `fdroid update` in a GitHub Actions workflow on every `v*` release tag to publish updated index files automatically.

5. **Share your repo link with users**:
   - Users open the F-Droid client → **Settings → Repositories → +** and paste:
     `https://mdsfahim.github.io/<repo-name>/repo?fingerprint=<YOUR_SHA256_FINGERPRINT>`

---

## 5. Pre-Submission Checklist

- [ ] `versionName` (`1.2.13beta`) and `versionCode` (`76`) committed and tagged as `v1.2.13beta`
- [ ] `com.google.gms.google-services` removed from root and app build files
- [ ] `./gradlew -PfdroidBuild=true :app:compileDebugKotlin` succeeds cleanly
- [ ] Zero Truecaller URLs/headers in `app/src/fdroidNoCallerId/` and compiled F-Droid APK
- [ ] `img.h` and the old standard-build Settings screenshot deleted from `phoneScreenshots/`
- [ ] All 19 remaining screenshots cleanly named `01_`–`19_`
- [ ] G.729 source-build note included in your `fdroiddata` Merge Request
