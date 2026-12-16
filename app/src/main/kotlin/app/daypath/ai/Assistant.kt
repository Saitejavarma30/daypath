package app.daypath.ai

import app.daypath.Actions
import app.daypath.data.Area
import app.daypath.data.ChatMessage
import app.daypath.data.JobStatus
import app.daypath.data.Profile
import app.daypath.data.Store
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** The chat. One main thread answers anything and hands questions about reading, training
 *  or jobs to that area's own thread, which sees the main chat and can do the work. */
class Assistant(
    private val store: Store,
    private val ai: Ai,
    private val planner: Planner,
    private val actions: Actions,
) {
    /** Answers the newest message in [area]. Returns the area the question was handed to,
     *  or null when it was answered here. [onStep] gets a short line for each piece of work. */
    suspend fun answer(area: Area, focus: String = "", onStep: (String) -> Unit = {}): Area? {
        val context = Prompts.chatContext(
            s = store.state.value,
            now = System.currentTimeMillis(),
            area = area,
            skills = skillsFor(area),
            mainChat = if (area == Area.MAIN) emptyList() else store.messages(Area.MAIN, MAIN_CONTEXT),
        ) + if (focus.isBlank()) "" else "\n\n" + focus
        val system = planner.system(context)
        val tools = tools(area)
        val turns: MutableList<Turn> = turns(store.messages(area, HISTORY)).map { (fromUser, text) -> if (fromUser) Turn.User(text) else Turn.Assistant(text) }.toMutableList()

        val said = StringBuilder()
        repeat(MAX_TOOL_ROUNDS) {
            val reply = ai.send("chat", Ask(system, turns, tools, searches = 5, maxTokens = 8000))
            if (reply.text.isNotBlank()) said.append(reply.text).append("\n\n")
            val calls = reply.calls
            if (calls.isEmpty()) {
                store.say(area, fromUser = false, text = said.toString().trim().ifEmpty { "Done." })
                return null
            }
            val handOver = calls.firstOrNull { it.name == HAND_OVER }
            if (handOver != null && area == Area.MAIN) {
                // Anything else asked for in the same turn, such as saving a fact, still happens.
                calls.filter { it !== handOver }.forEach { runTool(it, onStep) }
                val input = handOver.input
                val target = Area.of(input["area"]?.jsonPrimitive?.contentOrNull.orEmpty())
                if (target != Area.MAIN) {
                    val note = input["note"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    store.say(area, fromUser = false, text = note.ifEmpty { "Carrying on in ${target.title}." }, link = target)
                    return target
                }
            }
            turns += Turn.Work(reply, calls.map { call -> runTool(call, onStep).let { ToolResult(call, it.text, it.failed) } })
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

    private suspend fun runTool(call: ToolCall, onStep: (String) -> Unit): ToolOutcome {
        val input = call.input
        fun text(name: String) = (input[name] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val replace = (input["replace_unfinished"] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull ?: false
        return try {
            when (call.name) {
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
                ADD_DAILY -> {
                    onStep("Adding it to your daily items")
                    val goal = (input["goal"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 1
                    val daily = actions.addDaily(text("name"), goal, text("unit")) ?: return ToolOutcome("It needs a name.", true)
                    ToolOutcome("\"${daily.name}\" is on the Tracker page under Daily.")
                }
                LOG_DAILY -> {
                    onStep("Marking it for today")
                    val by = (input["count"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 1
                    val daily = actions.logDaily(text("name"), by) ?: return ToolOutcome("No daily item matches that. Add it with add_daily first if they want it kept.", true)
                    val day = app.daypath.data.Daily.today()
                    ToolOutcome(if (daily.goal <= 1) "Ticked for today: ${daily.name}." else "${daily.name}: ${daily.count(day)} of ${daily.goal} ${daily.unit}".trimEnd() + " today.")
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
        const val ADD_DAILY = "add_daily"
        const val LOG_DAILY = "log_daily"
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

        private fun tool(name: String, description: String, schema: Map<String, Any>) = ToolSpec(name, description, schema)

        fun tools(area: Area): List<ToolSpec> = listOf(
            tool(UPDATE_PROFILE, "Save lasting facts about the person. Each field you fill replaces what was saved for it, so write the full new text. Use empty strings for fields that do not change.", Schemas.profileUpdate),
            tool(ADD_TODO, "Add one thing to one of their to-do lists. Call it once per thing.", Schemas.addTodo),
            tool(COMPLETE_TODO, "Tick off an open to-do item they say is done.", Schemas.completeTodo),
            tool(REMEMBER_PLACE, "Note where they put something, replacing any earlier place for the same thing.", Schemas.rememberPlace),
            tool(LOG_TRACKER, "Add an entry to a tracker of numbers over time, such as weight, sleep or spending.", Schemas.logTracker),
            tool(ADD_DAILY, "Add something they want to do every day to the Daily list on the Tracker page: a tick box, or a counter when it has a daily amount.", Schemas.addDaily),
            tool(LOG_DAILY, "Mark one of their daily items for today: tick it, or add to its count.", Schemas.logDaily),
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
