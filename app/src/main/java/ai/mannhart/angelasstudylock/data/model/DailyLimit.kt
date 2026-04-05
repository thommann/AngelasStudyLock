package ai.mannhart.angelasstudylock.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_limits")
data class DailyLimit(
    @PrimaryKey val dayOfWeek: Int, // 1=Monday .. 7=Sunday
    val maxMinutes: Int = 30
)
