@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

/**
 * Shows a card as Anki's reviewer does in night mode: one `.card` element with the `nightMode` /
 * `night_mode` classes, styled by the CSS of the note type it was imported from, and once
 * revealed the back as Anki's usual template has it: the front, `<hr id=answer>`, the answer.
 * Android puts [page] in a WebView; the web app puts [styles] and [body] in a shadow root, so
 * deck CSS and app CSS never touch each other.
 */
@JsExport
object CardDocument {
    private val cssImport = Regex("""@import[^;]*;?""", RegexOption.IGNORE_CASE)
    private val cssUrl = Regex("""url\s*\([^)]*\)""", RegexOption.IGNORE_CASE)
    private val styleEnd = Regex("""</style""", RegexOption.IGNORE_CASE)

    /**
     * What Anki's reviewer provides before a deck's CSS: the card fills the view with a margin,
     * nothing inherited from the app (`.anki-root`, for the web app's shadow root), images fit
     * the width, and night mode is light text on Anki's dark canvas. A deck that sets its own
     * colours (on `.card`, as Anki's default note types do) overrides them.
     */
    private const val ANKI_DEFAULTS = """
html, body { margin: 0; height: 100%; }
.anki-root { all: initial; display: flex; flex-direction: column; flex: 1; min-height: 100%; }
.card { box-sizing: border-box; min-height: 100%; flex: 1; padding: 20px; overflow-wrap: break-word; }
.nightMode { color: #fcfcfc; background-color: #2c2c2c; }
img { max-width: 100%; }
"""

    /**
     * CSS for cards without a deck's (added in the app, the samples): Anki's default note type
     * styling without its fixed black-on-white colours, so they show in night mode.
     */
    const val DEFAULT_CSS = ".card { font-family: arial; font-size: 20px; text-align: center; }"

    /**
     * [css] without what would fetch anything (`@import`, `url(…)`: remote fonts, images,
     * tracking) and without anything that could close the `<style>` element it goes into.
     */
    fun sanitizeCss(css: String): String =
        css.replace(cssImport, "").replace(cssUrl, "none").replace(styleEnd, "")

    /** CSS for a card whose note type has [deckCss] (null or blank: [DEFAULT_CSS]). */
    fun styles(deckCss: String?): String =
        ANKI_DEFAULTS + sanitizeCss(deckCss?.takeIf { it.isNotBlank() } ?: DEFAULT_CSS)

    /** Markup for a card; [answerHtml] is null until revealed. Both are trusted to be sanitized. */
    fun body(questionHtml: String, answerHtml: String?): String =
        "<div class=\"anki-root\"><div class=\"card nightMode night_mode\">$questionHtml" +
            (if (answerHtml != null) "<hr id=answer>$answerHtml" else "") + "</div></div>"

    /** A complete HTML page for a card, for Android's WebView. */
    fun page(questionHtml: String, answerHtml: String?, deckCss: String?): String =
        "<!DOCTYPE html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
            "<style>${styles(deckCss)}</style></head><body>${body(questionHtml, answerHtml)}</body></html>"

    /** Card text as HTML: HTML as is, plain text escaped with its line breaks kept. */
    fun contentHtml(text: String): String =
        if ('<' in text) text
        else "<span>" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>") + "</span>"
}
