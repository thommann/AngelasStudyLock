package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.db.BucketCount
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.AlbumBucket
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QuestionRepositoryTest {

    private lateinit var repo: QuestionRepository
    private lateinit var fakeDao: FakeQuestionDao

    @Before
    fun setup() {
        fakeDao = FakeQuestionDao()
        repo = QuestionRepository(fakeDao)
    }

    @Test
    fun `getNextQuestion returns null when no questions exist`() = runBlocking {
        val result = repo.getNextQuestion()
        assertNull(result)
    }

    @Test
    fun `getNextQuestion returns question when questions exist`() = runBlocking {
        fakeDao.questionsInBuckets[AlbumBucket.NEVER_ASKED] = mutableListOf(
            Question(id = 1, questionText = "Q1", answerText = "A1")
        )
        val result = repo.getNextQuestion()
        assertNotNull(result)
        assertEquals("Q1", result?.questionText)
    }

    @Test
    fun `getNextQuestion finds questions across buckets`() = runBlocking {
        // Only put questions in CORRECT_3_PLUS (lowest priority)
        fakeDao.questionsInBuckets[AlbumBucket.CORRECT_3_PLUS] = mutableListOf(
            Question(id = 1, questionText = "Q1", answerText = "A1", albumBucket = AlbumBucket.CORRECT_3_PLUS)
        )
        // Fallback should find it even if initial random roll targets an empty bucket
        val result = repo.getNextQuestion()
        assertNotNull(result)
    }

    @Test
    fun `markCorrect advances bucket from NEVER_ASKED to CORRECT_1`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1", albumBucket = AlbumBucket.NEVER_ASKED)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.CORRECT_1, updated.albumBucket)
        assertEquals(1, updated.correctCount)
        assertNotNull(updated.lastAnsweredAt)
    }

    @Test
    fun `markCorrect advances bucket from CORRECT_1 to CORRECT_2`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.CORRECT_1, correctCount = 1)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.CORRECT_2, updated.albumBucket)
        assertEquals(2, updated.correctCount)
    }

    @Test
    fun `markCorrect keeps CORRECT_3_PLUS at CORRECT_3_PLUS`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.CORRECT_3_PLUS, correctCount = 5)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.CORRECT_3_PLUS, updated.albumBucket)
        assertEquals(6, updated.correctCount)
    }

    @Test
    fun `markWrong moves any bucket to WRONG and resets count`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.CORRECT_2, correctCount = 3)
        repo.markWrong(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.WRONG, updated.albumBucket)
        assertEquals(0, updated.correctCount)
        assertNotNull(updated.lastAnsweredAt)
    }

    @Test
    fun `flagQuestion sets flagged state and preserves previous album`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.CORRECT_2)
        repo.flagQuestion(q, "Duplicate")

        val updated = fakeDao.lastUpdatedQuestion!!
        assertTrue(updated.isFlagged)
        assertEquals("Duplicate", updated.flagReason)
        assertEquals(AlbumBucket.FLAGGED, updated.albumBucket)
        assertEquals(AlbumBucket.CORRECT_2, updated.previousAlbum)
    }

    @Test
    fun `unflagQuestion restores previous album`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.FLAGGED, isFlagged = true,
            flagReason = "Mistake", previousAlbum = AlbumBucket.CORRECT_1)
        repo.unflagQuestion(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(false, updated.isFlagged)
        assertNull(updated.flagReason)
        assertEquals(AlbumBucket.CORRECT_1, updated.albumBucket)
        assertNull(updated.previousAlbum)
    }

    @Test
    fun `unflagQuestion defaults to NEVER_ASKED when previousAlbum is null`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.FLAGGED, isFlagged = true,
            previousAlbum = null)
        repo.unflagQuestion(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.NEVER_ASKED, updated.albumBucket)
    }

    @Test
    fun `markCorrect on WRONG goes to CORRECT_1`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.WRONG, correctCount = 0)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.CORRECT_1, updated.albumBucket)
    }

    @Test
    fun `markCorrect on FLAGGED stays FLAGGED`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            albumBucket = AlbumBucket.FLAGGED, isFlagged = true)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(AlbumBucket.FLAGGED, updated.albumBucket)
    }
}

// Fake DAO for testing without Room
class FakeQuestionDao : QuestionDao {
    val questionsInBuckets = mutableMapOf<AlbumBucket, MutableList<Question>>()
    var lastUpdatedQuestion: Question? = null
    private val allQuestions = mutableListOf<Question>()

    override suspend fun getRandomByBucket(bucket: AlbumBucket): Question? {
        return questionsInBuckets[bucket]?.randomOrNull()
    }

    override fun getByBucket(bucket: AlbumBucket): Flow<List<Question>> {
        return flowOf(questionsInBuckets[bucket] ?: emptyList())
    }

    override fun getFlagged(): Flow<List<Question>> {
        return flowOf(allQuestions.filter { it.isFlagged })
    }

    override fun getBucketCounts(): Flow<List<BucketCount>> {
        return flowOf(questionsInBuckets.map { (bucket, list) ->
            BucketCount(bucket, list.size)
        })
    }

    override suspend fun getCountForBucket(bucket: AlbumBucket): Int {
        return questionsInBuckets[bucket]?.size ?: 0
    }

    override fun getTotalCount(): Flow<Int> = flowOf(allQuestions.size)

    override fun getFlaggedCount(): Flow<Int> = flowOf(allQuestions.count { it.isFlagged })

    override fun getAll(): Flow<List<Question>> = flowOf(allQuestions)

    override suspend fun insertAll(questions: List<Question>) {
        allQuestions.addAll(questions)
    }

    override suspend fun insert(question: Question): Long {
        allQuestions.add(question)
        return question.id
    }

    override suspend fun update(question: Question) {
        lastUpdatedQuestion = question
    }

    override suspend fun deleteById(id: Long) {
        allQuestions.removeAll { it.id == id }
    }
}
