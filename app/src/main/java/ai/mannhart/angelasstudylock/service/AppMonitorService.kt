package ai.mannhart.angelasstudylock.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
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

    private lateinit var blockConfigRepository: BlockConfigRepository
    private lateinit var usagePreferences: UsagePreferences

    // Track current foreground session (UsageStatsManager only updates on app background)
    private var trackedPackage: String? = null
    private var trackedSinceMs: Long = 0L
    private var screenOn: Boolean = true
    private var accumulatedBeforeScreenOff: Long = 0L

    // Earned minutes consumption tracking
    private var consumptionStartMs: Long = 0L
    private var minutesConsumedThisSession: Int = 0

    // Notification dedup
    private var lastNotificationText: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    if (trackedPackage != null && trackedSinceMs > 0) {
                        accumulatedBeforeScreenOff += System.currentTimeMillis() - trackedSinceMs
                        trackedSinceMs = 0L
                    }
                    resetConsumption()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    if (trackedPackage != null) {
                        trackedSinceMs = System.currentTimeMillis()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        overlayManager = BlockOverlayManager(this)

        val db = Room.databaseBuilder(applicationContext, AppDatabase::class.java, "studylock.db")
            .build()
        blockConfigRepository = BlockConfigRepository(db.blockConfigDao())
        usagePreferences = UsagePreferences(applicationContext.dataStore)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification("StudyLock Active", "Monitoring app usage"))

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
                    if (screenOn) {
                        checkForegroundApp()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in monitoring loop", e)
                }
                val interval = if (screenOn) 1000L else 5000L
                delay(interval)
            }
        }
    }

    private suspend fun checkForegroundApp() {
        val foregroundPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext)

        // Always fetch current limits and earned minutes for the notification
        val dailyLimit = blockConfigRepository.getDailyLimitForToday()
        val hourlyLimit = blockConfigRepository.getHourlyLimitForNow()
        val earnedMinutes = usagePreferences.earnedMinutes.first()

        // No foreground app detected
        if (foregroundPkg == null) {
            updateNotification("StudyLock Active",
                "Daily: —/${dailyLimit}m | Hourly: —/${hourlyLimit}m | Earned: ${earnedMinutes}m")
            return
        }

        // Don't block ourselves
        if (foregroundPkg == packageName) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active",
                "Daily: —/${dailyLimit}m | Hourly: —/${hourlyLimit}m | Earned: ${earnedMinutes}m")
            return
        }

        val blockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
        if (foregroundPkg !in blockedPackages) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active",
                "Daily: —/${dailyLimit}m | Hourly: —/${hourlyLimit}m | Earned: ${earnedMinutes}m")
            return
        }

        // --- Blocked app is in the foreground ---

        val now = System.currentTimeMillis()
        val isOverlayShowing = overlayManager?.isShowing() == true

        // Track session time, but freeze when overlay is showing
        if (trackedPackage != foregroundPkg) {
            trackedPackage = foregroundPkg
            trackedSinceMs = now
            accumulatedBeforeScreenOff = 0L
            resetConsumption()
        }

        // Don't advance session timer while block screen is showing
        val activeSessionMs = if (isOverlayShowing) {
            accumulatedBeforeScreenOff // frozen
        } else {
            accumulatedBeforeScreenOff +
                if (trackedSinceMs > 0) now - trackedSinceMs else 0L
        }

        // Check schedule block
        val inBlockWindow = blockConfigRepository.isCurrentlyInBlockWindow()

        // Get usage stats
        val recordedToday = UsageStatsHelper.getUsageForPackageToday(applicationContext, foregroundPkg)
        val recordedThisHour = UsageStatsHelper.getUsageForPackageThisHour(applicationContext, foregroundPkg)

        val usedMinutesToday = (recordedToday.toMillis() + activeSessionMs) / 60_000
        val usedMinutesThisHour = (recordedThisHour.toMillis() + activeSessionMs) / 60_000

        // dailyLimit, hourlyLimit, earnedMinutes already fetched above

        val dailyExceeded = usedMinutesToday >= dailyLimit
        val hourlyExceeded = usedMinutesThisHour >= hourlyLimit
        val anyLimitExceeded = dailyExceeded || hourlyExceeded

        Log.d(TAG, "pkg=$foregroundPkg session=${activeSessionMs/1000}s " +
                "today=${usedMinutesToday}m/${dailyLimit}m " +
                "hour=${usedMinutesThisHour}m/${hourlyLimit}m " +
                "earned=${earnedMinutes}m consuming=${consumptionStartMs > 0} " +
                "schedule=$inBlockWindow overlay=$isOverlayShowing")

        // --- Blocking decision ---

        val appName = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(foregroundPkg, 0)
            ).toString()
        } catch (_: Exception) { foregroundPkg }

        when {
            // Schedule block — always block, earned minutes don't help
            inBlockWindow -> {
                resetConsumption()
                freezeSessionTimer(now)
                val reason = "Blocked by schedule"
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        foregroundPkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason
                    )
                }
                updateNotification(
                    "$appName blocked — schedule",
                    "Daily: ${usedMinutesToday}m / ${dailyLimit}m | Hourly: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${earnedMinutes}m"
                )
            }

            // Within all limits — allow freely
            !anyLimitExceeded -> {
                resetConsumption()
                mainHandler.post { overlayManager?.hideBlockScreen() }
                updateNotification(
                    "$appName — ${usedMinutesThisHour}m / ${hourlyLimit}m this hour",
                    "Daily: ${usedMinutesToday}m / ${dailyLimit}m | Hourly: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${earnedMinutes}m available"
                )
            }

            // Limit exceeded but earned minutes available — allow, consume
            anyLimitExceeded && earnedMinutes > 0 -> {
                // Start consumption tracking if not already
                if (consumptionStartMs == 0L) {
                    consumptionStartMs = now
                    minutesConsumedThisSession = 0
                }

                // Calculate how many minutes should have been consumed
                val shouldHaveConsumed = ((now - consumptionStartMs) / 60_000).toInt()
                if (shouldHaveConsumed > minutesConsumedThisSession) {
                    val toDeduct = shouldHaveConsumed - minutesConsumedThisSession
                    usagePreferences.deductEarnedMinutes(toDeduct)
                    minutesConsumedThisSession = shouldHaveConsumed
                }

                mainHandler.post { overlayManager?.hideBlockScreen() }

                val limitType = when {
                    hourlyExceeded && dailyExceeded -> "hourly + daily limit"
                    hourlyExceeded -> "hourly limit"
                    else -> "daily limit"
                }
                val remaining = earnedMinutes // already read above, will update next cycle
                updateNotification(
                    "$appName — using earned time",
                    "Daily: ${usedMinutesToday}m / ${dailyLimit}m | Hourly: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${remaining}m remaining ($limitType exceeded)"
                )
            }

            // Limit exceeded, no earned minutes — block
            else -> {
                resetConsumption()
                freezeSessionTimer(now)
                val reason = when {
                    hourlyExceeded && dailyExceeded -> "Hourly and daily limits reached"
                    hourlyExceeded -> "Hourly limit reached: ${usedMinutesThisHour}m / ${hourlyLimit}m"
                    else -> "Daily limit reached: ${usedMinutesToday}m / ${dailyLimit}m"
                }
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        foregroundPkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason
                    )
                }
                updateNotification(
                    "$appName blocked — limit reached",
                    "Daily: ${usedMinutesToday}m / ${dailyLimit}m | Hourly: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: 0m — study to earn more"
                )
            }
        }
    }

    private fun freezeSessionTimer(now: Long) {
        if (trackedSinceMs > 0) {
            accumulatedBeforeScreenOff += now - trackedSinceMs
            trackedSinceMs = 0L
        }
    }

    private fun resetTracking() {
        trackedPackage = null
        trackedSinceMs = 0L
        accumulatedBeforeScreenOff = 0L
        resetConsumption()
    }

    private fun resetConsumption() {
        consumptionStartMs = 0L
        minutesConsumedThisSession = 0
    }

    private fun updateNotification(title: String, body: String) {
        val text = "$title\n$body"
        if (text == lastNotificationText) return
        lastNotificationText = text

        val notification = buildNotification(title, body)
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(title: String, body: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return Notification.Builder(this, StudyLockApplication.MONITOR_CHANNEL_ID)
            .setContentTitle(title)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isMonitoring = false
        overlayManager?.hideBlockScreen()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AppMonitorService"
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
