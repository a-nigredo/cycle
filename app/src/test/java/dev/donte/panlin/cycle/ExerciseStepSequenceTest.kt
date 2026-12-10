package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseStepSequenceTest {
    private fun sequence(stepCount: Int, repeat: Int, alternate: Boolean): List<Int> {
        var index = 0
        var direction = 1
        var completedRuns = 0
        val indices = mutableListOf(index)
        while (true) {
            val next = nextExerciseStep(index, direction, stepCount, completedRuns, repeat, alternate) ?: break
            if (next.completedRun) completedRuns++
            index = next.index
            direction = next.direction
            indices.add(index)
        }
        return indices
    }

    @Test
    fun oneRunAlwaysVisitsEachStepOnce() {
        assertEquals(listOf(0, 1, 2), sequence(3, 1, false))
        assertEquals(listOf(0, 1, 2), sequence(3, 1, true))
    }

    @Test
    fun repeatsCompleteForwardRuns() {
        assertEquals(listOf(0, 1, 2, 0, 1, 2, 0, 1, 2), sequence(3, 3, false))
    }

    @Test
    fun alternateRunsSkipTheEndpointAtEachReversal() {
        assertEquals(listOf(0, 1, 2, 1, 0, 1, 2), sequence(3, 3, true))
        assertEquals(listOf(0, 1, 0), sequence(2, 2, true))
    }

    @Test
    fun singleStepRunsStopAtLimit() {
        assertEquals(listOf(0, 0, 0), sequence(1, 3, true))
        assertNull(nextExerciseStep(0, 1, 1, 0, 1, false))
    }

    @Test
    fun exerciseProgressIncludesAllStepsAndRuns() {
        val exercise = Exercise("Test", 90, listOf(
            ExerciseStep(defaultPhrase(), 2),
            ExerciseStep(defaultPhrase(), 3),
            ExerciseStep(defaultPhrase(), 1)
        ), repeat = 2)

        assertEquals(ExerciseCycleProgress(0, 12), exerciseCycleProgress(exercise, 0, 0, 0, false))
        assertEquals(ExerciseCycleProgress(1, 12), exerciseCycleProgress(exercise, 0, 0, 0, true))
        assertEquals(ExerciseCycleProgress(4, 12), exerciseCycleProgress(exercise, 1, 1, 0, true))
        assertEquals(ExerciseCycleProgress(7, 12), exerciseCycleProgress(exercise, 0, 0, 1, true))
        assertEquals(ExerciseCycleProgress(12, 12), exerciseCycleProgress(exercise, 2, 1, 1, true))
    }

    @Test
    fun exerciseProgressFollowsAlternatingRunsAndSupportsLargeCycleCounts() {
        val exercise = Exercise("Test", 90, listOf(
            ExerciseStep(defaultPhrase(), 2),
            ExerciseStep(defaultPhrase(), 3),
            ExerciseStep(defaultPhrase(), 1)
        ), alternateDirection = true, repeat = 2)

        assertEquals(ExerciseCycleProgress(0, 11), exerciseCycleProgress(exercise, 0, 0, 0, false))
        assertEquals(ExerciseCycleProgress(7, 11), exerciseCycleProgress(exercise, 1, 0, 1, true))
        assertEquals(ExerciseCycleProgress(8, 11), exerciseCycleProgress(exercise, 1, 1, 1, true))
        assertEquals(ExerciseCycleProgress(11, 11), exerciseCycleProgress(exercise, 0, 1, 1, true))

        val large = Exercise("Large", 90, listOf(ExerciseStep(defaultPhrase(), Int.MAX_VALUE)), repeat = 2)
        assertEquals(
            ExerciseCycleProgress(4294967294L, 4294967294L),
            exerciseCycleProgress(large, 0, Int.MAX_VALUE, 1, true)
        )
    }

    @Test
    fun alternatingProgressMatchesEveryCycleAcrossRuns() {
        for (stepCount in 1..4) {
            for (runs in 1..5) {
                val steps = (1..stepCount).map { ExerciseStep(defaultPhrase(), it) }
                val exercise = Exercise("Test", 90, steps, alternateDirection = true, repeat = runs)
                val indices = sequence(stepCount, runs, true)
                val total = indices.sumOf { steps[it].cycles }
                var index = 0
                var direction = 1
                var completedRuns = 0
                var position = 0
                while (true) {
                    repeat(steps[index].cycles) { cycle ->
                        position++
                        assertEquals(ExerciseCycleProgress(position.toLong(), total.toLong()), exerciseCycleProgress(exercise, index, cycle, completedRuns, true))
                    }
                    val next = nextExerciseStep(index, direction, stepCount, completedRuns, runs, true) ?: break
                    if (next.completedRun) completedRuns++
                    index = next.index
                    direction = next.direction
                }
                assertEquals(total, position)
            }
        }
    }

    @Test
            fun pauseStepsAreVisitedButDoNotAddCycles() {
                val pause = newPauseStep().copy(pauseBeats = 3)
                val exercise = Exercise("Test", 90, listOf(pause, ExerciseStep(defaultPhrase(), 2), pause), repeat = 2)
                assertEquals(listOf(0, 1, 2, 0, 1, 2), sequence(3, 2, false))
                assertEquals(ExerciseCycleProgress(0, 4), exerciseCycleProgress(exercise, 0, 0, 0, true))
                assertEquals(ExerciseCycleProgress(1, 4), exerciseCycleProgress(exercise, 1, 0, 0, true))
                assertEquals(ExerciseCycleProgress(2, 4), exerciseCycleProgress(exercise, 2, 0, 0, true))
                assertEquals(ExerciseCycleProgress(2, 4), exerciseCycleProgress(exercise, 0, 0, 1, true))
                assertEquals(ExerciseCycleProgress(4, 4), exerciseCycleProgress(exercise, 2, 0, 1, true))
            }

            @Test
            fun alternatingRunsSkipPauseEndpointsAndTrackCycleProgress() {
                val exercise = Exercise("Test", 90, listOf(
                    newPauseStep(), ExerciseStep(defaultPhrase(), 2), newPauseStep()
                ), alternateDirection = true, repeat = 3)
                assertEquals(listOf(0, 1, 2, 1, 0, 1, 2), sequence(3, 3, true))
                assertEquals(ExerciseCycleProgress(0, 6), exerciseCycleProgress(exercise, 0, 0, 0, true))
                assertEquals(ExerciseCycleProgress(2, 6), exerciseCycleProgress(exercise, 2, 0, 0, true))
                assertEquals(ExerciseCycleProgress(3, 6), exerciseCycleProgress(exercise, 1, 0, 1, true))
                assertEquals(ExerciseCycleProgress(4, 6), exerciseCycleProgress(exercise, 0, 0, 1, true))
                assertEquals(ExerciseCycleProgress(6, 6), exerciseCycleProgress(exercise, 2, 0, 2, true))
            }

            @Test
            fun pauseOnlyExerciseHasZeroCycles() {
                val exercise = Exercise("Pause", 90, listOf(newPauseStep()), repeat = 2)
                assertEquals(ExerciseCycleProgress(0, 0), exerciseCycleProgress(exercise, 0, 0, 1, true))
    }
}
