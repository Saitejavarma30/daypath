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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import app.daypath.Run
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
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        TopBar("Chat")
        @Composable
        fun row(area: Area) {
            val last = remember(revision, area) { v.app.store.lastMessage(area) }
            val run = v.running[Tasks.chat(area.id)]
            Row(Modifier.fillMaxWidth().clickable { v.nav.go(Route.Thread(area)) }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Presence(if (run != null) PresenceState.Thinking else PresenceState.Idle, area, 40.dp)
                Gap(14.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (area != Area.MAIN) {
                            AreaDot(area, 5.dp)
                            Gap(6.dp)
                        }
                        T(if (area == Area.MAIN) "Main chat" else area.title, Type.label)
                    }
                    Gap(2.dp)
                    T(run?.current ?: last?.text?.replace("\n", " ") ?: about.getValue(area), Type.body, colors.ink2, maxLines = 1)
                }
                Gap(8.dp)
                Icon(Icons.chevron, null, Modifier.size(18.dp), colors.ink2)
            }
        }
        Block(padding = PaddingValues(vertical = 4.dp)) { row(Area.MAIN) }
        T("Threads", Type.small, colors.ink2, Modifier.padding(start = 8.dp, top = 18.dp, bottom = 10.dp))
        Block(padding = PaddingValues(vertical = 4.dp)) { Area.entries.filter { it != Area.MAIN }.forEach { row(it) } }
        T(
            "Each thread can do the work in its area: write a set, plan a session, search and add jobs, mark one applied, add to-dos, or remember where something is.",
            Type.small, colors.ink2, Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp),
        )
    }
}

@Composable
fun ThreadScreen(v: View, area: Area) {
    val revision by v.app.store.chatRevision.collectAsStateWithLifecycle()
    val messages = remember(revision, area) { v.app.store.messages(area) }
    val task = Tasks.chat(area.id)
    val run = v.running[task]
    val error = v.errors[task]
    val list = rememberLazyListState()
    var quote by rememberSaveable(area) { mutableStateOf("") }
    LaunchedEffect(messages.size, run?.steps?.size, error) {
        val count = list.layoutInfo.totalItemsCount
        if (count > 0) list.animateScrollToItem(count - 1)
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(if (area == Area.MAIN) "Main chat" else area.title, if (area == Area.MAIN) null else "Thread · sees your main chat", onBack = { v.nav.back() }, area = area.takeIf { it != Area.MAIN }) {
            Row {
                if (area != Area.MAIN) IconBtn(areaIcon(area), "Open ${area.title}") { v.nav.tab(Area.entries.indexOf(area)) }
                if (messages.isNotEmpty() && run == null) IconBtn(Icons.trash, "Clear this thread") { v.act.clearChat(area) }
            }
        }
        if (messages.isEmpty() && run == null) {
            Empty(area, areaIcon(area), if (area == Area.MAIN) "Ask or tell me anything" else "The ${area.title} thread", about.getValue(area), Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(messages, key = { it.id }) { m -> Bubble(v, m) { quote = it } }
                if (run != null) item("run") { Thinking(area, run) { Tasks.stop(task) } }
                if (error != null && run == null) item("error") { FailCard(v, task, "Couldn't answer") }
            }
        }
        if (!rememberOnline()) OfflineNote("You're offline. Messages are answered when you are back.", Modifier.padding(horizontal = 16.dp))
        if (messages.isEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                starters.getValue(area).forEach { text -> Outlined(text, { v.act.ask(area, text) }, height = 40.dp) }
            }
        }
        AskBar(
            when { quote.isNotEmpty() -> "Ask about it, or just send the quote"; area == Area.MAIN -> "Ask anything"; else -> "Message ${area.title}" },
            allowEmpty = quote.isNotEmpty(),
            above = {
                ModelChip(v.s, v.act::setModel, v.act::loadModelLists)
                if (quote.isNotEmpty()) {
                    Gap(8.dp)
                    QuoteLine(quote) { quote = "" }
                }
            },
        ) { text ->
            if (run == null) {
                if (quote.isNotEmpty()) v.act.askAboutQuote(area, quote, text) else v.act.ask(area, text)
                quote = ""
            }
        }
    }
}

/** The assistant at work in a thread: its orb thinking, with the named steps beside it. */
@Composable
fun Thinking(area: Area, run: Run, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) { Steps(null, run, colors.tone(area), area) }
        Plain("Stop", colors.ink, onStop, icon = Icons.stop)
    }
}

/** One message. A reply carries the assistant's orb, and its words can be picked out
 *  and asked about through [onQuote]. */
@Composable
fun Bubble(v: View, m: ChatMessage, onQuote: (String) -> Unit) {
    if (m.fromUser) {
        val (quote, text) = quoteOf(m.text)
        Column(Modifier.fillMaxWidth().padding(start = 40.dp), horizontalAlignment = Alignment.End) {
            if (quote.isNotEmpty()) QuoteLine(quote)
            if (quote.isNotEmpty() && text.isNotEmpty()) Gap(6.dp)
            if (text.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp)).background(colors.ink).padding(horizontal = 14.dp, vertical = 10.dp)) {
                T(text, Type.bodyL, colors.onInk)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(end = 24.dp)) {
        Presence(PresenceState.Idle, m.area, 20.dp, Modifier.padding(top = 1.dp))
        Gap(10.dp)
        Column(Modifier.weight(1f)) {
            Askable(m.area, onQuote) { T(m.text, Type.bodyL) }
            val link = m.link
            if (link != null) {
                Gap(10.dp)
                val tone = colors.tone(link)
                Row(
                    Modifier.height(40.dp).clip(CircleShape).background(tone.soft).clickable(role = Role.Button) { v.nav.go(Route.Thread(link)) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AreaDot(link, 6.dp)
                    Gap(8.dp)
                    T("Continue in ${link.title}", Type.label, tone.onSoft)
                    Gap(8.dp)
                    Icon(Icons.next, null, Modifier.size(16.dp), tone.onSoft)
                }
            }
        }
    }
}
