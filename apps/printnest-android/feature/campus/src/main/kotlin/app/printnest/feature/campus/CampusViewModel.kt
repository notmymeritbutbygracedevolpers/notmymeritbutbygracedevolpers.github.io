package app.printnest.feature.campus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.SettingsRepository
import app.printnest.core.hub.CampusJob
import app.printnest.core.hub.CampusTrouble
import app.printnest.core.model.PrintException
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Turns
import app.printnest.core.ui.explained
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CampusState(
    /** Null until it is known. */
    val signedIn: Boolean? = null,
    val page: String = "", val watch: Boolean = false, val jobs: List<CampusJob> = emptyList(), val busy: Boolean = false, val error: String? = null,
    /** The files of an order are on their way. */
    val fetching: Boolean = false,
    /** Set once, when the files of an order are here and can be printed. */
    val ready: List<String>? = null,
)

@HiltViewModel
class CampusViewModel @Inject constructor(private val desk: CampusDesk, private val watch: CampusWatch, private val prefs: SettingsRepository) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(CampusState())
    val state: StateFlow<CampusState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val kept = prefs.campus.first()
            _state.update { it.copy(signedIn = desk.signedIn(), page = kept.page, watch = kept.watch) }
        }
    }

    /** The orders as the desk has told them last. */
    private var told: List<CampusJob> = emptyList()

    /** Changes that are still on their way to the desk. The page shows them already. */
    private val early = mutableListOf<Pair<String, (CampusJob) -> CampusJob>>()

    private fun paint() = _state.update { s -> s.copy(jobs = told.map { job -> early.filter { it.first == job.id }.fold(job) { seen, (_, change) -> change(seen) } }) }

    fun connect(page: String, pin: String) = work("connect") {
        desk.connect(page, pin)
        _state.update { it.copy(signedIn = true, page = prefs.campus.first().page) }
    }

    fun leave() = work("leave") {
        desk.leave()
        watch.wake()
        told = emptyList()
        _state.update { it.copy(signedIn = false, watch = false, jobs = emptyList()) }
    }

    /** What the last quiet look had to say. It goes away by itself, but the answer to something that the user has done stays. */
    private var hint: String? = null

    /** A [quiet] look says nothing when the internet is gone for a moment, because the next one comes soon. */
    fun refresh(quiet: Boolean) {
        if (!quiet) return work("refresh") { show() }
        viewModelScope.launch {
            val before = hint
            hint = try {
                show()
                null
            } catch (_: IOException) {
                if (_state.value.jobs.isEmpty()) NO_NET else before
            } catch (e: CampusTrouble) {
                e.message
            }
            _state.update { s -> if (hint != null || s.error == before) s.copy(error = hint) else s }
        }
    }

    private suspend fun show() {
        told = desk.jobs()
        paint()
        // What is on the screen does not have to be announced any more.
        told.filter { it.waiting }.maxOfOrNull { it.created }?.let { newest -> prefs.campus.first().let { if (newest > it.seen) prefs.setCampus(it.copy(seen = newest)) } }
    }

    fun print(job: CampusJob) = work("print") {
        _state.update { it.copy(fetching = true) }
        try {
            val documents = desk.fetch(job)
            // Whoever has left the page does not print this order now, so it goes on waiting.
            if (gone) return@work
            if (job.waiting) desk.mark(job, CampusStep.PRINTING.key)
            _state.update { it.copy(ready = documents) }
            show()
        } finally {
            _state.update { it.copy(fetching = false) }
        }
    }

    internal fun mark(job: CampusJob, step: CampusStep) = change(job, { it.copy(status = step.key) }) { desk.mark(job, step.key) }

    fun paid(job: CampusJob, method: String) = change(job, { it.copy(paid = true) }) { desk.paid(job, method) }

    /** The page shows a change at once, so that the next tap does not have to wait for the internet. If the desk does not take it, the page shows again how things are. */
    private fun change(job: CampusJob, now: (CampusJob) -> CampusJob, send: suspend () -> Unit) {
        val step = job.id to now
        early += step
        paint()
        work {
            try {
                send()
                show()
            } finally {
                early -= step
                paint()
            }
        }
    }

    fun setWatch(on: Boolean) = work {
        prefs.setCampus(prefs.campus.first().copy(watch = on))
        _state.update { it.copy(watch = on) }
        watch.wake()
    }

    fun opened() = _state.update { it.copy(ready = null) }

    /** A change reaches the desk although the page has been left. */
    private val turns = Turns(Mishaps.scope()) { busy -> _state.update { it.copy(busy = busy) } }
    private var gone = false

    override fun onCleared() {
        gone = true
    }

    /** One thing after the other, and what goes wrong is said on the page. */
    private fun work(name: String = "", block: suspend () -> Unit) {
        _state.update { it.copy(error = null) }
        turns.add(name) {
            val error = try {
                explained { block() }
                null
            } catch (e: PrintException) {
                // The desk explains its own refusals in plain words.
                (e.cause as? CampusTrouble)?.message ?: "${e.error.message} ${e.error.nextStep}"
            }
            if (error != null) _state.update { it.copy(error = error) }
        }
    }

    private companion object {
        const val NO_NET = "The print desk does not answer. Check the internet connection."
    }
}
