package ai.mannhart.angelasstudylock.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
