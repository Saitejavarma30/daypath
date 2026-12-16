package app.daypath.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.daypath.Route
import app.daypath.Tasks
import app.daypath.View
import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.data.JobStatus
import app.daypath.data.Pictures

@Composable
fun HomeScreen(v: View) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Presence(PresenceState.Idle, Area.MAIN, 32.dp)
            Gap(10.dp)
            T("Daypath", Type.titleL, modifier = Modifier.weight(1f))
            val open = v.s.todos.count { !it.done }
            Box {
                IconBtn(Icons.todo, if (open == 0) "To do" else "To do, $open open") { v.nav.go(Route.Todos) }
                // A dot says there is something open, without a number to read.
                if (open > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 8.dp).size(8.dp).clip(CircleShape).background(colors.train.main))
            }
            IconBtn(Icons.tracker, "Tracker") { v.nav.go(Route.Tracker) }
            IconBtn(Icons.settings, "Settings") { v.nav.go(Route.Settings) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            T("Up next", Type.display, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 14.dp))
            if (!rememberOnline()) {
                OfflineNote("You're offline. What is ready still works. New sets, sessions and searches wait until you are back.")
                Gap(12.dp)
            }
            ReadBlock(v)
            Gap(12.dp)
            TrainBlock(v)
            Gap(12.dp)
            JobsBlock(v)
            Gap(8.dp)
        }
    }
}

@Composable
private fun BlockHead(area: Area, status: Status) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AreaDot(area)
        Gap(8.dp)
        T(area.title, Type.label, modifier = Modifier.weight(1f))
        StatusChip(status, colors.tone(area), area = area)
    }
    Gap(10.dp)
}

/** The working and failed halves are the same for all three areas. Returns true when it drew one. */
@Composable
private fun WorkingOrFailed(v: View, area: Area, task: String, working: String, failed: String, hasContent: Boolean, retry: () -> Unit): Boolean {
    val run = v.running[task]
    val error = v.errors[task]
    val tone = colors.tone(area)
    if (run != null && !hasContent) {
        BlockHead(area, Status.WORKING)
        T(working, Type.title)
        Gap(4.dp)
        Steps(null, run, tone, area, footer = "You can close the app. This carries on.")
        return true
    }
    if (error != null && !hasContent) {
        BlockHead(area, Status.FAILED)
        T(failed, Type.title)
        Gap(4.dp)
        val backup = v.backups[task]
        T(error + if (backup != null) " \"${backup.second}\" is from another company. It is used only if you say so." else "", Type.small, colors.ink2)
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (backup != null) Filled("Retry with ${backup.second}", colors.ink, { v.act.retryWith(task, backup.first) }, ink = colors.onInk, icon = Icons.retry)
            else Tonal("Retry", Tone(colors.error, colors.errorSoft, colors.onErrorSoft), retry, icon = Icons.retry)
            Gap(8.dp)
            Plain("Check keys", colors.error, { v.nav.go(Route.Settings) })
        }
        return true
    }
    return false
}

@Composable
private fun ReadBlock(v: View) = Block {
    val shelf = v.s.shelf
    if (WorkingOrFailed(v, Area.READ, Tasks.READING, "Writing your reading sets", "Couldn't write your sets", shelf.isNotEmpty()) { v.act.fillShelf() }) return@Block
    if (shelf.isEmpty()) {
        BlockHead(Area.READ, Status.NOTHING)
        T("Nothing on the shelf", Type.title)
        Gap(12.dp)
        Filled("Write ${AppState.SHELF_SIZE} sets", colors.ink, { v.act.fillShelf() }, ink = colors.onInk)
        return@Block
    }
    val set = shelf.firstOrNull { it.started } ?: shelf.first()
    BlockHead(Area.READ, if (v.running[Tasks.READING] != null) Status.WORKING else Status.READY)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T("${shelf.size} sets on your shelf · ${set.cards.size} cards · ${set.minutes} min", Type.small, colors.ink2, maxLines = 1)
            Gap(2.dp)
            T(set.title, Type.headline.copy(fontSize = Type.listSerif.fontSize * 1.15f), maxLines = 3)
        }
        val picture = set.cards.firstOrNull { it.image.isNotEmpty() }?.image.orEmpty()
        if (picture.isNotEmpty()) {
            Gap(12.dp)
            Photo(picture, "", Modifier.width(76.dp), ratio = 1f, radius = 12.dp)
        }
    }
    Gap(12.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Filled(if (set.started) "Continue at card ${set.cards.indexOfFirst { !it.seen }.coerceAtLeast(0) + 1}" else "Start this set", colors.ink, { v.nav.tab(1); v.nav.go(Route.Reader(set.id)) }, ink = colors.onInk)
        Gap(8.dp)
        Plain("See all ${shelf.size}", colors.ink, { v.nav.tab(1) })
    }
}

@Composable
private fun TrainBlock(v: View) = Block {
    val w = v.s.workouts.firstOrNull { !it.finished }
    val number = (v.s.workouts.maxOfOrNull { it.number } ?: 0) + 1
    if (WorkingOrFailed(v, Area.TRAIN, Tasks.WORKOUT, "Planning session $number", "Couldn't plan session $number", w != null) { v.act.planNextWorkout() }) return@Block
    if (w == null) {
        BlockHead(Area.TRAIN, Status.NOTHING)
        T("No session waiting", Type.title)
        Gap(12.dp)
        Tonal("Plan session $number", colors.train, { v.act.planNextWorkout() })
        return@Block
    }
    BlockHead(Area.TRAIN, Status.READY)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            T("Session ${w.number} · ${w.name}", Type.title, maxLines = 2)
            Gap(2.dp)
            val length = if (w.minutes > 0) " · about ${w.minutes} min" else ""
            T(if (w.doneCount > 0) "${w.doneCount} of ${w.exercises.size} done$length" else "${w.exercises.size} blocks$length", Type.small, colors.ink2)
        }
        val photo = w.exercises.firstOrNull { !it.done && it.photo.isNotEmpty() }?.photo.orEmpty()
        if (photo.isNotEmpty()) {
            Gap(12.dp)
            Photo(Pictures.exercise(photo, 0), "", Modifier.width(76.dp), ratio = 1f, radius = 12.dp)
        }
    }
    Gap(12.dp)
    Tonal(if (w.doneCount > 0) "Continue session" else "Open session", colors.train, { v.nav.tab(2) })
}

@Composable
private fun JobsBlock(v: View) = Block {
    val new = v.s.jobs.filter { it.status == JobStatus.NEW }
    val run = v.running[Tasks.JOBS]
    if (WorkingOrFailed(v, Area.JOBS, Tasks.JOBS, "Searching the job portals", "The job search failed", new.isNotEmpty()) { v.act.searchJobs() }) return@Block
    if (new.isEmpty()) {
        BlockHead(Area.JOBS, Status.NOTHING)
        T(if (v.s.lastJobSearchAt == 0L) "No openings yet" else "Nothing new since the last search", Type.title)
        Gap(4.dp)
        T("Looking for ${v.s.profile.jobTitles}. ${v.s.profile.jobLocations}. Tell the chat to change it.", Type.small, colors.ink2)
        Gap(12.dp)
        Filled("Search now", colors.jobs.main, { v.act.searchJobs() }, icon = Icons.search)
        return@Block
    }
    BlockHead(Area.JOBS, if (run != null) Status.WORKING else Status.READY)
    T(if (new.size == 1) "1 new opening" else "${new.size} new openings", Type.title)
    Gap(2.dp)
    T("${new.first().title}, ${new.first().company}", Type.small, colors.ink3, maxLines = 1)
    if (run != null) {
        Gap(10.dp)
        Bar(null, colors.jobs.main)
        Gap(8.dp)
        T(run.current + ". The current list stays until the new one is ready.", Type.small, colors.ink2)
    }
    Gap(12.dp)
    Tonal("See ${new.size} new", colors.jobs, { v.nav.tab(3) })
}
