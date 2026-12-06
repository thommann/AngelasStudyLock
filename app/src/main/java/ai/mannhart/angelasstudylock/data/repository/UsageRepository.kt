package ai.mannhart.angelasstudylock.data.repository

import ai.mannhart.angelasstudylock.shared.Rewards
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
    val minutesPerCorrect: Flow<Int> = usagePreferences.minutesPerCorrect
    val streakLength: Flow<Int> = usagePreferences.streakLength
    val streakBonus: Flow<Int> = usagePreferences.streakBonus
    val wrongCooldownMinutes: Flow<Int> = usagePreferences.wrongCooldownMinutes
    val correctCooldownMinutes: Flow<Int> = usagePreferences.correctCooldownMinutes

    suspend fun getEarnedMinutes(): Int = usagePreferences.earnedMinutes.first()

    suspend fun recordCorrectAnswer(currentStreak: Int): Int {
        val perCorrect = usagePreferences.minutesPerCorrect.first()
        val streakLen = usagePreferences.streakLength.first()
        val bonus = usagePreferences.streakBonus.first()

        val minutesEarned = Rewards.minutesForCorrect(currentStreak, perCorrect, streakLen, bonus)
        val newStreak = currentStreak + 1

        usagePreferences.addEarnedMinutes(minutesEarned)
        usagePreferences.setStreak(newStreak)
        usagePreferences.incrementTotalAnswered()

        return minutesEarned
    }

    suspend fun setMinutesPerCorrect(minutes: Int) = usagePreferences.setMinutesPerCorrect(minutes)
    suspend fun setStreakLength(length: Int) = usagePreferences.setStreakLength(length)
    suspend fun setStreakBonus(bonus: Int) = usagePreferences.setStreakBonus(bonus)
    suspend fun setWrongCooldownMinutes(minutes: Int) = usagePreferences.setWrongCooldownMinutes(minutes)
    suspend fun setCorrectCooldownMinutes(minutes: Int) = usagePreferences.setCorrectCooldownMinutes(minutes)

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

    suspend fun clearAll() = usagePreferences.clearAll()

    suspend fun checkAndResetIfNewDay() {
        usagePreferences.checkAndResetIfNewDay()
    }
}
