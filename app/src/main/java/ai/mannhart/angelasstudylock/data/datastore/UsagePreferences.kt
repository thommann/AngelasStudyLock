package ai.mannhart.angelasstudylock.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "usage_preferences")

@Singleton
class UsagePreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    companion object {
        val EARNED_MINUTES = intPreferencesKey("earned_minutes")
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val TOTAL_ANSWERED_TODAY = intPreferencesKey("total_answered_today")
        val LAST_RESET_DATE = stringPreferencesKey("last_reset_date")
        val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
    }

    val earnedMinutes: Flow<Int> = dataStore.data.map { it[EARNED_MINUTES] ?: 0 }
    val currentStreak: Flow<Int> = dataStore.data.map { it[CURRENT_STREAK] ?: 0 }
    val totalAnsweredToday: Flow<Int> = dataStore.data.map { it[TOTAL_ANSWERED_TODAY] ?: 0 }
    val serviceEnabled: Flow<Boolean> = dataStore.data.map { it[SERVICE_ENABLED] ?: false }

    suspend fun addEarnedMinutes(minutes: Int) {
        dataStore.edit { prefs ->
            val current = prefs[EARNED_MINUTES] ?: 0
            prefs[EARNED_MINUTES] = current + minutes
        }
    }

    suspend fun deductEarnedMinutes(minutes: Int) {
        dataStore.edit { prefs ->
            val current = prefs[EARNED_MINUTES] ?: 0
            prefs[EARNED_MINUTES] = (current - minutes).coerceAtLeast(0)
        }
    }

    suspend fun setStreak(streak: Int) {
        dataStore.edit { it[CURRENT_STREAK] = streak }
    }

    suspend fun incrementTotalAnswered() {
        dataStore.edit { prefs ->
            val current = prefs[TOTAL_ANSWERED_TODAY] ?: 0
            prefs[TOTAL_ANSWERED_TODAY] = current + 1
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        dataStore.edit { it[SERVICE_ENABLED] = enabled }
    }

    suspend fun resetDaily() {
        dataStore.edit { prefs ->
            prefs[EARNED_MINUTES] = 0
            prefs[CURRENT_STREAK] = 0
            prefs[TOTAL_ANSWERED_TODAY] = 0
            prefs[LAST_RESET_DATE] = LocalDate.now().toString()
        }
    }

    suspend fun checkAndResetIfNewDay() {
        dataStore.edit { prefs ->
            val lastReset = prefs[LAST_RESET_DATE]
            val today = LocalDate.now().toString()
            if (lastReset != today) {
                prefs[EARNED_MINUTES] = 0
                prefs[CURRENT_STREAK] = 0
                prefs[TOTAL_ANSWERED_TODAY] = 0
                prefs[LAST_RESET_DATE] = today
            }
        }
    }
}
