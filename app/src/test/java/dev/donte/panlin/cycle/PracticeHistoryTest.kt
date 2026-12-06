package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PracticeHistoryTest {
    private val session = PracticeSession("session-1", 123L, "Exercise", 90, seconds = 5, cycles = 1, syllables = 8)

    @Test
    fun recoveryPreservesLegacyTotalsAndPresets() {
        val preset = Exercise("Exercise", 90, true, emptyList())
        val data = PersistentData(presets = mutableListOf(preset), lifetimeCycles = 10, lifetimeSeconds = 120, activeSession = session)

        val recovered = recoverInterruptedSession(data)

        assertEquals(listOf(preset), recovered.presets)
        assertEquals(10, recovered.lifetimeCycles)
        assertEquals(120, recovered.lifetimeSeconds)
        assertEquals(listOf(session), recovered.sessions)
        assertNull(recovered.activeSession)
    }

    @Test
    fun recoveryDoesNotDuplicateSessions() {
        val data = PersistentData(sessions = listOf(session), activeSession = session)

        assertEquals(listOf(session), recoverInterruptedSession(data).sessions)
    }

    @Test
    fun recoveryDiscardsEmptySession() {
        val data = PersistentData(activeSession = session.copy(seconds = 0, cycles = 0, syllables = 0))

        val recovered = recoverInterruptedSession(data)

        assertEquals(emptyList<PracticeSession>(), recovered.sessions)
        assertNull(recovered.activeSession)
    }

    @Test
    fun recoveryDiscardsSessionWithTimeButNoCompletedCycles() {
        val data = PersistentData(activeSession = session.copy(seconds = 30, cycles = 0, syllables = 12))

        val recovered = recoverInterruptedSession(data)

        assertEquals(emptyList<PracticeSession>(), recovered.sessions)
        assertNull(recovered.activeSession)
    }

    @Test
    fun recoveryStoresSessionAfterCycleEvenWithoutElapsedSeconds() {
        val completedCycle = session.copy(seconds = 0, cycles = 1)
        val data = PersistentData(activeSession = completedCycle)

        val recovered = recoverInterruptedSession(data)

        assertEquals(listOf(completedCycle), recovered.sessions)
        assertNull(recovered.activeSession)
    }
}
