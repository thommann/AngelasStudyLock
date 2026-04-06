package ai.mannhart.angelasstudylock.data.model

enum class StudyStatus(val displayName: String, val drawPriority: Int) {
    NEVER_ASKED("Never Asked", 0),
    WRONG("Wrong", 1),
    CORRECT_ONCE("Correct Once", 2),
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
