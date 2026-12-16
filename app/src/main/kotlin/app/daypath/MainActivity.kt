package app.daypath

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.ui.BottomNav
import app.daypath.ui.ChatsScreen
import app.daypath.ui.DaypathTheme
import app.daypath.ui.GlowBackground
import app.daypath.ui.HistoryScreen
import app.daypath.ui.HomeScreen
import app.daypath.ui.JobsScreen
import app.daypath.ui.LibraryScreen
import app.daypath.ui.ReadScreen
import app.daypath.ui.ReaderScreen
import app.daypath.ui.SetIntroScreen
import app.daypath.ui.SettingsScreen
import app.daypath.ui.SetupKeyScreen
import app.daypath.ui.ThreadScreen
import app.daypath.ui.TodosScreen
import app.daypath.ui.TrackerScreen
import app.daypath.ui.TrainScreen
import app.daypath.ui.colors

sealed interface Route {
    data object Home : Route
    data object Read : Route
    data class SetIntro(val setId: String) : Route
    /** [answerFrom] opens the reader with the answer sheet up, showing the Read thread after that message id. */
    data class Reader(val setId: String, val answerFrom: Long? = null) : Route
    data object Library : Route
    data object Train : Route
    data object History : Route
    data object Jobs : Route
    data object Chats : Route
    data class Thread(val area: Area) : Route
    data object Settings : Route
    data object Todos : Route
    data object Tracker : Route

    /** Index of the bottom tab this screen sits under, or null when the bar is hidden. */
    val tab: Int?
        get() = when (this) {
            Home -> 0
            Read, Library -> 1
            Train, History -> 2
            Jobs -> 3
            Chats -> 4
            else -> null
        }

    /** The area whose colour the screen takes. */
    val tint: Area
        get() = when (this) {
            Read, Library, is SetIntro, is Reader -> Area.READ
            Train, History -> Area.TRAIN
            Jobs -> Area.JOBS
            is Thread -> area
            else -> Area.MAIN
        }

    companion object {
        /** Built on each call. A stored list here was filled while these objects were still
         *  being created, which left empty slots in it and crashed the app on a tab change. */
        fun tabs(): List<Route> = listOf(Home, Read, Train, Jobs, Chats)
    }
}

class Nav(start: Route = Route.Home) {
    val stack = mutableStateListOf(start)
    val top: Route get() = stack.last()

    fun go(route: Route) {
        if (top != route) stack.add(route)
    }

    fun tab(index: Int) {
        stack.clear()
        stack.add(Route.tabs()[index])
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
}

/** What every screen is handed: the state, what is running, what failed, and where to send actions. */
class View(
    val s: AppState,
    val running: Map<String, Run>,
    val errors: Map<String, String>,
    val nav: Nav,
    val act: Actions,
    val app: App,
    /** For failed work, a key from another company that could do it: id and label. */
    val backups: Map<String, Pair<String, String>> = emptyMap(),
)

class MainActivity : ComponentActivity() {
    private val nav = Nav()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openTab(intent?.getIntExtra(EXTRA_TAB, -1) ?: -1)
        val app = application as App
        app.actions.prepare()
        setContent {
            val theme by app.store.state.map { it.theme }.collectAsStateWithLifecycle(app.store.state.value.theme)
            val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            // Status and navigation bar icons follow the app's theme, not the phone's.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            DaypathTheme(dark) { DaypathApp(app, nav) }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        openTab(intent.getIntExtra(EXTRA_TAB, -1))
    }

    private fun openTab(index: Int) {
        if (index in Route.tabs().indices) nav.tab(index)
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}

@Composable
fun DaypathApp(app: App, nav: Nav) {
    val state by app.store.state.collectAsStateWithLifecycle()
    val running by Tasks.running.collectAsStateWithLifecycle()
    val errors by Tasks.errors.collectAsStateWithLifecycle()
    val backups by Tasks.backups.collectAsStateWithLifecycle()
    val view = View(state, running, errors, nav, app.actions, app, backups)

    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    // A question handed to another thread takes the screen with it.
    LaunchedEffect(Unit) {
        app.actions.moves.collect { area -> if (nav.top is Route.Thread) nav.go(Route.Thread(area)) }
    }

    Surface(Modifier.fillMaxSize(), color = colors.bg, contentColor = colors.ink) {
        GlowBackground(if (state.keys.isEmpty()) Area.MAIN else nav.top.tint)
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
            if (state.keys.isEmpty()) {
                SetupKeyScreen(view)
                return@Column
            }
            val route = nav.top
            Box(Modifier.weight(1f)) {
                when (route) {
                    Route.Home -> HomeScreen(view)
                    Route.Read -> ReadScreen(view)
                    is Route.SetIntro -> SetIntroScreen(view, route.setId)
                    is Route.Reader -> ReaderScreen(view, route.setId, route.answerFrom)
                    Route.Library -> LibraryScreen(view)
                    Route.Train -> TrainScreen(view)
                    Route.History -> HistoryScreen(view)
                    Route.Jobs -> JobsScreen(view)
                    Route.Chats -> ChatsScreen(view)
                    is Route.Thread -> ThreadScreen(view, route.area)
                    Route.Settings -> SettingsScreen(view)
                    Route.Todos -> TodosScreen(view)
                    Route.Tracker -> TrackerScreen(view)
                }
            }
            route.tab?.let { BottomNav(it) { index -> nav.tab(index) } }
        }
    }
}
