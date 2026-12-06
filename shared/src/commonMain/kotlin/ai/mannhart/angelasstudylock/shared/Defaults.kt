@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Default settings and limits used by every platform. */
@JsExport
object Defaults {
    const val APP_NAME = "Angela's Study Lock"

    // Lock limits
    const val DAILY_LIMIT_MINUTES = 30
    const val HOURLY_LIMIT_MINUTES = 15
    const val MAX_LIMIT_MINUTES = 1440

    /** Hour of the day (local time) at which daily usage, earned minutes and streaks reset. */
    const val DAY_RESET_HOUR = 3

    // Rewards
    const val MINUTES_PER_CORRECT = 1
    const val STREAK_LENGTH = 10
    const val STREAK_BONUS = 10
    const val MIN_MINUTES_PER_CORRECT = 1
    const val MIN_STREAK_LENGTH = 2
    const val MIN_STREAK_BONUS = 1

    // Cooldowns before a question reappears
    const val WRONG_COOLDOWN_MINUTES = 5
    const val CORRECT_COOLDOWN_MINUTES = 10

    /** Short day names, index 0 = Monday (ISO day 1). */
    val dayNames: Array<String> = arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** Reasons offered when flagging a question. "Other" asks for free text. */
    val flagReasons: Array<String> = arrayOf(
        "Mistake in question/answer",
        "Wrong topic group",
        "Duplicate question",
        "Other"
    )
    const val FLAG_REASON_OTHER = "Other"
}
