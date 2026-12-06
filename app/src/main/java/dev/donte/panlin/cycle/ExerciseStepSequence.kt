package dev.donte.panlin.cycle

internal data class StepTransition(val index: Int, val direction: Int, val completedRun: Boolean)

internal fun nextExerciseStep(
    index: Int,
    direction: Int,
    stepCount: Int,
    completedRuns: Int,
    repeat: Int,
    alternateDirection: Boolean
): StepTransition? {
    require(stepCount > 0 && index in 0 until stepCount && (direction == -1 || direction == 1))
    require(repeat > 0 && completedRuns in 0 until repeat)
    val nextIndex = index + direction
    if (nextIndex in 0 until stepCount) return StepTransition(nextIndex, direction, false)
    if (completedRuns + 1 >= repeat) return null
    return if (alternateDirection) StepTransition(index, -direction, true)
    else StepTransition(0, 1, true)
}
