package ai.mannhart.angelasstudylock.service

import ai.mannhart.angelasstudylock.util.ForegroundTracker
import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * End-to-end integration tests wiring `ForegroundTracker` and `SessionTimer` together to
 * simulate the full event flow that `AppMonitorService` exercises in production. These
 * tests do not touch Android framework services — they feed synthesized UsageEvents and
 * broadcast triggers into the two state machines and assert that the session counter
 * behaves correctly for each scenario from the bug-fix plan.
 *
 * The event sequences below reflect REAL Android 16 behavior verified against AOSP source
 * and developer documentation:
 *
 *  - **Screen lock**: the foreground activity goes through onPause → onStop, which emits
 *    ACTIVITY_PAUSED then ACTIVITY_STOPPED. The system also emits SCREEN_NON_INTERACTIVE
 *    and KEYGUARD_SHOWN at roughly the same time.
 *
 *  - **Screen unlock** (back into same app): KEYGUARD_HIDDEN, SCREEN_INTERACTIVE, and
 *    ACTIVITY_RESUMED fire in sequence. The same app emits a fresh ACTIVITY_RESUMED
 *    because the activity went through onStop and needs onRestart/onStart/onResume.
 *
 *  - **App-to-app switch**: onPause fires on the outgoing activity, then onResume on the
 *    incoming one. Ordering is NOT guaranteed — per Google issuetracker 490300839, on
 *    Android 10+ RESUMED-of-next can arrive before PAUSED-of-prev. Our tracker is
 *    timestamp-based specifically to survive this ordering race.
 *
 *  - **Rotation**: default config-change handling destroys the activity and recreates it,
 *    firing onPause → onStop → onDestroy → onCreate → onStart → onResume. In UsageEvents
 *    terms: ACTIVITY_PAUSED → ACTIVITY_STOPPED → ACTIVITY_RESUMED for the same package.
 *
 * Important model note: in production, the `SessionTimer` clock starts at the first tick
 * that *observes* a blocked app in foreground, not at the UsageEvents timestamp when the
 * app was resumed. These tests reflect that by always driving `tick()` at the same
 * timestamps the production poll loop would use.
 */
class ForegroundSessionIntegrationTest {

    private lateinit var tracker: ForegroundTracker
    private lateinit var timer: SessionTimer

    private val blockedPackages = listOf("com.blocked.app", "com.blocked.other")

    private val resumed = UsageEvents.Event.ACTIVITY_RESUMED
    private val paused = UsageEvents.Event.ACTIVITY_PAUSED
    private val stopped = UsageEvents.Event.ACTIVITY_STOPPED
    private val screenNonInteractive = UsageEvents.Event.SCREEN_NON_INTERACTIVE
    private val screenInteractive = UsageEvents.Event.SCREEN_INTERACTIVE
    private val keyguardShown = UsageEvents.Event.KEYGUARD_SHOWN
    private val keyguardHidden = UsageEvents.Event.KEYGUARD_HIDDEN

    @Before
    fun setup() {
        tracker = ForegroundTracker()
        timer = SessionTimer()
    }

    /**
     * Simulate one pass of `AppMonitorService.checkForegroundApp`. Matches production
     * logic: ask the tracker for the current foreground, then drive the session timer.
     */
    private fun tick(tickNow: Long, isOverlayShowing: Boolean = false) {
        val fg = tracker.current(tickNow)
        when {
            fg == null -> timer.onNotBlocked()
            fg !in blockedPackages -> timer.onNotBlocked()
            isOverlayShowing -> timer.onOverlayShown(tickNow)
            else -> {
                timer.onOverlayDismissed()
                timer.onBlockedForeground(fg, tickNow)
            }
        }
    }

    /**
     * Simulate the real Android event stream fired when the screen locks. The currently
     * resumed activity goes through onPause → onStop, emitting ACTIVITY_PAUSED then
     * ACTIVITY_STOPPED. The system fires SCREEN_NON_INTERACTIVE and KEYGUARD_SHOWN.
     * Finally, the ACTION_SCREEN_OFF broadcast arrives at our receiver and we freeze the
     * session timer + reset the cache.
     */
    private fun realisticScreenOff(pausedPkg: String, now: Long) {
        tracker.processEvent(paused, pausedPkg, now)
        tracker.processEvent(stopped, pausedPkg, now + 1)
        tracker.processEvent(screenNonInteractive, null, now + 2)
        tracker.processEvent(keyguardShown, null, now + 3)
        // ACTION_SCREEN_OFF broadcast path (production calls these from the receiver)
        timer.onScreenOff(now)
        tracker.reset()
    }

    private fun assertTrackerCurrentNull(now: Long) {
        assertNull(tracker.current(now))
    }

    /**
     * Simulate the real Android event stream when the user unlocks. The keyguard hides,
     * screen becomes interactive, and the target activity's onResume fires — emitting a
     * fresh ACTIVITY_RESUMED even if it's the same app the user was in before the lock.
     */
    private fun realisticScreenOn(resumePkg: String?, now: Long) {
        tracker.processEvent(keyguardHidden, null, now)
        tracker.processEvent(screenInteractive, null, now + 1)
        if (resumePkg != null) {
            tracker.processEvent(resumed, resumePkg, now + 2)
        }
    }

    // ---------- Scenario 1: Long continuous session in same blocked app ----------

    @Test
    fun `scenario 1 - long session in same blocked app keeps advancing`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)

        for (t in 1000..900_000 step 1000) {
            tick(t.toLong())
        }

        assertEquals("com.blocked.app", timer.trackedPackage)
        val sessionSec = timer.activeSessionMs(900_000) / 1000
        assertEquals(899L, sessionSec)
    }

    // ---------- Scenario 2: Switch to launcher ----------

    @Test
    fun `scenario 2 - switching to launcher clears tracking within one tick`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(2000)
        assertEquals("com.blocked.app", timer.trackedPackage)

        tracker.processEvent(paused, "com.blocked.app", 3000)
        tracker.processEvent(resumed, "com.android.launcher", 3100)
        tick(4000)

        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(4000))
    }

    // ---------- Scenario 3: Lock + unlock back into same app ----------

    @Test
    fun `scenario 3 - lock and unlock back into same app preserves session`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        realisticScreenOff("com.blocked.app", 5000)
        assertNull(tracker.current(8000))
        assertEquals(4000L, timer.activeSessionMs(8000))

        realisticScreenOn("com.blocked.app", 10000)
        assertEquals("com.blocked.app", tracker.current(10000))

        tick(10000)
        tick(12000)

        // 4000 accumulated + (12000 - 10000) = 6000
        assertEquals(6000L, timer.activeSessionMs(12000))
    }

    // ---------- Scenario 4: CORE BUG — lock + unlock to launcher must not resume ----------

    @Test
    fun `scenario 4 - lock and unlock to launcher does not resume timer`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        realisticScreenOff("com.blocked.app", 5000)
        realisticScreenOn("com.android.launcher", 10000)
        tick(11000)

        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(15000))

        for (t in 12000..60000 step 1000) {
            tick(t.toLong())
        }
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(60000))
    }

    // ---------- Scenario 5: Lock + unlock with no further events ----------

    @Test
    fun `scenario 5 - lock and unlock with no further events keeps timer dormant`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)

        realisticScreenOff("com.blocked.app", 5000)

        // User unlocks but no RESUMED event fires (sitting on lockscreen / home screen
        // without triggering a launcher activity event — rare but possible).
        realisticScreenOn(resumePkg = null, now = 10000)
        assertNull(tracker.current(10000))

        tick(11000)
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(15000))
    }

    // ---------- Scenario 6: Tracker self-heals from PAUSED without broadcast ----------

    @Test
    fun `scenario 6 - tracker self-heals on real lock event stream without broadcast`() {
        // Validates that even if our broadcast receiver is delayed or never fires, the
        // event stream alone is enough to clear the cache. This protects against a
        // hypothetical bug where the receiver unregisters or the coroutine is stuck.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals("com.blocked.app", timer.trackedPackage)

        // Screen-off event stream with NO broadcast reset.
        tracker.processEvent(paused, "com.blocked.app", 5000)
        tracker.processEvent(stopped, "com.blocked.app", 5001)
        tracker.processEvent(screenNonInteractive, null, 5002)
        tracker.processEvent(keyguardShown, null, 5003)

        // Tracker should report null because SCREEN_NON_INTERACTIVE triggers reset() and
        // there's been no new RESUMED since. Grace period is also irrelevant because
        // reset() cleared cachedPkg entirely.
        assertNull(tracker.current(6000))

        // Next tick drops the session.
        tick(6000)
        assertNull(timer.trackedPackage)
    }

    // ---------- Scenario 7: Switch between two blocked apps ----------

    @Test
    fun `scenario 7 - switching between two blocked apps resets to the new app`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        tracker.processEvent(paused, "com.blocked.app", 6000)
        tracker.processEvent(resumed, "com.blocked.other", 6100)
        tick(6200)
        tick(7000)

        assertEquals("com.blocked.other", timer.trackedPackage)
        // Fresh session for the new app starting at tick(6200); 800ms at t=7000.
        assertEquals(800L, timer.activeSessionMs(7000))
    }

    // ---------- Scenario 8: Phone call interruption ----------

    @Test
    fun `scenario 8 - phone call pauses session and resumes after`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        // Incoming call: telecom UI resumes, blocked app pauses.
        tracker.processEvent(resumed, "com.android.dialer", 6000)
        tracker.processEvent(paused, "com.blocked.app", 6100)
        tick(7000)
        assertNull(timer.trackedPackage)

        // Call ends.
        tracker.processEvent(paused, "com.android.dialer", 15000)
        tracker.processEvent(resumed, "com.blocked.app", 15100)
        tick(15200)
        tick(16000)

        assertEquals("com.blocked.app", timer.trackedPackage)
        assertEquals(800L, timer.activeSessionMs(16000))
    }

    // ---------- Scenario 9: Rotation inside blocked app ----------

    @Test
    fun `scenario 9 - rotation firing full lifecycle sequence continues session`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        // Rotation: paused → stopped → resumed on the same package. No intermediate tick.
        tracker.processEvent(paused, "com.blocked.app", 6000)
        tracker.processEvent(stopped, "com.blocked.app", 6001)
        tracker.processEvent(resumed, "com.blocked.app", 6100)
        tick(7000)

        assertEquals("com.blocked.app", timer.trackedPackage)
        // Session continues — SessionTimer's same-pkg branch is idempotent.
        assertEquals(6000L, timer.activeSessionMs(7000))
    }

    @Test
    fun `scenario 9b - rotation with intermediate tick within grace preserves session`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)

        // Rotation begins.
        tracker.processEvent(paused, "com.blocked.app", 6000)
        tracker.processEvent(stopped, "com.blocked.app", 6001)

        // Unlucky poll lands in the gap, but within the PAUSE_GRACE_MS window.
        tick(6050)
        assertEquals("com.blocked.app", timer.trackedPackage)

        // Rotation completes.
        tracker.processEvent(resumed, "com.blocked.app", 6100)
        tick(7000)

        assertEquals("com.blocked.app", timer.trackedPackage)
        // Session is continuous: 6000ms (1000 → 7000).
        assertEquals(6000L, timer.activeSessionMs(7000))
    }

    @Test
    fun `scenario 9c - rotation stuck beyond grace drops then re-arms`() {
        // Pathological case: the PAUSED → RESUMED gap somehow exceeds the grace window
        // (e.g., a frozen activity thread or a bug in the OS). Verify we drop the session
        // and re-arm cleanly on the next RESUMED, rather than silently keeping the old one.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)

        tracker.processEvent(paused, "com.blocked.app", 6000)
        tracker.processEvent(stopped, "com.blocked.app", 6001)

        // Poll lands well beyond the grace window.
        tick(7000)
        assertNull(timer.trackedPackage)

        // Eventual RESUMED.
        tracker.processEvent(resumed, "com.blocked.app", 8000)
        tick(8100)
        tick(9000)

        assertEquals("com.blocked.app", timer.trackedPackage)
        // Fresh session starting at tick(8100); 900ms at t=9000.
        assertEquals(900L, timer.activeSessionMs(9000))
    }

    // ---------- Scenario 11: RESUMED-before-PAUSED ordering race ----------

    @Test
    fun `scenario 11 - RESUMED-before-PAUSED ordering does not latch on stale state`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(2000)
        assertEquals("com.blocked.app", timer.trackedPackage)

        // Framework delivers events out of order (Google issuetracker 490300839).
        tracker.processEvent(resumed, "com.android.launcher", 3000)
        tracker.processEvent(paused, "com.blocked.app", 2500)
        tick(4000)

        // Launcher's resume (3000) wins over the blocked app's out-of-order pause (2500).
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(4000))
    }

    // ---------- Scenario 12a: Overlay shown, dismissed, user stays in app ----------

    @Test
    fun `scenario 12a - block overlay shown and dismissed freezes then resumes`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        assertEquals(4000L, timer.activeSessionMs(5000))

        tick(5000, isOverlayShowing = true)
        tick(10000, isOverlayShowing = true)
        assertEquals(4000L, timer.activeSessionMs(10000))

        tick(11000, isOverlayShowing = false)
        tick(13000, isOverlayShowing = false)
        assertEquals(6000L, timer.activeSessionMs(13000))
    }

    // ---------- Scenario 12b: Overlay + screen off clears state cleanly ----------

    @Test
    fun `scenario 12b - overlay plus screen off clears everything cleanly`() {
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(5000)
        tick(5000, isOverlayShowing = true)

        realisticScreenOff("com.blocked.app", 6000)
        realisticScreenOn("com.android.launcher", 10000)
        tick(11000)

        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(11000))
    }

    // ---------- Scenario 13: Multi-activity same-package navigation ----------

    @Test
    fun `scenario 13 - intra-app activity navigation does not drop session`() {
        // Simulates Gmail: inbox → email detail → reply. Each navigation fires
        // PAUSED(old activity) then RESUMED(new activity) on the same package, tens of
        // milliseconds apart. The production poll runs at ~1s cadence and will often land
        // in one of these gaps. Before the grace-period fix, the session counter dropped
        // to zero on every gap-hitting tick.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tick(2000)
        tick(3000)
        assertEquals(2000L, timer.activeSessionMs(3000))

        // First intra-app navigation at t=3000.
        tracker.processEvent(paused, "com.blocked.app", 3000)
        // Unlucky tick — poll lands between PAUSED and the next RESUMED.
        tick(3100)
        tracker.processEvent(resumed, "com.blocked.app", 3200)

        // Second intra-app navigation at t=4500.
        tracker.processEvent(paused, "com.blocked.app", 4500)
        tick(4600)  // again in the gap
        tracker.processEvent(resumed, "com.blocked.app", 4700)

        // Continue using the app normally.
        tick(6000)
        tick(8000)

        assertEquals("com.blocked.app", timer.trackedPackage)
        // Session is continuous from the first tick through t=8000.
        assertEquals(7000L, timer.activeSessionMs(8000))
    }

    @Test
    fun `scenario 13b - rapid intra-app taps do not reset session`() {
        // Simulates a user tapping through 10 email threads in quick succession. Each tap
        // fires PAUSED then RESUMED for the same package. Session must stay continuous.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)

        var eventTime = 2000L
        for (i in 0 until 10) {
            tracker.processEvent(paused, "com.blocked.app", eventTime)
            tick(eventTime + 50)  // tick in the gap
            tracker.processEvent(resumed, "com.blocked.app", eventTime + 100)
            eventTime += 500  // one tap every half second
        }

        tick(8000)
        assertEquals("com.blocked.app", timer.trackedPackage)
        // Full session from t=1000 to t=8000 = 7000ms.
        assertEquals(7000L, timer.activeSessionMs(8000))
    }

    // ---------- Scenario 14: Service restart mid-session ----------

    @Test
    fun `scenario 14 - service restart mid-session recovers cleanly`() {
        // User is actively in a blocked app. The service is killed (OOM, upgrade, etc.)
        // and restarted. The new instances of ForegroundTracker and SessionTimer start
        // empty; UsageStatsHelper does a 2h bootstrap query that finds the most recent
        // ACTIVITY_RESUMED and re-populates the tracker. The session counter restarts
        // from zero, but tracking resumes correctly.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        for (t in 1000..30_000 step 1000) {
            tick(t.toLong())
        }
        val preRestartSession = timer.activeSessionMs(30_000)
        assertEquals(29_000L, preRestartSession)

        // Service is killed → state in-memory state lost.
        tracker = ForegroundTracker()
        timer = SessionTimer()

        // UsageStatsHelper restart: a 2h bootstrap query replays the ACTIVITY_RESUMED
        // event that originally fired at t=1000 — it's still within the 2-hour window.
        tracker.processEvent(resumed, "com.blocked.app", 1000)

        // Simulate the first tick of the restarted service at t=30_500.
        tick(30_500)

        assertEquals("com.blocked.app", timer.trackedPackage)
        // Fresh session counter starts at the first post-restart tick.
        assertEquals(0L, timer.activeSessionMs(30_500))

        // Normal polling continues.
        tick(31_500)
        assertEquals(1000L, timer.activeSessionMs(31_500))
    }

    @Test
    fun `scenario 14b - service restart after user left blocked app does not resurrect`() {
        // User was in a blocked app, left it (home), the service is killed, then
        // restarted. The 2h bootstrap replays both events and must correctly conclude
        // that no blocked app is foreground.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tick(1000)
        tracker.processEvent(paused, "com.blocked.app", 5000)
        tracker.processEvent(resumed, "com.android.launcher", 5100)
        tick(6000)

        // Service killed.
        tracker = ForegroundTracker()
        timer = SessionTimer()

        // Bootstrap replays everything in the last 2h.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        tracker.processEvent(paused, "com.blocked.app", 5000)
        tracker.processEvent(resumed, "com.android.launcher", 5100)

        tick(30_000)
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(30_000))
    }

    // ---------- Regression guard: the original reported bug ----------

    @Test
    fun `regression - the original reported bug cannot happen`() {
        // Exact reproduction of the user's complaint.
        tracker.processEvent(resumed, "com.blocked.app", 1000)
        for (t in 1000..30_000 step 1000) {
            tick(t.toLong())
        }
        assertEquals(29_000L, timer.activeSessionMs(30_000))

        realisticScreenOff("com.blocked.app", 30_000)
        realisticScreenOn("com.android.launcher", 40_000)

        for (t in 41_000..640_000 step 1000) {
            tick(t.toLong())
        }

        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(640_000))
    }
}
