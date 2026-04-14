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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@AndroidEntryPoint
class AppMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var overlayManager: BlockOverlayManager? = null
    private var isMonitoring = false

    @Inject lateinit var blockConfigRepository: BlockConfigRepository
    @Inject lateinit var usagePreferences: UsagePreferences
    @Inject lateinit var quoteDao: QuoteDao

    // Session state is owned by SessionTimer. All access to the timer, screenOn, consumption,
    // and frozen-usage fields is guarded by stateMutex so the receiver coroutine and the
    // monitor-loop coroutine don't race.
    private val stateMutex = Mutex()
    private val sessionTimer = SessionTimer()
    @Volatile private var screenOn: Boolean = true

    // Cached config (refreshed every 30s to avoid per-second DB queries)
    private var cachedDailyLimit = 30
    private var cachedHourlyLimit = 15
    private var cachedBlockedPackages = emptyList<String>()
    private var lastCacheRefreshMs = 0L

    // Earned minutes consumption tracking
    private var consumptionStartMs: Long = 0L
    private var minutesConsumedThisSession: Int = 0

    // Freeze recorded usage when overlay shows so OS counter growth is ignored.
    // The frozenAt* fields record which time-window the values belong to so they
    // can be invalidated when the hour or day boundary crosses while frozen.
    private var frozenRecordedTodayMs: Long = -1L
    private var frozenRecordedThisHourMs: Long = -1L
    private var frozenAtDayStartMs: Long = -1L
    private var frozenAtHourStartMs: Long = -1L

    // Notification dedup
    private var lastNotificationText: String = ""
    private val mainHandler = Handler(Looper.getMainLooper())

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            serviceScope.launch {
                stateMutex.withLock {
                    when (action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            screenOn = false
                            sessionTimer.onScreenOff(System.currentTimeMillis())
                            resetConsumption()
                            UsageStatsHelper.resetForegroundCache()
                        }
                        Intent.ACTION_SCREEN_ON -> {
                            screenOn = true
                            // Do not auto-resume tracking — the next checkForegroundApp tick
                            // will re-confirm via the foreground detector and resume only if
                            // the user is actually back in the same blocked app.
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
        val foregroundPkg = UsageStatsHelper.getCurrentForegroundPackage(applicationContext)

        val dailyLimit = cachedDailyLimit
        val hourlyLimit = cachedHourlyLimit
        val earnedMinutes = usagePreferences.earnedMinutes.first()
        val blockedPackages = cachedBlockedPackages
        val totalTodayMs = UsageStatsHelper.getTotalBlockedUsageToday(applicationContext, blockedPackages).toMillis()
        val totalThisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(applicationContext, blockedPackages).toMillis()
        val idleStats = "\uD83D\uDD52 Today: ${totalTodayMs / 60_000}m / ${dailyLimit}m\n\u23F3 This hour: ${totalThisHourMs / 60_000}m / ${hourlyLimit}m\n\u2B50 Earned: +${earnedMinutes}m"

        // No foreground app detected — user is on lockscreen, launcher hasn't fired yet, or
        // a transient detection gap. Drop the session; the next tick will reconfirm.
        if (foregroundPkg == null) {
            stateMutex.withLock { sessionTimer.onNotBlocked() }
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active", idleStats)
            return
        }

        // Don't block ourselves
        if (foregroundPkg == packageName) {
            stateMutex.withLock { sessionTimer.onNotBlocked() }
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active", idleStats)
            return
        }

        if (foregroundPkg !in blockedPackages) {
            stateMutex.withLock { sessionTimer.onNotBlocked() }
            mainHandler.post { overlayManager?.hideBlockScreen() }
            updateNotification("StudyLock Active", idleStats)
            return
        }

        // --- Blocked app is in the foreground ---

        val now = System.currentTimeMillis()
        val isOverlayShowing = overlayManager?.isShowing() == true

        val activeSessionMs: Long
        stateMutex.withLock {
            if (isOverlayShowing) {
                sessionTimer.onOverlayShown(now)
            } else {
                sessionTimer.onOverlayDismissed()
                sessionTimer.onBlockedForeground(foregroundPkg, now)
            }
            activeSessionMs = sessionTimer.activeSessionMs(now)
        }

        // Check schedule block
        val inBlockWindow = blockConfigRepository.isCurrentlyInBlockWindow()

        // Get usage stats across ALL blocked apps — freeze while overlay is showing,
        // since the blocked app is still technically in foreground and the OS keeps counting.
        val rawRecordedTodayMs = UsageStatsHelper.getTotalBlockedUsageToday(applicationContext, blockedPackages).toMillis()
        val rawRecordedThisHourMs = UsageStatsHelper.getTotalBlockedUsageThisHour(applicationContext, blockedPackages).toMillis()

        // Time-window boundaries for detecting hour/day rollovers while frozen.
        val hourStartMs = UsageStatsHelper.getHourStartMillis()
        val dayStartMs = UsageStatsHelper.getTodayStartMillis()

        val recordedTodayMs: Long
        val recordedThisHourMs: Long
        if (isOverlayShowing && frozenRecordedTodayMs >= 0) {
            // Use frozen values only if they belong to the current time window.
            // When the hour or day rolls over while the overlay is showing, the
            // frozen value from the old window must be discarded — the fresh query
            // for the new window is correct (close to 0).
            recordedTodayMs = if (frozenAtDayStartMs == dayStartMs) frozenRecordedTodayMs else rawRecordedTodayMs
            recordedThisHourMs = if (frozenAtHourStartMs == hourStartMs) frozenRecordedThisHourMs else rawRecordedThisHourMs
        } else {
            recordedTodayMs = rawRecordedTodayMs
            recordedThisHourMs = rawRecordedThisHourMs
        }

        // Clip active session time to the current time-window boundary. If the
        // session started before the window (or was frozen before the boundary
        // rolled over), only count the portion that falls within the window.
        fun clipSessionToWindow(windowStartMs: Long): Long {
            if (activeSessionMs <= 0L) return 0L
            val sessionStart = sessionTimer.sessionStartMs
            if (sessionStart <= 0L) return 0L
            // Session started inside this window — use full value
            if (sessionStart >= windowStartMs) return activeSessionMs
            // Session started before this window
            if (sessionTimer.isFrozen) {
                val freezeMs = sessionTimer.lastFreezeMs
                if (freezeMs <= 0L || freezeMs <= windowStartMs) return 0L
                return (freezeMs - windowStartMs).coerceAtMost(activeSessionMs)
            }
            // Still running — clip to time elapsed since window start
            return (now - windowStartMs).coerceAtMost(activeSessionMs).coerceAtLeast(0L)
        }

        val usedMinutesToday = (recordedTodayMs + clipSessionToWindow(dayStartMs)) / 60_000
        val usedMinutesThisHour = (recordedThisHourMs + clipSessionToWindow(hourStartMs)) / 60_000

        val dailyExceeded = usedMinutesToday >= dailyLimit
        val hourlyExceeded = usedMinutesThisHour >= hourlyLimit
        val anyLimitExceeded = dailyExceeded || hourlyExceeded

        Log.d(TAG, "pkg=$foregroundPkg session=${activeSessionMs / 1000}s " +
                "today=${usedMinutesToday}m/${dailyLimit}m " +
                "hour=${usedMinutesThisHour}m/${hourlyLimit}m " +
                "earned=${earnedMinutes}m consuming=${consumptionStartMs > 0} " +
                "schedule=$inBlockWindow overlay=$isOverlayShowing")

        // --- Blocking decision ---

        val quote = quoteDao.getRandom()?.text ?: "Study hard, play later."

        val appName = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(foregroundPkg, 0)
            ).toString()
        } catch (_: Exception) { foregroundPkg }

        var usingEarnedTime = false

        when {
            // Schedule block — always block, earned minutes don't help
            inBlockWindow -> {
                stateMutex.withLock {
                    resetConsumption()
                    sessionTimer.onOverlayShown(now)
                }
                if (frozenRecordedTodayMs < 0) {
                    frozenRecordedTodayMs = rawRecordedTodayMs
                    frozenRecordedThisHourMs = rawRecordedThisHourMs
                    frozenAtDayStartMs = dayStartMs
                    frozenAtHourStartMs = hourStartMs
                }
                val reason = "Blocked by schedule"
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        foregroundPkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason, quote
                    )
                }
            }

            // Within all limits — allow freely
            !anyLimitExceeded -> {
                stateMutex.withLock {
                    resetConsumption()
                    sessionTimer.onOverlayDismissed()
                }
                resetFrozenUsage()
                mainHandler.post { overlayManager?.hideBlockScreen() }
            }

            // Limit exceeded but earned minutes available — allow, consume
            anyLimitExceeded && earnedMinutes > 0 -> {
                resetFrozenUsage()
                stateMutex.withLock {
                    sessionTimer.onOverlayDismissed()
                    if (consumptionStartMs == 0L) {
                        consumptionStartMs = now
                        minutesConsumedThisSession = 0
                    }
                }

                val shouldHaveConsumed = ((now - consumptionStartMs) / 60_000).toInt()
                if (shouldHaveConsumed > minutesConsumedThisSession) {
                    val toDeduct = shouldHaveConsumed - minutesConsumedThisSession
                    usagePreferences.deductEarnedMinutes(toDeduct)
                    minutesConsumedThisSession = shouldHaveConsumed
                }

                mainHandler.post { overlayManager?.hideBlockScreen() }
                usingEarnedTime = true
            }

            // Limit exceeded, no earned minutes — block
            else -> {
                stateMutex.withLock {
                    resetConsumption()
                    sessionTimer.onOverlayShown(now)
                }
                if (frozenRecordedTodayMs < 0) {
                    frozenRecordedTodayMs = rawRecordedTodayMs
                    frozenRecordedThisHourMs = rawRecordedThisHourMs
                    frozenAtDayStartMs = dayStartMs
                    frozenAtHourStartMs = hourStartMs
                }
                val reason = when {
                    hourlyExceeded && dailyExceeded -> "Hourly and daily limits reached"
                    hourlyExceeded -> "Hourly limit reached: ${usedMinutesThisHour}m / ${hourlyLimit}m"
                    else -> "Daily limit reached: ${usedMinutesToday}m / ${dailyLimit}m"
                }
                mainHandler.post {
                    overlayManager?.showBlockScreen(
                        foregroundPkg, usedMinutesToday, usedMinutesThisHour,
                        dailyLimit, hourlyLimit, earnedMinutes, reason, quote
                    )
                }
            }
        }

        val earnedLine = "\u2B50 Earned: +${earnedMinutes}m"
        val usingLine = if (usingEarnedTime) "\n\u23F1\uFE0F Using earned time" else ""
        val activeStats = "\uD83D\uDD52 Today: ${usedMinutesToday}m / ${dailyLimit}m\n\u23F3 This hour: ${usedMinutesThisHour}m / ${hourlyLimit}m\n$earnedLine$usingLine"
        updateNotification("StudyLock Active \u2014 $appName", activeStats)
    }

    private fun resetFrozenUsage() {
        frozenRecordedTodayMs = -1L
        frozenRecordedThisHourMs = -1L
        frozenAtDayStartMs = -1L
        frozenAtHourStartMs = -1L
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
