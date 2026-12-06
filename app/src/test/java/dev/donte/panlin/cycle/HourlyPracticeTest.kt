package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class HourlyPracticeTest {
    @Test
    fun splitsAtHourAndMidnight() {
        val zone = TimeZone.getTimeZone("UTC")
        val end = Calendar.getInstance(zone).apply { clear(); set(2026, Calendar.DECEMBER, 7, 0, 0, 2) }.timeInMillis
        assertEquals(mapOf("2026-12-07T00Z" to 2L, "2026-12-06T23Z" to 3L), splitPracticeHours(end, 5, zone))
    }

    @Test
    fun separatesRepeatedDaylightSavingHourByOffset() {
        val zone = TimeZone.getTimeZone("America/New_York")
        val end = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, Calendar.NOVEMBER, 1, 6, 0, 2) }.timeInMillis
        assertEquals(mapOf("2026-11-01T01-05:00" to 2L, "2026-11-01T01-04:00" to 3L), splitPracticeHours(end, 5, zone))
    }

    @Test
    fun mergesOnlyNewHourlyTotals() {
        val base = PersistentData(hourlyPractice = listOf(HourlyPractice("hour", "Exercise", 60, 2)))
        val local = base.copy(hourlyPractice = listOf(HourlyPractice("hour", "Exercise", 70, 3)))
        val remote = base.copy(hourlyPractice = listOf(HourlyPractice("hour", "Exercise", 80, 4)))
        val merged = mergePractice(base, local, remote)
        assertEquals(HourlyPractice("hour", "Exercise", 90, 5), merged.hourlyPractice.single())
        assertEquals(merged, mergePractice(local, local, merged))
    }
}
