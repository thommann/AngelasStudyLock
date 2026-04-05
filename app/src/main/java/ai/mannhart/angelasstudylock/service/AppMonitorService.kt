package ai.mannhart.angelasstudylock.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import ai.mannhart.angelasstudylock.MainActivity
import ai.mannhart.angelasstudylock.StudyLockApplication
import ai.mannhart.angelasstudylock.data.datastore.UsagePreferences
import ai.mannhart.angelasstudylock.data.datastore.dataStore
import ai.mannhart.angelasstudylock.data.db.AppDatabase
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.util.UsageStatsHelper
import android.os.Handler
import android.os.Looper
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

    // Track current foreground session ourselves, since UsageStatsManager
    // only updates totalTimeInForeground when the app goes to background
    private var trackedPackage: String? = null
    private var trackedSinceMs: Long = 0L
    private var screenOn: Boolean = true
    private val mainHandler = Handler(Looper.getMainLooper())

    // Pause session tracking when screen turns off
    private var accumulatedBeforeScreenOff: Long = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    // Save accumulated time so far
                    if (trackedPackage != null && trackedSinceMs > 0) {
                        accumulatedBeforeScreenOff += System.currentTimeMillis() - trackedSinceMs
                        trackedSinceMs = 0L
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOn = true
                    // Resume tracking from now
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
        val foregroundPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext) ?: return

        // Don't block ourselves
        if (foregroundPkg == packageName) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            return
        }

        val blockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
        if (foregroundPkg !in blockedPackages) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            return
        }

        // Track how long this blocked app has been in the foreground this session
        val now = System.currentTimeMillis()
        if (trackedPackage != foregroundPkg) {
            // Switched to a different blocked app — reset
            trackedPackage = foregroundPkg
            trackedSinceMs = now
            accumulatedBeforeScreenOff = 0L
        }
        val activeSessionMs = accumulatedBeforeScreenOff +
            if (trackedSinceMs > 0) now - trackedSinceMs else 0L

        // Check if in a schedule block window
        val inBlockWindow = blockConfigRepository.isCurrentlyInBlockWindow()

        // Get recorded usage from UsageStatsManager (completed sessions only)
        val recordedToday = UsageStatsHelper.getUsageForPackageToday(applicationContext, foregroundPkg)
        val recordedThisHour = UsageStatsHelper.getUsageForPackageThisHour(applicationContext, foregroundPkg)

        // Add the active session time that UsageStatsManager hasn't counted yet
        val usedMinutesToday = (recordedToday.toMillis() + activeSessionMs) / 60_000
        val usedMinutesThisHour = (recordedThisHour.toMillis() + activeSessionMs) / 60_000

        val dailyLimit = blockConfigRepository.getDailyLimitForToday()
        val hourlyLimit = blockConfigRepository.getHourlyLimitForNow()
        val earnedMinutes = usagePreferences.earnedMinutes.first()

        val dailyAllowed = (dailyLimit.toLong() + earnedMinutes.toLong())
        val dailyExceeded = usedMinutesToday >= dailyAllowed
        val hourlyExceeded = usedMinutesThisHour >= hourlyLimit

        Log.d(TAG, "pkg=$foregroundPkg session=${activeSessionMs/1000}s " +
                "today=${usedMinutesToday}m/${dailyAllowed}m " +
                "hour=${usedMinutesThisHour}m/${hourlyLimit}m " +
                "schedule=$inBlockWindow")

        val shouldBlock = inBlockWindow || dailyExceeded || hourlyExceeded

        if (shouldBlock) {
            val reason = when {
                inBlockWindow -> "Blocked by schedule"
                hourlyExceeded && dailyExceeded -> "Hourly limit (${usedMinutesThisHour}m/${hourlyLimit}m) and daily limit (${usedMinutesToday}m/${dailyAllowed}m) reached"
                hourlyExceeded -> "Hourly limit reached: ${usedMinutesThisHour}m used (${hourlyLimit}m allowed)"
                dailyExceeded -> "Daily limit reached: ${usedMinutesToday}m used (${dailyAllowed}m allowed)"
                else -> "Blocked"
            }
            mainHandler.post {
                overlayManager?.showBlockScreen(
                    packageName = foregroundPkg,
                    usedMinutes = usedMinutesToday,
                    usedMinutesThisHour = usedMinutesThisHour,
                    dailyLimitMinutes = dailyLimit,
                    hourlyLimitMinutes = hourlyLimit,
                    earnedMinutes = earnedMinutes,
                    blockReason = reason
                )
            }
        } else {
            mainHandler.post { overlayManager?.hideBlockScreen() }
        }
    }

    private fun resetTracking() {
        trackedPackage = null
        trackedSinceMs = 0L
        accumulatedBeforeScreenOff = 0L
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
