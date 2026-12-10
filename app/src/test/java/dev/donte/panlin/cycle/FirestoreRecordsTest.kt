package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class FirestoreRecordsTest {
    @Test
    fun pauseStepsAreIncludedInExerciseSettings() {
        val pause = newPauseStep().copy(pauseBeats = 5)
        val exercise = Exercise("Pause", 90, listOf(pause, ExerciseStep(defaultPhrase(), 2)))
        val data = PersistentData(presets = mutableListOf(exercise))
        val restored = combineCloudRecords(cloudRecords(data))
        assertEquals(exercise, restored.presets.single())
        assertTrue(restored.presets.single().steps.first().isPause)
        assertEquals(5, restored.presets.single().steps.first().pauseBeats)
    }

    @Test
    fun separatesAndRestoresAllPersistedData() {
        val data = PersistentData(
            presets = mutableListOf(Exercise("Scale", 90, emptyList())),
            lifetimeCycles = 10, lifetimeSeconds = 120, lifetimeSyllables = 80,
            byExercise = mutableMapOf("Scale" to ExerciseStats(10, 120, 80, 90)),
            sessions = listOf(PracticeSession("session", 123, "Scale", 90, 120, 10, 80)),
            dailyPractice = listOf(DailyPractice("2026-11-01", "Scale", 120, 10)),
            hourlyPractice = listOf(
                HourlyPractice("2026-11-01T01-04:00", "Scale", 60, 5),
                HourlyPractice("2026-11-01T01-05:00", "Scale", 60, 5)
            ),
            dailyGoalMinutes = 20
        )
        val records = cloudRecords(data)
        assertEquals(data, combineCloudRecords(records))
        assertEquals(2, records.count { it.type == "hour" })
        assertNotEquals(records.filter { it.type == "hour" }[0].id, records.filter { it.type == "hour" }[1].id)
        assertEquals("2026-11-01", records.first { it.type == "hour" }.fields["day"])
        assertTrue(records.filter { it.type != "settings" }.all { it.data.presets.isEmpty() })
    }

    @Test
    fun idsDistinguishNullFromEmptyNames() {
        val records = cloudRecords(PersistentData(dailyPractice = listOf(
            DailyPractice("2026-01-01", null, 1, 0),
            DailyPractice("2026-01-01", "", 1, 0)
        ))).filter { it.type == "day" }
        assertNotEquals(records[0].id, records[1].id)
    }

    @Test
    fun partitionedMergePreservesDeltasAndPresetConflicts() {
        val base = PersistentData(presets = mutableListOf(Exercise("Scale", 90, emptyList())),
            lifetimeCycles = 10, dailyPractice = listOf(DailyPractice("2026-01-01", null, 100, 10)))
        val local = base.copy(presets = mutableListOf(Exercise("Scale", 100, emptyList())),
            lifetimeCycles = 12, dailyPractice = listOf(DailyPractice("2026-01-01", null, 120, 12)))
        val remote = base.copy(presets = mutableListOf(Exercise("Scale", 110, emptyList())),
            lifetimeCycles = 13, dailyPractice = listOf(DailyPractice("2026-01-01", null, 130, 13)))
        val baseRecords = cloudRecords(base).associateBy { it.id }
        val remoteRecords = cloudRecords(remote).associateBy { it.id }
        val merged = cloudRecords(local).map { record ->
            val part = mergePractice(baseRecords.getValue(record.id).data, record.data, remoteRecords.getValue(record.id).data)
            cloudRecords(part).single { it.id == record.id && it.type == record.type }
        }
        assertEquals(mergePractice(base, local, remote), combineCloudRecords(merged))
    }

    @Test
    fun oldDailyDataDoesNotCreateHourlyRecords() {
        val records = cloudRecords(PersistentData(dailyPractice = listOf(DailyPractice("2020-01-01", null, 60, 1))))
        assertTrue(records.none { it.type == "hour" })
    }

    @Test
    fun sessionFieldsContainDatesDurationAndPracticeType() {
        val session = PracticeSession("free", 1_000, null, 90, seconds = 12, cycles = 2, endedAt = 13_500)
        val record = cloudRecords(PersistentData(sessions = listOf(session))).single { it.type == "session" }
        assertEquals(Date(1_000), record.fields["startDate"])
        assertEquals(Date(13_500), record.fields["endDate"])
        assertEquals(12L, record.fields["durationSeconds"])
        assertEquals(2L, record.fields["cycles"])
        assertEquals("free", record.fields["practiceType"])
        assertNull(record.fields["exerciseName"])
        val exercise = cloudRecords(PersistentData(sessions = listOf(session.copy(exerciseName = "Scale")))).single { it.type == "session" }
        assertEquals("exercise", exercise.fields["practiceType"])
        assertEquals("Scale", exercise.fields["exerciseName"])
    }

    @Test
    fun unknownHistoricalEndDateRemainsUnknown() {
        val session = PracticeSession("old", 1_000, null, 90, seconds = 12)
        val record = cloudRecords(PersistentData(sessions = listOf(session))).single { it.type == "session" }
        assertNull(record.fields["endDate"])
    }
}
