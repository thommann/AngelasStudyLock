package ai.mannhart.angelasstudylock.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Log
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.repository.ImportedCard
import ai.mannhart.angelasstudylock.shared.AnkiNotes
import ai.mannhart.angelasstudylock.shared.CardDocument
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class AnkiImportResult(
    val questionsByDeck: Map<String, List<ImportedCard>>,
    val totalCount: Int
)

object AnkiImporter {

    private const val TAG = "AnkiImporter"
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
        for (name in AnkiNotes.databaseFileNames) {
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
            deckNames[key] = deck.optString("name", AnkiNotes.DEFAULT_DECK_NAME)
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
                    noteDeckMap[nid] = deckNames[did] ?: AnkiNotes.DEFAULT_DECK_NAME
                }
            }
            cardsCursor.close()
        } catch (e: Exception) {
            Log.w(TAG, "Could not read cards table, using fallback deck", e)
        }

        // Fallback deck name if cards table was empty/missing
        val fallbackDeck = AnkiNotes.fallbackDeckName(deckNames.values.toTypedArray())

        class ModelInfo(
            val fieldNames: Array<String>,
            val questionTemplates: Array<String>,
            val answerTemplates: Array<String>,
            val isCloze: Boolean,
            val css: String,
        )
        val models = mutableMapOf<String, ModelInfo>()
        for (key in modelsJson.keys()) {
            val model = modelsJson.getJSONObject(key)
            val flds = model.getJSONArray("flds")
            val fieldNames = Array(flds.length()) { flds.getJSONObject(it).getString("name") }
            val tmpls = model.optJSONArray("tmpls")
            val count = tmpls?.length() ?: 0
            val qfmts = Array(count) { tmpls!!.getJSONObject(it).optString("qfmt") }
            val afmts = Array(count) { tmpls!!.getJSONObject(it).optString("afmt") }
            val isCloze = model.optInt("type", 0) == 1
            val css = CardDocument.sanitizeCss(model.optString("css"))
            models[key] = ModelInfo(fieldNames, qfmts, afmts, isCloze, css)
        }

        val mediaDir = getMediaDir(context)
        val mediaPrefix = "file://${mediaDir.absolutePath}/"

        val questionsByDeck = mutableMapOf<String, MutableList<ImportedCard>>()
        val notesCursor = db.rawQuery("SELECT id, guid, mid, flds FROM notes", null)

        while (notesCursor.moveToNext()) {
            val noteId = notesCursor.getLong(0)
            val guid = notesCursor.getString(1)
            val modelId = notesCursor.getString(2)
            val fieldsRaw = notesCursor.getString(3)

            val modelInfo = models[modelId] ?: continue
            val fields = AnkiNotes.splitFields(fieldsRaw, mediaPrefix)
            val deckName = noteDeckMap[noteId] ?: fallbackDeck

            val newQuestions = AnkiNotes.parseNoteWithTemplates(
                fields, modelInfo.fieldNames, modelInfo.questionTemplates, modelInfo.answerTemplates, modelInfo.isCloze
            ).map {
                ImportedCard(
                    Question(
                        questionText = it.question,
                        answerText = it.answer,
                        sourceId = AnkiNotes.sourceId(guid, it.ord)
                    ),
                    modelInfo.css
                )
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
}
