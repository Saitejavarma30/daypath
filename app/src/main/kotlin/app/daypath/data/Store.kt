package app.daypath.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import app.daypath.widget.TodayWidget
import java.io.File

/** The whole app state in one JSON file. Small enough that rewriting it on each change is fine. */
class Store private constructor(private val file: File, private val onSaved: () -> Unit) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val flow = MutableStateFlow(load())
    val state: StateFlow<AppState> get() = flow

    private fun load(): AppState =
        runCatching { json.decodeFromString<AppState>(file.readText()) }.getOrElse { AppState() }

    @Synchronized
    fun update(change: (AppState) -> AppState): AppState {
        val next = change(flow.value)
        if (next == flow.value) return next
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(AppState.serializer(), next))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
        flow.value = next
        onSaved()
        return next
    }

    fun exportJson(): String = json.encodeToString(AppState.serializer(), flow.value)

    companion object {
        @Volatile private var instance: Store? = null

        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                Store(File(appContext.filesDir, "state.json")) {
                    TodayWidget.refresh(appContext)
                }.also { instance = it }
            }
        }
    }
}
