package ai.mannhart.angelasstudylock.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class BlockScheduleEntryTest {

    @Test
    fun `schedule entry stores time range correctly`() {
        val entry = BlockScheduleEntry(
            dayOfWeek = 1,
            startHour = 22,
            startMinute = 0,
            endHour = 7,
            endMinute = 0
        )
        assertEquals(22, entry.startHour)
        assertEquals(0, entry.startMinute)
        assertEquals(7, entry.endHour)
        assertEquals(0, entry.endMinute)
    }

    @Test
    fun `default entry is enabled`() {
        val entry = BlockScheduleEntry(
            dayOfWeek = 1,
            startHour = 8,
            startMinute = 0,
            endHour = 17,
            endMinute = 0
        )
        assertTrue(entry.enabled)
    }

    @Test
    fun `normal time range check works`() {
        val entry = BlockScheduleEntry(
            dayOfWeek = 1,
            startHour = 8,
            startMinute = 0,
            endHour = 17,
            endMinute = 0
        )
        val start = LocalTime.of(entry.startHour, entry.startMinute)
        val end = LocalTime.of(entry.endHour, entry.endMinute)
        val testTime = LocalTime.of(12, 0)

        // 12:00 is between 08:00 and 17:00
        assertTrue(testTime in start..end)
    }

    @Test
    fun `overnight time range detection works`() {
        val entry = BlockScheduleEntry(
            dayOfWeek = 1,
            startHour = 22,
            startMinute = 0,
            endHour = 7,
            endMinute = 0
        )
        val start = LocalTime.of(entry.startHour, entry.startMinute)
        val end = LocalTime.of(entry.endHour, entry.endMinute)

        // For overnight ranges: start > end
        assertTrue(start.isAfter(end))

        // 23:00 should be in range (after start)
        val lateNight = LocalTime.of(23, 0)
        assertTrue(lateNight >= start || lateNight <= end)

        // 03:00 should be in range (before end)
        val earlyMorning = LocalTime.of(3, 0)
        assertTrue(earlyMorning >= start || earlyMorning <= end)

        // 12:00 should NOT be in range
        val midday = LocalTime.of(12, 0)
        assertTrue(!(midday >= start || midday <= end))
    }

    @Test
    fun `day of week values are valid ISO days`() {
        // ISO: 1=Monday, 7=Sunday
        for (day in 1..7) {
            val entry = BlockScheduleEntry(
                dayOfWeek = day,
                startHour = 0,
                startMinute = 0,
                endHour = 23,
                endMinute = 59
            )
            assertTrue(entry.dayOfWeek in 1..7)
        }
    }
}
