package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.data.db.AlbumStatusCount
import ai.mannhart.angelasstudylock.data.db.StatusCount
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QuestionRepository @Inject constructor(
    private val questionDao: QuestionDao,
    private val usagePreferences: UsagePreferences
) {
    private val priorityStatuses = listOf(
        StudyStatus.NEVER_ASKED,
        StudyStatus.WRONG,
        StudyStatus.CORRECT_ONCE,
        StudyStatus.MASTERED
    )

    private suspend fun getCutoff(status: StudyStatus): Long {
        val now = System.currentTimeMillis()
        val cooldownMs = if (status == StudyStatus.WRONG) {
            usagePreferences.wrongCooldownMinutes.first() * 60_000L
        } else {
            usagePreferences.correctCooldownMinutes.first() * 60_000L
        }
        return now - cooldownMs
    }

    private suspend fun priorityQuestion(fetch: suspend (StudyStatus, Long) -> Question?): Question? {
        for (status in priorityStatuses) {
            val question = fetch(status, getCutoff(status))
            if (question != null) return question
        }
        return null
    }

    suspend fun getNextQuestion(): Question? = priorityQuestion { status, cutoff ->
        questionDao.getRandomByStatus(status, cutoff)
    }

    suspend fun markCorrect(question: Question) {
        val newStatus = question.studyStatus.nextOnCorrect()
        questionDao.update(
            question.copy(
                studyStatus = newStatus,
                correctCount = question.correctCount + 1,
                lastAnsweredAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun markWrong(question: Question) {
        questionDao.update(
            question.copy(
                studyStatus = StudyStatus.onWrong(),
                correctCount = 0,
                lastAnsweredAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun flagQuestion(question: Question, reason: String) {
        questionDao.update(
            question.copy(
                isFlagged = true,
                flagReason = reason,
                previousStatus = question.studyStatus,
                studyStatus = StudyStatus.FLAGGED
            )
        )
    }

    suspend fun unflagQuestion(question: Question) {
        questionDao.update(
            question.copy(
                isFlagged = false,
                flagReason = null,
                studyStatus = question.previousStatus ?: StudyStatus.NEVER_ASKED,
                previousStatus = null
            )
        )
    }

    fun getByStatus(status: StudyStatus): Flow<List<Question>> = questionDao.getByStatus(status)

    fun getFlagged(): Flow<List<Question>> = questionDao.getFlagged()

    fun getStatusCounts(): Flow<List<StatusCount>> = questionDao.getStatusCounts()

    fun getAlbumStatusCounts(): Flow<List<AlbumStatusCount>> = questionDao.getAlbumStatusCounts()

    fun getStatusCountsForAlbums(albumIds: List<Long>): Flow<List<StatusCount>> =
        questionDao.getStatusCountsForAlbums(albumIds)

    fun getTotalCount(): Flow<Int> = questionDao.getTotalCount()

    fun getFlaggedCount(): Flow<Int> = questionDao.getFlaggedCount()

    fun getAll(): Flow<List<Question>> = questionDao.getAll()

    suspend fun updateQuestion(question: Question) = questionDao.update(question)

    suspend fun insertQuestions(questions: List<Question>) = questionDao.insertAll(questions)

    suspend fun insertQuestion(question: Question) = questionDao.insert(question)

    suspend fun deleteQuestion(id: Long) = questionDao.deleteById(id)

    suspend fun deleteAllQuestions() = questionDao.deleteAll()

    suspend fun deleteQuestionsByAlbum(albumId: Long) = questionDao.deleteByAlbumId(albumId)

    fun getByAlbumId(albumId: Long): Flow<List<Question>> = questionDao.getByAlbumId(albumId)

    fun getUncategorized(): Flow<List<Question>> = questionDao.getUncategorized()

    fun getUncategorizedCount(): Flow<Int> = questionDao.getUncategorizedCount()

    fun getCountByAlbumId(albumId: Long): Flow<Int> = questionDao.getCountByAlbumId(albumId)

    suspend fun getNextQuestionForAlbum(albumId: Long): Question? = priorityQuestion { status, cutoff ->
        questionDao.getRandomByStatusAndAlbum(status, albumId, cutoff)
    }

    suspend fun getNextQuestionForAlbums(albumIds: List<Long>): Question? = priorityQuestion { status, cutoff ->
        questionDao.getRandomByStatusAndAlbumIds(status, albumIds, cutoff)
    }

    suspend fun getStudyableCount(): Int = questionDao.getStudyableCount()

    suspend fun getStudyableCountForAlbums(albumIds: List<Long>): Int =
        questionDao.getStudyableCountForAlbums(albumIds)

    suspend fun getNextQuestionForAlbumTree(albumId: Long, albumName: String): Question? {
        val prefix = "$albumName::%"
        return priorityQuestion { status, cutoff ->
            questionDao.getRandomByStatusAndAlbumTree(status, albumId, prefix, cutoff)
        }
    }
}
