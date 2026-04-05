package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.db.StatusCount
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class QuestionRepository @Inject constructor(
    private val questionDao: QuestionDao
) {
    private val weightedStatuses = listOf(
        StudyStatus.WRONG to 45,
        StudyStatus.NEVER_ASKED to 25,
        StudyStatus.CORRECT_ONCE to 20,
        StudyStatus.MASTERED to 10
    )

    suspend fun getNextQuestion(): Question? {
        val roll = Random.nextInt(100)
        var cumulative = 0
        for ((status, weight) in weightedStatuses) {
            cumulative += weight
            if (roll < cumulative) {
                val question = questionDao.getRandomByStatus(status)
                if (question != null) return question
            }
        }
        // Fallback: try all statuses in priority order
        for ((status, _) in weightedStatuses) {
            val question = questionDao.getRandomByStatus(status)
            if (question != null) return question
        }
        return null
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

    fun getTotalCount(): Flow<Int> = questionDao.getTotalCount()

    fun getFlaggedCount(): Flow<Int> = questionDao.getFlaggedCount()

    fun getAll(): Flow<List<Question>> = questionDao.getAll()

    suspend fun insertQuestions(questions: List<Question>) = questionDao.insertAll(questions)

    suspend fun insertQuestion(question: Question) = questionDao.insert(question)

    suspend fun deleteQuestion(id: Long) = questionDao.deleteById(id)

    suspend fun deleteAllQuestions() = questionDao.deleteAll()

    suspend fun deleteQuestionsByAlbum(albumId: Long) = questionDao.deleteByAlbumId(albumId)

    fun getByAlbumId(albumId: Long): Flow<List<Question>> = questionDao.getByAlbumId(albumId)

    fun getUncategorized(): Flow<List<Question>> = questionDao.getUncategorized()

    fun getUncategorizedCount(): Flow<Int> = questionDao.getUncategorizedCount()

    fun getCountByAlbumId(albumId: Long): Flow<Int> = questionDao.getCountByAlbumId(albumId)

    suspend fun getNextQuestionForAlbum(albumId: Long): Question? {
        val roll = Random.nextInt(100)
        var cumulative = 0
        for ((status, weight) in weightedStatuses) {
            cumulative += weight
            if (roll < cumulative) {
                val question = questionDao.getRandomByStatusAndAlbum(status, albumId)
                if (question != null) return question
            }
        }
        for ((status, _) in weightedStatuses) {
            val question = questionDao.getRandomByStatusAndAlbum(status, albumId)
            if (question != null) return question
        }
        return null
    }

    /**
     * Get next question for an album and all its sub-decks.
     * E.g., studying "Biology" also includes "Biology::Chapter 1", etc.
     */
    suspend fun getNextQuestionForAlbumTree(albumId: Long, albumName: String): Question? {
        val prefix = "$albumName::%"
        val roll = Random.nextInt(100)
        var cumulative = 0
        for ((status, weight) in weightedStatuses) {
            cumulative += weight
            if (roll < cumulative) {
                val question = questionDao.getRandomByStatusAndAlbumTree(status, albumId, prefix)
                if (question != null) return question
            }
        }
        for ((status, _) in weightedStatuses) {
            val question = questionDao.getRandomByStatusAndAlbumTree(status, albumId, prefix)
            if (question != null) return question
        }
        return null
    }
}
