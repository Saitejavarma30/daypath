package app.daypath

import androidx.test.core.app.ApplicationProvider
import app.daypath.ai.Assistant
import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.data.Card
import app.daypath.data.Db
import app.daypath.data.Exercise
import app.daypath.data.Job
import app.daypath.data.JobStatus
import app.daypath.data.KeySlot
import app.daypath.data.Pictures
import app.daypath.data.Profile
import app.daypath.data.ReadingSet
import app.daypath.data.Spend
import app.daypath.data.Store
import app.daypath.data.Workout
import app.daypath.widget.TodayWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DbTest {
    private fun db() = Db(ApplicationProvider.getApplicationContext(), null)

    private val full = AppState(
        profile = Profile(gymNotes = "left knee"),
        reading = listOf(
            ReadingSet("s1", 1, "AI", "What a token is", "First", listOf(Card("c1", "T", "B", "K", seen = true, kept = true, image = "http://x/i.jpg", imageCredit = "Token"), Card("c2", "T2", "B2", "K2", unclear = true)), 10, 20),
            ReadingSet("s2", 2, "Photography", "Light first", "Next", listOf(Card("c3", "T3", "B3", "K3")), 30),
        ),
        workouts = listOf(Workout("w1", 1, "Easy base", "aerobic", "note", listOf(Exercise("Rowing", "20 min easy", "-", "long strokes", done = true, actual = "18 min", photo = "Rowing_Stationary")), 5, 6, 3, "fine", 40)),
        jobs = listOf(Job("j1", "AI engineer", "Acme", "Remote", "https://a/1", "LinkedIn", "fits", "2 days ago", 99, JobStatus.SAVED)),
        lastJobSearchAt = 77,
        keys = listOf(KeySlot("k1", "Personal", 10.0, "2026-12", 3.5), KeySlot("k2", "Work")),
        totalLimitUsd = 30.0,
        spendLog = listOf(Spend(1, "reading", "Personal", "m", 0.25)),
        backgroundRefresh = false,
    )

    @Test
    fun aNewDatabaseHoldsTheDefaults() {
        val state = db().load()
        assertEquals(AppState(), state)
        assertTrue(state.profile.readingTopics.startsWith("AI"))
        assertTrue(state.profile.gymGoal.contains("VO2 max"))
    }

    @Test
    fun everythingSavedComesBackTheSame() {
        val db = db()
        db.save(null, full)
        assertEquals(full, db.load())
    }

    @Test
    fun aChangeToOneCardAndOneJobIsWrittenWithoutLosingTheRest() {
        val db = db()
        db.save(null, full)
        val changed = full.copy(
            reading = full.reading.map { set -> if (set.id != "s2") set else set.copy(cards = set.cards.map { it.copy(seen = true) }) },
            jobs = full.jobs.map { it.copy(status = JobStatus.APPLIED) } + Job("j2", "t", "c", "l", "https://a/2", "s", "f", "", 100),
            workouts = emptyList(),
            keys = full.keys.reversed(),
        )
        db.save(full, changed)
        val loaded = db.load()
        assertEquals(changed.reading, loaded.reading)
        assertEquals(changed.jobs.sortedBy { it.id }, loaded.jobs.sortedBy { it.id })
        assertEquals(emptyList<Workout>(), loaded.workouts)
        assertEquals(listOf("k2", "k1"), loaded.keys.map { it.id })
    }

    @Test
    fun theStoreKeepsMemoryAndDatabaseInStep() {
        val db = db()
        val store = Store(db)
        store.update { it.copy(totalLimitUsd = 50.0, keys = full.keys) }
        assertEquals(50.0, db.load().totalLimitUsd, 0.0)
        assertEquals(store.state.value, db.load())
    }

    @Test
    fun messagesStayInTheirThreadAndInOrder() {
        val store = Store(db())
        store.say(Area.MAIN, true, "find remote roles")
        store.say(Area.MAIN, false, "Carrying on in Jobs.", link = Area.JOBS) // tells-ok: test data
        store.say(Area.JOBS, true, "find remote roles")
        val main = store.messages(Area.MAIN)
        assertEquals(listOf("find remote roles", "Carrying on in Jobs."), main.map { it.text }) // tells-ok: test data
        assertEquals(Area.JOBS, main[1].link)
        assertNull(main[0].link)
        assertEquals(1, store.messages(Area.JOBS).size)
        assertEquals(3, store.chatRevision.value)
        store.clearChat(Area.MAIN)
        assertTrue(store.messages(Area.MAIN).isEmpty())
        assertEquals("find remote roles", store.lastMessage(Area.JOBS)?.text)
    }

    @Test
    fun turnsStartWithTheUserAndAlternate() {
        val store = Store(db())
        store.say(Area.READ, false, "stray")
        store.say(Area.READ, true, "a")
        store.say(Area.READ, true, "b")
        store.say(Area.READ, false, "c")
        assertEquals(listOf(true to "a\n\nb", false to "c"), Assistant.turns(store.messages(Area.READ)))
    }

    @Test
    fun wikipediaReplyGivesThePictureAndItsArticle() {
        val body = """{"query":{"pages":{"168453":{"pageid":168453,"title":"Bokeh","thumbnail":{"source":"https://upload.wikimedia.org/a/Josefina.jpg","width":900,"height":600}}}}}"""
        val found = Pictures.parse(body)
        assertEquals("https://upload.wikimedia.org/a/Josefina.jpg", found?.url)
        assertEquals("Bokeh", found?.article)
        assertNull(Pictures.parse("""{"batchcomplete":""}"""))
        assertNull(Pictures.parse("""{"query":{"pages":{"1":{"title":"X"}}}}"""))
    }

    @Test
    fun widgetLinesSayWhatIsWaitingWorkingOrFailed() {
        val ready = TodayWidget.lines(full)
        assertEquals("Set 2 · Light first", ready[0].title)
        assertEquals("No session waiting", ready[1].title)
        assertEquals("No new openings", ready[2].title)
        val busy = TodayWidget.lines(full.copy(reading = emptyList()), working = setOf(Tasks.READING), failed = setOf(Tasks.WORKOUT))
        assertEquals("Writing set 1", busy[0].title)
        assertEquals("Couldn't plan session 2", busy[1].title)
        assertEquals("Open the app to add a key", TodayWidget.lines(AppState())[0].detail)
    }
}
