package dev.donte.panlin.cycle

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

@Synchronized
internal fun practicePreferences(context: Context): SharedPreferences =
    context.getSharedPreferences("cycle_data_v1", Context.MODE_PRIVATE).also { target ->
        if (!target.getBoolean("storage_migrated", false)) {
            val old = context.getSharedPreferences("adi_tala_konnakol_data_v1", Context.MODE_PRIVATE)
            val editor = target.edit()
            old.all.forEach { (key, value) ->
                if (!target.contains(key) && value is String) editor.putString(key, value)
            }
            if (!editor.putBoolean("storage_migrated", true).commit()) error("Could not migrate practice data.")
        }
    }

internal fun practiceStorageKey(uid: String?): String = if (uid == null) "data" else "account_$uid"

internal fun decodeDailyPractice(root: JSONObject): List<DailyPractice> {
    val daily = root.optJSONArray("dailyPractice") ?: JSONArray()
    return (0 until daily.length()).map { index ->
        val record = daily.getJSONObject(index)
        DailyPractice(
            record.getString("day"),
            if (record.isNull("exerciseName")) null else record.getString("exerciseName"),
            record.getLong("seconds"),
            record.getLong("cycles")
        )
    }
}

internal fun decodeDailyGoal(root: JSONObject): Int =
    root.optInt("dailyGoalMinutes", DEFAULT_DAILY_GOAL_MINUTES).coerceIn(1, 1440)
