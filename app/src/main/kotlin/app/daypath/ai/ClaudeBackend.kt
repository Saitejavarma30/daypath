package app.daypath.ai

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.OverloadedException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.ToolResultBlockParam
import com.anthropic.models.messages.WebSearchTool20260318
import com.fasterxml.jackson.databind.JsonNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.time.Duration

/** The Claude API, through Anthropic's own library. */
class ClaudeBackend : Backend {

    override fun models(key: String): List<String> = MODELS

    override fun send(key: String, model: String, ask: Ask): Reply {
        val client = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofMinutes(8)).build()
        try {
            var request = params(model, ask)
            var reply = client.messages().create(request)
            var usage = usageOf(reply)
            // Web search runs on Anthropic's side and can pause a long turn; sending the
            // paused reply back resumes it.
            var resumes = 0
            while (reply.stopReason().orElse(null) == StopReason.PAUSE_TURN && resumes < 5) {
                request = request.toBuilder().addMessage(reply).build()
                reply = client.messages().create(request)
                usage += usageOf(reply)
                resumes++
            }
            when (reply.stopReason().orElse(null)) {
                StopReason.REFUSAL -> throw Failure(Failure.Kind.OTHER, "The model declined this request.")
                StopReason.PAUSE_TURN -> throw Failure(Failure.Kind.OTHER, "The search took too long. Try again.")
                StopReason.MAX_TOKENS -> throw Failure(Failure.Kind.OTHER, "The reply was cut off. Try again.")
                else -> Unit
            }
            val calls = if (reply.stopReason().orElse(null) != StopReason.TOOL_USE) emptyList() else reply.content().mapNotNull { it.toolUse().orElse(null) }.map {
                ToolCall(it.id(), it.name(), runCatching { json.parseToJsonElement(it._input().convert(JsonNode::class.java).toString()).jsonObject }.getOrDefault(JsonObject(emptyMap())))
            }
            val text = reply.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").trim()
            return Reply(text, calls, reply, usage)
        } catch (e: UnauthorizedException) {
            throw Failure(Failure.Kind.BAD_KEY, "rejected")
        } catch (e: PermissionDeniedException) {
            throw Failure(Failure.Kind.NO_ACCESS, "not allowed")
        } catch (e: PaymentRequiredException) {
            throw Failure(Failure.Kind.NO_CREDIT, "out of credit")
        } catch (e: RateLimitException) {
            throw Failure(Failure.Kind.RATE_LIMIT, "rate limited")
        } catch (e: BadRequestException) {
            // An empty prepaid balance is reported as a 400 on some accounts.
            if (e.apiMessage().orElse("").contains("credit balance", ignoreCase = true)) throw Failure(Failure.Kind.NO_CREDIT, "out of credit")
            throw Failure(Failure.Kind.OTHER, "Claude did not accept the request: " + e.apiMessage().orElse(e.message ?: ""))
        } catch (e: NotFoundException) {
            throw Failure(Failure.Kind.OTHER, "The chosen model was not found. Pick another one in the message box.")
        } catch (e: OverloadedException) {
            throw Failure(Failure.Kind.OTHER, "Claude is overloaded at the moment. Try again in a few minutes.")
        } catch (e: AnthropicServiceException) {
            throw Failure(Failure.Kind.OTHER, "Claude API error " + e.statusCode() + ": " + e.apiMessage().orElse(e.message ?: ""))
        } catch (e: AnthropicIoException) {
            throw Failure(Failure.Kind.OTHER, "Could not reach Claude. Check the connection.")
        } finally {
            runCatching { client.close() }
        }
    }

    private fun usageOf(reply: Message): Usage {
        val u = reply.usage()
        return Usage(
            input = u.inputTokens(),
            output = u.outputTokens(),
            cacheRead = u.cacheReadInputTokens().orElse(0L),
            cacheWrite = u.cacheCreationInputTokens().orElse(0L),
            searches = u.serverToolUse().map { it.webSearchRequests() }.orElse(0L),
        )
    }

    companion object {
        val MODELS = listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5", "claude-fable-5-2")
        private val json = Json { ignoreUnknownKeys = true }

        fun params(model: String, ask: Ask): MessageCreateParams {
            val builder = MessageCreateParams.builder().model(model).maxTokens(ask.maxTokens.toLong()).system(ask.system)
            ask.tools.forEach { builder.addTool(tool(it)) }
            if (ask.searches > 0) builder.addTool(WebSearchTool20260318.builder().maxUses(ask.searches.toLong()).build())
            ask.schema?.let { builder.outputConfig(jsonFormat(it)) }
            retold(ask.turns) { it is Message }.forEach { turn ->
                when (turn) {
                    is Turn.User -> builder.addUserMessage(turn.text)
                    is Turn.Assistant -> builder.addAssistantMessage(turn.text)
                    is Turn.Work -> {
                        builder.addMessage(turn.reply.raw as Message)
                        builder.addUserMessageOfContentBlockParams(turn.results.map { result ->
                            ContentBlockParam.ofToolResult(
                                ToolResultBlockParam.builder().toolUseId(result.call.id).content(result.text).isError(result.failed).build(),
                            )
                        })
                    }
                }
            }
            return builder.build()
        }

        fun jsonFormat(schema: Map<String, Any>): OutputConfig {
            val built = JsonOutputFormat.Schema.builder()
            schema.forEach { (key, value) -> built.putAdditionalProperty(key, JsonValue.from(value)) }
            return OutputConfig.builder().format(JsonOutputFormat.builder().schema(built.build()).build()).build()
        }

        fun tool(spec: ToolSpec): Tool = Tool.builder()
            .name(spec.name)
            .description(spec.description)
            .strict(true)
            .inputSchema(
                Tool.InputSchema.builder()
                    .properties(JsonValue.from(spec.schema["properties"]))
                    .required(@Suppress("UNCHECKED_CAST") (spec.schema["required"] as List<String>))
                    .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                    .build(),
            )
            .build()
    }
}
