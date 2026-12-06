# Angela's Study Lock — web version

A dependency-free web app (plain ES modules, no bundler) that mirrors the Android app and runs
on iPhone/iPad as a Home Screen web app. Deployed to GitHub Pages by `.github/workflows/pages.yml`.

## What is shared with Android

`js/kotlin.js` imports `js/shared/shared.mjs`, the Kotlin Multiplatform module in `/shared`
compiled to JavaScript. Android uses the same module on the JVM. It holds:

| Shared (Kotlin) | Used for |
|---|---|
| `StudyStatus` | statuses, `nextOnCorrect()`, display names |
| `StudyRules` | question priority order, cooldowns |
| `Rewards` | minutes per correct answer, streak bonus, input clamps |
| `LockRules` | schedule windows, block reasons, time format |
| `AlbumPaths` | `::` album hierarchy |
| `AnkiNotes` | Anki note/cloze parsing, media paths |
| `Defaults`, `SeedData` | default limits and rewards, 03:00 reset, flag reasons, sample questions, quotes |
| `Palette` | colours (applied as CSS variables) |

Only platform code is written twice: the UI, storage (IndexedDB here, Room/DataStore on Android),
and reading `.apkg` files (JSZip + sql.js here).

## Files

- `index.html`, `css/app.css`, `manifest.webmanifest`, `sw.js` (offline cache), `icons/`
- `js/app.js` — UI: Study, Questions, Lock tabs, dialogs, block screen
- `js/store.js` — state and persistence (the Android repositories' equivalent)
- `js/db.js` — IndexedDB wrapper, persistent-storage request
- `js/time.js` — screen-time bank maths
- `js/anki.js` — `.apkg` import; `js/html.js` — safe rendering of card HTML and images
- `vendor/` — JSZip 3.10.1 and sql.js 1.13.0 (MIT), loaded only when importing a deck
- `img/` — images for the sample questions

## Develop

```bash
./gradlew :shared:buildWeb             # compile shared/ into web/js/shared/
node --test web/tests/*.test.mjs       # unit tests
python3 -m http.server -d web 8000     # open http://localhost:8000
```

## Limits of the web version

- Browsers can't monitor or block other apps. The Lock tab is a screen-time bank: start the timer
  before using your apps. It applies the same daily/hourly limits, schedule and earned-minute
  rules as `AppMonitorService` and shows the block screen when time is up.
- The timer only advances while the page is open; when you come back, the time in between counts.
- Safari may clear data of sites not used for 7 days unless the app was added to the Home
  Screen. Use *Questions → Backup* to keep a copy.
- Anki's newest `.colpkg`/`.anki21b`-only format isn't supported (same as Android). Export with
  "Support older Anki versions".
