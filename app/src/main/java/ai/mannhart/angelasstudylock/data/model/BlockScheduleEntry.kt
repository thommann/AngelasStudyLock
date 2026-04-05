package ai.mannhart.angelasstudylock.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "block_schedule_entries")
data class BlockScheduleEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOfWeek: Int, // 1=Monday .. 7=Sunday
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val enabled: Boolean = true
)
