package app.daypath

import app.daypath.ai.KeyPool
import app.daypath.data.AppState
import app.daypath.data.Card
import app.daypath.data.Exercise
import app.daypath.data.JobStatus
import app.daypath.data.KeySlot
import app.daypath.data.Profile
import java.util.UUID

/** Everything the screens can do. State changes go through the store; requests to Claude
 *  go through [Tasks] so they outlive the screen. */
class Actions(private val app: App) {
    private val store get() = app.store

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

    fun writeNextSet(request: String = "") = Tasks.run(Tasks.READING) { app.planner.writeNextReadingSet(request) }

    /** Finishing a set is what moves the sequence on; the next one is written straight away. */
    fun finishSet(setId: String) {
        val now = System.currentTimeMillis()
        store.update { s ->
            s.copy(reading = s.reading.map { set ->
                if (set.id != setId) set else set.copy(finishedAt = now, cards = set.cards.map { it.copy(seen = true) })
            })
        }
        writeNextSet()
    }

    // Gym

    private fun editExercise(workoutId: String, index: Int, change: (Exercise) -> Exercise) {
        store.update { s ->
            s.copy(workouts = s.workouts.map { w ->
                if (w.id != workoutId) w else w.copy(exercises = w.exercises.mapIndexed { i, e -> if (i == index) change(e) else e })
            })
        }
    }

    fun toggleExercise(workoutId: String, index: Int) = editExercise(workoutId, index) { it.copy(done = !it.done) }
    fun setActual(workoutId: String, index: Int, text: String) = editExercise(workoutId, index) { it.copy(actual = text) }

    fun planNextWorkout(request: String = "") = Tasks.run(Tasks.WORKOUT) { app.planner.planNextWorkout(request) }

    fun finishWorkout(workoutId: String, effort: Int, comment: String) {
        val now = System.currentTimeMillis()
        store.update { s ->
            s.copy(workouts = s.workouts.map { w ->
                if (w.id != workoutId) w else w.copy(finishedAt = now, effort = effort, comment = comment.trim())
            })
        }
        planNextWorkout()
    }

    /** Drops an unfinished session so a different one can be planned. */
    fun discardWorkout(workoutId: String) {
        store.update { s -> s.copy(workouts = s.workouts.filterNot { it.id == workoutId && !it.finished }) }
    }

    // Jobs

    fun searchJobs() = Tasks.run(Tasks.JOBS) { app.planner.searchJobs() }

    fun setJobStatus(id: String, status: JobStatus) {
        store.update { s -> s.copy(jobs = s.jobs.map { if (it.id == id) it.copy(status = status) else it }) }
    }

    // Ask

    fun ask(question: String) = Tasks.run(Tasks.ASK) { app.planner.ask(question.trim()) }
    fun clearChat() {
        store.update { it.copy(chat = emptyList()) }
    }

    // Settings

    fun saveProfile(profile: Profile) {
        store.update { it.copy(profile = profile) }
    }

    fun addKey(label: String, secret: String, limitUsd: Double) {
        val id = UUID.randomUUID().toString()
        app.secrets.put(id, secret)
        store.update { s ->
            val name = label.trim().ifEmpty { "Key ${s.keys.size + 1}" }
            s.copy(keys = s.keys + KeySlot(id, name, limitUsd))
        }
    }

    /** The stored key in full. Shown in Settings because this phone has one user. */
    fun keyText(id: String): String = app.secrets.get(id) ?: ""

    fun replaceKey(id: String, secret: String) {
        app.secrets.put(id, secret)
        unblockKey(id)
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

    fun setBackgroundRefresh(on: Boolean) {
        store.update { it.copy(backgroundRefresh = on) }
    }

    companion object {
        fun spentThisMonth(state: AppState): Double {
            val month = KeyPool.monthOf(System.currentTimeMillis())
            return KeyPool.totalSpent(state.keys, month)
        }
    }
}
