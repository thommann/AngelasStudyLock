package ai.mannhart.angelasstudylock.di

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.res.ResourcesCompat
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import ai.mannhart.angelasstudylock.R
import ai.mannhart.angelasstudylock.data.datastore.dataStore
import ai.mannhart.angelasstudylock.util.AnkiImporter
import androidx.room.migration.Migration
import java.io.File
import java.io.FileOutputStream
import ai.mannhart.angelasstudylock.data.db.AlbumDao
import ai.mannhart.angelasstudylock.data.db.AppDatabase
import ai.mannhart.angelasstudylock.data.db.BlockConfigDao
import ai.mannhart.angelasstudylock.data.db.QuestionDao
import ai.mannhart.angelasstudylock.data.db.QuoteDao
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import ai.mannhart.angelasstudylock.data.repository.BlockConfigRepository
import ai.mannhart.angelasstudylock.shared.AlbumPaths
import ai.mannhart.angelasstudylock.shared.SeedData
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        val migration1to2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS quotes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, text TEXT NOT NULL)")
            }
        }

        val migration2to3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS albums (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("ALTER TABLE questions ADD COLUMN albumId INTEGER DEFAULT NULL")
                // Migrate old study status values to new names
                db.execSQL("UPDATE questions SET albumBucket = 'CORRECT_ONCE' WHERE albumBucket = 'CORRECT_1'")
                db.execSQL("UPDATE questions SET albumBucket = 'MASTERED' WHERE albumBucket IN ('CORRECT_2', 'CORRECT_3_PLUS')")
                db.execSQL("UPDATE questions SET previousAlbum = 'CORRECT_ONCE' WHERE previousAlbum = 'CORRECT_1'")
                db.execSQL("UPDATE questions SET previousAlbum = 'MASTERED' WHERE previousAlbum IN ('CORRECT_2', 'CORRECT_3_PLUS')")
            }
        }

        val migration3to4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions DROP COLUMN topicTag")
            }
        }

        val migration4to5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS card_styles (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, css TEXT NOT NULL)")
                db.execSQL("ALTER TABLE questions ADD COLUMN styleId INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE questions ADD COLUMN sourceId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_sourceId ON questions (sourceId)")
            }
        }

        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "studylock.db"
        ).addMigrations(migration1to2, migration2to3, migration3to4, migration4to5)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // Ensure default daily and hourly limits exist for all 7 days
                for (day in 1..7) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO daily_limits (dayOfWeek, maxMinutes) VALUES (?, ?)",
                        arrayOf(day, BlockConfigRepository.DEFAULT_DAILY_LIMIT)
                    )
                    db.execSQL(
                        "INSERT OR IGNORE INTO hourly_limits (dayOfWeek, maxMinutesPerHour) VALUES (?, ?)",
                        arrayOf(day, BlockConfigRepository.DEFAULT_HOURLY_LIMIT)
                    )
                }

                // Seed default quotes if none exist
                val quoteCursor = db.query("SELECT COUNT(*) FROM quotes")
                quoteCursor.moveToFirst()
                val quoteCount = quoteCursor.getInt(0)
                quoteCursor.close()
                if (quoteCount == 0) {
                    val defaultQuotes = SeedData.quotes
                    for (quote in defaultQuotes) {
                        val values = ContentValues().apply { put("text", quote) }
                        db.insert("quotes", SQLiteDatabase.CONFLICT_IGNORE, values)
                    }
                }

                // Seed sample questions if none exist
                val cursor = db.query("SELECT COUNT(*) FROM questions")
                cursor.moveToFirst()
                val count = cursor.getInt(0)
                cursor.close()
                if (count == 0) {
                    // Save seed images to anki_media for image-based questions
                    val mediaDir = AnkiImporter.getMediaDir(context)
                    val seedImages = mapOf(
                        SeedData.APP_LOGO_IMAGE to R.drawable.ic_launcher_foreground,
                        SeedData.LOCK_ICON_IMAGE to R.drawable.ic_lock
                    )
                    for ((filename, resId) in seedImages) {
                        val file = File(mediaDir, filename)
                        if (!file.exists()) {
                            val drawable = ResourcesCompat.getDrawable(context.resources, resId, context.theme)
                            if (drawable != null) {
                                val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 256
                                val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 256
                                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                val canvas = Canvas(bitmap)
                                drawable.setBounds(0, 0, w, h)
                                drawable.draw(canvas)
                                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                bitmap.recycle()
                            }
                        }
                    }
                    // Seed questions with hierarchical albums (album::sub-album), shared with the web app
                    val questions = SeedData.sampleQuestions("file://${mediaDir.absolutePath}/")

                    // Create albums for each unique path (including parents)
                    val albumIds = mutableMapOf<String, Long>()
                    for (name in AlbumPaths.withParents(questions.map { it.album }.toTypedArray())) {
                        val albumValues = ContentValues().apply {
                            put("name", name)
                            put("createdAt", System.currentTimeMillis())
                        }
                        albumIds[name] = db.insert("albums", SQLiteDatabase.CONFLICT_IGNORE, albumValues)
                    }
                    val now = System.currentTimeMillis()
                    for (sample in questions) {
                        val values = ContentValues().apply {
                            put("questionText", sample.question)
                            put("answerText", sample.answer)
                            put("albumId", albumIds[sample.album])
                            put("albumBucket", "NEVER_ASKED")
                            put("correctCount", 0)
                            put("isFlagged", 0)
                            put("createdAt", now)
                        }
                        db.insert("questions", SQLiteDatabase.CONFLICT_IGNORE, values)
                    }
                }
            }
        }).build()
    }

    @Provides
    fun provideQuestionDao(database: AppDatabase): QuestionDao = database.questionDao()

    @Provides
    fun provideBlockConfigDao(database: AppDatabase): BlockConfigDao = database.blockConfigDao()

    @Provides
    fun provideQuoteDao(database: AppDatabase): QuoteDao = database.quoteDao()

    @Provides
    fun provideAlbumDao(database: AppDatabase): AlbumDao = database.albumDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.dataStore
}
