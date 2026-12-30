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
}

/** Reasons for flagging a question. Each one is a subfolder of the Flagged folder. */
@JsExport
object FlagReasons {
    const val MISTAKE = "Question may contain a mistake"

    /** Can be described in the user's own words, which are then stored as the reason. */
    const val OTHER = "Other"

    val all: Array<String> = arrayOf(
        "Question has no answer",
        "Question from another semester",
        MISTAKE,
        "Question is incomplete",
        OTHER
    )

    /** The subfolder for a question flagged with [reason]. */
    fun folder(reason: String?): String = when (reason) {
        in all -> reason!!
        "Mistake in question/answer" -> MISTAKE // the name before there were subfolders
        else -> OTHER
    }

    /** The reason to store for the chosen one, with an optional [description] for "Other". */
    fun withDescription(reason: String, description: String): String =
        if (reason == OTHER) description.trim().ifEmpty { OTHER } else reason
}
