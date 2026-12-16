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
import app.daypath.Tasks
import app.daypath.data.AppState
import app.daypath.data.JobStatus
import app.daypath.data.Store

/** Home screen widget: what is next in each of the three areas. Tapping a row opens that
 *  area; the arrow opens the chat. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val state = Store.get(context).state.value
        ids.forEach { manager.updateAppWidget(it, render(context, state)) }
    }

    /** One row of the widget: a heading and the line under it. */
    data class Line(val title: String, val detail: String)

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val state = Store.get(context).state.value
            ids.forEach { manager.updateAppWidget(it, render(context, state)) }
        }

        fun lines(state: AppState, working: Set<String> = emptySet(), failed: Set<String> = emptySet()): List<Line> {
            if (state.keys.isEmpty()) {
                val open = "Open the app to add a key"
                return listOf(Line("Reading", open), Line("Training", open), Line("Jobs", open))
            }
            val shelf = state.shelf
            val open = shelf.firstOrNull { it.started }
            val read = when {
                open != null -> Line(open.title, "${open.unseen} of ${open.cards.size} cards left · ${shelf.size} sets on the shelf")
                shelf.isNotEmpty() -> Line(if (shelf.size == 1) "1 set to read" else "${shelf.size} sets to read", shelf.first().title)
                Tasks.READING in working -> Line("Writing your reading sets", "A few minutes")
                Tasks.READING in failed -> Line("Couldn't write your sets", "Tap to see why")
                else -> Line("Nothing to read yet", "Tap to write the sets")
            }
            val w = state.workouts.firstOrNull { !it.finished }
            val nextSession = (state.workouts.maxOfOrNull { it.number } ?: 0) + 1
            val train = when {
                w != null -> Line("Session ${w.number} · ${w.name}", if (w.doneCount == 0) "${w.exercises.size} blocks" + (if (w.minutes > 0) " · about ${w.minutes} min" else "") else "${w.doneCount} of ${w.exercises.size} done")
                Tasks.WORKOUT in working -> Line("Planning session $nextSession", "A minute or two")
                Tasks.WORKOUT in failed -> Line("Couldn't plan session $nextSession", "Tap to see why")
                else -> Line("No session waiting", "Tap to plan the next one")
            }
            val new = state.jobs.filter { it.status == JobStatus.NEW }
            val jobs = when {
                new.isNotEmpty() -> Line(if (new.size == 1) "1 new opening" else "${new.size} new openings", "${new.first().title}, ${new.first().company}")
                Tasks.JOBS in working -> Line("Searching the job portals", "A few minutes")
                Tasks.JOBS in failed -> Line("The job search failed", "Tap to see why")
                else -> Line("No new openings", "Tap to search")
            }
            return listOf(read, train, jobs)
        }

        private fun render(context: Context, state: AppState): RemoteViews {
            val (read, train, jobs) = lines(state, Tasks.running.value.keys, Tasks.errors.value.keys)
            return RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.read_title, read.title)
                setTextViewText(R.id.read_line, read.detail)
                setTextViewText(R.id.train_title, train.title)
                setTextViewText(R.id.train_line, train.detail)
                setTextViewText(R.id.jobs_title, jobs.title)
                setTextViewText(R.id.jobs_line, jobs.detail)
                setOnClickPendingIntent(R.id.read_row, open(context, 1))
                setOnClickPendingIntent(R.id.train_row, open(context, 2))
                setOnClickPendingIntent(R.id.jobs_row, open(context, 3))
                setOnClickPendingIntent(R.id.ask, open(context, 4))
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
