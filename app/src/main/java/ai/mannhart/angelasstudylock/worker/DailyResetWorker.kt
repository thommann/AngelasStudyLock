package ai.mannhart.angelasstudylock.worker

import ai.mannhart.angelasstudylock.shared.Defaults
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@HiltWorker
class DailyResetWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val usagePreferences: UsagePreferences
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        usagePreferences.resetDaily()
        scheduleNext(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "daily_reset"

        fun schedule(context: Context) {
            val now = LocalDateTime.now()
            val nextReset = if (now.toLocalTime().isBefore(LocalTime.of(Defaults.DAY_RESET_HOUR, 0))) {
                LocalDate.now().atTime(Defaults.DAY_RESET_HOUR, 0)
            } else {
                LocalDate.now().plusDays(1).atTime(Defaults.DAY_RESET_HOUR, 0)
            }
            val delay = Duration.between(now, nextReset)

            val request = OneTimeWorkRequestBuilder<DailyResetWorker>()
                .setInitialDelay(delay)
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun scheduleNext(context: Context) = schedule(context)
    }
}
