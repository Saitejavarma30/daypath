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
            ReadingSet("s2", 2, "Photography", "Light first", "Next", listOf(Card("c3", "T3", "B3", "K3")), 30, saved = true),
        ),
        workouts = listOf(Workout("w1", 1, "Easy base", "aerobic", "note", listOf(Exercise("Rowing", "20 min easy", "-", "long strokes", done = true, actual = "18 min", photo = "Rowing_Stationary")), 5, 6, 3, "fine", 40)),
        jobs = listOf(Job("j1", "AI engineer", "Acme", "Remote", "https://a/1", "LinkedIn", "fits", "2 days ago", 99, JobStatus.APPLIED, interviewed = true)),
        lastJobSearchAt = 77,
        keys = listOf(KeySlot("k1", "Personal", 10.0, "2026-12", 3.5), KeySlot("k2", "Work")),
        totalLimitUsd = 30.0,
        spendLog = listOf(Spend(1, "reading", "Personal", "m", 0.25)),
        backgroundRefresh = false,
        theme = "dark",
        todos = listOf(app.daypath.data.Todo("t1", "Shopping", "Milk", 1), app.daypath.data.Todo("t2", "To do", "Call the bank", 2, 9)),
        places = listOf(app.daypath.data.Place("keys", "Keys", "Top drawer", 4)),
        logs = listOf(app.daypath.data.LogEntry("l1", "Water", "2 glasses", "", 6)),
    )

    @Test
    fun aNewDatabaseHoldsTheDefaults() {
        val state = db().load()
        assertEquals(AppState(), state)
        assertTrue(state.profile.readingTopics.startsWith("AI"))
        assertTrue(state.profile.gymGoal.contains("VO2 max"))
        assertTrue(state.profile.jobNotes.contains("Contract work only"))
        assertTrue(state.profile.jobSites.startsWith("jobs.micro1.ai"))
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
    fun dailyItemsKeepTheirMarksAndOrder() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Db(context, "daily.db")
        val first = db.load()
        val changed = first.copy(dailies = listOf(app.daypath.data.Daily("x", "Stretch", marks = mapOf(20_000L to 1))) + first.dailies.map { it.marked(20_001L, 3) }, jobsRemoved = 4)
        db.save(first, changed)
        assertEquals(changed, Db(context, "daily.db").load())
    }

    @Test
    fun aDatabaseFromTheFirstVersionIsUpgradedInPlace() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Db(context, "old.db").apply {
            save(null, AppState().copy(profile = Profile(jobLocations = "India, or remote", jobNotes = "", jobSites = "linkedin.com\nwellfound.com\nnaukri.com\nindeed.com", gymNotes = "left knee")))
            writableDatabase.apply {
                // Put the two changed tables back the way version 1 made them.
                execSQL("DROP TABLE cards")
                execSQL("DROP TABLE reading_sets")
                execSQL("CREATE TABLE reading_sets (id TEXT PRIMARY KEY, number INTEGER NOT NULL, topic TEXT NOT NULL, title TEXT NOT NULL, why TEXT NOT NULL, created_at INTEGER NOT NULL, finished_at INTEGER NOT NULL)")
                execSQL("CREATE TABLE cards (id TEXT PRIMARY KEY, set_id TEXT NOT NULL REFERENCES reading_sets(id) ON DELETE CASCADE, position INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, takeaway TEXT NOT NULL, image TEXT NOT NULL, image_credit TEXT NOT NULL, seen INTEGER NOT NULL, kept INTEGER NOT NULL, unclear INTEGER NOT NULL)")
                execSQL("INSERT INTO reading_sets VALUES ('s9', 9, 'AI', 'Old set', 'why', 1, 0)")
                listOf("todos", "places", "tracker_logs", "dailies").forEach { execSQL("DROP TABLE $it") } // tells-ok: SQL, not interface text
                execSQL("DROP TABLE jobs")
                execSQL("CREATE TABLE jobs (id TEXT PRIMARY KEY, title TEXT NOT NULL, company TEXT NOT NULL, location TEXT NOT NULL, url TEXT NOT NULL, source TEXT NOT NULL, fit TEXT NOT NULL, posted TEXT NOT NULL, found_at INTEGER NOT NULL, status TEXT NOT NULL)")
                execSQL("INSERT INTO jobs VALUES ('j9', 't', 'c', 'l', 'u', 's', 'f', 'p', 5, 'APPLIED')")
                execSQL("DROP TABLE api_keys")
                execSQL("CREATE TABLE api_keys (id TEXT PRIMARY KEY, position INTEGER NOT NULL, label TEXT NOT NULL, limit_usd REAL NOT NULL, month TEXT NOT NULL, spent_usd REAL NOT NULL, blocked_until INTEGER NOT NULL, blocked_why TEXT NOT NULL)")
                execSQL("INSERT INTO api_keys VALUES ('k9', 0, 'Personal', 200, '', 0, 0, '')")
                version = 1
            }
            close()
        }
        val db = Db(context, "old.db")
        val state = db.load()
        assertEquals("Old set", state.reading.single().title)
        assertEquals(listOf("Read one set", "Gym session", "Water"), state.dailies.map { it.name })
        assertEquals("claude", state.keys.single().provider)
        assertEquals(false, state.reading.single().saved)
        assertEquals(false, state.jobs.single().interviewed)
        assertEquals(Profile.DEFAULT_JOB_LOCATIONS, state.profile.jobLocations)
        assertEquals(Profile.DEFAULT_JOB_NOTES, state.profile.jobNotes)
        assertTrue(state.profile.jobSites.startsWith("jobs.micro1.ai"))
        assertEquals("left knee", state.profile.gymNotes)
        val changed = state.copy(reading = state.reading.map { it.copy(saved = true) }, jobs = state.jobs.map { it.copy(interviewed = true) }, todos = listOf(app.daypath.data.Todo("t", "To do", "x", 1)))
        db.save(state, changed)
        assertEquals(changed, db.load())
        db.close()
        db.save(state, state.copy(keys = state.keys + KeySlot("g", "Gemini 1", provider = "gemini", models = listOf("gemini-4-pro", "gemini-3.8-flash"))))
        assertEquals(listOf("gemini-4-pro", "gemini-3.8-flash"), db.load().keys.last().models)
    }

    @Test
    fun theShelfRefillsOnlyAfterFourOfTenAreFinished() {
        fun sets(open: Int, done: Int) = AppState(reading = (1..open + done).map { ReadingSet("s$it", it, "AI", "t$it", "w", emptyList(), 1, if (it > open) 5 else 0) })
        assertTrue(sets(0, 0).shelfNeedsRefill)
        assertEquals(false, sets(10, 0).shelfNeedsRefill)
        assertEquals(false, sets(7, 3).shelfNeedsRefill)
        assertTrue(sets(6, 4).shelfNeedsRefill)
        assertEquals(7, sets(7, 3).shelf.size)
    }

    @Test
    fun unappliedJobsGoAfterFifteenDaysAndAppliedOnesStay() {
        val day = 24 * 60 * 60 * 1000L
        val now = 100 * day
        fun job(id: String, age: Long, status: JobStatus) = Job(id, "t", "c", "l", "u$id", "s", "f", "p", now - age * day, status)
        val kept = app.daypath.ai.Planner.dropOldJobs(
            listOf(job("new", 2, JobStatus.NEW), job("old", 16, JobStatus.NEW), job("deleted", 16, JobStatus.HIDDEN), job("applied", 40, JobStatus.APPLIED), job("saved", 40, JobStatus.SAVED)), now,
        )
        assertEquals(listOf("new", "applied", "saved"), kept.map { it.id })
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
        assertEquals("1 set to read", ready[0].title)
        assertEquals("Light first", ready[0].detail)
        assertEquals("No session waiting", ready[1].title)
        assertEquals("No new openings", ready[2].title)
        val busy = TodayWidget.lines(full.copy(reading = emptyList()), working = setOf(Tasks.READING), failed = setOf(Tasks.WORKOUT))
        assertEquals("Writing your reading sets", busy[0].title)
        assertEquals("Couldn't plan session 2", busy[1].title)
        assertEquals("Open the app to add a key", TodayWidget.lines(AppState())[0].detail)
    }
}
