package ai.mannhart.angelasstudylock.data.db

import androidx.room.TypeConverter
import ai.mannhart.angelasstudylock.data.model.StudyStatus

class Converters {

    @TypeConverter
    fun fromStudyStatus(value: StudyStatus): String = value.name

    @TypeConverter
    fun toStudyStatus(value: String): StudyStatus = when (value) {
        // Handle legacy enum names from older DB versions
        "CORRECT_1" -> StudyStatus.CORRECT_ONCE
        "CORRECT_2", "CORRECT_3_PLUS" -> StudyStatus.MASTERED
        else -> StudyStatus.valueOf(value)
    }

    @TypeConverter
    fun fromNullableStudyStatus(value: StudyStatus?): String? = value?.name

    @TypeConverter
    fun toNullableStudyStatus(value: String?): StudyStatus? = value?.let { toStudyStatus(it) }
}
