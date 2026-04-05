package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.db.AlbumDao
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.model.Album
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlbumRepository @Inject constructor(
    private val albumDao: AlbumDao,
    private val questionDao: QuestionDao
) {
    fun getAllAlbums(): Flow<List<Album>> = albumDao.getAll()

    suspend fun getOrCreateAlbum(name: String): Long {
        val existing = albumDao.getByName(name)
        if (existing != null) return existing.id
        return albumDao.insert(Album(name = name))
    }

    suspend fun createAlbum(name: String): Long {
        return albumDao.insert(Album(name = name))
    }

    suspend fun renameAlbum(id: Long, name: String) {
        albumDao.rename(id, name)
    }

    suspend fun deleteAlbum(id: Long) {
        questionDao.clearAlbumId(id)
        albumDao.deleteById(id)
    }

    suspend fun deleteAlbumWithQuestions(id: Long) {
        questionDao.deleteByAlbumId(id)
        albumDao.deleteById(id)
    }
}
