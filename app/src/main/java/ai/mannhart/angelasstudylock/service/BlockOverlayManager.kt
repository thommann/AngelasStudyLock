package ai.mannhart.angelasstudylock.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import ai.mannhart.angelasstudylock.MainActivity
import ai.mannhart.angelasstudylock.R

class BlockOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    private var currentBlockedPackage: String? = null

    private val quotes = listOf(
        "The secret of getting ahead is getting started. — Mark Twain",
        "It does not matter how slowly you go as long as you do not stop. — Confucius",
        "Success is the sum of small efforts repeated day in and day out. — Robert Collier",
        "The only way to do great work is to love what you do. — Steve Jobs",
        "Education is the most powerful weapon which you can use to change the world. — Nelson Mandela",
        "The future belongs to those who believe in the beauty of their dreams. — Eleanor Roosevelt",
        "Don't watch the clock; do what it does. Keep going. — Sam Levenson",
        "Study hard what interests you the most in the most undisciplined, irreverent and original manner possible. — Richard Feynman"
    )

    fun showBlockScreen(packageName: String, usedMinutes: Long, usedMinutesThisHour: Long, dailyLimitMinutes: Int, hourlyLimitMinutes: Int, earnedMinutes: Int, blockReason: String) {
        // If overlay is already showing for this package, just update the text
        if (overlayView != null && currentBlockedPackage == packageName) {
            updateOverlayText(usedMinutes, usedMinutesThisHour, dailyLimitMinutes, hourlyLimitMinutes, earnedMinutes, blockReason)
            return
        }

        hideBlockScreen()
        currentBlockedPackage = packageName

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.CENTER

        val inflater = LayoutInflater.from(context)
        overlayView = inflater.inflate(R.layout.block_screen, null)

        // App info
        val pm = context.packageManager
        val appName = try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
        val appIcon = try {
            pm.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        overlayView?.apply {
            findViewById<TextView>(R.id.tv_app_name)?.text = appName
            findViewById<ImageView>(R.id.iv_app_icon)?.setImageDrawable(appIcon)
            findViewById<TextView>(R.id.tv_quote)?.text = quotes.random()

            updateOverlayText(usedMinutes, usedMinutesThisHour, dailyLimitMinutes, hourlyLimitMinutes, earnedMinutes, blockReason)

            findViewById<Button>(R.id.btn_study)?.setOnClickListener {
                hideBlockScreen()
                val studyIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                context.startActivity(studyIntent)
            }

            findViewById<Button>(R.id.btn_close)?.setOnClickListener {
                // Dismiss overlay first, then send user home
                hideBlockScreen()
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(homeIntent)
            }
        }

        windowManager.addView(overlayView, params)
    }

    private fun updateOverlayText(usedMinutes: Long, usedMinutesThisHour: Long, dailyLimitMinutes: Int, hourlyLimitMinutes: Int, earnedMinutes: Int, blockReason: String) {
        overlayView?.apply {
            val stats = buildString {
                append(blockReason)
                append("\n")
                append("\nDaily limit: ${usedMinutes}m used / ${dailyLimitMinutes}m allowed")
                append("\nHourly limit: ${usedMinutesThisHour}m used / ${hourlyLimitMinutes}m allowed")
                if (earnedMinutes > 0) {
                    append("\nEarned bonus: +${earnedMinutes}m")
                }
            }
            findViewById<TextView>(R.id.tv_usage_info)?.text = stats
            findViewById<Button>(R.id.btn_study)?.text = if (earnedMinutes > 0)
                "Study to earn more time (+${earnedMinutes}m earned)"
            else
                "Answer questions to earn screen time"
        }
    }

    fun hideBlockScreen() {
        overlayView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: IllegalArgumentException) {
                // View already removed
            }
        }
        overlayView = null
        currentBlockedPackage = null
    }

    fun isShowing(): Boolean = overlayView != null

    fun getCurrentBlockedPackage(): String? = currentBlockedPackage
}
