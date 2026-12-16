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
import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.data.Card
import app.daypath.data.ReadingSet
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ReadScreen(v: View) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val shelf = v.s.shelf
    val saved = v.s.reading.filter { it.saved }.reversed()
    val finished = v.s.reading.filter { it.finished }.sortedByDescending { it.finishedAt }
    val run = v.running[Tasks.READING]
    val error = v.errors[Tasks.READING]
    Column(Modifier.fillMaxSize()) {
        TopBar("Read", area = Area.READ) {
            Row {
                IconBtn(Icons.chat, "Ask for different sets") { v.nav.go(Route.Thread(Area.READ)) }
                IconBtn(Icons.library, "Kept cards") { v.nav.go(Route.Library) }
            }
        }
        T("Your shelf", Type.display, modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 14.dp))
        CountTabs(listOf("To read" to shelf.size, "Saved" to saved.size, "Finished" to finished.size), tab, colors.read) { tab = it }
        val sets = listOf(shelf, saved, finished)[tab]
        val online = rememberOnline()
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val wide: (LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
            if (tab == 0 && shelf.isNotEmpty()) item("rule", span = wide) { RefillLine(v.s) }
            if (tab == 0 && !online && v.s.shelfNeedsRefill) item("offline", span = wide) {
                OfflineNote("You're offline. New sets are written when you are back. The ones here still open.")
            }
            if (tab == 0 && run != null) item("run", span = wide) {
                StepsCard("Writing sets for your shelf", run, colors.read, "Each set appears here when it is written. You can close the app.", onStop = { Tasks.stop(Tasks.READING) }, area = Area.READ)
            }
            if (tab == 0 && run == null && error != null) item("error", span = wide) { FailCard(v, Tasks.READING, "Couldn't write your sets") }
            if (sets.isEmpty() && !(tab == 0 && (run != null || error != null))) item("empty", span = wide) {
                when (tab) {
                    0 -> Empty(Area.READ, Icons.read, "The shelf is empty", "It holds ${AppState.SHELF_SIZE} sets to pick from, in any order.") {
                        Filled("Write ${AppState.SHELF_SIZE} sets", colors.ink, { v.act.fillShelf() }, ink = colors.onInk)
                    }
                    1 -> Empty(Area.READ, Icons.keep, "No saved sets", "Tap the bookmark on a set to keep the whole set here, finished or not.")
                    else -> Empty(Area.READ, Icons.check, "No finished sets yet", "A set moves here when you read its last card. You can open it again any time.")
                }
            }
            items(sets, key = { it.id }) { set -> Stack(v, set) }
        }
    }
}

/** How far the shelf is from being filled again, as dots and one line. */
@Composable
private fun RefillLine(s: AppState, modifier: Modifier = Modifier) {
    val done = (AppState.SHELF_SIZE - s.shelf.size).coerceIn(0, AppState.REFILL_AFTER)
    Row(modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(AppState.REFILL_AFTER) { i ->
            Box(Modifier.padding(end = 4.dp).size(8.dp).clip(CircleShape).background(if (i < done) colors.ink else colors.surface3))
        }
        Gap(10.dp)
        val left = AppState.REFILL_AFTER - done
        T(
            when (left) {
                0 -> "$done of ${AppState.REFILL_AFTER} finished · the shelf is being refilled"
                1 -> "$done of ${AppState.REFILL_AFTER} finished · one more and the shelf refills"
                else -> "$done of ${AppState.REFILL_AFTER} finished · the shelf refills after ${AppState.REFILL_AFTER}"
            },
            Type.small, colors.ink2,
        )
    }
}

/** The picture of a set or card: its photo when it has one, otherwise a drawing made from its id. */
@Composable
private fun Cover(url: String, credit: String, seed: String, modifier: Modifier = Modifier, ratio: Float = 1.5f, radius: Dp = 20.dp) {
    // The drawing sits under the photo, so there is a picture while the photo loads or when it cannot.
    if (url.isNotEmpty()) {
        Box(modifier) {
            Cover("", "", seed, Modifier, ratio, radius)
            Photo(url, credit, Modifier, ratio, radius, clear = true)
        }
        return
    }
    val kind = (seed.hashCode() and 0x7fffffff) % 4
    val ink = colors.ink
    val fill = when (kind) { 0 -> colors.read.soft; 1 -> colors.jobs.soft; 2 -> colors.train.soft; else -> if (colors.dark) Color(0xFF121214) else Color(0xFF26262B) }
    val accent = when (kind) { 0 -> colors.read.dot; 1 -> colors.jobs.main; 2 -> colors.train.main; else -> colors.read.dot }
    val light = Color(0xFFEDE6D8)
    Canvas(modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(radius)).background(fill)) {
        val c = Offset(size.width / 2, size.height / 2)
        val u = size.height / 10
        val line = Stroke(u * 0.22f, cap = StrokeCap.Round)
        when (kind) {
            0 -> {
                drawCircle(ink, u * 2.6f, c, style = Stroke(u * 0.22f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * 1.6f, u * 2.5f), u * 0.4f)))
                drawCircle(ink, u * 0.75f, c)
                listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f).forEachIndexed { i, (x, y) ->
                    val at = Offset(c.x + x * u * 2.1f - u * 0.65f, c.y + y * u * 2.1f - u * 0.65f)
                    val box = Size(u * 1.3f, u * 1.3f)
                    drawRoundRect(if (i == 1) accent else fill, at, box, CornerRadius(u * 0.35f))
                    drawRoundRect(ink, at, box, CornerRadius(u * 0.35f), style = line)
                }
            }
            1 -> {
                val from = Offset(size.width * 0.18f, c.y)
                (0..5).forEach { i ->
                    val to = Offset(size.width * 0.8f, size.height * (0.12f + i * 0.152f))
                    val path = Path().apply { moveTo(from.x, from.y); cubicTo(size.width * 0.5f, from.y, size.width * 0.5f, to.y, to.x, to.y) }
                    drawPath(path, if (i == 2) ink else accent.copy(alpha = 0.55f), style = Stroke(u * if (i == 2) 0.3f else 0.18f, cap = StrokeCap.Round))
                    drawCircle(if (i == 2) ink else accent, u * 0.32f, to)
                }
                drawCircle(ink, u * 0.7f, from)
            }
            2 -> {
                drawCircle(accent.copy(alpha = 0.9f), u * 3.4f, c)
                drawCircle(fill, u * 2.3f, c)
                drawCircle(ink, u * 2.3f, c, style = line)
                (0..2).forEach { i ->
                    val a = Math.toRadians(60.0 * i)
                    val d = Offset((Math.cos(a) * u * 2.3f).toFloat(), (Math.sin(a) * u * 2.3f).toFloat())
                    drawLine(ink, c - d, c + d, u * 0.14f, StrokeCap.Round)
                }
            }
            else -> {
                val heights = listOf(.08f, .12f, .2f, .32f, .46f, .6f, .66f, .58f, .42f, .5f, .36f, .22f, .14f, .08f)
                val w = size.width * 0.6f / heights.size
                heights.forEachIndexed { i, h ->
                    val x = size.width * 0.2f + i * w
                    drawRoundRect(if (i == 9 || i == 10) accent else light, Offset(x, size.height * 0.82f - size.height * h), Size(w * 0.6f, size.height * h), CornerRadius(w * 0.2f))
                }
                drawLine(light, Offset(size.width * 0.16f, size.height * 0.85f), Offset(size.width * 0.84f, size.height * 0.85f), u * 0.1f, StrokeCap.Round)
            }
        }
    }
}

private fun ReadingSet.picture(): Card? = cards.firstOrNull { it.image.isNotEmpty() }

/** One set on the shelf: its cover on a small pile, then its name. */
@Composable
private fun Stack(v: View, set: ReadingSet) {
    Column(Modifier.clickable(interactionSource = null, indication = null) { v.nav.go(Route.SetIntro(set.id)) }) {
        val picture = set.picture()
        Box(Modifier.border(1.dp, colors.outline, RoundedCornerShape(20.dp))) { Cover(picture?.image.orEmpty(), picture?.imageCredit.orEmpty(), set.id, ratio = 1.42f) }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            listOf(10.dp, 20.dp).forEach { inset ->
                Box(Modifier.fillMaxWidth().padding(horizontal = inset).height(4.dp).clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)).background(colors.surface).border(1.dp, colors.outline, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)))
            }
        }
        if (set.started && !set.finished) {
            Gap(6.dp)
            Row(Modifier.padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                set.cards.forEach { c -> Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (c.seen) colors.ink else colors.surface3)) }
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(set.title, Type.body.copy(fontWeight = Type.label.fontWeight), maxLines = 3)
                Gap(2.dp)
                T(
                    when {
                        set.finished -> "${set.cards.size} cards · finished"
                        set.started -> "${set.cards.size - set.unseen} of ${set.cards.size} read"
                        else -> "${set.cards.size} cards · ${set.topic}"
                    },
                    Type.small, colors.ink2, maxLines = 1,
                )
            }
            IconBtn(if (set.saved) Icons.kept else Icons.keep, if (set.saved) "Remove from saved" else "Save this set", if (set.saved) colors.ink else colors.ink2) { v.act.toggleSaved(set.id) }
        }
    }
}

@Composable
fun SetIntroScreen(v: View, setId: String) {
    val set = v.s.reading.firstOrNull { it.id == setId }
    if (set == null) {
        LaunchedEffect(Unit) { v.nav.back() }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            IconBtn(Icons.back, "Back") { v.nav.back() }
            Fill()
            IconBtn(if (set.saved) Icons.kept else Icons.keep, if (set.saved) "Remove from saved" else "Save this set") { v.act.toggleSaved(set.id) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val picture = set.picture()
            Box(Modifier.border(1.dp, colors.outline, RoundedCornerShape(24.dp))) { Cover(picture?.image.orEmpty(), picture?.imageCredit.orEmpty(), set.id, ratio = 2f, radius = 24.dp) }
            Gap(14.dp)
            T("Set ${set.number} · ${set.topic} · ${set.cards.size} cards · about ${set.minutes} min", Type.small, colors.ink2, Modifier.padding(horizontal = 4.dp))
            Gap(4.dp)
            T(set.title, Type.display, modifier = Modifier.padding(horizontal = 4.dp))
            Gap(16.dp)
            Block {
                T("Why it matters", Type.small.copy(fontWeight = Type.label.fontWeight))
                Gap(6.dp)
                T(set.why, Type.body, colors.ink)
            }
            Gap(12.dp)
            Block(padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                set.cards.forEachIndexed { i, card ->
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${i + 1}", Type.monoSmall, colors.ink2, Modifier.width(30.dp))
                        T(card.title, Type.body, colors.ink, Modifier.weight(1f))
                        if (card.seen) Icon(Icons.check, "Read", Modifier.size(16.dp), colors.ink)
                    }
                }
            }
            Gap(16.dp)
        }
        val next = set.cards.indexOfFirst { !it.seen }
        Filled(
            when { set.finished -> "Read again"; set.started && next >= 0 -> "Continue at card ${next + 1}"; else -> "Start set" },
            colors.ink, { v.nav.go(Route.Reader(set.id)) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), ink = colors.onInk, height = 52.dp,
        )
    }
}

// ---- reader ----

@Composable
fun ReaderScreen(v: View, setId: String, answerFrom: Long? = null) {
    val set = v.s.reading.firstOrNull { it.id == setId }
    if (set == null) {
        LaunchedEffect(Unit) { v.nav.back() }
        return
    }
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) {
        SetDone(v, set)
        return
    }
    val start = set.cards.indexOfFirst { !it.seen }.let { if (it < 0) 0 else it }
    val pager = rememberPagerState(initialPage = start) { set.cards.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val card = set.cards[page]
    LaunchedEffect(page) { v.act.markSeen(set.id, card.id) }
    // The words picked out of the card, waiting above the message box.
    var quote by rememberSaveable(page) { mutableStateOf("") }
    // Set once a question is sent from this card: the id of the last message before it.
    // The answer sheet shows what came after.
    var asked by rememberSaveable(page) { mutableStateOf(answerFrom) }
    fun ask(text: String) {
        if (asked == null) asked = v.app.store.lastMessage(Area.READ)?.id ?: 0L
        v.act.askAboutCard(set, card, text, quote)
        quote = ""
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().then(if (asked != null) Modifier.alpha(0.35f) else Modifier)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.close, "Close") { v.nav.back() }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(set.title, Type.small, colors.ink2, Modifier.weight(1f), maxLines = 1)
                        T("${page + 1} / ${set.cards.size}", Type.monoSmall, colors.ink2)
                    }
                    Gap(6.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        set.cards.indices.forEach { i ->
                            Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (i <= page) colors.ink else colors.surface3))
                        }
                    }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp, userScrollEnabled = asked == null) { i ->
                CardFace(set.cards[i]) { quote = it }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Icons.back, "Previous card", enabled = page > 0) { scope.launch { pager.animateScrollToPage(page - 1) } }
                Gap(8.dp)
                Toggle("Unclear", Icons.unclear, card.unclear, Modifier.weight(1f)) { v.act.toggleUnclear(set.id, card.id) }
                Gap(8.dp)
                Toggle(if (card.kept) "Kept" else "Keep", if (card.kept) Icons.kept else Icons.keep, card.kept, Modifier.weight(1f)) { v.act.toggleKept(set.id, card.id) }
                Gap(8.dp)
                val last = page == set.cards.lastIndex
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(colors.ink)
                        .clickable(role = Role.Button, onClickLabel = if (last) "Finish set" else "Next card") {
                            when {
                                !last -> scope.launch { pager.animateScrollToPage(page + 1) }
                                set.finished -> v.nav.back()
                                else -> { v.act.finishSet(set.id); done = true }
                            }
                        },
                    Alignment.Center,
                ) { Icon(if (last) Icons.check else Icons.next, null, Modifier.size(22.dp), colors.onInk) }
            }
            if (asked == null) AskBar(
                if (quote.isEmpty()) "Ask about this card" else "Ask about it, or just send the quote", allowEmpty = quote.isNotEmpty(),
                above = {
                    ModelChip(v.s, v.act::setModel, v.act::loadModelLists)
                    if (quote.isNotEmpty()) {
                        Gap(8.dp)
                        QuoteLine(quote) { quote = "" }
                    }
                },
            ) { text -> ask(text) }
        }
        val since = asked
        if (since != null) AnswerSheet(v, since, quote, { quote = it }, ::ask, Modifier.align(Alignment.BottomCenter)) { asked = null }
    }
    BackHandler(asked != null) { asked = null }
}

/** The answer to a question from a card, over the card, so the place in the set is kept. */
@Composable
private fun AnswerSheet(v: View, since: Long, quote: String, onQuote: (String) -> Unit, onAsk: (String) -> Unit, modifier: Modifier, onClose: () -> Unit) {
    val revision by v.app.store.chatRevision.collectAsStateWithLifecycle()
    val messages = remember(revision, since) { v.app.store.messages(Area.READ).filter { it.id > since } }
    val task = Tasks.chat(Area.READ.id)
    val run = v.running[task]
    val error = v.errors[task]
    val list = rememberLazyListState()
    LaunchedEffect(messages.size, run?.steps?.size, error) {
        val count = list.layoutInfo.totalItemsCount
        if (count > 0) list.animateScrollToItem(count - 1)
    }
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    Column(modifier.fillMaxWidth().fillMaxHeight(0.72f).clip(shape).background(colors.bg.copy(alpha = 0.97f)).border(1.dp, colors.outline, shape)) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), Alignment.Center) { Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(colors.outline2)) }
        Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Ask about this", Type.label, modifier = Modifier.weight(1f))
            IconBtn(Icons.expand, "Open in Read chat") { v.nav.go(Route.Thread(Area.READ)) }
            IconBtn(Icons.close, "Close the answer", onClick = onClose)
        }
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages, key = { it.id }) { m -> Bubble(v, m, onQuote) }
            if (run != null) item("run") { Thinking(Area.READ, run) { Tasks.stop(task) } }
            if (error != null && run == null) item("error") { Fail(v, task, "Couldn't answer") }
        }
        AskBar(
            if (quote.isEmpty()) "Ask a follow-up" else "Ask about it, or just send the quote", allowEmpty = quote.isNotEmpty(),
            above = if (quote.isEmpty()) null else { { QuoteLine(quote) { onQuote("") } } },
        ) { text -> if (run == null) onAsk(text) }
    }
}

@Composable
private fun CardFace(card: Card, onAsk: (String) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 14.dp).glass(shape, strong = true).verticalScroll(rememberScrollState()).padding(10.dp)) {
        Cover(card.image, card.imageCredit, card.id, ratio = 2.4f)
        Column(Modifier.padding(horizontal = 10.dp)) {
            if (card.image.isNotEmpty()) {
                Gap(6.dp)
                T("Picture: Wikipedia, ${card.imageCredit}", Type.tab, colors.ink3, maxLines = 1)
            }
            Gap(14.dp)
            T(card.title, Type.cardTitle)
            Gap(12.dp)
            Askable(Area.READ, onAsk) {
                Column {
                    card.body.split("\n").filter { it.isNotBlank() }.forEach { paragraph ->
                        T(paragraph.trim(), Type.cardBody, colors.ink)
                        Gap(10.dp)
                    }
                    if (card.takeaway.isNotBlank()) {
                        Gap(6.dp)
                        T("Takeaway", Type.small.copy(fontWeight = Type.label.fontWeight))
                        Gap(2.dp)
                        T(card.takeaway, Type.body, colors.ink)
                    }
                }
            }
            Gap(10.dp)
        }
    }
}

@Composable
private fun RoundBtn(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).glass(CircleShape, strong = true).clickable(enabled, onClickLabel = label, role = Role.Button, onClick = onClick), Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), if (enabled) colors.ink else colors.ink3)
    }
}

@Composable
private fun Toggle(text: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(48.dp).clip(CircleShape).background(if (on) colors.read.soft else colors.paper).border(1.dp, colors.outline, CircleShape).clickable(role = Role.Switch, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(18.dp), colors.ink)
        Gap(8.dp)
        T(text, Type.label, colors.ink)
    }
}

@Composable
private fun SetDone(v: View, set: ReadingSet) {
    val kept = set.cards.filter { it.kept }
    val unclear = set.cards.filter { it.unclear }
    val run = v.running[Tasks.READING]
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { IconBtn(Icons.close, "Close") { v.nav.tab(1) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Presence(PresenceState.Done, Area.READ, 72.dp)
            Gap(12.dp)
            T("Set finished", Type.display)
            Gap(8.dp)
            T("${set.title} · ${kept.size} kept · ${unclear.size} unclear", Type.small, colors.ink2, align = TextAlign.Center)
            Gap(18.dp)
            if (kept.isNotEmpty()) Block(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                T("Kept", Type.small.copy(fontWeight = Type.label.fontWeight))
                kept.forEach { card ->
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        T("${set.cards.indexOf(card) + 1}", Type.monoSmall, colors.ink2, Modifier.width(28.dp))
                        T(card.title, Type.bodyL, modifier = Modifier.weight(1f))
                        Icon(Icons.kept, null, Modifier.size(18.dp), colors.ink)
                    }
                }
            }
            unclear.forEach { card ->
                Gap(12.dp)
                Block {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.unclear, null, Modifier.size(18.dp), colors.ink2)
                        Gap(10.dp)
                        T("Card ${set.cards.indexOf(card) + 1} was unclear", Type.label)
                    }
                    T(card.title, Type.body, colors.ink2, Modifier.padding(start = 28.dp, top = 2.dp))
                    Gap(4.dp)
                    Plain("Explain it again", colors.ink, {
                        v.nav.go(Route.Thread(Area.READ))
                        v.act.ask(Area.READ, "Explain this card from the set \"${set.title}\" again, in a different way: ${card.title}")
                    }, Modifier.padding(start = 16.dp))
                }
            }
            Gap(12.dp)
            Block(padding = PaddingValues(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(if (set.saved) "This set is saved" else "Keep this whole set?", Type.label)
                        T("Saved sets stay under Saved in Read.", Type.small, colors.ink2)
                    }
                    IconBtn(if (set.saved) Icons.kept else Icons.keep, "Save this set") { v.act.toggleSaved(set.id) }
                }
            }
            Gap(14.dp)
            when {
                run != null -> StepsCard("Writing new sets for your shelf", run, colors.read, "They appear in Read as each one is written.", onStop = { Tasks.stop(Tasks.READING) }, area = Area.READ)
                v.errors[Tasks.READING] != null -> FailCard(v, Tasks.READING, "Couldn't write new sets")
                else -> RefillLine(v.s, Modifier.fillMaxWidth())
            }
            Gap(16.dp)
        }
        Filled("Back to the shelf", colors.ink, { v.nav.tab(1) }, Modifier.fillMaxWidth().padding(16.dp), ink = colors.onInk, height = 52.dp)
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
    Column(Modifier.fillMaxSize()) {
        TopBar("Library", onBack = { v.nav.back() }, area = Area.READ)
        CountTabs(listOf("Kept" to kept.size, "Unclear" to unclear.size), tab, colors.read) { tab = it }
        val topics = v.s.reading.map { it.topic }.distinct()
        if (topics.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("") + topics).forEach { name ->
                    val on = name == topic
                    Box(Modifier.height(36.dp).clip(CircleShape).background(if (on) colors.ink else colors.surface).border(1.dp, if (on) colors.ink else colors.outline, CircleShape).clickable { topic = name }.padding(horizontal = 14.dp), Alignment.Center) {
                        T(name.ifEmpty { "All" }, Type.chip, if (on) colors.onInk else colors.ink)
                    }
                }
            }
        } else Gap(12.dp)
        val cards = (if (tab == 0) kept else unclear).filter { topic.isEmpty() || it.first.topic == topic }
        if (cards.isEmpty()) {
            Empty(
                Area.READ, listOf(Icons.keep, Icons.unclear)[tab],
                listOf("Nothing kept yet", "Nothing marked unclear")[tab],
                listOf("Tap Keep on a card worth coming back to. It is collected here.", "Mark a card unclear and a later set explains it again in a different way.")[tab],
            )
            return@Column
        }
        // One panel holds the whole list, as on the design: rows, not cards.
        Column(Modifier.weight(1f).padding(horizontal = 16.dp).padding(bottom = 16.dp).glass(RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            cards.forEach { (set, card) ->
                Row(Modifier.fillMaxWidth().clickable { v.nav.go(Route.SetIntro(set.id)) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(card.image, card.imageCredit, card.id, Modifier.width(48.dp), ratio = 1f, radius = 12.dp)
                    Gap(14.dp)
                    Column(Modifier.weight(1f)) {
                        T(card.title, Type.listSerif, maxLines = 2)
                        T(set.title, Type.small, colors.ink2, maxLines = 1)
                    }
                    Gap(8.dp)
                    Icon(if (tab == 0) Icons.kept else Icons.unclear, null, Modifier.size(18.dp), colors.ink)
                }
            }
        }
    }
}
