package ai.mannhart.angelasstudylock.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ai.mannhart.angelasstudylock.data.model.AlbumBucket
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :bucket ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByBucket(bucket: AlbumBucket): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :bucket")
    fun getByBucket(bucket: AlbumBucket): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE isFlagged = 1")
    fun getFlagged(): Flow<List<Question>>

    @Query("SELECT albumBucket, COUNT(*) as count FROM questions WHERE isFlagged = 0 GROUP BY albumBucket")
    fun getBucketCounts(): Flow<List<BucketCount>>

    @Query("SELECT COUNT(*) FROM questions WHERE isFlagged = 0 AND albumBucket = :bucket")
    suspend fun getCountForBucket(bucket: AlbumBucket): Int

    @Query("SELECT COUNT(*) FROM questions")
    fun getTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM questions WHERE isFlagged = 1")
    fun getFlaggedCount(): Flow<Int>

    @Query("SELECT * FROM questions")
    fun getAll(): Flow<List<Question>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(questions: List<Question>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(question: Question): Long

    @Update
    suspend fun update(question: Question)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

data class BucketCount(
    val albumBucket: AlbumBucket,
    val count: Int
)
