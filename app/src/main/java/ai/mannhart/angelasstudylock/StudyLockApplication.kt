package ai.mannhart.angelasstudylock

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import ai.mannhart.angelasstudylock.worker.DailyResetWorker
import ai.mannhart.angelasstudylock.worker.ServiceHeartbeatWorker
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class StudyLockApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    companion object {
        const val MONITOR_CHANNEL_ID = "app_monitor"
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        scheduleWorkers()
    }

    private fun createNotificationChannels() {
        val channel = NotificationChannel(
            MONITOR_CHANNEL_ID,
            "App Monitor",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Shows app usage stats and blocking status"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        // Delete and recreate to pick up importance changes
        nm.deleteNotificationChannel(MONITOR_CHANNEL_ID)
        nm.createNotificationChannel(channel)
    }

    private fun scheduleWorkers() {
        // Heartbeat: restart monitoring service if killed
        val heartbeat = PeriodicWorkRequestBuilder<ServiceHeartbeatWorker>(
            15, TimeUnit.MINUTES
        ).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "heartbeat",
            ExistingPeriodicWorkPolicy.KEEP,
            heartbeat
        )

        // Daily reset at 03:00
        DailyResetWorker.schedule(this)
    }
}
