package app.printnest.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Printer
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.LayoutChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.GlassDetails
import app.printnest.print.service.GlassJob
import app.printnest.print.service.ScannerChoice
import app.printnest.print.service.ScannerGateway
import app.printnest.print.service.ScannerWay
import app.printnest.render.ImageTools
import app.printnest.render.Quad
import app.printnest.render.TextEyes
import app.printnest.render.design.DesignStore
import app.printnest.render.scan.ScanPage
import app.printnest.render.scan.ScanPile
import app.printnest.render.scan.ScanShelf
import app.printnest.scan.epson.ScanArea
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which part of the scan is on the screen. */
enum class ScanPlace { HUB, CAMERA, GLASS, PAGES }

/** What lies in front of the camera. */
enum class ScanMode(val look: PageLook, val card: Boolean) { WHITEBOARD(PageLook.WHITEBOARD, false), BOOK(PageLook.AUTO, false), DOCUMENT(PageLook.AUTO, false), ID_CARD(PageLook.ORIGINAL, true), BUSINESS_CARD(PageLook.AUTO, true) }

enum class GlassWork { OPENING, IDLE, PREVIEW, SCAN }

/** A printer scanner and what is set for it. [area] is the part of the glass, in parts from 0 to 1. */
data class GlassState(
    val scanner: ScannerChoice, val details: GlassDetails? = null, val work: GlassWork = GlassWork.OPENING, val dpi: Int = 300, val color: Boolean = true, val clean: Boolean = false, val feeder: Boolean = false,
    val area: Quad = Quad.FULL, val preview: Bitmap? = null, val partial: Bitmap? = null, val bytes: Long = 0,
)

data class ScanState(
    val place: ScanPlace = ScanPlace.HUB, val current: Int = 0, val busy: Boolean = false, val error: PrintError? = null, val glass: GlassState? = null, val ready: String? = null, val mode: ScanMode = ScanMode.DOCUMENT, val replacing: String? = null,
    /** A layout that has just taken over the pages. */
    val design: String? = null,
)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val saved: SavedStateHandle, @ApplicationContext private val context: Context, val shelf: ScanShelf, private val scanners: ScannerGateway, private val recents: RecentDao, active: ActivePrinter, private val designs: DesignStore,
) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(ScanState(place = place(saved["place"])))
    val state: StateFlow<ScanState> = _state.asStateFlow()
    val pile: StateFlow<ScanPile?> = shelf.pile

    /** The printer in use tells which scanner is the most likely one. */
    val printer: StateFlow<Printer?> = active.printer.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val known: StateFlow<List<ScannerChoice>> = combine(scanners.known, scanners.search().onStart { emit(emptyList()) }) { a, b -> (a + b).distinctBy { it.key } }
        .catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var working: Job? = null

    /** Ends one piece of work at the scanner. Each has its own, so that an old one cannot go on when the next one begins. */
    private class Halt {
        @Volatile var on = false
    }

    private var halt = Halt()

    init {
        viewModelScope.launch {
            shelf.open()
            val address = saved.get<String>("scanner").orEmpty()
            if (address.isNotBlank() && saved.get<Boolean>("opened") != true) {
                saved["opened"] = true
                openScanner(ScannerChoice("", ScannerWay.AIRSCAN, address))
            }
        }
    }

    private fun place(name: String?) = ScanPlace.entries.firstOrNull { it.name == name && it != ScanPlace.GLASS } ?: ScanPlace.HUB

    /** Remembered as well, so that the right page comes back when Android had closed the app meanwhile. */
    fun go(place: ScanPlace) {
        saved["place"] = place.name
        _state.update { it.copy(place = place, replacing = if (place == ScanPlace.CAMERA) it.replacing else null) }
    }

    fun setMode(mode: ScanMode) = _state.update { it.copy(mode = mode) }
    fun select(index: Int) = _state.update { it.copy(current = index) }
    fun dismissError() = _state.update { it.copy(error = null) }
    fun opened() = _state.update { it.copy(ready = null, design = null) }
    fun fail(error: PrintError) = _state.update { it.copy(error = error, busy = false) }

    /** Takes the place of a page with the next picture. */
    fun again(page: ScanPage) {
        _state.update { it.copy(replacing = page.id) }
        go(ScanPlace.CAMERA)
    }

    // ---- Pictures from the camera and from other apps ----

    /** A picture of the camera. [stay] keeps the camera open for the next page. */
    fun taken(file: File, stay: Boolean) = work {
        val s = _state.value
        val files = if (s.mode == ScanMode.BOOK) halves(file) else listOf(file)
        shelf.add(files, s.mode.look, findEdges = s.mode != ScanMode.BOOK || files.size == 1, card = s.mode.card, instead = s.replacing)
        // Whoever has gone on to the pages meanwhile sees the new one there.
        if (!stay || s.replacing != null || _state.value.place == ScanPlace.PAGES) show(s.replacing)
    }

    fun bring(uris: List<Uri>) {
        if (uris.isEmpty()) return
        work {
            shelf.add(shelf.bring(uris), _state.value.mode.look, findEdges = true, card = _state.value.mode.card)
            show(null)
        }
    }

    /** Opens the pages, at the one that was replaced or at the last one. */
    private suspend fun show(id: String?) {
        val pages = shelf.open().pages
        val at = pages.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: _state.value.current.takeIf { id != null && it in pages.indices } ?: pages.lastIndex
        _state.update { it.copy(current = at.coerceAtLeast(0), replacing = null) }
        go(ScanPlace.PAGES)
    }

    /** Cuts an open book into its two pages. A picture that is not wide shows one page only. */
    private suspend fun halves(file: File): List<File> = withContext(Dispatchers.Default) {
        val picture = ImageTools.decode(file, ImageTools.PRINT_PIXELS)
        val quad = ImageTools.findPage(picture)
        val flat = if (quad == null) picture else ImageTools.straighten(picture, quad).also { picture.recycle() }
        if (flat.width < flat.height * 1.15f) {
            flat.recycle()
            return@withContext listOf(file)
        }
        val half = flat.width / 2
        listOf(0, half).map { x ->
            val part = Bitmap.createBitmap(flat, x, 0, half, flat.height)
            shelf.newFile().also { ImageTools.saveJpeg(part, it) }.also { part.recycle() }
        }.also { flat.recycle() }
    }

    private fun work(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    // ---- Changing pages ----

    fun edit(id: String, change: (ScanPage) -> ScanPage) {
        viewModelScope.launch { shelf.changePage(id, change) }
    }

    /** Cuts or turns a page, together with what was written on it. */
    fun reshape(id: String, change: (ScanPage) -> ScanPage) {
        viewModelScope.launch { troubleOf { shelf.reshape(id, change) }?.let(::fail) }
    }

    fun editAll(change: (ScanPage) -> ScanPage) {
        viewModelScope.launch { shelf.change { p -> p.copy(pages = p.pages.map(change)) } }
    }

    fun setPile(change: (ScanPile) -> ScanPile) {
        viewModelScope.launch { shelf.change(change) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            shelf.change { p -> p.copy(pages = p.pages.filter { it.id != id }) }
            val left = shelf.open().pages.size
            if (left == 0) go(ScanPlace.HUB)
            _state.update { it.copy(current = it.current.coerceIn(0, (left - 1).coerceAtLeast(0))) }
        }
    }

    fun move(from: Int, to: Int) {
        viewModelScope.launch {
            shelf.change { p -> if (from !in p.pages.indices || to !in p.pages.indices) p else p.copy(pages = p.pages.toMutableList().apply { add(to, removeAt(from)) }) }
            _state.update { if (it.current == from) it.copy(current = to) else it }
        }
    }

    fun clear() {
        viewModelScope.launch {
            shelf.clear()
            _state.update { it.copy(current = 0) }
            go(ScanPlace.HUB)
        }
    }

    suspend fun picture(page: ScanPage, pixels: Int): Bitmap? = guarded { shelf.develop(page, pixels) }
    suspend fun original(page: ScanPage): Bitmap? = guarded { ImageTools.decode(shelf.file(page), ImageTools.SCREEN_PIXELS) }
    suspend fun findEdges(page: ScanPage): Quad? = guarded { ImageTools.decode(shelf.file(page), ImageTools.SCREEN_PIXELS).let { b -> ImageTools.findPage(b).also { b.recycle() } } }

    private suspend fun <T> guarded(block: () -> T): T? = withContext(Dispatchers.Default) {
        try {
            block()
        } catch (e: PrintException) {
            fail(e.error)
            null
        } catch (_: OutOfMemoryError) {
            // The page stays as it is on the screen. It is drawn again as soon as there is room.
            null
        }
    }

    // ---- Results ----

    private fun title(pile: ScanPile) = pile.name.ifBlank { "Scan ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())}" }

    fun print() {
        if (_state.value.busy) return
        work {
            val document = shelf.document(title(shelf.open()))
            recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
            _state.update { it.copy(ready = document.id) }
        }
    }

    /** Puts the pages, or none of them, into a layout with places that can be moved and changed. */
    fun layout(choice: LayoutChoice, pages: Boolean) {
        if (_state.value.busy) return
        work {
            val id = designs.newId()
            val names = (if (pages) shelf.open().pages else emptyList()).map { page ->
                val picture = withContext(Dispatchers.Default) { shelf.develop(page, ImageTools.PRINT_PIXELS) }
                designs.addPhoto(id, picture) to picture.width / picture.height.toFloat()
            }
            designs.save(id, choice.design(names))
            _state.update { it.copy(design = id) }
        }
    }

    fun parcel(pile: ScanPile): Parcel = Parcel(title(pile), listOf(FileChoice.PDF, FileChoice.JPG, FileChoice.PNG, FileChoice.TEXT)) { choice, target ->
        when (choice) {
            FileChoice.PDF -> listOf(target("${title(pile)}.pdf").also { out -> shelf.document(title(pile)).let { d -> shelf.pdfOf(d).copyTo(out, overwrite = true) } })
            FileChoice.TEXT -> listOf(target("${title(pile)}.txt").also { it.writeText(text(pile)) })
            FileChoice.PNG -> shelf.pictures(Bitmap.CompressFormat.PNG, "png", target)
            else -> shelf.pictures(Bitmap.CompressFormat.JPEG, "jpg", target)
        }
    }

    /** All letters on the pages. */
    suspend fun text(pile: ScanPile): String = pile.pages.map { page ->
        val picture = withContext(Dispatchers.Default) { shelf.develop(page.copy(look = PageLook.ORIGINAL), READ_PIXELS) }
        TextEyes.read(picture, ScanShelf.MARK_WIDTH).text.also { picture.recycle() }
    }.joinToString("\n\n")

    // ---- The glass of a printer ----

    fun openScanner(choice: ScannerChoice) {
        _state.update { it.copy(glass = GlassState(choice)) }
        go(ScanPlace.GLASS)
        atTheGlass {
            val scanner = scanners.open(choice)
            val details = scanner.details
            scanners.talking(choice) { scanner.close() }
            val dpi = details.resolutions.minByOrNull { kotlin.math.abs(it - 300) } ?: 300
            setGlass { it.copy(details = details, dpi = dpi, color = details.color) }
        }
    }

    /** One thing after the other. What was going on at the scanner is ended, and has no more say. */
    private fun atTheGlass(block: suspend (Halt) -> Unit) {
        halt.on = true
        working?.cancel()
        val mine = Halt()
        halt = mine
        working = viewModelScope.launch {
            val error = troubleOf { block(mine) }
            // Whoever has left meanwhile does not want to hear from this one any more.
            ensureActive()
            // A scan that the user has stopped is no error.
            if (error != null && !mine.on) fail(error)
            setGlass { it.copy(work = GlassWork.IDLE, partial = null) }
        }
    }

    fun setGlass(change: (GlassState) -> GlassState) = _state.update { s -> s.copy(glass = s.glass?.let(change)) }

    /** A quick look at the whole glass. What lies on it is found and framed. */
    fun preview() = scan(GlassWork.PREVIEW) { g, details, halt ->
        val dpi = details.resolutions.filter { it >= PREVIEW_DPI }.minOrNull() ?: details.resolutions.max()
        val file = File(context.cacheDir, "glass-preview.jpg")
        run(g, GlassJob(dpi, details.color, ScanArea(0f, 0f, details.widthMm, details.heightMm)), halt) { file }
        withContext(Dispatchers.Default) {
            val picture = ImageTools.decode(file, ImageTools.SCREEN_PIXELS)
            val found = ImageTools.contentBox(picture)
            setGlass { it.copy(preview = picture, area = found ?: Quad.FULL) }
        }
    }

    fun scanNow() = scan(GlassWork.SCAN) { g, details, halt ->
        val left = g.area.xs.min()
        val top = g.area.ys.min()
        val area = if (g.feeder) ScanArea(0f, 0f, details.widthMm, details.heightMm) else {
            ScanArea(left * details.widthMm, top * details.heightMm, (g.area.xs.max() - left) * details.widthMm, (g.area.ys.max() - top) * details.heightMm)
        }
        val files = run(g, GlassJob(g.dpi, g.color, area, g.clean, g.feeder), halt) { shelf.newFile() }
        shelf.add(files, PageLook.ORIGINAL, findEdges = false, dpi = g.dpi)
        show(null)
    }

    private fun scan(kind: GlassWork, block: suspend (GlassState, GlassDetails, Halt) -> Unit) {
        val g = _state.value.glass ?: return
        val details = g.details ?: return
        if (g.work != GlassWork.IDLE) return
        setGlass { it.copy(work = kind, bytes = 0, partial = null) }
        atTheGlass { block(g, details, it) }
    }

    private suspend fun run(g: GlassState, job: GlassJob, halt: Halt, next: () -> File): List<File> {
        val scanner = scanners.open(g.scanner)
        var shown = SystemClock.elapsedRealtime()
        try {
            return scanners.talking(g.scanner) {
                scanner.scan(job, next, { file, bytes ->
                    val now = SystemClock.elapsedRealtime()
                    val picture = if (now - shown > PARTIAL_MS) partial(file).also { shown = now } else null
                    if (!halt.on) setGlass { it.copy(bytes = bytes, partial = picture ?: it.partial) }
                }) { halt.on }
            }
        } finally {
            withContext(NonCancellable) { scanners.talking(g.scanner) { scanner.close() } }
        }
    }

    /** The part of the page that has arrived so far. */
    private fun partial(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = ImageTools.sampleSize(bounds.outWidth, bounds.outHeight.coerceAtLeast(1), PARTIAL_PIXELS) })
    }

    fun stopScan() {
        halt.on = true
    }

    fun leaveGlass() {
        halt.on = true
        working?.cancel()
        go(if (shelf.pile.value?.pages.isNullOrEmpty()) ScanPlace.HUB else ScanPlace.PAGES)
        _state.update { it.copy(glass = null) }
    }

    override fun onCleared() {
        halt.on = true
    }

    private companion object {
        const val PREVIEW_DPI = 75
        const val PARTIAL_MS = 1_100L
        const val PARTIAL_PIXELS = 500_000
        const val READ_PIXELS = 6_000_000
    }
}
