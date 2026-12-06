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

    /** A line that starts like an answer option: "a) …", "a)…", "B. …", "(c) …", "1) …", "- …". */
    // After ")" a space is optional ("a)Text"); after "." or a bullet it is required, so "z.B." is no option.
    private val optionLine = Regex("""^\s*(\(?([A-Za-z]|\d{1,2})\)\s*|([A-Za-z]|\d{1,2})\.\s+|[-•*–]\s+)\S""")

    /**
     * Whether [text] (plain text or HTML) lists answer options, such as a multiple-choice
     * question. Such cards are shown left-aligned, so the options line up.
     */
    fun hasAnswerOptions(text: String): Boolean {
        if (listItem.findAll(text).count() >= 2) return true
        val lines = text.replace(lineBreak, "\n").replace(tag, "").replace(nbsp, " ").split('\n')
        return lines.count { optionLine.containsMatchIn(it) } >= 2
    }

    /** A block whose class marks it as a correct option, e.g. `<div class="ln ok">` in Anki decks. */
    private val correctBlock = Regex(
        """<(div|p|li)\b[^>]*\bclass=["']([^"']*\s)?(ok|correct|right)(\s[^"']*)?["'][^>]*>([\s\S]*?)</\1>""",
        RegexOption.IGNORE_CASE
    )

    /**
     * [answer] with the options marked correct (by a class such as `ok`, as decks style them
     * with their own CSS, which is not imported) shown green with a check mark. Inline styles
     * only: the block's for the web, the span's for Android's HTML renderer.
     */
    fun highlightCorrectOptions(answer: String): String = answer.replace(correctBlock) {
        val tag = it.groupValues[1]
        val fg = Palette.hex(Palette.CORRECT)
        val bg = Palette.hex(Palette.CORRECT_BACKGROUND)
        "<$tag style=\"background-color:$bg;border-left:4px solid $fg;border-radius:4px;padding:4px 8px;margin:2px 0\">" +
            "<span style=\"color:$fg;background-color:$bg\"><b>✔ ${it.groupValues[5]}</b></span></$tag>"
    }
}
