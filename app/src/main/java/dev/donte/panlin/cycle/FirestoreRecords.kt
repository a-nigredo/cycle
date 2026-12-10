package dev.donte.panlin.cycle

import java.security.MessageDigest
import java.util.Date

internal data class CloudRecord(
    val id: String,
    val type: String,
    val data: PersistentData,
    val fields: Map<String, Any?> = emptyMap()
)

private fun digestHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

internal fun cloudPayloadHash(payload: String): String =
    digestHex(MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8)))

private fun recordId(type: String, vararg parts: String?): String {
    val digest = MessageDigest.getInstance("SHA-256")
    for (part in parts) {
        val bytes = part?.toByteArray(Charsets.UTF_8)
        val length = bytes?.size ?: -1
        digest.update(byteArrayOf((length shr 24).toByte(), (length shr 16).toByte(), (length shr 8).toByte(), length.toByte()))
        if (bytes != null) digest.update(bytes)
    }
    return type + "_" + digestHex(digest.digest())
}

internal fun cloudRecords(data: PersistentData): List<CloudRecord> {
    val records = mutableListOf(
        CloudRecord("settings", "settings", PersistentData(presets = data.presets, dailyGoalMinutes = data.dailyGoalMinutes, phrases = data.phrases)),
        CloudRecord("summary", "summary", PersistentData(lifetimeCycles = data.lifetimeCycles, lifetimeSeconds = data.lifetimeSeconds, lifetimeSyllables = data.lifetimeSyllables),
            mapOf("cycles" to data.lifetimeCycles, "seconds" to data.lifetimeSeconds, "syllables" to data.lifetimeSyllables))
    )
    data.byExercise.forEach { (name, stats) ->
        records.add(CloudRecord(recordId("exercise", name), "exercise", PersistentData(byExercise = mutableMapOf(name to stats.copy())),
            mapOf("exerciseName" to name, "cycles" to stats.cycles, "seconds" to stats.seconds, "syllables" to stats.syllables, "lastBpm" to stats.lastBpm)))
    }
    data.sessions.forEach { session ->
        records.add(CloudRecord(recordId("session", session.id), "session", PersistentData(sessions = listOf(session)),
            mapOf("sessionId" to session.id, "startedAt" to session.startedAt, "startDate" to Date(session.startedAt),
                "endDate" to session.endedAt?.let(::Date), "durationSeconds" to session.seconds,
                "practiceType" to if (session.exerciseName == null) "free" else "exercise", "exerciseName" to session.exerciseName, "bpm" to session.bpm,
                "seconds" to session.seconds, "cycles" to session.cycles, "syllables" to session.syllables)))
    }
    data.dailyPractice.forEach { day ->
        records.add(CloudRecord(recordId("day", day.day, day.exerciseName), "day", PersistentData(dailyPractice = listOf(day)),
            mapOf("day" to day.day, "exerciseName" to day.exerciseName, "seconds" to day.seconds, "cycles" to day.cycles)))
    }
    data.hourlyPractice.forEach { hour ->
        records.add(CloudRecord(recordId("hour", hour.hour, hour.exerciseName), "hour", PersistentData(hourlyPractice = listOf(hour)),
            mapOf("hour" to hour.hour, "day" to hour.hour.substringBefore('T'), "exerciseName" to hour.exerciseName, "seconds" to hour.seconds, "cycles" to hour.cycles)))
    }
    check(records.map { it.type to it.id }.distinct().size == records.size) { "Duplicate statistics records." }
    return records
}

internal fun combineCloudRecords(records: List<CloudRecord>): PersistentData {
    val seen = mutableSetOf<Pair<String, String>>()
    var result = PersistentData()
    for (record in records) {
        check(seen.add(record.type to record.id)) { "Duplicate cloud record." }
        val part = record.data
        result = when (record.type) {
            "settings" -> result.copy(presets = part.presets, dailyGoalMinutes = part.dailyGoalMinutes, phrases = part.phrases)
            "summary" -> result.copy(lifetimeCycles = part.lifetimeCycles, lifetimeSeconds = part.lifetimeSeconds, lifetimeSyllables = part.lifetimeSyllables)
            "exercise" -> result.copy(byExercise = (result.byExercise + part.byExercise).toMutableMap())
            "session" -> result.copy(sessions = result.sessions + part.sessions)
            "day" -> result.copy(dailyPractice = result.dailyPractice + part.dailyPractice)
            "hour" -> result.copy(hourlyPractice = result.hourlyPractice + part.hourlyPractice)
            else -> error("Unknown cloud record type: ${record.type}")
        }
    }
    return result
}
