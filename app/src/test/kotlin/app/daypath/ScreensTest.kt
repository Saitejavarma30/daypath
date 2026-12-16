package app.daypath

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import app.daypath.data.Area
import app.daypath.data.LogEntry
import app.daypath.data.Place
import app.daypath.data.Todo
import app.daypath.data.Card
import app.daypath.data.Exercise
import app.daypath.data.Job
import app.daypath.data.JobStatus
import app.daypath.data.KeySlot
import app.daypath.data.ReadingSet
import app.daypath.data.Workout
import androidx.compose.runtime.CompositionLocalProvider
import app.daypath.ui.DaypathTheme
import app.daypath.ui.LocalStill
import app.daypath.ui.colors
import com.github.takahirom.roborazzi.captureRoboImage
import app.daypath.data.Daily
import app.daypath.ui.quoteOf
import app.daypath.ai.NeedsOtherCompany
import app.daypath.Tasks
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Draws every screen to build/shots so the layout can be looked at without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class ScreensTest {
    private val app: App get() = ApplicationProvider.getApplicationContext()

    private fun seed(withWork: Boolean = true) {
        val cards = listOf(
            "Two stages, two jobs" to "A fast first model fetches a few hundred candidates. A slower second model reads each one beside the query and puts the best on top. Each stage is judged on a different thing.",
            "Why rerankers are slow on purpose" to "A cross-encoder reads the query and the document together, so it cannot precompute anything. That costs 20 to 80 ms for 50 documents, and buys a large jump in the top three.",
            "Recall@k measures coverage, not order" to "Of all the documents that matter for a query, how many show up anywhere in the top k? That is the whole question. A hit at rank 1 and a hit at rank k count the same.",
        ).mapIndexed { i, (title, body) -> Card("c$i", title, body, "Judge each stage on its own job.", seen = i == 0, kept = i == 2, unclear = i == 1, image = "https://example.invalid/$i.jpg", imageCredit = "Information retrieval") }
        app.store.update {
            it.copy(
                keys = listOf(KeySlot("k1", "Personal", 10.0, spentUsd = 10.0), KeySlot("k2", "Work", 20.0, spentUsd = 3.18), KeySlot("k3", "Backup", 5.0)),
                totalLimitUsd = 30.0,
                reading = if (!withWork) emptyList() else listOf(
                    ReadingSet("s4", 4, "Photography", "Light before lenses", "why", cards.map { c -> c.copy(id = "o" + c.id) }, 1, 2),
                    ReadingSet("s5", 5, "AI", "How rerankers earn their latency", "Why a slower second model over the top 50 can beat a better first stage, and how to tell when it stops paying off.", cards, 3),
                    ReadingSet("s6", 6, "AI", "What an agent loop does between your message and its answer", "why", cards.map { c -> c.copy(id = "a" + c.id, seen = false) }, 3, saved = true),
                    ReadingSet("s7", 7, "Photography", "Reading a histogram", "why", cards.map { c -> c.copy(id = "p" + c.id, seen = false, image = "") }, 3),
                ),
                workouts = if (!withWork) emptyList() else listOf(
                    Workout("w11", 11, "Easy base on the rower", "aerobic", "", listOf(Exercise("Rowing", "30 min easy", "-", "", done = true)), 1, 2, 3, "Breathing settled after ten minutes.", 40),
                    Workout(
                        "w12", 12, "First intervals", "VO2 max", "Your last two base sessions were rated 2 and 3, so this one adds six short hard efforts on the bike.",
                        listOf(
                            Exercise("Treadmill walk", "8 min easy, can talk", "-", "Shoulders loose.", done = true, photo = "Walking_Treadmill"),
                            Exercise("Stationary bike intervals", "6 x 1 min hard / 2 min easy", "2 min easy", "Hard means a few words at a time. Keep the cadence above 85.", photo = "Bicycling_Stationary"),
                            Exercise("Leg press", "3 x 12 at 60 kg", "90 s", "Do not lock the knees.", photo = "Leg_Press"),
                            Exercise("Seated cable row", "3 x 12 at 35 kg", "90 s", "Pull to the ribs.", photo = "Seated_Cable_Rows"),
                        ), 3, minutes = 45,
                    ),
                ),
                jobs = if (!withWork) emptyList() else listOf(
                    Job("j1", "Senior Software Engineer, Search & Ranking", "Fernway Commerce", "Remote · United States", "https://example.invalid/1", "micro1", "Contract, 60 USD an hour. Rerankers and retrieval evals for product search: what you build now.", "2 days ago", 3), // tells-ok: sample job titles
                    Job("j2", "Staff Engineer, AI Agents", "Kestrel Labs", "Remote · United States", "https://example.invalid/2", "Wellfound", "Contract, 50 to 80 USD an hour. Agent tooling; they want someone who ships evals.", "2 days ago", 2, JobStatus.APPLIED, interviewed = true), // tells-ok: sample job titles
                    Job("j3", "Senior Full-Stack Engineer, LLM Platform", "Tessellate", "Remote · United States", "https://example.invalid/3", "Wellfound", "Six-month contract. TypeScript and Python platform work across backend and frontend.", "3 days ago", 1), // tells-ok: sample job titles
                ),
                lastJobSearchAt = if (withWork) 5 else 0,
                jobsRemoved = if (withWork) 3 else 0,
                dailies = Daily.today().let { day ->
                    listOf(
                        Daily("stretch", "Stretch 10 min", marks = mapOf(day to 1, day - 1 to 1, day - 4 to 1)),
                        Daily("read", "Read one set", auto = "read", marks = mapOf(day to 1, day - 2 to 1, day - 3 to 1, day - 5 to 1)),
                        Daily("water", "Water", goal = 8, unit = "glasses", marks = mapOf(day to 5, day - 1 to 8, day - 2 to 8, day - 3 to 6)),
                        Daily("walk", "Walk 30 min", marks = mapOf(day - 1 to 1, day - 2 to 1)),
                    )
                },
                todos = if (!withWork) emptyList() else listOf(
                    Todo("t1", "To do", "Call the bank about the card", 1), Todo("t2", "To do", "Renew passport", 2),
                    Todo("t3", "Shopping", "Milk", 3), Todo("t4", "To do", "Book the dentist", 4, 9),
                ),
                places = if (!withWork) emptyList() else listOf(Place("keys", "Keys", "Top drawer of the desk", System.currentTimeMillis()), Place("passport", "Passport", "Blue folder, second shelf", System.currentTimeMillis() - 6 * 86_400_000L)),
                logs = if (!withWork) emptyList() else listOf(LogEntry("l1", "Weight", "74.2 kg", "", System.currentTimeMillis()), LogEntry("l2", "Weight", "74.8 kg", "", System.currentTimeMillis() - 86_400_000L), LogEntry("l3", "Weight", "72.4 kg", "after the gym", System.currentTimeMillis() - 2 * 86_400_000L)),
            )
        }
        // Other tests share this store and task list; start from a clean slate.
        Area.entries.forEach { app.store.clearChat(it); Tasks.clearError(Tasks.chat(it.id)) }
        listOf(Tasks.READING, Tasks.WORKOUT, Tasks.JOBS).forEach(Tasks::clearError)
        if (withWork) {
            app.store.say(Area.READ, true, "On \"Why rerankers are slow on purpose\": \u201ccannot precompute anything\u201d\nwhy not?")
            app.store.say(Area.READ, false, "Because the score depends on the query and the document read together. There is nothing to work out until the query arrives, so every one of the 50 documents is read fresh each time.")
        }
        if (withWork) {
            app.store.say(Area.MAIN, true, "short on time today")
            app.store.say(Area.MAIN, false, "The coach will cut session 12 to about 30 minutes.", link = Area.TRAIN)
            app.store.say(Area.MAIN, true, "what is a context window, in one line?")
            app.store.say(Area.MAIN, false, "It is the amount of text a model can look at in one go: your message, the conversation so far and anything attached all have to fit inside it.")
        }
    }

    private fun shot(name: String, dark: Boolean, nav: Nav) {
        captureRoboImage("build/shots/$name-${if (dark) "dark" else "light"}.png") {
            DaypathTheme(dark) { CompositionLocalProvider(LocalStill provides true) { Surface(Modifier.fillMaxSize(), color = colors.bg) { DaypathApp(app, nav) } } }
        }
    }

    private fun all(dark: Boolean) {
        seed()
        shot("home", dark, Nav())
        shot("read", dark, Nav(Route.Read))
        shot("set", dark, Nav(Route.SetIntro("s5")))
        shot("reader", dark, Nav(Route.Reader("s5")))
        shot("reader-answer", dark, Nav(Route.Reader("s5", answerFrom = 0)))
        shot("library", dark, Nav(Route.Library))
        shot("train", dark, Nav(Route.Train))
        shot("history", dark, Nav(Route.History))
        shot("jobs", dark, Nav(Route.Jobs))
        shot("chats", dark, Nav(Route.Chats))
        shot("thread", dark, Nav(Route.Thread(Area.MAIN)))
        shot("thread-empty", dark, Nav(Route.Thread(Area.TRAIN)))
        shot("settings", dark, Nav(Route.Settings))
        shot("todos", dark, Nav(Route.Todos))
        shot("tracker", dark, Nav(Route.Tracker))
        seed(withWork = false)
        shot("home-empty", dark, Nav())
        shot("jobs-empty", dark, Nav(Route.Jobs))
        app.store.update { it.copy(keys = emptyList()) }
        shot("setup", dark, Nav())
    }

    @Test fun light() = all(dark = false)

    @Test fun dark() = all(dark = true)
}
