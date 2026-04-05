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
    val questions: List<Question>,
    val deckName: String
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
            // 1. Unzip .apkg
            extractZip(context, uri, tempDir)

            // 2. Extract media files to persistent storage
            extractMedia(tempDir, getMediaDir(context))

            // 3. Find the SQLite database
            val dbFile = findDatabaseFile(tempDir)
                ?: throw IllegalArgumentException("No Anki database found in .apkg file")

            // 4. Open and parse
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
        // Read the media mapping JSON: {"0": "image.png", "1": "audio.mp3"}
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

        val deckName = decksJson.keys().asSequence()
            .map { decksJson.getJSONObject(it) }
            .filter { it.optString("name") != "Default" }
            .firstOrNull()?.optString("name")
            ?: decksJson.keys().asSequence()
                .map { decksJson.getJSONObject(it).optString("name") }
                .firstOrNull()
            ?: "Anki Import"

        // Resolve media paths: replace src="filename" with src="file:///data/.../filename"
        val mediaDir = getMediaDir(context)
        val mediaPath = mediaDir.absolutePath

        val questions = mutableListOf<Question>()
        val notesCursor = db.rawQuery("SELECT mid, flds, tags FROM notes", null)

        while (notesCursor.moveToNext()) {
            val modelId = notesCursor.getString(0)
            val fieldsRaw = notesCursor.getString(1)
            val tags = notesCursor.getString(2).trim()

            val modelInfo = models[modelId] ?: continue
            val fields = fieldsRaw.split(FIELD_SEPARATOR).map { resolveMediaPaths(it, mediaPath) }

            if (modelInfo.isCloze) {
                val clozeQuestions = parseCloze(fields, tags, deckName)
                questions.addAll(clozeQuestions)
            } else {
                if (fields.size >= 2) {
                    val questionText = fields[0].trim()
                    val answerText = fields[1].trim()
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

    private fun resolveMediaPaths(html: String, mediaPath: String): String {
        // Replace <img src="filename"> with <img src="file:///path/filename">
        // Handles quotes (single/double), extra attributes before src, and whitespace
        return html
            .replace(Regex("""<img\s+([^>]*?)src=["'](?!file://|https?://)([^"']+)["']""")) {
                """<img ${it.groupValues[1]}src="file://$mediaPath/${it.groupValues[2]}""""
            }
            // Also handle [sound:filename.mp3] by removing them (no audio support)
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
                        topicTag = if (tags.isNotBlank()) "$deckName / $tags" else deckName
                    )
                )
            }
        }
        return questions
    }
}
