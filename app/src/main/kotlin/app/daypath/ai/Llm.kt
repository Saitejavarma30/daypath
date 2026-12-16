package app.daypath.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The three companies whose models the app can use. A key belongs to one of them. */
enum class Provider(val id: String, val title: String, val keysPage: String) {
    CLAUDE("claude", "Claude", "platform.claude.com"),
    GEMINI("gemini", "Gemini", "aistudio.google.com"),
    OPENAI("openai", "ChatGPT", "platform.openai.com");

    companion object {
        fun of(id: String): Provider = entries.firstOrNull { it.id == id } ?: CLAUDE

        fun ofModel(model: String): Provider = when {
            model.startsWith("claude") -> CLAUDE
            model.startsWith("gemini") -> GEMINI
            else -> OPENAI
        }

        /** Each company's keys start differently, so a pasted key says whose it is. */
        fun ofKey(secret: String): Provider? {
            val key = secret.trim()
            return when {
                key.startsWith("sk-ant-") -> CLAUDE
                key.startsWith("AIza") -> GEMINI
                key.startsWith("sk-") -> OPENAI
                else -> null
            }
        }
    }
}

class ToolSpec(val name: String, val description: String, val schema: Map<String, Any>)

class ToolCall(val id: String, val name: String, val input: JsonObject)

class ToolResult(val call: ToolCall, val text: String, val failed: Boolean = false)

sealed interface Turn {
    class User(val text: String) : Turn
    class Assistant(val text: String) : Turn

    /** A reply that asked for tools, with what the tools returned. */
    class Work(val reply: Reply, val results: List<ToolResult>) : Turn
}

/** One request, written without reference to any company's API. */
class Ask(
    val system: String,
    val turns: List<Turn>,
    val tools: List<ToolSpec> = emptyList(),
    /** How many web searches the model may run; 0 turns search off. */
    val searches: Int = 0,
    /** When set, the reply is JSON of this shape. */
    val schema: Map<String, Any>? = null,
    val maxTokens: Int = 16000,
)

data class Usage(val input: Long = 0, val output: Long = 0, val cacheRead: Long = 0, val cacheWrite: Long = 0, val searches: Long = 0) {
    operator fun plus(o: Usage) = Usage(input + o.input, output + o.output, cacheRead + o.cacheRead, cacheWrite + o.cacheWrite, searches + o.searches)
}

/** [raw] is the reply as its own API returned it, which that API needs back when the
 *  tool results are sent. */
class Reply(val text: String, val calls: List<ToolCall>, val raw: Any?, val usage: Usage)

class Failure(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { BAD_KEY, NO_ACCESS, NO_CREDIT, RATE_LIMIT, OTHER }
}

interface Backend {
    fun send(key: String, model: String, ask: Ask): Reply

    /** The models this key can use, best first. */
    fun models(key: String): List<String>
}

/** Tool rounds made by another company's model cannot be replayed as they were, so they
 *  are retold in words. This only happens when a key fails over in the middle of a reply. */
internal fun retold(turns: List<Turn>, mine: (Any?) -> Boolean): List<Turn> = turns.flatMap { turn ->
    if (turn !is Turn.Work || mine(turn.reply.raw)) listOf(turn) else listOf(
        Turn.Assistant((turn.reply.text + "\n" + turn.reply.calls.joinToString("\n") { "(Used ${it.name} with ${it.input})" }).trim()),
        Turn.User(turn.results.joinToString("\n") { "Result of ${it.call.name}: ${it.text}" }),
    )
}

internal fun toJson(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to toJson(it.value) })
    is Iterable<*> -> JsonArray(value.map(::toJson))
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    else -> JsonPrimitive(value.toString())
}

/** JSON over HTTPS for the two APIs that are called without a library. */
internal object Http {
    class Response(val code: Int, val body: String, val location: String? = null)

    fun call(method: String, url: String, headers: Map<String, String>, body: String? = null, who: String, readMs: Int = 8 * 60_000, follow: Boolean = true): Response {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 30_000
            connection.readTimeout = readMs
            connection.instanceFollowRedirects = follow
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Response(code, text, connection.getHeaderField("Location"))
        } catch (e: IOException) {
            throw Failure(Failure.Kind.OTHER, "Could not reach $who. Check the connection.")
        } finally {
            connection.disconnect()
        }
    }
}
