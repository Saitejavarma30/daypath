package app.daypath.ai

import app.daypath.Actions
import app.daypath.data.Area
import app.daypath.data.ChatMessage
import app.daypath.data.JobStatus
import app.daypath.data.Profile
import app.daypath.data.Store
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.ToolResultBlockParam
import com.anthropic.models.messages.ToolUseBlock
import com.anthropic.models.messages.WebSearchTool20260318
import com.fasterxml.jackson.databind.JsonNode

/** The chat. One main thread answers anything and hands questions about reading, training
 *  or jobs to that area's own thread, which sees the main chat and can do the work. */
class Assistant(
    private val store: Store,
    private val claude: Claude,
    private val planner: Planner,
    private val actions: Actions,
) {
    /** Answers the newest message in [area]. Returns the area the question was handed to,
     *  or null when it was answered here. [onStep] gets a short line for each piece of work. */
    suspend fun answer(area: Area, onStep: (String) -> Unit = {}): Area? {
        val context = Prompts.chatContext(
            s = store.state.value,
            now = System.currentTimeMillis(),
            area = area,
            skills = skillsFor(area),
            mainChat = if (area == Area.MAIN) emptyList() else store.messages(Area.MAIN, MAIN_CONTEXT),
        )
        val builder = planner.base(8000L, context)
        tools(area).forEach { builder.addTool(it) }
        builder.addTool(WebSearchTool20260318.builder().maxUses(5L).build())
        turns(store.messages(area, HISTORY)).forEach { (fromUser, text) ->
            if (fromUser) builder.addUserMessage(text) else builder.addAssistantMessage(text)
        }

        var params = builder.build()
        val said = StringBuilder()
        repeat(MAX_TOOL_ROUNDS) {
            val reply = claude.send("chat", params)
            val text = planner.plainText(reply)
            if (text.isNotBlank()) said.append(text).append("\n\n")
            val calls = reply.content().mapNotNull { it.toolUse().orElse(null) }
            if (reply.stopReason().orElse(null) != StopReason.TOOL_USE || calls.isEmpty()) {
                store.say(area, fromUser = false, text = said.toString().trim().ifEmpty { "Done." })
                return null
            }
            val handOver = calls.firstOrNull { it.name() == HAND_OVER }
            if (handOver != null && area == Area.MAIN) {
                // Anything else asked for in the same turn, such as saving a fact, still happens.
                calls.filter { it !== handOver }.forEach { runTool(it, onStep) }
                val input = handOver._input().convert(JsonNode::class.java)
                val target = Area.of(input?.get("area")?.asText("").orEmpty())
                if (target != Area.MAIN) {
                    val note = input?.get("note")?.asText("")?.trim().orEmpty()
                    store.say(area, fromUser = false, text = note.ifEmpty { "Carrying on in ${target.title}." }, link = target)
                    return target
                }
            }
            val results = calls.map { call ->
                val result = runTool(call, onStep)
                ContentBlockParam.ofToolResult(
                    ToolResultBlockParam.builder().toolUseId(call.id()).content(result.text).isError(result.failed).build(),
                )
            }
            params = params.toBuilder().addMessage(reply).addUserMessageOfContentBlockParams(results).build()
            onStep("Writing the reply")
        }
        store.say(area, fromUser = false, text = said.toString().trim().ifEmpty { "That took more steps than expected. Check Read, Train and Jobs to see what was done." })
        return null
    }

    private fun skillsFor(area: Area): String = when (area) {
        Area.MAIN -> planner.skill("assistant") + "\n\n" + planner.skill("general") + "\n\n" + planner.skill("lists")
        Area.READ -> planner.skill("read_chat") + "\n\n" + planner.skill("general") + "\n\n" + planner.skill("lists")
        Area.TRAIN -> planner.skill("train_chat") + "\n\n" + planner.skill("general") + "\n\n" + planner.skill("lists")
        Area.JOBS -> planner.skill("jobs_chat") + "\n\n" + planner.skill("general") + "\n\n" + planner.skill("lists")
    }

    private class ToolOutcome(val text: String, val failed: Boolean = false)

    private suspend fun runTool(call: ToolUseBlock, onStep: (String) -> Unit): ToolOutcome {
        val input = call._input().convert(JsonNode::class.java)
        fun text(name: String) = input?.get(name)?.asText("")?.trim().orEmpty()
        val replace = input?.get("replace_unfinished")?.asBoolean(false) ?: false
        return try {
            when (call.name()) {
                UPDATE_PROFILE -> {
                    onStep("Saving what you told me")
                    store.update { st -> st.copy(profile = merge(st.profile, ::text)) }
                    ToolOutcome("Saved.")
                }
                WRITE_READING_SET -> {
                    val set = planner.writeReadingSet(text("request"), replace, onStep)
                    ToolOutcome("Added to the shelf in Read: \"${set.title}\" (${set.topic}), ${set.cards.size} cards. The shelf now holds ${store.state.value.shelf.size} sets to pick from.")
                }
                PLAN_WORKOUT -> {
                    val w = planner.planNextWorkout(text("request"), replace, onStep)
                    ToolOutcome("Session ${w.number} is in Train: ${w.name} (${w.focus}), ${w.exercises.size} blocks, about ${w.minutes} min.")
                }
                SEARCH_JOBS -> {
                    val added = planner.searchJobs(onStep)
                    ToolOutcome("$added new openings were added to Jobs.")
                }
                ADD_TODO -> {
                    onStep("Adding it to your list")
                    actions.addTodo(text("list"), text("text"))
                    ToolOutcome("Added to ${text("list").ifEmpty { Actions.DEFAULT_LIST }}.")
                }
                COMPLETE_TODO -> {
                    val done = actions.completeTodo(text("text"))
                    if (done == null) ToolOutcome("No open item matches that.", true) else ToolOutcome("Ticked off: ${done.text}")
                }
                REMEMBER_PLACE -> {
                    onStep("Noting where it is")
                    actions.setPlace(text("item"), text("place"))
                    ToolOutcome("Noted.")
                }
                LOG_TRACKER -> {
                    onStep("Logging it")
                    actions.addLog(text("tracker"), text("value"), text("note"))
                    ToolOutcome("Logged.")
                }
                ADD_JOBS -> {
                    onStep("Adding the openings to your list")
                    val added = planner.addJobs(input.toString())
                    ToolOutcome("$added added to the New tab in Jobs. Any others were already in the list or had no link.")
                }
                UPDATE_JOB -> {
                    val wanted = text("match").lowercase()
                    val job = store.state.value.jobs.firstOrNull { it.status != JobStatus.HIDDEN && "${it.title} ${it.company}".lowercase().contains(wanted) }
                        ?: return ToolOutcome("No opening in the list matches that.", true)
                    val status = when (text("status")) { "new" -> JobStatus.NEW; "saved" -> JobStatus.SAVED; "applied" -> JobStatus.APPLIED; "deleted" -> JobStatus.HIDDEN; else -> job.status }
                    val interviewed = when (text("interview")) { "given" -> true; "not_given" -> false; else -> job.interviewed }
                    actions.setJobStatus(job.id, status)
                    actions.setInterviewed(job.id, interviewed)
                    ToolOutcome("Updated ${job.title} at ${job.company}.")
                }
                HAND_OVER -> ToolOutcome("Only the main chat hands over.", true)
                else -> ToolOutcome("Unknown tool.", true)
            }
        } catch (e: AssistantError) {
            ToolOutcome("That did not work: ${e.message}", true)
        }
    }

    companion object {
        const val UPDATE_PROFILE = "update_profile"
        const val WRITE_READING_SET = "write_reading_set"
        const val PLAN_WORKOUT = "plan_workout"
        const val SEARCH_JOBS = "search_jobs"
        const val HAND_OVER = "hand_over"
        const val ADD_JOBS = "add_jobs"
        const val UPDATE_JOB = "update_job"
        const val ADD_TODO = "add_todo"
        const val COMPLETE_TODO = "complete_todo"
        const val REMEMBER_PLACE = "remember_place"
        const val LOG_TRACKER = "log_tracker"
        private const val MAX_TOOL_ROUNDS = 6
        private const val HISTORY = 40
        private const val MAIN_CONTEXT = 12

        /** The API wants turns that start with the user and alternate. Messages in a row
         *  from the same side are joined, and anything before the first user message goes. */
        fun turns(messages: List<ChatMessage>): List<Pair<Boolean, String>> {
            val out = ArrayList<Pair<Boolean, String>>()
            messages.dropWhile { !it.fromUser }.forEach { m ->
                val last = out.lastOrNull()
                if (last != null && last.first == m.fromUser) out[out.size - 1] = last.first to last.second + "\n\n" + m.text
                else out += m.fromUser to m.text
            }
            return out
        }

        fun merge(p: Profile, text: (String) -> String): Profile {
            fun pick(name: String, old: String) = text(name).ifEmpty { old }
            return p.copy(
                about = pick("about", p.about),
                readingTopics = pick("reading_topics", p.readingTopics),
                readingLevel = pick("reading_level", p.readingLevel),
                gymGoal = pick("gym_goal", p.gymGoal),
                gymEquipment = pick("gym_equipment", p.gymEquipment),
                gymNotes = pick("gym_notes", p.gymNotes),
                jobTitles = pick("job_titles", p.jobTitles),
                jobLocations = pick("job_locations", p.jobLocations),
                jobNotes = pick("job_notes", p.jobNotes),
            )
        }

        private fun tool(name: String, description: String, schema: Map<String, Any>): Tool = Tool.builder()
            .name(name)
            .description(description)
            .strict(true)
            .inputSchema(
                Tool.InputSchema.builder()
                    .properties(JsonValue.from(schema["properties"]))
                    .required(@Suppress("UNCHECKED_CAST") (schema["required"] as List<String>))
                    .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                    .build(),
            )
            .build()

        fun tools(area: Area): List<Tool> = listOf(
            tool(UPDATE_PROFILE, "Save lasting facts about the person. Each field you fill replaces what was saved for it, so write the full new text. Use empty strings for fields that do not change.", Schemas.profileUpdate),
            tool(ADD_TODO, "Add one thing to one of their to-do lists. Call it once per thing.", Schemas.addTodo),
            tool(COMPLETE_TODO, "Tick off an open to-do item they say is done.", Schemas.completeTodo),
            tool(REMEMBER_PLACE, "Note where they put something, replacing any earlier place for the same thing.", Schemas.rememberPlace),
            tool(LOG_TRACKER, "Add an entry to a day-to-day tracker such as water, weight, sleep or spending.", Schemas.logTracker),
        ) + when (area) {
            Area.MAIN -> listOf(tool(HAND_OVER, "Move their latest message to the Read, Train or Jobs thread, where it is answered and the work is done. Ends your turn.", Schemas.handOver))
            Area.READ -> listOf(tool(WRITE_READING_SET, "Write one more set of reading cards on what they ask for and add it to their shelf. With replace_unfinished true, the unread and unsaved sets are cleared and a fresh shelf of ten is written instead.", Schemas.planRequest))
            Area.TRAIN -> listOf(tool(PLAN_WORKOUT, "Plan the next gym session. An unfinished session is kept unless replace_unfinished is true.", Schemas.planRequest))
            Area.JOBS -> listOf(
                tool(ADD_JOBS, "Add openings to their job list yourself: ones you found with web_search in this chat, or ones they pasted or described. Each needs its direct link.", Schemas.jobList),
                tool(UPDATE_JOB, "Change one opening in their list: mark it saved, applied or deleted, or mark its interview as given.", Schemas.updateJob),
            ) + listOf(tool(SEARCH_JOBS, "Search the web for job openings that match the saved roles and add new ones to the list. Takes a few minutes.", Schemas.nothing))
        }
    }
}
