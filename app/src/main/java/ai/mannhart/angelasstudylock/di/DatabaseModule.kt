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

        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "studylock.db"
        ).addMigrations(migration1to2, migration2to3, migration3to4)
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
                    val defaultQuotes = listOf(
                        "The secret of getting ahead is getting started. — Mark Twain",
                        "It does not matter how slowly you go as long as you do not stop. — Confucius",
                        "Success is the sum of small efforts repeated day in and day out. — Robert Collier",
                        "The only way to do great work is to love what you do. — Steve Jobs",
                        "Education is the most powerful weapon which you can use to change the world. — Nelson Mandela",
                        "The future belongs to those who believe in the beauty of their dreams. — Eleanor Roosevelt",
                        "Don't watch the clock; do what it does. Keep going. — Sam Levenson",
                        "Study hard what interests you the most in the most undisciplined, irreverent and original manner possible. — Richard Feynman"
                    )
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
                        "app_logo.png" to R.drawable.ic_launcher_foreground,
                        "lock_icon.png" to R.drawable.ic_lock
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
                    val mediaPath = mediaDir.absolutePath

                    // Seed questions with hierarchical albums (album::sub-album)
                    val questions = listOf(
                        Triple("What is the capital of France?", "Paris", "Science::Geography"),
                        Triple("What is the largest planet in our solar system?", "Jupiter", "Science::Geography"),
                        Triple("What is 7 × 8?", "56", "Science::Math"),
                        Triple("What is the square root of 144?", "12", "Science::Math"),
                        Triple("What is the chemical symbol for water?", "H₂O", "Science::Chemistry"),
                        Triple("What is the powerhouse of the cell?", "Mitochondria", "Science::Biology"),
                        Triple("What is the speed of light in km/s (approx)?", "300,000 km/s", "Science::Physics"),
                        Triple("Who wrote 'Romeo and Juliet'?", "William Shakespeare", "Humanities::Literature"),
                        Triple("In which year did World War II end?", "1945", "Humanities::History"),
                        Triple("Who painted the Mona Lisa?", "Leonardo da Vinci", "Humanities::Art"),
                        Triple(
                            "What app does this logo belong to?<br><img src=\"file://$mediaPath/app_logo.png\">",
                            "Angela's Study Lock",
                            "App::Visual"
                        ),
                        Triple(
                            "What does this icon represent in the app?<br><img src=\"file://$mediaPath/lock_icon.png\">",
                            "The Lock tab — where you configure app blocking, limits, and schedules",
                            "App::Visual"
                        ),
                        Triple(
                            "What is the longest river in South America?",
                            "The Amazon River (approximately 6,400 km)",
                            "Science::Geography::South American Physical Features"
                        ),
                        Triple(
                            "What was the significance of the Treaty of Westphalia?",
                            "It established the principle of state sovereignty in international relations",
                            "Humanities::History::European Diplomatic History and International Relations"
                        ),
                    )

                    // Create albums for each unique path (including parents)
                    val albumIds = mutableMapOf<String, Long>()
                    val allAlbumNames = mutableSetOf<String>()
                    for (topic in questions.map { it.third }.distinct()) {
                        val parts = topic.split("::")
                        for (i in parts.indices) {
                            allAlbumNames.add(parts.take(i + 1).joinToString("::"))
                        }
                    }
                    for (name in allAlbumNames.sorted()) {
                        val albumValues = ContentValues().apply {
                            put("name", name)
                            put("createdAt", System.currentTimeMillis())
                        }
                        albumIds[name] = db.insert("albums", SQLiteDatabase.CONFLICT_IGNORE, albumValues)
                    }
                    val now = System.currentTimeMillis()
                    for ((q: String, a: String, t: String) in questions) {
                        val values = ContentValues().apply {
                            put("questionText", q)
                            put("answerText", a)
                            put("albumId", albumIds[t])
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
