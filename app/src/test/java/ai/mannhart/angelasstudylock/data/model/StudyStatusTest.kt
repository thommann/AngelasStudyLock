package ai.mannhart.angelasstudylock.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyStatusTest {

    @Test
    fun `nextOnCorrect from NEVER_ASKED goes to CORRECT_ONCE`() {
        assertEquals(StudyStatus.CORRECT_ONCE, StudyStatus.NEVER_ASKED.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from WRONG goes to CORRECT_ONCE`() {
        assertEquals(StudyStatus.CORRECT_ONCE, StudyStatus.WRONG.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from CORRECT_ONCE goes to MASTERED`() {
        assertEquals(StudyStatus.MASTERED, StudyStatus.CORRECT_ONCE.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from MASTERED stays at MASTERED`() {
        assertEquals(StudyStatus.MASTERED, StudyStatus.MASTERED.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from FLAGGED stays at FLAGGED`() {
        assertEquals(StudyStatus.FLAGGED, StudyStatus.FLAGGED.nextOnCorrect())
    }

    @Test
    fun `onWrong always returns WRONG`() {
        assertEquals(StudyStatus.WRONG, StudyStatus.onWrong())
    }

    @Test
    fun `all statuses have unique display names`() {
        val names = StudyStatus.entries.map { it.displayName }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun `NEVER_ASKED has highest draw priority (lowest number)`() {
        val studyStatuses = StudyStatus.entries.filter { it != StudyStatus.FLAGGED }
        val highest = studyStatuses.minByOrNull { it.drawPriority }
        assertEquals(StudyStatus.NEVER_ASKED, highest)
    }

    @Test
    fun `full progression chain works`() {
        var status = StudyStatus.NEVER_ASKED
        status = status.nextOnCorrect()
        assertEquals(StudyStatus.CORRECT_ONCE, status)
        status = status.nextOnCorrect()
        assertEquals(StudyStatus.MASTERED, status)
        status = status.nextOnCorrect()
        assertEquals(StudyStatus.MASTERED, status)
    }

    @Test
    fun `wrong answer after correct progression resets to WRONG`() {
        var status = StudyStatus.CORRECT_ONCE
        status = StudyStatus.onWrong()
        assertEquals(StudyStatus.WRONG, status)
        status = status.nextOnCorrect()
        assertEquals(StudyStatus.CORRECT_ONCE, status)
    }
}
