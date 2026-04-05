package ai.mannhart.angelasstudylock.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionTest {

    @Test
    fun `default question has NEVER_ASKED bucket`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertEquals(AlbumBucket.NEVER_ASKED, q.albumBucket)
    }

    @Test
    fun `default question is not flagged`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertFalse(q.isFlagged)
        assertNull(q.flagReason)
        assertNull(q.previousAlbum)
    }

    @Test
    fun `default question has zero correct count`() {
        val q = Question(questionText = "What?", answerText = "That")
        assertEquals(0, q.correctCount)
    }

    @Test
    fun `flagging preserves previous album`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            albumBucket = AlbumBucket.CORRECT_2
        )
        val flagged = q.copy(
            isFlagged = true,
            flagReason = "Duplicate",
            previousAlbum = q.albumBucket,
            albumBucket = AlbumBucket.FLAGGED
        )
        assertTrue(flagged.isFlagged)
        assertEquals(AlbumBucket.FLAGGED, flagged.albumBucket)
        assertEquals(AlbumBucket.CORRECT_2, flagged.previousAlbum)
    }

    @Test
    fun `unflagging restores previous album`() {
        val flagged = Question(
            questionText = "What?",
            answerText = "That",
            albumBucket = AlbumBucket.FLAGGED,
            isFlagged = true,
            flagReason = "Duplicate",
            previousAlbum = AlbumBucket.CORRECT_1
        )
        val restored = flagged.copy(
            isFlagged = false,
            flagReason = null,
            albumBucket = flagged.previousAlbum ?: AlbumBucket.NEVER_ASKED,
            previousAlbum = null
        )
        assertFalse(restored.isFlagged)
        assertEquals(AlbumBucket.CORRECT_1, restored.albumBucket)
        assertNull(restored.previousAlbum)
    }

    @Test
    fun `unflagging with null previousAlbum defaults to NEVER_ASKED`() {
        val flagged = Question(
            questionText = "What?",
            answerText = "That",
            albumBucket = AlbumBucket.FLAGGED,
            isFlagged = true,
            previousAlbum = null
        )
        val restored = flagged.copy(
            isFlagged = false,
            albumBucket = flagged.previousAlbum ?: AlbumBucket.NEVER_ASKED
        )
        assertEquals(AlbumBucket.NEVER_ASKED, restored.albumBucket)
    }

    @Test
    fun `marking correct increments count and advances bucket`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            albumBucket = AlbumBucket.NEVER_ASKED,
            correctCount = 0
        )
        val updated = q.copy(
            albumBucket = q.albumBucket.nextOnCorrect(),
            correctCount = q.correctCount + 1
        )
        assertEquals(AlbumBucket.CORRECT_1, updated.albumBucket)
        assertEquals(1, updated.correctCount)
    }

    @Test
    fun `marking wrong resets count and moves to WRONG`() {
        val q = Question(
            questionText = "What?",
            answerText = "That",
            albumBucket = AlbumBucket.CORRECT_2,
            correctCount = 5
        )
        val updated = q.copy(
            albumBucket = AlbumBucket.onWrong(),
            correctCount = 0
        )
        assertEquals(AlbumBucket.WRONG, updated.albumBucket)
        assertEquals(0, updated.correctCount)
    }
}
