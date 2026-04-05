package ai.mannhart.angelasstudylock.ui.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.repository.AlbumRepository
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumWithCount(
    val album: Album,
    val questionCount: Int
)

data class AlbumsScreenState(
    val albums: List<AlbumWithCount> = emptyList(),
    val uncategorizedCount: Int = 0,
    val totalCount: Int = 0,
    val flaggedCount: Int = 0,
)

sealed class AlbumDetailTarget {
    data class RealAlbum(val album: Album) : AlbumDetailTarget()
    data object Uncategorized : AlbumDetailTarget()
    data object Flagged : AlbumDetailTarget()
}

data class AlbumDetailState(
    val target: AlbumDetailTarget? = null,
    val questions: List<Question> = emptyList(),
    val showRenameDialog: Boolean = false,
    val showDeleteDialog: Boolean = false,
)

@HiltViewModel
class AlbumViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val albumRepository: AlbumRepository
) : ViewModel() {

    val state: StateFlow<AlbumsScreenState> = combine(
        albumRepository.getAllAlbums(),
        questionRepository.getTotalCount(),
        questionRepository.getUncategorizedCount(),
        questionRepository.getFlaggedCount(),
    ) { albums, total, uncategorized, flagged ->
        // Count questions per album
        AlbumsScreenState(
            albums = albums.map { album -> AlbumWithCount(album, 0) },
            uncategorizedCount = uncategorized,
            totalCount = total,
            flaggedCount = flagged,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumsScreenState())

    // Load album question counts separately to avoid N+1 in combine
    private val _albumCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val albumCounts: StateFlow<Map<Long, Int>> = _albumCounts

    init {
        viewModelScope.launch {
            albumRepository.getAllAlbums().collect { albums ->
                val counts = mutableMapOf<Long, Int>()
                for (album in albums) {
                    questionRepository.getCountByAlbumId(album.id).collect { count ->
                        counts[album.id] = count
                        _albumCounts.value = counts.toMap()
                    }
                }
            }
        }
    }

    private val _detail = MutableStateFlow(AlbumDetailState())
    val detail: StateFlow<AlbumDetailState> = _detail

    fun selectAlbum(album: Album) {
        _detail.update { it.copy(target = AlbumDetailTarget.RealAlbum(album)) }
        viewModelScope.launch {
            questionRepository.getByAlbumId(album.id).collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun selectUncategorized() {
        _detail.update { it.copy(target = AlbumDetailTarget.Uncategorized) }
        viewModelScope.launch {
            questionRepository.getUncategorized().collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun selectFlagged() {
        _detail.update { it.copy(target = AlbumDetailTarget.Flagged) }
        viewModelScope.launch {
            questionRepository.getFlagged().collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun clearSelection() {
        _detail.value = AlbumDetailState()
    }

    fun createAlbum(name: String) {
        viewModelScope.launch {
            albumRepository.createAlbum(name)
        }
    }

    fun showRenameDialog() {
        _detail.update { it.copy(showRenameDialog = true) }
    }

    fun dismissRenameDialog() {
        _detail.update { it.copy(showRenameDialog = false) }
    }

    fun renameAlbum(id: Long, name: String) {
        viewModelScope.launch {
            albumRepository.renameAlbum(id, name)
            _detail.update { s ->
                val target = s.target
                if (target is AlbumDetailTarget.RealAlbum && target.album.id == id) {
                    s.copy(
                        target = AlbumDetailTarget.RealAlbum(target.album.copy(name = name)),
                        showRenameDialog = false
                    )
                } else s.copy(showRenameDialog = false)
            }
        }
    }

    fun showDeleteDialog() {
        _detail.update { it.copy(showDeleteDialog = true) }
    }

    fun dismissDeleteDialog() {
        _detail.update { it.copy(showDeleteDialog = false) }
    }

    fun deleteAlbum(id: Long, deleteQuestions: Boolean) {
        viewModelScope.launch {
            if (deleteQuestions) {
                albumRepository.deleteAlbumWithQuestions(id)
            } else {
                albumRepository.deleteAlbum(id)
            }
            _detail.value = AlbumDetailState()
        }
    }

    fun deleteQuestion(id: Long) {
        viewModelScope.launch {
            questionRepository.deleteQuestion(id)
        }
    }

    fun unflagQuestion(question: Question) {
        viewModelScope.launch {
            questionRepository.unflagQuestion(question)
        }
    }

    fun deleteAllQuestions() {
        viewModelScope.launch {
            questionRepository.deleteAllQuestions()
        }
    }

    fun deleteAllQuestionsInAlbum(albumId: Long) {
        viewModelScope.launch {
            questionRepository.deleteQuestionsByAlbum(albumId)
        }
    }
}
