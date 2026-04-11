package ai.mannhart.angelasstudylock.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionTimerTest {

    private lateinit var timer: SessionTimer

    @Before
    fun setup() {
        timer = SessionTimer()
    }

    @Test
    fun `initial state is empty`() {
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(1000))
    }

    @Test
    fun `session advances from onBlockedForeground`() {
        timer.onBlockedForeground("com.A", 1000)
        assertEquals("com.A", timer.trackedPackage)
        assertEquals(4000L, timer.activeSessionMs(5000))
    }

    @Test
    fun `repeated onBlockedForeground for same package is idempotent`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onBlockedForeground("com.A", 3000)
        timer.onBlockedForeground("com.A", 5000)
        assertEquals(4000L, timer.activeSessionMs(5000))
    }

    @Test
    fun `switching apps resets the session`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onBlockedForeground("com.B", 5000)
        assertEquals("com.B", timer.trackedPackage)
        assertEquals(1000L, timer.activeSessionMs(6000))
    }

    @Test
    fun `onNotBlocked clears the session`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onNotBlocked()
        assertNull(timer.trackedPackage)
        assertEquals(0L, timer.activeSessionMs(5000))
    }

    @Test
    fun `regression - screen off then unlock to launcher does not resume`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(5000)
        timer.onNotBlocked()
        assertEquals(0L, timer.activeSessionMs(10000))
        assertNull(timer.trackedPackage)
    }

    @Test
    fun `regression - screen off then unlock back into same app preserves session`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(5000)
        timer.onBlockedForeground("com.A", 10000)
        // 4000ms accumulated (1000 → 5000) + 2000ms new (10000 → 12000)
        assertEquals(6000L, timer.activeSessionMs(12000))
    }

    @Test
    fun `regression - screen off freezes timer`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(5000)
        assertEquals(4000L, timer.activeSessionMs(10000))
    }

    @Test
    fun `session only resumes via onBlockedForeground after screen off`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(5000)
        // Any number of activeSessionMs calls alone must not re-start trackedSinceMs.
        timer.activeSessionMs(7000)
        timer.activeSessionMs(8000)
        timer.activeSessionMs(9000)
        assertEquals(4000L, timer.activeSessionMs(10000))
    }

    @Test
    fun `overlay freeze stops advancing`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        assertEquals(4000L, timer.activeSessionMs(10000))
    }

    @Test
    fun `overlay dismiss re-arms on next onBlockedForeground`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        timer.onOverlayDismissed()
        timer.onBlockedForeground("com.A", 10000)
        // 4000ms accumulated + 2000ms new
        assertEquals(6000L, timer.activeSessionMs(12000))
    }

    @Test
    fun `overlay shown after screen off does not double count`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(3000)
        timer.onOverlayShown(5000)
        assertEquals(2000L, timer.activeSessionMs(10000))
    }

    @Test
    fun `onBlockedForeground after onNotBlocked starts fresh session`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onNotBlocked()
        timer.onBlockedForeground("com.A", 5000)
        assertEquals(2000L, timer.activeSessionMs(7000))
    }

    @Test
    fun `activeSessionMs never negative`() {
        timer.onBlockedForeground("com.A", 5000)
        // Query with a "now" earlier than the start — pathological but shouldn't underflow.
        assertTrue(timer.activeSessionMs(4000) >= 0L)
    }
}
