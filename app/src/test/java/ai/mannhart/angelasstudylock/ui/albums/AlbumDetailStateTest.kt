package ai.mannhart.angelasstudylock.ui.albums

import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.shared.FlagReasons
import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumDetailStateTest {

    private val new = Question(id = 1, questionText = "Q1", answerText = "A1")
    private val flagged = Question(
        id = 2, questionText = "Q2", answerText = "A2",
        studyStatus = StudyStatus.FLAGGED, isFlagged = true, flagReason = FlagReasons.MISTAKE
    )

    // What the screen starts with
    private val allFilters = StudyStatus.entries.filter { it != StudyStatus.FLAGGED }.toSet()

    @Test
    fun `flagged folder lists its questions whatever the filter`() {
        val state = AlbumDetailState(target = AlbumDetailTarget.Flagged(), questions = listOf(flagged))
        assertEquals(listOf(flagged), state.visibleQuestions(allFilters))
        assertEquals(listOf(flagged), state.visibleQuestions(emptySet()))
    }

    @Test
    fun `flagged questions are split into subfolders`() {
        val old = flagged.copy(id = 3, flagReason = "Duplicate question")
        val state = AlbumDetailState(target = AlbumDetailTarget.Flagged(), questions = listOf(flagged, old))
        assertEquals(
            listOf(0, 0, 1, 0, 1),
            state.flagFolders().map { it.second }
        )
        fun inFolder(folder: String) =
            state.copy(target = AlbumDetailTarget.Flagged(folder)).visibleQuestions(allFilters)
        assertEquals(listOf(flagged), inFolder(FlagReasons.MISTAKE))
        assertEquals(listOf(old), inFolder(FlagReasons.OTHER_FOLDER))
        assertEquals(emptyList<Question>(), inFolder("Question has no answer"))
    }

    @Test
    fun `other folders follow the filter`() {
        val state = AlbumDetailState(target = AlbumDetailTarget.Uncategorized, questions = listOf(new, flagged))
        assertEquals(listOf(new), state.visibleQuestions(allFilters))
        assertEquals(emptyList<Question>(), state.visibleQuestions(allFilters - StudyStatus.NEVER_ASKED))
    }
}
