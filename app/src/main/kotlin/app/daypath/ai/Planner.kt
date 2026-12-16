package app.daypath.ai

import android.content.Context
import app.daypath.data.AppState
import app.daypath.data.Card
import app.daypath.data.ChatTurn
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Writes the next reading set, the next workout and the job list, each from what was
 *  actually done before. Nothing here is tied to the calendar: item N+1 follows item N. */
class Planner(context: Context, private val store: Store, private val claude: Claude) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val styleRules: String = Prompts.styleRules(
        context.applicationContext.assets.open("style_rules.txt").bufferedReader().use { it.readText() },
    )

    private val state: AppState get() = store.state.value

    private fun base(maxTokens: Long = 16000L): MessageCreateParams.Builder =
        MessageCreateParams.builder()
            .model(state.profile.model)
            .maxTokens(maxTokens)
            .system(Prompts.system(state.profile.about, styleRules))

    // ---- Reading ----

    @Serializable
    private data class SetDraft(val topic: String, val title: String, val why: String, val cards: List<CardDraft>)

    @Serializable
    private data class CardDraft(val title: String, val body: String, val takeaway: String)

    suspend fun writeNextReadingSet(request: String = ""): ReadingSet {
        val s = state
        s.reading.firstOrNull { !it.finished }?.let { return it }
        val number = (s.reading.maxOfOrNull { it.number } ?: 0) + 1
        val params = base()
            .outputConfig(Requests.jsonFormat(Schemas.readingSet))
            .addUserMessage(Prompts.readingSet(s, number, request, System.currentTimeMillis()))
            .build()
        val draft = json.decodeFromString<SetDraft>(jsonText(claude.send("reading", params)))
        val set = ReadingSet(
            id = UUID.randomUUID().toString(),
            number = number,
            topic = draft.topic,
            title = draft.title,
            why = draft.why,
            cards = draft.cards.map { Card(UUID.randomUUID().toString(), it.title, it.body, it.takeaway) },
            createdAt = System.currentTimeMillis(),
        )
        store.update { st -> if (st.reading.any { !it.finished }) st else st.copy(reading = st.reading + set) }
        return set
    }

    // ---- Gym ----

    @Serializable
    private data class WorkoutDraft(val name: String, val focus: String, val note: String, val exercises: List<ExerciseDraft>)

    @Serializable
    private data class ExerciseDraft(val name: String, val target: String, val rest: String, val cue: String)

    suspend fun planNextWorkout(request: String = ""): Workout {
        val s = state
        s.workouts.firstOrNull { !it.finished }?.let { return it }
        val number = (s.workouts.maxOfOrNull { it.number } ?: 0) + 1
        val params = base()
            .outputConfig(Requests.jsonFormat(Schemas.workout))
            .addUserMessage(Prompts.workout(s, number, request, System.currentTimeMillis()))
            .build()
        val draft = json.decodeFromString<WorkoutDraft>(jsonText(claude.send("workout", params)))
        val workout = Workout(
            id = UUID.randomUUID().toString(),
            number = number,
            name = draft.name,
            focus = draft.focus,
            note = draft.note,
            exercises = draft.exercises.map { Exercise(it.name, it.target, it.rest, it.cue) },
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
    suspend fun searchJobs(): Int {
        val s = state
        val params = base()
            .addTool(WebSearchTool20260318.builder().maxUses(10L).build())
            .addTool(Requests.recordJobsTool())
            .addUserMessage(Prompts.jobSearch(s))
            .build()
        val reply = claude.send("jobs", params)
        val input = reply.content().firstNotNullOfOrNull { block ->
            block.toolUse().orElse(null)?.takeIf { it.name() == Requests.RECORD_JOBS }
        }
        val drafts = if (input != null) {
            json.decodeFromString<JobList>(input._input().convert(JsonNode::class.java).toString()).jobs
        } else {
            // The model answered in text instead of calling the tool; accept JSON if it is there.
            runCatching { json.decodeFromString<JobList>(jsonText(reply)).jobs }.getOrDefault(emptyList())
        }
        val now = System.currentTimeMillis()
        var added = 0
        store.update { st ->
            val known = st.jobs.map { it.id }.toMutableSet()
            val fresh = drafts
                .filter { it.url.startsWith("http") && it.title.isNotBlank() }
                .map { Job(jobId(it.url), it.title, it.company, it.location, it.url, it.source, it.fit, it.posted, now) }
                .filter { known.add(it.id) }
            added = fresh.size
            st.copy(jobs = trimJobs(fresh + st.jobs), lastJobSearchAt = now)
        }
        return added
    }

    // ---- Ask ----

    suspend fun ask(question: String): String {
        store.update { it.copy(chat = (it.chat + ChatTurn(true, question)).takeLast(40)) }
        val s = state
        val builder = base(8000L).addUserMessage(Prompts.chatContext(s, System.currentTimeMillis()))
            .addAssistantMessage("Understood. I have their current plan in front of me.")
        s.chat.takeLast(20).forEach { turn ->
            if (turn.fromUser) builder.addUserMessage(turn.text) else builder.addAssistantMessage(turn.text)
        }
        val answer = try {
            plainText(claude.send("ask", builder.build())).ifBlank { "No answer came back. Try asking again." }
        } catch (e: AssistantError) {
            // Drop the unanswered question so the thread keeps alternating.
            store.update { it.copy(chat = it.chat.dropLast(1)) }
            throw e
        }
        store.update { it.copy(chat = (it.chat + ChatTurn(false, answer)).takeLast(40)) }
        return answer
    }

    // ---- helpers ----

    private fun plainText(message: Message): String =
        message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").trim()

    private fun jsonText(message: Message): String {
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
