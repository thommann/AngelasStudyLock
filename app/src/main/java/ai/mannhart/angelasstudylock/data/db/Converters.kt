package ai.mannhart.angelasstudylock.data.db

import androidx.room.TypeConverter
import ai.mannhart.angelasstudylock.data.model.AlbumBucket

class Converters {

    @TypeConverter
    fun fromAlbumBucket(value: AlbumBucket): String = value.name

    @TypeConverter
    fun toAlbumBucket(value: String): AlbumBucket = AlbumBucket.valueOf(value)

    @TypeConverter
    fun fromNullableAlbumBucket(value: AlbumBucket?): String? = value?.name

    @TypeConverter
    fun toNullableAlbumBucket(value: String?): AlbumBucket? = value?.let { AlbumBucket.valueOf(it) }
}
