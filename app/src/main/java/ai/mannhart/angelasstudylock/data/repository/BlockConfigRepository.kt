package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.db.BlockConfigDao
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry
import ai.mannhart.angelasstudylock.data.model.BlockedApp
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlockConfigRepository @Inject constructor(
    private val blockConfigDao: BlockConfigDao
) {
    fun getBlockedApps(): Flow<List<BlockedApp>> = blockConfigDao.getBlockedApps()

    fun getBlockedPackageNames(): Flow<List<String>> = blockConfigDao.getBlockedPackageNames()

    suspend fun getBlockedPackageNamesSnapshot(): List<String> =
        blockConfigDao.getBlockedPackageNamesSnapshot()

    suspend fun setAppBlocked(packageName: String, displayName: String, blocked: Boolean) {
        if (blocked) {
            blockConfigDao.insertBlockedApp(BlockedApp(packageName, displayName, true))
        } else {
            blockConfigDao.removeBlockedApp(packageName)
        }
    }

    // Daily Limits
    fun getDailyLimits(): Flow<List<DailyLimit>> = blockConfigDao.getDailyLimits()

    suspend fun getDailyLimitForToday(): Int {
        val dayOfWeek = LocalDateTime.now().dayOfWeek.toIsoDayNumber()
        return blockConfigDao.getDailyLimit(dayOfWeek)?.maxMinutes ?: DEFAULT_DAILY_LIMIT // should always exist from DB seed
    }

    suspend fun setDailyLimit(dayOfWeek: Int, maxMinutes: Int) {
        blockConfigDao.insertDailyLimit(DailyLimit(dayOfWeek, maxMinutes))
    }

    suspend fun setDailyLimits(limits: List<DailyLimit>) {
        blockConfigDao.insertDailyLimits(limits)
    }

    // Hourly Limits
    fun getHourlyLimits(): Flow<List<HourlyLimit>> = blockConfigDao.getHourlyLimits()

    suspend fun getHourlyLimitForNow(): Int {
        val dayOfWeek = LocalDateTime.now().dayOfWeek.toIsoDayNumber()
        return blockConfigDao.getHourlyLimit(dayOfWeek)?.maxMinutesPerHour ?: DEFAULT_HOURLY_LIMIT // should always exist from DB seed
    }

    suspend fun setHourlyLimit(dayOfWeek: Int, maxMinutesPerHour: Int) {
        blockConfigDao.insertHourlyLimit(HourlyLimit(dayOfWeek, maxMinutesPerHour))
    }

    suspend fun setHourlyLimits(limits: List<HourlyLimit>) {
        blockConfigDao.insertHourlyLimits(limits)
    }

    // Schedule
    fun getAllScheduleEntries(): Flow<List<BlockScheduleEntry>> =
        blockConfigDao.getAllScheduleEntries()

    suspend fun isCurrentlyInBlockWindow(): Boolean {
        val now = LocalDateTime.now()
        val dayOfWeek = now.dayOfWeek.toIsoDayNumber()
        val currentTime = now.toLocalTime()
        val entries = blockConfigDao.getScheduleForDay(dayOfWeek)

        return entries.any { entry ->
            val start = LocalTime.of(entry.startHour, entry.startMinute)
            val end = LocalTime.of(entry.endHour, entry.endMinute)
            if (start.isBefore(end)) {
                currentTime in start..end
            } else {
                // Spans midnight
                currentTime >= start || currentTime <= end
            }
        }
    }

    suspend fun addScheduleEntry(entry: BlockScheduleEntry): Long {
        return blockConfigDao.insertScheduleEntry(entry)
    }

    suspend fun updateScheduleEntry(entry: BlockScheduleEntry) {
        blockConfigDao.updateScheduleEntry(entry)
    }

    suspend fun deleteScheduleEntry(id: Long) {
        blockConfigDao.deleteScheduleEntryById(id)
    }

    private fun DayOfWeek.toIsoDayNumber(): Int = this.value // 1=Monday .. 7=Sunday

    suspend fun clearAll() {
        blockConfigDao.deleteAllBlockedApps()
        blockConfigDao.deleteAllDailyLimits()
        blockConfigDao.deleteAllHourlyLimits()
        blockConfigDao.deleteAllScheduleEntries()
    }

    companion object {
        const val DEFAULT_DAILY_LIMIT = 30
        const val DEFAULT_HOURLY_LIMIT = 15
    }
}
