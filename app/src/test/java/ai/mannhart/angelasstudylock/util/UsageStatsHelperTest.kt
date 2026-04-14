package ai.mannhart.angelasstudylock.util

import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

/**
 * Tests for [UsageStatsHelper.computeUsageFromEvents] — the pure event-processing
 * logic extracted from `getBlockedUsageInWindow`.
 *
 * These are regression tests for the fix that replaced `queryAndAggregateUsageStats`
 * (which returned unscoped daily totals for hourly windows) with precise per-event
 * window clipping.
 */
class UsageStatsHelperTest {

    private val resumed = UsageEvents.Event.ACTIVITY_RESUMED
    private val paused = UsageEvents.Event.ACTIVITY_PAUSED

    private val blocked = setOf("com.blocked.app", "com.blocked.other")

    private fun event(type: Int, pkg: String, ts: Long) = Triple(type, pkg, ts)

    // --- Basic windowing ---

    @Test
    fun `empty events returns zero`() {
        val result = UsageStatsHelper.computeUsageFromEvents(emptyList(), blocked, 0)
        assertEquals(Duration.ZERO, result)
    }

    @Test
    fun `empty blocked list returns zero`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 5000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, emptySet(), 0)
        assertEquals(Duration.ZERO, result)
    }

    @Test
    fun `session fully inside window is counted`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 5000),
            event(paused, "com.blocked.app", 15000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(10000), result)
    }

    @Test
    fun `session spanning window start is clipped to window`() {
        // App resumed before window, paused inside window
        val events = listOf(
            event(resumed, "com.blocked.app", 50_000),  // before window
            event(paused, "com.blocked.app", 70_000)    // inside window
        )
        // Window starts at 60_000; only 60_000→70_000 should count = 10s
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 60_000)
        assertEquals(Duration.ofMillis(10_000), result)
    }

    @Test
    fun `session fully before window is not counted`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 5000)
        )
        // Window starts at 10_000; session ended at 5000, entirely before window
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 10_000)
        assertEquals(Duration.ZERO, result)
    }

    @Test
    fun `non-blocked package is ignored`() {
        val events = listOf(
            event(resumed, "com.allowed.app", 1000),
            event(paused, "com.allowed.app", 5000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ZERO, result)
    }

    // --- Multiple sessions and packages ---

    @Test
    fun `multiple sessions in same package are summed`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 3000),   // 2s
            event(resumed, "com.blocked.app", 5000),
            event(paused, "com.blocked.app", 8000)    // 3s
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(5000), result)
    }

    @Test
    fun `multiple blocked packages are aggregated`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 4000),     // 3s
            event(resumed, "com.blocked.other", 5000),
            event(paused, "com.blocked.other", 7000)    // 2s
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(5000), result)
    }

    @Test
    fun `blocked and non-blocked interleaved`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 3000),     // 2s counted
            event(resumed, "com.allowed.app", 3000),
            event(paused, "com.allowed.app", 6000),     // not counted
            event(resumed, "com.blocked.other", 6000),
            event(paused, "com.blocked.other", 9000)    // 3s counted
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(5000), result)
    }

    // --- In-progress sessions (still in foreground) ---

    @Test
    fun `in-progress session is NOT counted`() {
        // RESUMED without a matching PAUSED — app is still in foreground
        val events = listOf(
            event(resumed, "com.blocked.app", 1000)
            // no PAUSED
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ZERO, result)
    }

    @Test
    fun `completed session counted but trailing in-progress ignored`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 3000),   // 2s counted
            event(resumed, "com.blocked.app", 5000)   // still running — not counted
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(2000), result)
    }

    // --- PAUSED without RESUMED ---

    @Test
    fun `orphan PAUSED is ignored`() {
        val events = listOf(
            event(paused, "com.blocked.app", 5000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ZERO, result)
    }

    // --- Regression: the core bug this fix addresses ---

    @Test
    fun `regression - hourly window only counts events within the hour`() {
        // Simulates: user was on blocked app from 2:50-2:55 and 3:02-3:05.
        // Hourly window starts at 3:00. Only the second session should count.
        val hourStart = 180_000L  // 3:00
        val events = listOf(
            // Session in previous hour (2:50 - 2:55)
            event(resumed, "com.blocked.app", 170_000),
            event(paused, "com.blocked.app", 175_000),
            // Session in current hour (3:02 - 3:05)
            event(resumed, "com.blocked.app", 182_000),
            event(paused, "com.blocked.app", 185_000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, hourStart)
        // Only 3:02-3:05 = 3s should be counted
        assertEquals(Duration.ofMillis(3000), result)
    }

    @Test
    fun `regression - session spanning hour boundary is clipped`() {
        // User was on blocked app from 2:58 to 3:03.
        // Hourly window starts at 3:00. Only 3:00-3:03 should count.
        val hourStart = 180_000L
        val events = listOf(
            event(resumed, "com.blocked.app", 178_000),  // 2:58
            event(paused, "com.blocked.app", 183_000)    // 3:03
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, hourStart)
        // 3:00-3:03 = 3s
        assertEquals(Duration.ofMillis(3000), result)
    }

    @Test
    fun `regression - daily window resets at 3AM boundary`() {
        // Sessions from yesterday evening and today morning.
        // Daily window starts at 3:00 AM.
        val dayStart = 3 * 60 * 60 * 1000L  // 3:00 AM in ms
        val events = listOf(
            // Yesterday 11 PM - 11:30 PM (before 3 AM reset)
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 1_800_000),
            // Today 8 AM - 8:10 AM (after 3 AM reset)
            event(resumed, "com.blocked.app", 8 * 60 * 60 * 1000L),
            event(paused, "com.blocked.app", 8 * 60 * 60 * 1000L + 600_000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, dayStart)
        // Only 8:00-8:10 = 10min should count
        assertEquals(Duration.ofMillis(600_000), result)
    }

    // --- Edge cases ---

    @Test
    fun `session ending exactly at window start is not counted`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(paused, "com.blocked.app", 5000)
        )
        // Window starts exactly when session ends
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 5000)
        assertEquals(Duration.ZERO, result)
    }

    @Test
    fun `session starting exactly at window start is fully counted`() {
        val events = listOf(
            event(resumed, "com.blocked.app", 5000),
            event(paused, "com.blocked.app", 8000)
        )
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 5000)
        assertEquals(Duration.ofMillis(3000), result)
    }

    @Test
    fun `duplicate RESUMED uses latest timestamp`() {
        // Two RESUMED events without an intervening PAUSED — second overwrites first
        val events = listOf(
            event(resumed, "com.blocked.app", 1000),
            event(resumed, "com.blocked.app", 3000),
            event(paused, "com.blocked.app", 5000)
        )
        // Should count from second RESUMED: 3000→5000 = 2s
        val result = UsageStatsHelper.computeUsageFromEvents(events, blocked, 0)
        assertEquals(Duration.ofMillis(2000), result)
    }
}
