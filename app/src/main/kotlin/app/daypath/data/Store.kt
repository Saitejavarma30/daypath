package app.daypath.data

import android.content.Context
import app.daypath.widget.TodayWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File

/** Holds the current state in memory and keeps the database in step with it. */
class Store(private val db: Db, private val onSaved: () -> Unit = {}) {
    private val _state: MutableStateFlow<AppState>
    val state: StateFlow<AppState> get() = _state

    /** Goes up by one whenever a chat message is added or removed. */
    private val _chatRevision = MutableStateFlow(0)
    val chatRevision: StateFlow<Int> get() = _chatRevision

    init {
        val fresh = db.isEmpty()
        _state = MutableStateFlow(db.load())
        if (fresh) db.save(null, _state.value)
    }

    @Synchronized
    fun update(change: (AppState) -> AppState) {
        val old = _state.value
        val new = change(old)
        if (new == old) return
        db.save(old, new)
        _state.value = new
        onSaved()
    }

    fun say(area: Area, fromUser: Boolean, text: String, link: Area? = null): Long =
        db.addMessage(area, fromUser, text, link).also { _chatRevision.value++ }

    fun unsay(id: Long) {
        db.removeMessage(id)
        _chatRevision.value++
    }

    fun clearChat(area: Area) {
        db.clearMessages(area)
        _chatRevision.value++
    }

    fun messages(area: Area, last: Int = 400): List<ChatMessage> = db.messages(area, last)

    fun lastMessage(area: Area): ChatMessage? = db.lastMessage(area)

    companion object {
        @Volatile private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: open(context.applicationContext).also { instance = it }
        }

        private fun open(appContext: Context): Store {
            val db = Db(appContext)
            val store = Store(db) { TodayWidget.refresh(appContext) }
            importOldFile(appContext, store)
            return store
        }

        /** Versions before the database kept everything in state.json. Its keys, spend and
         *  history are carried over once; the old profile is left behind because its fields
         *  were typed into a form the app no longer has. */
        private fun importOldFile(appContext: Context, store: Store) {
            val file = File(appContext.filesDir, "state.json")
            if (!file.exists()) return
            runCatching {
                val old = Json { ignoreUnknownKeys = true }.decodeFromString<AppState>(file.readText())
                store.update { now ->
                    if (now.keys.isNotEmpty()) now
                    else now.copy(
                        keys = old.keys, totalLimitUsd = old.totalLimitUsd, spendLog = old.spendLog,
                        reading = old.reading, workouts = old.workouts, jobs = old.jobs,
                        backgroundRefresh = old.backgroundRefresh,
                    )
                }
            }
            file.delete()
        }
    }
}
