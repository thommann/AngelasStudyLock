package ai.mannhart.angelasstudylock.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hourly_limits")
data class HourlyLimit(
    @PrimaryKey val dayOfWeek: Int, // 1=Monday .. 7=Sunday
    val maxMinutesPerHour: Int = 15
)
