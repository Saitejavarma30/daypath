package app.daypath

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.daypath.ai.Ai
import app.daypath.ai.Ask
import app.daypath.ai.Assistant
import app.daypath.ai.Backend
import app.daypath.ai.Failure
import app.daypath.ai.Provider
import app.daypath.ai.Reply
import app.daypath.ai.Turn
import app.daypath.ai.Usage
import app.daypath.data.Card
import app.daypath.data.ReadingSet
import app.daypath.ai.Prompts
import app.daypath.data.Area
import app.daypath.data.KeySlot
import app.daypath.ui.DaypathTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Moves between every screen the way taps do, with work running and without. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class TabsTest {
    @get:Rule val rule = createComposeRule()
    private val app: App get() = ApplicationProvider.getApplicationContext()

    @Test
    fun listsAndPlacesAreKeptTickedOffAndReplaced() {
        val act = app.actions
        act.addTodo("", "Call the bank")
        act.addTodo("Shopping", "Milk")
        assertEquals(listOf("To do", "Shopping"), app.store.state.value.todos.map { it.list })
        assertEquals("Call the bank", act.completeTodo("the bank call")?.text ?: act.completeTodo("call the bank")?.text)
        assertEquals(1, app.store.state.value.todos.count { it.done })
        assertNull(act.completeTodo("something else entirely"))
        act.clearDoneTodos()
        assertEquals(listOf("Milk"), app.store.state.value.todos.map { it.text })
        act.setPlace("Keys", "Top drawer")
        act.setPlace("keys", "Bag")
        assertEquals(listOf("Bag"), app.store.state.value.places.map { it.place })
        act.addLog("Water", "2 glasses", "")
        assertEquals("Water", app.store.state.value.logs.single().tracker)
        val context = Prompts.chatContext(app.store.state.value, System.currentTimeMillis(), Area.MAIN, "skill", emptyList())
        assertTrue(context.contains("keys: Bag"))
        assertTrue(context.contains("Shopping: Milk"))
        assertEquals(listOf("update_profile", "add_todo", "complete_todo", "remember_place", "log_tracker", "hand_over"), Assistant.tools(Area.MAIN).map { it.name })
    }

    @Test
    fun aRejectedKeyIsPausedAndTheNextCompanyAnswers() {
        class Fake(val fail: Failure.Kind?) : Backend {
            val asked = ArrayList<String>()
            override fun models(key: String) = listOf("gemini-4-pro")
            override fun send(key: String, model: String, ask: Ask): Reply {
                asked += model
                fail?.let { throw Failure(it, "no") }
                return Reply("hello", emptyList(), null, Usage(input = 1_000_000))
            }
        }
        val claude = Fake(Failure.Kind.BAD_KEY)
        val gemini = Fake(null)
        app.store.update { it.copy(keys = listOf(KeySlot("c", "Personal"), KeySlot("g", "Gemini 1", provider = "gemini")), profile = it.profile.copy(model = "claude-opus-5-5")) }
        val ai = Ai(app.store, { "secret" }, mapOf(Provider.CLAUDE to claude, Provider.GEMINI to gemini, Provider.OPENAI to Fake(null)))
        val reply = kotlinx.coroutines.runBlocking { ai.send("chat", Ask("s", listOf(Turn.User("hi")))) }
        assertEquals("hello", reply.text)
        assertEquals(listOf("claude-opus-5-5"), claude.asked)
        assertEquals(listOf("gemini-4-pro"), gemini.asked)
        val keys = app.store.state.value.keys
        assertTrue(keys[0].blockedWhy.contains("Claude rejected"))
        assertEquals(listOf("gemini-4-pro"), keys[1].models)
        assertEquals(1.5, keys[1].spentUsd, 1e-9)
    }

    @Test
    fun aQuestionFromACardLandsInTheReadingThread() {
        val card = Card("c1", "Why rerankers are slow", "A cross-encoder reads both.", "Judge each stage.")
        val set = ReadingSet("s1", 1, "AI", "Rerankers", "why", listOf(card), 1)
        app.actions.askAboutCard(set, card, "what is a cross-encoder?")
        assertEquals("On \"Why rerankers are slow\": what is a cross-encoder?", app.store.messages(Area.READ).single().text)
        app.actions.setModel("gemini-4-pro")
        assertEquals("gemini-4-pro", app.store.state.value.profile.model)
    }

    @Test
    fun theJobsChatCanAddOpeningsItself() {
        val json = """{"jobs":[{"title":"AI engineer","company":"Acme","location":"Remote","url":"https://jobs.micro1.ai/post/1","source":"micro1","posted":"1 day ago","fit":"Contract"},{"title":"No link","company":"X","location":"","url":"","source":"","posted":"","fit":""}]}"""
        assertEquals(1, app.planner.addJobs(json))
        assertEquals(0, app.planner.addJobs(json))
        assertEquals("Acme", app.store.state.value.jobs.single().company)
    }

    @Test
    fun switchingTabsNeverCrashes() {
        app.store.update { it.copy(keys = listOf(KeySlot("k", "Personal"))) }
        val nav = Nav()
        rule.setContent { DaypathTheme { DaypathApp(app, nav) } }
        rule.waitForIdle()
        listOf(Tasks.READING, Tasks.WORKOUT, Tasks.JOBS).forEach { Tasks.run(it, "Working") { awaitCancellation() } }
        repeat(3) {
            for (i in listOf(1, 0, 2, 0, 3, 4, 0, 4, 3, 2, 1, 0)) {
                rule.runOnUiThread { nav.tab(i) }
                rule.waitForIdle()
            }
            rule.runOnUiThread { nav.go(Route.Thread(Area.MAIN)); nav.go(Route.Settings) }
            rule.waitForIdle()
            rule.runOnUiThread { nav.back(); nav.back(); nav.go(Route.Library); nav.go(Route.History); nav.go(Route.SetIntro("missing")); nav.go(Route.Todos); nav.go(Route.Tracker) }
            rule.waitForIdle()
            listOf(Tasks.READING, Tasks.WORKOUT, Tasks.JOBS).forEach { Tasks.stop(it) }
        }
    }
}
