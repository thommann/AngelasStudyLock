# Angela's Study Lock

An Android app that encourages studying by managing screen time through study-based rewards.

## Building

```bash
./gradlew assembleRelease
```

The release APK is signed with `app/release-keystore.jks` (password: `android`, alias: `release`).

## Distribution

Releases are distributed via **Firebase App Distribution** using a GitHub Actions workflow.

### Deploy via GitHub Actions

**Option 1 — Tag push (creates a GitHub Release too):**

```bash
git tag v1.2.3
git push origin v1.2.3
```

**Option 2 — Manual trigger from the Actions tab:**

Go to Actions > Release > Run workflow. Optionally provide a version name and release notes.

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
