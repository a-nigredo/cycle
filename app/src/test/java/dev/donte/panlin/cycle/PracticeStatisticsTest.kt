package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PracticeStatisticsTest {
    private val zone = TimeZone.getTimeZone("America/New_York")

    private fun instant(year: Int, month: Int, day: Int, hour: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, 0)
        }.timeInMillis

    @Test
    fun weekCombinesDailyRecordsAcrossYearAndCountsSessionsByStart() {
        val data = PersistentData(
            dailyGoalMinutes = 1,
            dailyPractice = listOf(
                DailyPractice("2025-12-29", null, 30, 2),
                DailyPractice("2025-12-29", "Scale", 30, 1),
                DailyPractice("2026-01-01", "Scale", 70, 3),
                DailyPractice("2026-01-04", null, 0, 1),
                DailyPractice("2026-01-05", null, 90, 4)
            ),
            sessions = listOf(
                PracticeSession("1", instant(2025, 12, 31, 23), null, 90, 120),
                PracticeSession("2", instant(2026, 1, 5, 0), "Scale", 90, 30)
            ),
            activeSession = PracticeSession("active", instant(2026, 1, 1, 12), null, 90, 20)
        )
        val period = practicePeriod(data, "2026-01-01", week = true, sessionTimeZone = zone)
        assertEquals("2025-12-29", period.start)
        assertEquals("2026-01-04", period.end)
        assertEquals(130L, period.seconds)
        assertEquals(7L, period.cycles)
        assertEquals(18L, period.averageDailySeconds)
        assertEquals(3, period.daysPracticed)
        assertEquals(2, period.goalsMet)
        assertEquals(30L, period.breakdown[null])
        assertEquals(100L, period.breakdown["Scale"])
        assertEquals(1, period.sessionCount)
        assertEquals(120L, period.averageSessionSeconds)
    }

    @Test
    fun monthHandlesLeapYearAndEmptySessions() {
        val period = practicePeriod(PersistentData(), "2024-02-29", week = false, sessionTimeZone = zone)
        assertEquals("2024-02-01", period.start)
        assertEquals("2024-02-29", period.end)
        assertEquals(29, period.days)
        assertEquals(0, period.daysPracticed)
        assertNull(period.averageSessionSeconds)
    }

    @Test
    fun longestStreakUsesCombinedDailyTotalsAndCurrentGoalAcrossLeapDay() {
        val records = listOf(
            DailyPractice("2024-02-28", null, 60),
            DailyPractice("2024-02-29", null, 30),
            DailyPractice("2024-02-29", "Scale", 30),
            DailyPractice("2024-03-01", null, 60),
            DailyPractice("2024-03-03", null, 60)
        )
        assertEquals(3, longestPracticeStreak(records, 1))
        assertEquals(0, longestPracticeStreak(records, 2))
        assertEquals(0, longestPracticeStreak(emptyList(), 1))
    }

    @Test
    fun customRangeIncludesBothEndpointsAndSeparatesExercises() {
        val data = PersistentData(
            dailyGoalMinutes = 1,
            dailyPractice = listOf(
                DailyPractice("2024-02-28", "Scale", 30, 2),
                DailyPractice("2024-02-29", "Scale", 60, 3),
                DailyPractice("2024-03-01", null, 20, 1),
                DailyPractice("2024-03-02", "Scale", 100, 8)
            ),
            sessions = listOf(
                PracticeSession("1", instant(2024, 2, 28, 23), "Scale", 90, 90),
                PracticeSession("2", instant(2024, 3, 1, 23), null, 90, 20),
                PracticeSession("3", instant(2024, 3, 2, 0), "Scale", 90, 100)
            ),
            activeSession = PracticeSession("active", instant(2024, 3, 1, 12), "Scale", 90, 99)
        )
        val range = practiceRange(data, "2024-02-28", "2024-03-01", zone)
        assertEquals(3, range.days)
        assertEquals(110L, range.seconds)
        assertEquals(6L, range.cycles)
        assertEquals(36L, range.averageDailySeconds)
        val exercises = exerciseStatisticsForRange(data, "2024-02-28", "2024-03-01", zone)
        assertEquals(listOf(null, "Scale"), exercises.map { it.exerciseName })
        assertEquals(ExercisePeriodStatistics(null, 20, 1, 1, 1, 20), exercises[0])
        assertEquals(ExercisePeriodStatistics("Scale", 90, 5, 2, 1, 90), exercises[1])
        assertEquals(90L, exercises[1].averageSessionSeconds)
        assertEquals(1, practiceRange(data, "2024-02-29", "2024-02-29", zone).days)
    }

    @Test
    fun customRangeIncludesSessionsWithoutDailyRecords() {
        val data = PersistentData(sessions = listOf(PracticeSession("1", instant(2026, 3, 8, 1), "Scale", 90, 25)))
        val result = exerciseStatisticsForRange(data, "2026-03-08", "2026-03-08", zone).single()
        assertEquals(0L, result.seconds)
        assertEquals(1, result.sessionCount)
        assertEquals(25L, result.averageSessionSeconds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun customRangeRejectsReversedDates() {
        practiceRange(PersistentData(), "2026-03-09", "2026-03-08", zone)
    }

    @Test
    fun historyCalendarHandlesLeapDayAndMondayAlignment() {
        assertEquals(3, mondayOffset("2024-02-01"))
        assertEquals(listOf("2024-02-28", "2024-02-29", "2024-03-01"), calendarDays("2024-02-28", 3))
        assertEquals(0, mondayOffset("2026-01-05"))
    }
}
