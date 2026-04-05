package ai.mannhart.angelasstudylock.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import ai.mannhart.angelasstudylock.data.repository.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StudyState(
    val currentQuestion: Question? = null,
    val isAnswerRevealed: Boolean = false,
    val currentStreak: Int = 0,
    val earnedMinutesToday: Int = 0,
    val sessionCorrect: Int = 0,
    val sessionWrong: Int = 0,
    val lastEarnedAmount: Int = 0,
    val isLoading: Boolean = true,
    val noQuestionsAvailable: Boolean = false,
    val showFlagDialog: Boolean = false
)

@HiltViewModel
class StudyViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val usageRepository: UsageRepository
) : ViewModel() {

    private val _state = MutableStateFlow(StudyState())
    val state: StateFlow<StudyState> = _state

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        viewModelScope.launch {
            val streak = usageRepository.currentStreak.first()
            val earned = usageRepository.earnedMinutes.first()
            _state.update { it.copy(currentStreak = streak, earnedMinutesToday = earned) }
            loadNextQuestion()
        }
    }

    private suspend fun loadNextQuestion() {
        _state.update { it.copy(isLoading = true) }
        val question = questionRepository.getNextQuestion()
        _state.update {
            it.copy(
                currentQuestion = question,
                isAnswerRevealed = false,
                isLoading = false,
                noQuestionsAvailable = question == null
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
