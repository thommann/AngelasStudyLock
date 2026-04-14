package ai.mannhart.angelasstudylock.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // --- sessionStartMs tracking ---

    @Test
    fun `sessionStartMs is set on onBlockedForeground`() {
        assertEquals(0L, timer.sessionStartMs)
        timer.onBlockedForeground("com.A", 1000)
        assertEquals(1000L, timer.sessionStartMs)
    }

    @Test
    fun `sessionStartMs does not change on repeated calls for same package`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onBlockedForeground("com.A", 5000)
        assertEquals(1000L, timer.sessionStartMs)
    }

    @Test
    fun `sessionStartMs resets on package switch`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onBlockedForeground("com.B", 5000)
        assertEquals(5000L, timer.sessionStartMs)
    }

    @Test
    fun `sessionStartMs clears on onNotBlocked`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onNotBlocked()
        assertEquals(0L, timer.sessionStartMs)
    }

    @Test
    fun `sessionStartMs survives screen off`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onScreenOff(5000)
        assertEquals(1000L, timer.sessionStartMs)
    }

    @Test
    fun `sessionStartMs survives overlay shown`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        assertEquals(1000L, timer.sessionStartMs)
    }

    // --- lastFreezeMs and isFrozen tracking ---

    @Test
    fun `isFrozen is false initially`() {
        assertFalse(timer.isFrozen)
        assertEquals(0L, timer.lastFreezeMs)
    }

    @Test
    fun `overlay shown sets isFrozen and lastFreezeMs`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        assertTrue(timer.isFrozen)
        assertEquals(5000L, timer.lastFreezeMs)
    }

    @Test
    fun `overlay dismissed clears isFrozen but preserves lastFreezeMs`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        timer.onOverlayDismissed()
        assertFalse(timer.isFrozen)
        assertEquals(5000L, timer.lastFreezeMs)
    }

    @Test
    fun `onNotBlocked clears isFrozen and lastFreezeMs`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        timer.onNotBlocked()
        assertFalse(timer.isFrozen)
        assertEquals(0L, timer.lastFreezeMs)
    }

    @Test
    fun `package switch clears lastFreezeMs`() {
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)
        timer.onBlockedForeground("com.B", 8000)
        assertFalse(timer.isFrozen)
        assertEquals(0L, timer.lastFreezeMs)
    }

    // --- activeSessionMsInWindow ---

    @Test
    fun `inWindow returns 0 when no session`() {
        assertEquals(0L, timer.activeSessionMsInWindow(0, 5000))
    }

    @Test
    fun `inWindow returns full value when session started inside window`() {
        // Session: 5000..10000 (5s), window starts at 3000
        timer.onBlockedForeground("com.A", 5000)
        assertEquals(5000L, timer.activeSessionMsInWindow(3000, 10000))
    }

    @Test
    fun `inWindow clips running session to window start`() {
        // Session started at 2:50 (170_000ms), window start at 3:00 (180_000ms), now at 3:05 (185_000ms)
        timer.onBlockedForeground("com.A", 170_000)
        // Full session = 15000ms, but only 5000ms falls in the window
        assertEquals(5000L, timer.activeSessionMsInWindow(180_000, 185_000))
    }

    @Test
    fun `inWindow returns 0 when frozen before window start`() {
        // Session at 2:50, frozen at 2:55 (175_000), window starts at 3:00 (180_000)
        timer.onBlockedForeground("com.A", 170_000)
        timer.onOverlayShown(175_000)
        assertEquals(0L, timer.activeSessionMsInWindow(180_000, 185_000))
    }

    @Test
    fun `inWindow clips frozen session to window start`() {
        // Session at 2:50 (170_000), window at 3:00 (180_000), frozen at 3:02 (182_000)
        timer.onBlockedForeground("com.A", 170_000)
        timer.onOverlayShown(182_000)
        // Frozen at 182_000, window starts at 180_000: 2000ms in window, capped by total (12000ms)
        assertEquals(2000L, timer.activeSessionMsInWindow(180_000, 185_000))
    }

    @Test
    fun `inWindow with screen off then resume clips to window`() {
        // Session at 2:50 (170_000), screen off at 2:58 (178_000), back at 3:02 (182_000)
        // Window starts at 3:00 (180_000), now at 3:05 (185_000)
        timer.onBlockedForeground("com.A", 170_000)
        timer.onScreenOff(178_000)
        timer.onBlockedForeground("com.A", 182_000)
        // activeSessionMs = 8000 (accumulated) + 3000 (running) = 11000
        assertEquals(11_000L, timer.activeSessionMs(185_000))
        // Segment (170k,178k) is before window. Running segment (182k,185k) = 3s in window.
        assertEquals(3000L, timer.activeSessionMsInWindow(180_000, 185_000))
    }

    @Test
    fun `inWindow returns full session when window predates session`() {
        timer.onBlockedForeground("com.A", 5000)
        // Window starts at 1000, which is before session start — use full value
        assertEquals(5000L, timer.activeSessionMsInWindow(1000, 10000))
    }

    @Test
    fun `inWindow never returns negative`() {
        timer.onBlockedForeground("com.A", 5000)
        // Pathological: now before window start
        assertTrue(timer.activeSessionMsInWindow(10000, 4000) >= 0L)
    }

    // --- Edge cases: multiple freeze/unfreeze cycles ---

    @Test
    fun `inWindow with multiple freeze-unfreeze cycles sums segment overlaps`() {
        // Session at 1000, overlay shown at 3000, dismissed, resumed at 5000,
        // overlay shown again at 7000. Window starts at 2000.
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(3000)     // segment (1000,3000), accumulated = 2000
        timer.onOverlayDismissed()
        timer.onBlockedForeground("com.A", 5000) // resumes tracking
        timer.onOverlayShown(7000)     // segment (5000,7000), accumulated = 4000

        assertEquals(4000L, timer.activeSessionMs(10000))
        // Segment (1000,3000) clipped to [2000,∞) → 1000ms
        // Segment (5000,7000) fully in window → 2000ms
        // Total in window = 3000ms
        assertEquals(3000L, timer.activeSessionMsInWindow(2000, 10000))
    }

    @Test
    fun `inWindow with freeze at exact window boundary returns 0`() {
        // Session at 1000, frozen at exactly 5000. Window starts at 5000.
        timer.onBlockedForeground("com.A", 1000)
        timer.onOverlayShown(5000)

        assertEquals(4000L, timer.activeSessionMs(8000))
        // lastFreezeMs (5000) <= windowStartMs (5000) → 0
        assertEquals(0L, timer.activeSessionMsInWindow(5000, 8000))
    }

    @Test
    fun `inWindow with session start at exact window boundary`() {
        // Session starts exactly at window start
        timer.onBlockedForeground("com.A", 5000)
        assertEquals(3000L, timer.activeSessionMsInWindow(5000, 8000))
    }

    @Test
    fun `inWindow excludes screen-off gap that falls within window`() {
        // Regression: screen-off gap within the window must not be counted as active time.
        // Session at 2:50 (170k), screen off at 2:56 (176k), back at 3:03 (183k).
        // Window starts at 3:00 (180k), now at 3:05 (185k).
        // Active segments: [170k,176k] (before window) and [183k,185k] (in window).
        // Only 2s should count, not 5s (which is now - windowStart).
        timer.onBlockedForeground("com.A", 170_000)
        timer.onScreenOff(176_000)    // segment (170k, 176k), accumulated = 6000
        timer.onBlockedForeground("com.A", 183_000) // resumes tracking
        // activeSessionMs = 6000 + (185000 - 183000) = 8000
        assertEquals(8000L, timer.activeSessionMs(185_000))
        // Only the running segment (183k-185k) falls in window [180k,∞) → 2000ms
        assertEquals(2000L, timer.activeSessionMsInWindow(180_000, 185_000))
    }

    @Test
    fun `inWindow with screen-off gap partially spanning window boundary`() {
        // Session at 2:50 (170k), screen off at 3:02 (182k), back at 3:04 (184k).
        // Window starts at 3:00 (180k), now at 3:06 (186k).
        // Segment (170k,182k) contributes 2s in window (180k-182k).
        // Running segment (184k,186k) contributes 2s.
        // Total in window = 4s.
        timer.onBlockedForeground("com.A", 170_000)
        timer.onScreenOff(182_000)
        timer.onBlockedForeground("com.A", 184_000)
        assertEquals(14_000L, timer.activeSessionMs(186_000))
        assertEquals(4000L, timer.activeSessionMsInWindow(180_000, 186_000))
    }
}
