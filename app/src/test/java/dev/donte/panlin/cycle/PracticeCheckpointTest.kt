package dev.donte.panlin.cycle

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeCheckpointTest {
    @Test
    fun checkpointsAreDueAfterFifteenSeconds() {
        assertFalse(practiceCheckpointDue(1_000L, 15_999L))
        assertTrue(practiceCheckpointDue(1_000L, 16_000L))
        assertTrue(practiceCheckpointDue(1_000L, 20_000L))
    }
}
