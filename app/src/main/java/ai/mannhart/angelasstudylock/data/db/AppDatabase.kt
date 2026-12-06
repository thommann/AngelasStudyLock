package ai.mannhart.angelasstudylock.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import ai.mannhart.angelasstudylock.data.model.Album
import ai.mannhart.angelasstudylock.data.model.BlockScheduleEntry
import ai.mannhart.angelasstudylock.data.model.BlockedApp
import ai.mannhart.angelasstudylock.data.model.CardStyle
import ai.mannhart.angelasstudylock.data.model.DailyLimit
import ai.mannhart.angelasstudylock.data.model.HourlyLimit
import ai.mannhart.angelasstudylock.data.model.Question
import ai.mannhart.angelasstudylock.data.model.Quote

@Database(
    entities = [
        Question::class,
        BlockedApp::class,
        DailyLimit::class,
        HourlyLimit::class,
        BlockScheduleEntry::class,
        Quote::class,
        Album::class,
        CardStyle::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun blockConfigDao(): BlockConfigDao
    abstract fun quoteDao(): QuoteDao
    abstract fun albumDao(): AlbumDao
}
