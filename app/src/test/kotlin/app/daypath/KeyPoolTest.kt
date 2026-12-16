package app.daypath

import app.daypath.ai.KeyPool
import app.daypath.ai.Planner
import app.daypath.ai.Pricing
import app.daypath.data.AppState
import app.daypath.data.Job
import app.daypath.data.JobStatus
import app.daypath.data.KeySlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class KeyPoolTest {
    private val zone = ZoneId.systemDefault()
    private val now = ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val month = "2026-12"

    private fun key(id: String, spent: Double = 0.0, limit: Double = 200.0, blockedUntil: Long = 0, m: String = month) =
        KeySlot(id, id, limit, m, spent, blockedUntil, if (blockedUntil > 0) "blocked" else "")

    @Test
    fun firstKeyIsUsedWhileItHasBudget() {
        val state = AppState(keys = listOf(key("a", 10.0), key("b")))
        assertEquals("a", KeyPool.usable(state, now).first().id)
    }

    @Test
    fun movesToSecondKeyWhenFirstReachesItsLimit() {
        val state = AppState(keys = listOf(key("a", 200.0), key("b")))
        assertEquals(listOf("b"), KeyPool.usable(state, now).map { it.id })
    }

    @Test
    fun skipsBlockedKeyUntilTheBlockExpires() {
        val state = AppState(keys = listOf(key("a", blockedUntil = now + 1000), key("b")))
        assertEquals("b", KeyPool.usable(state, now).first().id)
        assertEquals("a", KeyPool.usable(state, now + 2000).first().id)
    }

    @Test
    fun totalLimitStopsEveryKey() {
        val state = AppState(keys = listOf(key("a", 150.0), key("b", 100.0)), totalLimitUsd = 250.0)
        assertTrue(KeyPool.usable(state, now).isEmpty())
        assertTrue(KeyPool.whyNoneUsable(state, now).contains("total limit"))
    }

    @Test
    fun spendResetsInANewMonth() {
        val state = AppState(keys = listOf(key("a", 200.0, m = "2026-11")))
        assertEquals("a", KeyPool.usable(state, now).first().id)
        assertEquals(0.0, KeyPool.totalSpent(KeyPool.rollMonth(state.keys, month), month), 0.0)
    }

    @Test
    fun chargeAddsToTheRightKey() {
        val keys = KeyPool.charge(listOf(key("a", 1.0), key("b")), "b", 0.5, month)
        assertEquals(1.0, keys[0].spentUsd, 1e-9)
        assertEquals(0.5, keys[1].spentUsd, 1e-9)
    }

    @Test
    fun outOfCreditBlockLastsUntilNextMonth() {
        val until = KeyPool.startOfNextMonth(now, zone)
        assertEquals("2027-01", KeyPool.monthOf(until, zone))
        assertEquals("2026-12", KeyPool.monthOf(until - 1, zone))
    }

    @Test
    fun costUsesListPrices() {
        // 1M input and 1M output tokens on Opus 5.5, plus 3 searches.
        assertEquals(24.03, Pricing.cost("claude-opus-5-5", 1_000_000, 1_000_000, 0, 0, 3), 1e-6)
    }

    @Test
    fun jobIdIgnoresTrackingAndFragments() {
        assertEquals(Planner.jobId("https://X.com/jobs/1/"), Planner.jobId("https://x.com/jobs/1?utm_source=a#top"))
    }

    @Test
    fun trimKeepsSavedAndAppliedJobs() {
        val jobs = (1..400).map { Job("$it", "t", "c", "l", "u$it", "s", "f", "p", foundAt = it.toLong(), status = if (it == 1) JobStatus.APPLIED else JobStatus.NEW) }
        val trimmed = Planner.trimJobs(jobs)
        assertEquals(300, trimmed.size)
        assertTrue(trimmed.any { it.id == "1" })
        assertTrue(trimmed.none { it.id == "2" })
    }

    @Test
    fun gapIsCountedInWholeDays() {
        assertEquals(2, Planner.daysBetween(now - 2 * 86_400_000L - 5000, now))
        assertEquals(0, Planner.daysBetween(0, now))
    }
}
