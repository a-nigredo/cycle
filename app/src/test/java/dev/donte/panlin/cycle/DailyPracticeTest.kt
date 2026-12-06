package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyPracticeTest {
    private val zone = TimeZone.getTimeZone("UTC")

    @Test
    fun splitsSecondsAtMidnight() {
        val end = Calendar.getInstance(zone).apply {
            clear()
            set(2026, Calendar.DECEMBER, 7, 0, 0, 2)
        }.timeInMillis
        assertEquals(mapOf("2026-12-07" to 2L, "2026-12-06" to 3L), splitPracticeSeconds(end, 5, zone))
    }

    @Test
    fun midnightBelongsToThePreviousDayForTimeBeforeIt() {
        val end = Calendar.getInstance(zone).apply {
            clear()
            set(2026, Calendar.DECEMBER, 7, 0, 0, 0)
        }.timeInMillis
        assertEquals(mapOf("2026-12-06" to 1L), splitPracticeSeconds(end, 1, zone))
        assertEquals("2026-12-07", practiceDay(end, zone))
    }

    @Test
    fun keepsFreePracticeAndExercisesSeparate() {
        var records = addDailyPractice(emptyList(), "2026-12-06", null, seconds = 3)
        records = addDailyPractice(records, "2026-12-06", "Exercise", cycles = 1)
        records = addDailyPractice(records, "2026-12-06", "Exercise", seconds = 4, cycles = 1)
        assertEquals(listOf(DailyPractice("2026-12-06", null, 3, 0), DailyPractice("2026-12-06", "Exercise", 4, 2)), records)
    }

    @Test
    fun durationShowsSecondsAfterAnHour() {
        assertEquals("1h 01m 01s", formatDuration(3661))
    }
}
