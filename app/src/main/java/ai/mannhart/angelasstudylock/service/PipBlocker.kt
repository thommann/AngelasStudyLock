package ai.mannhart.angelasstudylock.service

import ai.mannhart.angelasstudylock.util.PipTracker
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.util.Log

/**
 * Closes the picture-in-picture window of a blocked app.
 *
 * The block overlay is no use here: it would cover the PiP window's own close button and
 * the whole phone with it. Android has no API to close another app's PiP window, but it
 * only shows one at a time, so [PipCloserActivity] briefly takes its place.
 *
 * If the window survives that (e.g. PiP was switched off for StudyLock in the settings),
 * taking the audio focus makes the player pause.
 */
class PipBlocker(private val context: Context) {

    private var pip: PipTracker.Pip? = null
    private var attempts = 0
    private var lastAttemptMs = 0L

    /** Call on every tick on which [target] is in PiP and must be blocked. */
    fun block(target: PipTracker.Pip, now: Long) {
        if (target != pip) {
            pip = target
            attempts = 0
        } else if (now - lastAttemptMs < RETRY_MS) {
            return
        }
        lastAttemptMs = now
        attempts++
        Log.d(TAG, "Closing PiP of ${target.packageName}, attempt $attempts")

        if (attempts > 1) pausePlayback()
        // Don't keep interrupting the user if closing the window doesn't work
        if (attempts <= MAX_CLOSE_ATTEMPTS) {
            context.startActivity(PipCloserActivity.intent(context))
        }
    }

    private fun pausePlayback() {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener { }
            .build()
        audioManager.requestAudioFocus(request)
        // The player has already lost the focus for good; it doesn't get it back by this
        audioManager.abandonAudioFocusRequest(request)
    }

    private companion object {
        const val TAG = "PipBlocker"
        const val RETRY_MS = 5_000L
        const val MAX_CLOSE_ATTEMPTS = 3
    }
}
