package ai.mannhart.angelasstudylock.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent

/** Stops media played by any app, e.g. a video under the block screen or background music. */
class MediaStopper(context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var lastStopMs = -RETRY_MS

    /**
     * Call on every tick on which the phone is locked: a player may only start after the
     * block screen is shown, or be resumed from its notification.
     */
    fun stopIfPlaying() {
        // Leave phone and video calls alone
        if (audioManager.mode != AudioManager.MODE_NORMAL || !audioManager.isMusicActive) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastStopMs < RETRY_MS) return
        lastStopMs = now
        stop()
    }

    fun stop() {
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
