package ai.mannhart.angelasstudylock.util

import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ForegroundTrackerTest {

    private lateinit var tracker: ForegroundTracker

    private val resumed = UsageEvents.Event.ACTIVITY_RESUMED
    private val paused = UsageEvents.Event.ACTIVITY_PAUSED
    private val stopped = UsageEvents.Event.ACTIVITY_STOPPED
    private val keyguardShown = UsageEvents.Event.KEYGUARD_SHOWN
    private val screenNonInteractive = UsageEvents.Event.SCREEN_NON_INTERACTIVE

    private val past = 0L
    private val wellPastGrace = 1_000_000L  // any query-now far in the future

    @Before
    fun setup() {
        tracker = ForegroundTracker()
    }

    @Test
    fun `empty tracker returns null`() {
        assertNull(tracker.current(wellPastGrace))
    }

    @Test
    fun `single RESUMED returns that package`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `RESUMED then PAUSED returns null after grace expires`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        // Query well past the grace window — cache should now be considered backgrounded.
        assertNull(tracker.current(2000 + ForegroundTracker.PAUSE_GRACE_MS + 1))
    }

    @Test
    fun `RESUMED A then RESUMED B returns B`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(resumed, "com.example.B", 2000)
        assertEquals("com.example.B", tracker.current(wellPastGrace))
    }

    @Test
    fun `RESUMED A PAUSED A RESUMED A returns A`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        tracker.processEvent(resumed, "com.example.A", 3000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `PAUSED for non-cached package does not clear cached`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.B", 2000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `regression - RESUMED-before-PAUSED ordering race`() {
        // Events arrive in stream order A-resume, B-resume, A-pause.
        // A's pause timestamp (1500) predates B's resume (2000), so B must remain foreground.
        // This is the Google issuetracker 490300839 case.
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(resumed, "com.example.B", 2000)
        tracker.processEvent(paused, "com.example.A", 1500)
        assertEquals("com.example.B", tracker.current(wellPastGrace))
    }

    @Test
    fun `out-of-order PAUSED predating RESUMED is ignored`() {
        tracker.processEvent(resumed, "com.example.A", 2000)
        tracker.processEvent(paused, "com.example.A", 1000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `KEYGUARD_SHOWN clears state`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(keyguardShown, null, 2000)
        assertNull(tracker.current(wellPastGrace))
    }

    @Test
    fun `SCREEN_NON_INTERACTIVE clears state`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(screenNonInteractive, null, 2000)
        assertNull(tracker.current(wellPastGrace))
    }

    @Test
    fun `KEYGUARD_SHOWN then RESUMED returns new package`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(keyguardShown, null, 2000)
        tracker.processEvent(resumed, "com.example.B", 3000)
        assertEquals("com.example.B", tracker.current(wellPastGrace))
    }

    @Test
    fun `reset clears state`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.reset()
        assertNull(tracker.current(wellPastGrace))
    }

    @Test
    fun `ACTIVITY_STOPPED is ignored and does not clear cached`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(stopped, "com.example.A", 2000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `unknown event type is ignored`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(999, "com.example.A", 2000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `RESUMED with null packageName is ignored`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(resumed, null, 2000)
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    @Test
    fun `long session returns same package after many no-op events`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        repeat(1000) { i ->
            tracker.processEvent(stopped, "com.example.other", 2000L + i)
        }
        assertEquals("com.example.A", tracker.current(wellPastGrace))
    }

    // ---------- Grace-period tests ----------

    @Test
    fun `grace period - query within grace window after PAUSED still returns package`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        // Query 100ms after pause — well within the grace window.
        assertEquals("com.example.A", tracker.current(2100))
    }

    @Test
    fun `grace period - query at grace boundary returns null`() {
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        // Exactly at the boundary — still counts as outside.
        assertNull(tracker.current(2000 + ForegroundTracker.PAUSE_GRACE_MS))
    }

    @Test
    fun `grace period - intra-app PAUSED RESUMED transition preserves cache`() {
        // Simulates Gmail inbox → email detail: PAUSED and RESUMED for the same package
        // fire tens of milliseconds apart. A query anywhere in that gap must keep seeing
        // the cached package.
        tracker.processEvent(resumed, "com.gmail", 1000)
        tracker.processEvent(paused, "com.gmail", 2000)
        // Poll fires in the middle of the gap, before the new activity's RESUMED arrives.
        assertEquals("com.gmail", tracker.current(2050))
        tracker.processEvent(resumed, "com.gmail", 2100)
        // Normal resume continues.
        assertEquals("com.gmail", tracker.current(3000))
    }

    @Test
    fun `grace period - SCREEN_NON_INTERACTIVE bypasses grace`() {
        // Screen turning off MUST clear immediately, not wait out the grace period.
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        tracker.processEvent(screenNonInteractive, null, 2050)
        // Query within the grace window after PAUSED, but reset() already cleared state.
        assertNull(tracker.current(2100))
    }

    @Test
    fun `grace period - app switch during grace still returns new package`() {
        // User switches to a new app while the previous app's PAUSED is still within grace.
        tracker.processEvent(resumed, "com.example.A", 1000)
        tracker.processEvent(paused, "com.example.A", 2000)
        tracker.processEvent(resumed, "com.example.B", 2100)
        // New RESUMED overrides the cache; grace for A no longer relevant.
        assertEquals("com.example.B", tracker.current(2200))
    }
}
