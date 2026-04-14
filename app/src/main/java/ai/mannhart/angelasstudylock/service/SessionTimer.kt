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

    /** Absolute timestamp when the current session began (0 = no session). */
    var sessionStartMs: Long = 0L
        private set

    /** Absolute timestamp when the session was last frozen by the overlay (0 = not frozen). */
    var lastFreezeMs: Long = 0L
        private set

    /** Whether the session is currently frozen because the block overlay is showing. */
    val isFrozen: Boolean
        get() = frozenByOverlay

    private var trackedSinceMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private var frozenByOverlay: Boolean = false

    fun onBlockedForeground(pkg: String, now: Long) {
        if (trackedPackage != pkg) {
            trackedPackage = pkg
            sessionStartMs = now
            trackedSinceMs = now
            accumulatedMs = 0L
            frozenByOverlay = false
            lastFreezeMs = 0L
        } else if (trackedSinceMs == 0L && !frozenByOverlay) {
            trackedSinceMs = now
        }
    }

    fun onNotBlocked() {
        trackedPackage = null
        sessionStartMs = 0L
        trackedSinceMs = 0L
        accumulatedMs = 0L
        frozenByOverlay = false
        lastFreezeMs = 0L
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
        lastFreezeMs = now
    }

    fun onOverlayDismissed() {
        frozenByOverlay = false
    }

    fun activeSessionMs(now: Long): Long {
        val inProgress = if (trackedSinceMs > 0L) (now - trackedSinceMs).coerceAtLeast(0L) else 0L
        return accumulatedMs + inProgress
    }

    /**
     * Return the portion of [activeSessionMs] that falls within the window
     * `[windowStartMs, now]`.  Sessions (or frozen sessions) that ended before
     * the window contribute 0.
     */
    fun activeSessionMsInWindow(windowStartMs: Long, now: Long): Long {
        val total = activeSessionMs(now)
        if (total <= 0L) return 0L
        if (sessionStartMs <= 0L) return 0L
        // Session started inside this window — use full value
        if (sessionStartMs >= windowStartMs) return total
        // Session started before this window
        if (frozenByOverlay) {
            if (lastFreezeMs <= 0L || lastFreezeMs <= windowStartMs) return 0L
            return (lastFreezeMs - windowStartMs).coerceAtMost(total)
        }
        // Still running — clip to time elapsed since window start
        return (now - windowStartMs).coerceAtMost(total).coerceAtLeast(0L)
    }
}
