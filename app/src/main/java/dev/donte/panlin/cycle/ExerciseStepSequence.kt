package dev.donte.panlin.cycle

internal data class StepTransition(val index: Int, val direction: Int, val completedRun: Boolean)

internal data class ExerciseCycleProgress(val current: Long, val total: Long)

internal data class PauseProgress(val beat: Int, val total: Int)

internal class StepPause {
    private var total = 0
    private var beat = 0

    fun start(beats: Int) {
        require(beats >= 0)
        total = beats
        beat = 0
    }

    fun nextBeat(): PauseProgress? {
        if (beat >= total) return null
        beat++
        return PauseProgress(beat, total)
    }
}

internal fun exerciseCycleProgress(
    exercise: Exercise,
    activeStep: Int,
    activeStepCycle: Int,
    completedRuns: Int,
    started: Boolean
): ExerciseCycleProgress {
    val cyclesPerRun = exercise.steps.sumOf { it.cycles.toLong() }
    val skipEndpoints = exercise.alternateDirection && exercise.steps.size > 1
    val firstCycles = exercise.steps.firstOrNull()?.cycles?.toLong() ?: 0L
    val lastCycles = exercise.steps.lastOrNull()?.cycles?.toLong() ?: 0L
    fun skippedCycles(runs: Int): Long = if (skipEndpoints) {
        ((runs.toLong() + 1) / 2) * lastCycles + (runs.toLong() / 2) * firstCycles
    } else 0L
    val total = cyclesPerRun * exercise.repeat - skippedCycles(exercise.repeat - 1)
    if (!started) return ExerciseCycleProgress(0, total)
    val reverse = exercise.alternateDirection && completedRuns % 2 == 1
    val previousSteps = if (reverse) exercise.steps.drop(activeStep + 1) else exercise.steps.take(activeStep)
    val skippedCurrent = if (skipEndpoints && completedRuns > 0) {
        if (reverse) lastCycles else firstCycles
    } else 0L
    val completed = cyclesPerRun * completedRuns - skippedCycles((completedRuns - 1).coerceAtLeast(0)) +
        previousSteps.sumOf { it.cycles.toLong() } - skippedCurrent + activeStepCycle
    return ExerciseCycleProgress((completed + 1).coerceAtMost(total), total)
}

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
    return if (alternateDirection) StepTransition(if (stepCount == 1) index else index - direction, -direction, true)
    else StepTransition(0, 1, true)
}
