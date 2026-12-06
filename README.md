# Angela's Study Lock

An Android app that encourages studying by managing screen time through study-based rewards.

## Building

```bash
./gradlew assembleRelease
```

The release APK is signed with `app/release-keystore.jks` (password: `android`, alias: `release`).

## Download (latest version)

Every push to `main` builds a signed release APK and publishes it as a **GitHub Release**:
**[Releases](https://github.com/thommann/angelasstudylock/releases/latest)** → download the latest `AngelasStudyLock-*.apk`.

**Install on the device:**

1. Open the release page on the phone and download the `.apk` (or copy it over via USB, cloud, email, …).
2. Open the file. Android asks to allow "Install unknown apps" for the browser/file manager — allow it.
3. Install and open. Later builds install over the existing app (same signing key, increasing version code).

## Distribution

All builds go through the **Release** GitHub Actions workflow (`.github/workflows/release.yml`), which builds the signed APK and:

| Trigger | GitHub Release | Firebase App Distribution |
|---|---|---|
| Push to `main` | ✅ tag `v<last tag>-b<run>` (e.g. `v1.1.2-b9`) | — |
| Tag push `v*` | ✅ tag `v1.2.3` | ✅ |
| Manual run (Actions tab) | ✅ | ✅ |

The version code is the workflow run number, so every build is installable over the previous one.

### Publish a versioned release

```bash
git tag v1.2.3
git push origin v1.2.3
```

Or go to Actions > Release > Run workflow and optionally provide a version name and release notes.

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
