package app.daypath.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** The app's one database file, daypath.db. Everything except the API key secrets is here. */
class Db(context: Context, name: String? = "daypath.db") : SQLiteOpenHelper(context, name, null, 5) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        listOf(
            "CREATE TABLE settings (name TEXT PRIMARY KEY, value TEXT NOT NULL)",
            """CREATE TABLE api_keys (id TEXT PRIMARY KEY, position INTEGER NOT NULL, label TEXT NOT NULL,
                limit_usd REAL NOT NULL, month TEXT NOT NULL, spent_usd REAL NOT NULL,
                blocked_until INTEGER NOT NULL, blocked_why TEXT NOT NULL,
                provider TEXT NOT NULL DEFAULT 'claude', models TEXT NOT NULL DEFAULT '')""",
            "CREATE TABLE spend (at INTEGER NOT NULL, task TEXT NOT NULL, key_label TEXT NOT NULL, model TEXT NOT NULL, usd REAL NOT NULL)",
            """CREATE TABLE reading_sets (id TEXT PRIMARY KEY, number INTEGER NOT NULL, topic TEXT NOT NULL,
                title TEXT NOT NULL, why TEXT NOT NULL, created_at INTEGER NOT NULL, finished_at INTEGER NOT NULL,
                saved INTEGER NOT NULL DEFAULT 0)""",
            """CREATE TABLE cards (id TEXT PRIMARY KEY, set_id TEXT NOT NULL REFERENCES reading_sets(id) ON DELETE CASCADE,
                position INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, takeaway TEXT NOT NULL,
                image TEXT NOT NULL, image_credit TEXT NOT NULL,
                seen INTEGER NOT NULL, kept INTEGER NOT NULL, unclear INTEGER NOT NULL)""",
            "CREATE INDEX cards_by_set ON cards (set_id, position)",
            """CREATE TABLE workouts (id TEXT PRIMARY KEY, number INTEGER NOT NULL, name TEXT NOT NULL, focus TEXT NOT NULL,
                note TEXT NOT NULL, minutes INTEGER NOT NULL, created_at INTEGER NOT NULL, finished_at INTEGER NOT NULL,
                effort INTEGER NOT NULL, comment TEXT NOT NULL)""",
            """CREATE TABLE exercises (workout_id TEXT NOT NULL REFERENCES workouts(id) ON DELETE CASCADE,
                position INTEGER NOT NULL, name TEXT NOT NULL, target TEXT NOT NULL, rest TEXT NOT NULL, cue TEXT NOT NULL,
                photo TEXT NOT NULL, done INTEGER NOT NULL, actual TEXT NOT NULL, PRIMARY KEY (workout_id, position))""",
            """CREATE TABLE jobs (id TEXT PRIMARY KEY, title TEXT NOT NULL, company TEXT NOT NULL, location TEXT NOT NULL,
                url TEXT NOT NULL, source TEXT NOT NULL, fit TEXT NOT NULL, posted TEXT NOT NULL,
                found_at INTEGER NOT NULL, status TEXT NOT NULL, interviewed INTEGER NOT NULL DEFAULT 0)""",
            """CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, area TEXT NOT NULL, from_user INTEGER NOT NULL,
                body TEXT NOT NULL, link TEXT NOT NULL, created_at INTEGER NOT NULL)""",
            "CREATE INDEX messages_by_area ON messages (area, id)",
        ).forEach(db::execSQL)
        createLists(db)
        createDailies(db)
    }

    /** The daily items of the Tracker page, added in version 5. */
    private fun createDailies(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE dailies (id TEXT PRIMARY KEY, position INTEGER NOT NULL, name TEXT NOT NULL, goal INTEGER NOT NULL, unit TEXT NOT NULL, auto TEXT NOT NULL, created_at INTEGER NOT NULL, marks TEXT NOT NULL)")
        Daily.starters().forEachIndexed { i, d -> insertDaily(db, i, d) }
    }

    private fun insertDaily(db: SQLiteDatabase, position: Int, d: Daily) {
        db.insert("dailies", null, values("id" to d.id, "position" to position, "name" to d.name, "goal" to d.goal, "unit" to d.unit, "auto" to d.auto, "created_at" to d.createdAt, "marks" to d.marks.entries.joinToString(",") { "${it.key}:${it.value}" }))
    }

    /** Tables for the to-do lists and the tracker, added in version 3. */
    private fun createLists(db: SQLiteDatabase) {
        listOf(
            "CREATE TABLE todos (id TEXT PRIMARY KEY, list TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL, done_at INTEGER NOT NULL)",
            "CREATE TABLE places (id TEXT PRIMARY KEY, item TEXT NOT NULL, place TEXT NOT NULL, updated_at INTEGER NOT NULL)",
            "CREATE TABLE tracker_logs (id TEXT PRIMARY KEY, tracker TEXT NOT NULL, value TEXT NOT NULL, note TEXT NOT NULL, at INTEGER NOT NULL)",
        ).forEach(db::execSQL)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reading_sets ADD COLUMN saved INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE jobs ADD COLUMN interviewed INTEGER NOT NULL DEFAULT 0")
            // The job search moved to US contract work. Rows still holding the first
            // defaults follow; anything the owner changed through chat is left alone.
            val d = Profile()
            listOf(
                Triple("job_locations", "India, or remote", d.jobLocations),
                Triple("job_notes", "", d.jobNotes),
                Triple("job_sites", "linkedin.com\nwellfound.com\nnaukri.com\nindeed.com", d.jobSites),
            ).forEach { (name, old, new) -> db.execSQL("UPDATE settings SET value = ? WHERE name = ? AND value = ?", arrayOf(new, name, old)) }
        }
        if (oldVersion < 3) createLists(db)
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE api_keys ADD COLUMN provider TEXT NOT NULL DEFAULT 'claude'")
            db.execSQL("ALTER TABLE api_keys ADD COLUMN models TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 5) createDailies(db)
    }

    // ---- state ----

    fun isEmpty(): Boolean = readableDatabase.rawQuery("SELECT COUNT(*) FROM settings", null).use { it.moveToFirst(); it.getInt(0) == 0 }

    fun load(): AppState {
        val db = readableDatabase
        val settings = db.rows("SELECT name, value FROM settings") { it.getString(0) to it.getString(1) }.toMap()
        val d = Profile()
        val cards = db.rows("SELECT set_id, id, title, body, takeaway, seen, kept, unclear, image, image_credit FROM cards ORDER BY set_id, position") {
            it.getString(0) to Card(it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.flag(5), it.flag(6), it.flag(7), it.getString(8), it.getString(9))
        }.groupBy({ it.first }, { it.second })
        val exercises = db.rows("SELECT workout_id, name, target, rest, cue, done, actual, photo FROM exercises ORDER BY workout_id, position") {
            it.getString(0) to Exercise(it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.flag(5), it.getString(6), it.getString(7))
        }.groupBy({ it.first }, { it.second })
        return AppState(
            profile = Profile(
                about = settings["about"] ?: d.about,
                readingTopics = settings["reading_topics"] ?: d.readingTopics,
                readingLevel = settings["reading_level"] ?: d.readingLevel,
                gymGoal = settings["gym_goal"] ?: d.gymGoal,
                gymEquipment = settings["gym_equipment"] ?: d.gymEquipment,
                gymNotes = settings["gym_notes"] ?: d.gymNotes,
                jobTitles = settings["job_titles"] ?: d.jobTitles,
                jobLocations = settings["job_locations"] ?: d.jobLocations,
                jobNotes = settings["job_notes"] ?: d.jobNotes,
                jobSites = settings["job_sites"] ?: d.jobSites,
                model = settings["model"] ?: d.model,
            ),
            reading = db.rows("SELECT id, number, topic, title, why, created_at, finished_at, saved FROM reading_sets ORDER BY number") {
                ReadingSet(it.getString(0), it.getInt(1), it.getString(2), it.getString(3), it.getString(4), cards[it.getString(0)].orEmpty(), it.getLong(5), it.getLong(6), it.flag(7))
            },
            workouts = db.rows("SELECT id, number, name, focus, note, created_at, finished_at, effort, comment, minutes FROM workouts ORDER BY number") {
                Workout(it.getString(0), it.getInt(1), it.getString(2), it.getString(3), it.getString(4), exercises[it.getString(0)].orEmpty(), it.getLong(5), it.getLong(6), it.getInt(7), it.getString(8), it.getInt(9))
            },
            jobs = db.rows("SELECT id, title, company, location, url, source, fit, posted, found_at, status, interviewed FROM jobs ORDER BY found_at DESC, rowid") {
                Job(it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getString(6), it.getString(7), it.getLong(8), runCatching { JobStatus.valueOf(it.getString(9)) }.getOrDefault(JobStatus.NEW), it.flag(10))
            },
            lastJobSearchAt = settings["last_job_search_at"]?.toLongOrNull() ?: 0,
            keys = db.rows("SELECT id, label, limit_usd, month, spent_usd, blocked_until, blocked_why, provider, models FROM api_keys ORDER BY position") {
                KeySlot(it.getString(0), it.getString(1), it.getDouble(2), it.getString(3), it.getDouble(4), it.getLong(5), it.getString(6), it.getString(7), it.getString(8).split('\n').filter(String::isNotBlank))
            },
            totalLimitUsd = settings["total_limit_usd"]?.toDoubleOrNull() ?: 600.0,
            spendLog = db.rows("SELECT at, task, key_label, model, usd FROM spend ORDER BY at") {
                Spend(it.getLong(0), it.getString(1), it.getString(2), it.getString(3), it.getDouble(4))
            },
            backgroundRefresh = settings["background_refresh"] != "0",
            theme = settings["theme"] ?: "system",
            todos = db.rows("SELECT id, list, body, created_at, done_at FROM todos ORDER BY created_at, rowid") { Todo(it.getString(0), it.getString(1), it.getString(2), it.getLong(3), it.getLong(4)) },
            places = db.rows("SELECT id, item, place, updated_at FROM places ORDER BY updated_at DESC, rowid") { Place(it.getString(0), it.getString(1), it.getString(2), it.getLong(3)) },
            logs = db.rows("SELECT id, tracker, value, note, at FROM tracker_logs ORDER BY at DESC, rowid") { LogEntry(it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4)) },
            dailies = db.rows("SELECT id, name, goal, unit, auto, created_at, marks FROM dailies ORDER BY position") {
                val marks = it.getString(6).split(',').mapNotNull { pair ->
                    val p = pair.split(':')
                    val day = p.getOrNull(0)?.toLongOrNull()
                    val count = p.getOrNull(1)?.toIntOrNull()
                    if (day == null || count == null) null else day to count
                }.toMap()
                Daily(it.getString(0), it.getString(1), it.getInt(2), it.getString(3), it.getString(4), it.getLong(5), marks)
            },
            jobsRemoved = settings["jobs_removed"]?.toIntOrNull() ?: 0,
        )
    }

    /** Writes only the parts that differ between [old] and [new], in one transaction. */
    fun save(old: AppState?, new: AppState) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (old == null || old.profile != new.profile || old.lastJobSearchAt != new.lastJobSearchAt ||
                old.totalLimitUsd != new.totalLimitUsd || old.jobsRemoved != new.jobsRemoved || old.backgroundRefresh != new.backgroundRefresh || old.theme != new.theme
            ) {
                val p = new.profile
                mapOf(
                    "about" to p.about, "reading_topics" to p.readingTopics, "reading_level" to p.readingLevel,
                    "gym_goal" to p.gymGoal, "gym_equipment" to p.gymEquipment, "gym_notes" to p.gymNotes,
                    "job_titles" to p.jobTitles, "job_locations" to p.jobLocations, "job_notes" to p.jobNotes,
                    "job_sites" to p.jobSites, "model" to p.model,
                    "last_job_search_at" to new.lastJobSearchAt.toString(),
                    "total_limit_usd" to new.totalLimitUsd.toString(),
                    "background_refresh" to if (new.backgroundRefresh) "1" else "0",
                    "theme" to new.theme,
                    "jobs_removed" to new.jobsRemoved.toString(),
                ).forEach { (name, value) ->
                    db.insertWithOnConflict("settings", null, values("name" to name, "value" to value), SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            if (old?.keys != new.keys) {
                db.delete("api_keys", null, null)
                new.keys.forEachIndexed { i, k ->
                    db.insert("api_keys", null, values("id" to k.id, "position" to i, "label" to k.label, "limit_usd" to k.limitUsd, "month" to k.month, "spent_usd" to k.spentUsd, "blocked_until" to k.blockedUntil, "blocked_why" to k.blockedWhy, "provider" to k.provider, "models" to k.models.joinToString("\n")))
                }
            }
            if (old?.spendLog != new.spendLog) {
                db.delete("spend", null, null)
                new.spendLog.forEach { s ->
                    db.insert("spend", null, values("at" to s.at, "task" to s.task, "key_label" to s.keyLabel, "model" to s.model, "usd" to s.usd))
                }
            }
            sync(db, "reading_sets", old?.reading.orEmpty(), new.reading, { it.id }) { set ->
                db.insert("reading_sets", null, values("id" to set.id, "number" to set.number, "topic" to set.topic, "title" to set.title, "why" to set.why, "created_at" to set.createdAt, "finished_at" to set.finishedAt, "saved" to set.saved))
                set.cards.forEachIndexed { i, c ->
                    db.insert("cards", null, values("id" to c.id, "set_id" to set.id, "position" to i, "title" to c.title, "body" to c.body, "takeaway" to c.takeaway, "image" to c.image, "image_credit" to c.imageCredit, "seen" to c.seen, "kept" to c.kept, "unclear" to c.unclear))
                }
            }
            sync(db, "workouts", old?.workouts.orEmpty(), new.workouts, { it.id }) { w ->
                db.insert("workouts", null, values("id" to w.id, "number" to w.number, "name" to w.name, "focus" to w.focus, "note" to w.note, "minutes" to w.minutes, "created_at" to w.createdAt, "finished_at" to w.finishedAt, "effort" to w.effort, "comment" to w.comment))
                w.exercises.forEachIndexed { i, e ->
                    db.insert("exercises", null, values("workout_id" to w.id, "position" to i, "name" to e.name, "target" to e.target, "rest" to e.rest, "cue" to e.cue, "photo" to e.photo, "done" to e.done, "actual" to e.actual))
                }
            }
            sync(db, "jobs", old?.jobs.orEmpty(), new.jobs, { it.id }) { j ->
                db.insert("jobs", null, values("id" to j.id, "title" to j.title, "company" to j.company, "location" to j.location, "url" to j.url, "source" to j.source, "fit" to j.fit, "posted" to j.posted, "found_at" to j.foundAt, "status" to j.status.name, "interviewed" to j.interviewed))
            }
            sync(db, "todos", old?.todos.orEmpty(), new.todos, { it.id }) { x ->
                db.insert("todos", null, values("id" to x.id, "list" to x.list, "body" to x.text, "created_at" to x.createdAt, "done_at" to x.doneAt))
            }
            sync(db, "places", old?.places.orEmpty(), new.places, { it.id }) { x ->
                db.insert("places", null, values("id" to x.id, "item" to x.item, "place" to x.place, "updated_at" to x.at))
            }
            sync(db, "tracker_logs", old?.logs.orEmpty(), new.logs, { it.id }) { x ->
                db.insert("tracker_logs", null, values("id" to x.id, "tracker" to x.tracker, "value" to x.value, "note" to x.note, "at" to x.at))
            }
            if (old?.dailies != new.dailies) {
                db.delete("dailies", null, null)
                new.dailies.forEachIndexed { i, d -> insertDaily(db, i, d) }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Deletes rows that went away or changed, then inserts the changed and new ones.
     *  Child rows follow their parent through ON DELETE CASCADE. */
    private fun <T> sync(db: SQLiteDatabase, table: String, old: List<T>, new: List<T>, id: (T) -> String, insert: (T) -> Unit) {
        if (old == new) return
        val before = old.associateBy(id)
        val after = new.associateBy(id)
        before.forEach { (key, row) -> if (after[key] != row) db.delete(table, "id = ?", arrayOf(key)) }
        after.forEach { (key, row) -> if (before[key] != row) insert(row) }
    }

    // ---- chat ----

    fun addMessage(area: Area, fromUser: Boolean, text: String, link: Area? = null, at: Long = System.currentTimeMillis()): Long =
        writableDatabase.insert("messages", null, values("area" to area.id, "from_user" to fromUser, "body" to text, "link" to (link?.id ?: ""), "created_at" to at))

    fun removeMessage(id: Long) {
        writableDatabase.delete("messages", "id = ?", arrayOf(id.toString()))
    }

    fun clearMessages(area: Area) {
        writableDatabase.delete("messages", "area = ?", arrayOf(area.id))
    }

    fun messages(area: Area, last: Int = 400): List<ChatMessage> =
        readableDatabase.rows(
            "SELECT id, area, from_user, body, link, created_at FROM (SELECT * FROM messages WHERE area = ? ORDER BY id DESC LIMIT $last) ORDER BY id",
            area.id,
        ) { message(it) }

    fun lastMessage(area: Area): ChatMessage? =
        readableDatabase.rows("SELECT id, area, from_user, body, link, created_at FROM messages WHERE area = ? ORDER BY id DESC LIMIT 1", area.id) { message(it) }.firstOrNull()

    private fun message(c: Cursor) = ChatMessage(
        c.getLong(0), Area.of(c.getString(1)), c.flag(2), c.getString(3),
        c.getString(4).takeIf { it.isNotEmpty() }?.let(Area::of), c.getLong(5),
    )

    // ---- helpers ----

    private fun Cursor.flag(column: Int): Boolean = getInt(column) != 0

    private fun <T> SQLiteDatabase.rows(sql: String, vararg args: String, read: (Cursor) -> T): List<T> =
        rawQuery(sql, args).use { c ->
            val out = ArrayList<T>(c.count)
            while (c.moveToNext()) out += read(c)
            out
        }

    private fun values(vararg pairs: Pair<String, Any>): ContentValues = ContentValues().apply {
        pairs.forEach { (name, value) ->
            when (value) {
                is String -> put(name, value)
                is Int -> put(name, value)
                is Long -> put(name, value)
                is Double -> put(name, value)
                is Boolean -> put(name, if (value) 1 else 0)
                else -> error("unsupported column type for $name")
            }
        }
    }
}
