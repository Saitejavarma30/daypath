package app.daypath

import app.daypath.ai.KeyPool
import app.daypath.ai.Prompts
import app.daypath.ai.Provider
import app.daypath.data.Card
import app.daypath.data.ReadingSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import app.daypath.ai.Planner
import app.daypath.data.AppState
import app.daypath.data.Area
import app.daypath.data.Daily
import app.daypath.data.Exercise
import app.daypath.data.JobStatus
import app.daypath.data.KeySlot
import app.daypath.data.LogEntry
import app.daypath.data.Place
import app.daypath.data.Todo
import app.daypath.data.Pictures
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.util.UUID

/** Everything the screens can do. State changes go through the store; requests to the models
 *  go through [Tasks] so they outlive the screen. */
class Actions(private val app: App) {
    private val store get() = app.store

    /** Makes sure something is waiting in each area. Called when the app opens and when a
     *  key is added, so nothing has to be set up or asked for by hand. */
    fun prepare() {
        val s = store.state.value
        store.update {
            val kept = Planner.dropOldJobs(it.jobs, System.currentTimeMillis())
            if (kept.size == it.jobs.size) it else it.copy(jobs = kept, jobsRemoved = it.jobs.size - kept.size)
        }
        if (s.keys.isEmpty()) return
        if (s.shelfNeedsRefill && Tasks.READING !in Tasks.errors.value) fillShelf()
        if (s.workouts.none { !it.finished } && Tasks.WORKOUT !in Tasks.errors.value) planNextWorkout()
        if (s.lastJobSearchAt == 0L && Tasks.JOBS !in Tasks.errors.value) searchJobs()
    }

    // Reading

    private fun editCard(setId: String, cardId: String, change: (Card) -> Card) {
        store.update { s ->
            s.copy(reading = s.reading.map { set ->
                if (set.id != setId) set else set.copy(cards = set.cards.map { if (it.id == cardId) change(it) else it })
            })
        }
    }

    fun markSeen(setId: String, cardId: String) = editCard(setId, cardId) { if (it.seen) it else it.copy(seen = true) }
    fun toggleKept(setId: String, cardId: String) = editCard(setId, cardId) { it.copy(kept = !it.kept) }
    fun toggleUnclear(setId: String, cardId: String) = editCard(setId, cardId) { it.copy(unclear = !it.unclear) }

    fun toggleSaved(setId: String) {
        store.update { s -> s.copy(reading = s.reading.map { if (it.id == setId) it.copy(saved = !it.saved) else it }) }
    }

    /** Writes sets until the shelf is full again. */
    fun fillShelf() = Tasks.run(Tasks.READING, "Looking at what you have read") {
        app.planner.fillShelf { Tasks.step(Tasks.READING, it) }
    }

    /** A finished set moves to Finished. New sets are written only once enough of the shelf is read. */
    fun finishSet(setId: String) {
        val now = System.currentTimeMillis()
        store.update { s ->
            s.copy(reading = s.reading.map { set ->
                if (set.id != setId || set.finished) set else set.copy(finishedAt = now, cards = set.cards.map { it.copy(seen = true) })
            })
        }
        tickAuto(Daily.READ)
        if (store.state.value.shelfNeedsRefill) fillShelf()
    }

    // Training

    private fun editExercise(workoutId: String, index: Int, change: (Exercise) -> Exercise) {
        store.update { s ->
            s.copy(workouts = s.workouts.map { w ->
                if (w.id != workoutId) w else w.copy(exercises = w.exercises.mapIndexed { i, e -> if (i == index) change(e) else e })
            })
        }
    }

    fun setDone(workoutId: String, index: Int, done: Boolean) = editExercise(workoutId, index) { it.copy(done = done) }
    fun setActual(workoutId: String, index: Int, text: String) = editExercise(workoutId, index) { it.copy(actual = text) }

    fun planNextWorkout(request: String = "") = Tasks.run(Tasks.WORKOUT, "Reading your training log") {
        val workout = app.planner.planNextWorkout(request) { Tasks.step(Tasks.WORKOUT, it) }
        // Fetch the photos now so they are on the phone before the gym.
        val loader = SingletonImageLoader.get(app)
        workout.exercises.filter { it.photo.isNotEmpty() }.forEach { e ->
            repeat(2) { frame -> loader.enqueue(ImageRequest.Builder(app).data(Pictures.exercise(e.photo, frame)).build()) }
        }
    }

    fun finishWorkout(workoutId: String, effort: Int, comment: String) {
        val now = System.currentTimeMillis()
        store.update { s ->
            s.copy(workouts = s.workouts.map { w ->
                if (w.id != workoutId) w else w.copy(finishedAt = now, effort = effort, comment = comment.trim())
            })
        }
        tickAuto(Daily.TRAIN)
        planNextWorkout()
    }

    // Jobs

    fun searchJobs() = Tasks.run(Tasks.JOBS, "Reading what you are looking for") {
        app.planner.searchJobs { Tasks.step(Tasks.JOBS, it) }
    }

    fun setJobStatus(id: String, status: JobStatus) {
        store.update { s -> s.copy(jobs = s.jobs.map { if (it.id == id) it.copy(status = status) else it }) }
    }

    fun setInterviewed(id: String, given: Boolean) {
        store.update { s -> s.copy(jobs = s.jobs.map { if (it.id == id) it.copy(interviewed = given) else it }) }
    }

    // To-do lists and tracker. The chat uses these too, so typing, tapping and speaking
    // all end up in the same place.

    fun addTodo(list: String, text: String) {
        val item = text.trim()
        if (item.isEmpty()) return
        val now = System.currentTimeMillis()
        store.update { it.copy(todos = it.todos + Todo(UUID.randomUUID().toString(), list.trim().ifEmpty { DEFAULT_LIST }, item, now)) }
    }

    fun toggleTodo(id: String) {
        val now = System.currentTimeMillis()
        store.update { s -> s.copy(todos = s.todos.map { if (it.id == id) it.copy(doneAt = if (it.done) 0 else now) else it }) }
    }

    /** Ticks off the open item that best matches [text]. Returns it, or null when nothing matches. */
    fun completeTodo(text: String): Todo? {
        val wanted = text.trim().lowercase()
        val open = store.state.value.todos.filter { !it.done }
        val match = open.firstOrNull { it.text.lowercase() == wanted }
            ?: open.firstOrNull { it.text.lowercase().contains(wanted) || wanted.contains(it.text.lowercase()) }
            ?: return null
        toggleTodo(match.id)
        return match
    }

    fun deleteTodo(id: String) = store.update { s -> s.copy(todos = s.todos.filterNot { it.id == id }) }

    fun clearDoneTodos() = store.update { s -> s.copy(todos = s.todos.filterNot { it.done }) }

    fun setPlace(item: String, place: String) {
        val name = item.trim()
        if (name.isEmpty() || place.isBlank()) return
        val id = name.lowercase()
        val now = System.currentTimeMillis()
        store.update { s -> s.copy(places = listOf(Place(id, name, place.trim(), now)) + s.places.filterNot { it.id == id }) }
    }

    fun deletePlace(id: String) = store.update { s -> s.copy(places = s.places.filterNot { it.id == id }) }

    fun addLog(tracker: String, value: String, note: String) {
        if (tracker.isBlank() || value.isBlank()) return
        val entry = LogEntry(UUID.randomUUID().toString(), tracker.trim(), value.trim(), note.trim(), System.currentTimeMillis())
        store.update { s -> s.copy(logs = listOf(entry) + s.logs) }
    }

    fun deleteLog(id: String) = store.update { s -> s.copy(logs = s.logs.filterNot { it.id == id }) }

    // Daily items

    /** The daily items the app ticks by itself: reading a set, finishing a session. */
    private fun tickAuto(kind: String) {
        val day = Daily.today()
        store.update { s -> s.copy(dailies = s.dailies.map { if (it.auto == kind && !it.met(day)) it.marked(day) else it }) }
    }

    fun markDaily(id: String, by: Int = 1) {
        val day = Daily.today()
        store.update { s -> s.copy(dailies = s.dailies.map { if (it.id == id) it.marked(day, by) else it }) }
    }

    fun addDaily(name: String, goal: Int = 1, unit: String = ""): Daily? {
        val title = name.trim()
        if (title.isEmpty()) return null
        store.state.value.dailies.firstOrNull { it.name.equals(title, ignoreCase = true) }?.let { return it }
        val daily = Daily(UUID.randomUUID().toString(), title, goal.coerceIn(1, 999), unit.trim(), createdAt = System.currentTimeMillis())
        store.update { it.copy(dailies = it.dailies + daily) }
        return daily
    }

    /** Counts [by] on the daily item that best matches [name]. Null when nothing matches. */
    fun logDaily(name: String, by: Int): Daily? {
        val wanted = name.trim().lowercase()
        val all = store.state.value.dailies
        val match = all.firstOrNull { it.name.lowercase() == wanted }
            ?: all.firstOrNull { it.name.lowercase().contains(wanted) || wanted.contains(it.name.lowercase()) } ?: return null
        val day = Daily.today()
        // Said in chat, "done" never unticks a box that is already ticked.
        if (!(match.goal <= 1 && match.met(day))) markDaily(match.id, by.coerceAtLeast(1))
        return store.state.value.dailies.first { it.id == match.id }
    }

    fun deleteDaily(id: String) = store.update { s -> s.copy(dailies = s.dailies.filterNot { it.id == id }) }

    // Chat

    private val _moves = MutableSharedFlow<Area>(extraBufferCapacity = 4)

    /** Emits the thread a question was handed to, so the screen can follow it there. */
    val moves: SharedFlow<Area> get() = _moves

    fun ask(area: Area, text: String) {
        val message = text.trim()
        if (message.isEmpty()) return
        focus = ""
        store.say(area, fromUser = true, text = message)
        answer(area)
    }

    /** What the reading thread is told about the card a question came from. It lasts
     *  until the next question that is typed in a thread. */
    private var focus = ""

    /** A question asked from an open card. It goes to the reading thread, which is told
     *  which card it is about. */
    fun askAboutCard(set: ReadingSet, card: Card, text: String, quote: String = "") {
        val message = quoted(quote, text)
        if (message.isEmpty()) return
        focus = Prompts.cardFocus(set.title, set.cards.indexOf(card) + 1, card.title, card.body, card.takeaway)
        store.say(Area.READ, fromUser = true, text = "On \"${card.title}\": $message")
        answer(Area.READ)
    }

    /** A question about words picked out of a reply in a thread. The quote can go alone. */
    fun askAboutQuote(area: Area, quote: String, text: String) {
        val message = quoted(quote, text)
        if (message.isEmpty()) return
        focus = ""
        store.say(area, fromUser = true, text = message)
        answer(area)
    }

    /** Does a failed piece of work again with a key from another company, which the owner
     *  has just agreed to. The model moves to that company, so later requests follow. */
    fun retryWith(task: String, keyId: String) {
        val slot = store.state.value.keys.firstOrNull { it.id == keyId } ?: return
        setModel(KeyPool.modelsOf(slot).firstOrNull() ?: slot.provider)
        retry(task)
    }

    fun retry(task: String) {
        when (task) {
            Tasks.READING -> fillShelf()
            Tasks.WORKOUT -> planNextWorkout()
            Tasks.JOBS -> searchJobs()
            else -> Area.entries.firstOrNull { Tasks.chat(it.id) == task }?.let(::answer)
        }
    }

    /** The model used for everything from now on. */
    fun setModel(model: String) = store.update { it.copy(profile = it.profile.copy(model = model)) }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Loads the model lists of keys that do not have one yet. */
    fun loadModelLists() {
        store.state.value.keys.filter { it.provider != Provider.CLAUDE.id && it.models.isEmpty() }.forEach { key ->
            background.launch { app.ai.refreshModels(key.id) }
        }
    }

    /** Answers the newest message of a thread. Also used to retry after a failure. */
    fun answer(area: Area) {
        val name = Tasks.chat(area.id)
        Tasks.run(name, "Reading your message") {
            val moved = app.assistant.answer(area, if (area == Area.READ) focus else "") { Tasks.step(name, it) } ?: return@run
            val question = store.messages(area).lastOrNull { it.fromUser }?.text ?: return@run
            store.say(moved, fromUser = true, text = question)
            _moves.tryEmit(moved)
            answer(moved)
        }
    }

    fun clearChat(area: Area) = store.clearChat(area)

    // Keys and limits

    fun addKey(label: String, secret: String, limitUsd: Double, provider: Provider = Provider.ofKey(secret) ?: Provider.CLAUDE) {
        val id = UUID.randomUUID().toString()
        app.secrets.put(id, secret.trim())
        store.update { s ->
            val name = label.trim().ifEmpty { "${provider.title} ${s.keys.count { it.provider == provider.id } + 1}" }
            // The first key decides the model; after that the choice is the owner's.
            val profile = if (s.keys.isEmpty() && provider != Provider.CLAUDE) s.profile.copy(model = provider.id) else s.profile
            s.copy(keys = s.keys + KeySlot(id, name, limitUsd, provider = provider.id), profile = profile)
        }
        if (provider != Provider.CLAUDE) background.launch {
            val models = app.ai.refreshModels(id)
            // A first key from another company starts with that company's best model.
            store.update { s -> if (s.profile.model == provider.id && models.isNotEmpty()) s.copy(profile = s.profile.copy(model = models.first())) else s }
        }
        Tasks.clearError(Tasks.READING)
        Tasks.clearError(Tasks.WORKOUT)
        Tasks.clearError(Tasks.JOBS)
        prepare()
    }

    /** The stored key in full. Shown in Settings because this phone has one user. */
    fun keyText(id: String): String = app.secrets.get(id) ?: ""

    fun replaceKey(id: String, secret: String) {
        app.secrets.put(id, secret.trim())
        unblockKey(id)
        background.launch { app.ai.refreshModels(id) }
    }

    fun removeKey(id: String) {
        app.secrets.remove(id)
        store.update { s -> s.copy(keys = s.keys.filterNot { it.id == id }) }
    }

    fun moveKeyUp(id: String) {
        store.update { s ->
            val i = s.keys.indexOfFirst { it.id == id }
            if (i <= 0) s else s.copy(keys = s.keys.toMutableList().apply { add(i - 1, removeAt(i)) })
        }
    }

    fun unblockKey(id: String) {
        store.update { it.copy(keys = KeyPool.unblock(it.keys, id)) }
    }

    fun setKeyLimit(id: String, limitUsd: Double) {
        store.update { s -> s.copy(keys = s.keys.map { if (it.id == id) it.copy(limitUsd = limitUsd) else it }) }
    }

    fun setTotalLimit(usd: Double) {
        store.update { it.copy(totalLimitUsd = usd) }
    }

    fun setTheme(theme: String) {
        store.update { it.copy(theme = theme) }
    }

    fun setBackgroundRefresh(on: Boolean) {
        store.update { it.copy(backgroundRefresh = on) }
    }

    companion object {
        const val DEFAULT_LIST = "To do"

        /** The message for a question about picked-out words: the words in quotes, then the question. */
        fun quoted(quote: String, text: String): String {
            val q = quote.trim().replace(Regex("\\s+"), " ")
            val message = text.trim()
            return when {
                q.isEmpty() -> message
                message.isEmpty() -> "Explain this part: \u201c$q\u201d"
                else -> "\u201c$q\u201d\n$message"
            }
        }

        fun spentThisMonth(state: AppState): Double =
            KeyPool.totalSpent(KeyPool.rollMonth(state.keys, KeyPool.monthOf(System.currentTimeMillis())), KeyPool.monthOf(System.currentTimeMillis()))
    }
}
