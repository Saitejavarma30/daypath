package app.daypath.ai

import app.daypath.data.Spend
import app.daypath.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AssistantError(message: String) : Exception(message)

/** The chosen company has no key left, and a key from another company could do the work.
 *  The app asks before it uses that one. */
class NeedsOtherCompany(message: String, val keyId: String, val keyLabel: String) : AssistantError(message)

/** Sends a request with the chosen model, moving to the next key of the same company when
 *  one runs out. It never moves to another company's key by itself. */
class Ai(
    private val store: Store,
    /** Reads a saved key by its id. */
    private val secretOf: (String) -> String?,
    private val backends: Map<Provider, Backend> = mapOf(
        Provider.CLAUDE to ClaudeBackend(),
        Provider.GEMINI to GeminiBackend(),
        Provider.OPENAI to OpenAiBackend(),
    ),
) {
    suspend fun send(task: String, ask: Ask): Reply = withContext(Dispatchers.IO) {
        var result: Reply? = null
        while (result == null) {
            val now = System.currentTimeMillis()
            val state = store.state.value
            val slot = KeyPool.next(state, now) ?: throw (
                KeyPool.backup(state, now)?.let { NeedsOtherCompany(KeyPool.whyNoneUsable(state, now), it.id, it.label) }
                    ?: AssistantError(KeyPool.whyNoneUsable(state, now))
                )
            val provider = Provider.of(slot.provider)
            val backend = backends.getValue(provider)
            val secret = secretOf(slot.id)
            if (secret.isNullOrBlank()) {
                block(slot.id, Long.MAX_VALUE, "the saved key could not be read, enter it again")
                continue
            }
            try {
                val model = KeyPool.modelFor(state, slot) ?: loadModels(slot.id, secret, backend).firstOrNull()
                    ?: throw Failure(Failure.Kind.NO_ACCESS, "no models")
                val reply = backend.send(secret, model, ask)
                charge(task, slot.id, slot.label, model, reply.usage)
                result = reply
            } catch (e: Failure) {
                when (e.kind) {
                    Failure.Kind.BAD_KEY -> block(slot.id, Long.MAX_VALUE, "${provider.title} rejected this key")
                    Failure.Kind.NO_ACCESS -> block(slot.id, Long.MAX_VALUE, "this key is not allowed to use the model")
                    Failure.Kind.NO_CREDIT -> block(slot.id, KeyPool.startOfNextMonth(now), "out of credit")
                    Failure.Kind.RATE_LIMIT -> block(slot.id, now + KeyPool.RATE_LIMIT_PAUSE_MS, "rate limited, paused for 15 minutes")
                    Failure.Kind.OTHER -> throw AssistantError(e.message ?: "The request failed.")
                }
            }
        }
        result
    }

    /** Asks the key's company which models it can use and saves the list with the key. */
    suspend fun refreshModels(keyId: String): List<String> = withContext(Dispatchers.IO) {
        val slot = store.state.value.keys.firstOrNull { it.id == keyId } ?: return@withContext emptyList()
        val secret = secretOf(keyId) ?: return@withContext emptyList()
        runCatching { loadModels(keyId, secret, backends.getValue(Provider.of(slot.provider))) }.getOrDefault(emptyList())
    }

    private fun loadModels(keyId: String, secret: String, backend: Backend): List<String> {
        val models = backend.models(secret)
        store.update { s -> s.copy(keys = s.keys.map { if (it.id == keyId) it.copy(models = models) else it }) }
        return models
    }

    private fun block(id: String, until: Long, why: String) {
        store.update { it.copy(keys = KeyPool.block(it.keys, id, until, why)) }
    }

    private fun charge(task: String, keyId: String, keyLabel: String, model: String, usage: Usage) {
        val usd = Pricing.cost(model, usage)
        val now = System.currentTimeMillis()
        store.update {
            it.copy(
                keys = KeyPool.charge(it.keys, keyId, usd, KeyPool.monthOf(now)),
                spendLog = (it.spendLog + Spend(now, task, keyLabel, model, usd)).takeLast(60),
            )
        }
    }
}
