# Angela's Study Lock

An Android app that encourages studying by managing screen time through study-based rewards.

## Building

```bash
./gradlew assembleRelease
```

The release APK is signed with `app/release-keystore.jks` (password: `android`, alias: `release`).

## Distribution

Releases are distributed via **Firebase App Distribution** (project: `angelasstudylock`).

### Prerequisites

- [Firebase CLI](https://firebase.google.com/docs/cli) installed (`npm install -g firebase-tools`)
- Authenticated with `firebase login`

### Uploading a release

```bash
./gradlew assembleRelease

firebase appdistribution:distribute \
  app/build/outputs/apk/release/app-release.apk \
  --app 1:958625893025:android:d4260692c927bcfeb03ee0
```

To notify testers and include release notes:

```bash
firebase appdistribution:distribute \
  app/build/outputs/apk/release/app-release.apk \
  --app 1:958625893025:android:d4260692c927bcfeb03ee0 \
  --release-notes "What changed in this release" \
  --testers "email1@example.com,email2@example.com"
```

### Managing testers

Add or remove testers in the [Firebase Console](https://console.firebase.google.com/project/angelasstudylock/appdistribution) under App Distribution, or via CLI:

```bash
firebase appdistribution:testers:add email@example.com --project angelasstudylock
```

## Tech stack

- Kotlin, Jetpack Compose, Material 3
- Room, DataStore, WorkManager
- Hilt for dependency injection
- Min SDK 36, target SDK 36
