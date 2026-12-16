package app.daypath.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.daypath.App
import app.daypath.ai.AssistantError
import app.daypath.widget.TodayWidget
import java.util.concurrent.TimeUnit

/** Twice a day, when there is a connection: look for new jobs and make sure the next
 *  reading set and gym session are ready. It never replaces unfinished work. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as App
        val state = app.store.state.value
        if (!state.backgroundRefresh || state.keys.isEmpty()) return Result.success()
        val profile = state.profile
        try {
            val sinceSearch = System.currentTimeMillis() - state.lastJobSearchAt
            if (profile.jobsReady && sinceSearch > TimeUnit.HOURS.toMillis(10)) app.planner.searchJobs()
            if (profile.readingReady && state.reading.none { !it.finished }) app.planner.writeNextReadingSet()
            if (profile.gymReady && state.workouts.none { !it.finished }) app.planner.planNextWorkout()
        } catch (e: AssistantError) {
            // Out of budget, offline or declined: leave it for the next run or for the user.
        } catch (e: Exception) {
            return Result.retry()
        }
        TodayWidget.refresh(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "refresh"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
