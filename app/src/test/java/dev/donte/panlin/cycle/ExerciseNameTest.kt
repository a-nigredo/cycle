package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseNameTest {
    @Test
    fun limitsNamesByUnicodeCodePoint() {
        val name = "a".repeat(29) + "\uD83C\uDFB5"
        assertEquals(30, exerciseNameLength(name))
        assertTrue(acceptsExerciseNameEdit("", name))
        assertFalse(acceptsExerciseNameEdit(name, name + "b"))
    }

    @Test
    fun existingLongNamesCanBeShortenedWithoutBeingTruncated() {
        val old = "a".repeat(32)
        assertTrue(acceptsExerciseNameEdit(old, old.dropLast(1)))
        assertFalse(acceptsExerciseNameEdit(old, old + "b"))
        assertTrue(acceptsExerciseNameEdit(old, "new"))
    }
}
