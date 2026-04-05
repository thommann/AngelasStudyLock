package ai.mannhart.angelasstudylock.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.text.Html
import android.util.Log
import ai.mannhart.angelasstudylock.data.model.Question
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class AnkiImportResult(
    val questions: List<Question>,
    val deckName: String
)

object AnkiImporter {

    private const val TAG = "AnkiImporter"
    private const val FIELD_SEPARATOR = "\u001f" // ASCII 31

    fun import(context: Context, uri: Uri): AnkiImportResult {
        val tempDir = File(context.cacheDir, "anki_import_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        try {
            // 1. Unzip .apkg
            extractZip(context, uri, tempDir)

            // 2. Find the SQLite database
            val dbFile = findDatabaseFile(tempDir)
                ?: throw IllegalArgumentException("No Anki database found in .apkg file")

            // 3. Open and parse
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                return parseDatabase(db)
            } finally {
                db.close()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun extractZip(context: Context, uri: Uri, destDir: File) {
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val outFile = File(destDir, entry.name)
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { out ->
                            zip.copyTo(out)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
    }

    private fun findDatabaseFile(dir: File): File? {
        // Try known names in order of preference
        val candidates = listOf("collection.anki21", "collection.anki2", "collection.anki21b")
        for (name in candidates) {
            val f = File(dir, name)
            if (f.exists()) return f
        }
        // Fallback: look for any .anki2/.anki21 file
        return dir.listFiles()?.firstOrNull {
            it.name.endsWith(".anki2") || it.name.endsWith(".anki21")
        }
    }

    private fun parseDatabase(db: SQLiteDatabase): AnkiImportResult {
        // Read models and decks from col table
        val colCursor = db.rawQuery("SELECT models, decks FROM col LIMIT 1", null)
        if (!colCursor.moveToFirst()) {
            colCursor.close()
            throw IllegalArgumentException("Empty Anki collection")
        }

        val modelsJson = JSONObject(colCursor.getString(0))
        val decksJson = JSONObject(colCursor.getString(1))
        colCursor.close()

        // Build model info map: modelId -> (fieldNames, isCloze)
        data class ModelInfo(val fieldNames: List<String>, val isCloze: Boolean)
        val models = mutableMapOf<String, ModelInfo>()
        for (key in modelsJson.keys()) {
            val model = modelsJson.getJSONObject(key)
            val flds = model.getJSONArray("flds")
            val fieldNames = (0 until flds.length()).map {
                flds.getJSONObject(it).getString("name")
            }
            val isCloze = model.optInt("type", 0) == 1
            models[key] = ModelInfo(fieldNames, isCloze)
        }

        // Get primary deck name for the topic tag
        val deckName = decksJson.keys().asSequence()
            .map { decksJson.getJSONObject(it) }
            .filter { it.optString("name") != "Default" }
            .firstOrNull()?.optString("name")
            ?: decksJson.keys().asSequence()
                .map { decksJson.getJSONObject(it).optString("name") }
                .firstOrNull()
            ?: "Anki Import"

        // Read notes
        val questions = mutableListOf<Question>()
        val notesCursor = db.rawQuery("SELECT mid, flds, tags FROM notes", null)

        while (notesCursor.moveToNext()) {
            val modelId = notesCursor.getString(0)
            val fieldsRaw = notesCursor.getString(1)
            val tags = notesCursor.getString(2).trim()

            val modelInfo = models[modelId] ?: continue
            val fields = fieldsRaw.split(FIELD_SEPARATOR)

            if (modelInfo.isCloze) {
                // Handle cloze deletions
                val clozeQuestions = parseCloze(fields, tags, deckName)
                questions.addAll(clozeQuestions)
            } else {
                // Basic: field[0] = question, field[1] = answer
                if (fields.size >= 2) {
                    val questionText = stripHtml(fields[0])
                    val answerText = stripHtml(fields[1])
                    if (questionText.isNotBlank() && answerText.isNotBlank()) {
                        questions.add(
                            Question(
                                questionText = questionText,
                                answerText = answerText,
                                topicTag = if (tags.isNotBlank()) "$deckName / $tags" else deckName
                            )
                        )
                    }
                }
            }
        }
        notesCursor.close()

        Log.d(TAG, "Imported ${questions.size} questions from '$deckName'")
        return AnkiImportResult(questions, deckName)
    }

    private fun parseCloze(fields: List<String>, tags: String, deckName: String): List<Question> {
        if (fields.isEmpty()) return emptyList()
        val text = fields[0]
        val extra = if (fields.size > 1) stripHtml(fields[1]) else ""
        val questions = mutableListOf<Question>()

        // Find all {{c1::answer::hint}} or {{c1::answer}} patterns
        val clozePattern = Regex("""\{\{c(\d+)::(.+?)(?:::(.+?))?\}\}""")
        val matches = clozePattern.findAll(text).toList()

        if (matches.isEmpty()) return emptyList()

        // Group by cloze number
        val clozeNumbers = matches.map { it.groupValues[1].toInt() }.distinct()

        for (num in clozeNumbers) {
            // Build question: replace this cloze with [...] or [hint], keep others revealed
            var questionText = text
            var answerParts = mutableListOf<String>()

            for (match in matches) {
                val cNum = match.groupValues[1].toInt()
                val answer = match.groupValues[2]
                val hint = match.groupValues[3]

                if (cNum == num) {
                    val placeholder = if (hint.isNotBlank()) "[$hint]" else "[...]"
                    questionText = questionText.replace(match.value, placeholder)
                    answerParts.add(answer)
                } else {
                    // Reveal other clozes
                    questionText = questionText.replace(match.value, answer)
                }
            }

            val q = stripHtml(questionText)
            val a = answerParts.joinToString(", ").let {
                if (extra.isNotBlank()) "$it\n$extra" else it
            }

            if (q.isNotBlank() && a.isNotBlank()) {
                questions.add(
                    Question(
                        questionText = q,
                        answerText = a,
                        topicTag = if (tags.isNotBlank()) "$deckName / $tags" else deckName
                    )
                )
            }
        }

        return questions
    }

    @Suppress("DEPRECATION")
    private fun stripHtml(html: String): String {
        if (!html.contains('<')) return html.trim()
        return Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
            .toString()
            .trim()
    }
}
