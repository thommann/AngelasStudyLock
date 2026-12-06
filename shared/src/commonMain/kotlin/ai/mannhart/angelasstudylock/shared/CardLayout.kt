@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** How a question card is laid out on screen. */
@JsExport
object CardLayout {
    private val lineBreak = Regex("""<br\s*/?>|</?(div|p|li|ul|ol|tr|table|h[1-6])\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val listItem = Regex("""<li\b""", RegexOption.IGNORE_CASE)
    private val tag = Regex("""<[^>]*>""")
    private val nbsp = Regex("""&nbsp;|&#160;""", RegexOption.IGNORE_CASE)

    /** A line that starts like an answer option: "a) …", "B. …", "(c) …", "1) …", "- …". */
    private val optionLine = Regex("""^\s*(\(?[A-Za-z]\)|[A-Za-z][.)]|\(?\d{1,2}\)|\d{1,2}\.|[-•*–])\s+\S""")

    /**
     * Whether [text] (plain text or HTML) lists answer options, such as a multiple-choice
     * question. Such cards are shown left-aligned, so the options line up.
     */
    fun hasAnswerOptions(text: String): Boolean {
        if (listItem.findAll(text).count() >= 2) return true
        val lines = text.replace(lineBreak, "\n").replace(tag, "").replace(nbsp, " ").split('\n')
        return lines.count { optionLine.containsMatchIn(it) } >= 2
    }
}
