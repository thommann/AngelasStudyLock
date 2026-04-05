package ai.mannhart.angelasstudylock.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import ai.mannhart.angelasstudylock.data.datastore.dataStore
import ai.mannhart.angelasstudylock.data.db.AppDatabase
import ai.mannhart.angelasstudylock.data.db.BlockConfigDao
import ai.mannhart.angelasstudylock.data.db.QuestionDao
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
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "studylock.db"
        ).addCallback(object : RoomDatabase.Callback() {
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

                // Seed sample questions if none exist
                val cursor = db.query("SELECT COUNT(*) FROM questions")
                cursor.moveToFirst()
                val count = cursor.getInt(0)
                cursor.close()
                if (count == 0) {
                    val questions = listOf(
                        Triple("What is the capital of France?", "Paris", "Geography"),
                        Triple("What is 7 × 8?", "56", "Math"),
                        Triple("Who wrote 'Romeo and Juliet'?", "William Shakespeare", "Literature"),
                        Triple("What is the chemical symbol for water?", "H₂O", "Chemistry"),
                        Triple("In which year did World War II end?", "1945", "History"),
                        Triple("What is the largest planet in our solar system?", "Jupiter", "Science"),
                        Triple("What is the square root of 144?", "12", "Math"),
                        Triple("What is the powerhouse of the cell?", "Mitochondria", "Biology"),
                        Triple("Who painted the Mona Lisa?", "Leonardo da Vinci", "Art"),
                        Triple("What is the speed of light in km/s (approx)?", "300,000 km/s", "Physics"),
                    )
                    val now = System.currentTimeMillis()
                    for ((q: String, a: String, t: String) in questions) {
                        val values = ContentValues().apply {
                            put("questionText", q)
                            put("answerText", a)
                            put("topicTag", t)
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
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.dataStore
}
