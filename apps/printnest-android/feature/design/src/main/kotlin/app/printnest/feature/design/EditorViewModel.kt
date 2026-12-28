package app.printnest.feature.design

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.camera.Brought
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.design.ArtItem
import app.printnest.core.design.CodeItem
import app.printnest.core.design.CodeShape
import app.printnest.core.design.Crop
import app.printnest.core.design.DayNote
import app.printnest.core.design.Design
import app.printnest.core.design.Face
import app.printnest.core.design.FormItem
import app.printnest.core.design.FormShape
import app.printnest.core.design.Frame
import app.printnest.core.design.Item
import app.printnest.core.design.Ornament
import app.printnest.core.design.Paint
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.PictureItem
import app.printnest.core.design.Real
import app.printnest.core.design.RealKind
import app.printnest.core.design.Rim
import app.printnest.core.design.TextItem
import app.printnest.core.design.TextLook
import app.printnest.core.design.TextStyle
import app.printnest.core.design.Tint
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.render.ImageTools
import app.printnest.render.design.DesignStore
import app.printnest.render.design.PictureFormat
import app.printnest.render.share.PictureSupply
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

/** [picked] is the part that is being changed, 0 for none. With [looks] its tools begin with the styles instead of the words. */
data class EditorState(
    val design: Design? = null, val page: Int = 0, val picked: Int = 0, val looks: Boolean = false, val undos: Int = 0, val redos: Int = 0, val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null, val gone: Boolean = false,
) {
    val item: Item? get() = design?.pages?.getOrNull(page)?.item(picked)
}

@OptIn(FlowPreview::class)
@HiltViewModel
class EditorViewModel @Inject constructor(saved: SavedStateHandle, private val store: DesignStore, private val recents: RecentDao, val supplies: Set<@JvmSuppressWildcards PictureSupply>) : ViewModel(Mishaps.scope()) {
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
    /** With [looks] the tools begin with the styles. Whoever has just typed the words does not need them once more, and no keyboard over the page. */
    fun pick(id: Int, looks: Boolean = false) = _state.update { it.copy(picked = id, looks = looks) }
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
                    p.copy(items = p.items.map { other -> if (other.role != item.role) other else if (other is TextItem && item is TextItem) other.copy(text = item.text, look = item.look) else if (other is PhotoItem && item is PhotoItem) other.copy(photo = item.photo, crop = item.crop, shape = item.shape, border = item.border, borderWidth = item.borderWidth, rim = item.rim) else other })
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

    /** Letters in a ready style. When letters are picked already, they take it over. */
    fun addText(style: TextStyle? = null, words: String = "Text", large: Float = 0.05f) = add { d ->
        val size = minOf(d.width, d.height) * large
        val look = TextLook(if (large > 0.07f) Face.DYUTHI else Face.BALOO, size)
        TextItem(0, Frame(d.width * 0.1f, d.height * 0.45f, d.width * 0.8f, size * 1.6f), words, style?.on(look) ?: look, role = "")
    }

    fun style(style: TextStyle) {
        remember()
        change { if (it is TextItem) it.copy(look = style.on(it.look)) else it }
    }

    fun addArt(art: Ornament) = add { d -> val w = minOf(d.width, d.height) * 0.4f; ArtItem(0, Frame((d.width - w) / 2, (d.height - w / art.ratio) / 2, w, w / art.ratio), art, emptyList()) }

    fun addForm(form: FormShape) = add { d ->
        val w = minOf(d.width, d.height) * 0.4f
        val h = if (form == FormShape.LINE) w * 0.04f else w * 0.6f
        FormItem(0, Frame((d.width - w) / 2, (d.height - h) / 2, w, h), form, if (form == FormShape.LINE) null else Paint(Tint.of(0xD4A437)), Tint.of(0x7A4C08), w * 0.012f)
    }

    fun addCode() = add { d -> val w = minOf(d.width, d.height) * 0.3f; CodeItem(0, Frame((d.width - w) / 2, (d.height - w) / 2, w, w), "https://") }

    // ---- Pictures with nothing around them: frames, flowers, backgrounds ----

    /** A frame goes around the picked photo, or brings a place for a new one. Everything else is laid on the page. */
    fun addReal(real: Real) {
        val rim = real.rim
        when {
            real.kind == RealKind.PAPER -> paper(real.name)
            rim != null -> addRim(rim)
            else -> addPicture(real.name, real.ratio)
        }
    }

    private fun addPicture(name: String, ratio: Float) = add { d ->
        val w = minOf(d.width * 0.5f, d.height * 0.5f * ratio)
        PictureItem(0, Frame((d.width - w) / 2, (d.height - w / ratio) / 2, w, w / ratio), name)
    }

    private fun addRim(rim: Rim) {
        if (_state.value.item is PhotoItem) {
            rim(rim)
            return
        }
        add { d ->
            val h = minOf(d.height * 0.36f, d.width * 0.6f / rim.openRatio)
            val w = h * rim.openRatio
            PhotoItem(0, Frame((d.width - w) / 2, (d.height - h) / 2, w, h), rim = rim)
        }
    }

    /** Puts a frame around the picked photo, or takes it away. The photo keeps its height and gets the shape of the opening. */
    fun rim(rim: Rim?) {
        remember()
        change { item ->
            val p = item as? PhotoItem ?: return@change item
            if (rim == null) p.copy(rim = null) else (p.frame.h * rim.openRatio).let { w -> p.copy(rim = rim, frame = p.frame.copy(x = p.frame.cx - w / 2, w = w)) }
        }
    }

    /** A see-through picture of the user, for example a frame that was saved with another app. A hole in its middle makes it a frame. */
    fun addOwn(uri: Uri) = work {
        val name = store.addPhoto(id, uri)
        val rim = store.rim(id, name)
        if (rim != null) addRim(rim) else addPicture(name, ratioOf(name))
    }

    /** The background of the page: a picture of the app or of the user. Null takes it away. */
    fun paper(name: String?) {
        remember()
        design { d ->
            d.edit(_state.value.page) { p ->
                val rest = p.items.filterNot { it is PictureItem && it.cover && it.fixed }
                p.copy(items = if (name == null) rest else listOf<Item>(PictureItem((p.items.maxOfOrNull { it.id } ?: 0) + 1, Frame(0f, 0f, d.width, d.height), name, cover = true, fixed = true)) + rest)
            }
        }
    }

    fun paperPhoto(uri: Uri) = work { paper(store.addPhoto(id, uri)) }

    fun paperSee(opacity: Float) = design { d -> d.edit(_state.value.page) { p -> p.copy(items = p.items.map { if (it is PictureItem && it.cover && it.fixed) it.copy(opacity = opacity) else it }) } }

    /** The photo without its background. [seeThrough] keeps what is clear in it. */
    fun cut(picture: Bitmap, seeThrough: Boolean) = work {
        val page = _state.value.page
        val item = _state.value.item as? PhotoItem ?: return@work
        val name = store.addPhoto(id, picture, seeThrough)
        val now = _state.value.design?.pages?.getOrNull(page)?.item(item.id) as? PhotoItem ?: return@work
        remember()
        design { it.edit(page, now.copy(photo = name)) }
    }

    // ---- Layers ----

    fun layer(id: Int, to: Int) {
        remember()
        design { d -> d.edit(_state.value.page) { it.layered(id, to) } }
    }

    fun alter(id: Int, how: (Item) -> Item) {
        remember()
        design { d -> d.pages.getOrNull(_state.value.page)?.item(id)?.let { d.edit(_state.value.page, how(it)) } ?: d }
    }

    fun drop(id: Int) {
        remember()
        design { d -> d.edit(_state.value.page) { p -> p.copy(items = p.items.filter { it.id != id }) } }
        if (_state.value.picked == id) pick(0)
    }

    /** A barcode is wide, a QR code is square. */
    fun shapeCode(shape: CodeShape) {
        remember()
        change { item ->
            val c = item as? CodeItem ?: return@change item
            val high = if (shape == CodeShape.QR) c.frame.w else c.frame.w * 0.36f
            c.copy(code = shape, frame = c.frame.copy(y = c.frame.y + (c.frame.h - high) / 2, h = high))
        }
    }

    private suspend fun ratioOf(name: String): Float = withContext(Dispatchers.IO) { store.aspect(id, name).coerceIn(0.1f, 10f) }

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

    fun paper(paint: Paint) {
        remember()
        design { it.edit(_state.value.page) { p -> p.copy(paper = paint) } }
    }

    // ---- Pages ----

    /** An empty page with the same background. */
    fun addPage() {
        remember()
        val at = _state.value.page
        design { d -> d.copy(pages = d.pages.toMutableList().apply { add(at + 1, d.pages[at].let { p -> p.copy(items = p.items.filter { it is PictureItem && it.cover && it.fixed }) }) }) }
        show(at + 1)
    }

    fun movePage(by: Int) {
        val d = _state.value.design ?: return
        val at = _state.value.page
        if (at + by !in d.pages.indices) return
        remember()
        design { it.copy(pages = it.pages.toMutableList().apply { add(at + by, removeAt(at)) }) }
        show(at + by)
    }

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

    /** Puts what was [brought] into the picked place first, and the others into the empty places that follow. Without any place each picture gets a new one. */
    fun setPhotos(brought: Brought) = work {
        val names = brought.uris.map { store.addPhoto(id, it) } + listOfNotNull(brought.picture?.let { store.addPhoto(id, it) }) + brought.files.map { store.addPhoto(id, it) }
        if (names.isEmpty()) return@work
        remember()
        val picked = _state.value.item as? PhotoItem
        if (picked != null) place(picked, names.first(), Crop())
        val rest = if (picked != null) names.drop(1) else names
        val free = _state.value.design?.pages?.sumOf { p -> p.items.count { it is PhotoItem && it.photo.isEmpty() } } ?: 0
        design { it.filled(rest.take(free)) }
        for (name in rest.drop(free)) {
            val ratio = ratioOf(name)
            add { d -> val w = minOf(d.width, d.height) * 0.45f; PhotoItem(0, Frame((d.width - w) / 2, (d.height - w / ratio) / 2, w, w / ratio), name, role = "Photo") }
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

    /** Swaps the photo for a cut or treated one. That takes a moment, and the photo may be moved or the page be turned meanwhile. */
    fun replacePhoto(make: (Bitmap) -> Bitmap, keepCrop: Boolean) = work {
        val page = _state.value.page
        val item = _state.value.item as? PhotoItem ?: return@work
        val picture = photo(ImageTools.PRINT_PIXELS) ?: return@work
        val clear = DesignStore.isClear(item.photo)
        val name = store.addPhoto(id, withContext(Dispatchers.Default) { make(picture) }, clear)
        val now = _state.value.design?.pages?.getOrNull(page)?.item(item.id) as? PhotoItem ?: return@work
        remember()
        design { it.edit(page, now.copy(photo = name, crop = if (keepCrop) now.crop else Crop())) }
    }

    fun treat(look: PageLook) = replacePhoto(
        { picture ->
            // The filters know nothing about clear parts, so those are put back afterwards.
            val veil = if (picture.hasAlpha()) picture.extractAlpha() else null
            ImageTools.treat(picture, look).let { if (veil == null) it else ImageTools.veiled(it, veil) }
        },
        keepCrop = true,
    )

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

    fun print() {
        if (_state.value.busy) return
        work {
            val design = _state.value.design ?: return@work
            save(design)
            val document = store.document(id, design)
            recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
            _state.update { it.copy(ready = document.id) }
        }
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
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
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
