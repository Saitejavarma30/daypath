package app.daypath.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daypath.Route
import app.daypath.Tasks
import app.daypath.View
import app.daypath.data.Area
import app.daypath.data.ChatMessage

private val about = mapOf(
    Area.MAIN to "Ask anything. Reading, training and job questions move to their own thread.",
    Area.READ to "Explain a card again, change subjects, ask for a different set.",
    Area.TRAIN to "Shorten a session, swap a machine, tell the coach what hurts.",
    Area.JOBS to "Change roles or places, compare openings, say what to leave out.",
)

private val starters = mapOf(
    Area.MAIN to listOf("What should I do first today?", "Explain something I read", "Help me decide"),
    Area.READ to listOf("Explain the last card again", "More on agents next", "A photography set next"),
    Area.TRAIN to listOf("Short on time today", "Only the bike today", "Why this session?"),
    Area.JOBS to listOf("Add remote roles", "Which new one fits best?", "Skip agencies"),
)

@Composable
fun ChatsScreen(v: View) {
    val revision by v.app.store.chatRevision.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("Chat", "One main chat, and a thread for each area")
        Area.entries.forEach { area ->
            val last = remember(revision, area) { v.app.store.lastMessage(area) }
            val run = v.running[Tasks.chat(area.id)]
            Row(Modifier.fillMaxWidth().clickable { v.nav.go(Route.Thread(area)) }.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (area == Area.MAIN) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(colors.ink), Alignment.Center) {
                        Icon(Icons.mark(colors.onInk, colors.train.main), null, Modifier.size(24.dp), androidx.compose.ui.graphics.Color.Unspecified)
                    }
                } else AreaTile(area, 44.dp)
                Gap(14.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(if (area == Area.MAIN) "Main chat" else area.title, Type.title, modifier = Modifier.weight(1f))
                        if (run != null) {
                            Spinner(colors.tone(area).main, 12.dp)
                            Gap(6.dp)
                            T("Working", Type.small, colors.tone(area).main)
                        }
                    }
                    Gap(2.dp)
                    T(run?.current ?: last?.text?.replace("\n", " ") ?: about.getValue(area), Type.body, colors.ink2, maxLines = 2)
                }
                Gap(8.dp)
                Icon(Icons.chevron, null, Modifier.size(20.dp), colors.ink3)
            }
            Box(Modifier.fillMaxWidth().padding(start = 78.dp).height(1.dp).background(colors.outline))
        }
    }
}

@Composable
fun ThreadScreen(v: View, area: Area) {
    val revision by v.app.store.chatRevision.collectAsStateWithLifecycle()
    val messages = remember(revision, area) { v.app.store.messages(area) }
    val task = Tasks.chat(area.id)
    val run = v.running[task]
    val error = v.errors[task]
    val tone = colors.tone(area)
    val list = rememberLazyListState()
    LaunchedEffect(messages.size, run?.steps?.size, error) {
        val count = list.layoutInfo.totalItemsCount
        if (count > 0) list.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(if (area == Area.MAIN) "Main chat" else "${area.title} chat", if (area == Area.MAIN) null else "Sees your main chat", onBack = { v.nav.back() }) {
            Row {
                if (area != Area.MAIN) Plain("Open ${area.title}", tone.main, { v.nav.tab(Area.entries.indexOf(area)) }, icon = areaIcon(area))
                if (messages.isNotEmpty() && run == null) IconBtn(Icons.close, "Clear this thread") { v.act.clearChat(area) }
            }
        }
        if (messages.isEmpty() && run == null) {
            Empty(area, areaIcon(area), if (area == Area.MAIN) "Ask or tell me anything" else "The ${area.title} thread", about.getValue(area), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(messages, key = { it.id }) { m -> Bubble(v, m) }
                if (run != null) item("run") {
                    StepsCard("Working on it", run, tone, onStop = { Tasks.stop(task) }, modifier = Modifier.widthIn(max = 340.dp))
                }
                if (error != null && run == null) item("error") {
                    FailCard("Couldn't answer", error, { v.act.answer(area) }, { v.nav.go(Route.Settings) })
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
        if (messages.isEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                starters.getValue(area).forEach { text -> Outlined(text, { v.act.ask(area, text) }, height = 40.dp) }
            }
        }
        AskBar("Message", above = { ModelChip(v.s, v.act::setModel, v.act::loadModelLists) }) { text -> if (run == null) v.act.ask(area, text) }
    }
}

@Composable
private fun Bubble(v: View, m: ChatMessage) {
    if (m.fromUser) {
        Box(Modifier.fillMaxWidth(), Alignment.CenterEnd) {
            Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)).background(colors.ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                T(m.text, Type.bodyL, colors.onInk)
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(end = 32.dp)) {
        SelectionContainer { T(m.text, Type.bodyL) }
        val link = m.link
        if (link != null) {
            Gap(8.dp)
            Tonal("Continue in ${link.title}", colors.tone(link), { v.nav.go(Route.Thread(link)) }, icon = areaIcon(link))
        }
    }
}
