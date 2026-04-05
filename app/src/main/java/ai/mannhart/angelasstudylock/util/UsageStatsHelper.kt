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
        val events = usm.queryEvents(now - 5_000, now)
        val event = UsageEvents.Event()
        var lastForegroundPackage: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastForegroundPackage = event.packageName
            }
        }
        return lastForegroundPackage
    }

    fun getUsageForPackageToday(context: Context, packageName: String): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        // Reset at 03:00 as per requirements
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

    fun getTotalBlockedUsageToday(context: Context, blockedPackages: List<String>): Duration {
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
        var totalMs = 0L
        for (pkg in blockedPackages) {
            totalMs += stats[pkg]?.totalTimeInForeground ?: 0L
        }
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

    fun getTotalBlockedUsageThisHour(context: Context, blockedPackages: List<String>): Duration {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val hourStart = LocalDate.now().atTime(LocalTime.now().withMinute(0).withSecond(0).withNano(0))
        val startMillis = hourStart.atZone(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()

        val stats = usm.queryAndAggregateUsageStats(startMillis, now)
        var totalMs = 0L
        for (pkg in blockedPackages) {
            totalMs += stats[pkg]?.totalTimeInForeground ?: 0L
        }
        return Duration.ofMillis(totalMs)
    }
}
