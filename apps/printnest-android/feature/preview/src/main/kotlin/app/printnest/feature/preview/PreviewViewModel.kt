package app.printnest.feature.preview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ColorMode
import app.printnest.core.model.LayoutEngine
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PageRange
import app.printnest.core.model.PageRangeResult
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.SheetSide
import app.printnest.core.model.SupportedOptions
import app.printnest.core.model.asFileError
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.DocumentActions
import app.printnest.print.service.PrintJobManager
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.PdfPages
import app.printnest.render.PhotoInbox
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PreviewState(
    val loading: Boolean = true,
    val document: PreparedDocument? = null,
    val error: PrintError? = null,
    val printers: List<Printer> = emptyList(),
    val printer: Printer? = null,
    val settings: PrintSettings = PrintSettings(),
    val options: SupportedOptions = SupportedOptions.forPrinter(null, Papers.A4),
    val sides: List<SheetSide> = emptyList(),
    val rangeError: PageRangeResult.Invalid? = null,
    val busy: Boolean = false,
    /** Set once after a job has been queued. */
    val sentJob: Long? = null,
    val savedPdf: Boolean = false,
    /** Photos that can be opened on the photo page. */
    val photoCount: Int = 0,
) {
    val sheetCount: Int get() = if (settings.duplex == app.printnest.core.model.Duplex.NONE) sides.size else (sides.size + 1) / 2
    val canPrint: Boolean get() = printer != null && sides.isNotEmpty() && !busy
}

@HiltViewModel
class PreviewViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val documents: DocumentStore,
    private val printers: PrinterRepository,
    private val manager: PrintJobManager,
    private val actions: DocumentActions,
    private val active: ActivePrinter,
    private val inbox: PhotoInbox,
) : ViewModel() {
    private val id: String = checkNotNull(saved["id"])
    private val _state = MutableStateFlow(PreviewState())
    val state: StateFlow<PreviewState> = _state.asStateFlow()
    private var pages: PdfPages? = null
    private var picked = false
    private val drawing = Mutex()
    private val cache = object : LruCache<String, Bitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch { combine(printers.printers, active.printer, ::Pair).collect { (list, now) -> follow(list, now) } }
    }

    /** Uses the printer on the cable, or the default one, until the user picks another one on this screen. */
    private fun follow(list: List<Printer>, now: Printer?) {
        _state.update { it.copy(printers = list) }
        if (_state.value.loading) return
        val current = _state.value.printer
        val still = list.firstOrNull { it.id == current?.id }
        when {
            still == null || (!picked && still.id != now?.id) -> use(now)
            still != current -> {
                _state.update { it.copy(printer = still) }
                apply(_state.value.settings)
            }
        }
    }

    private suspend fun load() {
        val document = withContext(Dispatchers.IO) { documents.load(id) }
        if (document == null) {
            _state.update { it.copy(loading = false, error = PrintError.FileGone) }
            return
        }
        try {
            pages = withContext(Dispatchers.IO) { PdfPages.open(documents.pdf(id)) }
        } catch (e: PrintException) {
            _state.update { it.copy(loading = false, error = e.error) }
            return
        }
        val photos = withContext(Dispatchers.IO) { documents.photos(id).size }
        _state.update { it.copy(loading = false, document = document, photoCount = photos) }
        use(active.printer.first())
    }

    /** The user picks a printer. From now on this screen stays with it. */
    fun choose(printer: Printer) {
        picked = true
        use(printer)
    }

    /** Brings back the settings last used with a printer. Pages that were made for one paper size keep that size. */
    private fun use(printer: Printer?) {
        val usual = printer?.lastSettings ?: PrintSettings(paper = Papers.defaultFor(Locale.getDefault().country))
        val base = if (madeHere) pages?.sizes?.firstOrNull()?.let { usual.asMade(it, printer?.capabilities?.papers.orEmpty()) } ?: usual else usual
        _state.update { it.copy(printer = printer) }
        apply(base.copy(copies = _state.value.settings.copies, pageRange = _state.value.settings.pageRange))
    }

    private val madeHere: Boolean get() = _state.value.document?.kind == DocumentKind.CREATED

    /** Hands the photos of this document to the photo page. */
    fun passPhotos() = inbox.put(documents.photos(id).map(Uri::fromFile))

    fun change(edit: (PrintSettings) -> PrintSettings) = apply(edit(_state.value.settings))

    private fun apply(wanted: PrintSettings) {
        val printer = _state.value.printer
        val settings = SupportedOptions.forPrinter(printer, wanted.paper).constrain(wanted)
        val options = SupportedOptions.forPrinter(printer, settings.paper)
        val sizes = pages?.sizes.orEmpty()
        val range = PageRange.parse(settings.pageRange, sizes.size) as? PageRangeResult.Invalid
        val sides = if (range == null) LayoutEngine.layout(sizes, settings) else _state.value.sides
        _state.update { it.copy(settings = settings, options = options, sides = sides, rangeError = range) }
    }

    /** One side as a picture. The same layout and renderer are used for printing. */
    suspend fun render(index: Int, widthPx: Int): Bitmap? {
        val s = _state.value
        val side = s.sides.getOrNull(index) ?: return null
        val look = when {
            s.printer?.capabilities?.isThermal == true || (s.printer?.capabilities?.language == PageLanguage.PCL && s.printer.capabilities.color.not()) -> PreviewLook.OneBit(s.settings.dither, s.settings.threshold)
            s.settings.color == ColorMode.MONO -> PreviewLook.Grey
            else -> PreviewLook.Color
        }
        val key = "$widthPx|${side.hashCode()}|${look.hashCode()}"
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            drawing.withLock {
                cache[key] ?: try {
                    pages?.let { SheetRenderer.preview(it, side, widthPx, look) }?.also { cache.put(key, it) }
                } catch (_: IOException) {
                    // The screen was closed while this page was waiting for its turn.
                    null
                } catch (_: OutOfMemoryError) {
                    // The page stays empty for now. The pictures that are not on the screen make room for the next try.
                    cache.evictAll()
                    null
                }
            }
        }
    }

    fun print() {
        val s = _state.value
        val printer = s.printer ?: return
        val document = s.document ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val remember = if (madeHere) s.settings.withoutPageSetup(printer.lastSettings) else s.settings
            val job = manager.submit(document.title, printer, documents.pdf(document.id), document.pageCount, s.settings, remember)
            _state.update { it.copy(busy = false, sentJob = job) }
        }
    }

    fun savePdf(target: Uri) {
        val s = _state.value
        val document = s.document ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                actions.savePdf(document, s.settings, target)
                _state.update { it.copy(busy = false, savedPdf = true) }
            } catch (e: IOException) {
                _state.update { it.copy(busy = false, error = e.asFileError()) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    suspend fun shareIntent(): Intent? {
        val document = _state.value.document ?: return null
        return try {
            withContext(Dispatchers.IO) { actions.shareIntent(document) }
        } catch (e: IOException) {
            _state.update { it.copy(error = e.asFileError()) }
            null
        }
    }

    fun systemPrint(context: Context) {
        _state.value.document?.let { actions.systemPrint(context, it) }
    }

    fun messageShown() = _state.update { it.copy(savedPdf = false, sentJob = null, error = if (it.document != null) null else it.error) }

    override fun onCleared() {
        pages?.close()
    }

    private companion object {
        const val CACHE_KB = 48 * 1024
    }
}
