package ai.mannhart.angelasstudylock.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionTest {

    @Test
    fun `default question has NEVER_ASKED status`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertEquals(StudyStatus.NEVER_ASKED, q.studyStatus)
    }

    @Test
    fun `default question is not flagged`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertFalse(q.isFlagged)
        assertNull(q.flagReason)
        assertNull(q.previousStatus)
    }

    @Test
    fun `default question has zero correct count`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertEquals(0, q.correctCount)
    }

    @Test
    fun `flagging preserves previous status`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            studyStatus = StudyStatus.CORRECT_ONCE
        )
        val flagged = q.copy(
            isFlagged = true,
            flagReason = "Duplicate",
            previousStatus = q.studyStatus,
            studyStatus = StudyStatus.FLAGGED
        )
        assertTrue(flagged.isFlagged)
        assertEquals(StudyStatus.FLAGGED, flagged.studyStatus)
        assertEquals(StudyStatus.CORRECT_ONCE, flagged.previousStatus)
    }

    @Test
    fun `unflagging restores previous status`() {
        val flagged = Question(
            questionText = "What?",
            answerText = "That",
            studyStatus = StudyStatus.FLAGGED,
            isFlagged = true,
            flagReason = "Duplicate",
            previousStatus = StudyStatus.CORRECT_ONCE
        )
        val restored = flagged.copy(
            isFlagged = false,
            flagReason = null,
            studyStatus = flagged.previousStatus ?: StudyStatus.NEVER_ASKED,
            previousStatus = null
        )
        assertFalse(restored.isFlagged)
        assertEquals(StudyStatus.CORRECT_ONCE, restored.studyStatus)
        assertNull(restored.previousStatus)
    }

    @Test
    fun `unflagging with null previousStatus defaults to NEVER_ASKED`() {
        val flagged = Question(
            questionText = "What?",
            answerText = "That",
            studyStatus = StudyStatus.FLAGGED,
            isFlagged = true,
            previousStatus = null
        )
        val restored = flagged.copy(
            isFlagged = false,
            studyStatus = flagged.previousStatus ?: StudyStatus.NEVER_ASKED
        )
        assertEquals(StudyStatus.NEVER_ASKED, restored.studyStatus)
    }

    @Test
    fun `marking correct increments count and advances status`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            studyStatus = StudyStatus.NEVER_ASKED,
            correctCount = 0
        )
        val updated = q.copy(
            studyStatus = q.studyStatus.nextOnCorrect(),
            correctCount = q.correctCount + 1
        )
        assertEquals(StudyStatus.CORRECT_ONCE, updated.studyStatus)
        assertEquals(1, updated.correctCount)
    }

    @Test
    fun `marking wrong resets count and moves to WRONG`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            studyStatus = StudyStatus.MASTERED,
            correctCount = 5
        )
        val updated = q.copy(
            studyStatus = StudyStatus.onWrong(),
            correctCount = 0
        )
        assertEquals(StudyStatus.WRONG, updated.studyStatus)
        assertEquals(0, updated.correctCount)
    }
}
