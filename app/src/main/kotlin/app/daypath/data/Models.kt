package app.daypath.data

import kotlinx.serialization.Serializable

@Serializable
data class AppState(
    val profile: Profile = Profile(),
    val reading: List<ReadingSet> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val jobs: List<Job> = emptyList(),
    val lastJobSearchAt: Long = 0,
    val keys: List<KeySlot> = emptyList(),
    val totalLimitUsd: Double = 600.0,
    val spendLog: List<Spend> = emptyList(),
    val chat: List<ChatTurn> = emptyList(),
    val backgroundRefresh: Boolean = true,
)

@Serializable
data class Profile(
    val about: String = "",
    val readingTopics: String = "",
    val readingLevel: String = "",
    val gymGoal: String = "",
    val gymEquipment: String = "",
    val gymNotes: String = "",
    val jobTitles: String = "",
    val jobLocations: String = "",
    val jobNotes: String = "",
    val jobSites: String = "linkedin.com\nindeed.com\nwellfound.com\nnaukri.com",
    val model: String = "claude-opus-5-5",
) {
    val readingReady get() = readingTopics.isNotBlank()
    val gymReady get() = gymGoal.isNotBlank()
    val jobsReady get() = jobTitles.isNotBlank()
}

/** A set of short cards on one idea. Sets are numbered, never dated: the next one is
 *  written only after this one is finished, however long that takes. */
@Serializable
data class ReadingSet(
    val id: String,
    val number: Int,
    val topic: String,
    val title: String,
    val why: String = "",
    val cards: List<Card> = emptyList(),
    val createdAt: Long = 0,
    val finishedAt: Long = 0,
) {
    val finished get() = finishedAt > 0
    val unseen get() = cards.count { !it.seen }
}

@Serializable
data class Card(
    val id: String,
    val title: String,
    val body: String,
    val takeaway: String = "",
    val seen: Boolean = false,
    val kept: Boolean = false,
    val unclear: Boolean = false,
)

@Serializable
data class Workout(
    val id: String,
    val number: Int,
    val name: String,
    val focus: String = "",
    val note: String = "",
    val exercises: List<Exercise> = emptyList(),
    val createdAt: Long = 0,
    val finishedAt: Long = 0,
    val effort: Int = 0,
    val comment: String = "",
) {
    val finished get() = finishedAt > 0
}

@Serializable
data class Exercise(
    val name: String,
    val target: String,
    val rest: String = "",
    val cue: String = "",
    val done: Boolean = false,
    val actual: String = "",
)

enum class JobStatus { NEW, SAVED, APPLIED, HIDDEN }

@Serializable
data class Job(
    val id: String,
    val title: String,
    val company: String,
    val location: String = "",
    val url: String,
    val source: String = "",
    val fit: String = "",
    val posted: String = "",
    val foundAt: Long = 0,
    val status: JobStatus = JobStatus.NEW,
)

/** One API key. The secret itself lives in [Secrets], keyed by [id]. Order in the list is priority. */
@Serializable
data class KeySlot(
    val id: String,
    val label: String,
    val limitUsd: Double = 200.0,
    val month: String = "",
    val spentUsd: Double = 0.0,
    val blockedUntil: Long = 0,
    val blockedWhy: String = "",
)

@Serializable
data class Spend(val at: Long, val task: String, val keyLabel: String, val model: String, val usd: Double)

@Serializable
data class ChatTurn(val fromUser: Boolean, val text: String)
