package ai.mannhart.angelasstudylock.ui.study

import ai.mannhart.angelasstudylock.shared.AlbumPaths
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.repository.AlbumRepository
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import ai.mannhart.angelasstudylock.data.repository.UsageRepository
import ai.mannhart.angelasstudylock.util.UsageStatsHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudyState(
    val currentQuestion: Question? = null,
    /** CSS of the current question's imported note type ("" if none). */
    val cardCss: String = "",
    val isAnswerRevealed: Boolean = false,
    val currentStreak: Int = 0,
    val earnedMinutesToday: Int = 0,
    val sessionCorrect: Int = 0,
    val sessionWrong: Int = 0,
    val lastEarnedAmount: Int = 0,
    val isLoading: Boolean = true,
    val noQuestionsAvailable: Boolean = false,
    val allOnCooldown: Boolean = false,
    val showFlagDialog: Boolean = false,
    val usedTodayMinutes: Long = 0,
    val usedThisHourMinutes: Long = 0,
    val dailyLimit: Int = 30,
    val hourlyLimit: Int = 15,
    val albums: List<Album> = emptyList(),
    val selectedAlbumIds: Set<Long> = emptySet(),
    val showAlbumFilter: Boolean = false,
    val statusCounts: Map<StudyStatus, Int> = emptyMap()
)

@HiltViewModel
class StudyViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val questionRepository: QuestionRepository,
    private val albumRepository: AlbumRepository,
    private val usageRepository: UsageRepository,
    private val blockConfigRepository: BlockConfigRepository
) : ViewModel() {

    private val _state = MutableStateFlow(StudyState())
    val state: StateFlow<StudyState> = _state

    init {
        loadInitialState()
        startUsageStatsRefresh()
        loadAlbums()
        collectStatusCounts()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun collectStatusCounts() {
        viewModelScope.launch {
            _state.map { it.selectedAlbumIds }
                .distinctUntilChanged()
                .flatMapLatest { selectedIds ->
                    if (selectedIds.isEmpty()) {
                        questionRepository.getStatusCounts()
                    } else {
                        questionRepository.getStatusCountsForAlbums(selectedIds.toList())
                    }
                }
                .collect { statusCounts ->
                    _state.update { it.copy(
                        statusCounts = statusCounts.associate { sc -> sc.studyStatus to sc.count }
                    ) }
                }
        }
    }

    private fun loadAlbums() {
        viewModelScope.launch {
            albumRepository.getAllAlbums().collect { albums ->
                _state.update { it.copy(albums = albums) }
            }
        }
    }

    fun toggleAlbumFilter() {
        _state.update { it.copy(showAlbumFilter = !it.showAlbumFilter) }
    }

    fun dismissAlbumFilter() {
        _state.update { it.copy(showAlbumFilter = false) }
    }

    /**
     * Toggle an album and all its sub-albums (children whose name starts with "albumName::").
     */
    fun toggleAlbum(album: Album) {
        _state.update { state ->
            val allAlbums = state.albums
            // Find this album and all its children
            val idsToToggle = mutableSetOf(album.id)
            for (a in allAlbums) {
                if (AlbumPaths.isDescendant(a.name, album.name)) {
                    idsToToggle.add(a.id)
                }
            }
            val allSelected = idsToToggle.all { it in state.selectedAlbumIds }
            val newSelection = if (allSelected) {
                state.selectedAlbumIds - idsToToggle
            } else {
                state.selectedAlbumIds + idsToToggle
            }
            state.copy(selectedAlbumIds = newSelection)
        }
        viewModelScope.launch { loadNextQuestion() }
    }

    fun selectAllAlbums() {
        _state.update { it.copy(selectedAlbumIds = emptySet()) }
        viewModelScope.launch { loadNextQuestion() }
    }

    private fun loadInitialState() {
        viewModelScope.launch {
            val streak = usageRepository.currentStreak.first()
            val earned = usageRepository.earnedMinutes.first()
            _state.update { it.copy(currentStreak = streak, earnedMinutesToday = earned) }
            refreshUsageStats()
            loadNextQuestion()
        }
    }

    private fun startUsageStatsRefresh() {
        viewModelScope.launch {
            while (true) {
                refreshUsageStats()
                delay(10_000)
            }
        }
    }

    private suspend fun refreshUsageStats() {
        val blockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
        val todayMs = UsageStatsHelper.getTotalBlockedUsageToday(context, blockedPackages).toMillis()
        val thisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(context, blockedPackages).toMillis()
        val daily = blockConfigRepository.getDailyLimitForToday()
        val hourly = blockConfigRepository.getHourlyLimitForNow()
        val earned = usageRepository.earnedMinutes.first()
        _state.update {
            it.copy(
                usedTodayMinutes = todayMs / 60_000,
                usedThisHourMinutes = thisHourMs / 60_000,
                dailyLimit = daily,
                hourlyLimit = hourly,
                earnedMinutesToday = earned
            )
        }
    }

    private suspend fun loadNextQuestion() {
        _state.update { it.copy(isLoading = true) }
        val selectedIds = _state.value.selectedAlbumIds
        val question = if (selectedIds.isNotEmpty()) {
            questionRepository.getNextQuestionForAlbums(selectedIds.toList())
        } else {
            questionRepository.getNextQuestion()
        }
        val css = question?.let { questionRepository.getStyleCss(it) } ?: ""
        val onCooldown = if (question == null) {
            val studyableCount = if (selectedIds.isNotEmpty()) {
                questionRepository.getStudyableCountForAlbums(selectedIds.toList())
            } else {
                questionRepository.getStudyableCount()
            }
            studyableCount > 0
        } else false
        _state.update {
            it.copy(
                currentQuestion = question,
                cardCss = css,
                isAnswerRevealed = false,
                isLoading = false,
                noQuestionsAvailable = question == null,
                allOnCooldown = onCooldown
            )
        }
    }

    fun revealAnswer() {
        _state.update { it.copy(isAnswerRevealed = true) }
    }

    fun markCorrect() {
        val question = _state.value.currentQuestion ?: return
        viewModelScope.launch {
            questionRepository.markCorrect(question)
            val currentStreak = _state.value.currentStreak
            val minutesEarned = usageRepository.recordCorrectAnswer(currentStreak)
            val newStreak = currentStreak + 1
            val newEarned = _state.value.earnedMinutesToday + minutesEarned

            _state.update {
                it.copy(
                    currentStreak = newStreak,
                    earnedMinutesToday = newEarned,
                    sessionCorrect = it.sessionCorrect + 1,
                    lastEarnedAmount = minutesEarned
                )
            }
            loadNextQuestion()
        }
    }

    fun markWrong() {
        val question = _state.value.currentQuestion ?: return
        viewModelScope.launch {
            questionRepository.markWrong(question)
            usageRepository.recordWrongAnswer()

            _state.update {
                it.copy(
                    currentStreak = 0,
                    sessionWrong = it.sessionWrong + 1,
                    lastEarnedAmount = 0
                )
            }
            loadNextQuestion()
        }
    }

    fun showFlagDialog() {
        _state.update { it.copy(showFlagDialog = true) }
    }

    fun dismissFlagDialog() {
        _state.update { it.copy(showFlagDialog = false) }
    }

    fun flagQuestion(reason: String) {
        val question = _state.value.currentQuestion ?: return
        viewModelScope.launch {
            questionRepository.flagQuestion(question, reason)
            _state.update { it.copy(showFlagDialog = false) }
            loadNextQuestion()
        }
    }

    fun skipQuestion() {
        viewModelScope.launch {
            loadNextQuestion()
        }
    }
}
