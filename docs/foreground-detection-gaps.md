# Foreground detection — known gaps

Snapshot of scenarios that `ForegroundTracker` / `SessionTimer` / `AppMonitorService`
do **not** currently handle, captured 2026-04-11 against Android 16 (API 36). The
54 unit + integration tests cover single-app lifecycle, lock/unlock, keyguard,
screen-off, rotation, intra-app navigation, the RESUMED-before-PAUSED race
(Google issuetracker 490300839), app switches, overlay freeze/dismiss, and
service cold-start bootstrap. Everything listed below is outside that envelope.

Severity is a rough "how likely is a real user to hit this on a phone":
**High** = will happen in normal use, **Medium** = niche device/config,
**Low** = edge case or docs-only risk.

---

## 1. Split-screen multi-resume — **High**

Since Android 10, split-screen and free-form windowing keep **both** activities
in the `RESUMED` state simultaneously. `UsageStatsManager` fires
`ACTIVITY_RESUMED` for each package, and no `PAUSED` fires while both remain
visible.

`ForegroundTracker` stores a single `cachedPkg` and overwrites it on every
newer `RESUMED`. If the user splits a blocked app + an unblocked app and the
unblocked one was RESUMED last, the blocked app is invisible to us for the
entire split-screen session. The limit timer will not advance, and no overlay
will show.

**Fix direction.** Track a set of currently-resumed packages instead of a
single string. `current()` returns any blocked-and-resumed package (service
can iterate and pick the first match). Needs per-package `lastResumedMs` /
`lastPausedMs`.

## 2. Picture-in-picture — **High**

An activity in PiP is visible but can be in the `PAUSED` state (docs:
"an activity can be paused if … the activity is in picture-in-picture mode").
If a blocked app enters PiP (pinned YouTube, Maps nav overlay), we will see
`PAUSED` fire, let the grace window expire, and stop counting — even though
the content is still on-screen and the user is still consuming it.

**Fix direction.** Needs PiP detection. `UsageStatsManager` does not expose PiP
state directly; best known signal is `ActivityManager.RunningTaskInfo` or the
fact that no new `RESUMED` for a different package follows the PAUSED within
the grace window. Probably has to be a heuristic; verify on-device behavior
before writing tests.

## 3. Multi-display — **Medium**

Each display has its own focus stack. A user on a foldable with an external
monitor can have a blocked app resumed on display A and a different app
resumed on display B. `ForegroundTracker`'s single cached slot cannot
represent this.

**Fix direction.** Same as gap 1 — multi-package tracking. The event stream
itself is one sequence, so the tracker can treat "any currently-resumed
blocked package" as foreground regardless of which display it lives on.

## 4. Work profile / secondary users — **Medium**

`UsageStatsManager.queryEvents()` returns events for the current user only. A
blocked app running in the work profile is invisible to the service running in
the personal profile, and vice versa. There is no cross-user API without
system-level permissions we cannot hold.

**Fix direction.** Document as a known limitation. Users who need work-profile
coverage would need a second instance of the app installed in that profile
with its own usage-access grant.

## 5. App crash / ANR mid-session — **Low**

A hard crash skips `onPause()` entirely. We will see `ACTIVITY_STOPPED` (which
we ignore) or no terminal event at all. The session keeps accumulating until
the next tick observes a different `RESUMED` — typically a launcher or
dialog, within 1-2s. Acceptable today, but untested.

**Fix direction.** Low priority. If we ever care, honor `ACTIVITY_STOPPED` for
the cached package as a weaker "assume background" signal, with the same
grace window as PAUSED.

## 6. Transparent / dialog activities on top — **Low**

A translucent activity (permission prompt, share sheet, quick settings panel)
fires `PAUSED` for the underlying activity while it remains visible. After the
grace window, we treat the user as backgrounded, stop counting, and the
overlay hides — even though the blocked app is still on-screen underneath.

**Fix direction.** Harder than it looks. Distinguishing "paused but visible"
from "paused and hidden" requires inspecting the new top activity's window
flags, which `UsageStatsManager` does not expose. Accept as-is; worst case is
a ~1s undercount per dialog.

## 7. FOREGROUND_SERVICE_START / FOREGROUND_SERVICE_STOP — **Low**

Event types 19 and 20. We currently ignore them, which is correct — a service
in the background is not the user looking at an app. No test pins this
behavior, so a well-meaning refactor could silently start treating them as
foreground signals.

**Fix direction.** Add one regression test per event type asserting that
processing them does not mutate `cachedPkg` or the session.

## 8. Long-running service death — **Low**

`UsageStatsHelper` uses a 2-hour bootstrap lookback on first query. If the
service process dies under memory pressure and Android takes longer than 2h
to restart it, the bootstrap query will miss the `RESUMED` event for a blocked
app the user has been in the whole time, and the session restarts from zero.

**Fix direction.** Widen the bootstrap window to 24h, or let the service
persist `lastQueryEndMs` to disk so it can resume its incremental cursor
across process death. Only matters for multi-hour background kills, which are
rare in practice.

---

## Priority summary

| # | Gap | Severity | Ship blocker? |
|---|-----|----------|---------------|
| 1 | Split-screen multi-resume | High | Should fix |
| 2 | Picture-in-picture | High | Should fix |
| 3 | Multi-display | Medium | Ship and watch |
| 4 | Work profile | Medium | Document only |
| 5 | App crash / ANR | Low | Ship and watch |
| 6 | Transparent activities | Low | Ship and watch |
| 7 | FOREGROUND_SERVICE_* ignored | Low | Regression test only |
| 8 | Multi-hour service death | Low | Ship and watch |
