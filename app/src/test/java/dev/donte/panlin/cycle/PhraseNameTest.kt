package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Test

class PhraseNameTest {
    @Test
    fun nameReflectsSyllablesAndTheirOrder() {
        assertEquals("tha-dhi-thom-nam", phraseDisplayName(defaultPhrase()))
        assertEquals("nam-tha-nam-dhi", phraseDisplayName(listOf("Nam", "Tha", "Nam", "Dhi")))
    }

    @Test
    fun nameFollowsReordering() {
        assertEquals("dhi-thom-nam-tha", phraseDisplayName(movePhraseSyllable(defaultPhrase(), 0, 3)))
    }
}
