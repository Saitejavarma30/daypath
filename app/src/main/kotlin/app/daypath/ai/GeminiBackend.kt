package app.daypath.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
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
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** Google's Gemini API. Its own Google Search cannot be relied on next to other tools on
 *  every model, so when a request has tools the model is given a web_search tool instead,
 *  and each search it asks for is run here as a separate grounded request. */
class GeminiBackend(private val base: String = "https://generativelanguage.googleapis.com/v1beta") : Backend {
    /** [contents] is everything one send added to the exchange, ending with the model's
     *  turn. [answered] holds results for calls in that turn that were dealt with here,
     *  by their position among the turn's calls. */
    class Raw(val contents: List<JsonObject>, val answered: Map<Int, JsonObject> = emptyMap())

    override fun send(key: String, model: String, ask: Ask): Reply {
        val ownSearch = ask.searches > 0 && ask.tools.isNotEmpty()
        val added = ArrayList<JsonObject>()
        var usage = Usage()
        var searchesLeft = ask.searches
        while (true) {
            val response = generate(key, model, body(ask, added))
            usage += usageOf(response)
            val content = contentOf(response)
            val calls = callsOf(content)
            added += content
            val searches = calls.withIndex().filter { ownSearch && it.value.name == WEB_SEARCH }
            if (searches.isEmpty()) return Reply(textOf(content), calls, Raw(added.toList()), usage)

            val answered = searches.associate { (index, call) ->
                val query = call.input["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val found = if (searchesLeft-- > 0) {
                    val (text, used) = search(key, model, query)
                    usage += used
                    text
                } else "No searches are left for this request. Answer from what you have."
                index to functionResponse(call, found)
            }
            val others = calls.filterIndexed { index, _ -> index !in answered }
            if (others.isNotEmpty()) {
                // The caller's tools were asked for in the same turn; it answers those.
                return Reply(textOf(content), others, Raw(added.toList(), answered), usage)
            }
            added += buildJsonObject {
                put("role", "user")
                putJsonArray("parts") { calls.indices.forEach { add(answered.getValue(it)) } }
            }
        }
    }

    /** One grounded request. Returns what was found, with the pages it came from. */
    private fun search(key: String, model: String, query: String): Pair<String, Usage> {
        val request = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", SEARCH_SYSTEM) }) } }
            putJsonArray("contents") { add(userText(query)) }
            putJsonArray("tools") { add(buildJsonObject { putJsonObject("google_search") {} }) }
        }
        val response = generate(key, model, request)
        val candidate = response["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
        val text = candidate?.get("content")?.jsonObject?.let(::textOf).orEmpty()
        val pages = (candidate?.get("groundingMetadata")?.jsonObject?.get("groundingChunks")?.jsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it.jsonObject["web"]?.jsonObject }
            .mapNotNull { web -> web["uri"]?.jsonPrimitive?.contentOrNull?.let { it to web["title"]?.jsonPrimitive?.contentOrNull.orEmpty() } }
            .distinctBy { it.first }
            .take(MAX_PAGES)
        val links = direct(pages.map { it.first })
        val sources = pages.mapIndexed { i, page -> "- ${page.second}: ${links[i]}" }.joinToString("\n")
        val found = if (sources.isEmpty()) text else "$text\n\nPages this came from:\n$sources"
        return found.ifBlank { "Nothing was found." } to usageOf(response).copy(searches = 1)
    }

    /** Google hands back its own short-lived redirect links. Each is followed one step to
     *  the page's real address, which is what gets saved and shown. */
    private fun direct(links: List<String>): List<String> {
        if (links.isEmpty()) return links
        val pool = Executors.newFixedThreadPool(6)
        try {
            return pool.invokeAll(links.map { link ->
                Callable {
                    if ("grounding-api-redirect" !in link) link
                    else runCatching { Http.call("GET", link, emptyMap(), who = WHO, readMs = 8_000, follow = false).location }.getOrNull() ?: link
                }
            }).map { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    private fun generate(key: String, model: String, body: JsonObject): JsonObject {
        val response = Http.call("POST", "$base/models/$model:generateContent", mapOf("x-goog-api-key" to key), body.toString(), WHO)
        if (response.code >= 400) throw failure(response)
        return json.parseToJsonElement(response.body).jsonObject
    }

    override fun models(key: String): List<String> {
        val response = Http.call("GET", "$base/models?pageSize=1000", mapOf("x-goog-api-key" to key), who = WHO, readMs = 30_000)
        if (response.code >= 400) throw failure(response)
        return pickModels(json.parseToJsonElement(response.body).jsonObject)
    }

    private fun failure(r: Http.Response): Failure {
        val error = runCatching { json.parseToJsonElement(r.body).jsonObject["error"]?.jsonObject }.getOrNull()
        val message = error?.get("message")?.jsonPrimitive?.contentOrNull ?: "error ${r.code}"
        return when {
            r.code == 401 || (r.code == 400 && "API key" in message) -> Failure(Failure.Kind.BAD_KEY, message)
            r.code == 403 -> Failure(Failure.Kind.NO_ACCESS, message)
            r.code == 429 -> Failure(Failure.Kind.RATE_LIMIT, message)
            r.code == 404 -> Failure(Failure.Kind.OTHER, "The chosen model was not found. Pick another one in the message box.")
            r.code >= 500 -> Failure(Failure.Kind.OTHER, "Gemini is having trouble at the moment. Try again in a few minutes.")
            else -> Failure(Failure.Kind.OTHER, "Gemini did not accept the request: $message")
        }
    }

    companion object {
        const val WEB_SEARCH = "web_search"
        private const val WHO = "Gemini"
        private const val MAX_PAGES = 12
        private const val SEARCH_SYSTEM = "Search the web for what is asked and report what you find in plain text. Give names, dates and figures as the pages state them. Do not guess."
        private val json = Json { ignoreUnknownKeys = true }
        private val notForChat = listOf("image", "tts", "audio", "embedding", "live", "robotics", "computer-use", "aqa", "learnlm", "gemma")
        private val copy = Regex(".*-(\\d{3}|latest)$")
        private val version = Regex("gemini-(\\d+(?:\\.\\d+)?)")

        private val searchTool = ToolSpec(
            WEB_SEARCH,
            "Search the web. Returns what was found and the direct links of the pages it came from.",
            mapOf("type" to "object", "properties" to mapOf("query" to mapOf("type" to "string")), "required" to listOf("query")),
        )

        private fun userText(text: String) = buildJsonObject {
            put("role", "user")
            putJsonArray("parts") { add(buildJsonObject { put("text", text) }) }
        }

        private fun functionResponse(call: ToolCall, text: String) = buildJsonObject {
            putJsonObject("functionResponse") {
                if (!call.id.startsWith(MADE_UP)) put("id", call.id)
                put("name", call.name)
                putJsonObject("response") { put("result", text) }
            }
        }

        private const val MADE_UP = "call-"

        /** Gemini reads a narrower schema dialect than the other two, so the key it does not know is dropped. */
        private fun schemaFor(value: Any?): Any? = when (value) {
            is Map<*, *> -> value.filterKeys { it != "additionalProperties" }.mapValues { schemaFor(it.value) }
            is List<*> -> value.map(::schemaFor)
            else -> value
        }

        fun body(ask: Ask, added: List<JsonObject> = emptyList()): JsonObject = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", ask.system) }) } }
            putJsonArray("contents") {
                retold(ask.turns) { it is Raw }.forEach { turn ->
                    when (turn) {
                        is Turn.User -> add(userText(turn.text))
                        is Turn.Assistant -> add(buildJsonObject {
                            put("role", "model")
                            putJsonArray("parts") { add(buildJsonObject { put("text", turn.text) }) }
                        })
                        is Turn.Work -> {
                            val raw = turn.reply.raw as Raw
                            raw.contents.forEach { add(it) }
                            val mine = turn.results.iterator()
                            val count = callsOf(raw.contents.last()).size
                            add(buildJsonObject {
                                put("role", "user")
                                putJsonArray("parts") {
                                    repeat(count) { index ->
                                        val done = raw.answered[index]
                                        if (done != null) add(done)
                                        else if (mine.hasNext()) mine.next().let { add(functionResponse(it.call, it.text)) }
                                    }
                                }
                            })
                        }
                    }
                }
                added.forEach { add(it) }
            }
            val tools = if (ask.searches > 0 && ask.tools.isNotEmpty()) ask.tools + searchTool else ask.tools
            if (tools.isNotEmpty()) putJsonArray("tools") {
                add(buildJsonObject {
                    putJsonArray("functionDeclarations") {
                        tools.forEach { tool ->
                            add(buildJsonObject {
                                put("name", tool.name)
                                put("description", tool.description)
                                // A tool that takes nothing is declared without parameters.
                                val takesInput = (tool.schema["properties"] as? Map<*, *>)?.isNotEmpty() == true
                                if (takesInput) put("parametersJsonSchema", toJson(schemaFor(tool.schema)))
                            })
                        }
                    }
                })
            } else if (ask.searches > 0) putJsonArray("tools") { add(buildJsonObject { putJsonObject("google_search") {} }) }
            putJsonObject("generationConfig") {
                // Thinking counts against this limit, so it is set well above the length of the reply.
                put("maxOutputTokens", maxOf(ask.maxTokens, 32000))
                ask.schema?.let { schema ->
                    put("responseMimeType", "application/json")
                    put("responseJsonSchema", toJson(schemaFor(schema)))
                }
            }
        }

        fun contentOf(response: JsonObject): JsonObject {
            val candidate = response["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val content = candidate?.get("content")?.jsonObject
            val parts = content?.get("parts")?.jsonArray
            val reason = candidate?.get("finishReason")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (parts.isNullOrEmpty()) {
                val blocked = response["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
                throw Failure(Failure.Kind.OTHER, when {
                    blocked != null || reason in listOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "RECITATION") -> "The model declined this request."
                    reason == "MAX_TOKENS" -> "The reply was cut off. Try again."
                    else -> "The model returned nothing. Try again."
                })
            }
            if (reason == "MAX_TOKENS" && callsOf(content).isEmpty()) throw Failure(Failure.Kind.OTHER, "The reply was cut off. Try again.")
            return content
        }

        fun callsOf(content: JsonObject): List<ToolCall> =
            (content["parts"]?.jsonArray ?: JsonArray(emptyList())).mapNotNull { it.jsonObject["functionCall"]?.jsonObject }.mapIndexed { i, call ->
                ToolCall(
                    id = call["id"]?.jsonPrimitive?.contentOrNull ?: "$MADE_UP$i",
                    name = call["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    input = call["args"] as? JsonObject ?: JsonObject(emptyMap()),
                )
            }

        fun textOf(content: JsonObject): String =
            (content["parts"]?.jsonArray ?: JsonArray(emptyList())).map { it.jsonObject }
                .filter { it["thought"]?.jsonPrimitive?.boolean != true }
                .mapNotNull { it["text"]?.jsonPrimitive?.contentOrNull }
                .joinToString("").trim()

        private fun usageOf(response: JsonObject): Usage {
            val u = response["usageMetadata"]?.jsonObject ?: return Usage()
            fun n(name: String) = u[name]?.jsonPrimitive?.longOrNull ?: 0
            val cached = n("cachedContentTokenCount")
            return Usage(input = n("promptTokenCount") - cached, output = n("candidatesTokenCount") + n("thoughtsTokenCount"), cacheRead = cached)
        }

        /** The text models from the account's list, highest version first. */
        fun pickModels(list: JsonObject): List<String> =
            (list["models"]?.jsonArray ?: JsonArray(emptyList()))
                .map { it.jsonObject }
                .filter { m -> m["supportedGenerationMethods"]?.jsonArray?.any { it.jsonPrimitive.contentOrNull == "generateContent" } == true }
                .map { it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().removePrefix("models/") }
                .filter { id -> id.startsWith("gemini-") && notForChat.none { it in id } && !copy.matches(id) }
                .sortedWith(compareByDescending<String> { version.find(it)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0 }.thenBy { "lite" in it }.thenBy { "preview" in it }.thenBy { it })
                .take(12)
    }
}
