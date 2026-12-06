package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeGoalsTest {
    private val zone = TimeZone.getTimeZone("America/New_York")
    private val today = Calendar.getInstance(zone).apply {
        clear()
        set(2026, Calendar.MARCH, 9, 12, 0)
    }.timeInMillis

    @Test
    fun defaultGoalIsFifteenMinutes() {
        assertEquals(15, PersistentData().dailyGoalMinutes)
        assertEquals(10, PersistentData(dailyGoalMinutes = 10).dailyGoalMinutes)
    }

    @Test
    fun streakCombinesExercisesAndAllowsTodayToBeIncompleteAcrossDst() {
        val records = listOf(
            DailyPractice("2026-03-09", null, 20),
            DailyPractice("2026-03-08", null, 30),
            DailyPractice("2026-03-08", "Exercise", 30),
            DailyPractice("2026-03-07", null, 60)
        )
        assertEquals(2, currentPracticeStreak(records, 1, today, zone))
        assertEquals(0, currentPracticeStreak(records, 2, today, zone))
        assertEquals(3, currentPracticeStreak(records + DailyPractice("2026-03-09", "Exercise", 40), 1, today, zone))
    }

    @Test
    fun missingYesterdayBreaksStreak() {
        val records = listOf(DailyPractice("2026-03-07", null, 60))
        assertEquals(0, currentPracticeStreak(records, 1, today, zone))
    }

    @Test
    fun rampIncreasesWithoutExceedingTarget() {
        assertEquals(95, nextRampBpm(90, 5, 103))
        assertEquals(103, nextRampBpm(100, 5, 103))
        assertEquals(103, nextRampBpm(103, 5, 103))
    }
}
