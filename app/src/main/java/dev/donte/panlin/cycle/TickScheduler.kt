package dev.donte.panlin.cycle

import kotlin.math.roundToLong

internal class TickScheduler {
    private var deadlineMillis = 0.0

    fun reset(nowMillis: Long) {
        deadlineMillis = nowMillis.toDouble()
    }

    fun nextDeadline(bpm: Int, subdivisions: Int, nowMillis: Long): Long {
        require(bpm > 0 && subdivisions > 0)
        val interval = 60000.0 / bpm / subdivisions
        deadlineMillis += interval
        if (deadlineMillis <= nowMillis) {
            deadlineMillis = nowMillis + interval
        }
        return deadlineMillis.roundToLong()
    }
}
