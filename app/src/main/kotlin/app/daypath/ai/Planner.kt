package app.daypath.ai

import android.content.Context
import app.daypath.data.AppState
import app.daypath.data.Card
import app.daypath.data.Catalogue
import app.daypath.data.Pictures
import app.daypath.data.Exercise
import app.daypath.data.Job
import app.daypath.data.JobStatus
import app.daypath.data.ReadingSet
import app.daypath.data.Store
import app.daypath.data.Workout
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.WebSearchTool20260318
import com.fasterxml.jackson.databind.JsonNode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Writes the next reading set, the next workout and the job list, each from what was
 *  actually done before. Nothing here is tied to the calendar: item N+1 follows item N. */
class Planner(context: Context, private val store: Store, private val claude: Claude, private val catalogue: Catalogue) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val styleRules: String = Prompts.styleRules(
        context.applicationContext.assets.open("style_rules.txt").bufferedReader().use { it.readText() },
    )

    private val assets = context.applicationContext.assets

    fun skill(name: String): String =
        assets.open("skills/$name.md").bufferedReader().use { it.readText() }.trim()

    private val state: AppState get() = store.state.value

    fun base(maxTokens: Long = 16000L, context: String = ""): MessageCreateParams.Builder =
        MessageCreateParams.builder()
            .model(state.profile.model)
            .maxTokens(maxTokens)
            .system(Prompts.system(state.profile.about, styleRules) + if (context.isEmpty()) "" else "\n\n" + context)

    // ---- Reading ----

    @Serializable
    private data class SetDraft(val topic: String, val title: String, val why: String, val cards: List<CardDraft>)

    @Serializable
    private data class CardDraft(val title: String, val body: String, val takeaway: String, val picture: String = "")

    @Serializable
    private data class ShelfPlan(val sets: List<Planned> = emptyList())

    @Serializable
    private data class Planned(val topic: String, val title: String, val why: String)

    /** Fills the shelf back up to its full size. Sets are planned together, so the batch
     *  covers different ideas in the right proportion, then written three at a time. Each
     *  one appears on the shelf as soon as it is done. Returns how many were written. */
    suspend fun fillShelf(request: String = "", onStep: (String) -> Unit = {}): Int {
        val need = AppState.SHELF_SIZE - state.shelf.size
        if (need <= 0) return 0
        onStep("Choosing $need sets for your shelf")
        val planParams = base()
            .outputConfig(Requests.jsonFormat(Schemas.shelfPlan))
            .addUserMessage(Prompts.shelfPlan(state, need, request, skill("reading")))
            .build()
        val plan = json.decodeFromString<ShelfPlan>(jsonText(claude.send("reading", planParams))).sets.take(need)
        if (plan.isEmpty()) throw AssistantError("No sets were planned. Try again.")
        val first = (state.reading.maxOfOrNull { it.number } ?: 0) + 1
        var written = 0
        var failure: AssistantError? = null
        val gate = Semaphore(3)
        onStep("Writing set 1 of ${plan.size}")
        coroutineScope {
            plan.mapIndexed { i, planned ->
                async {
                    gate.withPermit {
                        try {
                            if (failure == null) writeSet(first + i, request, "[${planned.topic}] ${planned.title} - ${planned.why}")
                            written++
                            if (written < plan.size) onStep("Writing set ${written + 1} of ${plan.size}")
                        } catch (e: AssistantError) {
                            failure = e
                        }
                    }
                }
            }.awaitAll()
        }
        failure?.let { throw AssistantError("${written} of ${plan.size} sets were written, then: ${it.message}") }
        return written
    }

    /** Writes one more set and adds it to the shelf. With [replaceUnfinished] the unread,
     *  unsaved sets are cleared first and a fresh shelf is written. */
    suspend fun writeReadingSet(request: String = "", replaceUnfinished: Boolean = false, onStep: (String) -> Unit = {}): ReadingSet {
        if (replaceUnfinished) {
            store.update { st -> st.copy(reading = st.reading.filter { it.finished || it.saved || it.started }) }
            fillShelf(request, onStep)
            return state.reading.last()
        }
        onStep("Writing a set for your shelf")
        return writeSet((state.reading.maxOfOrNull { it.number } ?: 0) + 1, request, "")
    }

    private suspend fun writeSet(number: Int, request: String, planned: String): ReadingSet {
        val params = base()
            .outputConfig(Requests.jsonFormat(Schemas.readingSet))
            .addUserMessage(Prompts.readingSet(state, number, request, System.currentTimeMillis(), skill("reading"), planned))
            .build()
        val draft = json.decodeFromString<SetDraft>(jsonText(claude.send("reading", params)))
        val pictures = coroutineScope { draft.cards.map { async { Pictures.wikipedia(it.picture) } }.awaitAll() }
        val set = ReadingSet(
            id = UUID.randomUUID().toString(),
            number = number,
            topic = draft.topic,
            title = draft.title,
            why = draft.why,
            cards = draft.cards.mapIndexed { i, it ->
                Card(UUID.randomUUID().toString(), it.title, it.body, it.takeaway, image = pictures[i]?.url.orEmpty(), imageCredit = pictures[i]?.article.orEmpty())
            },
            createdAt = System.currentTimeMillis(),
        )
        store.update { st -> st.copy(reading = (st.reading + set).sortedBy { it.number }) }
        return set
    }

    // ---- Gym ----

    @Serializable
    private data class WorkoutDraft(val name: String, val focus: String, val note: String, val minutes: Int = 0, val exercises: List<ExerciseDraft>)

    @Serializable
    private data class ExerciseDraft(val name: String, val target: String, val rest: String, val cue: String, val photo: String = "")

    suspend fun planNextWorkout(request: String = "", replaceUnfinished: Boolean = false, onStep: (String) -> Unit = {}): Workout {
        if (replaceUnfinished) store.update { st -> st.copy(workouts = st.workouts.filter { it.finished }) }
        val s = state
        s.workouts.firstOrNull { !it.finished }?.let { return it }
        val number = (s.workouts.maxOfOrNull { it.number } ?: 0) + 1
        val params = base()
            .outputConfig(Requests.jsonFormat(Schemas.workout))
            .addUserMessage(Prompts.workout(s, number, request, System.currentTimeMillis(), skill("gym"), catalogue.forPrompt()))
            .build()
        onStep("Planning session $number from your log")
        val draft = json.decodeFromString<WorkoutDraft>(jsonText(claude.send("workout", params)))
        val workout = Workout(
            id = UUID.randomUUID().toString(),
            number = number,
            name = draft.name,
            focus = draft.focus,
            note = draft.note,
            exercises = draft.exercises.map { Exercise(it.name, it.target, it.rest, it.cue, photo = it.photo.trim().takeIf(catalogue::has).orEmpty()) },
            minutes = draft.minutes,
            createdAt = System.currentTimeMillis(),
        )
        store.update { st -> if (st.workouts.any { !it.finished }) st else st.copy(workouts = st.workouts + workout) }
        return workout
    }

    // ---- Jobs ----

    @Serializable
    private data class JobList(val jobs: List<JobDraft> = emptyList())

    @Serializable
    private data class JobDraft(
        val title: String,
        val company: String,
        val location: String = "",
        val url: String,
        val source: String = "",
        val fit: String = "",
        val posted: String = "",
    )

    /** Returns how many openings were new. */
    suspend fun searchJobs(onStep: (String) -> Unit = {}): Int {
        val s = state
        val params = base()
            .addTool(WebSearchTool20260318.builder().maxUses(10L).build())
            .addTool(Requests.recordJobsTool())
            .addUserMessage(Prompts.jobSearch(s, skill("jobs")))
            .build()
        onStep("Searching the job portals")
        val reply = claude.send("jobs", params)
        onStep("Adding the new openings to your list")
        val input = reply.content().firstNotNullOfOrNull { block ->
            block.toolUse().orElse(null)?.takeIf { it.name() == Requests.RECORD_JOBS }
        }
        val drafts = if (input != null) {
            json.decodeFromString<JobList>(input._input().convert(JsonNode::class.java).toString()).jobs
        } else {
            // The model answered in text instead of calling the tool; accept JSON if it is there.
            runCatching { json.decodeFromString<JobList>(jsonText(reply)).jobs }.getOrDefault(emptyList())
        }
        return addJobs(drafts, searched = true)
    }

    /** Adds openings given as the record_jobs JSON, from the chat. Returns how many were new. */
    fun addJobs(jobsJson: String): Int = addJobs(json.decodeFromString<JobList>(jobsJson).jobs, searched = false)

    private fun addJobs(drafts: List<JobDraft>, searched: Boolean): Int {
        val now = System.currentTimeMillis()
        var added = 0
        store.update { st ->
            val known = st.jobs.map { it.id }.toMutableSet()
            val fresh = drafts
                .filter { it.url.startsWith("http") && it.title.isNotBlank() }
                .map { Job(jobId(it.url), it.title, it.company, it.location, it.url, it.source, it.fit, it.posted, now) }
                .filter { known.add(it.id) }
            added = fresh.size
            st.copy(jobs = trimJobs(dropOldJobs(fresh + st.jobs, now)), lastJobSearchAt = if (searched) now else st.lastJobSearchAt)
        }
        return added
    }

    // ---- helpers ----

    fun plainText(message: Message): String =
        message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").trim()

    fun jsonText(message: Message): String {
        val text = plainText(message)
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw AssistantError("The reply was not in the expected format. Try again.")
        return text.substring(start, end + 1)
    }

    companion object {
        private const val MAX_JOBS = 300

        fun jobId(url: String): String =
            url.substringBefore('#').substringBefore("?utm").trimEnd('/').lowercase()

        /** Keeps the list bounded by dropping the oldest hidden and untouched entries first. */
        fun trimJobs(jobs: List<Job>): List<Job> {
            if (jobs.size <= MAX_JOBS) return jobs
            val keep = jobs.filter { it.status == JobStatus.SAVED || it.status == JobStatus.APPLIED }
            val rest = jobs.filter { it.status == JobStatus.NEW || it.status == JobStatus.HIDDEN }
                .sortedByDescending { it.foundAt }
                .take((MAX_JOBS - keep.size).coerceAtLeast(0))
            return (keep + rest).sortedByDescending { it.foundAt }
        }

        private const val KEEP_UNAPPLIED_DAYS = 15L

        /** Openings found more than 15 days ago go, unless they were applied to or saved. */
        fun dropOldJobs(jobs: List<Job>, now: Long): List<Job> {
            val cutoff = now - TimeUnit.DAYS.toMillis(KEEP_UNAPPLIED_DAYS)
            return jobs.filter { it.foundAt >= cutoff || it.status == JobStatus.APPLIED || it.status == JobStatus.SAVED }
        }

        fun daysBetween(from: Long, to: Long): Long =
            if (from <= 0) 0 else TimeUnit.MILLISECONDS.toDays((to - from).coerceAtLeast(0))
    }
}

/** Request parts that do not depend on the phone, kept apart so they can be tested on a desk. */
object Requests {
    const val RECORD_JOBS = "record_jobs"

    fun jsonFormat(schema: Map<String, Any>): OutputConfig {
        val built = JsonOutputFormat.Schema.builder()
        schema.forEach { (key, value) -> built.putAdditionalProperty(key, JsonValue.from(value)) }
        return OutputConfig.builder().format(JsonOutputFormat.builder().schema(built.build()).build()).build()
    }

    fun recordJobsTool(): Tool = Tool.builder()
        .name(RECORD_JOBS)
        .description("Save the job openings you found. Call this once, after you have finished searching.")
        .strict(true)
        .inputSchema(
            Tool.InputSchema.builder()
                .properties(JsonValue.from(Schemas.jobList["properties"]))
                .required(listOf("jobs"))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build(),
        )
        .build()
}
