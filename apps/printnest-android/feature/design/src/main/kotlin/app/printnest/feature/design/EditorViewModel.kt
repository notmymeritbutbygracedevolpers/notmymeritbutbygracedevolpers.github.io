package app.printnest.feature.design

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.design.ArtItem
import app.printnest.core.design.CodeItem
import app.printnest.core.design.CodeShape
import app.printnest.core.design.Crop
import app.printnest.core.design.DayNote
import app.printnest.core.design.Design
import app.printnest.core.design.Frame
import app.printnest.core.design.Item
import app.printnest.core.design.Ornament
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.TextItem
import app.printnest.core.design.TextLook
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.explained
import app.printnest.render.ImageTools
import app.printnest.render.design.DesignStore
import app.printnest.render.design.PictureFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [picked] is the part that is being changed, 0 for none. */
data class EditorState(
    val design: Design? = null, val page: Int = 0, val picked: Int = 0, val undos: Int = 0, val redos: Int = 0, val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null, val gone: Boolean = false,
) {
    val item: Item? get() = design?.pages?.getOrNull(page)?.item(picked)
}

@OptIn(FlowPreview::class)
@HiltViewModel
class EditorViewModel @Inject constructor(saved: SavedStateHandle, private val store: DesignStore, private val recents: RecentDao) : ViewModel(Mishaps.scope()) {
    val id: String = checkNotNull(saved["id"])
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()
    private val past = ArrayDeque<Design>()
    private val future = ArrayDeque<Design>()
    private val shelf = store.shelf(id)

    /** What the phone has kept so far. */
    private var kept: Design? = null

    init {
        viewModelScope.launch {
            val design = store.load(id)
            kept = design
            _state.update { it.copy(design = design, gone = design == null) }
        }
        viewModelScope.launch { _state.map { it.design }.filterNotNull().distinctUntilChanged().drop(1).debounce(SAVE_MS).collect { save(it) } }
    }

    private suspend fun save(design: Design) {
        try {
            store.save(id, design)
            kept = design
        } catch (e: IOException) {
            _state.update { it.copy(error = e.asFileError()) }
        }
    }

    /** The last change can be younger than the pause before it is saved. */
    override fun onCleared() {
        val design = _state.value.design
        if (design != null && design != kept) Mishaps.finish { store.save(id, design) }
    }

    // ---- Steps ----

    /** Call before a change that can be taken back. */
    fun remember() {
        val now = _state.value.design ?: return
        if (past.lastOrNull() === now) return
        past.addLast(now)
        if (past.size > MOST_STEPS) past.removeFirst()
        future.clear()
        count()
    }

    fun undo() = swap(past, future)
    fun redo() = swap(future, past)

    private fun swap(from: ArrayDeque<Design>, to: ArrayDeque<Design>) {
        val next = from.removeLastOrNull() ?: return
        _state.value.design?.let { to.addLast(it) }
        _state.update { it.copy(design = next, page = it.page.coerceIn(next.pages.indices), picked = 0) }
        count()
    }

    private fun count() = _state.update { it.copy(undos = past.size, redos = future.size) }

    // ---- Changing ----

    fun show(page: Int) = _state.update { it.copy(page = page.coerceIn(0, (it.design?.pages?.size ?: 1) - 1), picked = 0) }
    fun pick(id: Int) = _state.update { it.copy(picked = id) }
    fun rename(name: String) = design { it.copy(name = name) }
    private fun design(change: (Design) -> Design) = _state.update { s -> s.copy(design = s.design?.let(change)) }

    fun edit(item: Item) = design { d -> d.edit(_state.value.page, item) }

    fun inStep(on: Boolean) {
        remember()
        design { it.inStep(on) }
    }

    private var lastItem = 0
    private var lastTime = 0L

    /** Changes the picked part. Many small changes in a row, as from a slider, are a single step back. */
    fun change(how: (Item) -> Item) {
        val item = _state.value.item ?: return
        val now = SystemClock.uptimeMillis()
        if (item.id != lastItem || now - lastTime > SAME_STEP_MS) remember()
        lastItem = item.id
        lastTime = now
        edit(how(item))
    }

    /** Texts with the same name on other pages, for example the family name on a calendar, can follow. */
    fun spread(item: Item) {
        if (item.role.isEmpty()) return
        remember()
        design { d ->
            d.copy(
                pages = d.pages.map { p ->
                    p.copy(items = p.items.map { other -> if (other.role != item.role) other else if (other is TextItem && item is TextItem) other.copy(text = item.text, look = item.look) else if (other is PhotoItem && item is PhotoItem) other.copy(photo = item.photo, crop = item.crop, shape = item.shape, border = item.border, borderWidth = item.borderWidth) else other })
                },
            )
        }
    }

    private fun add(make: (Design) -> Item) {
        remember()
        val s = _state.value
        val d = s.design ?: return
        val page = d.pages.getOrNull(s.page) ?: return
        val item = make(d).numbered(page.nextId)
        design { it.edit(s.page) { p -> p.copy(items = p.items + item) } }
        pick(item.id)
    }

    fun addText() = add { d -> TextItem(0, Frame(d.width * 0.2f, d.height * 0.45f, d.width * 0.6f, d.height * 0.1f), "Text", TextLook(size = minOf(d.width, d.height) * 0.05f), role = "") }
    fun addArt(art: Ornament) = add { d -> val w = minOf(d.width, d.height) * 0.4f; ArtItem(0, Frame((d.width - w) / 2, (d.height - w / art.ratio) / 2, w, w / art.ratio), art, emptyList()) }

    fun addCode() = add { d -> val w = minOf(d.width, d.height) * 0.3f; CodeItem(0, Frame((d.width - w) / 2, (d.height - w) / 2, w, w), "https://") }

    /** A barcode is wide, a QR code is square. */
    fun shapeCode(shape: CodeShape) {
        remember()
        change { item ->
            val c = item as? CodeItem ?: return@change item
            val high = if (shape == CodeShape.QR) c.frame.w else c.frame.w * 0.36f
            c.copy(code = shape, frame = c.frame.copy(y = c.frame.y + (c.frame.h - high) / 2, h = high))
        }
    }

    fun addPhoto(uri: Uri) = work {
        val name = store.addPhoto(id, uri)
        val ratio = ratioOf(name)
        add { d -> val w = minOf(d.width, d.height) * 0.45f; PhotoItem(0, Frame((d.width - w) / 2, (d.height - w / ratio) / 2, w, w / ratio), name, role = "Photo") }
    }

    private suspend fun ratioOf(name: String): Float = withContext(Dispatchers.IO) { ImageTools.ratio(store.photo(id, name)).coerceIn(0.2f, 5f) }

    fun delete() {
        val s = _state.value
        remember()
        design { d -> d.edit(s.page) { p -> p.copy(items = p.items.filter { it.id != s.picked }) } }
        pick(0)
    }

    fun twin() {
        val item = _state.value.item ?: return
        add { item.at(item.frame.moved(4f, 4f)) }
    }

    /** Puts the picked part in front of the others or behind them. */
    fun layer(up: Boolean) {
        val s = _state.value
        remember()
        design { d ->
            d.edit(s.page) { p ->
                val at = p.items.indexOfFirst { it.id == s.picked }
                val to = at + if (up) 1 else -1
                if (at < 0 || to !in p.items.indices) p else p.copy(items = p.items.toMutableList().apply { add(to, removeAt(at)) })
            }
        }
    }

    fun paper(paint: app.printnest.core.design.Paint) {
        remember()
        design { it.edit(_state.value.page) { p -> p.copy(paper = paint) } }
    }

    // ---- Pages ----

    fun copyPage() {
        remember()
        val at = _state.value.page
        design { d -> d.copy(pages = d.pages.toMutableList().apply { add(at + 1, d.pages[at]) }) }
        show(at + 1)
    }

    fun deletePage() {
        val d = _state.value.design ?: return
        if (d.pages.size < 2) return
        remember()
        val at = _state.value.page
        design { it.copy(pages = it.pages.filterIndexed { i, _ -> i != at }) }
        show(at.coerceAtMost(d.pages.size - 2))
    }

    // ---- Photos ----

    /** Puts [uris] into the picked place first, and the others into the empty places that follow. */
    fun setPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        work {
            remember()
            val names = uris.map { store.addPhoto(id, it) }
            val picked = _state.value.item as? PhotoItem
            if (picked != null) place(picked, names.first(), Crop())
            design { it.filled(if (picked != null) names.drop(1) else names) }
        }
    }

    private fun place(item: PhotoItem, photo: String, crop: Crop) = edit(item.copy(photo = photo, crop = crop))

    fun crop(change: (Crop) -> Crop) {
        val item = _state.value.item as? PhotoItem ?: return
        place(item, item.photo, change(item.crop))
    }

    /** The photo of the picked place. */
    suspend fun photo(pixels: Int = ImageTools.PRINT_PIXELS / 2): Bitmap? {
        val item = _state.value.item as? PhotoItem ?: return null
        return withContext(Dispatchers.IO) {
            try {
                ImageTools.decode(store.photo(id, item.photo), pixels)
            } catch (e: PrintException) {
                _state.update { it.copy(error = e.error) }
                null
            }
        }
    }

    /** Swaps the photo for a cut or treated one. */
    fun replacePhoto(make: (Bitmap) -> Bitmap, keepCrop: Boolean) = work {
        val item = _state.value.item as? PhotoItem ?: return@work
        val picture = photo(ImageTools.PRINT_PIXELS) ?: return@work
        remember()
        val name = store.addPhoto(id, withContext(Dispatchers.Default) { make(picture) })
        place(item, name, if (keepCrop) item.crop else Crop())
    }

    fun treat(look: PageLook) = replacePhoto({ ImageTools.treat(it, look) }, keepCrop = true)

    // ---- Days of a calendar ----

    fun setNotes(notes: List<DayNote>) {
        remember()
        design { it.copy(notes = notes) }
    }

    // ---- Pictures and results ----

    /** A page as a picture that is [width] pixels wide. */
    suspend fun picture(design: Design, page: Int, width: Int): Bitmap? = withContext(Dispatchers.Default) {
        try {
            store.picture(id, design, page, width, empties = true, shelf = shelf)
        } catch (_: OutOfMemoryError) {
            // The next change draws the page again.
            null
        }
    }

    fun print() = work {
        val design = _state.value.design ?: return@work
        save(design)
        val document = store.document(id, design)
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        _state.update { it.copy(ready = document.id) }
    }

    /** All pages, or only the one on the screen. */
    fun parcel(all: Boolean): Parcel? {
        val s = _state.value
        val design = s.design ?: return null
        return Parcel(design.name, listOf(FileChoice.PDF, FileChoice.PNG, FileChoice.JPG, FileChoice.SVG, FileChoice.WEBP)) { choice, target ->
            val format = PictureFormat.entries.first { it.extension == choice.extension }
            val folder: File = target("page.${choice.extension}").parentFile ?: throw IOException("No place for the files")
            store.export(id, design, format, if (all) design.pages.indices.toList() else listOf(s.page), EXPORT_DPI, folder)
        }
    }

    private fun work(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                explained { block() }
                _state.update { it.copy(busy = false) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(busy = false, error = e.asFileError()) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun shown() = _state.update { it.copy(ready = null, error = null) }

    private companion object {
        const val SAVE_MS = 500L
        const val MOST_STEPS = 60
        const val SAME_STEP_MS = 1_000L
        const val EXPORT_DPI = 300
    }
}
