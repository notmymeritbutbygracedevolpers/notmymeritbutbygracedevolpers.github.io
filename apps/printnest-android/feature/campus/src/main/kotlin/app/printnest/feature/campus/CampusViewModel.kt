package app.printnest.feature.campus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.SettingsRepository
import app.printnest.core.hub.CampusJob
import app.printnest.core.hub.CampusTrouble
import app.printnest.core.model.PrintException
import app.printnest.core.ui.Mishaps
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

    fun connect(page: String, pin: String) = work {
        desk.connect(page, pin)
        _state.update { it.copy(signedIn = true, page = prefs.campus.first().page) }
    }

    fun leave() = work {
        desk.leave()
        watch.wake()
        _state.update { it.copy(signedIn = false, watch = false, jobs = emptyList()) }
    }

    /** A [quiet] look says nothing when the internet is gone for a moment, because the next one comes soon. */
    fun refresh(quiet: Boolean) {
        if (!quiet) return work { show() }
        viewModelScope.launch {
            try {
                show()
                _state.update { it.copy(error = null) }
            } catch (_: IOException) {
                _state.update { s -> s.copy(error = if (s.jobs.isEmpty()) NO_NET else s.error) }
            } catch (e: CampusTrouble) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }

    private suspend fun show() {
        val jobs = desk.jobs()
        _state.update { it.copy(jobs = jobs) }
        // What is on the screen does not have to be announced any more.
        jobs.filter { it.waiting }.maxOfOrNull { it.created }?.let { newest -> prefs.campus.first().let { if (newest > it.seen) prefs.setCampus(it.copy(seen = newest)) } }
    }

    fun print(job: CampusJob) = work {
        val documents = desk.fetch(job)
        if (job.waiting) desk.mark(job, CampusStep.PRINTING.key)
        _state.update { it.copy(ready = documents) }
        show()
    }

    internal fun mark(job: CampusJob, step: CampusStep) = work {
        desk.mark(job, step.key)
        show()
    }

    fun paid(job: CampusJob, method: String) = work {
        desk.paid(job, method)
        show()
    }

    fun setWatch(on: Boolean) = work {
        prefs.setCampus(prefs.campus.first().copy(watch = on))
        _state.update { it.copy(watch = on) }
        watch.wake()
    }

    fun opened() = _state.update { it.copy(ready = null) }

    /** One thing at a time, and what goes wrong is said on the page. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val error = try {
                explained { block() }
                null
            } catch (e: PrintException) {
                // The desk explains its own refusals in plain words.
                (e.cause as? CampusTrouble)?.message ?: "${e.error.message} ${e.error.nextStep}"
            }
            _state.update { it.copy(busy = false, error = error) }
        }
    }

    private companion object {
        const val NO_NET = "The print desk does not answer. Check the internet connection."
    }
}
