package ai.mannhart.angelasstudylock.util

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

    private fun getTodayStartMillis(): Long {
        val zone = ZoneId.systemDefault()
        val resetTime = LocalDate.now().atTime(LocalTime.of(3, 0))
        return if (LocalTime.now().isBefore(LocalTime.of(3, 0))) {
            resetTime.minusDays(1).atZone(zone).toInstant().toEpochMilli()
        } else {
            resetTime.atZone(zone).toInstant().toEpochMilli()
        }
    }

    private fun getHourStartMillis(): Long {
        val zone = ZoneId.systemDefault()
        val hourStart = LocalDate.now().atTime(LocalTime.now().withMinute(0).withSecond(0).withNano(0))
        return hourStart.atZone(zone).toInstant().toEpochMilli()
    }

    fun getTotalBlockedUsageToday(context: Context, blockedPackages: List<String>): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = usm.queryAndAggregateUsageStats(getTodayStartMillis(), System.currentTimeMillis())
        var totalMs = 0L
        for (pkg in blockedPackages) {
            totalMs += stats[pkg]?.totalTimeInForeground ?: 0L
        }
        return Duration.ofMillis(totalMs)
    }

    fun getTotalBlockedUsageThisHour(context: Context, blockedPackages: List<String>): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = usm.queryAndAggregateUsageStats(getHourStartMillis(), System.currentTimeMillis())
        var totalMs = 0L
        for (pkg in blockedPackages) {
            totalMs += stats[pkg]?.totalTimeInForeground ?: 0L
        }
        return Duration.ofMillis(totalMs)
    }
}
