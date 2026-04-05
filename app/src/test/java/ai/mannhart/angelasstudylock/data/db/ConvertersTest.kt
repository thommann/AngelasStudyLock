package ai.mannhart.angelasstudylock.data.db

import ai.mannhart.angelasstudylock.data.model.StudyStatus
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
    fun `fromStudyStatus converts each value correctly`() {
        for (status in StudyStatus.entries) {
            assertEquals(status.name, converters.fromStudyStatus(status))
        }
    }

    @Test
    fun `toStudyStatus converts each name correctly`() {
        for (status in StudyStatus.entries) {
            assertEquals(status, converters.toStudyStatus(status.name))
        }
    }

    @Test
    fun `roundtrip conversion preserves value`() {
        for (status in StudyStatus.entries) {
            val string = converters.fromStudyStatus(status)
            val result = converters.toStudyStatus(string)
            assertEquals(status, result)
        }
    }

    @Test
    fun `nullable converter handles null`() {
        assertNull(converters.fromNullableStudyStatus(null))
        assertNull(converters.toNullableStudyStatus(null))
    }

    @Test
    fun `nullable converter handles non-null values`() {
        for (status in StudyStatus.entries) {
            assertEquals(status.name, converters.fromNullableStudyStatus(status))
            assertEquals(status, converters.toNullableStudyStatus(status.name))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `toStudyStatus throws on invalid name`() {
        converters.toStudyStatus("INVALID_STATUS")
    }
}
