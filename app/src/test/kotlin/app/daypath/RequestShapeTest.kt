package app.daypath

import app.daypath.ai.Prompts
import app.daypath.ai.Requests
import app.daypath.ai.Schemas
import app.daypath.data.AppState
import app.daypath.data.Profile
import com.anthropic.core.jsonMapper
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.WebSearchTool20260318
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the JSON that would be sent to the API, without sending it. */
class RequestShapeTest {
    private val state = AppState(profile = Profile(readingTopics = "Operating systems", gymGoal = "Strength", jobTitles = "Backend engineer"))

    private fun body(params: MessageCreateParams) = jsonMapper().valueToTree<com.fasterxml.jackson.databind.JsonNode>(params._body())

    @Test
    fun readingRequestCarriesAStrictJsonSchema() {
        val params = MessageCreateParams.builder().model("claude-opus-5-5").maxTokens(16000L)
            .system("s").outputConfig(Requests.jsonFormat(Schemas.readingSet))
            .addUserMessage(Prompts.readingSet(state, 1, "", 0L, File("src/main/assets/skills/reading.md").readText())).build()
        val json = body(params)
        println(json.toPrettyString())
        val format = json["output_config"]["format"]
        assertEquals("json_schema", format["type"].asText())
        assertEquals("object", format["schema"]["type"].asText())
        assertFalse(format["schema"]["additionalProperties"].asBoolean())
        assertEquals(4, format["schema"]["required"].size())
        assertTrue(format["schema"]["properties"]["cards"]["items"]["properties"].has("picture"))
        assertFalse(format["schema"]["properties"]["cards"]["items"]["additionalProperties"].asBoolean())
    }

    @Test
    fun jobRequestHasWebSearchAndTheRecordTool() {
        val params = MessageCreateParams.builder().model("claude-opus-5-5").maxTokens(16000L)
            .addTool(WebSearchTool20260318.builder().maxUses(10L).build())
            .addTool(Requests.recordJobsTool())
            .addUserMessage(Prompts.jobSearch(state, File("src/main/assets/skills/jobs.md").readText())).build()
        val tools = body(params)["tools"]
        println(tools.toPrettyString())
        assertEquals("web_search_20260318", tools[0]["type"].asText())
        assertEquals("record_jobs", tools[1]["name"].asText())
        assertTrue(tools[1]["strict"].asBoolean())
        assertEquals("object", tools[1]["input_schema"]["type"].asText())
        assertFalse(tools[1]["input_schema"]["additionalProperties"].asBoolean())
        assertEquals("array", tools[1]["input_schema"]["properties"]["jobs"]["type"].asText())
    }

    @Test
    fun onlyTheMainChatCanHandOverAndEachThreadHasItsOwnTool() {
        fun names(area: app.daypath.data.Area) = app.daypath.ai.Assistant.tools(area).map { it.name() }
        assertEquals("hand_over", names(app.daypath.data.Area.MAIN).last())
        assertEquals("write_reading_set", names(app.daypath.data.Area.READ).last())
        assertEquals("plan_workout", names(app.daypath.data.Area.TRAIN).last())
        assertEquals("search_jobs", names(app.daypath.data.Area.JOBS).last())
        assertTrue(names(app.daypath.data.Area.JOBS).containsAll(listOf("add_jobs", "update_job")))
        val params = MessageCreateParams.builder().model("claude-opus-5-5").maxTokens(100L).addUserMessage("x")
            .apply { app.daypath.ai.Assistant.tools(app.daypath.data.Area.MAIN).forEach { addTool(it) } }.build()
        val handOver = body(params)["tools"].last()
        assertEquals(listOf("read", "train", "jobs"), handOver["input_schema"]["properties"]["area"]["enum"].map { it.asText() })
        assertTrue(handOver["strict"].asBoolean())
    }

    @Test
    fun theWorkoutPromptCarriesTheGoalTheMachinesAndThePhotoList() {
        val prompt = Prompts.workout(AppState(), 1, "", 0L, File("src/main/assets/skills/gym.md").readText(), "cardio: Rowing_Stationary")
        assertTrue(prompt.contains("VO2 max"))
        assertTrue(prompt.contains("machines"))
        assertTrue(prompt.contains("Rowing_Stationary"))
        assertTrue(Schemas.workout.toString().contains("photo"))
    }

    @Test
    fun aSubchatIsToldWhatWasSaidInTheMainChat() {
        val main = listOf(app.daypath.data.ChatMessage(1, app.daypath.data.Area.MAIN, true, "my left knee hurts", null, 0))
        val context = Prompts.chatContext(AppState(), 0L, app.daypath.data.Area.TRAIN, "skill text", main)
        assertTrue(context.contains("They: my left knee hurts"))
        assertTrue(context.contains("This is the Train thread"))
        assertFalse(Prompts.chatContext(AppState(), 0L, app.daypath.data.Area.MAIN, "skill text", main).contains("left knee"))
    }

    @Test
    fun theShelfPlanAsksForTheMissingSetsAndTheJobSearchForRecentContractWork() {
        val plan = Prompts.shelfPlan(AppState(), 10, "", File("src/main/assets/skills/reading.md").readText())
        assertTrue(plan.contains("Plan the next 10 reading sets"))
        assertTrue(plan.contains("Photography"))
        assertEquals(listOf("sets"), Schemas.shelfPlan["required"])
        val jobs = Prompts.jobSearch(AppState(), File("src/main/assets/skills/jobs.md").readText())
        assertTrue(jobs.contains("last 3 days"))
        assertTrue(jobs.contains("jobs.micro1.ai"))
        assertTrue(jobs.contains("Contract work only"))
    }

    @Test
    fun styleRulesReachThePromptWithoutCheckerPatterns() {
        val rules = Prompts.styleRules(File("src/main/assets/style_rules.txt").readText())
        assertTrue(rules.contains("delve")) // tells-ok: checks that the banned list is sent
        assertFalse(rules.contains(".{1,40}"))
        assertTrue(Prompts.system("I study CS", rules).contains("I study CS"))
    }
}
