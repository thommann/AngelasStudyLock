package ai.mannhart.angelasstudylock.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry
import ai.mannhart.angelasstudylock.data.model.BlockedApp
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockConfigDao {

    // Blocked Apps
    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1")
    fun getBlockedApps(): Flow<List<BlockedApp>>

    @Query("SELECT packageName FROM blocked_apps WHERE isBlocked = 1")
    fun getBlockedPackageNames(): Flow<List<String>>

    @Query("SELECT packageName FROM blocked_apps WHERE isBlocked = 1")
    suspend fun getBlockedPackageNamesSnapshot(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBlockedApp(app: BlockedApp)

    @Delete
    suspend fun deleteBlockedApp(app: BlockedApp)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun removeBlockedApp(packageName: String)

    // Daily Limits
    @Query("SELECT * FROM daily_limits ORDER BY dayOfWeek")
    fun getDailyLimits(): Flow<List<DailyLimit>>

    @Query("SELECT * FROM daily_limits WHERE dayOfWeek = :dayOfWeek")
    suspend fun getDailyLimit(dayOfWeek: Int): DailyLimit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyLimit(limit: DailyLimit)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyLimits(limits: List<DailyLimit>)

    // Hourly Limits
    @Query("SELECT * FROM hourly_limits ORDER BY dayOfWeek")
    fun getHourlyLimits(): Flow<List<HourlyLimit>>

    @Query("SELECT * FROM hourly_limits WHERE dayOfWeek = :dayOfWeek")
    suspend fun getHourlyLimit(dayOfWeek: Int): HourlyLimit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHourlyLimit(limit: HourlyLimit)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHourlyLimits(limits: List<HourlyLimit>)

    // Block Schedule
    @Query("SELECT * FROM block_schedule_entries WHERE dayOfWeek = :dayOfWeek AND enabled = 1")
    suspend fun getScheduleForDay(dayOfWeek: Int): List<BlockScheduleEntry>

    @Query("SELECT * FROM block_schedule_entries ORDER BY dayOfWeek, startHour, startMinute")
    fun getAllScheduleEntries(): Flow<List<BlockScheduleEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleEntry(entry: BlockScheduleEntry): Long

    @Update
    suspend fun updateScheduleEntry(entry: BlockScheduleEntry)

    @Delete
    suspend fun deleteScheduleEntry(entry: BlockScheduleEntry)

    @Query("DELETE FROM block_schedule_entries WHERE id = :id")
    suspend fun deleteScheduleEntryById(id: Long)

    @Query("DELETE FROM blocked_apps")
    suspend fun deleteAllBlockedApps()

    @Query("DELETE FROM daily_limits")
    suspend fun deleteAllDailyLimits()

    @Query("DELETE FROM hourly_limits")
    suspend fun deleteAllHourlyLimits()

    @Query("DELETE FROM block_schedule_entries")
    suspend fun deleteAllScheduleEntries()
}
