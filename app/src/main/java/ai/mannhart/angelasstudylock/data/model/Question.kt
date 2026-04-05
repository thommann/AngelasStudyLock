package ai.mannhart.angelasstudylock.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "questions")
data class Question(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionText: String,
    val answerText: String,
    val topicTag: String = "",
    val albumBucket: AlbumBucket = AlbumBucket.NEVER_ASKED,
    val correctCount: Int = 0,
    val isFlagged: Boolean = false,
    val flagReason: String? = null,
    val previousAlbum: AlbumBucket? = null,
    val lastAnsweredAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
