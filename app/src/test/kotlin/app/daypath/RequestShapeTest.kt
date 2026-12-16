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
    fun styleRulesReachThePromptWithoutCheckerPatterns() {
        val rules = Prompts.styleRules(File("src/main/assets/style_rules.txt").readText())
        assertTrue(rules.contains("delve")) // tells-ok: checks that the banned list is sent
        assertFalse(rules.contains(".{1,40}"))
        assertTrue(Prompts.system("I study CS", rules).contains("I study CS"))
    }
}
