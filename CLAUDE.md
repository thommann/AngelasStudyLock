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

## Distribution

Releases go through **Firebase App Distribution** using the Firebase CLI (the Gradle plugin is incompatible with AGP 9.x).

```bash
firebase appdistribution:distribute \
  app/build/outputs/apk/release/app-release.apk \
  --app 1:958625893025:android:d4260692c927bcfeb03ee0 \
  --groups "all-testers"
```

Firebase project: `angelasstudylock`

## Key files

- `app/release-keystore.jks` — release signing keystore (not committed)
- `app/google-services.json` — Firebase config (not committed)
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
