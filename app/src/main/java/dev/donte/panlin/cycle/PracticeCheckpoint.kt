package dev.donte.panlin.cycle

internal const val PRACTICE_CHECKPOINT_INTERVAL_MILLIS = 15_000L

internal fun practiceCheckpointDue(lastCheckpointElapsed: Long, nowElapsed: Long): Boolean =
    nowElapsed - lastCheckpointElapsed >= PRACTICE_CHECKPOINT_INTERVAL_MILLIS
