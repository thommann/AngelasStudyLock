@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import ai.mannhart.angelasstudylock.data.model.StudyStatus
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Which question is asked next, and when a question may reappear. */
@JsExport
object StudyRules {
    /** Statuses in the order they are drawn from: new questions first, mastered last. */
    val priorityStatuses: Array<StudyStatus> = arrayOf(
        StudyStatus.NEVER_ASKED,
        StudyStatus.WRONG,
        StudyStatus.CORRECT_ONCE,
        StudyStatus.MASTERED
    )

    /** Minutes a question in [status] waits after being answered before it can be asked again. */
    fun cooldownMinutes(status: StudyStatus, wrongCooldownMinutes: Int, correctCooldownMinutes: Int): Int =
        if (status == StudyStatus.WRONG) wrongCooldownMinutes else correctCooldownMinutes

    /**
     * Whether a question can be asked now. Timestamps are epoch milliseconds (Double so the
     * function is callable from JavaScript); [lastAnsweredAtMs] is null for never-answered questions.
     */
    fun isOffCooldown(
        status: StudyStatus,
        lastAnsweredAtMs: Double?,
        nowMs: Double,
        wrongCooldownMinutes: Int,
        correctCooldownMinutes: Int
    ): Boolean {
        if (lastAnsweredAtMs == null) return true
        val cooldownMs = cooldownMinutes(status, wrongCooldownMinutes, correctCooldownMinutes) * 60_000.0
        return lastAnsweredAtMs < nowMs - cooldownMs
    }

    /** Whether a question counts as studyable (i.e. not flagged). */
    fun isStudyable(status: StudyStatus, isFlagged: Boolean): Boolean =
        !isFlagged && status != StudyStatus.FLAGGED
}

/** How many minutes of screen time a correct answer earns. */
@JsExport
object Rewards {
    /**
     * Minutes earned for a correct answer when the streak before it was [currentStreak]:
     * [minutesPerCorrect], plus [streakBonus] every time the streak reaches a multiple of [streakLength].
     */
    fun minutesForCorrect(currentStreak: Int, minutesPerCorrect: Int, streakLength: Int, streakBonus: Int): Int {
        val newStreak = currentStreak + 1
        return if (streakLength > 0 && newStreak % streakLength == 0) minutesPerCorrect + streakBonus
        else minutesPerCorrect
    }

    fun clampMinutesPerCorrect(value: Int): Int = value.coerceAtLeast(Defaults.MIN_MINUTES_PER_CORRECT)
    fun clampStreakLength(value: Int): Int = value.coerceAtLeast(Defaults.MIN_STREAK_LENGTH)
    fun clampStreakBonus(value: Int): Int = value.coerceAtLeast(Defaults.MIN_STREAK_BONUS)
    fun clampCooldown(value: Int): Int = value.coerceAtLeast(0)
    fun clampLimit(value: Int): Int = value.coerceIn(0, Defaults.MAX_LIMIT_MINUTES)
}
