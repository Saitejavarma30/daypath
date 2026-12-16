package app.daypath.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.daypath.Actions
import app.daypath.Tasks
import app.daypath.data.AppState
import app.daypath.data.Job
import app.daypath.data.JobStatus
import app.daypath.data.Workout

@Composable
fun TrainScreen(
    state: AppState,
    busy: Set<String>,
    errors: Map<String, String>,
    actions: Actions,
    openSettings: () -> Unit,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    val done = state.workouts.filter { it.finished }.reversed()
    Column(Modifier.fillMaxSize()) {
        Choices(listOf("Current", "History (${done.size})"), view, Modifier.padding(horizontal = 16.dp)) { view = it }
        Rule()
        if (view == 1) {
            LazyColumn(contentPadding = screenPadding) {
                if (done.isEmpty()) item { Muted("Finished sessions are listed here with what you logged.") }
                items(done, key = { it.id }) { w ->
                    Muted("Session ${w.number}, ${ago(w.finishedAt)}, effort ${w.effort} of 5")
                    Text(w.name, style = MaterialTheme.typography.titleMedium)
                    Gap(6)
                    w.exercises.forEach { e ->
                        val result = when {
                            !e.done -> "skipped"
                            e.actual.isNotBlank() -> e.actual
                            else -> e.target
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(e.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Muted(result)
                        }
                    }
                    if (w.comment.isNotBlank()) {
                        Gap(6)
                        Muted("Note: ${w.comment}")
                    }
                    Gap(12)
                    Rule()
                    Gap(12)
                }
            }
            return@Column
        }
        val workout = state.workouts.firstOrNull { !it.finished }
        when {
            workout != null -> WorkoutSheet(workout, actions)
            !state.profile.gymReady -> Column(Modifier.padding(screenPadding)) {
                Text("Add your training goal first", style = MaterialTheme.typography.headlineSmall)
                Gap(8)
                Muted("Say what you are training for and what equipment you have in Settings.")
                Gap(16)
                MainButton("Open settings", onClick = openSettings)
            }
            else -> {
                var request by rememberSaveable { mutableStateOf("") }
                val number = (state.workouts.maxOfOrNull { it.number } ?: 0) + 1
                Column(Modifier.padding(screenPadding)) {
                    Text("Session $number", style = MaterialTheme.typography.headlineSmall)
                    Gap(8)
                    if (Tasks.WORKOUT in busy) {
                        Working("Planning it from your last sessions. This takes about a minute.")
                    } else {
                        Muted(
                            state.workouts.lastOrNull()?.let { "Follows on from ${it.name}." }
                                ?: "The first session finds your working weights.",
                        )
                        Gap(16)
                        Field(request, { request = it }, "Anything to change this time", help = "Optional. For example: short on time, sore shoulder.")
                        Gap(12)
                        MainButton("Plan session $number") { actions.planNextWorkout(request) }
                    }
                    ErrorLine(errors[Tasks.WORKOUT])
                }
            }
        }
    }
}

@Composable
private fun WorkoutSheet(workout: Workout, actions: Actions) {
    var effort by rememberSaveable(workout.id) { mutableIntStateOf(3) }
    var comment by rememberSaveable(workout.id) { mutableStateOf("") }
    LazyColumn(contentPadding = screenPadding) {
        item {
            Label("Session ${workout.number}  /  ${workout.focus}")
            Gap(4)
            Text(workout.name, style = MaterialTheme.typography.headlineSmall)
            if (workout.note.isNotBlank()) {
                Gap(6)
                Muted(workout.note)
            }
            Gap(14)
            Rule()
        }
        itemsIndexed(workout.exercises) { i, e ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Top) {
                Checkbox(checked = e.done, onCheckedChange = { actions.toggleExercise(workout.id, i) })
                Column(Modifier.weight(1f).padding(top = 10.dp)) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        e.target + if (e.rest.isNotBlank()) ", rest ${e.rest}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (e.cue.isNotBlank()) Muted(e.cue)
                    if (e.done) {
                        Gap(6)
                        Field(e.actual, { actions.setActual(workout.id, i, it) }, "What you did, if different", help = "For example: 3 x 7 at 42.5 kg")
                    }
                }
            }
            Gap(10)
            Rule()
        }
        item {
            Gap(18)
            Text("How hard was it", style = MaterialTheme.typography.titleMedium)
            Gap(2)
            Muted("1 is easy, 5 is everything you had. The next session is set from this.")
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { n -> LineButton("$n", selected = effort == n) { effort = n } }
            }
            Gap(12)
            Field(comment, { comment = it }, "Note for next time", lines = 2, help = "Optional. Pain, energy, anything to adjust.")
            Gap(12)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MainButton("Finish session", enabled = workout.exercises.any { it.done }) {
                    actions.finishWorkout(workout.id, effort, comment)
                }
                Spacer(Modifier.weight(1f))
                PlainButton("Plan a different one") { actions.discardWorkout(workout.id) }
            }
            Gap(24)
        }
    }
}

@Composable
fun JobsScreen(
    state: AppState,
    busy: Set<String>,
    errors: Map<String, String>,
    actions: Actions,
    openSettings: () -> Unit,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    val statuses = listOf(JobStatus.NEW, JobStatus.SAVED, JobStatus.APPLIED)
    val counts = statuses.map { status -> state.jobs.count { it.status == status } }
    val shown = state.jobs.filter { it.status == statuses[view] }
    Column(Modifier.fillMaxSize()) {
        Choices(
            listOf("New (${counts[0]})", "Saved (${counts[1]})", "Applied (${counts[2]})"),
            view,
            Modifier.padding(horizontal = 16.dp),
        ) { view = it }
        Rule()
        if (!state.profile.jobsReady) {
            Column(Modifier.padding(screenPadding)) {
                Text("Add the roles you want first", style = MaterialTheme.typography.headlineSmall)
                Gap(8)
                Muted("Set job titles, locations and the portals to check in Settings.")
                Gap(16)
                MainButton("Open settings", onClick = openSettings)
            }
            return@Column
        }
        LazyColumn(contentPadding = screenPadding) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (Tasks.JOBS in busy) {
                        Muted("Searching the portals. This can take a few minutes.", Modifier.weight(1f))
                    } else {
                        Muted("Last searched ${ago(state.lastJobSearchAt)}.", Modifier.weight(1f))
                        LineButton("Search now") { actions.searchJobs() }
                    }
                }
                ErrorLine(errors[Tasks.JOBS])
                Gap(12)
                Rule()
            }
            if (shown.isEmpty()) item {
                Gap(14)
                Muted(
                    when (view) {
                        0 -> "No new openings. A search also runs in the background twice a day."
                        1 -> "Openings you save are kept here."
                        else -> "Openings you mark as applied are kept here."
                    },
                )
            }
            items(shown, key = { it.id }) { job -> JobRow(job, actions) }
        }
    }
}

@Composable
private fun JobRow(job: Job, actions: Actions) {
    val context = LocalContext.current
    fun open() {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.url))) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Column(Modifier.fillMaxWidth().clickable { open() }) {
            Text(job.title, style = MaterialTheme.typography.titleMedium)
            Text(
                listOf(job.company, job.location).filter { it.isNotBlank() }.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (job.fit.isNotBlank()) {
                Gap(4)
                Muted(job.fit)
            }
            Gap(4)
            Muted(listOf(job.source, job.posted, "found ${ago(job.foundAt)}").filter { it.isNotBlank() }.joinToString("  /  "))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PlainButton("Open") { open() }
            if (job.status != JobStatus.SAVED) PlainButton("Save") { actions.setJobStatus(job.id, JobStatus.SAVED) }
            if (job.status != JobStatus.APPLIED) PlainButton("Applied") { actions.setJobStatus(job.id, JobStatus.APPLIED) }
            PlainButton("Hide") { actions.setJobStatus(job.id, JobStatus.HIDDEN) }
        }
        Rule()
    }
}

@Composable
fun AskScreen(state: AppState, busy: Set<String>, errors: Map<String, String>, actions: Actions) {
    var draft by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val working = Tasks.ASK in busy
    LaunchedEffect(state.chat.size, working) {
        if (state.chat.isNotEmpty()) list.animateScrollToItem(state.chat.size)
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = screenPadding) {
            if (state.chat.isEmpty()) item {
                Text("Ask about your plan", style = MaterialTheme.typography.headlineSmall)
                Gap(8)
                Muted("The answer is written with your current reading set, gym session and job list in view. For example: explain the third card again, swap squats for something easier on the knees, or which saved job should I apply to first.")
            }
            items(state.chat.size) { i ->
                val turn = state.chat[i]
                Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                    Label(if (turn.fromUser) "You" else "Daypath")
                    Gap(4)
                    Text(
                        turn.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (turn.fromUser) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
            item {
                if (working) Working("Thinking it over.")
                ErrorLine(errors[Tasks.ASK])
            }
        }
        Rule()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Field(draft, { draft = it }, "Question", Modifier.weight(1f), lines = 1)
            MainButton("Send", enabled = draft.isNotBlank() && !working) {
                actions.ask(draft)
                draft = ""
            }
        }
        if (state.chat.isNotEmpty() && !working) {
            PlainButton("Clear conversation", Modifier.padding(horizontal = 12.dp)) { actions.clearChat() }
        }
    }
}
