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
import androidx.compose.foundation.shape.CircleShape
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
        TopBar("Train", area = Area.TRAIN) {
            Row {
                IconBtn(Icons.chat, "Ask the coach") { v.nav.go(Route.Thread(Area.TRAIN)) }
                IconBtn(Icons.history, "History") { v.nav.go(Route.History) }
            }
        }
        if (w == null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                when {
                    run != null -> StepsCard("Planning session $number", run, colors.train, "Planned from your log. Takes a minute or two.", onStop = { Tasks.stop(Tasks.WORKOUT) }, area = Area.TRAIN)
                    error != null -> FailCard(v, Tasks.WORKOUT, "Couldn't plan session $number")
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
    var logging by rememberSaveable(w.id) { mutableIntStateOf(-1) }
    fun next(after: Int) = w.exercises.withIndex().indexOfFirst { (j, x) -> j != after && !x.done }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        T("Session ${w.number}", Type.display, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        Gap(6.dp)
        T(listOf(w.name, w.focus, if (w.minutes > 0) "about ${w.minutes} min" else "").filter { it.isNotBlank() }.joinToString(" · "), Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp))
        if (w.note.isNotBlank()) {
            Gap(6.dp)
            T(w.note, Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp))
        }
        Gap(14.dp)
        // Three panels: what is done, the one in hand, and what is still to come.
        val rows = w.exercises.withIndex().filter { it.index != open }
        val done = rows.filter { it.value.done }
        val coming = rows.filter { !it.value.done }
        if (done.isNotEmpty()) {
            Block(padding = PaddingValues(vertical = 6.dp)) { done.forEach { (i, e) -> ClosedExercise(i, e) { open = i } } }
            Gap(12.dp)
        }
        w.exercises.getOrNull(open)?.let { e ->
            OpenExercise(open, w.exercises.size, e,
                onDone = { v.act.setDone(w.id, open, true); open = next(open) },
                onUndo = { v.act.setDone(w.id, open, false) },
                onLog = { logging = open })
            Gap(12.dp)
        }
        if (coming.isNotEmpty()) Block(padding = PaddingValues(vertical = 6.dp)) { coming.forEach { (i, e) -> ClosedExercise(i, e) { open = i } } }
        Gap(8.dp)
    }
    w.exercises.getOrNull(logging)?.let { e ->
        val index = logging
        LogSheet(e, onClose = { logging = -1 }) { text ->
            v.act.setActual(w.id, index, text)
            v.act.setDone(w.id, index, true)
            logging = -1
            if (open == index) open = next(index)
        }
    }
}

@Composable
private fun NumberBox(index: Int, done: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(22.dp).clip(shape).background(if (done) colors.train.main else androidx.compose.ui.graphics.Color.Transparent).border(1.5.dp, if (done) colors.train.main else colors.ink2, shape), Alignment.Center) {
        if (done) Icon(Icons.check, "Done", Modifier.size(15.dp), colors.onArea) else T("${index + 1}", Type.tab, colors.ink2)
    }
}

@Composable
private fun ClosedExercise(index: Int, e: Exercise, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        NumberBox(index, e.done)
        Gap(12.dp)
        Column(Modifier.weight(1f)) {
            T(e.name, Type.bodyL, maxLines = 1)
            when {
                e.done && e.actual.isNotBlank() -> T("${e.target} · logged ${e.actual}", Type.monoSmall, colors.train.onSoft, maxLines = 1)
                e.done -> T("${e.target} · as planned", Type.monoSmall, colors.ink2, maxLines = 1)
                else -> T(if (e.rest.isBlank() || e.rest == "-") e.target else "${e.target} · rest ${e.rest}", Type.monoSmall, colors.ink2, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Box(Modifier.clip(CircleShape).background(colors.train.soft).padding(horizontal = 10.dp, vertical = 5.dp)) { T(text, Type.monoSmall, colors.train.onSoft) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenExercise(index: Int, count: Int, e: Exercise, onDone: () -> Unit, onUndo: () -> Unit, onLog: () -> Unit) {
    Block {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("${index + 1} of $count", Type.monoSmall, colors.train.onSoft)
            Gap(10.dp)
            T(e.name, Type.titleL, modifier = Modifier.weight(1f))
        }
        if (e.photo.isNotEmpty()) {
            Gap(12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Start position" to 0, "Finish position" to 1).forEach { (label, frame) ->
                    Box(Modifier.weight(1f)) {
                        Photo(Pictures.exercise(e.photo, frame), "${e.name}, ${label.lowercase()}", ratio = 4f / 3f, radius = 16.dp)
                        Box(Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape).background(colors.snack.copy(alpha = 0.72f)).padding(horizontal = 8.dp, vertical = 3.dp)) { T(label, Type.tab, colors.onSnack) }
                    }
                }
            }
        }
        Gap(12.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(e.target)
            if (e.rest.isNotBlank() && e.rest != "-") Chip("rest ${e.rest}")
            if (e.actual.isNotBlank()) Chip("logged ${e.actual}")
        }
        if (e.cue.isNotBlank()) {
            Gap(12.dp)
            T(e.cue, Type.body, colors.ink)
        }
        Gap(14.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (e.done) Outlined("Not done", onUndo) else Filled("Done", colors.train.main, onDone, icon = Icons.check)
            Gap(8.dp)
            Plain("Log something different", colors.train.onSoft, onLog)
        }
    }
}

/** What was really done, when it was not what the plan said. Saving it marks the exercise done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogSheet(e: Exercise, onClose: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(e.actual) }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = colors.bg, contentColor = colors.ink, scrimColor = colors.scrim, shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            T("Log something different", Type.titleL)
            Gap(4.dp)
            T("${e.name} · planned ${e.target}", Type.monoSmall, colors.ink2)
            Gap(16.dp)
            T("What you did", Type.small.copy(fontWeight = Type.label.fontWeight))
            Gap(8.dp)
            Field(text, { text = it }, "10, 10, 7 at 30 kg. Or 30 min, 5 intervals", Modifier.fillMaxWidth(), lines = 3, style = Type.mono)
            Gap(8.dp)
            T("Write it the way you would say it. The next session is planned from this.", Type.small, colors.ink2)
            Gap(16.dp)
            Filled("Save and mark done", colors.train.main, { onSave(text.trim()) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank(), height = 52.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinishSheet(w: Workout, onClose: () -> Unit, onFinish: (Int, String) -> Unit) {
    var effort by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = colors.bg, contentColor = colors.ink, scrimColor = colors.scrim, shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            T("Finish session ${w.number}", Type.titleL)
            Gap(4.dp)
            val different = w.exercises.count { it.actual.isNotBlank() }
            T("${w.doneCount} of ${w.exercises.size} done" + if (different > 0) " · $different logged differently from plan" else "", Type.body, colors.ink2)
            Gap(20.dp)
            T("How hard was it?", Type.label)
            Gap(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { n ->
                    val on = n == effort
                    val shape = RoundedCornerShape(16.dp)
                    Box(Modifier.weight(1f).height(52.dp).clip(shape).background(if (on) colors.train.main else colors.surface).border(1.dp, if (on) colors.train.main else colors.outline, shape).clickable(role = Role.RadioButton) { effort = n }, Alignment.Center) {
                        T("$n", Type.titleL, if (on) colors.onArea else colors.ink)
                    }
                }
            }
            Row(Modifier.padding(top = 6.dp)) {
                T("Easy", Type.small, colors.ink2, Modifier.weight(1f))
                T("Nothing left", Type.small, colors.ink2, align = TextAlign.End)
            }
            Gap(18.dp)
            T("Note (optional)", Type.label)
            Gap(8.dp)
            Field(note, { note = it }, "Anything the next plan should know: knee, breathing, too easy", Modifier.fillMaxWidth(), lines = 3)
            Gap(18.dp)
            Filled("Finish and plan session ${w.number + 1}", colors.train.main, { onFinish(effort, note) }, Modifier.fillMaxWidth(), enabled = effort > 0, height = 52.dp)
            Gap(8.dp)
            T("Session ${w.number + 1} is planned from this log. Takes a minute or two.", Type.small, colors.ink2, Modifier.fillMaxWidth(), align = TextAlign.Center)
        }
    }
}

@Composable
fun HistoryScreen(v: View) {
    val done = v.s.workouts.filter { it.finished }.reversed()
    Column(Modifier.fillMaxSize()) {
        TopBar("History", onBack = { v.nav.back() }, area = Area.TRAIN)
        if (done.isEmpty()) {
            Empty(Area.TRAIN, Icons.history, "No finished sessions yet", "Finish a session and it is kept here with what you logged. The next plan is built from it.")
            return@Column
        }
        T("Sessions in the order you did them", Type.small, colors.ink2, Modifier.padding(start = 20.dp, bottom = 10.dp))
        Column(Modifier.weight(1f, fill = false).padding(horizontal = 16.dp).padding(bottom = 16.dp).glass(RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            done.forEach { w ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    T("${w.number}", Type.headline, modifier = Modifier.width(44.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(w.name, Type.label, modifier = Modifier.weight(1f), maxLines = 1)
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                (1..5).forEach { n ->
                                    Box(Modifier.width(4.dp).height((3 + n * 2).dp).clip(CircleShape).background(if (n <= w.effort) colors.train.main else colors.surface3))
                                }
                            }
                        }
                        T("${w.doneCount} of ${w.exercises.size} done" + if (w.minutes > 0) " · ${w.minutes} min planned" else "", Type.small, colors.ink2)
                        if (w.comment.isNotBlank()) T(w.comment, Type.body, colors.ink, Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}
