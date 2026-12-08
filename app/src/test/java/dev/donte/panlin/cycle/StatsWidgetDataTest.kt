package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsWidgetDataTest {
    private val zone = TimeZone.getTimeZone("America/New_York")

    private fun time(year: Int, month: Int, day: Int, hour: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month, day, hour, 0)
        }.timeInMillis

    @Test
    fun aggregatesTodayAcrossExercisesAndFreePractice() {
        val records = listOf(
            DailyPractice("2026-12-07", null, 30, 2),
            DailyPractice("2026-12-07", "Exercise", 60, 3),
            DailyPractice("2026-12-06", null, 200, 8)
        )
        val data = statsWidgetData(records, 3, time(2026, Calendar.DECEMBER, 7, 12), 500, 20, zone)
        assertEquals(90L, data.seconds)
        assertEquals(5L, data.cycles)
        assertEquals(50, data.progress)
        assertEquals(500L, data.lifetimeSeconds)
        assertEquals(20L, data.lifetimeCycles)
    }

    @Test
    fun resetsAtLocalMidnightAndCapsGoalProgress() {
        val records = listOf(DailyPractice("2026-12-07", null, 180, 1))
        assertEquals(100, statsWidgetData(records, 1, time(2026, Calendar.DECEMBER, 7, 23), 180, 1, zone).progress)
        assertEquals(StatsWidgetData(0, 0, 1, 180, 1), statsWidgetData(records, 1, time(2026, Calendar.DECEMBER, 8, 0), 180, 1, zone))
    }

    @Test
    fun nextDayUsesLocalCalendarAcrossDaylightSaving() {
        val now = time(2026, Calendar.MARCH, 8, 0)
        val next = nextWidgetDay(now, zone)
        assertEquals(time(2026, Calendar.MARCH, 9, 0), next)
        assertEquals(23 * 60 * 60 * 1000L, next - now)
    }

    @Test
    fun combinesCloudTotalsWithOnlyUnsyncedLocalPractice() {
        val local = StatsWidgetData(90, 5, 15, 1500, 40)
        val baseline = StatsWidgetData(60, 3, 10, 1400, 35)
        val cloud = StatsWidgetData(120, 7, 20, 2000, 50)
        assertEquals(StatsWidgetData(150, 9, 15, 2100, 55), mergeWidgetStats(local, baseline, cloud))
    }

    @Test
    fun usesCloudGoalAndNeverSubtractsPractice() {
        val local = StatsWidgetData(0, 0, 10, 0, 0)
        val baseline = StatsWidgetData(60, 3, 10, 1400, 35)
        val cloud = StatsWidgetData(120, 7, 20, 2000, 50)
        assertEquals(cloud, mergeWidgetStats(local, baseline, cloud))
    }
}
