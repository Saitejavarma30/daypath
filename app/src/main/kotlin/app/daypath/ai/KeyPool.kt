package app.daypath.ai

import app.daypath.data.AppState
import app.daypath.data.KeySlot
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Decides which API key the next request uses. Keys are tried in list order; a key is
 *  skipped once it has reached its monthly limit or the API has turned it down. */
object KeyPool {
    const val RATE_LIMIT_PAUSE_MS = 15 * 60 * 1000L

    fun monthOf(now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        YearMonth.from(Instant.ofEpochMilli(now).atZone(zone)).toString()

    fun startOfNextMonth(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        YearMonth.from(Instant.ofEpochMilli(now).atZone(zone)).plusMonths(1)
            .atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Spend counters are per calendar month, because that is how the bill arrives. */
    fun rollMonth(keys: List<KeySlot>, month: String): List<KeySlot> =
        keys.map { if (it.month == month) it else it.copy(month = month, spentUsd = 0.0) }

    fun totalSpent(keys: List<KeySlot>, month: String): Double =
        keys.filter { it.month == month }.sumOf { it.spentUsd }

    fun usable(state: AppState, now: Long): List<KeySlot> {
        val month = monthOf(now)
        val keys = rollMonth(state.keys, month)
        if (totalSpent(keys, month) >= state.totalLimitUsd) return emptyList()
        return keys.filter { it.spentUsd < it.limitUsd && it.blockedUntil <= now }
    }

    /** The key the next request goes to: the first usable key of the chosen model's
     *  company. A key from another company is never picked here; see [backup]. */
    fun next(state: AppState, now: Long): KeySlot? {
        val wanted = Provider.ofModel(state.profile.model).id
        return usable(state, now).firstOrNull { it.provider == wanted }
    }

    /** A usable key from a different company, to offer when the chosen one has none left. */
    fun backup(state: AppState, now: Long): KeySlot? {
        val wanted = Provider.ofModel(state.profile.model).id
        return usable(state, now).firstOrNull { it.provider != wanted }
    }

    /** The model a key is used with: the chosen one when it is that company's, otherwise
     *  the company's best. Null when the key's model list has not been loaded yet. */
    fun modelFor(state: AppState, slot: KeySlot): String? {
        val chosen = state.profile.model
        // A company's name alone stands for "its best model", used until its list has loaded.
        return if (Provider.ofModel(chosen).id == slot.provider && chosen != slot.provider) chosen else modelsOf(slot).firstOrNull()
    }

    fun modelsOf(slot: KeySlot): List<String> =
        if (slot.provider == Provider.CLAUDE.id) ClaudeBackend.MODELS else slot.models

    /** What the model picker offers: every company that has a key, with its models. */
    fun choices(state: AppState): List<Pair<Provider, List<String>>> =
        Provider.entries.mapNotNull { provider ->
            val keys = state.keys.filter { it.provider == provider.id }
            if (keys.isEmpty()) null else provider to (keys.map(::modelsOf).firstOrNull { it.isNotEmpty() } ?: emptyList())
        }

    fun whyNoneUsable(state: AppState, now: Long): String {
        val month = monthOf(now)
        val keys = rollMonth(state.keys, month)
        val cap = state.totalLimitUsd.toInt()
        return when {
            keys.isEmpty() -> "Add an API key in Settings first."
            totalSpent(keys, month) >= state.totalLimitUsd ->
                "This month's total limit of " + cap + " USD is used up."
            backup(state, now) != null -> {
                val wanted = Provider.ofModel(state.profile.model)
                val mine = keys.filter { it.provider == wanted.id }
                if (mine.isEmpty()) "There is no ${wanted.title} key, and the chosen model is one of ${wanted.title}'s."
                else "No ${wanted.title} key can be used right now. " + mine.joinToString(" ") { k ->
                    if (k.blockedUntil > now) k.label + ": " + k.blockedWhy + "." else k.label + ": monthly limit reached."
                }
            }
            else -> "No key can be used right now. " + keys.joinToString(" ") { k ->
                if (k.blockedUntil > now) k.label + ": " + k.blockedWhy + "."
                else k.label + ": monthly limit reached."
            }
        }
    }

    fun charge(keys: List<KeySlot>, id: String, usd: Double, month: String): List<KeySlot> =
        rollMonth(keys, month).map { if (it.id == id) it.copy(spentUsd = it.spentUsd + usd) else it }

    fun block(keys: List<KeySlot>, id: String, until: Long, why: String): List<KeySlot> =
        keys.map { if (it.id == id) it.copy(blockedUntil = until, blockedWhy = why) else it }

    fun unblock(keys: List<KeySlot>, id: String): List<KeySlot> =
        keys.map { if (it.id == id) it.copy(blockedUntil = 0, blockedWhy = "") else it }
}

/** List prices in US dollars per million tokens. The figures the app shows are estimates,
 *  and rougher for Gemini and OpenAI models, whose prices are matched by name; each
 *  company's own console has the real bill. */
object Pricing {
    data class Rate(val input: Double, val output: Double)

    val models = listOf(
        "claude-opus-5-5" to Rate(4.0, 20.0),
        "claude-sonnet-5-5" to Rate(2.0, 10.0),
        "claude-haiku-5-5" to Rate(0.10, 0.50),
        "claude-fable-5-2" to Rate(8.0, 40.0),
    )
    private const val WEB_SEARCH_USD = 0.01

    /** Part of a model's name, and the rate for names that hold it. First match wins. */
    private val byName = listOf(
        "flash-lite" to Rate(0.10, 0.40), "flash" to Rate(0.75, 3.75), "gemini" to Rate(1.5, 7.5),
        "nano" to Rate(0.10, 0.50), "luna" to Rate(0.10, 0.50), "mini" to Rate(0.50, 2.50),
        "astra" to Rate(8.0, 40.0), "pro" to Rate(8.0, 40.0),
    )
    private val other = Rate(2.0, 10.0)

    fun rate(model: String): Rate =
        models.firstOrNull { it.first == model }?.second
            ?: if (model.startsWith("claude")) models.first().second else byName.firstOrNull { it.first in model }?.second ?: other

    fun cost(model: String, usage: Usage): Double =
        cost(model, usage.input, usage.output, usage.cacheRead, usage.cacheWrite, usage.searches)

    fun cost(
        model: String,
        inputTokens: Long,
        outputTokens: Long,
        cacheReadTokens: Long,
        cacheWriteTokens: Long,
        searches: Long,
    ): Double {
        val rate = rate(model)
        val tokens = inputTokens * rate.input + outputTokens * rate.output +
            cacheReadTokens * rate.input * 0.1 + cacheWriteTokens * rate.input * 1.25
        return tokens / 1_000_000 + searches * WEB_SEARCH_USD
    }
}
