package ai.mannhart.angelasstudylock.util

import android.app.usage.UsageEvents

/**
 * Stateful tracker that converts a stream of UsageEvents into a cached "current foreground
 * package". Survives across polls so a continuously-foregrounded app remains detected even
 * when no fresh lifecycle events fire.
 *
 * Timestamp-based instead of stream-order-based: on Android 10+ ACTIVITY_RESUMED for the
 * next app can arrive before ACTIVITY_PAUSED for the previous one (Google issuetracker
 * 490300839), so clearing cached state purely on PAUSED order is incorrect. This class
 * compares resume / pause timestamps and keeps the cache set iff no pause has occurred
 * *after* the last resume.
 *
 * Grace period: within [PAUSE_GRACE_MS] of a PAUSED event, the tracker still reports the
 * cached package. This tolerates the brief gap between `onPause()` and `onResume()` when
 * the user navigates between activities *inside the same app* (e.g. Gmail inbox → email
 * detail), which would otherwise cause the session to drop and restart on every
 * intra-app transition.
 */
class ForegroundTracker {

    private var cachedPkg: String? = null
    private var lastResumedMs: Long = 0L
    private var lastPausedMs: Long = 0L

    @Synchronized
    fun processEvent(eventType: Int, packageName: String?, timestamp: Long) {
        when (eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                if (packageName != null && timestamp >= lastResumedMs) {
                    cachedPkg = packageName
                    lastResumedMs = timestamp
                    lastPausedMs = 0L
                }
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> {
                if (packageName != null && packageName == cachedPkg && timestamp > lastPausedMs) {
                    lastPausedMs = timestamp
                }
            }
            UsageEvents.Event.KEYGUARD_SHOWN,
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                reset()
            }
        }
    }

    @Synchronized
    fun current(now: Long): String? {
        if (cachedPkg == null) return null
        // Not paused since last resume — return the cached package.
        if (lastPausedMs < lastResumedMs) return cachedPkg
        // Paused, but within the grace window — tolerate brief intra-app activity
        // transitions where PAUSED and the next RESUMED can be tens of milliseconds apart.
        if (now - lastPausedMs < PAUSE_GRACE_MS) return cachedPkg
        return null
    }

    @Synchronized
    fun reset() {
        cachedPkg = null
        lastResumedMs = 0L
        lastPausedMs = 0L
    }

    companion object {
        /**
         * Tolerance for the brief PAUSED → RESUMED gap during same-package activity
         * navigation. Kept short so that real app-switch transitions (user presses home,
         * user switches apps) clear quickly, but long enough to absorb a 1s poll landing
         * during an intra-app activity swap.
         */
        const val PAUSE_GRACE_MS = 750L
    }
}
