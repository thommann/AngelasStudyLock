@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** Dark purple palette (ARGB) used by the Compose theme and the web app's CSS variables. */
@JsExport
object Palette {
    const val BACKGROUND = 0xFF12111A.toInt()
    const val BACKGROUND_SECONDARY = 0xFF1E1D2C.toInt()
    const val BACKGROUND_TERTIARY = 0xFF2A2940.toInt()
    const val CARD_BACKGROUND = 0xFF252438.toInt()
    const val ACCENT = 0xFF9B6DBF.toInt()
    const val ACCENT_DARK = 0xFF7B4A9E.toInt()
    const val ACCENT_LIGHT = 0xFFCDA8DB.toInt()
    const val WARNING = 0xFFE07B54.toInt()
    const val WARNING_DARK = 0xFFC4603A.toInt()
    const val TEXT_PRIMARY = 0xFFE8E8F0.toInt()
    const val TEXT_SECONDARY = 0xFF9E9EB8.toInt()
    const val TEXT_TERTIARY = 0xFF787898.toInt()
    const val BORDER = 0xFF3A3A56.toInt()
    const val SURFACE_OVERLAY = 0xFF0C0B12.toInt()
    const val ERROR = 0xFFF2B8B5.toInt()
    const val CORRECT = 0xFF8FE0A5.toInt()
    const val CORRECT_BACKGROUND = 0xFF1F3A24.toInt()

    /** CSS custom property name to ARGB colour, for the web app. */
    fun cssVariables(): Array<Array<String>> = arrayOf(
        arrayOf("--background", hex(BACKGROUND)),
        arrayOf("--background-secondary", hex(BACKGROUND_SECONDARY)),
        arrayOf("--background-tertiary", hex(BACKGROUND_TERTIARY)),
        arrayOf("--card", hex(CARD_BACKGROUND)),
        arrayOf("--accent", hex(ACCENT)),
        arrayOf("--accent-dark", hex(ACCENT_DARK)),
        arrayOf("--accent-light", hex(ACCENT_LIGHT)),
        arrayOf("--warning", hex(WARNING)),
        arrayOf("--warning-dark", hex(WARNING_DARK)),
        arrayOf("--text", hex(TEXT_PRIMARY)),
        arrayOf("--text-secondary", hex(TEXT_SECONDARY)),
        arrayOf("--text-tertiary", hex(TEXT_TERTIARY)),
        arrayOf("--border", hex(BORDER)),
        arrayOf("--overlay", hex(SURFACE_OVERLAY)),
        arrayOf("--error", hex(ERROR)),
        arrayOf("--correct", hex(CORRECT)),
        arrayOf("--correct-background", hex(CORRECT_BACKGROUND)),
    )

    fun hex(argb: Int): String = "#" + (argb and 0xFFFFFF).toString(16).padStart(6, '0')
}
