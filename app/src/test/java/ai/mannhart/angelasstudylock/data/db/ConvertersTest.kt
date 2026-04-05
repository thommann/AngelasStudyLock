package ai.mannhart.angelasstudylock.data.db

import ai.mannhart.angelasstudylock.data.model.AlbumBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ConvertersTest {

    private lateinit var converters: Converters

    @Before
    fun setup() {
        converters = Converters()
    }

    @Test
    fun `fromAlbumBucket converts each value correctly`() {
        for (bucket in AlbumBucket.entries) {
            assertEquals(bucket.name, converters.fromAlbumBucket(bucket))
        }
    }

    @Test
    fun `toAlbumBucket converts each name correctly`() {
        for (bucket in AlbumBucket.entries) {
            assertEquals(bucket, converters.toAlbumBucket(bucket.name))
        }
    }

    @Test
    fun `roundtrip conversion preserves value`() {
        for (bucket in AlbumBucket.entries) {
            val string = converters.fromAlbumBucket(bucket)
            val result = converters.toAlbumBucket(string)
            assertEquals(bucket, result)
        }
    }

    @Test
    fun `nullable converter handles null`() {
        assertNull(converters.fromNullableAlbumBucket(null))
        assertNull(converters.toNullableAlbumBucket(null))
    }

    @Test
    fun `nullable converter handles non-null values`() {
        for (bucket in AlbumBucket.entries) {
            assertEquals(bucket.name, converters.fromNullableAlbumBucket(bucket))
            assertEquals(bucket, converters.toNullableAlbumBucket(bucket.name))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `toAlbumBucket throws on invalid name`() {
        converters.toAlbumBucket("INVALID_BUCKET")
    }
}
