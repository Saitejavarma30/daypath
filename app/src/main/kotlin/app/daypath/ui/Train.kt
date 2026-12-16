package app.daypath.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daypath.Route
import app.daypath.Tasks
import app.daypath.View
import app.daypath.data.Area
import app.daypath.data.Exercise
import app.daypath.data.Pictures
import app.daypath.data.Workout

@Composable
fun TrainScreen(v: View) {
    val w = v.s.workouts.firstOrNull { !it.finished }
    val run = v.running[Tasks.WORKOUT]
    val error = v.errors[Tasks.WORKOUT]
    val number = (v.s.workouts.maxOfOrNull { it.number } ?: 0) + 1
    var finishing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Train") {
            Row {
                IconBtn(Icons.chat, "Ask the coach") { v.nav.go(Route.Thread(Area.TRAIN)) }
                IconBtn(Icons.history, "History") { v.nav.go(Route.History) }
            }
        }
        if (w == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                when {
                    run != null -> StepsCard("Planning session $number", run, colors.train, "Planned from your log. Takes a minute or two.", onStop = { Tasks.stop(Tasks.WORKOUT) })
                    error != null -> FailCard("Couldn't plan session $number", error, { v.act.planNextWorkout() }, { v.nav.go(Route.Settings) })
                    else -> Empty(Area.TRAIN, Icons.train, "No session waiting", "Sessions follow one another in order, not by weekday. The next one is planned from what you logged.") {
                        Filled("Plan session $number", colors.train.main, { v.act.planNextWorkout() })
                    }
                }
            }
            return@Column
        }
        Session(v, w, Modifier.weight(1f))
        Outlined("Finish session", { finishing = true }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), height = 52.dp)
    }
    if (finishing && w != null) FinishSheet(w, onClose = { finishing = false }) { effort, note ->
        finishing = false
        v.act.finishWorkout(w.id, effort, note)
    }
}

@Composable
private fun Session(v: View, w: Workout, modifier: Modifier) {
    val firstOpen = w.exercises.indexOfFirst { !it.done }
    var open by rememberSaveable(w.id) { mutableIntStateOf(firstOpen) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            T("Session ${w.number}", Type.display)
            Gap(10.dp)
            T(w.name, Type.bodyL, colors.ink2, Modifier.padding(bottom = 6.dp).weight(1f), maxLines = 1)
        }
        Gap(10.dp)
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Bar(w.doneCount.toFloat() / w.exercises.size.coerceAtLeast(1), colors.train.main, Modifier.weight(1f))
            Gap(12.dp)
            T("${w.doneCount} of ${w.exercises.size} done", Type.small, colors.ink2)
        }
        if (w.note.isNotBlank()) {
            Gap(12.dp)
            T(w.note, Type.body, colors.ink2, Modifier.padding(horizontal = 4.dp))
        }
        Gap(12.dp)
        w.exercises.forEachIndexed { i, e ->
            if (i == open) OpenExercise(i, e, isNext = i == firstOpen,
                onDone = { v.act.setDone(w.id, i, true); open = w.exercises.withIndex().indexOfFirst { (j, x) -> j != i && !x.done } },
                onUndo = { v.act.setDone(w.id, i, false) },
                onLog = { v.act.setActual(w.id, i, it) })
            else ClosedExercise(i, e) { open = i }
        }
        Gap(8.dp)
    }
}

@Composable
private fun NumberBox(index: Int, done: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(32.dp).clip(shape).background(if (done) colors.train.main else colors.surface).border(1.dp, if (done) colors.train.main else colors.outline2, shape), Alignment.Center) {
        if (done) Icon(Icons.check, "Done", Modifier.size(18.dp), colors.onArea) else T("${index + 1}", Type.mono, colors.ink2)
    }
}

@Composable
private fun ClosedExercise(index: Int, e: Exercise, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        NumberBox(index, e.done)
        Gap(12.dp)
        Column(Modifier.weight(1f)) {
            T(e.name, Type.title, maxLines = 1)
            when {
                e.done && e.actual.isNotBlank() -> T("Logged ${e.actual} · planned ${e.target}", Type.small, colors.train.main, maxLines = 1)
                e.done -> T("${e.target} · as planned", Type.small, colors.ink3, maxLines = 1)
                else -> T(if (e.rest.isBlank() || e.rest == "-") e.target else "${e.target} · rest ${e.rest}", Type.mono, colors.ink3, maxLines = 1)
            }
        }
        if (e.photo.isNotEmpty() && !e.done) {
            Photo(Pictures.exercise(e.photo, 0), "", Modifier.width(44.dp), ratio = 1f, radius = 10.dp)
            Gap(4.dp)
        }
        Icon(Icons.chevron, null, Modifier.size(20.dp), colors.ink3)
    }
}

@Composable
private fun Chip(text: String, icon: ImageVector? = null, strong: Boolean = true) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).background(if (strong) colors.train.soft else colors.surface2).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(14.dp), colors.ink2)
            Gap(4.dp)
        }
        T(text, Type.mono, if (strong) colors.train.onSoft else colors.ink2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenExercise(index: Int, e: Exercise, isNext: Boolean, onDone: () -> Unit, onUndo: () -> Unit, onLog: (String) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    var noting by rememberSaveable(index) { mutableStateOf(e.actual.isNotBlank()) }
    Column(Modifier.padding(vertical = 6.dp).shadow(2.dp, shape).clip(shape).background(colors.surface).border(1.dp, colors.outline, shape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberBox(index, e.done)
            Gap(12.dp)
            T(e.name, Type.titleL, modifier = Modifier.weight(1f))
            if (isNext) T("NOW", Type.eyebrow, colors.train.main)
        }
        Gap(12.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(e.target)
            if (e.rest.isNotBlank() && e.rest != "-") Chip(e.rest, Icons.rest, strong = false)
        }
        if (e.photo.isNotEmpty()) {
            Gap(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Photo(Pictures.exercise(e.photo, 0), "${e.name}, start position", ratio = 4f / 3f, radius = 12.dp)
                    T("Start", Type.small, colors.ink3, Modifier.padding(top = 4.dp))
                }
                Column(Modifier.weight(1f)) {
                    Photo(Pictures.exercise(e.photo, 1), "${e.name}, end position", ratio = 4f / 3f, radius = 12.dp)
                    T("Finish", Type.small, colors.ink3, Modifier.padding(top = 4.dp))
                }
            }
        }
        if (e.cue.isNotBlank()) {
            Gap(12.dp)
            T(e.cue, Type.body, colors.ink2)
        }
        if (noting) {
            Gap(12.dp)
            var text by rememberSaveable(index) { mutableStateOf(e.actual) }
            Field(text, { text = it; onLog(it) }, "What you did, if different: 30 min, 5 intervals, 35 kg", Modifier.fillMaxWidth(), style = Type.body)
        }
        Gap(14.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (e.done) Outlined("Not done", onUndo) else Filled("Done", colors.train.main, onDone, icon = Icons.check)
            Gap(8.dp)
            if (!noting) Plain("Log something different", colors.train.main, { noting = true }, icon = Icons.note)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinishSheet(w: Workout, onClose: () -> Unit, onFinish: (Int, String) -> Unit) {
    var effort by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = colors.surface, contentColor = colors.ink, scrimColor = colors.scrim, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            T("Finish session ${w.number}", Type.headline)
            Gap(4.dp)
            val different = w.exercises.count { it.actual.isNotBlank() }
            T("${w.doneCount} of ${w.exercises.size} done" + if (different > 0) " · $different logged differently from plan" else "", Type.body, colors.ink2)
            Gap(20.dp)
            T("How hard was it?", Type.label)
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { n ->
                    val on = n == effort
                    val shape = RoundedCornerShape(14.dp)
                    Box(Modifier.weight(1f).height(56.dp).clip(shape).background(if (on) colors.train.main else colors.surface).border(1.dp, if (on) colors.train.main else colors.outline, shape).clickable(role = Role.RadioButton) { effort = n }, Alignment.Center) {
                        T("$n", Type.titleL, if (on) colors.onArea else colors.ink)
                    }
                }
            }
            Row(Modifier.padding(top = 6.dp)) {
                T("Easy", Type.small, colors.ink3, Modifier.weight(1f))
                T("Couldn't do more", Type.small, colors.ink3, align = TextAlign.End)
            }
            Gap(18.dp)
            T("Note (optional)", Type.label)
            Gap(8.dp)
            Field(note, { note = it }, "Anything the next plan should know: knee, breathing, too easy", Modifier.fillMaxWidth(), lines = 3)
            Gap(18.dp)
            Filled("Finish and plan session ${w.number + 1}", colors.train.main, { onFinish(effort, note) }, Modifier.fillMaxWidth(), enabled = effort > 0, height = 56.dp)
            Gap(8.dp)
            T("Session ${w.number + 1} is planned from this log. Takes a minute or two.", Type.small, colors.ink3, Modifier.fillMaxWidth(), align = TextAlign.Center)
        }
    }
}

@Composable
fun HistoryScreen(v: View) {
    val done = v.s.workouts.filter { it.finished }.reversed()
    Column(Modifier.fillMaxSize()) {
        TopBar("History", "Sessions in the order you did them", onBack = { v.nav.back() })
        if (done.isEmpty()) {
            Empty(Area.TRAIN, Icons.history, "No finished sessions yet", "Finish a session and it is kept here with what you logged. The next plan is built from it.")
            return@Column
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            items(done, key = { it.id }) { w ->
                Row(Modifier.padding(vertical = 14.dp)) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface2), Alignment.Center) { T("${w.number}", Type.headline) }
                    Gap(14.dp)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(w.name, Type.title, modifier = Modifier.weight(1f), maxLines = 1)
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                (1..5).forEach { n ->
                                    Box(Modifier.width(5.dp).height((4 + n * 3).dp).clip(RoundedCornerShape(2.dp)).background(if (n <= w.effort) colors.train.main else colors.surface3))
                                }
                            }
                        }
                        T("${w.doneCount} of ${w.exercises.size} done" + if (w.minutes > 0) " · ${w.minutes} min planned" else "", Type.small, colors.ink3)
                        if (w.comment.isNotBlank()) T(w.comment, Type.body, colors.ink2, Modifier.padding(top = 4.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
            }
        }
    }
}
