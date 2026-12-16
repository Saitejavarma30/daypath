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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.daypath.Route
import app.daypath.Tasks
import app.daypath.View
import app.daypath.data.Area
import app.daypath.data.Card
import app.daypath.data.ReadingSet
import kotlinx.coroutines.launch

private val paperShape = RoundedCornerShape(24.dp)

@Composable
fun ReadScreen(v: View) {
    val set = v.s.reading.firstOrNull { !it.finished }
    val run = v.running[Tasks.READING]
    val error = v.errors[Tasks.READING]
    val number = (v.s.reading.maxOfOrNull { it.number } ?: 0) + 1
    Column(Modifier.fillMaxSize()) {
        TopBar("Read") { IconBtn(Icons.library, "Library") { v.nav.go(Route.Library) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            when {
                set != null -> SetIntro(set)
                run != null -> StepsCard("Writing set $number", run, colors.read, "Usually 1 to 3 minutes. It will be waiting here.", onStop = { Tasks.stop(Tasks.READING) })
                error != null -> FailCard("Couldn't write set $number", error, { v.act.writeNextSet() }, { v.nav.go(Route.Settings) })
                else -> Empty(Area.READ, Icons.read, "No set waiting", "Sets come one after another. The next one follows from the last one you finished.") {
                    Filled("Write set $number", colors.read.main, { v.act.writeNextSet() })
                }
            }
            Gap(16.dp)
        }
        if (set != null) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Filled(if (set.cards.any { it.seen }) "Continue set" else "Start set", colors.read.main, { v.nav.go(Route.Reader(set.id)) }, Modifier.fillMaxWidth(), height = 56.dp)
                Plain("Ask for a different set", colors.read.main, { v.nav.go(Route.Thread(Area.READ)) })
            }
        }
    }
}

@Composable
private fun SetIntro(set: ReadingSet) {
    Column(Modifier.shadow(2.dp, paperShape).clip(paperShape).background(colors.paper).border(1.dp, colors.outline, paperShape).padding(22.dp)) {
        Eyebrow("Set ${set.number} · ${set.topic}", colors.read.main)
        Gap(14.dp)
        val picture = set.cards.firstOrNull { it.image.isNotEmpty() }
        if (picture != null) {
            Photo(picture.image, picture.imageCredit)
            Gap(16.dp)
        }
        T(set.title, Type.display)
        Gap(12.dp)
        T(set.why, Type.cardBody.copy(fontSize = Type.bodyL.fontSize * 1.1f, lineHeight = Type.bodyL.lineHeight * 1.15f), colors.ink2)
        Gap(18.dp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outline))
        Gap(10.dp)
        set.cards.forEachIndexed { i, card ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T("${i + 1}", Type.mono, colors.read.main, Modifier.width(30.dp))
                T(card.title, Type.bodyL, if (card.seen) colors.ink3 else colors.ink, Modifier.weight(1f))
                if (card.seen) Icon(Icons.check, "Read", Modifier.size(16.dp), colors.read.main)
            }
        }
        Gap(10.dp)
        T("${set.cards.size} cards · about ${set.minutes} minutes", Type.small, colors.ink3)
    }
}

// ---- reader ----

@Composable
fun ReaderScreen(v: View, setId: String) {
    val set = v.s.reading.firstOrNull { it.id == setId }
    if (set == null) {
        LaunchedEffect(Unit) { v.nav.back() }
        return
    }
    if (set.finished) {
        SetDone(v, set)
        return
    }
    val start = set.cards.indexOfFirst { !it.seen }.let { if (it < 0) 0 else it }
    val pager = rememberPagerState(initialPage = start) { set.cards.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val card = set.cards[page]
    LaunchedEffect(page) { v.act.markSeen(set.id, card.id) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.close, "Close") { v.nav.back() }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Row {
                    T("Set ${set.number}", Type.label, modifier = Modifier.weight(1f))
                    T("${page + 1} of ${set.cards.size}", Type.small, colors.ink3)
                }
                Gap(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    set.cards.indices.forEach { i ->
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= page) colors.read.main else colors.surface3))
                    }
                }
            }
            IconBtn(Icons.chat, "Ask about this set") { v.nav.go(Route.Thread(Area.READ)) }
        }
        HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp) { i ->
            CardFace(set, set.cards[i])
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SquareBtn(Icons.back, "Previous card", enabled = page > 0) { scope.launch { pager.animateScrollToPage(page - 1) } }
            Gap(8.dp)
            Toggle("Unclear", Icons.unclear, card.unclear, Tone(colors.ink, colors.surface3, colors.ink), Modifier.weight(1f)) { v.act.toggleUnclear(set.id, card.id) }
            Gap(8.dp)
            Toggle(if (card.kept) "Kept" else "Keep", if (card.kept) Icons.kept else Icons.keep, card.kept, colors.read, Modifier.weight(1f)) { v.act.toggleKept(set.id, card.id) }
            Gap(8.dp)
            val last = page == set.cards.lastIndex
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(colors.read.main)
                    .clickable(role = Role.Button, onClickLabel = if (last) "Finish set" else "Next card") {
                        if (last) v.act.finishSet(set.id) else scope.launch { pager.animateScrollToPage(page + 1) }
                    },
                Alignment.Center,
            ) { Icon(if (last) Icons.check else Icons.next, null, Modifier.size(24.dp), colors.onArea) }
        }
    }
}

@Composable
private fun CardFace(set: ReadingSet, card: Card) {
    Column(
        Modifier.fillMaxSize().padding(vertical = 8.dp).shadow(4.dp, paperShape).clip(paperShape).background(colors.paper).border(1.dp, colors.outline, paperShape)
            .verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(set.topic, colors.read.main, Modifier.weight(1f))
            if (card.kept) {
                Icon(Icons.kept, null, Modifier.size(14.dp), colors.read.main)
                Gap(4.dp)
                T("Kept", Type.eyebrow, colors.read.main)
            }
        }
        Gap(16.dp)
        if (card.image.isNotEmpty()) {
            Photo(card.image, card.imageCredit, ratio = 3f / 2f)
            Gap(6.dp)
            T("Picture: Wikipedia, ${card.imageCredit}", Type.small.copy(fontSize = Type.eyebrow.fontSize), colors.ink3, maxLines = 1)
            Gap(16.dp)
        }
        T(card.title, Type.cardTitle)
        Gap(18.dp)
        card.body.split("\n").filter { it.isNotBlank() }.forEach { paragraph ->
            T(paragraph.trim(), Type.cardBody, colors.ink2)
            Gap(14.dp)
        }
        if (card.takeaway.isNotBlank()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.read.soft).padding(14.dp)) {
                T(card.takeaway, Type.body.copy(fontWeight = Type.label.fontWeight), colors.read.onSoft)
            }
        }
    }
}

@Composable
private fun SquareBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.size(56.dp).clip(shape).background(colors.surface).border(1.dp, colors.outline, shape).clickable(enabled, onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(24.dp), if (enabled) colors.ink else colors.outline2)
    }
}

@Composable
private fun Toggle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, tone: Tone, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.height(56.dp).clip(shape).background(if (on) tone.soft else colors.surface).border(1.dp, if (on) tone.soft else colors.outline, shape).clickable(role = Role.Switch, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(20.dp), if (on) tone.onSoft else colors.ink)
        Gap(8.dp)
        T(text, Type.label, if (on) tone.onSoft else colors.ink)
    }
}

@Composable
private fun SetDone(v: View, set: ReadingSet) {
    val kept = set.cards.filter { it.kept }
    val unclear = set.cards.filter { it.unclear }
    val run = v.running[Tasks.READING]
    val next = v.s.reading.firstOrNull { !it.finished }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { IconBtn(Icons.close, "Close") { v.nav.back() } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Eyebrow("Set ${set.number} finished", colors.read.main)
            Gap(8.dp)
            T(set.title, Type.display)
            Gap(10.dp)
            T("${set.cards.size} cards read · ${kept.size} kept · ${unclear.size} unclear", Type.bodyL, colors.ink2)
            if (kept.isNotEmpty()) {
                Gap(24.dp)
                T("Kept", Type.label, colors.ink2)
                kept.forEach { card ->
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${set.cards.indexOf(card) + 1}", Type.mono, colors.read.main, Modifier.width(28.dp))
                        T(card.title, Type.bodyL, modifier = Modifier.weight(1f))
                        Icon(Icons.kept, null, Modifier.size(18.dp), colors.read.main)
                    }
                }
            }
            unclear.forEach { card ->
                Gap(12.dp)
                Block(radius = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.unclear, null, Modifier.size(20.dp), colors.ink2)
                        Gap(10.dp)
                        T("Card ${set.cards.indexOf(card) + 1} was unclear", Type.label)
                    }
                    T(card.title, Type.body, colors.ink2, Modifier.padding(start = 30.dp, top = 2.dp))
                    Gap(6.dp)
                    Plain("Explain it again", colors.read.main, {
                        v.nav.go(Route.Thread(Area.READ))
                        v.act.ask(Area.READ, "Explain card ${set.cards.indexOf(card) + 1} of set ${set.number} again, in a different way: ${card.title}")
                    }, Modifier.padding(start = 18.dp))
                }
            }
            Gap(16.dp)
            when {
                run != null -> StepsCard("Writing set ${set.number + 1}", run, colors.read, "Usually 1 to 3 minutes. It will be waiting in Read.", onStop = { Tasks.stop(Tasks.READING) })
                next != null -> Block(radius = 18.dp, onClick = { v.nav.back(); v.nav.go(Route.Reader(next.id)) }) {
                    Eyebrow("Next · set ${next.number} · ${next.topic}", colors.read.main)
                    Gap(4.dp)
                    T(next.title, Type.listSerif)
                }
                v.errors[Tasks.READING] != null -> FailCard("Couldn't write set ${set.number + 1}", v.errors.getValue(Tasks.READING), { v.act.writeNextSet() }, { v.nav.go(Route.Settings) })
            }
            Gap(16.dp)
        }
        Filled("Done", colors.ink, { v.nav.back() }, Modifier.fillMaxWidth().padding(16.dp), ink = colors.onInk, height = 56.dp)
    }
}

// ---- library ----

@Composable
fun LibraryScreen(v: View) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var topic by rememberSaveable { mutableStateOf("") }
    val all = v.s.reading.flatMap { set -> set.cards.map { set to it } }.reversed()
    val kept = all.filter { it.second.kept }
    val unclear = all.filter { it.second.unclear }
    val finished = v.s.reading.filter { it.finished }.reversed()
    Column(Modifier.fillMaxSize()) {
        TopBar("Library", onBack = { v.nav.back() })
        CountTabs(listOf("Kept" to kept.size, "Unclear" to unclear.size, "Finished sets" to finished.size), tab, colors.read) { tab = it }
        val topics = v.s.reading.map { it.topic }.distinct()
        if (topics.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("") + topics).forEach { name ->
                    val on = name == topic
                    val shape = RoundedCornerShape(10.dp)
                    Box(Modifier.height(36.dp).clip(shape).background(if (on) colors.ink else colors.surface).border(1.dp, if (on) colors.ink else colors.outline, shape).clickable { topic = name }.padding(horizontal = 14.dp), Alignment.Center) {
                        T(name.ifEmpty { "All" }, Type.label, if (on) colors.onInk else colors.ink)
                    }
                }
            }
        } else Gap(12.dp)
        val cards = (if (tab == 0) kept else unclear).filter { topic.isEmpty() || it.first.topic == topic }
        val sets = finished.filter { topic.isEmpty() || it.topic == topic }
        if ((tab < 2 && cards.isEmpty()) || (tab == 2 && sets.isEmpty())) {
            Empty(
                Area.READ, listOf(Icons.keep, Icons.unclear, Icons.library)[tab],
                listOf("Nothing kept yet", "Nothing marked unclear", "No finished sets yet")[tab],
                listOf("Tap Keep on a card worth coming back to. It is collected here.", "Mark a card unclear and the next set explains it again in a different way.", "Sets you finish are listed here in the order you read them.")[tab],
            )
            return@Column
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tab < 2) items(cards, key = { it.second.id }) { (set, card) ->
                Block(radius = 18.dp, onClick = { if (!set.finished) v.nav.go(Route.Reader(set.id)) }) {
                    Row {
                        Column(Modifier.weight(1f)) {
                            T("${set.topic} · Set ${set.number}", Type.small, colors.ink3)
                            Gap(4.dp)
                            T(card.title, Type.listSerif)
                            Gap(6.dp)
                            T(card.takeaway.ifBlank { card.body }, Type.body, colors.ink2, maxLines = 3)
                        }
                        if (card.image.isNotEmpty()) {
                            Gap(12.dp)
                            Photo(card.image, card.imageCredit, Modifier.width(72.dp), ratio = 1f, radius = 12.dp)
                        }
                    }
                }
            } else items(sets, key = { it.id }) { set ->
                Block(radius = 18.dp) {
                    T("${set.topic} · Set ${set.number} · ${set.cards.size} cards", Type.small, colors.ink3)
                    Gap(4.dp)
                    T(set.title, Type.listSerif)
                }
            }
        }
    }
}
