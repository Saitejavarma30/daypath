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
    val sources = v.s.jobs.map { it.source }.filter { it.isNotBlank() }.distinct().take(3)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                "Jobs",
                when {
                    run != null -> "Searching now"
                    sources.isNotEmpty() -> "Last search: ${sources.joinToString(", ")}"
                    else -> "Looking for ${v.s.profile.jobTitles}"
                },
            ) { IconBtn(Icons.chat, "Change what is searched") { v.nav.go(Route.Thread(Area.JOBS)) } }
            CountTabs(listOf("New" to groups[0].size, "Saved" to groups[1].size, "Applied" to groups[2].size), tab, colors.jobs) { tab = it }
            val interviews = groups[2].count { it.interviewed }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (run != null && tab == 0) item("run") {
                    StepsCard("Searching", run, colors.jobs, "Your current list stays until the new one is ready.", onStop = { Tasks.stop(Tasks.JOBS) })
                }
                if (error != null && run == null && tab == 0) item("error") {
                    FailCard("The search failed", error, { v.act.searchJobs() }, { v.nav.go(Route.Settings) })
                }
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
                    T("$interviews of ${groups[2].size} interviews given", Type.small, colors.ink3, Modifier.padding(horizontal = 4.dp))
                }
                items(groups[tab], key = { it.id }) { job -> JobCard(v, job) }
                if (groups[tab].isNotEmpty()) item("note") {
                    T("Openings you did not apply to or save are removed 15 days after they were found.", Type.small, colors.ink3, Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        if (run == null) {
            Filled("Search now", colors.jobs.main, { tab = 0; v.act.searchJobs() }, Modifier.align(Alignment.BottomEnd).padding(16.dp).shadow(6.dp, RoundedCornerShape(18.dp)), icon = Icons.search, height = 56.dp)
        }
    }
}

@Composable
private fun JobCard(v: View, job: Job) {
    val context = LocalContext.current
    Block(radius = 18.dp) {
        T(job.title, Type.title)
        Gap(2.dp)
        T(job.company, Type.body, colors.ink2)
        Gap(4.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.location, null, Modifier.size(14.dp), colors.ink3)
            Gap(4.dp)
            T(listOf(job.location, job.source, job.posted).filter { it.isNotBlank() }.joinToString(" · "), Type.small, colors.ink3, maxLines = 1)
        }
        if (job.fit.isNotBlank()) {
            Gap(10.dp)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(colors.jobs.soft).padding(10.dp)) {
                T(job.fit, Type.body, colors.jobs.onSoft)
            }
        }
        Gap(4.dp)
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
        if (job.status == JobStatus.APPLIED) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Interview", Type.label, colors.ink2, Modifier.weight(1f).padding(start = 12.dp))
                if (job.interviewed) Tonal("Given", colors.jobs, { v.act.setInterviewed(job.id, false) }, icon = Icons.check)
                else Outlined("Not given yet", { v.act.setInterviewed(job.id, true) })
            }
        }
    }
}
