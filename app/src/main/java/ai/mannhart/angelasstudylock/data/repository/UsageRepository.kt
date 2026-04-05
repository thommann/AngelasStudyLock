package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UsageRepository @Inject constructor(
    private val usagePreferences: UsagePreferences
) {
    val earnedMinutes: Flow<Int> = usagePreferences.earnedMinutes
    val currentStreak: Flow<Int> = usagePreferences.currentStreak
    val totalAnsweredToday: Flow<Int> = usagePreferences.totalAnsweredToday
    val serviceEnabled: Flow<Boolean> = usagePreferences.serviceEnabled

    suspend fun getEarnedMinutes(): Int = usagePreferences.earnedMinutes.first()

    suspend fun recordCorrectAnswer(currentStreak: Int): Int {
        var minutesEarned = 1
        val newStreak = currentStreak + 1

        // 10-streak bonus
        if (newStreak % 10 == 0) {
            minutesEarned += 10
        }

        usagePreferences.addEarnedMinutes(minutesEarned)
        usagePreferences.setStreak(newStreak)
        usagePreferences.incrementTotalAnswered()

        return minutesEarned
    }

    suspend fun deductEarnedMinutes(minutes: Int) {
        usagePreferences.deductEarnedMinutes(minutes)
    }

    suspend fun recordWrongAnswer() {
        usagePreferences.setStreak(0)
        usagePreferences.incrementTotalAnswered()
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        usagePreferences.setServiceEnabled(enabled)
    }

    suspend fun resetDaily() {
        usagePreferences.resetDaily()
    }

    suspend fun checkAndResetIfNewDay() {
        usagePreferences.checkAndResetIfNewDay()
    }
}
