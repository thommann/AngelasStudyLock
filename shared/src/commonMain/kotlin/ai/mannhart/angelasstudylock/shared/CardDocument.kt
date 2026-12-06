@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/**
 * Shows a card the way Anki does: its HTML styled by the CSS of the note type it was imported
 * from. Android puts [page] in a WebView; the web app puts [styles] and [body] in a shadow root,
 * so deck CSS and app CSS never touch each other.
 *
 * A card with deck CSS is a rounded panel styled entirely by the deck, as Anki shows it. Decks
 * with night-mode rules render in Anki's night mode: the `.card` element also carries the
 * `nightMode` / `night_mode` classes, over Anki's dark defaults. Decks without them render in
 * light mode, over Anki's black-on-white defaults ([isLight]). Cards without deck CSS (added in
 * the app, or imported before CSS was kept) use the app's own dark style.
 */
@JsExport
object CardDocument {
    private val nightModeRules = Regex("""night_?mode|prefers-color-scheme\s*:\s*dark""", RegexOption.IGNORE_CASE)
    private val cssImport = Regex("""@import[^;]*;?""", RegexOption.IGNORE_CASE)
    private val cssUrl = Regex("""url\s*\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val styleEnd = Regex("""</style""", RegexOption.IGNORE_CASE)

    /** Anki's night-mode text and card colours, for decks whose dark variant leaves them unset. */
    private const val ANKI_NIGHT_TEXT = "#fcfcfc"
    private const val ANKI_NIGHT_CANVAS = "#2c2c2c"

    /**
     * [css] without what would fetch anything (`@import`, `url(…)`: remote fonts, images,
     * tracking) and without anything that could close the `<style>` element it goes into.
     */
    fun sanitizeCss(css: String): String =
        css.replace(cssImport, "").replace(cssUrl, "none").replace(styleEnd, "")

    /** Whether cards of [deckCss] show light: the deck has CSS but no dark variant of it. */
    fun isLight(deckCss: String): Boolean = deckCss.isNotBlank() && !nightModeRules.containsMatchIn(deckCss)

    /** CSS for a card: the app's base, then the deck's [deckCss] (may be empty), then overrides. */
    fun styles(deckCss: String): String {
        val text = Palette.hex(Palette.TEXT_PRIMARY)
        val accent = Palette.hex(Palette.ACCENT)
        val accentDark = Palette.hex(Palette.ACCENT_DARK)
        val border = Palette.hex(Palette.BORDER)
        val light = isLight(deckCss)
        return buildString {
            append(
                """
                :host, html, body { margin: 0; padding: 0; background: transparent; color: $text;
                  font-family: -apple-system, system-ui, Roboto, "Segoe UI", sans-serif; font-size: 18px;
                  line-height: 1.4; overflow-wrap: anywhere; -webkit-text-size-adjust: 100%; }
                .sl-root { display: flex; flex-direction: column; gap: 24px; }
                .sl-answer { border: 2px solid $accent; border-radius: 12px; }
                .card { font-size: 18px; text-align: left; }
                img { max-width: 100%; height: auto; }
                td, th { border: 1px solid ${if (light) "#ccc" else border}; padding: 4px 8px; }
                table { border-collapse: collapse; }
                hr { border: 0; border-top: 1px solid ${if (light) "#ccc" else border}; }
                .plain { white-space: pre-wrap; }

                """.trimIndent()
            )
            // Before the deck's CSS, so the deck can change them: Anki's defaults for the mode,
            // or the app's own style for cards without deck CSS.
            when {
                deckCss.isBlank() -> append(".card { color: $text; }\n.sl-answer { background: $accentDark; padding: 16px; }\n")
                light -> append(".card { color: #000; background-color: #fff; }\n.sl-answer { overflow: hidden; }\n")
                else -> append(".card { color: $ANKI_NIGHT_TEXT; background-color: $ANKI_NIGHT_CANVAS; }\n.sl-answer { overflow: hidden; }\n")
            }
            append(sanitizeCss(deckCss))
            // Text is always left-aligned; a deck card is a rounded panel in its own colours.
            append("\n.card { text-align: left !important; max-width: none !important; margin: 0 !important; ")
            if (deckCss.isBlank()) append("padding: 0 !important; background: transparent !important; }\n")
            else append("padding: 16px !important; border-radius: 10px; }\n")
        }
    }

    /**
     * Markup for a card: the answer (if [answerHtml] is not null) in the highlighted answer box
     * above the question, as the study screen shows it. Both are trusted to be sanitized already.
     */
    fun body(questionHtml: String, answerHtml: String?, deckCss: String): String = buildString {
        val classes = if (isLight(deckCss)) "card" else "card nightMode night_mode"
        append("""<div class="sl-root">""")
        if (answerHtml != null) {
            append("""<div class="sl-answer"><div class="$classes">""").append(answerHtml).append("</div></div>")
        }
        append("""<div class="sl-question"><div class="$classes">""").append(questionHtml).append("</div></div>")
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
            "<body>${body(questionHtml, answerHtml, deckCss)}</body></html>"

    /** Card text as HTML: HTML as is, plain text escaped with its line breaks kept. */
    fun contentHtml(text: String): String = if ('<' in text) text else plainText(text)

    /** Plain text (no HTML) shown as is, keeping its line breaks. */
    fun plainText(text: String): String =
        "<span class=\"plain\">" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</span>"
}
