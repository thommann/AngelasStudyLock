@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/**
 * Shows a card the way Anki does: its HTML styled by the CSS of the note type it was imported
 * from. Android puts [page] in a WebView; the web app puts [styles] and [body] in a shadow root,
 * so deck CSS and app CSS never touch each other.
 *
 * The app is dark, so cards render in Anki's night mode: the `.card` element also carries the
 * `nightMode` / `night_mode` classes that decks use for their dark variants. The card's own
 * background gives way to the app's, and decks without night-mode rules get the app's text colour.
 */
@JsExport
object CardDocument {
    private val nightModeRules = Regex("""night_?mode|prefers-color-scheme\s*:\s*dark""", RegexOption.IGNORE_CASE)
    private val cssImport = Regex("""@import[^;]*;?""", RegexOption.IGNORE_CASE)
    private val cssUrl = Regex("""url\s*\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val styleEnd = Regex("""</style""", RegexOption.IGNORE_CASE)

    private const val CARD_CLASSES = "card nightMode night_mode"

    /**
     * [css] without what would fetch anything (`@import`, `url(…)`: remote fonts, images,
     * tracking) and without anything that could close the `<style>` element it goes into.
     */
    fun sanitizeCss(css: String): String =
        css.replace(cssImport, "").replace(cssUrl, "none").replace(styleEnd, "")

    /** CSS for a card: the app's base, then the deck's [deckCss] (may be empty), then overrides. */
    fun styles(deckCss: String): String {
        val text = Palette.hex(Palette.TEXT_PRIMARY)
        val accent = Palette.hex(Palette.ACCENT)
        val accentDark = Palette.hex(Palette.ACCENT_DARK)
        val border = Palette.hex(Palette.BORDER)
        val deckHasNightMode = nightModeRules.containsMatchIn(deckCss)
        return buildString {
            append(
                """
                :host, html, body { margin: 0; padding: 0; background: transparent; color: $text;
                  font-family: -apple-system, system-ui, Roboto, "Segoe UI", sans-serif; font-size: 18px;
                  line-height: 1.4; overflow-wrap: anywhere; -webkit-text-size-adjust: 100%; }
                .sl-root { display: flex; flex-direction: column; gap: 24px; }
                .sl-answer { background: $accentDark; border: 2px solid $accent; border-radius: 12px; padding: 16px; }
                .card { color: $text; font-size: 18px; text-align: left; }
                .sl-answer .card { font-size: 17px; }
                img { max-width: 100%; height: auto; }
                td, th { border: 1px solid $border; padding: 4px 8px; }
                table { border-collapse: collapse; }
                hr { border: 0; border-top: 1px solid $border; }
                .plain { white-space: pre-wrap; }

                """.trimIndent()
            )
            append(sanitizeCss(deckCss))
            // The card sits on the app's surface, not on the deck's page colour; text is always
            // left-aligned. Decks without dark variants would show their (dark) text on it.
            append("\n.card { background: transparent !important; text-align: left !important; ")
            append("max-width: none !important; margin: 0 !important; padding: 0 !important; }\n")
            if (!deckHasNightMode) append(".card { color: $text !important; }\n")
        }
    }

    /**
     * Markup for a card: the answer (if [answerHtml] is not null) in the highlighted answer box
     * above the question, as the study screen shows it. Both are trusted to be sanitized already.
     */
    fun body(questionHtml: String, answerHtml: String?): String = buildString {
        append("""<div class="sl-root">""")
        if (answerHtml != null) {
            append("""<div class="sl-answer"><div class="$CARD_CLASSES">""").append(answerHtml).append("</div></div>")
        }
        append("""<div class="sl-question"><div class="$CARD_CLASSES">""").append(questionHtml).append("</div></div>")
        append("</div>")
    }

    /**
     * A complete HTML page for a card, for Android's WebView: padded like the app's cards, the
     * question centred vertically until the answer is shown above it.
     */
    fun page(questionHtml: String, answerHtml: String?, deckCss: String): String =
        "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>${styles(deckCss)}\n" +
            "body { box-sizing: border-box; min-height: 100vh; padding: 24px; display: flex; flex-direction: column; " +
            "justify-content: ${if (answerHtml == null) "center" else "flex-start"}; }</style></head>" +
            "<body>${body(questionHtml, answerHtml)}</body></html>"

    /** Card text as HTML: HTML as is, plain text escaped with its line breaks kept. */
    fun contentHtml(text: String): String = if ('<' in text) text else plainText(text)

    /** Plain text (no HTML) shown as is, keeping its line breaks. */
    fun plainText(text: String): String =
        "<span class=\"plain\">" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</span>"
}
