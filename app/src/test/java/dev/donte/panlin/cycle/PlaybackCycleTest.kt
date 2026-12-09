package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCycleTest {
    @Test
    fun cycleCompletesAfterEightBeatsAtEachSpeed() {
        for (speed in listOf(1, 2, 4)) {
            val cycle = PlaybackCycle()
            var clicks = 0
            repeat(8) { beat ->
                repeat(speed) { subdivision ->
                    if (isBeatClick(subdivision)) clicks++
                    assertEquals(beat, cycle.beat)
                    assertEquals(beat == 0 || beat == 4, isAccentedBeat(beat))
                    assertFalse(cycle.isComplete)
                    cycle.recordSubdivision(subdivision == speed - 1)
                }
            }
            assertTrue(cycle.isComplete)
            assertEquals(8, clicks)
            assertEquals(8L * speed, cycle.syllableCount)
            cycle.reset()
            assertEquals(0, cycle.beat)
            assertEquals(0L, cycle.syllableCount)
            assertFalse(cycle.isComplete)
        }
    }

    @Test
    fun cycleCountsActualSubdivisionsWhenSpeedChanges() {
        val cycle = PlaybackCycle()
        cycle.recordSubdivision(lastInBeat = true)
        repeat(7) {
            cycle.recordSubdivision(lastInBeat = false)
            cycle.recordSubdivision(lastInBeat = true)
        }
        assertTrue(cycle.isComplete)
        assertEquals(15L, cycle.syllableCount)
    }

    @Test
    fun speedLevelsMapToQuarterEighthAndSixteenthNotes() {
        assertEquals(1, subdivisionsForSpeed(1))
        assertEquals(2, subdivisionsForSpeed(2))
        assertEquals(4, subdivisionsForSpeed(4))
    }
}
