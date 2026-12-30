package ai.mannhart.angelasstudylock.service

/**
 * Decides whether sound of unknown origin may be stopped while a blocked app is on screen and
 * locked. Stopping it pauses every player on the phone, so this must only happen when the
 * sound comes from the blocked app, never for music from an app that isn't blocked.
 */
class UnknownSoundRule {

    /** Sound has gone on without a break since before the blocked app was opened. */
    private var playingSinceBefore = true
    private var noSessionSinceMs: Long? = null

    /** Call on every tick, whichever app is on screen. */
    @Synchronized
    fun track(blockedAppOnScreen: Boolean, soundPlaying: Boolean) {
        playingSinceBefore = soundPlaying && (!blockedAppOnScreen || playingSinceBefore)
        if (!blockedAppOnScreen || !soundPlaying) noSessionSinceMs = null
    }

    /**
     * @param playingPackages packages with a playing media session, null without notification
     * access
     */
    @Synchronized
    fun mayStopAll(playingPackages: Collection<String>?, nowMs: Long): Boolean {
        // Nobody knows who is playing: leave music alone that was there before the blocked app
        if (playingPackages == null) return !playingSinceBefore

        // A known player: blocked ones are paused through their session, others may go on
        if (playingPackages.isNotEmpty()) {
            noSessionSinceMs = null
            return false
        }
        // Some apps, e.g. games and social media, have no session. But a music app may also
        // briefly report that it isn't playing, e.g. between two songs.
        val since = noSessionSinceMs ?: nowMs.also { noSessionSinceMs = it }
        return nowMs - since >= NO_SESSION_MS
    }

    companion object {
        const val NO_SESSION_MS = 3_000L
    }
}
