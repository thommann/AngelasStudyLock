package ai.mannhart.angelasstudylock.util

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.Duration

object UsageStatsHelper {

    fun getCurrentForegroundPackage(context: Context): String? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()

        // Query events in the last 10 minutes so we catch the ACTIVITY_RESUMED event
        // even when the user stays in the same app for a long time (the event fires once
        // on launch and would slide out of a short window).  Track ACTIVITY_PAUSED too
        // so we know when an app is no longer in the foreground.
        val events = usm.queryEvents(now - 600_000, now)
        val event = UsageEvents.Event()
        var foreground: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> foreground = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    if (event.packageName == foreground) foreground = null
                }
            }
        }
        if (foreground != null) return foreground

        // Fallback: queryUsageStats sorted by most recently used
        val stats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_BEST,
            now - 60_000,
            now
        )
        return stats?.maxByOrNull { it.lastTimeUsed }?.packageName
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
