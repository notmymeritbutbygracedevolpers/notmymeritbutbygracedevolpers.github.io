package app.printnest.feature.home

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintJob
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterStatus
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.CableState
import app.printnest.print.service.PrinterGateway
import app.printnest.print.service.UsbCable
import app.printnest.render.DocumentStore
import app.printnest.render.FoundFile
import app.printnest.render.WatchedFolder
import app.printnest.render.WatchedFolders
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files that are one tap away: the newest ones of the connected folders, and everything that was opened before. */
data class NearFiles(val folders: List<WatchedFolder> = emptyList(), val found: List<FoundFile> = emptyList(), val searching: Boolean = false)

@OptIn(ExperimentalCoroutinesApi::class)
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
    val opener: FileOpener,
) : ViewModel() {
    /** Null while the database is still being read, and when there is no printer. */
    val printer: StateFlow<Printer?> = active.printer.stateIn(viewModelScope, WHILE_SHOWN, null)
    val loaded: StateFlow<Boolean> = printers.printers.map { true }.stateIn(viewModelScope, WHILE_SHOWN, false)
    val cableState: StateFlow<CableState> = cable.state
    val status: StateFlow<PrinterStatus?> = combine(active.printer.map { it?.id }.distinctUntilChanged(), cable.state) { id, _ -> id }.flatMapLatest { id ->
        flow {
            emit(null)
            printers.list().firstOrNull { it.id == id }?.let { emit(gateway.status(it)) }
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
            val folders = withContext(Dispatchers.IO) { watched.list() }
            _near.value = _near.value.copy(folders = folders, searching = folders.isNotEmpty())
            _near.value = NearFiles(folders, watched.newest())
        }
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
    }
}
