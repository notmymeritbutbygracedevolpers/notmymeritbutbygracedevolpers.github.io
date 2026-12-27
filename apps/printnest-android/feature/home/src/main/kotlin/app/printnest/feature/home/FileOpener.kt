package app.printnest.feature.home

import android.content.Context
import android.net.Uri
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.ui.explained
import app.printnest.print.service.DocumentActions
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.PhotoInbox
import app.printnest.render.PreparedDocument
import app.printnest.render.TextPages
import app.printnest.render.TextStyle
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** Set once, when several photos wait for the photo page. */
    val photos: Boolean = false,
)

/** Opens files for Home and for the file list: copies them, converts them, asks for a password, and says where to go next. */
class FileOpener @Inject constructor(
    private val importer: DocumentImporter, private val documents: DocumentStore, private val recents: RecentDao, private val inbox: PhotoInbox, private val actions: DocumentActions,
) {
    private val _state = MutableStateFlow(ImportState())
    val state: StateFlow<ImportState> = _state.asStateFlow()
    private var working: Job? = null

    /** Several photos go to the photo page, where they stand next to each other. Everything else goes to the preview. */
    fun open(scope: CoroutineScope, uris: List<Uri>) {
        if (uris.isEmpty()) return
        working?.cancel()
        if (uris.size > 1 && importer.arePhotos(uris)) {
            inbox.put(uris)
            _state.value = ImportState(photos = true)
            return
        }
        _state.value = ImportState(busy = true)
        working = scope.launch { show(importer.import(uris)) }
    }

    fun unlock(scope: CoroutineScope, password: String) {
        val locked = _state.value.locked ?: return
        _state.value = ImportState(busy = true)
        working = scope.launch {
            when (val result = importer.unlock(locked, password)) {
                is ImportResult.Failed -> _state.value = if (result.error == PrintError.WrongPassword) ImportState(locked = locked, wrongPassword = true) else ImportState(error = result.error)
                else -> show(result)
            }
        }
    }

    fun note(scope: CoroutineScope, text: String, sizePt: Float) {
        _state.value = ImportState(busy = true)
        working = scope.launch {
            try {
                val title = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(40) ?: "Note"
                explained { opened(documents.create(title, DocumentKind.TEXT) { CanvasPdf.write(TextPages.layout(text, TextStyle(sizePt)), it) }) }
            } catch (e: PrintException) {
                _state.value = ImportState(error = e.error)
            }
        }
    }

    private suspend fun show(result: ImportResult) {
        when (result) {
            is ImportResult.Ready -> opened(result.document)
            is ImportResult.Locked -> _state.value = ImportState(locked = result)
            is ImportResult.HandOff -> _state.value = ImportState(handOff = result)
            is ImportResult.Failed -> _state.value = ImportState(error = result.error)
        }
    }

    private suspend fun opened(document: PreparedDocument) {
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        _state.value = ImportState(ready = document.id)
    }

    fun openElsewhere(context: Context) {
        val file = _state.value.handOff ?: return
        if (actions.openElsewhere(context, file.uri, file.mime)) dismiss() else _state.update { it.copy(noAppFound = true) }
    }

    fun dismiss() {
        working?.cancel()
        _state.value = ImportState()
    }
}
