package app.daypath.ai

import app.daypath.data.ChatDb
import app.daypath.data.Profile
import app.daypath.data.Store
import com.anthropic.core.JsonValue
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.ToolResultBlockParam
import com.anthropic.models.messages.ToolUseBlock
import com.fasterxml.jackson.databind.JsonNode

/** The chat. Claude answers questions and, through tools, does the work itself: it saves
 *  what it learns about the person, writes reading sets, plans sessions and searches jobs. */
class Assistant(
    private val store: Store,
    private val chats: ChatDb,
    private val claude: Claude,
    private val planner: Planner,
) {
    /** Called with a short line each time the assistant starts a piece of work. */
    suspend fun ask(conversationId: Long, question: String, onStep: (String) -> Unit = {}): String {
        val questionId = chats.add(conversationId, fromUser = true, text = question)
        val answer = try {
            converse(conversationId, onStep)
        } catch (e: AssistantError) {
            // Take the unanswered question back out so the thread still alternates.
            chats.removeMessage(questionId)
            throw e
        }
        chats.add(conversationId, fromUser = false, text = answer)
        return answer
    }

    private suspend fun converse(conversationId: Long, onStep: (String) -> Unit): String {
        val builder = planner.base(8000L)
        tools().forEach { builder.addTool(it) }
        builder.addUserMessage(
            Prompts.chatContext(store.state.value, System.currentTimeMillis(), planner.skill("assistant")),
        )
        builder.addAssistantMessage("Understood.")
        val history = chats.messages(conversationId).takeLast(30).dropWhile { !it.fromUser }
        history.forEach { m -> if (m.fromUser) builder.addUserMessage(m.text) else builder.addAssistantMessage(m.text) }

        var params = builder.build()
        val said = StringBuilder()
        repeat(MAX_TOOL_ROUNDS) {
            val reply = claude.send("ask", params)
            val text = planner.plainText(reply)
            if (text.isNotBlank()) said.append(text).append("\n\n")
            val calls = reply.content().mapNotNull { it.toolUse().orElse(null) }
            if (reply.stopReason().orElse(null) != StopReason.TOOL_USE || calls.isEmpty()) {
                return said.toString().trim().ifEmpty { "Done." }
            }
            val results = calls.map { call ->
                val result = runTool(call, onStep)
                ContentBlockParam.ofToolResult(
                    ToolResultBlockParam.builder().toolUseId(call.id()).content(result.text).isError(result.failed).build(),
                )
            }
            params = params.toBuilder().addMessage(reply).addUserMessageOfContentBlockParams(results).build()
        }
        return said.toString().trim().ifEmpty { "That took more steps than expected. Check the tabs to see what was done." }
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
                    if (!store.state.value.profile.readingReady) return ToolOutcome("No subjects are saved yet. Ask what they study first.", true)
                    onStep("Writing your reading set")
                    val set = planner.writeNextReadingSet(text("request"), replace)
                    ToolOutcome("Set ${set.number} is on the Read tab: \"${set.title}\" (${set.topic}), ${set.cards.size} cards, ${set.unseen} unread.")
                }
                PLAN_WORKOUT -> {
                    if (!store.state.value.profile.gymReady) return ToolOutcome("No gym goal is saved yet. Ask about their goal first.", true)
                    onStep("Planning your gym session")
                    val w = planner.planNextWorkout(text("request"), replace)
                    ToolOutcome("Session ${w.number} is on the Train tab: ${w.name} (${w.focus}), ${w.exercises.size} exercises.")
                }
                SEARCH_JOBS -> {
                    if (!store.state.value.profile.jobsReady) return ToolOutcome("No job roles are saved yet. Ask what work they want first.", true)
                    onStep("Searching for jobs")
                    val added = planner.searchJobs()
                    ToolOutcome("$added new openings were added to the Jobs tab.")
                }
                else -> ToolOutcome("Unknown tool.", true)
            }
        } catch (e: AssistantError) {
            ToolOutcome("That did not work: ${e.message}", true)
        }
    }

    private fun merge(p: Profile, text: (String) -> String): Profile {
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

    companion object {
        const val UPDATE_PROFILE = "update_profile"
        const val WRITE_READING_SET = "write_reading_set"
        const val PLAN_WORKOUT = "plan_workout"
        const val SEARCH_JOBS = "search_jobs"
        private const val MAX_TOOL_ROUNDS = 6

        const val SETUP_OPENER =
            "Tell me three things and I will set everything up: what you are studying, what you train for at the gym and with what equipment, and what kind of job you are looking for and where. One message is fine, in any order."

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

        fun tools(): List<Tool> = listOf(
            tool(UPDATE_PROFILE, "Save lasting facts about the person. Pass only what changed; use empty strings for the rest.", Schemas.profileUpdate),
            tool(WRITE_READING_SET, "Write the next set of reading cards. If an unfinished set exists it is kept unless replace_unfinished is true.", Schemas.planRequest),
            tool(PLAN_WORKOUT, "Plan the next gym session. If an unfinished session exists it is kept unless replace_unfinished is true.", Schemas.planRequest),
            tool(SEARCH_JOBS, "Search the web for job openings that match the saved roles and add new ones to the list. Takes a few minutes.", Schemas.nothing),
        )
    }
}
