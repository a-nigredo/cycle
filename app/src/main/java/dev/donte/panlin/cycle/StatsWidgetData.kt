package dev.donte.panlin.cycle

import java.util.Calendar
import java.util.TimeZone

internal data class StatsWidgetData(
    val seconds: Long,
    val cycles: Long,
    val goalMinutes: Int,
    val lifetimeSeconds: Long,
    val lifetimeCycles: Long
) {
    val progress: Int get() = ((seconds.coerceAtLeast(0).toDouble() / (goalMinutes * 60L)) * 100).coerceIn(0.0, 100.0).toInt()
}

internal fun statsWidgetData(
    records: List<DailyPractice>,
    goalMinutes: Int,
    now: Long,
    lifetimeSeconds: Long,
    lifetimeCycles: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): StatsWidgetData {
    val today = practiceDay(now, timeZone)
    val todayRecords = records.filter { it.day == today }
    return StatsWidgetData(
        todayRecords.sumOf { it.seconds },
        todayRecords.sumOf { it.cycles },
        goalMinutes.coerceIn(1, 1440),
        lifetimeSeconds,
        lifetimeCycles
    )
}

internal fun mergeWidgetStats(local: StatsWidgetData, baseline: StatsWidgetData, cloud: StatsWidgetData): StatsWidgetData {
    fun delta(value: Long, base: Long) = (value - base).coerceAtLeast(0)
    return StatsWidgetData(
        cloud.seconds + delta(local.seconds, baseline.seconds),
        cloud.cycles + delta(local.cycles, baseline.cycles),
        if (local.goalMinutes != baseline.goalMinutes) local.goalMinutes else cloud.goalMinutes,
        cloud.lifetimeSeconds + delta(local.lifetimeSeconds, baseline.lifetimeSeconds),
        cloud.lifetimeCycles + delta(local.lifetimeCycles, baseline.lifetimeCycles)
    )
}

internal fun nextWidgetDay(now: Long, timeZone: TimeZone = TimeZone.getDefault()): Long =
    Calendar.getInstance(timeZone).apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
