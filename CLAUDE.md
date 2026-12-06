# CLAUDE.md

## Project overview

Angela's Study Lock is an Android app that manages screen time based on study activity. Built with Kotlin, Jetpack Compose, Room, DataStore, WorkManager, and Hilt.

## Build & run

```bash
./gradlew assembleDebug          # debug build
./gradlew assembleRelease        # signed release build
./gradlew test                   # unit tests
./gradlew connectedAndroidTest   # instrumented tests
```

## CI/CD

GitHub Actions workflows in `.github/workflows/`:

- **ci.yml** — Runs unit tests on push/PR to main
- **release.yml** — Builds signed APK and publishes it as a GitHub Release (downloadable/sideloadable APK)
  - Triggers: push to `main`, tag push (`v*`), or manual (`workflow_dispatch`)
  - Push to `main` (or manual run without version): increases the patch of the highest `vX.Y.Z` tag and tags the release with it (e.g. `v1.1.2` → `v1.1.3`)
  - Minor/major bumps only via tag push (e.g. `git tag v1.2.0`); later pushes to `main` continue from there (`v1.2.1`, …)
  - versionCode is the workflow run number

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
