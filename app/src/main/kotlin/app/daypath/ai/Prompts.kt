package app.daypath.ai

import app.daypath.data.AppState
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
        appendLine("You are the planning engine inside Daypath, a private app used by one person. You write their reading cards, plan their gym sessions, find job openings for them and answer their questions.")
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

    fun readingSet(s: AppState, number: Int, request: String, now: Long, skill: String): String = buildString {
        val done = s.reading.filter { it.finished }
        appendLine("Write reading set number $number.")
        appendLine()
        appendLine("Subjects they are studying:")
        appendLine(s.profile.readingTopics.trim())
        if (s.profile.readingLevel.isNotBlank()) appendLine("Their level: ${s.profile.readingLevel.trim()}")
        appendLine()
        if (done.isEmpty()) {
            appendLine("This is the first set. Start with the idea the rest of the first subject depends on.")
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
            val gap = gapLine(Planner.daysBetween(done.last().finishedAt, now), "set")
            if (gap.isNotEmpty()) {
                appendLine(gap)
                appendLine("Make the first card a two-sentence reminder of the last set, then continue.")
            }
        }
        if (request.isNotBlank()) {
            appendLine()
            appendLine("They asked for this in the next set: ${request.trim()}")
        }
        appendLine()
        append(skill)
    }

    fun workout(s: AppState, number: Int, request: String, now: Long, skill: String): String = buildString {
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
                appendLine("Session ${w.number}: ${w.name} (${w.focus}). Effort ${w.effort} out of 5.${if (w.comment.isNotBlank()) " Their note: ${w.comment}" else ""}")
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
        append(skill)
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
            appendLine("Openings they hid, so avoid similar ones:")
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

    fun chatContext(s: AppState, now: Long, skill: String): String = buildString {
        appendLine(skill)
        appendLine()
        appendLine("What is saved about them so far:")
        val p = s.profile
        fun line(name: String, value: String) = appendLine("- $name: ${value.trim().ifEmpty { "(not known yet)" }}")
        line("background", p.about)
        line("subjects they study", p.readingTopics.replace("\n", "; "))
        line("level", p.readingLevel)
        line("gym goal", p.gymGoal)
        line("gym equipment", p.gymEquipment)
        line("injuries and limits", p.gymNotes)
        line("job roles wanted", p.jobTitles)
        line("job locations", p.jobLocations)
        line("job requirements", p.jobNotes)
        appendLine()
        appendLine("Where things stand:")
        val set = s.reading.lastOrNull()
        if (set != null) {
            val status = if (set.finished) "finished" else "${set.unseen} of ${set.cards.size} cards unread"
            appendLine("Reading: set ${set.number}, \"${set.title}\" on ${set.topic}, $status.")
            if (!set.finished) set.cards.forEachIndexed { i, card -> appendLine("  Card ${i + 1}, ${card.title}: ${card.body}") }
        } else {
            appendLine("Reading: no set written yet.")
        }
        val workout = s.workouts.lastOrNull()
        if (workout != null) {
            appendLine("Gym: session ${workout.number}, ${workout.name}, ${if (workout.finished) "finished" else "not done yet"}.")
            workout.exercises.forEach { appendLine("  ${it.name}: ${it.target}") }
        } else {
            appendLine("Gym: no session planned yet.")
        }
        val new = s.jobs.count { it.status == JobStatus.NEW }
        val applied = s.jobs.count { it.status == JobStatus.APPLIED }
        appendLine("Jobs: $new new in the list, $applied applied.")
        s.jobs.filter { it.status != JobStatus.HIDDEN }.take(12).forEach {
            appendLine("  ${it.status.name.lowercase()}: ${it.title} at ${it.company}. ${it.fit}")
        }
        val lastDone = maxOf(
            s.reading.maxOfOrNull { it.finishedAt } ?: 0,
            s.workouts.maxOfOrNull { it.finishedAt } ?: 0,
        )
        if (lastDone > 0) appendLine("Days since they last finished anything: ${Planner.daysBetween(lastDone, now)}.")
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
        "cards" to list(obj("title" to str(), "body" to str(), "takeaway" to str())),
    )

    val workout = obj(
        "name" to str(),
        "focus" to str(),
        "note" to str(),
        "exercises" to list(obj("name" to str(), "target" to str(), "rest" to str(), "cue" to str())),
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
        "replace_unfinished" to mapOf("type" to "boolean", "description" to "True to discard the unfinished one and make a new one"),
    )

    val nothing = obj()
}
