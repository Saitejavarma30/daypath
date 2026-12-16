package app.daypath.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.daypath.Actions
import app.daypath.Route
import app.daypath.Tasks
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import app.daypath.View
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import app.daypath.data.Daily
import app.daypath.data.Area
import app.daypath.data.Todo
import java.util.concurrent.TimeUnit

private fun ago(at: Long): String {
    val days = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - at).coerceAtLeast(0))
    return when (days) { 0L -> "today"; 1L -> "yesterday"; else -> "$days days ago" }
}

@Composable
private fun Section(title: String, note: String = "", action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        T(title, Type.small.copy(fontWeight = Type.label.fontWeight))
        if (note.isNotEmpty()) T(" · $note", Type.small, colors.ink2)
        Fill()
        action?.invoke()
    }
}

/** A small glass dialog that asks for a few short answers. */
@Composable
private fun AskDialog(title: String, action: String, onClose: () -> Unit, onDone: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onClose) {
        Column(Modifier.clip(RoundedCornerShape(28.dp)).background(colors.bg).border(1.dp, colors.outline, RoundedCornerShape(28.dp)).padding(20.dp)) {
            T(title, Type.titleL)
            Gap(14.dp)
            content()
            Gap(16.dp)
            Row {
                Fill()
                Plain("Cancel", colors.ink, onClose)
                Gap(8.dp)
                Filled(action, colors.ink, onDone, ink = colors.onInk)
            }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.height(36.dp).clip(CircleShape).background(if (on) colors.ink else colors.surface).border(1.dp, if (on) colors.ink else colors.outline, CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp), Alignment.Center) {
        T(text, Type.chip, if (on) colors.onInk else colors.ink)
    }
}

// ---- to-do ----

@Composable
fun TodosScreen(v: View) {
    var made by rememberSaveable { mutableStateOf("") }
    val lists = (listOf(Actions.DEFAULT_LIST) + v.s.todos.map { it.list } + made).filter { it.isNotEmpty() }.distinct()
    var list by rememberSaveable { mutableStateOf(Actions.DEFAULT_LIST) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val open = v.s.todos.filter { !it.done }
    val done = v.s.todos.filter { it.done }.sortedByDescending { it.doneAt }
    Column(Modifier.fillMaxSize()) {
        TopBar("To do", if (open.isEmpty()) "Nothing open" else "${open.size} open", onBack = { v.nav.back() })
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            lists.forEach { name -> Chip(name, name == list) { list = name } }
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surface).border(1.dp, colors.outline, CircleShape).clickable(onClickLabel = "New list") { naming = true }, Alignment.Center) {
                Icon(Icons.plus, "New list", Modifier.size(18.dp), colors.ink)
            }
        }
        if (v.s.todos.isEmpty()) {
            Empty(Area.MAIN, Icons.todo, "Nothing to do yet", "Type below, or tap the microphone and say it. In any chat you can also say \"add milk to shopping\" and it lands here.", Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                open.groupBy { it.list }.forEach { (name, items) ->
                    item("list-$name") {
                        Block(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                            Section(name, if (items.size == 1) "1 open" else "${items.size} open")
                            items.forEach { TodoRow(v, it) }
                        }
                    }
                }
                if (done.isNotEmpty()) item("done") {
                    Block(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                        Section("Done") { Plain("Clear", colors.ink, { v.act.clearDoneTodos() }) }
                        done.forEach { TodoRow(v, it) }
                    }
                }
            }
        }
        AskBar("Add to $list") { text -> v.act.addTodo(list, text) }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AskDialog("New list", "Make list", { naming = false }, {
            if (name.isNotBlank()) { made = name.trim(); list = name.trim() }
            naming = false
        }) { Field(name, { name = it }, "Shopping, work, trip...", Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun TodoRow(v: View, todo: Todo) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Checkbox) { v.act.toggleTodo(todo.id) }, verticalAlignment = Alignment.CenterVertically) {
        TickBox(todo.done)
        Gap(14.dp)
        T(todo.text, Type.bodyL.copy(textDecoration = if (todo.done) TextDecoration.LineThrough else null), if (todo.done) colors.ink2 else colors.ink, Modifier.weight(1f).padding(vertical = 12.dp))
        IconBtn(Icons.trash, "Delete", colors.ink2) { v.act.deleteTodo(todo.id) }
    }
}

@Composable
private fun TickBox(on: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(22.dp).clip(shape).background(if (on) colors.ink else colors.field).border(1.5.dp, if (on) colors.ink else colors.ink2, shape), Alignment.Center) {
        if (on) Icon(Icons.check, "Done", Modifier.size(15.dp), colors.onInk)
    }
}

// ---- tracker ----

@Composable
fun TrackerScreen(v: View) {
    val task = Tasks.chat(Area.MAIN.id)
    val run = v.running[task]
    val error = v.errors[task]
    val trackers = v.s.logs.groupBy { it.tracker }
    val day = Daily.today()
    var adding by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar("Tracker", onBack = { v.nav.back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("daily") {
                Block(padding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)) {
                    Section("Daily", if (v.s.dailies.isEmpty()) "" else "${v.s.dailies.count { it.met(day) }} of ${v.s.dailies.size} today") {
                        Plain("Add", colors.ink, { adding = true }, icon = Icons.plus)
                    }
                    if (v.s.dailies.isEmpty()) T("Nothing here yet. Add what you want to do every day: a tick box, or a counter such as 8 glasses of water.", Type.body, colors.ink2, Modifier.padding(end = 8.dp, bottom = 6.dp))
                    v.s.dailies.forEach { daily -> DailyRow(daily, day, { v.act.markDaily(daily.id) }) { removing = daily.id } }
                    if (v.s.dailies.isNotEmpty()) T("The dots are the last seven days, today last. Hold an item to remove it.", Type.small, colors.ink2, Modifier.padding(top = 6.dp, end = 8.dp))
                }
            }
            if (run != null) item("run") { StepsCard("Filing it", run, colors.tone(Area.MAIN)) }
            if (run == null && error != null) item("error") { FailCard(v, task, "Couldn't file that") }
            if (v.s.places.isNotEmpty()) item("places") {
                Block(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                    Section("Where things are")
                    v.s.places.forEach { place ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                T("${place.item} · ${place.place}", Type.body)
                                T("Noted ${ago(place.at)}", Type.small, colors.ink2)
                            }
                            IconBtn(Icons.trash, "Delete", colors.ink2) { v.act.deletePlace(place.id) }
                        }
                    }
                }
            } else item("places-empty") {
                T("Say or type where you put something, such as \"my keys are in the top drawer\", and it is kept here. Numbers like \"weight 72.4 today\" get their own tracker.", Type.small, colors.ink2, Modifier.padding(horizontal = 8.dp))
            }
            trackers.forEach { (name, entries) ->
                item("t-$name") {
                    Block(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                        Row(Modifier.defaultMinSize(minHeight = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(name, Type.small.copy(fontWeight = Type.label.fontWeight), modifier = Modifier.weight(1f))
                            T(entries.first().value, Type.mono, colors.ink, Modifier.padding(end = 12.dp))
                        }
                        entries.take(4).forEach { entry ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                T(ago(entry.at).replaceFirstChar(Char::uppercase), Type.small, colors.ink2, Modifier.width(84.dp))
                                T(entry.value, Type.mono, modifier = Modifier.weight(1f))
                                if (entry.note.isNotBlank()) T(entry.note, Type.small, colors.ink2, maxLines = 1)
                                IconBtn(Icons.trash, "Delete entry", colors.ink2) { v.act.deleteLog(entry.id) }
                            }
                        }
                    }
                }
            }
        }
        AskBar("Add a daily item, or note where something is", above = { ModelChip(v.s, v.act::setModel, v.act::loadModelLists) }) { text -> v.act.ask(Area.MAIN, text) }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var goal by remember { mutableStateOf("") }
        var unit by remember { mutableStateOf("") }
        AskDialog("New daily item", "Add", { adding = false }, {
            v.act.addDaily(name, goal.toIntOrNull() ?: 1, unit)
            adding = false
        }) {
            Field(name, { name = it }, "Stretch, water, walk...", Modifier.fillMaxWidth())
            Gap(10.dp)
            Row {
                Field(goal, { goal = it.filter(Char::isDigit).take(3) }, "Times a day", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                Gap(8.dp)
                Field(unit, { unit = it }, "glasses, min...", Modifier.weight(1f))
            }
            Gap(8.dp)
            T("Leave the number empty for a tick box.", Type.small, colors.ink2)
        }
    }
    v.s.dailies.firstOrNull { it.id == removing }?.let { daily ->
        AskDialog("Remove \"${daily.name}\"?", "Remove", { removing = "" }, { v.act.deleteDaily(daily.id); removing = "" }) {
            T("Its marks for past days go with it.", Type.body, colors.ink2)
        }
    }
}

/** One daily item: a tick box, or a counter with a plus, over dots for the last seven days. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DailyRow(daily: Daily, day: Long, onMark: () -> Unit, onHold: () -> Unit) {
    val counter = daily.goal > 1
    val auto = daily.auto.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .combinedClickable(role = Role.Checkbox, onLongClick = onHold, onClick = { if (!auto) onMark() }).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (counter) {
            val ink = colors.ink
            val part = (daily.count(day).toFloat() / daily.goal).coerceIn(0f, 1f)
            Canvas(Modifier.size(22.dp)) {
                drawCircle(ink, size.minDimension / 2 - 1.5.dp.toPx() / 2, style = Stroke(1.5.dp.toPx()))
                drawArc(ink, -90f, 360f * part, true, Offset(3.dp.toPx(), 3.dp.toPx()), Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()))
            }
        } else TickBox(daily.met(day))
        Gap(14.dp)
        Column(Modifier.weight(1f)) {
            T(daily.name, Type.bodyL)
            Gap(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                (6 downTo 0).forEach { back ->
                    val met = daily.met(day - back)
                    Box(Modifier.padding(end = 3.dp).size(5.dp).clip(CircleShape).then(if (met) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.ink2, CircleShape)))
                }
                if (auto) T(if (daily.auto == Daily.READ) "ticks itself from Read" else "ticks itself from Train", Type.small, colors.ink2, Modifier.padding(start = 6.dp))
            }
        }
        if (counter) {
            T("${daily.count(day)}/${daily.goal}", Type.mono, colors.ink)
            Gap(8.dp)
            Box(Modifier.size(44.dp).clip(CircleShape).background(colors.field).border(1.dp, colors.outline2, CircleShape), Alignment.Center) {
                Icon(Icons.plus, "One more", Modifier.size(20.dp), colors.ink)
            }
        }
    }
}
