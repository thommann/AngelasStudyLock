package ai.mannhart.angelasstudylock.service

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import ai.mannhart.angelasstudylock.R

/**
 * Invisible activity that enters picture-in-picture mode and finishes right away. The system
 * allows one PiP window at a time and removes the existing one, i.e. the blocked app's.
 */
class PipCloserActivity : Activity() {

    private var requested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Never stay around, whatever happens to the PiP request
        window.decorView.postDelayed({ finishAndRemoveTask() }, TIMEOUT_MS)
    }

    override fun onResume() {
        super.onResume()
        if (requested) return
        requested = true
        val entered = try {
            enterPictureInPictureMode(PictureInPictureParams.Builder().build())
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Cannot enter PiP", e)
            false
        }
        if (!entered) finishAndRemoveTask()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            Toast.makeText(applicationContext, R.string.pip_closed, Toast.LENGTH_LONG).show()
        }
        finishAndRemoveTask()
    }

    companion object {
        private const val TAG = "PipCloserActivity"
        private const val TIMEOUT_MS = 2_000L

        fun intent(context: Context): Intent =
            Intent(context, PipCloserActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
    }
}
