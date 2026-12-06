@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/** How a question card is laid out on screen. */
@JsExport
object CardLayout {
    /** A block whose class marks it as a correct option, e.g. `<div class="ln ok">` in Anki decks. */
    private val correctBlock = Regex(
        """<(div|p|li)\b[^>]*\bclass=["']([^"']*\s)?(ok|correct|right)(\s[^"']*)?["'][^>]*>([\s\S]*?)</\1>""",
        RegexOption.IGNORE_CASE
    )

    /** A section label, e.g. `<div class="lbl">Kommentar</div>` in Anki decks. */
    private val labelBlock = Regex(
        """<(div|p)\b[^>]*\bclass=["']([^"']*\s)?(lbl|label)(\s[^"']*)?["'][^>]*>([\s\S]*?)</\1>""",
        RegexOption.IGNORE_CASE
    )

    /**
     * [answer] as the study screen shows it. Decks style their cards with their own CSS, which is
     * not imported, so the parts that matter get inline markup that both the web and Android's
     * HTML renderer understand: options marked correct (by a class such as `ok`) turn green with
     * a check mark, and section labels (class `lbl`) get a blank line above them and small capitals.
     */
    fun answerHtml(answer: String): String = highlightCorrectOptions(spaceLabels(answer))

    fun highlightCorrectOptions(answer: String): String = answer.replace(correctBlock) {
        val tag = it.groupValues[1]
        val fg = Palette.hex(Palette.CORRECT)
        val bg = Palette.hex(Palette.CORRECT_BACKGROUND)
        "<$tag style=\"background-color:$bg;border-left:4px solid $fg;border-radius:4px;padding:4px 8px;margin:2px 0\">" +
            "<span style=\"color:$fg;background-color:$bg\">✔ ${it.groupValues[5]}</span></$tag>"
    }

    private fun spaceLabels(answer: String): String = answer.replace(labelBlock) {
        val text = it.groupValues[5].let { t -> if ('<' in t) t else t.uppercase() }
        val gap = if (answer.substring(0, it.range.first).isBlank()) "" else "<br>"
        "$gap<div><small>$text</small></div>"
    }
}
