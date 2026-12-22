package app.printnest.feature.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintJob
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterStatus
import app.printnest.print.service.DocumentActions
import app.printnest.print.service.PrinterGateway
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.PreparedDocument
import app.printnest.render.TextPages
import app.printnest.render.TextStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is happening with a file the user has just picked. */
data class ImportState(
    val busy: Boolean = false,
    val locked: ImportResult.Locked? = null,
    val wrongPassword: Boolean = false,
    val handOff: ImportResult.HandOff? = null,
    val noAppFound: Boolean = false,
    val error: PrintError? = null,
    /** Set once, when the document is ready to open. */
    val ready: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    printers: PrinterRepository,
    jobs: JobRepository,
    private val recents: RecentDao,
    private val importer: DocumentImporter,
    private val documents: DocumentStore,
    private val actions: DocumentActions,
    private val gateway: PrinterGateway,
) : ViewModel() {
    /** Null while the database is still being read. */
    val printer: StateFlow<Printer?> = printers.default.stateIn(viewModelScope, WHILE_SHOWN, null)
    val loaded: StateFlow<Boolean> = printers.printers.map { true }.stateIn(viewModelScope, WHILE_SHOWN, false)
    val status: StateFlow<PrinterStatus?> = printers.default.distinctUntilChangedBy { it?.endpoint }.flatMapLatest { p ->
        flow {
            emit(null)
            if (p != null) emit(gateway.status(p))
        }
    }.stateIn(viewModelScope, WHILE_SHOWN, null)
    val active: StateFlow<List<PrintJob>> = jobs.jobs.map { list -> list.filter { !it.state.finished } }.stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val recent: StateFlow<List<RecentEntity>> = recents.latest().map { list -> list.filter { documents.pdf(it.documentId).exists() } }.stateIn(viewModelScope, WHILE_SHOWN, emptyList())

    private val _import = MutableStateFlow(ImportState())
    val import: StateFlow<ImportState> = _import.asStateFlow()
    private var working: Job? = null

    fun open(uris: List<Uri>) {
        if (uris.isEmpty()) return
        working?.cancel()
        _import.value = ImportState(busy = true)
        working = viewModelScope.launch { show(importer.import(uris)) }
    }

    fun unlock(password: String) {
        val locked = _import.value.locked ?: return
        _import.value = ImportState(busy = true)
        working = viewModelScope.launch {
            when (val result = importer.unlock(locked, password)) {
                is ImportResult.Failed -> _import.value = if (result.error == PrintError.WrongPassword) ImportState(locked = locked, wrongPassword = true) else ImportState(error = result.error)
                else -> show(result)
            }
        }
    }

    fun note(text: String, sizePt: Float) {
        _import.value = ImportState(busy = true)
        working = viewModelScope.launch {
            try {
                val title = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(40) ?: "Note"
                opened(documents.create(title, DocumentKind.TEXT) { CanvasPdf.write(TextPages.layout(text, TextStyle(sizePt)), it) })
            } catch (e: PrintException) {
                _import.value = ImportState(error = e.error)
            }
        }
    }

    private suspend fun show(result: ImportResult) {
        when (result) {
            is ImportResult.Ready -> opened(result.document)
            is ImportResult.Locked -> _import.value = ImportState(locked = result)
            is ImportResult.HandOff -> _import.value = ImportState(handOff = result)
            is ImportResult.Failed -> _import.value = ImportState(error = result.error)
        }
    }

    private suspend fun opened(document: PreparedDocument) {
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        _import.value = ImportState(ready = document.id)
    }

    fun openElsewhere(context: Context) {
        val file = _import.value.handOff ?: return
        if (actions.openElsewhere(context, file.uri, file.mime)) dismiss() else _import.update { it.copy(noAppFound = true) }
    }

    fun dismiss() {
        working?.cancel()
        _import.value = ImportState()
    }

    fun forget(id: String) {
        viewModelScope.launch { recents.delete(id) }
    }

    private companion object {
        val WHILE_SHOWN = SharingStarted.WhileSubscribed(5_000)
    }
}
