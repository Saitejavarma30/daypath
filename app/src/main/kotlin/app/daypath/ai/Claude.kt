package app.daypath.ai

import app.daypath.data.Secrets
import app.daypath.data.Spend
import app.daypath.data.Store
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.OverloadedException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.StopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration

class AssistantError(message: String) : Exception(message)

/** Sends requests to the Claude API, moving to the next key when one runs out. */
class Claude(private val store: Store, private val secrets: Secrets) {

    suspend fun send(task: String, params: MessageCreateParams): Message = withContext(Dispatchers.IO) {
        var result: Message? = null
        while (result == null) {
            val now = System.currentTimeMillis()
            val slot = KeyPool.usable(store.state.value, now).firstOrNull()
                ?: throw AssistantError(KeyPool.whyNoneUsable(store.state.value, now))
            val secret = secrets.get(slot.id)
            if (secret.isNullOrBlank()) {
                block(slot.id, Long.MAX_VALUE, "the saved key could not be read, enter it again")
                continue
            }
            val client = AnthropicOkHttpClient.builder().apiKey(secret).timeout(Duration.ofMinutes(8)).build()
            try {
                var request = params
                var reply = client.messages().create(request)
                charge(task, slot.id, slot.label, request, reply)
                // Web search runs on Anthropic's side and can pause a long turn; sending the
                // paused reply back resumes it.
                var resumes = 0
                while (reply.stopReason().orElse(null) == StopReason.PAUSE_TURN && resumes < 5) {
                    request = request.toBuilder().addMessage(reply).build()
                    reply = client.messages().create(request)
                    charge(task, slot.id, slot.label, request, reply)
                    resumes++
                }
                when (reply.stopReason().orElse(null)) {
                    StopReason.REFUSAL -> throw AssistantError("Claude declined this request.")
                    StopReason.PAUSE_TURN -> throw AssistantError("The search took too long. Try again.")
                    StopReason.MAX_TOKENS -> throw AssistantError("The reply was cut off. Try again.")
                    else -> result = reply
                }
            } catch (e: UnauthorizedException) {
                block(slot.id, Long.MAX_VALUE, "the API rejected this key")
            } catch (e: PermissionDeniedException) {
                block(slot.id, Long.MAX_VALUE, "this key is not allowed to use the model")
            } catch (e: PaymentRequiredException) {
                block(slot.id, KeyPool.startOfNextMonth(now), "out of credit")
            } catch (e: RateLimitException) {
                block(slot.id, now + KeyPool.RATE_LIMIT_PAUSE_MS, "rate limited, paused for 15 minutes")
            } catch (e: BadRequestException) {
                // An empty prepaid balance is reported as a 400 on some accounts.
                if (e.apiMessage().orElse("").contains("credit balance", ignoreCase = true)) {
                    block(slot.id, KeyPool.startOfNextMonth(now), "out of credit")
                } else {
                    throw AssistantError("The API did not accept the request: " + e.apiMessage().orElse(e.message ?: ""))
                }
            } catch (e: NotFoundException) {
                throw AssistantError("The chosen model was not found. Pick another model in Settings.")
            } catch (e: OverloadedException) {
                throw AssistantError("Claude is overloaded at the moment. Try again in a few minutes.")
            } catch (e: AnthropicServiceException) {
                throw AssistantError("Claude API error " + e.statusCode() + ": " + e.apiMessage().orElse(e.message ?: ""))
            } catch (e: AnthropicIoException) {
                throw AssistantError("Could not reach the Claude API. Check the connection.")
            } finally {
                runCatching { client.close() }
            }
        }
        result
    }

    private fun block(id: String, until: Long, why: String) {
        store.update { it.copy(keys = KeyPool.block(it.keys, id, until, why)) }
    }

    private fun charge(task: String, keyId: String, keyLabel: String, request: MessageCreateParams, reply: Message) {
        val usage = reply.usage()
        val model = request.model().asString()
        val usd = Pricing.cost(
            model = model,
            inputTokens = usage.inputTokens(),
            outputTokens = usage.outputTokens(),
            cacheReadTokens = usage.cacheReadInputTokens().orElse(0L),
            cacheWriteTokens = usage.cacheCreationInputTokens().orElse(0L),
            searches = usage.serverToolUse().map { it.webSearchRequests() }.orElse(0L),
        )
        val now = System.currentTimeMillis()
        store.update {
            it.copy(
                keys = KeyPool.charge(it.keys, keyId, usd, KeyPool.monthOf(now)),
                spendLog = (it.spendLog + Spend(now, task, keyLabel, model, usd)).takeLast(60),
            )
        }
    }
}
