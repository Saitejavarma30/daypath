package app.daypath.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import app.daypath.Route
import app.daypath.Tasks
import app.daypath.View
import app.daypath.data.Area
import app.daypath.data.Job
import app.daypath.data.JobStatus

@Composable
fun JobsScreen(v: View) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val groups = listOf(JobStatus.NEW, JobStatus.SAVED, JobStatus.APPLIED).map { status -> v.s.jobs.filter { it.status == status } }
    val run = v.running[Tasks.JOBS]
    val error = v.errors[Tasks.JOBS]
    val online = rememberOnline()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                "Jobs",
                when {
                    run != null -> "Searching for new openings"
                    tab == 2 -> "What you've applied to"
                    else -> "US contract roles · posted in the last 3 days"
                },
                area = Area.JOBS,
            ) { IconBtn(Icons.chat, "Change what is searched") { v.nav.go(Route.Thread(Area.JOBS)) } }
            Gap(8.dp)
            CountTabs(listOf("New" to groups[0].size, "Saved" to groups[1].size, "Applied" to groups[2].size), tab, colors.jobs) { tab = it }
            val interviews = groups[2].count { it.interviewed }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!online) item("offline") { OfflineNote("You're offline. The list here still works. Searching waits until you are back.") }
                if (tab == 0 && v.s.jobsRemoved > 0 && run == null) item("removed") {
                    T(
                        if (v.s.jobsRemoved == 1) "1 unapplied opening older than 15 days was removed." else "${v.s.jobsRemoved} unapplied openings older than 15 days were removed.",
                        Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp),
                    )
                }
                if (run != null && tab == 0) item("run") {
                    StepsCard("Searching the portals", run, colors.jobs, "Your current list stays until the new one is ready.", onStop = { Tasks.stop(Tasks.JOBS) }, area = Area.JOBS)
                }
                if (error != null && run == null && tab == 0) item("error") { FailCard(v, Tasks.JOBS, "The search failed") }
                if (groups[tab].isEmpty() && !(tab == 0 && (run != null || error != null))) item("empty") {
                    when (tab) {
                        0 -> Empty(Area.JOBS, Icons.search, "No new openings", "Looking for ${v.s.profile.jobTitles}. ${v.s.profile.jobLocations}. Only postings from the last 3 days are listed. Tell the Jobs chat to change any of this.")
                        1 -> Empty(Area.JOBS, Icons.keep, "Nothing saved", "Tap the bookmark on an opening to keep it here while you decide.")
                        else -> Empty(Area.JOBS, Icons.applied, "Nothing marked applied", "When you apply somewhere, tap the applied mark on that opening. It moves here, where you can also mark the interview as given.") {
                            if (groups[0].isNotEmpty()) Tonal("See ${groups[0].size} new openings", colors.jobs, { tab = 0 })
                        }
                    }
                }
                if (tab == 2 && groups[2].isNotEmpty()) item("count") {
                    T("$interviews of ${groups[2].size} interviews given", Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp))
                }
                items(groups[tab], key = { it.id }) { job -> SwipeAway({ v.act.setJobStatus(job.id, JobStatus.HIDDEN) }) { JobCard(v, job) } }
                if (groups[tab].isNotEmpty()) item("note") {
                    T("Swipe an opening left to delete it. Ones you did not apply to or save go by themselves 15 days after they were found.", Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        if (run == null) {
            Filled("Search now", colors.jobs.main, { tab = 0; v.act.searchJobs() }, Modifier.align(Alignment.BottomEnd).padding(16.dp).shadow(6.dp, CircleShape), icon = Icons.search, height = 52.dp, enabled = online)
        }
    }
}

/** Swiping the card left deletes it. The red behind it says so before the finger lifts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeAway(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
        value == SwipeToDismissBoxValue.EndToStart
    })
    SwipeToDismissBox(
        state, enableDismissFromStartToEnd = false,
        backgroundContent = {
            val shape = RoundedCornerShape(24.dp)
            // Drawn only while the card is being pulled, so it never shows through the glass at rest.
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(Modifier.fillMaxSize().clip(shape).background(colors.errorSoft).padding(end = 22.dp), Alignment.CenterEnd) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.trash, null, Modifier.size(20.dp), colors.onErrorSoft)
                    Gap(4.dp)
                    T("Delete", Type.chip, colors.onErrorSoft)
                }
            }
        },
    ) { content() }
}

@Composable
private fun JobCard(v: View, job: Job) {
    val context = LocalContext.current
    Block(padding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)) {
        T(job.title, Type.title, modifier = Modifier.padding(end = 8.dp))
        Gap(2.dp)
        T(job.company, Type.body, colors.ink2)
        Gap(4.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.location, null, Modifier.size(14.dp), colors.ink2)
            Gap(4.dp)
            T(listOf(job.location, job.source, job.posted).filter { it.isNotBlank() }.joinToString(" · "), Type.small, colors.ink2, maxLines = 1)
        }
        job.fit.split("\n").map { it.trim().trimStart('-', '•', ' ') }.filter { it.isNotEmpty() }.forEach { line ->
            Row(Modifier.padding(top = 10.dp, end = 8.dp)) {
                Box(Modifier.padding(top = 7.dp).size(5.dp).clip(CircleShape).background(colors.jobs.main))
                Gap(10.dp)
                T(line, Type.body, colors.ink)
            }
        }
        if (job.status == JobStatus.APPLIED) {
            Gap(12.dp)
            Row(Modifier.fillMaxWidth().padding(end = 8.dp).height(48.dp).clip(CircleShape).background(colors.field).border(1.dp, colors.outline, CircleShape).padding(4.dp)) {
                listOf("Interview given" to true, "Not given yet" to false).forEach { (label, given) ->
                    val on = job.interviewed == given
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (on) colors.jobs.soft else Color.Transparent)
                            .clickable(role = Role.RadioButton) { v.act.setInterviewed(job.id, given) },
                        Alignment.Center,
                    ) { T(label, if (on) Type.label else Type.body, if (on) colors.jobs.onSoft else colors.ink2) }
                }
            }
        }
        Gap(2.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Plain("Open", colors.jobs.main, {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, icon = Icons.open)
            Fill()
            val saved = job.status == JobStatus.SAVED
            val applied = job.status == JobStatus.APPLIED
            IconBtn(if (saved) Icons.kept else Icons.keep, if (saved) "Remove from saved" else "Save", if (saved) colors.jobs.main else colors.ink) {
                v.act.setJobStatus(job.id, if (saved) JobStatus.NEW else JobStatus.SAVED)
            }
            IconBtn(Icons.applied, if (applied) "Not applied" else "Mark applied", if (applied) colors.jobs.main else colors.ink) {
                v.act.setJobStatus(job.id, if (applied) JobStatus.NEW else JobStatus.APPLIED)
            }
            IconBtn(Icons.trash, "Delete this opening") { v.act.setJobStatus(job.id, JobStatus.HIDDEN) }
        }
    }
}
