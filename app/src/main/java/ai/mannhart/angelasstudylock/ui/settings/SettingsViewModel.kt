package ai.mannhart.angelasstudylock.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.db.AppDatabase
import ai.mannhart.angelasstudylock.data.db.QuoteDao
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry
import ai.mannhart.angelasstudylock.data.model.BlockedApp
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.util.AnkiImporter
import android.net.Uri
import ai.mannhart.angelasstudylock.data.model.Quote
import ai.mannhart.angelasstudylock.data.repository.AlbumRepository
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.data.repository.QuestionRepository
import ai.mannhart.angelasstudylock.data.repository.UsageRepository
import ai.mannhart.angelasstudylock.service.AppMonitorService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InstalledApp(
    val packageName: String,
    val displayName: String,
    val isBlocked: Boolean
)

data class SettingsData(
    val serviceEnabled: Boolean = false,
    val blockedApps: List<BlockedApp> = emptyList(),
    val dailyLimits: List<DailyLimit> = emptyList(),
    val hourlyLimits: List<HourlyLimit> = emptyList(),
    val scheduleEntries: List<BlockScheduleEntry> = emptyList(),
    val minutesPerCorrect: Int = 1,
    val streakLength: Int = 10,
    val streakBonus: Int = 10,
    val quotes: List<Quote> = emptyList(),
)

data class SettingsUiState(
    val showAppPicker: Boolean = false,
    val showQuestionImport: Boolean = false,
    val showScheduleEditor: Boolean = false,
    val showQuoteEditor: Boolean = false,
    val installedApps: List<InstalledApp> = emptyList(),
    val appSearchQuery: String = "",
    val isImporting: Boolean = false,
    val importMessage: String? = null,
    val showDeleteAllDialog: Boolean = false,
    val showFactoryResetDialog: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val blockConfigRepository: BlockConfigRepository,
    private val usageRepository: UsageRepository,
    private val questionRepository: QuestionRepository,
    private val albumRepository: AlbumRepository,
    private val quoteDao: QuoteDao,
    private val database: AppDatabase
) : ViewModel() {

    private val blockingState = combine(
        usageRepository.serviceEnabled,
        blockConfigRepository.getBlockedApps(),
        blockConfigRepository.getDailyLimits(),
        blockConfigRepository.getHourlyLimits(),
        blockConfigRepository.getAllScheduleEntries()
    ) { enabled, blocked, daily, hourly, schedule ->
        SettingsData(
            serviceEnabled = enabled,
            blockedApps = blocked,
            dailyLimits = daily,
            hourlyLimits = hourly,
            scheduleEntries = schedule
        )
    }

    private val rewardState = combine(
        usageRepository.minutesPerCorrect,
        usageRepository.streakLength,
        usageRepository.streakBonus
    ) { perCorrect, streakLen, bonus ->
        Triple(perCorrect, streakLen, bonus)
    }

    val state: StateFlow<SettingsData> = combine(blockingState, rewardState, quoteDao.getAll()) { blocking, (perCorrect, streakLen, bonus), quotes ->
        blocking.copy(
            minutesPerCorrect = perCorrect,
            streakLength = streakLen,
            streakBonus = bonus,
            quotes = quotes
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsData())

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState

    fun toggleService(enabled: Boolean) {
        viewModelScope.launch {
            usageRepository.setServiceEnabled(enabled)
            if (enabled) {
                AppMonitorService.start(context)
            } else {
                AppMonitorService.stop(context)
            }
        }
    }

    fun resetToHome() {
        _uiState.update {
            it.copy(showAppPicker = false, showQuestionImport = false, showScheduleEditor = false, showQuoteEditor = false, appSearchQuery = "")
        }
    }

    fun showAppPicker() {
        viewModelScope.launch {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
            val blockedSet = state.value.blockedApps.map { it.packageName }.toSet()

            val apps = resolveInfos
                .map { ri ->
                    InstalledApp(
                        packageName = ri.activityInfo.packageName,
                        displayName = ri.loadLabel(pm).toString(),
                        isBlocked = ri.activityInfo.packageName in blockedSet
                    )
                }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .sortedBy { it.displayName.lowercase() }

            _uiState.update { it.copy(showAppPicker = true, installedApps = apps) }
        }
    }

    fun dismissAppPicker() {
        _uiState.update { it.copy(showAppPicker = false, appSearchQuery = "") }
    }

    fun updateAppSearch(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun toggleAppBlocked(app: InstalledApp) {
        viewModelScope.launch {
            blockConfigRepository.setAppBlocked(app.packageName, app.displayName, !app.isBlocked)
            _uiState.update { state ->
                state.copy(
                    installedApps = state.installedApps.map {
                        if (it.packageName == app.packageName) it.copy(isBlocked = !it.isBlocked) else it
                    }
                )
            }
        }
    }

    fun setDailyLimit(dayOfWeek: Int, minutes: Int) {
        viewModelScope.launch {
            blockConfigRepository.setDailyLimit(dayOfWeek, minutes)
        }
    }

    fun setHourlyLimit(dayOfWeek: Int, minutes: Int) {
        viewModelScope.launch {
            blockConfigRepository.setHourlyLimit(dayOfWeek, minutes)
        }
    }

    fun addScheduleEntry(entry: BlockScheduleEntry) {
        viewModelScope.launch {
            blockConfigRepository.addScheduleEntry(entry)
        }
    }

    fun deleteScheduleEntry(id: Long) {
        viewModelScope.launch {
            blockConfigRepository.deleteScheduleEntry(id)
        }
    }

    fun setMinutesPerCorrect(minutes: Int) {
        viewModelScope.launch { usageRepository.setMinutesPerCorrect(minutes) }
    }

    fun setStreakLength(length: Int) {
        viewModelScope.launch { usageRepository.setStreakLength(length) }
    }

    fun setStreakBonus(bonus: Int) {
        viewModelScope.launch { usageRepository.setStreakBonus(bonus) }
    }

    fun showQuoteEditor() {
        _uiState.update { it.copy(showQuoteEditor = true) }
    }

    fun dismissQuoteEditor() {
        _uiState.update { it.copy(showQuoteEditor = false) }
    }

    fun addQuote(text: String) {
        viewModelScope.launch { quoteDao.insert(Quote(text = text)) }
    }

    fun deleteQuote(id: Long) {
        viewModelScope.launch { quoteDao.deleteById(id) }
    }

    fun showQuestionImport() {
        _uiState.update { it.copy(showQuestionImport = true) }
    }

    fun dismissQuestionImport() {
        _uiState.update { it.copy(showQuestionImport = false) }
    }

    fun addQuestion(questionText: String, answerText: String, topicTag: String) {
        viewModelScope.launch {
            questionRepository.insertQuestion(
                Question(
                    questionText = questionText,
                    answerText = answerText,
                    topicTag = topicTag
                )
            )
        }
    }

    fun importApkg(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, importMessage = null) }
            try {
                val result = AnkiImporter.import(context, uri)
                for ((deckName, questions) in result.questionsByDeck) {
                    val albumId = albumRepository.getOrCreateAlbum(deckName)
                    val mapped = questions.map { it.copy(albumId = albumId) }
                    questionRepository.insertQuestions(mapped)
                }
                val deckNames = result.questionsByDeck.keys.joinToString(", ") { "'$it'" }
                _uiState.update {
                    it.copy(isImporting = false, importMessage = "Imported ${result.totalCount} questions into $deckNames")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isImporting = false, importMessage = "Import failed: ${e.message}")
                }
            }
        }
    }

    fun clearImportMessage() {
        _uiState.update { it.copy(importMessage = null) }
    }

    fun showDeleteAllDialog() {
        _uiState.update { it.copy(showDeleteAllDialog = true) }
    }

    fun dismissDeleteAllDialog() {
        _uiState.update { it.copy(showDeleteAllDialog = false) }
    }

    fun deleteAllQuestions() {
        viewModelScope.launch {
            questionRepository.deleteAllQuestions()
            albumRepository.deleteAllAlbums()
        }
    }

    fun showFactoryResetDialog() {
        _uiState.update { it.copy(showFactoryResetDialog = true) }
    }

    fun dismissFactoryResetDialog() {
        _uiState.update { it.copy(showFactoryResetDialog = false) }
    }

    fun factoryReset() {
        viewModelScope.launch {
            AppMonitorService.stop(context)
            usageRepository.clearAll()
            database.close()
            context.deleteDatabase("studylock.db")
            // Restart the app to reinitialize all ViewModels and re-seed data
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
            Runtime.getRuntime().exit(0)
        }
    }

    fun showScheduleEditor() {
        _uiState.update { it.copy(showScheduleEditor = true) }
    }

    fun dismissScheduleEditor() {
        _uiState.update { it.copy(showScheduleEditor = false) }
    }
}
