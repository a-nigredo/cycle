package dev.donte.panlin.cycle

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal data class PracticePeriod(
    val start: String,
    val end: String,
    val days: Int,
    val seconds: Long,
    val cycles: Long,
    val daysPracticed: Int,
    val goalsMet: Int,
    val breakdown: Map<String?, Long>,
    val sessionCount: Int,
    val sessionSeconds: Long
) {
    val averageDailySeconds: Long get() = seconds / days
    val averageSessionSeconds: Long? get() = if (sessionCount == 0) null else sessionSeconds / sessionCount
}

internal data class ExercisePeriodStatistics(
    val exerciseName: String?,
    val seconds: Long,
    val cycles: Long,
    val daysPracticed: Int,
    val sessionCount: Int,
    val sessionSeconds: Long
) {
    val averageSessionSeconds: Long? get() = if (sessionCount == 0) null else sessionSeconds / sessionCount
}

private val utc: TimeZone get() = TimeZone.getTimeZone("UTC")

private fun dateCalendar(day: String): Calendar {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = utc
        isLenient = false
    }
    return Calendar.getInstance(utc).apply {
        time = requireNotNull(format.parse(day)) { "Invalid practice day: $day" }
    }
}

internal fun calendarDays(first: String, count: Int): List<String> {
    require(count >= 0)
    val calendar = dateCalendar(first)
    return List(count) {
        practiceDay(calendar.timeInMillis, utc).also { calendar.add(Calendar.DAY_OF_MONTH, 1) }
    }
}

internal fun mondayOffset(day: String): Int =
    (dateCalendar(day).get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7

internal fun practicePeriod(
    data: PersistentData,
    selectedDay: String,
    week: Boolean,
    sessionTimeZone: TimeZone = TimeZone.getDefault()
): PracticePeriod {
    val start = dateCalendar(selectedDay)
    if (week) {
        val offset = (start.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        start.add(Calendar.DAY_OF_MONTH, -offset)
    } else {
        start.set(Calendar.DAY_OF_MONTH, 1)
    }
    val dayCount = if (week) 7 else start.getActualMaximum(Calendar.DAY_OF_MONTH)
    val end = (start.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dayCount - 1) }
    val first = practiceDay(start.timeInMillis, utc)
    val last = practiceDay(end.timeInMillis, utc)
    return practiceRange(data, first, last, sessionTimeZone)
}

internal fun practiceRange(
    data: PersistentData,
    first: String,
    last: String,
    sessionTimeZone: TimeZone = TimeZone.getDefault()
): PracticePeriod {
    val start = dateCalendar(first)
    val end = dateCalendar(last)
    require(first <= last) { "Start date must not be after end date." }
    val dayCount = ((end.timeInMillis - start.timeInMillis) / 86_400_000L + 1).toInt()
    val records = data.dailyPractice.filter { it.day in first..last }
    val totals = records.groupBy { it.day }.mapValues { (_, entries) -> entries.sumOf { it.seconds } }
    val sessions = data.sessions.filter { practiceDay(it.startedAt, sessionTimeZone) in first..last }
    return PracticePeriod(
        first, last, dayCount, records.sumOf { it.seconds }, records.sumOf { it.cycles },
        records.filter { it.seconds > 0 || it.cycles > 0 }.map { it.day }.distinct().size,
        totals.count { (_, seconds) -> seconds >= data.dailyGoalMinutes * 60L },
        records.groupBy { it.exerciseName }.mapValues { (_, entries) -> entries.sumOf { it.seconds } },
        sessions.size, sessions.sumOf { it.seconds }
    )
}

internal fun exerciseStatisticsForRange(
    data: PersistentData,
    first: String,
    last: String,
    sessionTimeZone: TimeZone = TimeZone.getDefault()
): List<ExercisePeriodStatistics> {
    require(first <= last) { "Start date must not be after end date." }
    val daily = data.dailyPractice.filter { it.day in first..last }.groupBy { it.exerciseName }
    val sessions = data.sessions.filter { practiceDay(it.startedAt, sessionTimeZone) in first..last }.groupBy { it.exerciseName }
    return (daily.keys + sessions.keys).map { name ->
        val records = daily[name].orEmpty()
        val completed = sessions[name].orEmpty()
        ExercisePeriodStatistics(
            name, records.sumOf { it.seconds }, records.sumOf { it.cycles },
            records.filter { it.seconds > 0 || it.cycles > 0 }.map { it.day }.distinct().size,
            completed.size, completed.sumOf { it.seconds }
        )
    }.sortedWith(compareBy({ it.exerciseName != null }, { it.exerciseName ?: "" }))
}

internal fun longestPracticeStreak(records: List<DailyPractice>, goalMinutes: Int): Int {
    val days = records.groupBy { it.day }
        .filterValues { entries -> entries.sumOf { it.seconds } >= goalMinutes * 60L }
        .keys.sorted()
    var longest = 0
    var current = 0
    var previous: String? = null
    for (day in days) {
        val precedingDay = dateCalendar(day).apply { add(Calendar.DAY_OF_MONTH, -1) }
        current = if (previous == practiceDay(precedingDay.timeInMillis, utc)) current + 1 else 1
        longest = maxOf(longest, current)
        previous = day
    }
    return longest
}
