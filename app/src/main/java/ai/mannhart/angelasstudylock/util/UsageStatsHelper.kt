package ai.mannhart.angelasstudylock.util

import ai.mannhart.angelasstudylock.shared.Defaults
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object UsageStatsHelper {

    private val tracker = ForegroundTracker()

    @Volatile
    private var lastQueryEndMs: Long = 0L

    // Bootstrap window on cold start / after reset. 2h is wide enough to catch any session
    // currently in progress without being wasteful.
    private const val BOOTSTRAP_LOOKBACK_MS = 2L * 60L * 60L * 1000L

    // Small overlap on incremental queries so we don't drop events on the boundary.
    private const val INCREMENTAL_OVERLAP_MS = 1000L

    @Synchronized
    fun getCurrentForegroundPackage(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()

        val from = if (lastQueryEndMs == 0L) now - BOOTSTRAP_LOOKBACK_MS
                   else (lastQueryEndMs - INCREMENTAL_OVERLAP_MS).coerceAtLeast(0L)

        val events = usm.queryEvents(from, now)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            tracker.processEvent(event.eventType, event.packageName, event.timeStamp)
        }
        lastQueryEndMs = now
        return tracker.current(now)
    }

    /**
     * Clears the cached foreground state. The next `getCurrentForegroundPackage` call will
     * only consider events that fire AFTER this reset — so a cache cleared on screen-off
     * won't re-bootstrap from pre-lock events.
     */
    @Synchronized
    fun resetForegroundCache() {
        tracker.reset()
        lastQueryEndMs = System.currentTimeMillis()
    }

    fun getTodayStartMillis(): Long {
        val zone = ZoneId.systemDefault()
        val resetTime = LocalDate.now().atTime(LocalTime.of(Defaults.DAY_RESET_HOUR, 0))
        return if (LocalTime.now().isBefore(LocalTime.of(Defaults.DAY_RESET_HOUR, 0))) {
            resetTime.minusDays(1).atZone(zone).toInstant().toEpochMilli()
        } else {
            resetTime.atZone(zone).toInstant().toEpochMilli()
        }
    }

    fun getHourStartMillis(): Long {
        val zone = ZoneId.systemDefault()
        val hourStart = LocalDate.now().atTime(LocalTime.now().withMinute(0).withSecond(0).withNano(0))
        return hourStart.atZone(zone).toInstant().toEpochMilli()
    }

    fun getTotalBlockedUsageToday(context: Context, blockedPackages: List<String>): Duration {
        return getBlockedUsageInWindow(context, blockedPackages, getTodayStartMillis())
    }

    fun getTotalBlockedUsageThisHour(context: Context, blockedPackages: List<String>): Duration {
        return getBlockedUsageInWindow(context, blockedPackages, getHourStartMillis())
    }

    /**
     * Compute total foreground time for [blockedPackages] within the window
     * [windowStartMs, now] by iterating raw usage events.
     *
     * `queryAndAggregateUsageStats` returns `totalTimeInForeground` from whichever
     * stats-interval bucket best fits the query range (usually DAILY). That value is
     * NOT clipped to the query window, so an hourly query returns the whole day's
     * foreground time — breaking hourly resets entirely. This method replaces it with
     * precise per-event accounting.
     *
     * Only completed sessions (RESUMED→PAUSED pairs) are counted. Still-in-foreground
     * sessions are intentionally excluded because [ai.mannhart.angelasstudylock.service.SessionTimer]
     * handles the real-time in-progress projection separately.
     */
    private fun getBlockedUsageInWindow(
        context: Context,
        blockedPackages: List<String>,
        windowStartMs: Long
    ): Duration {
        if (blockedPackages.isEmpty()) return Duration.ZERO

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val blockedSet = blockedPackages.toSet()

        // Look back before the window to catch sessions already in progress at window start.
        // A session that started more than 2 hours before the window boundary will miss its
        // RESUMED event and won't be counted. This is acceptable because the app's limits are
        // hourly/daily, so sessions that long are already well past any blocking threshold.
        val queryStartMs = (windowStartMs - 2L * 60L * 60L * 1000L).coerceAtLeast(0L)
        val events = usm.queryEvents(queryStartMs, now)
        val event = UsageEvents.Event()

        val rawEvents = mutableListOf<Triple<Int, String, Long>>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            rawEvents.add(Triple(event.eventType, pkg, event.timeStamp))
        }

        return computeUsageFromEvents(rawEvents, blockedSet, windowStartMs)
    }

    /**
     * Pure computation: given a list of (eventType, packageName, timestamp) triples,
     * compute total foreground time for [blockedPackages] within [windowStartMs, ∞).
     *
     * Extracted from [getBlockedUsageInWindow] so the clipping logic is unit-testable
     * without Android framework dependencies.
     */
    internal fun computeUsageFromEvents(
        events: List<Triple<Int, String, Long>>,
        blockedPackages: Set<String>,
        windowStartMs: Long
    ): Duration {
        val foregroundSince = mutableMapOf<String, Long>()
        var totalMs = 0L

        for ((eventType, pkg, timestamp) in events) {
            if (pkg !in blockedPackages) continue

            when (eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    foregroundSince[pkg] = timestamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val resumedAt = foregroundSince.remove(pkg) ?: continue
                    if (timestamp > windowStartMs) {
                        val clippedStart = resumedAt.coerceAtLeast(windowStartMs)
                        totalMs += timestamp - clippedStart
                    }
                }
            }
        }

        // Still-in-foreground sessions are NOT counted here — SessionTimer provides
        // the real-time active-session projection.

        return Duration.ofMillis(totalMs)
    }
}
