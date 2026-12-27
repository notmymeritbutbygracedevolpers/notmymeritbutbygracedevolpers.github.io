package app.printnest.feature.home

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.CrashNote
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.SettingsRepository
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.PrintJob
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterStatus
import app.printnest.core.ui.Mishaps
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.CableState
import app.printnest.print.service.PrintRuns
import app.printnest.print.service.PrinterGateway
import app.printnest.print.service.RunState
import app.printnest.print.service.UsbCable
import app.printnest.render.DocumentStore
import app.printnest.render.FoundFile
import app.printnest.render.PhoneFiles
import app.printnest.render.WatchedFolder
import app.printnest.render.WatchedFolders
import app.printnest.render.share.Outbox
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files that are one tap away: the newest ones of the connected folders, and everything that was opened before. */
data class NearFiles(val folders: List<WatchedFolder> = emptyList(), val found: List<FoundFile> = emptyList(), val searching: Boolean = false, val all: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    printers: PrinterRepository,
    jobs: JobRepository,
    active: ActivePrinter,
    private val cable: UsbCable,
    private val recents: RecentDao,
    private val documents: DocumentStore,
    private val gateway: PrinterGateway,
    private val watched: WatchedFolders,
    private val phone: PhoneFiles,
    private val prefs: SettingsRepository,
    private val runs: PrintRuns,
    private val outbox: Outbox,
    @ApplicationContext private val context: Context,
    val opener: FileOpener,
) : ViewModel(Mishaps.scope()) {
    /** Null while the database is still being read, and when there is no printer. */
    val printer: StateFlow<Printer?> = active.printer.stateIn(viewModelScope, WHILE_SHOWN, null)
    val loaded: StateFlow<Boolean> = printers.printers.map { true }.stateIn(viewModelScope, WHILE_SHOWN, false)
    val cableState: StateFlow<CableState> = cable.state
    val status: StateFlow<PrinterStatus?> = combine(active.printer.map { it?.id }.distinctUntilChanged(), cable.state) { id, _ -> id }.flatMapLatest { id ->
        flow {
            emit(null)
            while (true) {
                val p = printers.list().firstOrNull { it.id == id } ?: break
                val now = gateway.status(p)
                emit(now)
                // The cable tells by itself when something changes. Only for paper and covers it has to be asked again.
                if (now.alerts.isEmpty() && (p.endpoint.type == ConnectionType.USB || p.endpoint.type == ConnectionType.USB_IPP)) break
                // A running job has the printer for itself.
                do delay(LOOK_AGAIN_MS) while (jobs.unfinished().isNotEmpty())
            }
        }
    }.stateIn(viewModelScope, WHILE_SHOWN, null)
    val active: StateFlow<List<PrintJob>> = jobs.jobs.map { list -> list.filter { !it.state.finished } }.stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val recent: StateFlow<List<RecentEntity>> = recents.latest().map { list -> withContext(Dispatchers.IO) { list.filter { documents.pdf(it.documentId).exists() } } }.stateIn(viewModelScope, WHILE_SHOWN, emptyList())

    private val _near = MutableStateFlow(NearFiles())
    val near: StateFlow<NearFiles> = _near.asStateFlow()
    private var searching: Job? = null

    /** Looks at the cable and the folders again. Called each time the screen is shown. */
    fun refresh() {
        cable.refresh()
        searching?.cancel()
        searching = viewModelScope.launch {
            val all = phone.allowed
            val folders = withContext(Dispatchers.IO) { watched.list() }
            _near.value = _near.value.copy(folders = folders, searching = all || folders.isNotEmpty(), all = all)
            val found = (if (all) phone.newest() else emptyList()) + watched.newest()
            // A connected folder shows the same file once more, only with another address.
            _near.value = NearFiles(folders, found.distinctBy { "${it.name}|${it.size}" }.sortedByDescending { it.modified }, all = all)
        }
        _problem.value = CrashNote.read(context)
    }

    /** Whether the question about all files is still open. */
    val askForFiles: StateFlow<Boolean> = combine(prefs.settings, _near) { s, n -> !s.filesAsked && !n.all }.stateIn(viewModelScope, WHILE_SHOWN, false)

    /** The page of the settings for all files, or null when Android asks with a normal question. */
    fun fileSettings(): Intent? = phone.settings()

    fun answeredFiles() {
        viewModelScope.launch { prefs.setFilesAsked() }
        refresh()
    }

    /** What went wrong when the app ended by itself the last time. */
    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    fun forgetProblem() {
        CrashNote.clear(context)
        _problem.value = null
    }

    /** Hands the note on to an app that the user picks. */
    fun shareProblem(): Intent? {
        val text = _problem.value ?: return null
        return try {
            outbox.share(listOf(outbox.target("PrintNest problem.txt").apply { writeText(text) }), "text/plain", "PrintNest")
        } catch (e: IOException) {
            Mishaps.report(e)
            null
        }
    }

    /** Papers that are being printed, or a cover that still waits for its turn. */
    val run: StateFlow<RunState?> = runs.state.stateIn(viewModelScope, WHILE_SHOWN, null)

    fun switchCable(on: Boolean) {
        cable.switch(on)
    }

    init {
        // New files show up while the list is on the screen.
        viewModelScope.launch { phone.changes().debounce(SETTLE_MS).collect { if (phone.allowed && _near.subscriptionCount.value > 0) refresh() } }
    }

    fun connect(uri: android.net.Uri) {
        watched.add(uri)
        refresh()
    }

    fun disconnect(folder: WatchedFolder) {
        watched.remove(folder)
        refresh()
    }

    fun allowCable() {
        cable.allow()
    }

    suspend fun thumb(id: String): Bitmap? = documents.thumb(id)
    fun open(uris: List<android.net.Uri>) = opener.open(viewModelScope, uris)
    fun unlock(password: String) = opener.unlock(viewModelScope, password)
    fun note(text: String, sizePt: Float) = opener.note(viewModelScope, text, sizePt)

    fun forget(id: String) {
        viewModelScope.launch { recents.delete(id) }
    }

    private companion object {
        val WHILE_SHOWN = SharingStarted.WhileSubscribed(5_000)
        const val SETTLE_MS = 1_500L
        const val LOOK_AGAIN_MS = 15_000L
    }
}
