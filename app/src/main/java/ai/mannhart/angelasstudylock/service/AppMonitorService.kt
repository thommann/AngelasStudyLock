package ai.mannhart.angelasstudylock.service

import ai.mannhart.angelasstudylock.R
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
import ai.mannhart.angelasstudylock.data.db.QuoteDao
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.util.UsageStatsHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlayManager: BlockOverlayManager? = null
    private var isMonitoring = false

    @Inject lateinit var blockConfigRepository: BlockConfigRepository
    @Inject lateinit var usagePreferences: UsagePreferences
    @Inject lateinit var quoteDao: QuoteDao

    // Track current foreground session (UsageStatsManager only updates on app background)
    private var trackedPackage: String? = null
    private var trackedSinceMs: Long = 0L
    @Volatile private var screenOn: Boolean = true
    private var accumulatedBeforeScreenOff: Long = 0L

    // Cached config (refreshed every 30s to avoid per-second DB queries)
    private var cachedDailyLimit = 30
    private var cachedHourlyLimit = 15
    private var cachedBlockedPackages = emptyList<String>()
    private var lastCacheRefreshMs = 0L

    // Earned minutes consumption tracking
    private var consumptionStartMs: Long = 0L
    private var minutesConsumedThisSession: Int = 0

    // Freeze recorded usage when overlay shows so OS counter growth is ignored
    private var frozenRecordedTodayMs: Long = -1L
    private var frozenRecordedThisHourMs: Long = -1L

    // Notification dedup
    private var lastNotificationText: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            serviceScope.launch {
                when (action) {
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
                        if (trackedPackage != null && overlayManager?.isShowing() != true) {
                            trackedSinceMs = System.currentTimeMillis()
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        overlayManager = BlockOverlayManager(this)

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

    private suspend fun refreshCacheIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - lastCacheRefreshMs > 30_000L) {
            cachedDailyLimit = blockConfigRepository.getDailyLimitForToday()
            cachedHourlyLimit = blockConfigRepository.getHourlyLimitForNow()
            cachedBlockedPackages = blockConfigRepository.getBlockedPackageNamesSnapshot()
            lastCacheRefreshMs = now
        }
    }

    private suspend fun checkForegroundApp() {
        refreshCacheIfNeeded()
        var foregroundPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext)

        val dailyLimit = cachedDailyLimit
        val hourlyLimit = cachedHourlyLimit
        val earnedMinutes = usagePreferences.earnedMinutes.first()
        val blockedPackages = cachedBlockedPackages
        val totalTodayMs = UsageStatsHelper.getTotalBlockedUsageToday(applicationContext, blockedPackages).toMillis()
        val totalThisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(applicationContext, blockedPackages).toMillis()
        val idleStats = "\uD83D\uDD52 Today: ${totalTodayMs / 60_000}m / ${dailyLimit}m\n\u23F3 This hour: ${totalThisHourMs / 60_000}m / ${hourlyLimit}m\n\u2B50 Earned: +${earnedMinutes}m"

        // No foreground app detected — if we're already tracking a blocked app,
        // assume it's still active (detection gap due to UsageStatsManager window)
        if (foregroundPkg == null) {
            if (trackedPackage != null && trackedPackage in blockedPackages) {
                foregroundPkg = trackedPackage
            } else {
                updateNotification("StudyLock Active", idleStats)
                return
            }
        }
        val pkg = foregroundPkg!!

        // Don't block ourselves
        if (pkg == packageName) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active", idleStats)
            return
        }

        if (pkg !in blockedPackages) {
            resetTracking()
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active", idleStats)
            return
        }

        // --- Blocked app is in the foreground ---

        val now = System.currentTimeMillis()
        val isOverlayShowing = overlayManager?.isShowing() == true

        // Track session time, but freeze when overlay is showing
        if (trackedPackage != pkg) {
            trackedPackage = pkg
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

        // Get usage stats across ALL blocked apps — freeze while overlay is showing,
        // since the blocked app is still technically in foreground and the OS keeps counting
        val rawRecordedTodayMs = UsageStatsHelper.getTotalBlockedUsageToday(applicationContext, blockedPackages).toMillis()
        val rawRecordedThisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(applicationContext, blockedPackages).toMillis()

        val recordedTodayMs: Long
        val recordedThisHourMs: Long
        if (isOverlayShowing && frozenRecordedTodayMs >= 0) {
            // Use the snapshot from when the overlay first appeared
            recordedTodayMs = frozenRecordedTodayMs
            recordedThisHourMs = frozenRecordedThisHourMs
        } else {
            recordedTodayMs = rawRecordedTodayMs
            recordedThisHourMs = rawRecordedThisHourMs
        }

        val usedMinutesToday = (recordedTodayMs + activeSessionMs) / 60_000
        val usedMinutesThisHour = (recordedThisHourMs + activeSessionMs) / 60_000

        // dailyLimit, hourlyLimit, earnedMinutes already fetched above

        val dailyExceeded = usedMinutesToday >= dailyLimit
        val hourlyExceeded = usedMinutesThisHour >= hourlyLimit
        val anyLimitExceeded = dailyExceeded || hourlyExceeded

        Log.d(TAG, "pkg=$pkg session=${activeSessionMs/1000}s " +
                "today=${usedMinutesToday}m/${dailyLimit}m " +
                "hour=${usedMinutesThisHour}m/${hourlyLimit}m " +
                "earned=${earnedMinutes}m consuming=${consumptionStartMs > 0} " +
                "schedule=$inBlockWindow overlay=$isOverlayShowing")

        // --- Blocking decision ---

        val quote = quoteDao.getRandom()?.text ?: "Study hard, play later."

        val appName = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(pkg, 0)
            ).toString()
        } catch (_: Exception) { pkg }

        when {
            // Schedule block — always block, earned minutes don't help
            inBlockWindow -> {
                resetConsumption()
                freezeSessionTimer(now)
                if (frozenRecordedTodayMs < 0) {
                    frozenRecordedTodayMs = rawRecordedTodayMs
                    frozenRecordedThisHourMs = rawRecordedThisHourMs
                }
                val reason = "Blocked by schedule"
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        pkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason, quote
                    )
                }
                updateNotification(
                    "$appName blocked — schedule",
                    "All apps today: ${usedMinutesToday}m / ${dailyLimit}m | This hour: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${earnedMinutes}m"
                )
            }

            // Within all limits — allow freely
            !anyLimitExceeded -> {
                resetConsumption()
                resetFrozenUsage()
                mainHandler.post { overlayManager?.hideBlockScreen() }
                updateNotification(
                    "$appName — all apps: ${usedMinutesThisHour}m / ${hourlyLimit}m this hour",
                    "All apps today: ${usedMinutesToday}m / ${dailyLimit}m | This hour: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${earnedMinutes}m available"
                )
            }

            // Limit exceeded but earned minutes available — allow, consume
            anyLimitExceeded && earnedMinutes > 0 -> {
                resetFrozenUsage()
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
                    "All apps today: ${usedMinutesToday}m / ${dailyLimit}m | This hour: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: ${remaining}m remaining ($limitType exceeded)"
                )
            }

            // Limit exceeded, no earned minutes — block
            else -> {
                resetConsumption()
                freezeSessionTimer(now)
                if (frozenRecordedTodayMs < 0) {
                    frozenRecordedTodayMs = rawRecordedTodayMs
                    frozenRecordedThisHourMs = rawRecordedThisHourMs
                }
                val reason = when {
                    hourlyExceeded && dailyExceeded -> "Hourly and daily limits reached"
                    hourlyExceeded -> "Hourly limit reached: ${usedMinutesThisHour}m / ${hourlyLimit}m"
                    else -> "Daily limit reached: ${usedMinutesToday}m / ${dailyLimit}m"
                }
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        pkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason, quote
                    )
                }
                updateNotification(
                    "$appName blocked — limit reached",
                    "All apps today: ${usedMinutesToday}m / ${dailyLimit}m | This hour: ${usedMinutesThisHour}m / ${hourlyLimit}m\nEarned: 0m — study to earn more"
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
        resetFrozenUsage()
    }

    private fun resetFrozenUsage() {
        frozenRecordedTodayMs = -1L
        frozenRecordedThisHourMs = -1L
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
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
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
        @Volatile var isRunning = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, AppMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AppMonitorService::class.java))
        }
    }
}
