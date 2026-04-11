package ai.mannhart.angelasstudylock.service

/**
 * In-progress session timer for the currently-tracked blocked app.
 *
 * UsageStatsManager's `totalTimeInForeground` only advances when an app moves to the
 * background, so to block in real time we also need to project the in-progress portion of
 * the current session. This class owns that projection: a monotonic accumulator plus a
 * running "since" timestamp, with freeze hooks for screen-off and overlay-shown states.
 *
 * All methods are pure — caller passes an explicit `now` so it's testable with a fake clock.
 * Thread safety is the caller's responsibility (AppMonitorService guards with a Mutex).
 */
class SessionTimer {

    var trackedPackage: String? = null
        private set

    private var trackedSinceMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private var frozenByOverlay: Boolean = false

    fun onBlockedForeground(pkg: String, now: Long) {
        if (trackedPackage != pkg) {
            trackedPackage = pkg
            trackedSinceMs = now
            accumulatedMs = 0L
            frozenByOverlay = false
        } else if (trackedSinceMs == 0L && !frozenByOverlay) {
            trackedSinceMs = now
        }
    }

    fun onNotBlocked() {
        trackedPackage = null
        trackedSinceMs = 0L
        accumulatedMs = 0L
        frozenByOverlay = false
    }

    fun onScreenOff(now: Long) {
        if (trackedSinceMs > 0L) {
            accumulatedMs += (now - trackedSinceMs).coerceAtLeast(0L)
            trackedSinceMs = 0L
        }
    }

    fun onOverlayShown(now: Long) {
        if (trackedSinceMs > 0L) {
            accumulatedMs += (now - trackedSinceMs).coerceAtLeast(0L)
            trackedSinceMs = 0L
        }
        frozenByOverlay = true
    }

    fun onOverlayDismissed() {
        frozenByOverlay = false
    }

    fun activeSessionMs(now: Long): Long {
        val inProgress = if (trackedSinceMs > 0L) (now - trackedSinceMs).coerceAtLeast(0L) else 0L
        return accumulatedMs + inProgress
    }
}
