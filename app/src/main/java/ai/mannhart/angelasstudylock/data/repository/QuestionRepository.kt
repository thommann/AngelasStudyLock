package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.db.BucketCount
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.AlbumBucket
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class QuestionRepository @Inject constructor(
    private val questionDao: QuestionDao
) {
    private val weightedBuckets = listOf(
        AlbumBucket.WRONG to 40,
        AlbumBucket.CORRECT_1 to 30,
        AlbumBucket.NEVER_ASKED to 15,
        AlbumBucket.CORRECT_2 to 10,
        AlbumBucket.CORRECT_3_PLUS to 5
    )

    suspend fun getNextQuestion(): Question? {
        val roll = Random.nextInt(100)
        var cumulative = 0
        for ((bucket, weight) in weightedBuckets) {
            cumulative += weight
            if (roll < cumulative) {
                val question = questionDao.getRandomByBucket(bucket)
                if (question != null) return question
            }
        }
        // Fallback: try all buckets in priority order
        for ((bucket, _) in weightedBuckets) {
            val question = questionDao.getRandomByBucket(bucket)
            if (question != null) return question
        }
        return null
    }

    suspend fun markCorrect(question: Question) {
        val newBucket = question.albumBucket.nextOnCorrect()
        questionDao.update(
            question.copy(
                albumBucket = newBucket,
                correctCount = question.correctCount + 1,
                lastAnsweredAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun markWrong(question: Question) {
        questionDao.update(
            question.copy(
                albumBucket = AlbumBucket.onWrong(),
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
                previousAlbum = question.albumBucket,
                albumBucket = AlbumBucket.FLAGGED
            )
        )
    }

    suspend fun unflagQuestion(question: Question) {
        questionDao.update(
            question.copy(
                isFlagged = false,
                flagReason = null,
                albumBucket = question.previousAlbum ?: AlbumBucket.NEVER_ASKED,
                previousAlbum = null
            )
        )
    }

    fun getByBucket(bucket: AlbumBucket): Flow<List<Question>> = questionDao.getByBucket(bucket)

    fun getFlagged(): Flow<List<Question>> = questionDao.getFlagged()

    fun getBucketCounts(): Flow<List<BucketCount>> = questionDao.getBucketCounts()

    fun getTotalCount(): Flow<Int> = questionDao.getTotalCount()

    fun getFlaggedCount(): Flow<Int> = questionDao.getFlaggedCount()

    fun getAll(): Flow<List<Question>> = questionDao.getAll()

    suspend fun insertQuestions(questions: List<Question>) = questionDao.insertAll(questions)

    suspend fun insertQuestion(question: Question) = questionDao.insert(question)

    suspend fun deleteQuestion(id: Long) = questionDao.deleteById(id)
}
