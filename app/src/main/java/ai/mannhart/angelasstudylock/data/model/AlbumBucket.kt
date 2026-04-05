package ai.mannhart.angelasstudylock.data.model

enum class AlbumBucket(val displayName: String, val drawPriority: Int) {
    NEVER_ASKED("Never Asked", 2),
    WRONG("Wrong", 0),
    CORRECT_1("1x Correct", 1),
    CORRECT_2("2x Correct", 3),
    CORRECT_3_PLUS("3x+ Correct", 4),
    FLAGGED("Flagged", -1);

    fun nextOnCorrect(): AlbumBucket = when (this) {
        NEVER_ASKED -> CORRECT_1
        WRONG -> CORRECT_1
        CORRECT_1 -> CORRECT_2
        CORRECT_2 -> CORRECT_3_PLUS
        CORRECT_3_PLUS -> CORRECT_3_PLUS
        FLAGGED -> FLAGGED
    }

    companion object {
        fun onWrong(): AlbumBucket = WRONG
    }
}
