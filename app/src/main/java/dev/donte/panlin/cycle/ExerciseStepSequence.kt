package dev.donte.panlin.cycle

internal data class StepTransition(val index: Int, val direction: Int, val completedLoop: Boolean)

internal fun nextExerciseStep(
    index: Int,
    direction: Int,
    stepCount: Int,
    loop: Boolean,
    alternateDirection: Boolean
): StepTransition? {
    require(stepCount > 0 && index in 0 until stepCount && (direction == -1 || direction == 1))
    if (!loop) return if (index + 1 < stepCount) StepTransition(index + 1, 1, false) else null
    if (stepCount == 1) return StepTransition(0, 1, true)
    if (!alternateDirection) {
        return if (index + 1 < stepCount) StepTransition(index + 1, 1, false)
        else StepTransition(0, 1, true)
    }
    val nextDirection = when {
        index == stepCount - 1 -> -1
        index == 0 -> 1
        else -> direction
    }
    val nextIndex = index + nextDirection
    return StepTransition(nextIndex, nextDirection, nextIndex == 0)
}
