package ai.mannhart.angelasstudylock.service

import ai.mannhart.angelasstudylock.util.PermissionHelper
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/**
 * Stops the media of blocked apps while they are locked.
 *
 * With notification access, blocked apps are paused through their media sessions. Sound that
 * can't be attributed to an app is only stopped as [UnknownSoundRule] allows, because that
 * pauses all players.
 */
class MediaStopper(private val context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val unknownSound = UnknownSoundRule()
    private var lastStopMs = -RETRY_MS

    /** Whether one of [blockedPackages] is playing, on screen or not. False without access. */
    fun isBlockedMediaPlaying(blockedPackages: Collection<String>): Boolean =
        playingSessions().orEmpty().any { it.packageName in blockedPackages }

    fun pauseBlocked(blockedPackages: Collection<String>) {
        playingSessions().orEmpty().filter { it.packageName in blockedPackages }.forEach(::pause)
    }

    /** Call on every tick, before [stop]. */
    fun track(blockedAppOnScreen: Boolean) =
        unknownSound.track(blockedAppOnScreen, audioManager.isMusicActive)

    /**
     * Call on every tick on which a blocked app is on screen and locked: a player may only
     * start after the block screen is shown, or be resumed from its notification.
     */
    fun stop(blockedPackages: Collection<String>) {
        val playing = playingSessions()
        playing?.filter { it.packageName in blockedPackages }?.forEach(::pause)

        // Leave phone and video calls alone
        if (audioManager.mode != AudioManager.MODE_NORMAL || !audioManager.isMusicActive) return
        val now = SystemClock.elapsedRealtime()
        if (!unknownSound.mayStopAll(playing?.map { it.packageName }, now)) return
        if (now - lastStopMs < RETRY_MS) return
        lastStopMs = now
        stopAll()
    }

    /** Media sessions that are playing, or null without notification access. */
    private fun playingSessions(): List<MediaController>? {
        if (!PermissionHelper.hasMediaAccess(context)) return null
        return try {
            sessionManager.getActiveSessions(PermissionHelper.mediaAccessComponent(context))
                .filter { it.playbackState?.isActive == true }
        } catch (e: SecurityException) {
            Log.w(TAG, "No access to media sessions", e)
            null
        }
    }

    private fun pause(session: MediaController) {
        Log.d(TAG, "Pausing ${session.packageName}")
        session.transportControls.pause()
    }

    private fun stopAll() {
        // Reaches every player that respects the audio focus
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener { }
            .build()
        val result = audioManager.requestAudioFocus(request)
        // The players have already lost the focus for good; they don't get it back by this
        audioManager.abandonAudioFocusRequest(request)

        // Reaches the active media session even if its player ignores the audio focus
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        Log.d(TAG, "Stopped media, audio focus result $result")
    }

    private companion object {
        const val TAG = "MediaStopper"
        const val RETRY_MS = 2_000L
    }
}
