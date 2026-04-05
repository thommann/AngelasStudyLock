package ai.mannhart.angelasstudylock.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatus(status: StudyStatus): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status")
    fun getByStatus(status: StudyStatus): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE isFlagged = 1")
    fun getFlagged(): Flow<List<Question>>

    @Query("SELECT albumBucket, COUNT(*) as count FROM questions WHERE isFlagged = 0 GROUP BY albumBucket")
    fun getStatusCounts(): Flow<List<StatusCount>>

    @Query("SELECT COUNT(*) FROM questions WHERE isFlagged = 0 AND albumBucket = :status")
    suspend fun getCountForStatus(status: StudyStatus): Int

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

    @Query("DELETE FROM questions")
    suspend fun deleteAll()

    @Query("SELECT * FROM questions WHERE albumId = :albumId")
    fun getByAlbumId(albumId: Long): Flow<List<Question>>

    @Query("SELECT * FROM questions WHERE albumId IS NULL")
    fun getUncategorized(): Flow<List<Question>>

    @Query("SELECT COUNT(*) FROM questions WHERE albumId = :albumId")
    fun getCountByAlbumId(albumId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM questions WHERE albumId IS NULL")
    fun getUncategorizedCount(): Flow<Int>

    @Query("DELETE FROM questions WHERE albumId = :albumId")
    suspend fun deleteByAlbumId(albumId: Long)

    @Query("UPDATE questions SET albumId = NULL WHERE albumId = :albumId")
    suspend fun clearAlbumId(albumId: Long)

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId = :albumId ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusAndAlbum(status: StudyStatus, albumId: Long): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId IS NULL ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusUncategorized(status: StudyStatus): Question?

    @Query("""
        SELECT q.* FROM questions q
        INNER JOIN albums a ON q.albumId = a.id
        WHERE q.isFlagged = 0 AND q.albumBucket = :status
        AND (a.id = :albumId OR a.name LIKE :prefix)
        ORDER BY RANDOM() LIMIT 1
    """)
    suspend fun getRandomByStatusAndAlbumTree(status: StudyStatus, albumId: Long, prefix: String): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId IN (:albumIds) ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusAndAlbumIds(status: StudyStatus, albumIds: List<Long>): Question?
}

data class StatusCount(
    @ColumnInfo(name = "albumBucket") val studyStatus: StudyStatus,
    val count: Int
)
