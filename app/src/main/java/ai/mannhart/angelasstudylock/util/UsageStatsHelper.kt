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

        // Query events in the last 60 seconds, take the most recent ACTIVITY_RESUMED
        val events = usm.queryEvents(now - 60_000, now)
        val event = UsageEvents.Event()
        var foreground: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                foreground = event.packageName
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

    fun getUsageForPackageToday(context: Context, packageName: String): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val resetTime = LocalDate.now().atTime(LocalTime.of(3, 0))
        val startMillis = if (LocalTime.now().isBefore(LocalTime.of(3, 0))) {
            resetTime.minusDays(1).atZone(zone).toInstant().toEpochMilli()
        } else {
            resetTime.atZone(zone).toInstant().toEpochMilli()
        }
        val now = System.currentTimeMillis()

        val stats = usm.queryAndAggregateUsageStats(startMillis, now)
        val totalMs = stats[packageName]?.totalTimeInForeground ?: 0L
        return Duration.ofMillis(totalMs)
    }

    fun getUsageForPackageThisHour(context: Context, packageName: String): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val hourStart = LocalDate.now().atTime(LocalTime.now().withMinute(0).withSecond(0).withNano(0))
        val startMillis = hourStart.atZone(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()

        val stats = usm.queryAndAggregateUsageStats(startMillis, now)
        val totalMs = stats[packageName]?.totalTimeInForeground ?: 0L
        return Duration.ofMillis(totalMs)
    }
}
