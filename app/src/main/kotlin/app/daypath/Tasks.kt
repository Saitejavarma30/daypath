package app.daypath

import app.daypath.ai.AssistantError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Long requests run here, not in a screen's scope, so leaving the app does not cancel them. */
object Tasks {
    const val READING = "reading"
    const val WORKOUT = "workout"
    const val JOBS = "jobs"
    const val ASK = "ask"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val busy = MutableStateFlow<Set<String>>(emptySet())
    val errors = MutableStateFlow<Map<String, String>>(emptyMap())

    fun run(name: String, block: suspend () -> Unit) {
        if (name in busy.value) return
        busy.update { it + name }
        errors.update { it - name }
        scope.launch {
            try {
                block()
            } catch (e: AssistantError) {
                errors.update { it + (name to (e.message ?: "Something went wrong.")) }
            } catch (e: Exception) {
                errors.update { it + (name to "Something went wrong: ${e.javaClass.simpleName}. ${e.message ?: ""}".trim()) }
            } finally {
                busy.update { it - name }
            }
        }
    }
}
