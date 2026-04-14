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

    // Completed active segments (start, end) for accurate window clipping.
    // Without these, activeSessionMsInWindow would over-count when screen-off
    // gaps fall within the window boundary.
    private val segments = mutableListOf<Pair<Long, Long>>()

    fun onBlockedForeground(pkg: String, now: Long) {
        if (trackedPackage != pkg) {
            trackedPackage = pkg
            sessionStartMs = now
            trackedSinceMs = now
            accumulatedMs = 0L
            frozenByOverlay = false
            lastFreezeMs = 0L
            segments.clear()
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
        segments.clear()
    }

    fun onScreenOff(now: Long) {
        if (trackedSinceMs > 0L) {
            val elapsed = (now - trackedSinceMs).coerceAtLeast(0L)
            accumulatedMs += elapsed
            segments.add(trackedSinceMs to now)
            trackedSinceMs = 0L
        }
    }

    fun onOverlayShown(now: Long) {
        if (trackedSinceMs > 0L) {
            val elapsed = (now - trackedSinceMs).coerceAtLeast(0L)
            accumulatedMs += elapsed
            segments.add(trackedSinceMs to now)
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
     * `[windowStartMs, now]`.  Uses recorded segment boundaries so that
     * screen-off gaps within the window are correctly excluded.
     */
    fun activeSessionMsInWindow(windowStartMs: Long, now: Long): Long {
        val total = activeSessionMs(now)
        if (total <= 0L) return 0L
        if (sessionStartMs <= 0L) return 0L
        // Session started inside this window — all time counts
        if (sessionStartMs >= windowStartMs) return total

        // Session started before this window — sum only the portions within it
        var inWindow = 0L
        for ((start, end) in segments) {
            if (end > windowStartMs) {
                inWindow += end - start.coerceAtLeast(windowStartMs)
            }
        }
        // Add the current running segment (not yet in `segments`)
        if (trackedSinceMs > 0L) {
            val segStart = trackedSinceMs.coerceAtLeast(windowStartMs)
            inWindow += (now - segStart).coerceAtLeast(0L)
        }
        return inWindow.coerceAtMost(total).coerceAtLeast(0L)
    }
}
