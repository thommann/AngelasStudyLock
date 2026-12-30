package ai.mannhart.angelasstudylock.ui.albums

import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumDetailStateTest {

    private val new = Question(id = 1, questionText = "Q1", answerText = "A1")
    private val flagged = Question(
        id = 2, questionText = "Q2", answerText = "A2",
        studyStatus = StudyStatus.FLAGGED, isFlagged = true
    )

    // What the screen starts with
    private val allFilters = StudyStatus.entries.filter { it != StudyStatus.FLAGGED }.toSet()

    @Test
    fun `flagged folder lists its questions whatever the filter`() {
        val state = AlbumDetailState(target = AlbumDetailTarget.Flagged, questions = listOf(flagged))
        assertEquals(listOf(flagged), state.visibleQuestions(allFilters))
        assertEquals(listOf(flagged), state.visibleQuestions(emptySet()))
    }

    @Test
    fun `other folders follow the filter`() {
        val state = AlbumDetailState(target = AlbumDetailTarget.Uncategorized, questions = listOf(new, flagged))
        assertEquals(listOf(new), state.visibleQuestions(allFilters))
        assertEquals(emptyList<Question>(), state.visibleQuestions(allFilters - StudyStatus.NEVER_ASKED))
    }
}
