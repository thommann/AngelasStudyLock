package ai.mannhart.angelasstudylock.ui.albums

import ai.mannhart.angelasstudylock.shared.Defaults
import ai.mannhart.angelasstudylock.shared.FlagReasons
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.content.Intent
import android.net.Uri
import ai.mannhart.angelasstudylock.service.AppMonitorService
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.StudyStatus
import ai.mannhart.angelasstudylock.data.repository.AlbumRepository
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import ai.mannhart.angelasstudylock.data.repository.UsageRepository
import ai.mannhart.angelasstudylock.util.AnkiImporter
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AlbumsScreenState(
    val albums: List<Album> = emptyList(),
    val uncategorizedCount: Int = 0,
    val totalCount: Int = 0,
    val flaggedCount: Int = 0,
    val globalStatusCounts: Map<StudyStatus, Int> = emptyMap(),
)

sealed class AlbumDetailTarget {
    data class RealAlbum(val album: Album) : AlbumDetailTarget()
    data object Uncategorized : AlbumDetailTarget()
    /** The Flagged folder, or its subfolder [folder] (see [FlagReasons]) */
    data class Flagged(val folder: String? = null) : AlbumDetailTarget()
}

data class AlbumDetailState(
    val target: AlbumDetailTarget? = null,
    val questions: List<Question> = emptyList(),
    val showRenameDialog: Boolean = false,
    val showDeleteDialog: Boolean = false,
) {
    /**
     * The questions to list. The status filter doesn't apply to flagged questions, as it has
     * no option for them.
     */
    fun visibleQuestions(selectedStatuses: Set<StudyStatus>): List<Question> = when {
        target !is AlbumDetailTarget.Flagged -> questions.filter { it.studyStatus in selectedStatuses }
        target.folder == null -> questions
        else -> questions.filter { FlagReasons.folder(it.flagReason) == target.folder }
    }

    /** Subfolders of the Flagged folder with their number of questions. */
    fun flagFolders(): List<Pair<String, Int>> {
        val counts = questions.groupingBy { FlagReasons.folder(it.flagReason) }.eachCount()
        return FlagReasons.folders(questions.map { it.flagReason }.toTypedArray()).map { it to (counts[it] ?: 0) }
    }
}

@HiltViewModel
class AlbumViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val questionRepository: QuestionRepository,
    private val albumRepository: AlbumRepository,
    private val usageRepository: UsageRepository
) : ViewModel() {

    val state: StateFlow<AlbumsScreenState> = combine(
        albumRepository.getAllAlbums(),
        questionRepository.getTotalCount(),
        questionRepository.getUncategorizedCount(),
        questionRepository.getFlaggedCount(),
        questionRepository.getStatusCounts(),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val albums = values[0] as List<Album>
        val total = values[1] as Int
        val uncategorized = values[2] as Int
        val flagged = values[3] as Int
        @Suppress("UNCHECKED_CAST")
        val statusCounts = values[4] as List<ai.mannhart.angelasstudylock.data.db.StatusCount>
        AlbumsScreenState(
            albums = albums,
            uncategorizedCount = uncategorized,
            totalCount = total,
            flaggedCount = flagged,
            globalStatusCounts = statusCounts.associate { it.studyStatus to it.count },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AlbumsScreenState())

    val albumCounts: StateFlow<Map<Long, Int>> = albumRepository.getAlbumCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val albumStatusCounts: StateFlow<Map<Long?, Map<StudyStatus, Int>>> =
        questionRepository.getAlbumStatusCounts()
            .map { list ->
                list.groupBy { it.albumId }
                    .mapValues { (_, counts) ->
                        counts.associate { it.studyStatus to it.count }
                    }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _detail = MutableStateFlow(AlbumDetailState())
    val detail: StateFlow<AlbumDetailState> = _detail
    private var detailJob: Job? = null

    fun selectAlbum(album: Album) {
        _detail.update { it.copy(target = AlbumDetailTarget.RealAlbum(album), questions = emptyList()) }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            questionRepository.getByAlbumId(album.id).collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun selectUncategorized() {
        _detail.update { it.copy(target = AlbumDetailTarget.Uncategorized, questions = emptyList()) }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            questionRepository.getUncategorized().collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun selectFlagged() {
        _detail.update { it.copy(target = AlbumDetailTarget.Flagged(), questions = emptyList()) }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            questionRepository.getFlagged().collect { questions ->
                _detail.update { it.copy(questions = questions) }
            }
        }
    }

    fun selectFlagFolder(folder: String) {
        _detail.update { it.copy(target = AlbumDetailTarget.Flagged(folder)) }
    }

    /** One level up: from a flag subfolder to the Flagged folder, else to the overview. */
    fun navigateUp() {
        val target = _detail.value.target
        if (target is AlbumDetailTarget.Flagged && target.folder != null) {
            _detail.update { it.copy(target = AlbumDetailTarget.Flagged()) }
        } else {
            clearSelection()
        }
    }

    fun clearSelection() {
        detailJob?.cancel()
        detailJob = null
        _detail.value = AlbumDetailState()
    }

    fun createAlbum(name: String) {
        viewModelScope.launch {
            albumRepository.getOrCreateAlbum(name)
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
            detailJob?.cancel()
            detailJob = null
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

    fun updateQuestion(question: Question) {
        viewModelScope.launch {
            questionRepository.updateQuestion(question)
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

    // --- Reward config ---
    data class RewardConfig(
        val minutesPerCorrect: Int = Defaults.MINUTES_PER_CORRECT,
        val streakLength: Int = Defaults.STREAK_LENGTH,
        val streakBonus: Int = Defaults.STREAK_BONUS,
        val wrongCooldownMinutes: Int = Defaults.WRONG_COOLDOWN_MINUTES,
        val correctCooldownMinutes: Int = Defaults.CORRECT_COOLDOWN_MINUTES
    )

    val rewardState = combine(
        usageRepository.minutesPerCorrect,
        usageRepository.streakLength,
        usageRepository.streakBonus,
        usageRepository.wrongCooldownMinutes,
        usageRepository.correctCooldownMinutes
    ) { values ->
        RewardConfig(
            minutesPerCorrect = values[0] as Int,
            streakLength = values[1] as Int,
            streakBonus = values[2] as Int,
            wrongCooldownMinutes = values[3] as Int,
            correctCooldownMinutes = values[4] as Int
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RewardConfig())

    fun setMinutesPerCorrect(minutes: Int) { viewModelScope.launch { usageRepository.setMinutesPerCorrect(minutes) } }
    fun setStreakLength(length: Int) { viewModelScope.launch { usageRepository.setStreakLength(length) } }
    fun setStreakBonus(bonus: Int) { viewModelScope.launch { usageRepository.setStreakBonus(bonus) } }
    fun setWrongCooldown(minutes: Int) { viewModelScope.launch { usageRepository.setWrongCooldownMinutes(minutes) } }
    fun setCorrectCooldown(minutes: Int) { viewModelScope.launch { usageRepository.setCorrectCooldownMinutes(minutes) } }

    // --- Question import ---
    private val _importState = MutableStateFlow(ImportState())
    val importState: StateFlow<ImportState> = _importState

    data class ImportState(
        val showImportScreen: Boolean = false,
        val isImporting: Boolean = false,
        val importMessage: String? = null,
        val showDeleteAllDialog: Boolean = false,
        val showResetDialog: Boolean = false
    )

    fun showQuestionImport() { _importState.update { it.copy(showImportScreen = true) } }
    fun dismissQuestionImport() { _importState.update { it.copy(showImportScreen = false) } }
    fun clearImportMessage() { _importState.update { it.copy(importMessage = null) } }
    fun showDeleteAllDialog() { _importState.update { it.copy(showDeleteAllDialog = true) } }
    fun dismissDeleteAllDialog() { _importState.update { it.copy(showDeleteAllDialog = false) } }
    fun showResetQuestionsDialog() { _importState.update { it.copy(showResetDialog = true) } }
    fun dismissResetQuestionsDialog() { _importState.update { it.copy(showResetDialog = false) } }

    fun addQuestion(questionText: String, answerText: String) {
        viewModelScope.launch {
            questionRepository.insertQuestion(Question(questionText = questionText, answerText = answerText))
        }
    }

    fun importApkg(uri: Uri) {
        viewModelScope.launch {
            _importState.update { it.copy(isImporting = true, importMessage = null) }
            try {
                val result = withContext(Dispatchers.IO) { AnkiImporter.import(context, uri) }
                for ((deckName, questions) in result.questionsByDeck) {
                    val albumId = albumRepository.getOrCreateAlbum(deckName)
                    val mapped = questions.map { it.copy(albumId = albumId) }
                    questionRepository.insertQuestions(mapped)
                }
                val deckNames = result.questionsByDeck.keys.joinToString(", ") { "'$it'" }
                _importState.update { it.copy(isImporting = false, importMessage = "Imported ${result.totalCount} questions into $deckNames") }
            } catch (e: Exception) {
                _importState.update { it.copy(isImporting = false, importMessage = "Import failed: ${e.message}") }
            }
        }
    }

    fun resetQuestions() {
        viewModelScope.launch {
            usageRepository.setMinutesPerCorrect(Defaults.MINUTES_PER_CORRECT)
            usageRepository.setStreakLength(Defaults.STREAK_LENGTH)
            usageRepository.setStreakBonus(Defaults.STREAK_BONUS)
            AppMonitorService.stop(context)
            context.deleteDatabase("studylock.db")
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
            // Kill the process so Hilt recreates the DB singleton on restart.
            // exitProcess/Runtime.exit race with the activity launch; killProcess
            // lets the system finish delivering the intent first.
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
}
