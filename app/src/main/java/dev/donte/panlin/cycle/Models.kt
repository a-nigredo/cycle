package dev.donte.panlin.cycle

import kotlin.random.Random
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val syllables = listOf("Tha", "Dhi", "Thom", "Nam")
fun defaultPhrase(): MutableList<String> = syllables.toMutableList()
internal fun isValidPhrase(values: List<String>): Boolean =
    values.size == 4 && values.all { it in syllables }

internal fun phraseDisplayName(values: List<String>): String =
    values.joinToString("-") { it.lowercase(Locale.ROOT) }

internal fun <T> movePhraseSyllable(values: List<T>, from: Int, to: Int): List<T> =
    values.toMutableList().apply { add(to, removeAt(from)) }

const val BEATS_PER_GROUP = 4
const val BEATS_PER_CYCLE = 8
const val MAX_EXERCISE_NAME_LENGTH = 30
const val DEFAULT_DAILY_GOAL_MINUTES = 15

fun exerciseNameLength(name: String): Int = name.codePointCount(0, name.length)
internal fun acceptsExerciseNameEdit(current: String, proposed: String): Boolean =
    exerciseNameLength(proposed) <= MAX_EXERCISE_NAME_LENGTH ||
        exerciseNameLength(proposed) < exerciseNameLength(current)

fun isAccentedBeat(beat: Int): Boolean = beat in 0 until BEATS_PER_CYCLE && beat % BEATS_PER_GROUP == 0

internal fun isBeatClick(subdivision: Int): Boolean = subdivision == 0

internal fun subdivisionsForSpeed(speed: Int): Int = when (speed) {
    1 -> 1
    2 -> 2
    4 -> 4
    else -> error("Unsupported speed: $speed")
}

internal class PlaybackCycle {
    var beat = 0
        private set
    var syllableCount = 0L
        private set

    val isComplete: Boolean get() = beat == BEATS_PER_CYCLE
    fun recordSubdivision(lastInBeat: Boolean) {
        check(!isComplete)
        syllableCount++
        if (lastInBeat) beat++
    }

    fun reset() {
        beat = 0
        syllableCount = 0
    }
}

data class ExerciseStep(
    val phrase: MutableList<String>,
    var cycles: Int,
    val pauseBeats: Int = 0,
    val speed: Int = 1,
    val phraseId: String? = null,
    val isPause: Boolean = false
)

data class SavedPhrase(val id: String, val name: String, val syllables: List<String>)

internal fun missingExercisePhrases(exercise: Exercise, phrases: List<SavedPhrase>): Boolean {
    val ids = phrases.map { it.id }.toSet()
    return exercise.steps.any { it.phraseId != null && it.phraseId !in ids }
}

internal fun resolveExercisePhrases(exercise: Exercise, phrases: List<SavedPhrase>): Exercise {
    val byId = phrases.associateBy { it.id }
    return exercise.copy(steps = exercise.steps.map { step ->
        val phrase = step.phraseId?.let { byId[it] }
        step.copy(phrase = (phrase?.syllables ?: step.phrase).toMutableList())
    })
}

internal fun newExerciseStep(): ExerciseStep = ExerciseStep(defaultPhrase(), 2)
internal fun newPauseStep(): ExerciseStep = ExerciseStep(mutableListOf(), 0, pauseBeats = 1, isPause = true)
internal val ExerciseStep.practiceCycles: Long get() = if (isPause) 0 else cycles.toLong()

internal fun ExerciseStep.duplicate(): ExerciseStep = copy(phrase = phrase.toMutableList())

const val MAX_EXERCISE_RUNS = 999

data class Exercise(val name: String, val bpm: Int, val steps: List<ExerciseStep>, val rampEnabled: Boolean = false, val rampIncrement: Int = 5, val rampTarget: Int = 120, val alternateDirection: Boolean = false, val repeat: Int = 1)

data class ExerciseDraft(var name: String = "", var bpm: Int = 90, val steps: MutableList<ExerciseStep> = mutableListOf(), val rampEnabled: Boolean = false, val rampIncrement: Int = 5, val rampTarget: Int = 120, val alternateDirection: Boolean = false, val repeat: Int = 1)

data class ExerciseStats(var cycles: Long = 0, var seconds: Long = 0, var syllables: Long = 0, var lastBpm: Int = 90)

data class PracticeSession(
    val id: String,
    val startedAt: Long,
    val exerciseName: String?,
    val bpm: Int,
    val seconds: Long = 0,
    val cycles: Long = 0,
    val syllables: Long = 0,
    val endedAt: Long? = null
)

data class DailyPractice(val day: String, val exerciseName: String?, val seconds: Long = 0, val cycles: Long = 0)

data class HourlyPractice(val hour: String, val exerciseName: String?, val seconds: Long = 0, val cycles: Long = 0)

data class PersistentData(val presets: MutableList<Exercise> = mutableListOf(), var lifetimeCycles: Long = 0, var lifetimeSyllables: Long = 0, var lifetimeSeconds: Long = 0, val byExercise: MutableMap<String, ExerciseStats> = mutableMapOf(), val sessions: List<PracticeSession> = emptyList(), val activeSession: PracticeSession? = null, val dailyPractice: List<DailyPractice> = emptyList(), val dailyGoalMinutes: Int = DEFAULT_DAILY_GOAL_MINUTES, val hourlyPractice: List<HourlyPractice> = emptyList(), val phrases: List<SavedPhrase> = emptyList())

fun practiceHour(timestamp: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
    SimpleDateFormat("yyyy-MM-dd'T'HHXXX", Locale.US).apply { this.timeZone = timeZone }.format(Date(timestamp))

fun splitPracticeHours(endMillis: Long, seconds: Long, timeZone: TimeZone = TimeZone.getDefault()): Map<String, Long> {
    val result = mutableMapOf<String, Long>()
    var end = endMillis
    var remaining = seconds
    while (remaining > 0) {
        val hour = practiceHour(end - 1, timeZone)
        var low = 1L
        var high = minOf(remaining, 3600L)
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (practiceHour(end - (middle - 1) * 1000 - 1, timeZone) == hour) low = middle else high = middle - 1
        }
        result[hour] = (result[hour] ?: 0) + low
        end -= low * 1000
        remaining -= low
    }
    return result
}

fun addHourlyPractice(records: List<HourlyPractice>, hour: String, exerciseName: String?, seconds: Long = 0, cycles: Long = 0): List<HourlyPractice> {
    val index = records.indexOfFirst { it.hour == hour && it.exerciseName == exerciseName }
    if (index < 0) return records + HourlyPractice(hour, exerciseName, seconds, cycles)
    return records.toMutableList().apply {
        val existing = this[index]
        this[index] = existing.copy(seconds = existing.seconds + seconds, cycles = existing.cycles + cycles)
    }
}

fun nextRampBpm(current: Int, increment: Int, target: Int): Int =
    if (current >= target) current else minOf(current + increment, target)

fun currentPracticeStreak(records: List<DailyPractice>, goalMinutes: Int, now: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
    val totals = records.groupBy { it.day }.mapValues { (_, entries) -> entries.sumOf { it.seconds } }
    val calendar = Calendar.getInstance(timeZone).apply { timeInMillis = now }
    val goalSeconds = goalMinutes.toLong() * 60
    if ((totals[practiceDay(calendar.timeInMillis, timeZone)] ?: 0) < goalSeconds) calendar.add(Calendar.DAY_OF_YEAR, -1)
    var streak = 0
    while ((totals[practiceDay(calendar.timeInMillis, timeZone)] ?: 0) >= goalSeconds) {
        streak++
        calendar.add(Calendar.DAY_OF_YEAR, -1)
    }
    return streak
}

fun practiceDay(timestamp: Long, timeZone: TimeZone = TimeZone.getDefault()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }.format(Date(timestamp))

fun splitPracticeSeconds(endMillis: Long, seconds: Long, timeZone: TimeZone = TimeZone.getDefault()): Map<String, Long> {
    val result = mutableMapOf<String, Long>()
    var end = endMillis
    var remaining = seconds
    while (remaining > 0) {
        val lastInstant = end - 1
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = lastInstant
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val count = minOf(remaining, (end - calendar.timeInMillis + 999) / 1000)
        val day = practiceDay(lastInstant, timeZone)
        result[day] = (result[day] ?: 0) + count
        remaining -= count
        end -= count * 1000
    }
    return result
}

fun addDailyPractice(records: List<DailyPractice>, day: String, exerciseName: String?, seconds: Long = 0, cycles: Long = 0): List<DailyPractice> {
    val index = records.indexOfFirst { it.day == day && it.exerciseName == exerciseName }
    if (index < 0) return records + DailyPractice(day, exerciseName, seconds, cycles)
    return records.toMutableList().apply {
        val existing = this[index]
        this[index] = existing.copy(seconds = existing.seconds + seconds, cycles = existing.cycles + cycles)
    }
}

fun recoverInterruptedSession(saved: PersistentData): PersistentData {
    val session = saved.activeSession ?: return saved
    val sessions = if (session.cycles > 0 && saved.sessions.none { it.id == session.id }) saved.sessions + session else saved.sessions
    return saved.copy(sessions = sessions, activeSession = null)
}

fun generateStrictPermutation(exclude: List<String>? = null): MutableList<String> {
    repeat(10) {
        val arr = syllables.shuffled(Random.Default).toMutableList()
        if (exclude == null || arr != exclude) return arr
    }
    return syllables.toMutableList().apply { shuffle() }
}

fun handInfo(syllable: String): Pair<String, String> = when (syllable) {
    "Tha" -> "bottom" to "L"
    "Dhi" -> "bottom" to "R"
    "Thom" -> "top" to "L"
    else -> "top" to "R"
}

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val mins = s / 60
    val secs = s % 60
    val hrs = mins / 60
    return if (hrs > 0) "${hrs}h ${String.format("%02d", mins % 60)}m ${String.format("%02d", secs)}s"
    else "${String.format("%02d", mins)}:${String.format("%02d", secs)}"
}
