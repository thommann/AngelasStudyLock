package ai.mannhart.angelasstudylock.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumBucketTest {

    @Test
    fun `nextOnCorrect from NEVER_ASKED goes to CORRECT_1`() {
        assertEquals(AlbumBucket.CORRECT_1, AlbumBucket.NEVER_ASKED.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from WRONG goes to CORRECT_1`() {
        assertEquals(AlbumBucket.CORRECT_1, AlbumBucket.WRONG.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from CORRECT_1 goes to CORRECT_2`() {
        assertEquals(AlbumBucket.CORRECT_2, AlbumBucket.CORRECT_1.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from CORRECT_2 goes to CORRECT_3_PLUS`() {
        assertEquals(AlbumBucket.CORRECT_3_PLUS, AlbumBucket.CORRECT_2.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from CORRECT_3_PLUS stays at CORRECT_3_PLUS`() {
        assertEquals(AlbumBucket.CORRECT_3_PLUS, AlbumBucket.CORRECT_3_PLUS.nextOnCorrect())
    }

    @Test
    fun `nextOnCorrect from FLAGGED stays at FLAGGED`() {
        assertEquals(AlbumBucket.FLAGGED, AlbumBucket.FLAGGED.nextOnCorrect())
    }

    @Test
    fun `onWrong always returns WRONG`() {
        assertEquals(AlbumBucket.WRONG, AlbumBucket.onWrong())
    }

    @Test
    fun `all buckets have unique display names`() {
        val names = AlbumBucket.entries.map { it.displayName }
        assertEquals(names.size, names.toSet().size)
    }

    @Test
    fun `WRONG has highest draw priority (lowest number)`() {
        val studyBuckets = AlbumBucket.entries.filter { it != AlbumBucket.FLAGGED }
        val highest = studyBuckets.minByOrNull { it.drawPriority }
        assertEquals(AlbumBucket.WRONG, highest)
    }

    @Test
    fun `full progression chain works`() {
        var bucket = AlbumBucket.NEVER_ASKED
        bucket = bucket.nextOnCorrect() // -> CORRECT_1
        assertEquals(AlbumBucket.CORRECT_1, bucket)
        bucket = bucket.nextOnCorrect() // -> CORRECT_2
        assertEquals(AlbumBucket.CORRECT_2, bucket)
        bucket = bucket.nextOnCorrect() // -> CORRECT_3_PLUS
        assertEquals(AlbumBucket.CORRECT_3_PLUS, bucket)
        bucket = bucket.nextOnCorrect() // stays
        assertEquals(AlbumBucket.CORRECT_3_PLUS, bucket)
    }

    @Test
    fun `wrong answer after correct progression resets to WRONG`() {
        var bucket = AlbumBucket.CORRECT_2
        // Wrong answer
        bucket = AlbumBucket.onWrong()
        assertEquals(AlbumBucket.WRONG, bucket)
        // Correct answer brings it back to CORRECT_1
        bucket = bucket.nextOnCorrect()
        assertEquals(AlbumBucket.CORRECT_1, bucket)
    }
}
