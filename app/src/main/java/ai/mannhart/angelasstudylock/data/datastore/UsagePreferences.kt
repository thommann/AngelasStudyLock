package ai.mannhart.angelasstudylock.data.datastore

import ai.mannhart.angelasstudylock.shared.Rewards
import ai.mannhart.angelasstudylock.shared.Defaults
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
        val MEDIA_ACCESS_SKIPPED = booleanPreferencesKey("media_access_skipped")
        val MINUTES_PER_CORRECT = intPreferencesKey("minutes_per_correct")
        val STREAK_LENGTH = intPreferencesKey("streak_length")
        val STREAK_BONUS = intPreferencesKey("streak_bonus")

        const val DEFAULT_MINUTES_PER_CORRECT = Defaults.MINUTES_PER_CORRECT
        const val DEFAULT_STREAK_LENGTH = Defaults.STREAK_LENGTH
        const val DEFAULT_STREAK_BONUS = Defaults.STREAK_BONUS
        val WRONG_COOLDOWN_MINUTES = intPreferencesKey("wrong_cooldown_minutes")
        val CORRECT_COOLDOWN_MINUTES = intPreferencesKey("correct_cooldown_minutes")
        const val DEFAULT_WRONG_COOLDOWN = Defaults.WRONG_COOLDOWN_MINUTES
        const val DEFAULT_CORRECT_COOLDOWN = Defaults.CORRECT_COOLDOWN_MINUTES
    }

    val earnedMinutes: Flow<Int> = dataStore.data.map { it[EARNED_MINUTES] ?: 0 }
    val currentStreak: Flow<Int> = dataStore.data.map { it[CURRENT_STREAK] ?: 0 }
    val totalAnsweredToday: Flow<Int> = dataStore.data.map { it[TOTAL_ANSWERED_TODAY] ?: 0 }
    val serviceEnabled: Flow<Boolean> = dataStore.data.map { it[SERVICE_ENABLED] ?: false }
    val mediaAccessSkipped: Flow<Boolean> = dataStore.data.map { it[MEDIA_ACCESS_SKIPPED] ?: false }
    val minutesPerCorrect: Flow<Int> = dataStore.data.map { it[MINUTES_PER_CORRECT] ?: DEFAULT_MINUTES_PER_CORRECT }
    val streakLength: Flow<Int> = dataStore.data.map { it[STREAK_LENGTH] ?: DEFAULT_STREAK_LENGTH }
    val streakBonus: Flow<Int> = dataStore.data.map { it[STREAK_BONUS] ?: DEFAULT_STREAK_BONUS }
    val wrongCooldownMinutes: Flow<Int> = dataStore.data.map { it[WRONG_COOLDOWN_MINUTES] ?: DEFAULT_WRONG_COOLDOWN }
    val correctCooldownMinutes: Flow<Int> = dataStore.data.map { it[CORRECT_COOLDOWN_MINUTES] ?: DEFAULT_CORRECT_COOLDOWN }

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

    suspend fun setMediaAccessSkipped(skipped: Boolean) {
        dataStore.edit { it[MEDIA_ACCESS_SKIPPED] = skipped }
    }

    suspend fun setMinutesPerCorrect(minutes: Int) {
        dataStore.edit { it[MINUTES_PER_CORRECT] = Rewards.clampMinutesPerCorrect(minutes) }
    }

    suspend fun setStreakLength(length: Int) {
        dataStore.edit { it[STREAK_LENGTH] = Rewards.clampStreakLength(length) }
    }

    suspend fun setStreakBonus(bonus: Int) {
        dataStore.edit { it[STREAK_BONUS] = Rewards.clampStreakBonus(bonus) }
    }

    suspend fun setWrongCooldownMinutes(minutes: Int) {
        dataStore.edit { it[WRONG_COOLDOWN_MINUTES] = Rewards.clampCooldown(minutes) }
    }

    suspend fun setCorrectCooldownMinutes(minutes: Int) {
        dataStore.edit { it[CORRECT_COOLDOWN_MINUTES] = Rewards.clampCooldown(minutes) }
    }

    suspend fun resetDaily() {
        dataStore.edit { prefs ->
            prefs[EARNED_MINUTES] = 0
            prefs[CURRENT_STREAK] = 0
            prefs[TOTAL_ANSWERED_TODAY] = 0
            prefs[LAST_RESET_DATE] = LocalDate.now().toString()
        }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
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
