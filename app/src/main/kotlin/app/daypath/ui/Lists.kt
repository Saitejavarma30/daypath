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
import app.daypath.View
import app.daypath.data.Area
import app.daypath.data.Todo
import java.util.concurrent.TimeUnit

private fun ago(at: Long): String {
    val days = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - at).coerceAtLeast(0))
    return when (days) { 0L -> "today"; 1L -> "yesterday"; else -> "$days days ago" }
}

@Composable
private fun Section(title: String, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(title, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        action?.invoke()
    }
}

// ---- to-do ----

@Composable
fun TodosScreen(v: View) {
    val lists = (listOf(Actions.DEFAULT_LIST) + v.s.todos.map { it.list }).distinct()
    var list by rememberSaveable { mutableStateOf(Actions.DEFAULT_LIST) }
    val open = v.s.todos.filter { !it.done }
    val done = v.s.todos.filter { it.done }.sortedByDescending { it.doneAt }
    Column(Modifier.fillMaxSize()) {
        TopBar("To do", if (open.isEmpty()) "Nothing open" else "${open.size} open", onBack = { v.nav.back() })
        if (lists.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                lists.forEach { name ->
                    val on = name == list
                    val shape = RoundedCornerShape(10.dp)
                    Box(Modifier.height(36.dp).clip(shape).background(if (on) colors.ink else colors.surface).border(1.dp, if (on) colors.ink else colors.outline, shape).clickable { list = name }.padding(horizontal = 14.dp), Alignment.Center) {
                        T(name, Type.label, if (on) colors.onInk else colors.ink)
                    }
                }
            }
        }
        if (v.s.todos.isEmpty()) {
            Empty(Area.MAIN, Icons.todo, "Nothing to do yet", "Type below, or tap the microphone and say it. In any chat you can also say \"add milk to shopping\" and it lands here.", Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                open.groupBy { it.list }.forEach { (name, items) ->
                    item("head-$name") { Section(name) }
                    items(items, key = { it.id }) { TodoRow(v, it) }
                }
                if (done.isNotEmpty()) {
                    item("done") { Section("Done") { Plain("Clear", colors.ink2, { v.act.clearDoneTodos() }) } }
                    items(done, key = { it.id }) { TodoRow(v, it) }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
        AskBar("Add to $list") { text -> v.act.addTodo(list, text) }
    }
}

@Composable
private fun TodoRow(v: View, todo: Todo) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Checkbox) { v.act.toggleTodo(todo.id) }.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(8.dp)
        Box(Modifier.size(24.dp).clip(shape).background(if (todo.done) colors.ink else colors.surface).border(1.5.dp, if (todo.done) colors.ink else colors.outline2, shape), Alignment.Center) {
            if (todo.done) Icon(Icons.check, "Done", Modifier.size(16.dp), colors.onInk)
        }
        Gap(14.dp)
        T(todo.text, Type.bodyL.copy(textDecoration = if (todo.done) TextDecoration.LineThrough else null), if (todo.done) colors.ink3 else colors.ink, Modifier.weight(1f).padding(vertical = 12.dp))
        IconBtn(Icons.trash, "Delete", colors.ink3) { v.act.deleteTodo(todo.id) }
    }
}

// ---- tracker ----

@Composable
fun TrackerScreen(v: View) {
    val task = Tasks.chat(Area.MAIN.id)
    val run = v.running[task]
    val error = v.errors[task]
    val trackers = v.s.logs.groupBy { it.tracker }
    Column(Modifier.fillMaxSize()) {
        TopBar("Tracker", "Where things are, and what you log", onBack = { v.nav.back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            if (run != null) item("run") { StepsCard("Filing it", run, colors.tone(Area.MAIN)) }
            if (run == null && error != null) item("error") { FailCard("Couldn't file that", error, { v.act.answer(Area.MAIN) }, { v.nav.go(Route.Settings) }) }
            if (v.s.places.isEmpty() && trackers.isEmpty() && run == null) item("empty") {
                Empty(Area.MAIN, Icons.location, "Nothing tracked yet", "Say or type it the way you would tell a person: \"I kept my keys in the top drawer\", \"drank 2 glasses of water\", \"weight 72.4 today\". Ask \"where are my keys?\" in any chat.")
            }
            if (v.s.places.isNotEmpty()) {
                item("places") { Section("Where things are") }
                items(v.s.places, key = { "p" + it.id }) { place ->
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            T(place.item, Type.title)
                            T(place.place, Type.bodyL, colors.ink2)
                            T("Noted ${ago(place.at)}", Type.small, colors.ink3)
                        }
                        IconBtn(Icons.trash, "Delete", colors.ink3) { v.act.deletePlace(place.id) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
                }
            }
            if (trackers.isNotEmpty()) {
                item("logs") { Section("Trackers") }
                trackers.forEach { (name, entries) ->
                    item("t-$name") {
                        val today = entries.count { ago(it.at) == "today" }
                        Block(Modifier.padding(bottom = 10.dp), radius = 18.dp, padding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 8.dp, end = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                T(name, Type.title, modifier = Modifier.weight(1f))
                                T("${if (entries.size == 1) "1 entry" else "${entries.size} entries"} · $today today", Type.small, colors.ink3, Modifier.padding(end = 12.dp))
                            }
                            entries.take(4).forEach { entry ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    T(entry.value, Type.mono, modifier = Modifier.weight(1f))
                                    T(listOf(entry.note, ago(entry.at)).filter { it.isNotBlank() }.joinToString(" · "), Type.small, colors.ink3, maxLines = 1)
                                    IconBtn(Icons.trash, "Delete entry", colors.ink3) { v.act.deleteLog(entry.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
        AskBar("Keys are in the top drawer...", above = { ModelChip(v.s, v.act::setModel, v.act::loadModelLists) }) { text -> v.act.ask(Area.MAIN, text) }
    }
}
