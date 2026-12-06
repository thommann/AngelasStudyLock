# Angela's Study Lock

An Android app that encourages studying by managing screen time through study-based rewards,
plus a web version that also runs on iPhone and iPad.

## Web version (iPhone, iPad, any browser)

**[thommann.github.io/AngelasStudyLock](https://thommann.github.io/AngelasStudyLock/)**: on iPhone, open it in
Safari, tap **Share → Add to Home Screen**, and launch it from the Home Screen. It then runs full screen,
works offline, and Safari keeps its data. Everything is stored in the browser (IndexedDB), and
*Questions → Backup* exports and restores it as a file.

It has the same Study, Questions (albums, Anki `.apkg` import, rewards) and Lock tabs as the Android
app. A web page cannot see or block other apps, so on the Lock tab you start a screen-time timer before
using your apps. It counts against the daily and hourly limits and the block schedule, spends earned
minutes, and shows the block screen when time is up. For a hard block on iOS, pair it with Screen Time.

See [web/README.md](web/README.md) for how it is built.

## Shared code

`shared/` is a Kotlin Multiplatform module (JVM + JS) used by both apps: study status rules, question
priority and cooldowns, rewards, limit and schedule rules, the 03:00 day reset, Anki note and cloze
parsing, default settings, sample questions, quotes, and the colour palette.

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

All builds go through the **Release** GitHub Actions workflow (`.github/workflows/release.yml`), which builds the signed APK and publishes it as a GitHub Release:

| Trigger | GitHub Release tag |
|---|---|
| Push to `main` | last version with patch +1 (e.g. `v1.1.2` → `v1.1.3`) |
| Tag push `v*` | `v1.2.3` |
| Manual run (Actions tab) | `v<version name>` |

The version code is the workflow run number, so every build is installable over the previous one.

### Bump minor or major version

Every push to `main` only increases the patch number. For a minor or major bump, push a tag:

```bash
git tag v1.2.0
git push origin v1.2.0
```

Later pushes to `main` continue from there (`v1.2.1`, `v1.2.2`, …).

Or go to Actions > Release > Run workflow and optionally provide a version name and release notes.

## Tech stack

- Kotlin, Jetpack Compose, Material 3
- Room, DataStore, WorkManager
- Hilt for dependency injection
- Min SDK 36, target SDK 36
