package dev.donte.panlin.cycle

internal fun mergePractice(base: PersistentData, local: PersistentData, remote: PersistentData): PersistentData {
    val presets = remote.presets.toMutableList()
    val old = base.presets.associateBy { it.name }
    val edits = local.presets.associateBy { it.name }
    for (name in old.keys + edits.keys) {
        val before = old[name]
        val changed = edits[name]
        if (before == changed) continue
        val index = presets.indexOfFirst { it.name == name }
        val current = presets.getOrNull(index)
        if (current == before || current == null) {
            if (index >= 0) presets.removeAt(index)
            if (changed != null) presets.add(changed)
        } else if (changed != null && changed != current) {
            var suffix = 2
            var newName = "$name ($suffix)"
            while (presets.any { it.name == newName && it.copy(name = name) != changed }) {
                suffix++
                newName = "$name ($suffix)"
            }
            if (presets.none { it.name == newName }) presets.add(changed.copy(name = newName))
        }
    }

    val phrases = remote.phrases.toMutableList()
    val oldPhrases = base.phrases.associateBy { it.id }
    val editedPhrases = local.phrases.associateBy { it.id }
    for (id in oldPhrases.keys + editedPhrases.keys) {
        val before = oldPhrases[id]
        val changed = editedPhrases[id]
        if (before == changed) continue
        val index = phrases.indexOfFirst { it.id == id }
        if (index >= 0) phrases.removeAt(index)
        if (changed != null) phrases.add(changed)
    }

    fun difference(value: Long, prior: Long) = (value - prior).coerceAtLeast(0)
    val stats = remote.byExercise.mapValues { it.value.copy() }.toMutableMap()
    local.byExercise.forEach { (name, value) ->
        val prior = base.byExercise[name] ?: ExerciseStats()
        val result = stats.getOrPut(name) { ExerciseStats(lastBpm = value.lastBpm) }
        result.cycles += difference(value.cycles, prior.cycles)
        result.seconds += difference(value.seconds, prior.seconds)
        result.syllables += difference(value.syllables, prior.syllables)
        if (value != prior) result.lastBpm = value.lastBpm
    }
    var days = remote.dailyPractice
    val priorDays = base.dailyPractice.associateBy { it.day to it.exerciseName }
    local.dailyPractice.forEach { day ->
        val prior = priorDays[day.day to day.exerciseName]
        val seconds = difference(day.seconds, prior?.seconds ?: 0)
        val cycles = difference(day.cycles, prior?.cycles ?: 0)
        if (seconds != 0L || cycles != 0L) days = addDailyPractice(days, day.day, day.exerciseName, seconds, cycles)
    }
    var hours = remote.hourlyPractice
    val priorHours = base.hourlyPractice.associateBy { it.hour to it.exerciseName }
    local.hourlyPractice.forEach { hour ->
        val prior = priorHours[hour.hour to hour.exerciseName]
        val seconds = difference(hour.seconds, prior?.seconds ?: 0)
        val cycles = difference(hour.cycles, prior?.cycles ?: 0)
        if (seconds != 0L || cycles != 0L) hours = addHourlyPractice(hours, hour.hour, hour.exerciseName, seconds, cycles)
    }
    val sessions = (remote.sessions + local.sessions).associateBy { it.id }.values.toList()
    return remote.copy(
        presets = presets,
        phrases = phrases,
        lifetimeCycles = remote.lifetimeCycles + difference(local.lifetimeCycles, base.lifetimeCycles),
        lifetimeSeconds = remote.lifetimeSeconds + difference(local.lifetimeSeconds, base.lifetimeSeconds),
        lifetimeSyllables = remote.lifetimeSyllables + difference(local.lifetimeSyllables, base.lifetimeSyllables),
        byExercise = stats,
        sessions = sessions,
        activeSession = local.activeSession,
        dailyPractice = days,
        hourlyPractice = hours,
        dailyGoalMinutes = if (local.dailyGoalMinutes != base.dailyGoalMinutes) local.dailyGoalMinutes else remote.dailyGoalMinutes
    )
}
