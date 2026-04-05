package ai.mannhart.angelasstudylock.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import ai.mannhart.angelasstudylock.MainActivity
import ai.mannhart.angelasstudylock.StudyLockApplication
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.data.datastore.dataStore
import ai.mannhart.angelasstudylock.data.db.AppDatabase
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.util.UsageStatsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.room.Room

class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlayManager: BlockOverlayManager? = null
    private var isMonitoring = false

    // We create these directly instead of Hilt injection since Services
    // need special handling with foreground services
    private lateinit var blockConfigRepository: BlockConfigRepository
    private lateinit var usagePreferences: UsagePreferences

    override fun onCreate() {
        super.onCreate()
        overlayManager = BlockOverlayManager(this)

        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "studylock.db")
            .build()
        blockConfigRepository = BlockConfigRepository(db.blockConfigDao())
        usagePreferences = UsagePreferences(applicationContext.dataStore)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())

        if (!isMonitoring) {
            isMonitoring = true
            startMonitoringLoop()
        }

        return START_STICKY
    }

    private fun startMonitoringLoop() {
        serviceScope.launch {
            while (true) {
                try {
                    checkForegroundApp()
                } catch (_: Exception) {
                    // Don't let an exception kill the monitoring loop
                }
                val interval = getPollingInterval()
                delay(interval)
            }
        }
    }

    private suspend fun checkForegroundApp() {
        val foregroundPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext) ?: return

        // Don't block ourselves
        if (foregroundPkg == packageName) {
            overlayManager?.hideBlockScreen()
            return
        }

        val blockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
        if (foregroundPkg !in blockedPackages) {
            overlayManager?.hideBlockScreen()
            return
        }

        // Check if in a schedule block window
        val inBlockWindow = blockConfigRepository.isCurrentlyInBlockWindow()

        // Get usage and limits
        val usedToday = UsageStatsHelper.getUsageForPackageToday(applicationContext, foregroundPkg)
        val usedMinutes = usedToday.toMinutes()
        val dailyLimit = blockConfigRepository.getDailyLimitForToday()
        val earnedMinutes = usagePreferences.earnedMinutes.first()

        val totalAllowed = dailyLimit + earnedMinutes

        val shouldBlock = inBlockWindow || usedMinutes >= totalAllowed

        if (shouldBlock) {
            overlayManager?.showBlockScreen(
                packageName = foregroundPkg,
                usedMinutes = usedMinutes,
                dailyLimitMinutes = dailyLimit,
                earnedMinutes = earnedMinutes
            )
        } else {
            overlayManager?.hideBlockScreen()
        }
    }

    private fun getPollingInterval(): Long {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        return if (pm.isInteractive) 1000L else 5000L
    }

    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, StudyLockApplication.MONITOR_CHANNEL_ID)
            .setContentTitle("StudyLock Active")
            .setContentText("Monitoring app usage")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isMonitoring = false
        overlayManager?.hideBlockScreen()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AppMonitorService::class.java))
        }
    }
}
