package app.daypath

import app.daypath.ai.AssistantError
import app.daypath.ai.NeedsOtherCompany
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A piece of work in progress: the steps finished so far, then the one under way. */
data class Run(val steps: List<String>, val startedAt: Long) {
    val current: String get() = steps.lastOrNull().orEmpty()
}

/** Runs requests to the models outside any screen, so leaving a screen does not cancel them,
 *  and tells the screens what is running, at which step, and what failed. */
object Tasks {
    const val READING = "reading"
    const val WORKOUT = "workout"
    const val JOBS = "jobs"

    /** Chat runs are named after their thread. */
    fun chat(areaId: String) = "chat:$areaId"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = HashMap<String, Job>()

    private val _running = MutableStateFlow<Map<String, Run>>(emptyMap())
    val running: StateFlow<Map<String, Run>> get() = _running

    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> get() = _errors

    /** For a failed piece of work, the other company's key that could finish it: id and label. */
    private val _backups = MutableStateFlow<Map<String, Pair<String, String>>>(emptyMap())
    val backups: StateFlow<Map<String, Pair<String, String>>> get() = _backups

    fun step(name: String, text: String) {
        _running.update { all ->
            val run = all[name] ?: return@update all
            if (run.current == text) all else all + (name to run.copy(steps = run.steps + text))
        }
    }

    @Synchronized
    fun run(name: String, firstStep: String, work: suspend () -> Unit) {
        if (_running.value.containsKey(name)) return
        _running.update { it + (name to Run(listOf(firstStep), System.currentTimeMillis())) }
        _errors.update { it - name }
        _backups.update { it - name }
        jobs[name] = scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: NeedsOtherCompany) {
                _backups.update { it + (name to (e.keyId to e.keyLabel)) }
                _errors.update { it + (name to (e.message ?: "Something went wrong.")) }
            } catch (e: AssistantError) {
                _errors.update { it + (name to (e.message ?: "Something went wrong.")) }
            } catch (e: Exception) {
                _errors.update { it + (name to "Something went wrong: ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                _running.update { it - name }
            }
        }
    }

    @Synchronized
    fun stop(name: String) {
        jobs.remove(name)?.cancel()
    }

    fun clearError(name: String) {
        _errors.update { it - name }
        _backups.update { it - name }
    }
}
