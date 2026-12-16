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
import androidx.compose.runtime.CompositionLocalProvider
import app.daypath.ui.DaypathTheme
import app.daypath.ui.LocalStill
import kotlinx.coroutines.awaitCancellation
import app.daypath.data.Daily
import app.daypath.ui.quoteOf
import app.daypath.ai.NeedsOtherCompany
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.daypath.ui.Askable
import kotlinx.coroutines.launch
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
        assertEquals(listOf("update_profile", "add_todo", "complete_todo", "remember_place", "log_tracker", "add_daily", "log_daily", "hand_over"), Assistant.tools(Area.MAIN).map { it.name })
    }

    @Test
    fun aRejectedKeyIsPausedAndAnotherCompanyIsOnlyUsedWhenAskedFor() {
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
        val ask = Ask("s", listOf(Turn.User("hi")))
        val refused = runCatching { kotlinx.coroutines.runBlocking { ai.send("chat", ask) } }.exceptionOrNull()
        assertTrue(refused is NeedsOtherCompany)
        assertEquals("g", (refused as NeedsOtherCompany).keyId)
        assertEquals(listOf("claude-opus-5-5"), claude.asked)
        assertTrue(gemini.asked.isEmpty())
        // Saying yes moves the model to the other company, and then its key answers.
        app.actions.setModel("gemini")
        val reply = kotlinx.coroutines.runBlocking { ai.send("chat", ask) }
        assertEquals("hello", reply.text)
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
        assertEquals("On \"Why rerankers are slow\": what is a cross-encoder?", app.store.messages(Area.READ).last().text)
        app.actions.setModel("gemini-4-pro")
        assertEquals("gemini-4-pro", app.store.state.value.profile.model)
    }

    @Test
    fun selectingTextOffersToAskAboutIt() {
        // A real selection opens handle windows the test runtime cannot close, so this
        // stands in for the selection: it shows the menu the way selected text does, with a
        // copy that writes to whichever clipboard the text toolkit uses.
        var asked = ""
        var show: ((Boolean) -> Unit)? = null
        rule.setContent {
            DaypathTheme {
                CompositionLocalProvider(LocalStill provides true) {
                    androidx.compose.foundation.layout.Column {
                        Askable(Area.READ, { asked = it }, floating = false) {
                            val toolbar = androidx.compose.ui.platform.LocalTextToolbar.current
                            val manager = androidx.compose.ui.platform.LocalClipboardManager.current
                            val clipboard = androidx.compose.ui.platform.LocalClipboard.current
                            val scope = androidx.compose.runtime.rememberCoroutineScope()
                            show = { old ->
                                toolbar.showMenu(androidx.compose.ui.geometry.Rect(0f, 0f, 10f, 10f), onCopyRequested = {
                                    if (old) manager.setText(androidx.compose.ui.text.AnnotatedString("a stop rule"))
                                    else scope.launch { clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText("", "a budget of steps"))) }
                                })
                            }
                        }
                    }
                }
            }
        }
        val phone = app.getSystemService(android.content.ClipboardManager::class.java)
        listOf(true to "a stop rule", false to "a budget of steps").forEach { (old, words) ->
            rule.runOnIdle { show!!(old) }
            rule.onNodeWithText("Ask about this").performClick()
            rule.waitForIdle()
            assertEquals(words, asked)
            // Asking never puts the words on the phone's clipboard.
            assertTrue(phone.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() != words)
        }
        // Copy still copies.
        rule.runOnIdle { show!!(true) }
        rule.onNodeWithText("Copy").performClick()
        rule.waitForIdle()
        assertEquals("a stop rule", phone.primaryClip!!.getItemAt(0).text.toString())
    }

    @Test
    fun pickedOutWordsTravelWithTheQuestion() {
        val card = Card("c1", "Stop rules", "Give the loop a rule it can check.", "Stop on a test.")
        val set = ReadingSet("s1", 1, "AI", "Agents", "why", listOf(card), 1)
        app.actions.askAboutCard(set, card, "for a support bot?", quote = "a rule it  can check")
        val sent = app.store.messages(Area.READ).last().text
        assertEquals("On \"Stop rules\": \u201ca rule it can check\u201d\nfor a support bot?", sent)
        assertEquals("a rule it can check" to "for a support bot?", quoteOf(sent))
        // The quote can go alone.
        app.actions.askAboutQuote(Area.MAIN, "context window", "")
        assertEquals("context window" to "", quoteOf(app.store.messages(Area.MAIN).last().text))
        assertEquals("" to "plain question", quoteOf("plain question"))
    }

    @Test
    fun dailyItemsAreTickedCountedAndTickThemselves() {
        val act = app.actions
        val day = Daily.today()
        app.store.update { it.copy(dailies = Daily.starters()) }
        fun daily(id: String) = app.store.state.value.dailies.first { it.id == id }
        act.markDaily("water"); act.markDaily("water")
        assertEquals(2, daily("water").count(day))
        assertTrue(!daily("water").met(day))
        assertEquals(5, act.logDaily("water", 3)!!.count(day))
        val stretch = act.addDaily("Stretch")!!
        act.markDaily(stretch.id)
        assertTrue(daily(stretch.id).met(day))
        act.markDaily(stretch.id)
        assertTrue(!daily(stretch.id).met(day))
        assertEquals(stretch.id, act.addDaily("stretch")!!.id)
        // Finishing a set ticks "Read one set" without anyone touching it.
        val card = Card("c1", "t", "b", "k")
        app.store.update { it.copy(reading = listOf(ReadingSet("sx", 1, "AI", "Set", "why", listOf(card), 1))) }
        assertTrue(!daily("read").met(day))
        app.store.update { s -> s.copy(reading = s.reading.map { it.copy(finishedAt = 0) }) }
        runCatching { act.finishSet("sx") }
        assertTrue(daily("read").met(day))
        assertTrue(Prompts.chatContext(app.store.state.value, System.currentTimeMillis(), Area.MAIN, "skill", emptyList()).contains("Water: 5 of 8 glasses"))
        act.deleteDaily(stretch.id)
        assertNull(act.logDaily("stretch", 1))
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
        rule.setContent { DaypathTheme { CompositionLocalProvider(LocalStill provides true) { DaypathApp(app, nav) } } }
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
