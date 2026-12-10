package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseCollectionsTest {
    private val first = SavedPhrase("p1", "First", listOf("Tha", "Dhi", "Thom", "Nam"))
    private val second = SavedPhrase("p2", "Second", listOf("Nam", "Thom", "Dhi", "Tha"))

    @Test
    fun exerciseResolvesLatestPhraseWithoutChangingItsSavedSnapshot() {
        val step = ExerciseStep(first.syllables.toMutableList(), 2, phraseId = first.id)
        val exercise = Exercise("Exercise", 90, listOf(step))
        val updated = first.copy(syllables = second.syllables)
        assertEquals(second.syllables, resolveExercisePhrases(exercise, listOf(updated)).steps.single().phrase)
        assertEquals(first.syllables, exercise.steps.single().phrase)
        assertFalse(missingExercisePhrases(exercise, listOf(updated)))
        assertTrue(missingExercisePhrases(exercise, emptyList()))
    }

    @Test
    fun phrasesRoundTripThroughCloudRecords() {
        val data = PersistentData(phrases = listOf(first, second))
        assertEquals(data, combineCloudRecords(cloudRecords(data)))
    }

    @Test
    fun concurrentEditsToDifferentPhrasesAreMerged() {
        val base = PersistentData(phrases = listOf(first, second))
        val local = base.copy(phrases = listOf(first.copy(name = "Local"), second))
        val remote = base.copy(phrases = listOf(first, second.copy(name = "Remote")))
        val merged = mergePractice(base, local, remote).phrases.associateBy { it.id }
        assertEquals("Local", merged.getValue(first.id).name)
        assertEquals("Remote", merged.getValue(second.id).name)
    }

    @Test
    fun concurrentChangesToSamePhraseUseTheLocalChange() {
        val base = PersistentData(phrases = listOf(first, second))
        val local = base.copy(phrases = listOf(first.copy(name = "Local"), second))
        val remote = base.copy(phrases = listOf(first.copy(name = "Remote"), second))
        assertEquals("Local", mergePractice(base, local, remote).phrases.first { it.id == first.id }.name)
    }
}
