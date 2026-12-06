package dev.donte.panlin.cycle

import org.junit.Assert.assertEquals
import org.junit.Test

class TickSchedulerTest {
    @Test
    fun fractionalIntervalsDoNotAccumulateRoundingError() {
        val scheduler = TickScheduler()
        scheduler.reset(1000)
        var deadline = 1000L
        repeat(3600) {
            deadline = scheduler.nextDeadline(90, 4, deadline)
        }
        assertEquals(601000L, deadline)
    }

    @Test
    fun processingDelayDoesNotAccumulate() {
        val scheduler = TickScheduler()
        scheduler.reset(1000)
        assertEquals(1500L, scheduler.nextDeadline(120, 1, 1010))
        assertEquals(2000L, scheduler.nextDeadline(120, 1, 1530))
        assertEquals(2500L, scheduler.nextDeadline(120, 1, 2025))
    }

    @Test
    fun missedDeadlineResynchronizesWithoutBursting() {
        val scheduler = TickScheduler()
        scheduler.reset(0)
        assertEquals(500L, scheduler.nextDeadline(120, 1, 0))
        assertEquals(1700L, scheduler.nextDeadline(120, 1, 1200))
        assertEquals(2200L, scheduler.nextDeadline(120, 1, 1700))
    }

    @Test
    fun tempoAndSubdivisionChangesApplyToNextInterval() {
        val scheduler = TickScheduler()
        scheduler.reset(0)
        assertEquals(500L, scheduler.nextDeadline(120, 1, 0))
        assertEquals(750L, scheduler.nextDeadline(120, 2, 500))
        assertEquals(950L, scheduler.nextDeadline(150, 2, 750))
    }

    @Test
    fun subdivisionsShortenTheIntervalForEachBeat() {
        val scheduler = TickScheduler()
        scheduler.reset(0)

        assertEquals(250L, scheduler.nextDeadline(120, 2, 0))
        assertEquals(750L, scheduler.nextDeadline(120, 1, 250))
        assertEquals(875L, scheduler.nextDeadline(120, 4, 750))
    }
}
