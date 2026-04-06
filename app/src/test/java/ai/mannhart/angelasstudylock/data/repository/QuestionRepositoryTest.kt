package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.data.db.AlbumStatusCount
import ai.mannhart.angelasstudylock.data.db.StatusCount
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.model.Question
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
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
        val testDataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create {
            File.createTempFile("test_prefs", ".preferences_pb")
        }
        val usagePreferences = UsagePreferences(testDataStore)
        repo = QuestionRepository(fakeDao, usagePreferences)
    }

    @Test
    fun `getNextQuestion returns null when no questions exist`() = runBlocking {
        val result = repo.getNextQuestion()
        assertNull(result)
    }

    @Test
    fun `getNextQuestion returns question when questions exist`() = runBlocking {
        fakeDao.questionsInStatuses[StudyStatus.NEVER_ASKED] = mutableListOf(
            Question(id = 1, questionText = "Q1", answerText = "A1")
        )
        val result = repo.getNextQuestion()
        assertNotNull(result)
        assertEquals("Q1", result?.questionText)
    }

    @Test
    fun `getNextQuestion finds questions across statuses`() = runBlocking {
        fakeDao.questionsInStatuses[StudyStatus.MASTERED] = mutableListOf(
            Question(id = 1, questionText = "Q1", answerText = "A1", studyStatus = StudyStatus.MASTERED)
        )
        val result = repo.getNextQuestion()
        assertNotNull(result)
    }

    @Test
    fun `markCorrect advances status from NEVER_ASKED to CORRECT_ONCE`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1", studyStatus = StudyStatus.NEVER_ASKED)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.CORRECT_ONCE, updated.studyStatus)
        assertEquals(1, updated.correctCount)
        assertNotNull(updated.lastAnsweredAt)
    }

    @Test
    fun `markCorrect advances status from CORRECT_ONCE to MASTERED`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.CORRECT_ONCE, correctCount = 1)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.MASTERED, updated.studyStatus)
        assertEquals(2, updated.correctCount)
    }

    @Test
    fun `markCorrect keeps MASTERED at MASTERED`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.MASTERED, correctCount = 5)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.MASTERED, updated.studyStatus)
        assertEquals(6, updated.correctCount)
    }

    @Test
    fun `markWrong moves any status to WRONG and resets count`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.MASTERED, correctCount = 3)
        repo.markWrong(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.WRONG, updated.studyStatus)
        assertEquals(0, updated.correctCount)
        assertNotNull(updated.lastAnsweredAt)
    }

    @Test
    fun `flagQuestion sets flagged state and preserves previous status`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.CORRECT_ONCE)
        repo.flagQuestion(q, "Duplicate")

        val updated = fakeDao.lastUpdatedQuestion!!
        assertTrue(updated.isFlagged)
        assertEquals("Duplicate", updated.flagReason)
        assertEquals(StudyStatus.FLAGGED, updated.studyStatus)
        assertEquals(StudyStatus.CORRECT_ONCE, updated.previousStatus)
    }

    @Test
    fun `unflagQuestion restores previous status`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.FLAGGED, isFlagged = true,
            flagReason = "Mistake", previousStatus = StudyStatus.CORRECT_ONCE)
        repo.unflagQuestion(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(false, updated.isFlagged)
        assertNull(updated.flagReason)
        assertEquals(StudyStatus.CORRECT_ONCE, updated.studyStatus)
        assertNull(updated.previousStatus)
    }

    @Test
    fun `unflagQuestion defaults to NEVER_ASKED when previousStatus is null`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.FLAGGED, isFlagged = true,
            previousStatus = null)
        repo.unflagQuestion(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.NEVER_ASKED, updated.studyStatus)
    }

    @Test
    fun `markCorrect on WRONG goes to CORRECT_ONCE`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.WRONG, correctCount = 0)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.CORRECT_ONCE, updated.studyStatus)
    }

    @Test
    fun `markCorrect on FLAGGED stays FLAGGED`() = runBlocking {
        val q = Question(id = 1, questionText = "Q1", answerText = "A1",
            studyStatus = StudyStatus.FLAGGED, isFlagged = true)
        repo.markCorrect(q)

        val updated = fakeDao.lastUpdatedQuestion!!
        assertEquals(StudyStatus.FLAGGED, updated.studyStatus)
    }
}

class FakeQuestionDao : QuestionDao {
    val questionsInStatuses = mutableMapOf<StudyStatus, MutableList<Question>>()
    var lastUpdatedQuestion: Question? = null
    private val allQuestions = mutableListOf<Question>()

    override suspend fun getRandomByStatus(status: StudyStatus, cutoff: Long): Question? {
        return questionsInStatuses[status]?.randomOrNull()
    }

    override fun getByStatus(status: StudyStatus): Flow<List<Question>> {
        return flowOf(questionsInStatuses[status] ?: emptyList())
    }

    override fun getFlagged(): Flow<List<Question>> {
        return flowOf(allQuestions.filter { it.isFlagged })
    }

    override fun getStatusCounts(): Flow<List<StatusCount>> {
        return flowOf(questionsInStatuses.map { (status, list) ->
            StatusCount(status, list.size)
        })
    }

    override suspend fun getCountForStatus(status: StudyStatus): Int {
        return questionsInStatuses[status]?.size ?: 0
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

    override suspend fun deleteAll() {
        allQuestions.clear()
    }

    override fun getByAlbumId(albumId: Long): Flow<List<Question>> =
        flowOf(allQuestions.filter { it.albumId == albumId })

    override fun getUncategorized(): Flow<List<Question>> =
        flowOf(allQuestions.filter { it.albumId == null })

    override fun getCountByAlbumId(albumId: Long): Flow<Int> =
        flowOf(allQuestions.count { it.albumId == albumId })

    override fun getUncategorizedCount(): Flow<Int> =
        flowOf(allQuestions.count { it.albumId == null })

    override suspend fun deleteByAlbumId(albumId: Long) {
        allQuestions.removeAll { it.albumId == albumId }
    }

    override suspend fun clearAlbumId(albumId: Long) {
        val updated = allQuestions.map {
            if (it.albumId == albumId) it.copy(albumId = null) else it
        }
        allQuestions.clear()
        allQuestions.addAll(updated)
    }

    override suspend fun getRandomByStatusAndAlbum(status: StudyStatus, albumId: Long, cutoff: Long): Question? {
        return allQuestions.filter { it.studyStatus == status && it.albumId == albumId && !it.isFlagged }.randomOrNull()
    }

    override suspend fun getRandomByStatusUncategorized(status: StudyStatus, cutoff: Long): Question? {
        return allQuestions.filter { it.studyStatus == status && it.albumId == null && !it.isFlagged }.randomOrNull()
    }

    override suspend fun getRandomByStatusAndAlbumTree(status: StudyStatus, albumId: Long, prefix: String, cutoff: Long): Question? {
        return allQuestions.filter { it.studyStatus == status && it.albumId == albumId && !it.isFlagged }.randomOrNull()
    }

    override suspend fun getRandomByStatusAndAlbumIds(status: StudyStatus, albumIds: List<Long>, cutoff: Long): Question? {
        return allQuestions.filter { it.studyStatus == status && it.albumId in albumIds && !it.isFlagged }.randomOrNull()
    }

    override suspend fun getStudyableCount(): Int {
        return allQuestions.count { !it.isFlagged && it.studyStatus != StudyStatus.FLAGGED }
    }

    override suspend fun getStudyableCountForAlbums(albumIds: List<Long>): Int {
        return allQuestions.count { !it.isFlagged && it.studyStatus != StudyStatus.FLAGGED && it.albumId in albumIds }
    }

    override fun getAlbumStatusCounts(): Flow<List<AlbumStatusCount>> {
        return flowOf(
            allQuestions.filter { !it.isFlagged }
                .groupBy { it.albumId to it.studyStatus }
                .map { (key, list) -> AlbumStatusCount(key.first, key.second, list.size) }
        )
    }

    override fun getStatusCountsForAlbums(albumIds: List<Long>): Flow<List<StatusCount>> {
        return flowOf(
            allQuestions.filter { !it.isFlagged && it.albumId in albumIds }
                .groupBy { it.studyStatus }
                .map { (status, list) -> StatusCount(status, list.size) }
        )
    }
}
