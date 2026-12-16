package app.daypath

import app.daypath.ai.Ask
import app.daypath.ai.ClaudeBackend
import app.daypath.ai.GeminiBackend
import app.daypath.ai.OpenAiBackend
import app.daypath.ai.Prompts
import app.daypath.ai.Reply
import app.daypath.ai.Requests
import app.daypath.ai.ToolCall
import app.daypath.ai.ToolResult
import app.daypath.ai.Turn
import app.daypath.ai.Usage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import app.daypath.ai.Schemas
import app.daypath.data.AppState
import app.daypath.data.Profile
import com.anthropic.core.jsonMapper
import com.anthropic.models.messages.MessageCreateParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the JSON that would be sent to the API, without sending it. */
class RequestShapeTest {
    private val state = AppState(profile = Profile(readingTopics = "Operating systems", gymGoal = "Strength", jobTitles = "Backend engineer"))

    private fun body(params: MessageCreateParams) = jsonMapper().valueToTree<com.fasterxml.jackson.databind.JsonNode>(params._body())

    private val readingAsk = Ask("s", listOf(Turn.User(Prompts.readingSet(state, 1, "", 0L, File("src/main/assets/skills/reading.md").readText()))), schema = Schemas.readingSet)
    private val jobsAsk = Ask("s", listOf(Turn.User(Prompts.jobSearch(state, File("src/main/assets/skills/jobs.md").readText()))), tools = listOf(Requests.recordJobs), searches = 10)

    @Test
    fun readingRequestCarriesAStrictJsonSchema() {
        val json = body(ClaudeBackend.params("claude-opus-5-5", readingAsk))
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
        val tools = body(ClaudeBackend.params("claude-opus-5-5", jobsAsk))["tools"]
        assertEquals("record_jobs", tools[0]["name"].asText())
        assertTrue(tools[0]["strict"].asBoolean())
        assertEquals("object", tools[0]["input_schema"]["type"].asText())
        assertFalse(tools[0]["input_schema"]["additionalProperties"].asBoolean())
        assertEquals("array", tools[0]["input_schema"]["properties"]["jobs"]["type"].asText())
        assertEquals("web_search_20260318", tools[1]["type"].asText())
        assertEquals(10, tools[1]["max_uses"].asInt())
    }

    @Test
    fun onlyTheMainChatCanHandOverAndEachThreadHasItsOwnTool() {
        fun names(area: app.daypath.data.Area) = app.daypath.ai.Assistant.tools(area).map { it.name }
        assertEquals("hand_over", names(app.daypath.data.Area.MAIN).last())
        assertEquals("write_reading_set", names(app.daypath.data.Area.READ).last())
        assertEquals("plan_workout", names(app.daypath.data.Area.TRAIN).last())
        assertEquals("search_jobs", names(app.daypath.data.Area.JOBS).last())
        assertTrue(names(app.daypath.data.Area.JOBS).containsAll(listOf("add_jobs", "update_job")))
        val params = ClaudeBackend.params("claude-opus-5-5", Ask("s", listOf(Turn.User("x")), tools = app.daypath.ai.Assistant.tools(app.daypath.data.Area.MAIN)))
        val handOver = body(params)["tools"].last()
        assertEquals(listOf("read", "train", "jobs"), handOver["input_schema"]["properties"]["area"]["enum"].map { it.asText() })
        assertTrue(handOver["strict"].asBoolean())
    }

    @Test
    fun theSameRequestIsWrittenForOpenAi() {
        val reading = OpenAiBackend.body("gpt-x", readingAsk)
        val format = reading["text"]!!.jsonObject["format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals("object", format["schema"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("false", reading["store"].toString())
        val tools = OpenAiBackend.body("gpt-x", jobsAsk)["tools"]!!.jsonArray
        assertEquals("function", tools[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("record_jobs", tools[0].jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals("web_search", tools[1].jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun anOpenAiReplyIsReadAndItsToolRoundIsSentBack() {
        val reply = OpenAiBackend.parse(Json.parseToJsonElement("""{"status":"completed","output":[
            {"type":"reasoning","id":"rs_1","encrypted_content":"abc"},
            {"type":"web_search_call","id":"ws_1"},
            {"type":"message","content":[{"type":"output_text","text":"Found two."}]},
            {"type":"function_call","call_id":"c1","name":"record_jobs","arguments":"{\"jobs\":[]}"}],
            "usage":{"input_tokens":100,"output_tokens":20,"input_tokens_details":{"cached_tokens":40}}}""").jsonObject)
        assertEquals("Found two.", reply.text)
        assertEquals("record_jobs", reply.calls.single().name)
        assertEquals(Usage(input = 60, output = 20, cacheRead = 40, searches = 1), reply.usage)
        val next = OpenAiBackend.body("gpt-x", Ask("s", listOf(Turn.User("find jobs"), Turn.Work(reply, listOf(ToolResult(reply.calls.single(), "0 added")))))) ["input"]!!.jsonArray
        assertEquals(6, next.size)
        assertEquals("reasoning", next[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("function_call_output", next[5].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("c1", next[5].jsonObject["call_id"]!!.jsonPrimitive.content)
    }

    @Test
    fun theSameRequestIsWrittenForGemini() {
        val reading = GeminiBackend.body(readingAsk)
        val config = reading["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        assertFalse(config["responseJsonSchema"].toString().contains("additionalProperties"))
        val declared = GeminiBackend.body(jobsAsk)["tools"]!!.jsonArray[0].jsonObject["functionDeclarations"]!!.jsonArray
        assertEquals(listOf("record_jobs", "web_search"), declared.map { it.jsonObject["name"]!!.jsonPrimitive.content })
    }

    @Test
    fun aGeminiToolRoundKeepsTheModelsOwnPartsAndAnswersEveryCall() {
        val content = Json.parseToJsonElement("""{"role":"model","parts":[
            {"text":"thinking","thought":true},
            {"functionCall":{"name":"add_todo","args":{"list":"","text":"milk"}},"thoughtSignature":"sig"},
            {"functionCall":{"name":"log_tracker","args":{"tracker":"water","value":"1","note":""}}}]}""").jsonObject
        val calls = GeminiBackend.callsOf(content)
        assertEquals(listOf("add_todo", "log_tracker"), calls.map { it.name })
        assertEquals("", GeminiBackend.textOf(content))
        val reply = Reply("", calls, GeminiBackend.Raw(listOf(content)), Usage())
        val sent = GeminiBackend.body(Ask("s", listOf(Turn.User("x"), Turn.Work(reply, calls.map { ToolResult(it, "ok") }))))["contents"]!!.jsonArray
        assertTrue(sent[1].toString().contains("thoughtSignature"))
        assertEquals(2, sent[2].jsonObject["parts"]!!.jsonArray.size)
        assertTrue(sent[2].toString().contains("functionResponse"))
    }

    @Test
    fun aToolRoundFromAnotherCompanyIsRetoldInWords() {
        val reply = Reply("Looking.", listOf(ToolCall("c1", "add_todo", JsonObject(emptyMap()))), GeminiBackend.Raw(emptyList()), Usage())
        val turns = listOf(Turn.User("x"), Turn.Work(reply, listOf(ToolResult(reply.calls.single(), "Added."))))
        val input = OpenAiBackend.body("gpt-x", Ask("s", turns))["input"]!!.jsonArray
        assertEquals(3, input.size)
        assertTrue(input[2].toString().contains("Result of add_todo: Added."))
        assertEquals(3, body(ClaudeBackend.params("claude-opus-5-5", Ask("s", turns)))["messages"].size())
    }

    @Test
    fun modelListsKeepOnlyChatModelsBestFirst() {
        val openai = OpenAiBackend.pickModels(Json.parseToJsonElement("""{"data":[{"id":"gpt-5","created":5},{"id":"gpt-6-astra","created":9},
            {"id":"gpt-6-astra-2026-10-01","created":10},{"id":"gpt-image-2","created":11},{"id":"text-embedding-3","created":12}]}""").jsonObject)
        assertEquals(listOf("gpt-6-astra", "gpt-5"), openai)
        fun m(name: String, method: String = "generateContent") = """{"name":"models/$name","supportedGenerationMethods":["$method"]}"""
        val gemini = GeminiBackend.pickModels(Json.parseToJsonElement("""{"models":[${m("gemini-3.5-flash-lite")},${m("gemini-4-pro")},${m("gemini-3.8-flash")},
            ${m("gemini-4-pro-image")},${m("gemini-embedding-2", "embedContent")},${m("gemini-3.8-flash-001")}]}""").jsonObject)
        assertEquals(listOf("gemini-4-pro", "gemini-3.8-flash", "gemini-3.5-flash-lite"), gemini)
    }

    @Test
    fun aQuestionFromACardTellsTheThreadWhichCard() {
        val focus = Prompts.cardFocus("Rerankers", 2, "Why rerankers are slow", "A cross-encoder reads both.", "Judge each stage.")
        assertTrue(focus.contains("card 2 of \"Rerankers\""))
        assertTrue(focus.contains("A cross-encoder reads both."))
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
