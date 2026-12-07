package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepPauseTest {
    @Test
    fun pauseCountsExactlyTheConfiguredBeats() {
        val pause = StepPause()
        pause.start(3)
        assertEquals(PauseProgress(1, 3), pause.nextBeat())
        assertEquals(PauseProgress(2, 3), pause.nextBeat())
        assertEquals(PauseProgress(3, 3), pause.nextBeat())
        assertNull(pause.nextBeat())
        assertNull(pause.nextBeat())
    }

    @Test
    fun zeroAndRestartClearThePreviousPause() {
        val pause = StepPause()
        pause.start(2)
        assertEquals(PauseProgress(1, 2), pause.nextBeat())
        pause.start(0)
        assertNull(pause.nextBeat())
        pause.start(1)
        assertEquals(PauseProgress(1, 1), pause.nextBeat())
        assertNull(pause.nextBeat())
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativePauseIsRejected() {
        StepPause().start(-1)
    }
}
