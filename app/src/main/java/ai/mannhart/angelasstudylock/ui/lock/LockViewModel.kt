package ai.mannhart.angelasstudylock.ui.lock

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ai.mannhart.angelasstudylock.data.db.QuoteDao
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry
import ai.mannhart.angelasstudylock.data.model.BlockedApp
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import ai.mannhart.angelasstudylock.data.model.Quote
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.data.repository.UsageRepository
import ai.mannhart.angelasstudylock.service.AppMonitorService
import ai.mannhart.angelasstudylock.util.UsageStatsHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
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

data class LockData(
    val serviceEnabled: Boolean = false,
    val blockedApps: List<BlockedApp> = emptyList(),
    val dailyLimits: List<DailyLimit> = emptyList(),
    val hourlyLimits: List<HourlyLimit> = emptyList(),
    val scheduleEntries: List<BlockScheduleEntry> = emptyList(),
    val quotes: List<Quote> = emptyList(),
)

data class LockUiState(
    val showAppPicker: Boolean = false,
    val showScheduleEditor: Boolean = false,
    val showQuoteEditor: Boolean = false,
    val installedApps: List<InstalledApp> = emptyList(),
    val appSearchQuery: String = "",
    val showResetDialog: Boolean = false,
    val anyLimitReached: Boolean = false
)

@HiltViewModel
class LockViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val blockConfigRepository: BlockConfigRepository,
    private val usageRepository: UsageRepository,
    private val quoteDao: QuoteDao
) : ViewModel() {

    val state: StateFlow<LockData> = combine(
        usageRepository.serviceEnabled,
        blockConfigRepository.getBlockedApps(),
        blockConfigRepository.getDailyLimits(),
        blockConfigRepository.getHourlyLimits(),
        blockConfigRepository.getAllScheduleEntries(),
        quoteDao.getAll()
    ) { values ->
        LockData(
            serviceEnabled = values[0] as Boolean,
            blockedApps = @Suppress("UNCHECKED_CAST") (values[1] as List<BlockedApp>),
            dailyLimits = @Suppress("UNCHECKED_CAST") (values[2] as List<DailyLimit>),
            hourlyLimits = @Suppress("UNCHECKED_CAST") (values[3] as List<HourlyLimit>),
            scheduleEntries = @Suppress("UNCHECKED_CAST") (values[4] as List<BlockScheduleEntry>),
            quotes = @Suppress("UNCHECKED_CAST") (values[5] as List<Quote>),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LockData())

    private val _uiState = MutableStateFlow(LockUiState())
    val uiState: StateFlow<LockUiState> = _uiState

    init {
        startLimitCheck()
    }

    private fun startLimitCheck() {
        viewModelScope.launch {
            while (true) {
                refreshLimitReached()
                delay(10_000)
            }
        }
    }

    private suspend fun refreshLimitReached() {
        val blockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
        if (blockedPackages.isEmpty()) {
            _uiState.update { it.copy(anyLimitReached = false) }
            return
        }
        val todayMs = UsageStatsHelper.getTotalBlockedUsageToday(context, blockedPackages).toMillis()
        val thisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(context, blockedPackages).toMillis()
        val dailyLimit = blockConfigRepository.getDailyLimitForToday()
        val hourlyLimit = blockConfigRepository.getHourlyLimitForNow()
        val inBlockWindow = blockConfigRepository.isCurrentlyInBlockWindow()
        val reached = inBlockWindow || todayMs / 60_000 >= dailyLimit || thisHourMs / 60_000 >= hourlyLimit
        _uiState.update { it.copy(anyLimitReached = reached) }
    }

    fun toggleService(enabled: Boolean) {
        viewModelScope.launch {
            // Don't allow disabling when a limit is reached
            if (!enabled && _uiState.value.anyLimitReached) return@launch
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
            it.copy(showAppPicker = false, showScheduleEditor = false, showQuoteEditor = false, appSearchQuery = "")
        }
    }

    // App picker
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
        // Don't allow removing apps from block list when service is enabled
        if (app.isBlocked && state.value.serviceEnabled) return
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

    // Limits
    fun setDailyLimit(dayOfWeek: Int, minutes: Int) {
        if (_uiState.value.anyLimitReached) return
        viewModelScope.launch { blockConfigRepository.setDailyLimit(dayOfWeek, minutes) }
    }

    fun setHourlyLimit(dayOfWeek: Int, minutes: Int) {
        if (_uiState.value.anyLimitReached) return
        viewModelScope.launch { blockConfigRepository.setHourlyLimit(dayOfWeek, minutes) }
    }

    // Schedule
    fun showScheduleEditor() {
        if (_uiState.value.anyLimitReached) return
        _uiState.update { it.copy(showScheduleEditor = true) }
    }
    fun dismissScheduleEditor() { _uiState.update { it.copy(showScheduleEditor = false) } }

    fun addScheduleEntry(entry: BlockScheduleEntry) {
        if (_uiState.value.anyLimitReached) return
        viewModelScope.launch { blockConfigRepository.addScheduleEntry(entry) }
    }

    fun deleteScheduleEntry(id: Long) {
        if (_uiState.value.anyLimitReached) return
        viewModelScope.launch { blockConfigRepository.deleteScheduleEntry(id) }
    }

    // Quotes
    fun showQuoteEditor() { _uiState.update { it.copy(showQuoteEditor = true) } }
    fun dismissQuoteEditor() { _uiState.update { it.copy(showQuoteEditor = false) } }

    fun addQuote(text: String) {
        viewModelScope.launch { quoteDao.insert(Quote(text = text)) }
    }

    fun deleteQuote(id: Long) {
        viewModelScope.launch { quoteDao.deleteById(id) }
    }

    // Reset lock settings
    fun showResetDialog() { _uiState.update { it.copy(showResetDialog = true) } }
    fun dismissResetDialog() { _uiState.update { it.copy(showResetDialog = false) } }

    fun resetLockSettings() {
        viewModelScope.launch {
            AppMonitorService.stop(context)
            usageRepository.clearAll()
            blockConfigRepository.clearAll()
            quoteDao.deleteAll()
            _uiState.value = LockUiState()
        }
    }
}
