package ai.mannhart.angelasstudylock.util

import android.app.usage.UsageEvents

/**
 * Detects apps that keep playing in a picture-in-picture (PiP) window.
 *
 * An activity in PiP is paused but never stopped, because it is still visible, while the
 * launcher or another app becomes the foreground app. So a package counts as being in PiP
 * when one of its activities is paused but not stopped, none is resumed, and that has
 * lasted for [PIP_GRACE_MS].
 *
 * Every event fully determines the state of its activity, so feeding the same events twice
 * (overlapping queries) is harmless.
 */
class PipTracker {

    data class Pip(val packageName: String, val sinceMs: Long)

    /** Per package and activity class: when it was paused, or null while resumed. */
    private val activities = mutableMapOf<String, MutableMap<String, Long?>>()

    fun processEvent(eventType: Int, packageName: String?, className: String?, timestamp: Long) {
        when (eventType) {
            UsageEvents.Event.SCREEN_NON_INTERACTIVE,
            UsageEvents.Event.KEYGUARD_SHOWN,
            UsageEvents.Event.DEVICE_SHUTDOWN,
            UsageEvents.Event.DEVICE_STARTUP -> reset()
        }
        if (packageName == null) return
        val key = className.orEmpty()
        when (eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED ->
                activities.getOrPut(packageName) { mutableMapOf() }[key] = null
            UsageEvents.Event.ACTIVITY_PAUSED ->
                activities.getOrPut(packageName) { mutableMapOf() }[key] = timestamp
            // Also reported by the system when an activity is destroyed or its process dies
            UsageEvents.Event.ACTIVITY_STOPPED ->
                activities[packageName]?.let {
                    it.remove(key)
                    if (it.isEmpty()) activities.remove(packageName)
                }
        }
    }

    /** The package out of [packages] that is in PiP at [now], or null. */
    fun current(packages: Collection<String>, now: Long): Pip? =
        packages.firstNotNullOfOrNull { pkg ->
            visibleSince(pkg)?.takeIf { now - it >= PIP_GRACE_MS }?.let { Pip(pkg, it) }
        }

    /** Whether any package is visible while none is resumed. Ignores the grace period. */
    fun isOnlyPausedVisible(): Boolean =
        activities.isNotEmpty() && activities.values.none { null in it.values }

    fun reset() = activities.clear()

    private fun visibleSince(pkg: String): Long? {
        val pausedAt = activities[pkg]?.values ?: return null
        if (null in pausedAt) return null
        return pausedAt.filterNotNull().maxOrNull()
    }

    companion object {
        /**
         * A backgrounded activity is paused first and stopped once the transition to the
         * next app has finished. Only a longer gap means that it stays visible.
         */
        const val PIP_GRACE_MS = 3_000L
    }
}
