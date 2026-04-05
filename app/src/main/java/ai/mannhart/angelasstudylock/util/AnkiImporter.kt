package ai.mannhart.angelasstudylock.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import ai.mannhart.angelasstudylock.data.model.Question
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class AnkiImportResult(
    val questionsByDeck: Map<String, List<Question>>,
    val totalCount: Int
)

object AnkiImporter {

    private const val TAG = "AnkiImporter"
    private const val FIELD_SEPARATOR = "\u001f" // ASCII 31
    const val MEDIA_DIR = "anki_media"

    fun getMediaDir(context: Context): File {
        val dir = File(context.filesDir, MEDIA_DIR)
        dir.mkdirs()
        return dir
    }

    fun import(context: Context, uri: Uri): AnkiImportResult {
        val tempDir = File(context.cacheDir, "anki_import_${System.currentTimeMillis()}")
        tempDir.mkdirs()

        try {
            extractZip(context, uri, tempDir)
            extractMedia(tempDir, getMediaDir(context))

            val dbFile = findDatabaseFile(tempDir)
                ?: throw IllegalArgumentException("No Anki database found in .apkg file")

            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                return parseDatabase(db, context)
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
                        require(outFile.canonicalPath.startsWith(destDir.canonicalPath + File.separator)) {
                            "Zip entry escapes destination: ${entry.name}"
                        }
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

    private fun extractMedia(tempDir: File, mediaDir: File) {
        val mediaFile = File(tempDir, "media")
        if (!mediaFile.exists()) return

        val mapping = try {
            JSONObject(mediaFile.readText())
        } catch (_: Exception) {
            return
        }

        for (key in mapping.keys()) {
            val originalName = mapping.getString(key)
            val sourceFile = File(tempDir, key)
            if (sourceFile.exists()) {
                val destFile = File(mediaDir, originalName)
                sourceFile.copyTo(destFile, overwrite = true)
            }
        }

        Log.d(TAG, "Extracted ${mapping.length()} media files")
    }

    private fun findDatabaseFile(dir: File): File? {
        val candidates = listOf("collection.anki21", "collection.anki2", "collection.anki21b")
        for (name in candidates) {
            val f = File(dir, name)
            if (f.exists()) return f
        }
        return dir.listFiles()?.firstOrNull {
            it.name.endsWith(".anki2") || it.name.endsWith(".anki21")
        }
    }

    private fun parseDatabase(db: SQLiteDatabase, context: Context): AnkiImportResult {
        val colCursor = db.rawQuery("SELECT models, decks FROM col LIMIT 1", null)
        if (!colCursor.moveToFirst()) {
            colCursor.close()
            throw IllegalArgumentException("Empty Anki collection")
        }

        val modelsJson = JSONObject(colCursor.getString(0))
        val decksJson = JSONObject(colCursor.getString(1))
        colCursor.close()

        // Build deck ID → name map
        val deckNames = mutableMapOf<String, String>()
        for (key in decksJson.keys()) {
            val deck = decksJson.getJSONObject(key)
            deckNames[key] = deck.optString("name", "Anki Import")
        }

        // Build note ID → deck name map via the cards table
        // Each card has nid (note ID) and did (deck ID)
        val noteDeckMap = mutableMapOf<Long, String>()
        try {
            val cardsCursor = db.rawQuery("SELECT nid, did FROM cards", null)
            while (cardsCursor.moveToNext()) {
                val nid = cardsCursor.getLong(0)
                val did = cardsCursor.getString(1)
                // Use first card's deck for each note (a note can have multiple cards)
                if (nid !in noteDeckMap) {
                    noteDeckMap[nid] = deckNames[did] ?: "Anki Import"
                }
            }
            cardsCursor.close()
        } catch (e: Exception) {
            Log.w(TAG, "Could not read cards table, using fallback deck", e)
        }

        // Fallback deck name if cards table was empty/missing
        val fallbackDeck = deckNames.values
            .firstOrNull { it != "Default" }
            ?: deckNames.values.firstOrNull()
            ?: "Anki Import"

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

        val mediaDir = getMediaDir(context)
        val mediaPath = mediaDir.absolutePath

        val questionsByDeck = mutableMapOf<String, MutableList<Question>>()
        val notesCursor = db.rawQuery("SELECT id, mid, flds, tags FROM notes", null)

        while (notesCursor.moveToNext()) {
            val noteId = notesCursor.getLong(0)
            val modelId = notesCursor.getString(1)
            val fieldsRaw = notesCursor.getString(2)
            val tags = notesCursor.getString(3).trim()

            val modelInfo = models[modelId] ?: continue
            val fields = fieldsRaw.split(FIELD_SEPARATOR).map { resolveMediaPaths(it, mediaPath) }
            val deckName = noteDeckMap[noteId] ?: fallbackDeck

            val newQuestions = if (modelInfo.isCloze) {
                parseCloze(fields, tags, deckName)
            } else {
                if (fields.size >= 2) {
                    val questionText = fields[0].trim()
                    val answerText = fields[1].trim()
                    if (questionText.isNotBlank() && answerText.isNotBlank()) {
                        listOf(
                            Question(
                                questionText = questionText,
                                answerText = answerText,
                                topicTag = tags
                            )
                        )
                    } else emptyList()
                } else emptyList()
            }

            if (newQuestions.isNotEmpty()) {
                questionsByDeck.getOrPut(deckName) { mutableListOf() }.addAll(newQuestions)
            }
        }
        notesCursor.close()

        val total = questionsByDeck.values.sumOf { it.size }
        Log.d(TAG, "Imported $total questions across ${questionsByDeck.size} decks: ${questionsByDeck.keys}")
        return AnkiImportResult(questionsByDeck, total)
    }

    private fun resolveMediaPaths(html: String, mediaPath: String): String {
        return html
            .replace(Regex("""<img\s+([^>]*?)src=["'](?!file://|https?://)([^"']+)["']""")) {
                """<img ${it.groupValues[1]}src="file://$mediaPath/${it.groupValues[2]}""""
            }
            .replace(Regex("""\[sound:[^\]]+\]"""), "")
    }

    private fun parseCloze(fields: List<String>, tags: String, deckName: String): List<Question> {
        if (fields.isEmpty()) return emptyList()
        val text = fields[0]
        val extra = if (fields.size > 1) fields[1].trim() else ""
        val questions = mutableListOf<Question>()

        val clozePattern = Regex("""\{\{c(\d+)::(.+?)(?:::(.+?))?\}\}""")
        val matches = clozePattern.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()

        val clozeNumbers = matches.map { it.groupValues[1].toInt() }.distinct()

        for (num in clozeNumbers) {
            var questionText = text
            val answerParts = mutableListOf<String>()

            for (match in matches) {
                val cNum = match.groupValues[1].toInt()
                val answer = match.groupValues[2]
                val hint = match.groupValues[3]

                if (cNum == num) {
                    val placeholder = if (hint.isNotBlank()) "<b>[$hint]</b>" else "<b>[...]</b>"
                    questionText = questionText.replace(match.value, placeholder)
                    answerParts.add(answer)
                } else {
                    questionText = questionText.replace(match.value, answer)
                }
            }

            val a = answerParts.joinToString(", ").let {
                if (extra.isNotBlank()) "$it<br>$extra" else it
            }

            if (questionText.isNotBlank() && a.isNotBlank()) {
                questions.add(
                    Question(
                        questionText = questionText.trim(),
                        answerText = a.trim(),
                        topicTag = tags
                    )
                )
            }
        }
        return questions
    }
}
