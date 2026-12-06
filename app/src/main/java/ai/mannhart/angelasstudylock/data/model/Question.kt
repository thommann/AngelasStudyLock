package ai.mannhart.angelasstudylock.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "questions", indices = [Index("sourceId")])
data class Question(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionText: String,
    val answerText: String,
    val albumId: Long? = null,
    @ColumnInfo(name = "albumBucket") val studyStatus: StudyStatus = StudyStatus.NEVER_ASKED,
    val correctCount: Int = 0,
    val isFlagged: Boolean = false,
    val flagReason: String? = null,
    @ColumnInfo(name = "previousAlbum") val previousStatus: StudyStatus? = null,
    val lastAnsweredAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** The imported note type's CSS ([CardStyle]), or null. */
    val styleId: Long? = null,
    /** Id of the imported card (AnkiNotes.sourceId), so importing again updates instead of copying. */
    val sourceId: String? = null
)
