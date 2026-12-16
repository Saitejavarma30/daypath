package app.daypath.ai

import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.data.ChatMessage
import app.daypath.data.JobStatus

object Prompts {

    /** Turns the shared rule file into instructions. Entries written as patterns are for the
     *  checker script only, so they are left out here. */
    fun styleRules(asset: String): String {
        val words = mutableListOf<String>()
        var inWords = false
        asset.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.isEmpty() || line.startsWith("#") -> Unit
                line.startsWith("[") -> inWords = line == "[words]"
                inWords -> words += line
            }
        }
        return """
            How to write, in everything you produce:
            - Plain, direct sentences, as a well-read friend would say them. Vary sentence length.
            - Say what a thing is or has, using "is" and "has", not grander verbs.
            - No praise of the reader, no cheerleading, no sales language, no exclamation marks.
            - No openers such as "Of course" or "Here is", and no closing offers of more help.
            - No "not just X but Y" constructions, and no habit of listing things in threes.
            - No claims about what experts or studies say unless you name the source.
            - No markdown: no asterisks, no headings, no bullet characters. No emoji. Use a plain hyphen where a dash is needed and straight quotes.
            - Sentence case for every title.
            - Prefer numbers, names and examples to adjectives.
            - Do not use these words or phrases: ${words.joinToString(", ")}.
        """.trimIndent()
    }

    fun system(about: String, styleRules: String): String = buildString {
        appendLine("You are the assistant inside Daypath, a private app used by one person. You write their reading cards, plan their gym sessions, find job openings for them and answer whatever else they ask.")
        if (about.isNotBlank()) {
            appendLine()
            appendLine("What they have told you about themselves:")
            appendLine(about.trim())
        }
        appendLine()
        appendLine("The app works in sequence, not by calendar. Each new item follows from the last one they finished, however many days have passed. Never skip ahead to make up for missed days and never mention streaks.")
        appendLine()
        append(styleRules)
    }

    private fun gapLine(days: Long, what: String): String = when {
        days >= 2 -> "They last finished a $what $days days ago. Carry on from where they stopped."
        else -> ""
    }

    /** Asks for the titles of the next [count] sets, so a whole shelf can be planned at once. */
    fun shelfPlan(s: AppState, count: Int, request: String, skill: String): String = buildString {
        appendLine("Plan the next $count reading sets for their shelf. They pick from the shelf in any order, so each set must stand on its own. Give only the topic, title and why for each; the cards are written afterwards.")
        appendLine()
        appendLine("Subjects they are studying:")
        appendLine(s.profile.readingTopics.trim())
        if (s.profile.readingLevel.isNotBlank()) appendLine("Their level: ${s.profile.readingLevel.trim()}")
        appendLine("Keep the proportion between subjects across these $count sets. Spread each subject over different ideas instead of several sets on one.")
        val done = s.reading.filter { it.finished }
        if (done.isNotEmpty()) {
            appendLine()
            appendLine("Sets they finished, oldest first. Build on these and do not repeat them:")
            done.takeLast(40).forEach { set ->
                val unclear = set.cards.filter { it.unclear }.map { it.title }
                appendLine("- [${set.topic}] ${set.title}" + if (unclear.isNotEmpty()) " | marked unclear: ${unclear.joinToString("; ")}" else "")
            }
        }
        if (s.shelf.isNotEmpty()) {
            appendLine()
            appendLine("Already waiting on the shelf, do not repeat:")
            s.shelf.forEach { appendLine("- [${it.topic}] ${it.title}") }
        }
        if (request.isNotBlank()) {
            appendLine()
            appendLine("They asked for this: ${request.trim()}")
        }
        appendLine()
        append(skill)
    }

    fun readingSet(s: AppState, number: Int, request: String, now: Long, skill: String, planned: String = ""): String = buildString {
        val done = s.reading.filter { it.finished }
        appendLine("Write reading set number $number.")
        if (planned.isNotEmpty()) appendLine("It has been planned as: $planned. Keep that topic and title.")
        appendLine()
        appendLine("Subjects they are studying:")
        appendLine(s.profile.readingTopics.trim())
        if (s.profile.readingLevel.isNotBlank()) appendLine("Their level: ${s.profile.readingLevel.trim()}")
        appendLine()
        if (done.isEmpty()) {
            appendLine("They have not finished a set yet.")
        } else {
            appendLine("Sets finished so far, oldest first:")
            done.takeLast(40).forEach { set ->
                append("${set.number}. [${set.topic}] ${set.title}")
                val unclear = set.cards.filter { it.unclear }.map { it.title }
                val kept = set.cards.filter { it.kept }.map { it.title }
                if (unclear.isNotEmpty()) append(" | marked unclear: ${unclear.joinToString("; ")}")
                if (kept.isNotEmpty()) append(" | kept: ${kept.joinToString("; ")}")
                appendLine()
            }
            if (s.shelf.isNotEmpty()) appendLine("Already waiting on the shelf, do not repeat: " + s.shelf.joinToString("; ") { it.title })
        }
        if (request.isNotBlank()) {
            appendLine()
            appendLine("They asked for this in the next set: ${request.trim()}")
        }
        appendLine()
        append(skill)
    }

    fun workout(s: AppState, number: Int, request: String, now: Long, skill: String, catalogue: String = ""): String = buildString {
        val done = s.workouts.filter { it.finished }
        appendLine("Plan gym session number $number.")
        appendLine()
        appendLine("Goal: ${s.profile.gymGoal.trim()}")
        if (s.profile.gymEquipment.isNotBlank()) appendLine("Equipment available: ${s.profile.gymEquipment.trim()}")
        if (s.profile.gymNotes.isNotBlank()) appendLine("Injuries, limits and preferences: ${s.profile.gymNotes.trim()}")
        appendLine()
        if (done.isEmpty()) {
            appendLine("This is the first session. Choose conservative starting loads and say in the note that the first session is for finding working weights.")
        } else {
            appendLine("Recent sessions, oldest first, with what they logged:")
            done.takeLast(6).forEach { w ->
                appendLine("Session ${w.number}: ${w.name} (${w.focus}), planned for ${w.minutes} min. Effort ${w.effort} out of 5.${if (w.comment.isNotBlank()) " Their note: ${w.comment}" else ""}")
                w.exercises.forEach { e ->
                    val result = when {
                        !e.done -> "skipped"
                        e.actual.isNotBlank() -> "did ${e.actual}"
                        else -> "done as planned"
                    }
                    appendLine("  ${e.name}: planned ${e.target}, $result")
                }
            }
            val gap = Planner.daysBetween(done.last().finishedAt, now)
            if (gap >= 2) appendLine(gapLine(gap, "session"))
            if (gap >= 8) appendLine("After a break this long, take about 10 percent off the loads for this one session.")
        }
        if (request.isNotBlank()) {
            appendLine()
            appendLine("They asked for this in the next session: ${request.trim()}")
        }
        appendLine()
        appendLine(skill)
        if (catalogue.isNotEmpty()) {
            appendLine()
            appendLine("Exercises with photos, grouped by equipment and main muscle. Choose from these wherever one fits and put its id, exactly as written, in the photo field:")
            append(catalogue)
        }
    }

    fun jobSearch(s: AppState, skill: String): String = buildString {
        appendLine("Find current job openings for them.")
        appendLine()
        appendLine("Roles wanted: ${s.profile.jobTitles.trim()}")
        if (s.profile.jobLocations.isNotBlank()) appendLine("Locations or remote: ${s.profile.jobLocations.trim()}")
        if (s.profile.jobNotes.isNotBlank()) appendLine("Other requirements: ${s.profile.jobNotes.trim()}")
        val sites = s.profile.jobSites.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (sites.isNotEmpty()) appendLine("Portals to check first: ${sites.joinToString(", ")}. Company career pages are fine too.")
        val applied = s.jobs.filter { it.status == JobStatus.APPLIED || it.status == JobStatus.SAVED }.take(15)
        if (applied.isNotEmpty()) {
            appendLine()
            appendLine("Openings they saved or applied to, as a guide to their taste:")
            applied.forEach { appendLine("- ${it.title} at ${it.company}") }
        }
        val hidden = s.jobs.filter { it.status == JobStatus.HIDDEN }.take(15)
        if (hidden.isNotEmpty()) {
            appendLine()
            appendLine("Openings they deleted as irrelevant, so avoid similar ones:")
            hidden.forEach { appendLine("- ${it.title} at ${it.company}") }
        }
        val known = s.jobs.take(80)
        if (known.isNotEmpty()) {
            appendLine()
            appendLine("Already in their list, do not repeat:")
            known.forEach { appendLine(it.url) }
        }
        appendLine()
        append(skill)
    }

    /** What a chat thread is told before the conversation: its skill, what is saved about
     *  the person, where each area stands, and for a subchat the recent main chat. */
    /** Put in front of the reading thread when a question is asked from an open card. */
    fun cardFocus(setTitle: String, number: Int, title: String, body: String, takeaway: String): String =
        "They are asking from inside the reader. The card open in front of them is card $number of \"$setTitle\":\n" +
            "Title: $title\n$body\nTakeaway: $takeaway\n" +
            "Their newest message is about this card unless it plainly is not. Answer it directly, in a few sentences, and use an example where that helps."

    fun chatContext(s: AppState, now: Long, area: Area, skills: String, mainChat: List<ChatMessage>): String = buildString {
        appendLine(skills)
        appendLine()
        appendLine("What is saved about them:")
        val p = s.profile
        fun line(name: String, value: String) = appendLine("- $name: ${value.trim().replace("\n", " / ").ifEmpty { "(nothing yet)" }}")
        line("about", p.about)
        line("reading subjects", p.readingTopics)
        line("reading level", p.readingLevel)
        line("training goal", p.gymGoal)
        line("equipment", p.gymEquipment)
        line("injuries, limits, numbers", p.gymNotes)
        line("job roles wanted", p.jobTitles)
        line("job locations", p.jobLocations)
        line("job requirements", p.jobNotes)
        appendLine()
        appendLine("Where things stand:")
        val set = s.reading.lastOrNull()
        if (set == null) appendLine("Reading: no set written yet.") else {
            val status = if (set.finished) "finished" else "${set.unseen} of ${set.cards.size} cards unread"
            appendLine("Reading: set ${set.number}, \"${set.title}\" on ${set.topic}, $status. ${s.reading.count { it.finished }} sets finished in all.")
            if (area == Area.READ) {
                set.cards.forEachIndexed { i, card -> appendLine("  Card ${i + 1}, ${card.title}${if (card.unclear) " (marked unclear)" else ""}: ${card.body}") }
                s.reading.dropLast(1).takeLast(12).forEach { appendLine("  Earlier: set ${it.number} [${it.topic}] ${it.title}") }
            }
        }
        val workout = s.workouts.lastOrNull()
        if (workout == null) appendLine("Training: no session planned yet.") else {
            appendLine("Training: session ${workout.number}, ${workout.name}, ${if (workout.finished) "finished" else "${workout.doneCount} of ${workout.exercises.size} done"}.")
            if (area == Area.TRAIN) {
                workout.exercises.forEach { appendLine("  ${it.name}: ${it.target}, rest ${it.rest}${if (it.actual.isNotBlank()) ", logged ${it.actual}" else ""}") }
                s.workouts.filter { it.finished }.takeLast(5).forEach {
                    appendLine("  Earlier: session ${it.number} ${it.name}, effort ${it.effort} of 5${if (it.comment.isNotBlank()) ", note: ${it.comment}" else ""}")
                }
            }
        }
        val new = s.jobs.count { it.status == JobStatus.NEW }
        appendLine("Jobs: $new new, ${s.jobs.count { it.status == JobStatus.SAVED }} saved, ${s.jobs.count { it.status == JobStatus.APPLIED }} applied.")
        if (area == Area.JOBS) s.jobs.filter { it.status != JobStatus.HIDDEN }.take(20).forEach {
            appendLine("  ${it.status.name.lowercase()}: ${it.title} at ${it.company}, ${it.location}. ${it.fit}")
        }
        val lastDone = maxOf(s.reading.maxOfOrNull { it.finishedAt } ?: 0, s.workouts.maxOfOrNull { it.finishedAt } ?: 0)
        if (lastDone > 0) appendLine("Days since they last finished anything: ${Planner.daysBetween(lastDone, now)}.")
        val open = s.todos.filter { !it.done }
        if (open.isNotEmpty()) {
            appendLine()
            appendLine("Open to-do items:")
            open.groupBy { it.list }.forEach { (list, items) -> appendLine("- $list: " + items.take(30).joinToString("; ") { it.text }) }
        }
        if (s.places.isNotEmpty()) {
            appendLine()
            appendLine("Where they said things are:")
            s.places.take(80).forEach { appendLine("- ${it.item}: ${it.place} (noted ${Planner.daysBetween(it.at, now)} days ago)") }
        }
        if (s.dailies.isNotEmpty()) {
            val day = app.daypath.data.Daily.today(now)
            appendLine()
            appendLine("Daily items, with today's count:")
            s.dailies.forEach { appendLine("- ${it.name}: ${it.count(day)} of ${it.goal} ${it.unit}".trimEnd() + if (it.auto.isNotEmpty()) " (the app ticks this itself)" else "") }
        }
        if (s.logs.isNotEmpty()) {
            appendLine()
            appendLine("Trackers, latest entry first:")
            s.logs.groupBy { it.tracker }.forEach { (name, entries) ->
                appendLine("- $name: " + entries.take(5).joinToString("; ") { "${it.value} (${Planner.daysBetween(it.at, now)} days ago)" })
            }
        }
        if (area != Area.MAIN && mainChat.isNotEmpty()) {
            appendLine()
            appendLine("This is the ${area.title} thread. Recent messages from the main chat, for context:")
            mainChat.forEach { appendLine("${if (it.fromUser) "They" else "You"}: ${it.text.take(600)}") }
        }
    }
}

/** JSON schemas for the structured replies. Every field is required and no extras are allowed. */
object Schemas {
    private fun str(description: String = ""): Map<String, Any> =
        if (description.isEmpty()) mapOf("type" to "string") else mapOf("type" to "string", "description" to description)

    private fun obj(vararg fields: Pair<String, Map<String, Any>>): Map<String, Any> = mapOf(
        "type" to "object",
        "properties" to mapOf(*fields),
        "required" to fields.map { it.first },
        "additionalProperties" to false,
    )

    private fun list(item: Map<String, Any>): Map<String, Any> = mapOf("type" to "array", "items" to item)

    val readingSet = obj(
        "topic" to str(),
        "title" to str(),
        "why" to str(),
        "cards" to list(obj("title" to str(), "body" to str(), "takeaway" to str(), "picture" to str("Title of the English Wikipedia article whose lead image best shows this card's idea as a photograph or diagram. Empty string if no article fits."))),
    )

    val workout = obj(
        "name" to str(),
        "focus" to str(),
        "note" to str(),
        "minutes" to mapOf("type" to "integer", "description" to "Planned length of the whole session in minutes"),
        "exercises" to list(obj("name" to str(), "target" to str(), "rest" to str(), "cue" to str(), "photo" to str("Id from the exercise list, or an empty string"))),
    )

    val jobList = obj(
        "jobs" to list(
            obj(
                "title" to str(),
                "company" to str(),
                "location" to str(),
                "url" to str("Direct link to the posting"),
                "source" to str(),
                "posted" to str(),
                "fit" to str(),
            ),
        ),
    )

    val profileFields = listOf(
        "about" to "Who they are and anything general to keep in mind",
        "reading_topics" to "Subjects they study, separated by semicolons",
        "reading_level" to "Their level in those subjects",
        "gym_goal" to "What they train for, and how often or how long if they said",
        "gym_equipment" to "Equipment they have access to",
        "gym_notes" to "Injuries, limits, current working weights, preferences",
        "job_titles" to "Roles they want",
        "job_locations" to "Cities, countries or remote",
        "job_notes" to "Experience, salary floor, visa, company type, what to avoid",
    )

    val profileUpdate = obj(*profileFields.map { (name, about) -> name to str("$about. Empty string means no change.") }.toTypedArray())

    val planRequest = obj(
        "request" to str("What they asked for in their own words, or an empty string"),
        "replace_unfinished" to mapOf("type" to "boolean", "description" to "True to clear what is waiting first. For reading this removes the unread, unsaved sets from the shelf and writes a fresh shelf."),
    )

    val shelfPlan = obj("sets" to list(obj("topic" to str(), "title" to str(), "why" to str())))

    val addTodo = obj(
        "list" to str("Name of the list, reusing an existing one where it fits. Empty string for the general to-do list."),
        "text" to str("The thing to do, in a few words"),
    )
    val completeTodo = obj("text" to str("The open item, as it is written on the list"))
    val rememberPlace = obj("item" to str("The thing, for example Keys or Passport"), "place" to str("Where it is"))
    private fun int(description: String): Map<String, Any> = mapOf("type" to "integer", "description" to description)
    val addDaily = obj(
        "name" to str("Short name, for example Water, Stretch or Read one set"),
        "goal" to int("How many times or units a day. 1 makes a tick box."),
        "unit" to str("What is counted, for example glasses or minutes, or an empty string for a tick box"),
    )
    val logDaily = obj("name" to str("The daily item, as it is named in their list"), "count" to int("How much to add. 1 for a tick."))

    val logTracker = obj(
        "tracker" to str("Name of the tracker, reusing an existing one where it fits, for example Water or Weight"),
        "value" to str("The amount with its unit, for example 2 glasses or 72.4 kg"),
        "note" to str("Anything extra they said, or an empty string"),
    )

    val updateJob = obj(
        "match" to str("Words from the title or company of the opening in their list"),
        "status" to mapOf("type" to "string", "enum" to listOf("unchanged", "new", "saved", "applied", "deleted")),
        "interview" to mapOf("type" to "string", "enum" to listOf("unchanged", "given", "not_given")),
    )

    val nothing = obj()

    val handOver = obj(
        "area" to mapOf("type" to "string", "enum" to listOf("read", "train", "jobs")),
        "note" to str("One short sentence telling them what will happen there"),
    )
}
