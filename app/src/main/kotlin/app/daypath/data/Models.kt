package app.daypath.data

import kotlinx.serialization.Serializable

/** Everything the app knows, as one value. The database holds it in tables; screens read it
 *  from a StateFlow. Chat messages live beside it and are read per thread. */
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
    val backgroundRefresh: Boolean = true,
    /** "system", "light" or "dark". */
    val theme: String = "system",
    val todos: List<Todo> = emptyList(),
    val places: List<Place> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
) {
    /** Sets not finished yet: the shelf to pick from. */
    val shelf: List<ReadingSet> get() = reading.filter { !it.finished }

    /** New sets are written only once this many of the last batch are finished. */
    val shelfNeedsRefill: Boolean get() = shelf.size <= SHELF_SIZE - REFILL_AFTER

    companion object {
        const val SHELF_SIZE = 10
        const val REFILL_AFTER = 4
    }
}

/** What the assistant works from. The defaults are the owner's own starting point, so the
 *  app is useful straight after a key is added. The assistant rewrites these fields when
 *  told something new in chat; there is no form for them. */
@Serializable
data class Profile(
    val about: String = "Learns best from pictures: prefers photos and diagrams next to any explanation.",
    val readingTopics: String = DEFAULT_READING,
    val readingLevel: String = "AI: works with it day to day and wants depth and practical ways to build better things. Photography: learning the craft from the basics up.",
    val gymGoal: String = DEFAULT_GYM_GOAL,
    val gymEquipment: String = DEFAULT_GYM_EQUIPMENT,
    val gymNotes: String = "",
    val jobTitles: String = "AI engineer, software engineer on AI products",
    val jobLocations: String = DEFAULT_JOB_LOCATIONS,
    val jobNotes: String = DEFAULT_JOB_NOTES,
    val jobSites: String = DEFAULT_JOB_SITES,
    val model: String = "claude-opus-5-5",
) {
    companion object {
        const val DEFAULT_JOB_LOCATIONS = "Remote, for companies in the United States"
        const val DEFAULT_JOB_NOTES = "Contract work only: contractor, freelance or hourly roles paid by US companies. No permanent or full-time employee positions."
        const val DEFAULT_JOB_SITES = "jobs.micro1.ai\nmercor.com\nturing.com\nwellfound.com\nlinkedin.com\nweworkremotely.com"
        const val DEFAULT_READING =
            "AI - how models and agents work, how to evaluate them, and how to use them to build better products and make everyday things better. Four sets out of every five.\n" +
                "Photography - light, exposure, composition, lenses, colour and editing. One set out of every five."
        const val DEFAULT_GYM_GOAL =
            "Raise VO2 max as far as it will go. It is low now and has not been measured. Build an aerobic base first, then add hard intervals. Keep some strength work for the whole body."
        const val DEFAULT_GYM_EQUIPMENT =
            "A full gym. Strong preference for machines: treadmill, rower, stationary and fan bike, stair climber, elliptical, pin-loaded and cable machines. Very little dumbbell work, and no barbell lifts unless asked for."
    }
}

@Serializable
data class ReadingSet(
    val id: String,
    val number: Int,
    val topic: String,
    val title: String,
    val why: String,
    val cards: List<Card>,
    val createdAt: Long,
    val finishedAt: Long = 0,
    /** Kept as a whole by the owner. A saved set is never cleared from the shelf. */
    val saved: Boolean = false,
) {
    val finished: Boolean get() = finishedAt > 0
    val started: Boolean get() = cards.any { it.seen }
    val unseen: Int get() = cards.count { !it.seen }
    val minutes: Int get() = (cards.sumOf { it.body.split(' ').size } / 160).coerceAtLeast(2)
}

@Serializable
data class Card(
    val id: String,
    val title: String,
    val body: String,
    val takeaway: String,
    val seen: Boolean = false,
    val kept: Boolean = false,
    val unclear: Boolean = false,
    /** Address of a freely licensed picture, or empty. */
    val image: String = "",
    /** Name of the Wikipedia article the picture comes from. */
    val imageCredit: String = "",
)

@Serializable
data class Workout(
    val id: String,
    val number: Int,
    val name: String,
    val focus: String,
    val note: String,
    val exercises: List<Exercise>,
    val createdAt: Long,
    val finishedAt: Long = 0,
    /** 1 easy .. 5 could not do more. 0 means not rated. */
    val effort: Int = 0,
    val comment: String = "",
    val minutes: Int = 0,
) {
    val finished: Boolean get() = finishedAt > 0
    val doneCount: Int get() = exercises.count { it.done }
}

@Serializable
data class Exercise(
    val name: String,
    val target: String,
    val rest: String,
    val cue: String,
    val done: Boolean = false,
    /** What was really done, when it differs from the target. */
    val actual: String = "",
    /** Id in the bundled exercise catalogue, used to show photos. Empty when none fits. */
    val photo: String = "",
)

@Serializable
enum class JobStatus { NEW, SAVED, APPLIED, HIDDEN }

@Serializable
data class Job(
    val id: String,
    val title: String,
    val company: String,
    val location: String,
    val url: String,
    val source: String,
    val fit: String,
    val posted: String,
    val foundAt: Long,
    val status: JobStatus = JobStatus.NEW,
    /** Marked by the owner once the interview for this opening is done. */
    val interviewed: Boolean = false,
)

/** One thing to do, on a named list such as "To do" or "Shopping". */
@Serializable
data class Todo(val id: String, val list: String, val text: String, val createdAt: Long, val doneAt: Long = 0) {
    val done: Boolean get() = doneAt > 0
}

/** Where something was put. One entry per thing; saying it again moves it. */
@Serializable
data class Place(val id: String, val item: String, val place: String, val at: Long)

/** One entry in a day-to-day tracker, such as water, weight or sleep. */
@Serializable
data class LogEntry(val id: String, val tracker: String, val value: String, val note: String, val at: Long)

/** One API key. The secret itself is kept apart, encrypted; this is the bookkeeping. */
@Serializable
data class KeySlot(
    val id: String,
    val label: String,
    val limitUsd: Double = 200.0,
    val month: String = "",
    val spentUsd: Double = 0.0,
    val blockedUntil: Long = 0,
    val blockedWhy: String = "",
    /** "claude", "gemini" or "openai". */
    val provider: String = "claude",
    /** The models this key can use, as its company listed them. Claude's are built in. */
    val models: List<String> = emptyList(),
)

@Serializable
data class Spend(val at: Long, val task: String, val keyLabel: String, val model: String, val usd: Double)

/** The main chat and one subchat per area. A subchat sees the main chat's recent messages,
 *  so a question that moves there keeps its context. */
enum class Area(val id: String, val title: String) {
    MAIN("main", "Daypath"),
    READ("read", "Read"),
    TRAIN("train", "Train"),
    JOBS("jobs", "Jobs");

    companion object {
        fun of(id: String): Area = entries.firstOrNull { it.id == id } ?: MAIN
    }
}

data class ChatMessage(
    val id: Long,
    val area: Area,
    val fromUser: Boolean,
    val text: String,
    /** Area this message points to, shown as a button. Null for none. */
    val link: Area?,
    val at: Long,
)
