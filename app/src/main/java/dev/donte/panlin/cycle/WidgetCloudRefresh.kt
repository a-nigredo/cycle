package dev.donte.panlin.cycle

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal const val WIDGET_CLOUD_PREFIX = "widget_cloud_"
internal const val WIDGET_ERROR_PREFIX = "widget_cloud_error_"

class WidgetCloudRefresh : JobService() {
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (params.jobId == PERIODIC_JOB) {
            cancelLegacyPeriodic(applicationContext)
            return false
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        job = scope.launch {
            try {
                withContext(Dispatchers.IO) { refreshCloud(uid) }
                if (uid != null) practicePreferences(applicationContext).edit().remove(WIDGET_ERROR_PREFIX + uid).apply()
            } catch (error: TimeoutCancellationException) {
                recordFailure(uid, error)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                recordFailure(uid, error)
            }
            jobFinished(params, false)
            StatsWidgetProvider.refresh(applicationContext)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        recordFailure(uid, IllegalStateException("Refresh interrupted"))
        StatsWidgetProvider.refresh(applicationContext)
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun recordFailure(uid: String?, error: Exception) {
        Log.w("CycleWidget", "Could not refresh cloud statistics", error)
        if (uid != null) practicePreferences(applicationContext).edit().putBoolean(WIDGET_ERROR_PREFIX + uid, true).apply()
    }

    private suspend fun refreshCloud(uid: String?) {
        if (uid == null) return
        val prefs = practicePreferences(this)
        check(!prefs.contains("pending_$uid")) { "Open the app to finish sync" }
        val baseline = prefs.getString("baseline_$uid", null)
        val today = practiceDay(System.currentTimeMillis())
        val user = FirebaseFirestore.getInstance().collection("users").document(uid)
        val cloud = withTimeout(20000) {
            val legacy = user.collection("cycle").document("data").get(Source.SERVER).await()
            check(legacy.getString("payload") == null) { "Legacy data requires app sync" }
            val summary = user.collection("stats").document("summary").get(Source.SERVER).await()
            val days = user.collection("stats").whereEqualTo("day", today).get(Source.SERVER).await()
            val settings = user.collection("exercises").document("settings").get(Source.SERVER).await()
            val records = days.documents.filter { it.getString("type") == "day" }
            fun value(doc: com.google.firebase.firestore.DocumentSnapshot, name: String): Long =
                doc.getLong(name) ?: error("Missing $name in ${doc.id}")
            val goal = if (settings.exists()) {
                decodeDailyGoal(JSONObject(settings.getString("payload") ?: error("Missing settings payload")))
            } else DEFAULT_DAILY_GOAL_MINUTES
            check(summary.exists() || records.isEmpty()) { "Missing cloud summary" }
            JSONObject()
                .put("day", today)
                .put("seconds", records.sumOf { value(it, "seconds") })
                .put("cycles", records.sumOf { value(it, "cycles") })
                .put("lifetimeSeconds", if (summary.exists()) value(summary, "seconds") else 0)
                .put("lifetimeCycles", if (summary.exists()) value(summary, "cycles") else 0)
                .put("goalMinutes", goal)
                .put("checkedAt", System.currentTimeMillis())
                .put("baseline", baseline ?: JSONObject.NULL)
        }
        if (FirebaseAuth.getInstance().currentUser?.uid != uid ||
            prefs.contains("pending_$uid") || prefs.getString("baseline_$uid", null) != baseline ||
            practiceDay(System.currentTimeMillis()) != today
        ) error("Account or sync state changed during refresh")
        check(prefs.edit().putString(WIDGET_CLOUD_PREFIX + uid, cloud.toString()).commit()) {
            "Could not save widget cloud statistics"
        }
    }

    companion object {
        private const val PERIODIC_JOB = 17401
        private const val REFRESH_JOB = 17402

        fun cancelLegacyPeriodic(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            scheduler.cancel(PERIODIC_JOB)
        }

        fun request(context: Context): Boolean {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            val service = ComponentName(context, WidgetCloudRefresh::class.java)
            if (scheduler.getPendingJob(REFRESH_JOB) != null) return true
            if (scheduler.schedule(JobInfo.Builder(REFRESH_JOB, service)
                    .setMinimumLatency(0).build()) != JobScheduler.RESULT_SUCCESS) {
                Log.e("CycleWidget", "Could not schedule widget cloud refresh")
                return false
            }
            return true
        }

        fun cancel(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            scheduler.cancel(PERIODIC_JOB)
            scheduler.cancel(REFRESH_JOB)
        }
    }
}
