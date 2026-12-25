package ai.mannhart.angelasstudylock.util

import ai.mannhart.angelasstudylock.util.UsageStatsHelper.ActivityEvent
import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PipTrackerTest {

    private val resumed = UsageEvents.Event.ACTIVITY_RESUMED
    private val paused = UsageEvents.Event.ACTIVITY_PAUSED
    private val stopped = UsageEvents.Event.ACTIVITY_STOPPED
    private val screenOff = UsageEvents.Event.SCREEN_NON_INTERACTIVE

    private val netflix = "com.netflix"
    private val launcher = "com.launcher"
    private val blocked = setOf(netflix, "com.youtube")

    private val tracker = PipTracker()

    private fun feed(type: Int, pkg: String, cls: String, ts: Long) =
        tracker.processEvent(type, pkg, cls, ts)

    private fun enterPip() {
        feed(resumed, netflix, "Player", 1_000)
        feed(paused, netflix, "Player", 10_000)
        feed(resumed, launcher, "Home", 10_100)
    }

    private fun currentPkg(now: Long) = tracker.current(blocked, now)?.packageName

    @Test
    fun `paused but not stopped app is in PiP after grace`() {
        enterPip()
        assertNull(currentPkg(12_000))
        assertEquals(PipTracker.Pip(netflix, 10_000), tracker.current(blocked, 13_000))
        assertEquals(netflix, currentPkg(10_000_000))
    }

    @Test
    fun `backgrounded or closed app is not in PiP`() {
        enterPip()
        feed(stopped, netflix, "Player", 10_500)
        assertNull(currentPkg(60_000))
    }

    @Test
    fun `app expanded from PiP is not in PiP`() {
        enterPip()
        feed(resumed, netflix, "Player", 20_000)
        assertNull(currentPkg(60_000))
    }

    @Test
    fun `navigation inside an app is not PiP`() {
        feed(resumed, netflix, "Browse", 1_000)
        feed(paused, netflix, "Browse", 2_000)
        feed(resumed, netflix, "Player", 2_050)
        assertNull(currentPkg(60_000))
        feed(stopped, netflix, "Browse", 2_500)
        feed(paused, netflix, "Player", 70_000)
        assertEquals(netflix, currentPkg(80_000))
    }

    @Test
    fun `other apps are ignored`() {
        feed(paused, "com.maps", "Main", 1_000)
        assertNull(currentPkg(60_000))
    }

    @Test
    fun `screen off clears and reprocessed events are harmless`() {
        enterPip()
        enterPip()
        assertEquals(PipTracker.Pip(netflix, 10_000), tracker.current(blocked, 13_000))
        feed(screenOff, "android", "", 14_000)
        assertNull(currentPkg(60_000))
    }

    // ---------- Usage accounting ----------

    private fun usage(windowStart: Long, vararg events: ActivityEvent) =
        UsageStatsHelper.computePipUsageFromEvents(events.toList(), blocked, windowStart).toMillis()

    private fun e(type: Int, pkg: String, ts: Long) = ActivityEvent(type, pkg, "A", ts)

    @Test
    fun `completed PiP time is counted and clipped to the window`() {
        val events = arrayOf(
            e(resumed, netflix, 1_000), e(paused, netflix, 10_000),
            e(resumed, launcher, 10_100), e(stopped, netflix, 70_000)
        )
        assertEquals(60_000, usage(0, *events))
        assertEquals(20_000, usage(50_000, *events))
        assertEquals(0, usage(80_000, *events))
    }

    @Test
    fun `PiP ends when expanded or screen turns off`() {
        assertEquals(10_000, usage(0, e(paused, netflix, 10_000), e(resumed, netflix, 20_000)))
        assertEquals(10_000, usage(0, e(paused, netflix, 10_000), e(screenOff, "android", 20_000)))
    }

    @Test
    fun `normal backgrounding and open PiP are not counted`() {
        assertEquals(0, usage(0, e(paused, netflix, 10_000), e(stopped, netflix, 11_000)))
        assertEquals(0, usage(0, e(paused, netflix, 10_000), e(resumed, launcher, 90_000)))
    }

    @Test
    fun `PiP time under another blocked app is not counted twice`() {
        assertEquals(
            10_000,
            usage(
                0,
                e(resumed, netflix, 1_000), e(paused, netflix, 10_000),
                e(resumed, "com.youtube", 20_000), e(paused, "com.youtube", 50_000),
                e(stopped, "com.youtube", 50_500), e(stopped, netflix, 51_000)
            )
        )
    }
}
