package app.daypath.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** OpenAI's Responses API. Nothing is stored on their side: each request carries the
 *  whole exchange, including the model's own items from earlier tool rounds. */
class OpenAiBackend(private val base: String = "https://api.openai.com/v1") : Backend {
    class Raw(val output: JsonArray)

    override fun send(key: String, model: String, ask: Ask): Reply {
        var response = post(key, body(model, ask, keepReasoning = true))
        // Older models have no reasoning to hand back and turn the request down for asking.
        if (response.code == 400 && response.body.contains("encrypted_content")) response = post(key, body(model, ask, keepReasoning = false))
        if (response.code >= 400) throw failure(response)
        return parse(json.parseToJsonElement(response.body).jsonObject)
    }

    private fun post(key: String, body: JsonObject) =
        Http.call("POST", "$base/responses", mapOf("Authorization" to "Bearer $key"), body.toString(), WHO)

    override fun models(key: String): List<String> {
        val response = Http.call("GET", "$base/models", mapOf("Authorization" to "Bearer $key"), who = WHO, readMs = 30_000)
        if (response.code >= 400) throw failure(response)
        return pickModels(json.parseToJsonElement(response.body).jsonObject)
    }

    private fun failure(r: Http.Response): Failure {
        val error = runCatching { json.parseToJsonElement(r.body).jsonObject["error"]?.jsonObject }.getOrNull()
        val message = error?.get("message")?.jsonPrimitive?.contentOrNull ?: "error ${r.code}"
        val code = error?.get("code")?.jsonPrimitive?.contentOrNull.orEmpty()
        return when {
            r.code == 401 -> Failure(Failure.Kind.BAD_KEY, message)
            r.code == 403 -> Failure(Failure.Kind.NO_ACCESS, message)
            r.code == 429 && code == "insufficient_quota" -> Failure(Failure.Kind.NO_CREDIT, message)
            r.code == 429 -> Failure(Failure.Kind.RATE_LIMIT, message)
            r.code == 404 || code == "model_not_found" -> Failure(Failure.Kind.OTHER, "The chosen model was not found. Pick another one in the message box.")
            r.code >= 500 -> Failure(Failure.Kind.OTHER, "OpenAI is having trouble at the moment. Try again in a few minutes.")
            else -> Failure(Failure.Kind.OTHER, "OpenAI did not accept the request: $message")
        }
    }

    companion object {
        private const val WHO = "OpenAI"
        private val json = Json { ignoreUnknownKeys = true }
        private val notForChat = listOf("audio", "realtime", "image", "tts", "transcribe", "embedding", "instruct", "search", "codex", "moderation")
        private val dated = Regex(".*-\\d{4}-\\d{2}-\\d{2}$")

        fun body(model: String, ask: Ask, keepReasoning: Boolean = true): JsonObject = buildJsonObject {
            put("model", model)
            put("instructions", ask.system)
            put("store", false)
            // Thinking counts against this limit, so it is set well above the length of the reply.
            put("max_output_tokens", maxOf(ask.maxTokens, 32000))
            if (keepReasoning) putJsonArray("include") { add(toJson("reasoning.encrypted_content")) }
            putJsonArray("input") {
                retold(ask.turns) { it is Raw }.forEach { turn ->
                    when (turn) {
                        is Turn.User -> add(buildJsonObject { put("role", "user"); put("content", turn.text) })
                        is Turn.Assistant -> add(buildJsonObject { put("role", "assistant"); put("content", turn.text) })
                        is Turn.Work -> {
                            (turn.reply.raw as Raw).output.forEach { add(it) }
                            turn.results.forEach { result ->
                                add(buildJsonObject {
                                    put("type", "function_call_output")
                                    put("call_id", result.call.id)
                                    put("output", result.text)
                                })
                            }
                        }
                    }
                }
            }
            if (ask.tools.isNotEmpty() || ask.searches > 0) putJsonArray("tools") {
                ask.tools.forEach { tool ->
                    add(buildJsonObject {
                        put("type", "function")
                        put("name", tool.name)
                        put("description", tool.description)
                        put("parameters", toJson(tool.schema))
                        put("strict", true)
                    })
                }
                if (ask.searches > 0) add(buildJsonObject { put("type", "web_search") })
            }
            ask.schema?.let { schema ->
                putJsonObject("text") {
                    putJsonObject("format") {
                        put("type", "json_schema")
                        put("name", "result")
                        put("strict", true)
                        put("schema", toJson(schema))
                    }
                }
            }
        }

        fun parse(response: JsonObject): Reply {
            val output = response["output"]?.jsonArray ?: JsonArray(emptyList())
            val text = StringBuilder()
            val calls = ArrayList<ToolCall>()
            var searches = 0L
            var refused = false
            output.forEach { element ->
                val item = element.jsonObject
                when (item["type"]?.jsonPrimitive?.contentOrNull) {
                    "message" -> item["content"]?.jsonArray?.forEach { part ->
                        val p = part.jsonObject
                        when (p["type"]?.jsonPrimitive?.contentOrNull) {
                            "output_text" -> text.append(p["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                            "refusal" -> refused = true
                        }
                    }
                    "function_call" -> calls += ToolCall(
                        id = item["call_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        name = item["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        input = runCatching { json.parseToJsonElement(item["arguments"]?.jsonPrimitive?.contentOrNull ?: "{}").jsonObject }
                            .getOrDefault(JsonObject(emptyMap())),
                    )
                    "web_search_call" -> searches++
                }
            }
            if (refused && text.isBlank() && calls.isEmpty()) throw Failure(Failure.Kind.OTHER, "The model declined this request.")
            if (response["status"]?.jsonPrimitive?.contentOrNull == "incomplete" && calls.isEmpty()) {
                throw Failure(Failure.Kind.OTHER, "The reply was cut off. Try again.")
            }
            val usage = response["usage"]?.jsonObject
            val cached = usage?.get("input_tokens_details")?.jsonObject?.get("cached_tokens")?.jsonPrimitive?.longOrNull ?: 0
            val input = usage?.get("input_tokens")?.jsonPrimitive?.longOrNull ?: 0
            return Reply(
                text = text.toString().trim(),
                calls = calls,
                raw = Raw(output),
                usage = Usage(input = input - cached, output = usage?.get("output_tokens")?.jsonPrimitive?.longOrNull ?: 0, cacheRead = cached, searches = searches),
            )
        }

        /** The chat models from the account's list, newest first, without dated copies. */
        fun pickModels(list: JsonObject): List<String> =
            (list["data"]?.jsonArray ?: JsonArray(emptyList()))
                .map { it.jsonObject }
                .map { (it["id"]?.jsonPrimitive?.contentOrNull.orEmpty()) to (it["created"]?.jsonPrimitive?.longOrNull ?: 0) }
                .filter { (id, _) -> (id.startsWith("gpt-") || id.startsWith("chatgpt-") || Regex("^o\\d.*").matches(id)) && notForChat.none { it in id } && !dated.matches(id) }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(12)
    }
}
