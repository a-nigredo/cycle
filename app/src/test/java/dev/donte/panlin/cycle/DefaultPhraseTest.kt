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
}
