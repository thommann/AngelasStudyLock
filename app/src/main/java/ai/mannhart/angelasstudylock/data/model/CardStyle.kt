package ai.mannhart.angelasstudylock.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** CSS of an imported Anki note type, shared by the questions imported from it. */
@Entity(tableName = "card_styles")
data class CardStyle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val css: String
)
