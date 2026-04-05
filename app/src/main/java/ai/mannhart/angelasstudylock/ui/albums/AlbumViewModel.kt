package ai.mannhart.angelasstudylock.ui.albums

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.db.BucketCount
import ai.mannhart.angelasstudylock.data.model.AlbumBucket
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlbumsState(
    val bucketCounts: Map<AlbumBucket, Int> = emptyMap(),
    val totalCount: Int = 0,
    val flaggedCount: Int = 0,
    val selectedBucket: AlbumBucket? = null,
    val questionsInBucket: List<Question> = emptyList(),
    val flaggedQuestions: List<Question> = emptyList()
)

@HiltViewModel
class AlbumViewModel @Inject constructor(
    private val questionRepository: QuestionRepository
) : ViewModel() {

    val state: StateFlow<AlbumsState> = combine(
        questionRepository.getBucketCounts(),
        questionRepository.getTotalCount(),
        questionRepository.getFlaggedCount(),
        questionRepository.getFlagged()
    ) { counts, total, flagged, flaggedQuestions ->
        AlbumsState(
            bucketCounts = counts.associate { it.albumBucket to it.count },
            totalCount = total,
            flaggedCount = flagged,
            flaggedQuestions = flaggedQuestions
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumsState())

    private val _selectedBucketQuestions = MutableStateFlow<List<Question>>(emptyList())
    val selectedBucketQuestions: StateFlow<List<Question>> = _selectedBucketQuestions

    private val _selectedBucket = MutableStateFlow<AlbumBucket?>(null)
    val selectedBucket: StateFlow<AlbumBucket?> = _selectedBucket

    fun selectBucket(bucket: AlbumBucket) {
        _selectedBucket.value = bucket
        viewModelScope.launch {
            if (bucket == AlbumBucket.FLAGGED) {
                questionRepository.getFlagged().collect { _selectedBucketQuestions.value = it }
            } else {
                questionRepository.getByBucket(bucket).collect { _selectedBucketQuestions.value = it }
            }
        }
    }

    fun clearSelection() {
        _selectedBucket.value = null
        _selectedBucketQuestions.value = emptyList()
    }

    fun unflagQuestion(question: Question) {
        viewModelScope.launch {
            questionRepository.unflagQuestion(question)
        }
    }

    fun deleteQuestion(id: Long) {
        viewModelScope.launch {
            questionRepository.deleteQuestion(id)
        }
    }
}
