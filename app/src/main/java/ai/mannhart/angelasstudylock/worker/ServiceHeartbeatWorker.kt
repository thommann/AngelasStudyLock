package ai.mannhart.angelasstudylock.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.service.AppMonitorService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class ServiceHeartbeatWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val usagePreferences: UsagePreferences
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val serviceEnabled = usagePreferences.serviceEnabled.first()
        if (serviceEnabled && !AppMonitorService.isRunning) {
            AppMonitorService.start(applicationContext)
        }
        return Result.success()
    }
}
