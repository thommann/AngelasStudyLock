@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.data.model

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Learning state of a question. Shared by the Android app (Room column) and the web app. */
@JsExport
enum class StudyStatus(val displayName: String, val drawPriority: Int) {
    NEVER_ASKED("New", 0),
    WRONG("Wrong", 1),
    CORRECT_ONCE("Correct", 2),
    MASTERED("Mastered", 3),
    FLAGGED("Flagged", 4);

    fun nextOnCorrect(): StudyStatus = when (this) {
        NEVER_ASKED -> CORRECT_ONCE
        WRONG -> CORRECT_ONCE
        CORRECT_ONCE -> MASTERED
        MASTERED -> MASTERED
        FLAGGED -> FLAGGED
    }

    companion object {
        fun onWrong(): StudyStatus = WRONG
    }
}
