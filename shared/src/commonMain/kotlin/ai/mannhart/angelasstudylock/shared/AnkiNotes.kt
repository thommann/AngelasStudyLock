@file:OptIn(ExperimentalJsExport::class)

package ai.mannhart.angelasstudylock.shared

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport

@JsExport
data class QuestionAnswer(val question: String, val answer: String)

/**
 * Turns Anki notes into questions. The platforms only unzip the .apkg and read its SQLite
 * database; everything after that is here.
 */
@JsExport
object AnkiNotes {
    /** Separator between fields in the `notes.flds` column (ASCII 31). */
    const val FIELD_SEPARATOR = "\u001f"

    const val DEFAULT_DECK_NAME = "Anki Import"

    /** Database file names inside an .apkg, in order of preference. */
    val databaseFileNames: Array<String> = arrayOf("collection.anki21", "collection.anki2", "collection.anki21b")

    private val imgSrc = Regex("""<img\s+([^>]*?)src=["'](?!file://|https?://|data:)([^"']+)["']""")
    private val sound = Regex("""\[sound:[^\]]+\]""")
    private val answerSeparator = Regex("""^\s*<hr\s+id=["']?answer["']?\s*/?>""", RegexOption.IGNORE_CASE)
    private val cloze = Regex("""\{\{c(\d+)::(.+?)(?:::(.+?))?\}\}""")

    /** Prefixes relative image sources with [mediaPrefix] and removes [sound:...] tags. */
    fun resolveMediaPaths(html: String, mediaPrefix: String): String =
        html.replace(imgSrc) { """<img ${it.groupValues[1]}src="$mediaPrefix${it.groupValues[2]}"""" }
            .replace(sound, "")

    /** Splits a raw `flds` value into its fields, resolving media paths. */
    fun splitFields(fieldsRaw: String, mediaPrefix: String): Array<String> =
        fieldsRaw.split(FIELD_SEPARATOR).map { resolveMediaPaths(it, mediaPrefix) }.toTypedArray()

    /** Questions for one note: one per cloze number for cloze notes, else front/back. */
    fun parseNote(fields: Array<String>, isCloze: Boolean): Array<QuestionAnswer> =
        if (isCloze) parseCloze(fields)
        else if (fields.size >= 2) {
            val q = fields[0].trim()
            val a = fields[1].trim()
            if (q.isNotBlank() && a.isNotBlank()) arrayOf(QuestionAnswer(q, a)) else emptyArray()
        } else emptyArray()

    /**
     * Questions for one note rendered through its note type's card templates, as Anki shows
     * them: one per template whose front is not empty. The back leaves out `{{FrontSide}}`,
     * because the app shows the question above the answer anyway. Cloze notes, and notes
     * whose type has no templates, go through [parseNote].
     */
    fun parseNoteWithTemplates(
        fields: Array<String>,
        fieldNames: Array<String>,
        questionTemplates: Array<String>,
        answerTemplates: Array<String>,
        isCloze: Boolean,
    ): Array<QuestionAnswer> {
        if (isCloze || questionTemplates.isEmpty()) return parseNote(fields, isCloze)
        val values = fieldNames.withIndex().associate { (i, name) -> name to (fields.getOrNull(i) ?: "") }
        val result = mutableListOf<QuestionAnswer>()
        for ((i, qfmt) in questionTemplates.withIndex()) {
            val question = AnkiTemplate.render(qfmt, values).trim()
            if (!AnkiTemplate.hasContent(question)) continue
            val afmt = answerTemplates.getOrNull(i) ?: continue
            val answer = AnkiTemplate.render(afmt, values + ("FrontSide" to ""))
                .replace(answerSeparator, "")
                .trim()
            if (AnkiTemplate.hasContent(answer)) result.add(QuestionAnswer(question, answer))
        }
        return result.toTypedArray()
    }

    fun parseCloze(fields: Array<String>): Array<QuestionAnswer> {
        if (fields.isEmpty()) return emptyArray()
        val text = fields[0]
        val extra = if (fields.size > 1) fields[1].trim() else ""
        val matches = cloze.findAll(text).toList()
        if (matches.isEmpty()) return emptyArray()

        val result = mutableListOf<QuestionAnswer>()
        for (num in matches.map { it.groupValues[1].toInt() }.distinct()) {
            var questionText = text
            val answerParts = mutableListOf<String>()
            for (match in matches) {
                val answer = match.groupValues[2]
                val hint = match.groupValues[3]
                if (match.groupValues[1].toInt() == num) {
                    val placeholder = if (hint.isNotBlank()) "<b>[$hint]</b>" else "<b>[...]</b>"
                    questionText = questionText.replace(match.value, placeholder)
                    answerParts.add(answer)
                } else {
                    questionText = questionText.replace(match.value, answer)
                }
            }
            val a = answerParts.joinToString(", ").let { if (extra.isNotBlank()) "$it<br>$extra" else it }
            if (questionText.isNotBlank() && a.isNotBlank()) {
                result.add(QuestionAnswer(questionText.trim(), a.trim()))
            }
        }
        return result.toTypedArray()
    }

    /** Deck used for notes without cards: the first non-"Default" deck. */
    fun fallbackDeckName(deckNames: Array<String>): String =
        deckNames.firstOrNull { it != "Default" } ?: deckNames.firstOrNull() ?: DEFAULT_DECK_NAME
}
