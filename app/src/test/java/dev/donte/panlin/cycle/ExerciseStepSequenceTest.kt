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
    fun alternateRunsVisitEveryStepInBothDirections() {
        assertEquals(listOf(0, 1, 2, 2, 1, 0, 0, 1, 2), sequence(3, 3, true))
        assertEquals(listOf(0, 1, 1, 0), sequence(2, 2, true))
    }

    @Test
    fun singleStepRunsStopAtLimit() {
        assertEquals(listOf(0, 0, 0), sequence(1, 3, true))
        assertNull(nextExerciseStep(0, 1, 1, 0, 1, false))
    }
}
