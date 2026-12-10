package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseSyllablesTest {
    @Test
    fun phrasesAllowRepeatedSyllablesButRequireFourKnownValues() {
        assertTrue(isValidPhrase(listOf("Tha", "Tha", "Tha", "Tha")))
        assertTrue(isValidPhrase(listOf("Nam", "Dhi", "Nam", "Dhi")))
        assertFalse(isValidPhrase(listOf("Tha", "Dhi", "Thom")))
        assertFalse(isValidPhrase(listOf("Tha", "Dhi", "Thom", "Nam", "Tha")))
        assertFalse(isValidPhrase(listOf("Tha", "Dhi", "Thom", "Unknown")))
    }

    @Test
    fun reorderingMovesTheSelectedOccurrenceWithoutChangingTheOriginal() {
        val phrase = listOf("Tha", "Dhi", "Tha", "Nam")
        assertEquals(listOf("Dhi", "Tha", "Nam", "Tha"), movePhraseSyllable(phrase, 0, 3))
        assertEquals(listOf("Nam", "Tha", "Dhi", "Tha"), movePhraseSyllable(phrase, 3, 0))
        assertEquals(phrase, movePhraseSyllable(phrase, 2, 2))
        assertEquals(listOf("Tha", "Dhi", "Tha", "Nam"), phrase)
        assertEquals(listOf(1, 2, 0, 3), movePhraseSyllable(phrase.indices.toList(), 0, 2))
        assertEquals(listOf(0, 3, 1, 2), movePhraseSyllable(phrase.indices.toList(), 3, 1))
    }

    @Test
    fun repeatedSyllablesSurviveCloudRecordsAndExerciseResolution() {
        val phrase = SavedPhrase("repeated", "Repeated", listOf("Nam", "Nam", "Tha", "Nam"))
        val restored = combineCloudRecords(cloudRecords(PersistentData(phrases = listOf(phrase))))
        assertEquals(phrase, restored.phrases.single())
        val exercise = Exercise("Exercise", 90, listOf(newExerciseStep().copy(phraseId = phrase.id)))
        assertEquals(phrase.syllables, resolveExercisePhrases(exercise, restored.phrases).steps.single().phrase)
    }
}
