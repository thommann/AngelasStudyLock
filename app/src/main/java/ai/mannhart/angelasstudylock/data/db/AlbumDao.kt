package ai.mannhart.angelasstudylock.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ai.mannhart.angelasstudylock.data.model.Album
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {

    @Query("SELECT * FROM albums ORDER BY name ASC")
    fun getAll(): Flow<List<Album>>

    @Query("SELECT * FROM albums WHERE id = :id")
    suspend fun getById(id: Long): Album?

    @Query("SELECT * FROM albums WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): Album?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(album: Album): Long

    @Query("UPDATE albums SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM albums WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM albums")
    suspend fun deleteAll()

    @Query("SELECT a.id, COUNT(q.id) as count FROM albums a LEFT JOIN questions q ON q.albumId = a.id GROUP BY a.id")
    fun getAlbumCounts(): Flow<List<AlbumCount>>
}

data class AlbumCount(
    val id: Long,
    val count: Int
)
