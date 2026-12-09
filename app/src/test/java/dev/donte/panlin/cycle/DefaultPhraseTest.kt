package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultPhraseTest {
    @Test
    fun defaultsToThaDhiThomNamAndReturnsIndependentLists() {
        val first = defaultPhrase()
        val second = defaultPhrase()
        assertEquals(listOf("Tha", "Dhi", "Thom", "Nam"), first)
        first[0] = "Nam"
        assertEquals(listOf("Tha", "Dhi", "Thom", "Nam"), second)
    }

    @Test
    fun newStepsUseIndependentDefaultPhrases() {
        val first = newExerciseStep()
        first.phrase[0] = "Nam"
        val second = newExerciseStep()
        assertEquals(listOf("Tha", "Dhi", "Thom", "Nam"), second.phrase)
        assertEquals(2, second.cycles)
        assertEquals(0, second.pauseBeats)
        assertEquals(1, second.speed)
    }

    @Test
    fun duplicateCopiesAllSettingsAndHasIndependentPhrase() {
        val original = ExerciseStep(mutableListOf("Nam", "Thom", "Dhi", "Tha"), 3, pauseBeats = 2, speed = 4)
        val duplicate = original.duplicate()
        assertEquals(original, duplicate)
        duplicate.phrase[0] = "Tha"
        duplicate.cycles = 5
        assertEquals("Nam", original.phrase[0])
        assertEquals(3, original.cycles)
    }
}
