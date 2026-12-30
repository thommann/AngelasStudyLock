@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Block schedule and limit rules. */
@JsExport
object LockRules {
    /**
     * Whether [nowSecondOfDay] lies inside the window start..end (inclusive). A window whose
     * end is not after its start spans midnight.
     */
    fun isInWindow(
        startHour: Int, startMinute: Int,
        endHour: Int, endMinute: Int,
        nowSecondOfDay: Int
    ): Boolean {
        val start = startHour * 3600 + startMinute * 60
        val end = endHour * 3600 + endMinute * 60
        return if (start < end) {
            nowSecondOfDay in start..end
        } else {
            nowSecondOfDay >= start || nowSecondOfDay <= end
        }
    }

    /** Human-readable reason shown on the block screen, or null when no limit is reached. */
    fun blockReason(usedMinutesToday: Int, dailyLimit: Int, usedMinutesThisHour: Int, hourlyLimit: Int): String? {
        val daily = usedMinutesToday >= dailyLimit
        val hourly = usedMinutesThisHour >= hourlyLimit
        return when {
            hourly && daily -> "Hourly and daily limits reached"
            hourly -> "Hourly limit reached: ${usedMinutesThisHour}m / ${hourlyLimit}m"
            daily -> "Daily limit reached: ${usedMinutesToday}m / ${dailyLimit}m"
            else -> null
        }
    }

    /** Whether blocked apps are locked: always by schedule, by a limit only without earned time. */
    fun isLocked(
        inBlockWindow: Boolean, earnedMinutes: Int,
        usedMinutesToday: Int, dailyLimit: Int,
        usedMinutesThisHour: Int, hourlyLimit: Int
    ): Boolean = inBlockWindow ||
        (earnedMinutes <= 0 && blockReason(usedMinutesToday, dailyLimit, usedMinutesThisHour, hourlyLimit) != null)

    const val SCHEDULE_BLOCK_REASON = "Blocked by schedule"

    /** "HH:MM" for display. */
    fun formatTime(hour: Int, minute: Int): String =
        hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
}

/** Albums are hierarchical through "::" in their names, e.g. "Science::Math". */
@JsExport
object AlbumPaths {
    const val SEPARATOR = "::"

    fun leafName(name: String): String = name.split(SEPARATOR).last().trim()

    fun depth(name: String): Int = name.split(SEPARATOR).size - 1

    fun isDescendant(candidate: String, ancestor: String): Boolean =
        candidate.startsWith(ancestor + SEPARATOR)

    /** All album paths needed for [names], parents included, sorted. */
    fun withParents(names: Array<String>): Array<String> {
        val all = mutableSetOf<String>()
        for (name in names) {
            val parts = name.split(SEPARATOR)
            for (i in parts.indices) all.add(parts.take(i + 1).joinToString(SEPARATOR))
        }
        return all.sorted().toTypedArray()
    }
}
