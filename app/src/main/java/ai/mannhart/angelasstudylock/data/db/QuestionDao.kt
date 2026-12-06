package ai.mannhart.angelasstudylock.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ai.mannhart.angelasstudylock.data.model.CardStyle
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.model.Question
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND (lastAnsweredAt IS NULL OR lastAnsweredAt < :cutoff) ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatus(status: StudyStatus, cutoff: Long): Question?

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

    @Query("SELECT * FROM questions WHERE sourceId = :sourceId LIMIT 1")
    suspend fun findBySourceId(sourceId: String): Question?

    /** A question imported before sourceIds were stored, recognised by its text. */
    @Query("SELECT * FROM questions WHERE sourceId IS NULL AND questionText = :questionText LIMIT 1")
    suspend fun findLegacyByText(questionText: String): Question?

    @Query("SELECT id FROM card_styles WHERE css = :css LIMIT 1")
    suspend fun findStyleId(css: String): Long?

    @Insert
    suspend fun insertStyle(style: CardStyle): Long

    @Query("SELECT css FROM card_styles WHERE id = :id")
    suspend fun getStyleCss(id: Long): String?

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

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId = :albumId AND (lastAnsweredAt IS NULL OR lastAnsweredAt < :cutoff) ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusAndAlbum(status: StudyStatus, albumId: Long, cutoff: Long): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId IS NULL AND (lastAnsweredAt IS NULL OR lastAnsweredAt < :cutoff) ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusUncategorized(status: StudyStatus, cutoff: Long): Question?

    @Query("""
        SELECT q.* FROM questions q
        INNER JOIN albums a ON q.albumId = a.id
        WHERE q.isFlagged = 0 AND q.albumBucket = :status
        AND (a.id = :albumId OR a.name LIKE :prefix)
        AND (q.lastAnsweredAt IS NULL OR q.lastAnsweredAt < :cutoff)
        ORDER BY RANDOM() LIMIT 1
    """)
    suspend fun getRandomByStatusAndAlbumTree(status: StudyStatus, albumId: Long, prefix: String, cutoff: Long): Question?

    @Query("SELECT * FROM questions WHERE isFlagged = 0 AND albumBucket = :status AND albumId IN (:albumIds) AND (lastAnsweredAt IS NULL OR lastAnsweredAt < :cutoff) ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomByStatusAndAlbumIds(status: StudyStatus, albumIds: List<Long>, cutoff: Long): Question?

    @Query("SELECT COUNT(*) FROM questions WHERE isFlagged = 0 AND albumBucket != 'FLAGGED'")
    suspend fun getStudyableCount(): Int

    @Query("SELECT COUNT(*) FROM questions WHERE isFlagged = 0 AND albumBucket != 'FLAGGED' AND albumId IN (:albumIds)")
    suspend fun getStudyableCountForAlbums(albumIds: List<Long>): Int

    @Query("SELECT albumId, albumBucket, COUNT(*) as count FROM questions WHERE isFlagged = 0 GROUP BY albumId, albumBucket")
    fun getAlbumStatusCounts(): Flow<List<AlbumStatusCount>>

    @Query("SELECT albumBucket, COUNT(*) as count FROM questions WHERE isFlagged = 0 AND albumId IN (:albumIds) GROUP BY albumBucket")
    fun getStatusCountsForAlbums(albumIds: List<Long>): Flow<List<StatusCount>>
}

data class StatusCount(
    @ColumnInfo(name = "albumBucket") val studyStatus: StudyStatus,
    val count: Int
)

data class AlbumStatusCount(
    val albumId: Long?,
    @ColumnInfo(name = "albumBucket") val studyStatus: StudyStatus,
    val count: Int
)
