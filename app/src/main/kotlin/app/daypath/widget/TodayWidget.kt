package app.daypath.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.daypath.MainActivity
import app.daypath.R
import app.daypath.data.AppState
import app.daypath.data.JobStatus
import app.daypath.data.Store

/** Home screen widget: what is next in each of the three areas. Tapping a row opens that tab. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val state = Store.get(context).state.value
        ids.forEach { manager.updateAppWidget(it, render(context, state)) }
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context).state.value
            ids.forEach { manager.updateAppWidget(it, render(context, state)) }
        }

        fun lines(state: AppState): Triple<String, String, String> {
            val set = state.reading.firstOrNull { !it.finished }
            val read = when {
                set != null -> "${set.title} - ${set.unseen} of ${set.cards.size} cards left"
                !state.profile.readingReady -> "Add your subjects in the app"
                else -> "Next set not written yet"
            }
            val workout = state.workouts.firstOrNull { !it.finished }
            val train = when {
                workout != null -> "${workout.name} - ${workout.exercises.count { !it.done }} exercises to go"
                !state.profile.gymReady -> "Add your goal in the app"
                else -> "Next session not planned yet"
            }
            val new = state.jobs.count { it.status == JobStatus.NEW }
            val saved = state.jobs.count { it.status == JobStatus.SAVED }
            val jobs = when {
                !state.profile.jobsReady -> "Add the roles you want in the app"
                new == 0 && saved == 0 -> "Nothing new"
                else -> "$new new, $saved saved"
            }
            return Triple(read, train, jobs)
        }

        private fun render(context: Context, state: AppState): RemoteViews {
            val (read, train, jobs) = lines(state)
            return RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.read_line, read)
                setTextViewText(R.id.train_line, train)
                setTextViewText(R.id.jobs_line, jobs)
                setOnClickPendingIntent(R.id.read_row, open(context, 1))
                setOnClickPendingIntent(R.id.train_row, open(context, 2))
                setOnClickPendingIntent(R.id.jobs_row, open(context, 3))
            }
        }

        private fun open(context: Context, tab: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, tab, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
