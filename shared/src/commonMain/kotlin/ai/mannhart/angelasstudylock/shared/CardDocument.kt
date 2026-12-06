@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/**
 * Shows a card. Android puts [page] in a WebView; the web app puts [styles] and [body] in a
 * shadow root, so deck CSS and app CSS never touch each other.
 *
 * A card imported with its deck's CSS is shown as Anki shows it, in night mode: one `.card`
 * element with the `nightMode` / `night_mode` classes, the deck's CSS over Anki's defaults, and
 * once revealed the back as Anki's usual template has it: the front, `<hr id=answer>`, the answer.
 * Nothing of the app's own styling applies to it.
 *
 * Cards without deck CSS (added in the app, the samples, imports from before CSS was kept) use
 * the app's style: the answer in a highlighted box above the question.
 */
@JsExport
object CardDocument {
    private val cssImport = Regex("""@import[^;]*;?""", RegexOption.IGNORE_CASE)
    private val cssUrl = Regex("""url\s*\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val styleEnd = Regex("""</style""", RegexOption.IGNORE_CASE)

    /**
     * [css] without what would fetch anything (`@import`, `url(…)`: remote fonts, images,
     * tracking) and without anything that could close the `<style>` element it goes into.
     */
    fun sanitizeCss(css: String): String =
        css.replace(cssImport, "").replace(cssUrl, "none").replace(styleEnd, "")

    /** CSS for a card with [deckCss], or the app's card style if it is empty. */
    fun styles(deckCss: String): String =
        if (deckCss.isBlank()) appStyles() else ANKI_DEFAULTS + sanitizeCss(deckCss)

    /** Markup for a card; [answerHtml] is null until revealed. Both are trusted to be sanitized. */
    fun body(questionHtml: String, answerHtml: String?, deckCss: String): String =
        if (deckCss.isBlank()) appBody(questionHtml, answerHtml)
        else "<div class=\"anki-root\"><div class=\"card nightMode night_mode\">$questionHtml" +
            (if (answerHtml != null) "<hr id=answer>$answerHtml" else "") + "</div></div>"

    /** A complete HTML page for a card, for Android's WebView. */
    fun page(questionHtml: String, answerHtml: String?, deckCss: String): String =
        "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>${styles(deckCss)}" +
            (if (deckCss.isBlank()) appPageStyles(answerHtml != null) else "") +
            "</style></head><body>${body(questionHtml, answerHtml, deckCss)}</body></html>"

    /** Card text as HTML: HTML as is, plain text escaped with its line breaks kept. */
    fun contentHtml(text: String): String = if ('<' in text) text else plainText(text)

    /** Plain text (no HTML) shown as is, keeping its line breaks. */
    fun plainText(text: String): String =
        "<span class=\"plain\">" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</span>"

    /**
     * What Anki's reviewer provides before a deck's CSS: the card fills the view with a margin,
     * nothing inherited from the app (`.anki-root`, for the web app's shadow root),
     * images fit the width, and night mode is light text on Anki's dark canvas. A deck that sets
     * its own colours (on `.card`, as Anki's default note types do) overrides them.
     */
    private const val ANKI_DEFAULTS = """
html, body { margin: 0; height: 100%; }
.anki-root { all: initial; display: flex; flex-direction: column; flex: 1; min-height: 100%; }
.card { box-sizing: border-box; min-height: 100%; flex: 1; padding: 20px; overflow-wrap: break-word; }
.nightMode { color: #fcfcfc; background-color: #2c2c2c; }
img { max-width: 100%; }
"""

    private fun appStyles(): String {
        val text = Palette.hex(Palette.TEXT_PRIMARY)
        val accent = Palette.hex(Palette.ACCENT)
        val accentDark = Palette.hex(Palette.ACCENT_DARK)
        val border = Palette.hex(Palette.BORDER)
        return """
            :host, html, body { margin: 0; padding: 0; background: transparent; color: $text;
              font-family: -apple-system, system-ui, Roboto, "Segoe UI", sans-serif; font-size: 18px;
              line-height: 1.4; overflow-wrap: anywhere; -webkit-text-size-adjust: 100%; }
            .sl-root { display: flex; flex-direction: column; gap: 24px; }
            .sl-answer { background: $accentDark; border: 2px solid $accent; border-radius: 12px; padding: 16px; }
            img { max-width: 100%; height: auto; }
            td, th { border: 1px solid $border; padding: 4px 8px; }
            table { border-collapse: collapse; }
            hr { border: 0; border-top: 1px solid $border; }
            .plain { white-space: pre-wrap; }
        """.trimIndent()
    }

    /** Padded like the app's cards; the question centred vertically until the answer shows. */
    private fun appPageStyles(revealed: Boolean): String =
        "\nbody { box-sizing: border-box; min-height: 100vh; padding: 24px; display: flex; flex-direction: column; " +
            "justify-content: ${if (revealed) "flex-start" else "center"}; }"

    private fun appBody(questionHtml: String, answerHtml: String?): String = buildString {
        append("""<div class="sl-root">""")
        if (answerHtml != null) append("""<div class="sl-answer">""").append(answerHtml).append("</div>")
        append("""<div class="sl-question">""").append(questionHtml).append("</div>")
        append("</div>")
    }
}
