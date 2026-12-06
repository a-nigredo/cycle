package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExerciseStepSequenceTest {
    @Test
    fun alternateLoopReversesWithoutRepeatingEndpoints() {
        var index = 0
        var direction = 1
        val indices = mutableListOf(index)
        val loops = mutableListOf<Boolean>()
        repeat(8) {
            val next = requireNotNull(nextExerciseStep(index, direction, 3, true, true))
            index = next.index
            direction = next.direction
            indices.add(index)
            loops.add(next.completedLoop)
        }
        assertEquals(listOf(0, 1, 2, 1, 0, 1, 2, 1, 0), indices)
        assertEquals(listOf(false, false, false, true, false, false, false, true), loops)
    }

    @Test
    fun twoStepsAndSingleStepLoopCorrectly() {
        assertEquals(StepTransition(1, 1, false), nextExerciseStep(0, 1, 2, true, true))
        assertEquals(StepTransition(0, -1, true), nextExerciseStep(1, 1, 2, true, true))
        assertEquals(StepTransition(0, 1, true), nextExerciseStep(0, 1, 1, true, true))
    }

    @Test
    fun forwardAndNonLoopingPlaybackKeepExistingBehavior() {
        assertEquals(StepTransition(0, 1, true), nextExerciseStep(2, 1, 3, true, false))
        assertEquals(StepTransition(2, 1, false), nextExerciseStep(1, 1, 3, false, true))
        assertNull(nextExerciseStep(2, 1, 3, false, true))
    }
}
