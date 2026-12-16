package app.daypath.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.daypath.Actions
import app.daypath.Tasks
import app.daypath.ai.Planner
import app.daypath.data.AppState
import app.daypath.data.JobStatus
import app.daypath.data.ReadingSet
import kotlinx.coroutines.launch
import java.util.Locale

val screenPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)

fun usd(amount: Double): String = String.format(Locale.US, "$%.2f", amount)

fun ago(then: Long, now: Long = System.currentTimeMillis()): String {
    if (then <= 0) return "never"
    val minutes = (now - then) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60} h ago"
        else -> "${minutes / (60 * 24)} d ago"
    }
}

@Composable
fun TodayScreen(
    state: AppState,
    busy: Set<String>,
    errors: Map<String, String>,
    actions: Actions,
    goTo: (Int) -> Unit,
    openSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(screenPadding)) {
        if (state.keys.isEmpty()) {
            Text("Set up", style = MaterialTheme.typography.headlineSmall)
            Gap(8)
            Text(
                "Add a Claude API key, then say what you study, how you train and what work you are looking for. Everything else is written from that.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Gap(16)
            MainButton("Open settings", onClick = openSettings)
            Gap(28)
            Rule()
            Gap(20)
        }

        val lastFinished = maxOf(
            state.reading.maxOfOrNull { it.finishedAt } ?: 0,
            state.workouts.maxOfOrNull { it.finishedAt } ?: 0,
        )
        val away = Planner.daysBetween(lastFinished, System.currentTimeMillis())
        if (lastFinished > 0 && away >= 2) {
            Muted("Last session was $away days ago. Everything is where you left it.")
            Gap(20)
        }

        // Reading
        val set = state.reading.firstOrNull { !it.finished }
        TodayBlock(
            label = "Read",
            title = when {
                set != null -> set.title
                Tasks.READING in busy -> "Writing the next set"
                !state.profile.readingReady -> "No subjects yet"
                else -> "Next set not written"
            },
            detail = when {
                set != null -> "Set ${set.number}, ${set.topic}. ${set.unseen} of ${set.cards.size} cards left."
                !state.profile.readingReady -> "Add what you are studying in Settings."
                else -> state.reading.lastOrNull()?.let { "Last finished: ${it.title}." } ?: ""
            },
            error = errors[Tasks.READING],
            onOpen = { goTo(1) },
        )

        // Gym
        val workout = state.workouts.firstOrNull { !it.finished }
        TodayBlock(
            label = "Train",
            title = when {
                workout != null -> workout.name
                Tasks.WORKOUT in busy -> "Planning the next session"
                !state.profile.gymReady -> "No training goal yet"
                else -> "Next session not planned"
            },
            detail = when {
                workout != null -> "Session ${workout.number}, ${workout.focus}. ${workout.exercises.count { it.done }} of ${workout.exercises.size} done."
                !state.profile.gymReady -> "Add your goal and equipment in Settings."
                else -> state.workouts.lastOrNull()?.let { "Last finished: ${it.name}, effort ${it.effort} of 5." } ?: ""
            },
            error = errors[Tasks.WORKOUT],
            onOpen = { goTo(2) },
        )

        // Jobs
        val newJobs = state.jobs.filter { it.status == JobStatus.NEW }
        TodayBlock(
            label = "Jobs",
            title = when {
                Tasks.JOBS in busy -> "Searching"
                !state.profile.jobsReady -> "No roles set yet"
                newJobs.isEmpty() -> "Nothing new"
                newJobs.size == 1 -> "1 new opening"
                else -> "${newJobs.size} new openings"
            },
            detail = when {
                !state.profile.jobsReady -> "Add the roles you want in Settings."
                newJobs.isNotEmpty() -> newJobs.take(2).joinToString("\n") { "${it.title}, ${it.company}" } +
                    "\nLast searched ${ago(state.lastJobSearchAt)}."
                else -> "Last searched ${ago(state.lastJobSearchAt)}."
            },
            error = errors[Tasks.JOBS],
            onOpen = { goTo(3) },
        )

        if (state.keys.isNotEmpty()) {
            Muted("Spent this month, estimated: ${usd(Actions.spentThisMonth(state))} of ${usd(state.totalLimitUsd)}.")
        }
    }
}

@Composable
private fun TodayBlock(label: String, title: String, detail: String, error: String?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Label(label)
        Gap(6)
        Text(title, style = MaterialTheme.typography.headlineSmall)
        if (detail.isNotBlank()) {
            Gap(4)
            Muted(detail)
        }
        ErrorLine(error)
        Gap(18)
        Rule()
        Gap(18)
    }
}

@Composable
fun ReadScreen(
    state: AppState,
    busy: Set<String>,
    errors: Map<String, String>,
    actions: Actions,
    openSettings: () -> Unit,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    val kept = remember(state.reading) {
        state.reading.flatMap { set -> set.cards.filter { it.kept }.map { set to it } }.reversed()
    }
    Column(Modifier.fillMaxSize()) {
        Choices(
            listOf("Current", "Kept (${kept.size})", "Finished (${state.reading.count { it.finished }})"),
            view,
            Modifier.padding(horizontal = 16.dp),
        ) { view = it }
        Rule()
        when (view) {
            1 -> LazyColumn(contentPadding = screenPadding) {
                if (kept.isEmpty()) item { Muted("Cards you keep are collected here.") }
                items(kept, key = { it.second.id }) { (set, card) ->
                    Label(set.topic)
                    Gap(4)
                    Text(card.title, style = MaterialTheme.typography.titleMedium)
                    Gap(4)
                    Text(card.body, style = MaterialTheme.typography.bodyMedium)
                    if (card.takeaway.isNotBlank()) {
                        Gap(6)
                        Muted(card.takeaway)
                    }
                    PlainButton("Remove") { actions.toggleKept(set.id, card.id) }
                    Rule()
                    Gap(14)
                }
            }
            2 -> LazyColumn(contentPadding = screenPadding) {
                val done = state.reading.filter { it.finished }.reversed()
                if (done.isEmpty()) item { Muted("Finished sets are listed here in order.") }
                items(done, key = { it.id }) { set ->
                    Muted("Set ${set.number}, ${set.topic}")
                    Text(set.title, style = MaterialTheme.typography.titleMedium)
                    Gap(4)
                    Muted(set.cards.joinToString("  /  ") { it.title })
                    Gap(12)
                    Rule()
                    Gap(12)
                }
            }
            else -> {
                val set = state.reading.firstOrNull { !it.finished }
                when {
                    set != null -> CardPager(set, actions)
                    !state.profile.readingReady -> Column(Modifier.padding(screenPadding)) {
                        Text("Add your subjects first", style = MaterialTheme.typography.headlineSmall)
                        Gap(8)
                        Muted("List what you are studying in Settings and the first set will be written from it.")
                        Gap(16)
                        MainButton("Open settings", onClick = openSettings)
                    }
                    else -> NextSetForm(state, Tasks.READING in busy, errors[Tasks.READING], actions)
                }
            }
        }
    }
}

@Composable
private fun NextSetForm(state: AppState, working: Boolean, error: String?, actions: Actions) {
    var request by rememberSaveable { mutableStateOf("") }
    val number = (state.reading.maxOfOrNull { it.number } ?: 0) + 1
    Column(Modifier.padding(screenPadding)) {
        Text("Set $number", style = MaterialTheme.typography.headlineSmall)
        Gap(8)
        if (working) {
            Working("Writing it now. This takes about a minute.")
        } else {
            Muted(
                state.reading.lastOrNull()?.let { "Follows on from \"${it.title}\"." }
                    ?: "The first set starts from the basics of your first subject.",
            )
            Gap(16)
            Field(request, { request = it }, "Anything specific to cover", help = "Optional. Leave empty to continue the sequence.")
            Gap(12)
            MainButton("Write set $number") { actions.writeNextSet(request) }
        }
        ErrorLine(error)
    }
}

@Composable
private fun CardPager(set: ReadingSet, actions: Actions) {
    val pager = rememberPagerState(
        initialPage = set.cards.indexOfFirst { !it.seen }.coerceAtLeast(0),
        pageCount = { set.cards.size },
    )
    val scope = rememberCoroutineScope()
    val current = set.cards.getOrNull(pager.currentPage)
    LaunchedEffect(pager.settledPage, set.id) {
        set.cards.getOrNull(pager.settledPage)?.let { actions.markSeen(set.id, it.id) }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
            Label("Set ${set.number}  /  ${set.topic}")
            Gap(4)
            Text(set.title, style = MaterialTheme.typography.titleMedium)
            if (set.why.isNotBlank()) Muted(set.why)
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 12.dp) { page ->
            val card = set.cards[page]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp)) {
                Text(card.title, style = MaterialTheme.typography.headlineSmall)
                Gap(14)
                Text(card.body, style = MaterialTheme.typography.bodyLarge)
                if (card.takeaway.isNotBlank()) {
                    Gap(20)
                    Rule(Modifier.width(40.dp))
                    Gap(12)
                    Text(card.takeaway, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Rule()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Muted("${pager.currentPage + 1} of ${set.cards.size}")
            Spacer(Modifier.weight(1f))
            if (current != null) {
                LineButton(if (current.unclear) "Marked unclear" else "Unclear", selected = current.unclear) {
                    actions.toggleUnclear(set.id, current.id)
                }
                LineButton(if (current.kept) "Kept" else "Keep", selected = current.kept) {
                    actions.toggleKept(set.id, current.id)
                }
            }
            if (pager.currentPage == set.cards.lastIndex) {
                MainButton("Finish") { actions.finishSet(set.id) }
            } else {
                MainButton("Next") { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
            }
        }
    }
}
