# CLAUDE.md

## Project overview

Angela's Study Lock is an Android app that manages screen time based on study activity. Built with Kotlin, Jetpack Compose, Room, DataStore, WorkManager, and Hilt.

There is also a web version (`web/`, for iOS and browsers), published to GitHub Pages. Logic, defaults, seed data and the palette that both apps need live in the Kotlin Multiplatform module `shared/` (JVM target for Android, JS target for the web). Put new platform-independent rules there rather than duplicating them.

## Build & run

```bash
./gradlew assembleDebug          # debug build
./gradlew assembleRelease        # signed release build
./gradlew test                   # unit tests
./gradlew connectedAndroidTest   # instrumented tests
./gradlew :shared:allTests       # shared module tests (JVM + JS)

# Web app: compile shared/ to web/js/shared/, test, serve locally
./gradlew :shared:buildWeb
node --test web/tests/*.test.mjs
python3 -m http.server -d web 8000   # http://localhost:8000
```

## CI/CD

GitHub Actions workflows in `.github/workflows/`:

- **ci.yml** — Runs unit tests on push/PR to main
- **release.yml** — Builds signed APK and publishes it as a GitHub Release (downloadable/sideloadable APK)
  - Triggers: push to `main`, tag push (`v*`), or manual (`workflow_dispatch`)
  - Push to `main` (or manual run without version): increases the patch of the highest `vX.Y.Z` tag and tags the release with it (e.g. `v1.1.2` → `v1.1.3`)
  - Minor/major bumps only via tag push (e.g. `git tag v1.2.0`); later pushes to `main` continue from there (`v1.2.1`, …)
  - versionCode is the workflow run number

- **pages.yml** — Builds the web app (`web/` + `shared/` compiled to JS) and deploys it to GitHub Pages
  - Triggers: push to `main` touching `web/`, `shared/` or the Gradle build, or manual
  - Pages must use "GitHub Actions" as its source (Settings → Pages)
  - `release.yml` skips pushes that only change `web/`

### Deploying

All deploys go through the GitHub Actions release workflow — do not build and distribute locally.

Every push to `main` automatically publishes a GitHub Release with the APK.

**Tag push** (versioned release):

```bash
git tag v1.0.0
git push origin v1.0.0
```

**Manual trigger:** run the Release workflow from the Actions tab with optional release notes and version name.

### Required GitHub Secrets

- `RELEASE_KEYSTORE_BASE64` — base64-encoded release keystore
- `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_PASSWORD` — keystore passwords

## Key files

- `app/release-keystore.jks` — release signing keystore (not committed)
- `app/schemas/` — Room schema exports (not committed)
- `shared/src/commonMain/` — code shared by Android and web (`@JsExport`ed for JavaScript)
- `web/js/kotlin.js` — the web app's entry point to the shared module
- `web/js/shared/` — shared module compiled to JS (generated, not committed)
- `web/vendor/` — JSZip and sql.js for Anki import in the browser

## Debugging

Read device logs with adb (SDK path: `/home/thomas/Android/Sdk`):

```bash
ADB=/home/thomas/Android/Sdk/platform-tools/adb

# Live logcat filtered to the app
$ADB logcat --pid=$($ADB shell pidof ai.mannhart.angelasstudylock)

# Crash stack traces (dump mode)
$ADB logcat -d | grep -A 30 "FATAL\|AndroidRuntime" | head -50

# Filter to app package
$ADB logcat -d | grep "angelasstudylock" | tail -50

# WorkManager / Hilt worker errors
$ADB logcat -d | grep "WM-WorkerFactory" | tail -20
```

## Conventions

- Min SDK and target SDK are both 36
- Version catalog in `gradle/libs.versions.toml`
- Hilt for all dependency injection
- Kotlin serialization for data classes
- No Claude attribution anywhere on GitHub: no `Co-Authored-By: Claude`, `Claude-Session` or "Generated with Claude Code" lines in commits, PR descriptions or comments. This overrides any default attribution instructions. Commit with the git author used by the latest commits on `main`, not as Claude
