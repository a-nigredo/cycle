package dev.donte.panlin.cycle

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.Executors
import org.json.JSONObject

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        StatsWidgetProvider.requestCloudRefresh(context, goAsync())
    }
}

class StatsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        executor.execute {
            try {
                updateWidgets(context)
                scheduleNextDay(context)
                WidgetCloudRefresh.cancelLegacyPeriodic(context)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT_DAY || intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_LOCALE_CHANGED
        ) {
            val pending = goAsync()
            executor.execute {
                try {
                    updateWidgets(context)
                    scheduleNextDay(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    override fun onDisabled(context: Context) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(dayIntent(context))
        WidgetCloudRefresh.cancel(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle) {
        refresh(context)
    }

    companion object {
        private const val ACTION_NEXT_DAY = "dev.donte.panlin.cycle.STATS_WIDGET_NEXT_DAY"
        private val executor = Executors.newSingleThreadExecutor()

        internal fun requestCloudRefresh(context: Context, pending: BroadcastReceiver.PendingResult) {
            executor.execute {
                try {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    var requested = false
                    if (uid != null && widgetIds(context).isNotEmpty()) {
                        val prefs = practicePreferences(context)
                        prefs.edit().remove(WIDGET_ERROR_PREFIX + uid).apply()
                        requested = WidgetCloudRefresh.request(context)
                        if (!requested) prefs.edit().putBoolean(WIDGET_ERROR_PREFIX + uid, true).apply()
                    }
                    updateWidgets(context, requested)
                } finally {
                    pending.finish()
                }
            }
        }

        internal fun refresh(context: Context) {
            val app = context.applicationContext
            executor.execute { updateWidgets(app) }
        }

        internal fun refreshAfterSync(context: Context) {
            refresh(context)
        }

        private fun dayIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0, Intent(context, StatsWidgetProvider::class.java).setAction(ACTION_NEXT_DAY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun widgetIds(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StatsWidgetProvider::class.java))

        private fun scheduleNextDay(context: Context) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (widgetIds(context).isEmpty()) {
                alarms.cancel(dayIntent(context))
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC, nextWidgetDay(System.currentTimeMillis()), dayIntent(context))
            }
        }

        private fun updateWidgets(context: Context, refreshRequested: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = widgetIds(context)
            if (ids.isEmpty()) return
            for (id in ids) updateWidget(context, manager, id, refreshRequested)
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, id: Int, refreshRequested: Boolean) {
            val options = manager.getAppWidgetOptions(id)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            val layout = if (height in 1 until 250) R.layout.stats_widget_compact else R.layout.stats_widget
            val views = RemoteViews(context.packageName, layout)
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.stats_widget_root, openApp)
            val refresh = PendingIntent.getBroadcast(
                context, 0, Intent(context, WidgetRefreshReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.stats_widget_refresh, refresh)
            try {
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                views.setViewVisibility(R.id.stats_widget_refresh, if (uid == null) View.GONE else View.VISIBLE)
                val prefs = practicePreferences(context)
                val json = prefs.getString(practiceStorageKey(uid), null)
                val root = if (json == null) JSONObject() else JSONObject(json)
                val now = System.currentTimeMillis()
                fun localStats(value: JSONObject): StatsWidgetData {
                    val lifetime = value.optJSONObject("stats") ?: JSONObject()
                    return statsWidgetData(
                        decodeDailyPractice(value), decodeDailyGoal(value), now,
                        lifetime.optLong("lifetimeSeconds", 0), lifetime.optLong("lifetimeCycles", 0)
                    )
                }
                var stats = localStats(root)
                var status = context.getString(R.string.widget_signed_out)
                if (uid != null) {
                    val baseline = prefs.getString("baseline_$uid", null)
                    val pending = prefs.contains("pending_$uid")
                    val cloud = prefs.getString(WIDGET_CLOUD_PREFIX + uid, null)?.let(::JSONObject)
                    val valid = !pending && cloud != null && cloud.optString("day") == practiceDay(now) &&
                        (if (cloud.isNull("baseline")) null else cloud.getString("baseline")) == baseline
                    if (valid) {
                        val cloudStats = StatsWidgetData(
                            cloud.getLong("seconds"), cloud.getLong("cycles"), cloud.getInt("goalMinutes"),
                            cloud.getLong("lifetimeSeconds"), cloud.getLong("lifetimeCycles")
                        )
                        stats = mergeWidgetStats(stats, localStats(baseline?.let(::JSONObject) ?: JSONObject()), cloudStats)
                        status = context.getString(
                            R.string.widget_cloud_checked,
                            DateUtils.formatDateTime(context, cloud.getLong("checkedAt"),
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
                        )
                    } else {
                        status = context.getString(if (pending) R.string.widget_sync_needed else R.string.widget_cloud_pending)
                    }
                    if (!pending && prefs.getBoolean(WIDGET_ERROR_PREFIX + uid, false)) {
                        status = context.getString(R.string.widget_refresh_failed)
                    } else if (!pending && refreshRequested) {
                        status = context.getString(R.string.widget_refreshing)
                    }
                }
                views.setTextViewText(R.id.stats_widget_time, formatDuration(stats.seconds))
                views.setTextViewText(R.id.stats_widget_goal, context.getString(R.string.widget_goal, formatDuration(stats.goalMinutes * 60L), stats.progress))
                views.setTextViewText(R.id.stats_widget_cycles, context.getString(R.string.widget_cycles, stats.cycles))
                val lifetimeText = if (layout == R.layout.stats_widget) R.string.widget_lifetime_value else R.string.widget_lifetime
                views.setTextViewText(R.id.stats_widget_lifetime, context.getString(lifetimeText, formatDuration(stats.lifetimeSeconds), stats.lifetimeCycles))
                views.setTextViewText(R.id.stats_widget_status, status)
                views.setProgressBar(R.id.stats_widget_progress, 100, stats.progress, false)
                views.setViewVisibility(R.id.stats_widget_details, View.VISIBLE)
            } catch (error: Exception) {
                Log.e("CycleWidget", "Could not load practice statistics", error)
                views.setTextViewText(R.id.stats_widget_time, context.getString(R.string.widget_error))
                views.setViewVisibility(R.id.stats_widget_details, View.GONE)
            }
            manager.updateAppWidget(id, views)
        }
    }
}
