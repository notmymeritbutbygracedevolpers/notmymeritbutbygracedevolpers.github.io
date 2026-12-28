package app.printnest.feature.photos

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.camera.Brought
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.UsualPaper
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PhotoEdit
import app.printnest.core.model.PhotoProject
import app.printnest.core.model.Place
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.core.parts.LayoutChoice
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.print.service.ActivePrinter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImageTools
import app.printnest.render.PhotoInbox
import app.printnest.render.create.PhotoPainter
import app.printnest.render.design.DesignStore
import app.printnest.render.share.PictureSupply
import app.printnest.render.takeCopy
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PhotosState(
    val project: PhotoProject = PhotoProject(),
    val page: Int = 0,
    val selected: Long? = null,
    /** The photo that is open on the crop and colour screen. */
    val editing: Long? = null,
    val loading: Boolean = false,
    /** The page that is being made ready for printing, counted from 1. */
    val making: Int? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** White edge that the printer cannot reach. */
    val edgeMm: Float = 0f,
    val printerName: String = "",
    val papers: List<PaperSize> = Papers.sheets,
    val ready: String? = null,
    /** A layout for cards and papers that has just taken over the photos. */
    val design: String? = null,
    val error: PrintError? = null,
) {
    val pages: Int get() = project.pageCount
}

@HiltViewModel
class PhotosViewModel @Inject constructor(
    saved: SavedStateHandle,
    @ApplicationContext private val context: Context,
    inbox: PhotoInbox,
    private val documents: DocumentStore,
    private val recents: RecentDao,
    active: ActivePrinter,
    private val designs: DesignStore,
    val supplies: Set<@JvmSuppressWildcards PictureSupply>,
) : ViewModel(Mishaps.scope()) {
    private val folder: File = saved.get<String>(FOLDER)?.let(documents::folder)?.takeIf { it.isDirectory } ?: documents.newFolder().also { saved[FOLDER] = it.name }
    private val _state = MutableStateFlow(PhotosState())
    val state: StateFlow<PhotosState> = _state.asStateFlow()
    private val _bitmaps = MutableStateFlow<Map<Int, Bitmap>>(emptyMap())

    /** The photos in screen size, by their source number. */
    val bitmaps: StateFlow<Map<Int, Bitmap>> = _bitmaps.asStateFlow()
    private val past = ArrayDeque<PhotoProject>()
    private val future = ArrayDeque<PhotoProject>()
    private var lastKey = ""
    private var lastTime = 0L
    private var saving: Job? = null

    /** The number of the next photo. */
    private var next = 0

    init {
        val photos = inbox.take()
        viewModelScope.launch {
            val printer = active.printer.first()
            val papers = printer?.capabilities?.papers?.ifEmpty { null } ?: Papers.sheets
            val usual = printer?.lastSettings?.paper?.takeIf { p -> papers.any { it.sameSizeAs(p) } } ?: UsualPaper.here()
            val before = withContext(Dispatchers.IO) { saved() }
            val project = before ?: PhotoProject().let { it.copy(setup = it.setup.copy(paper = usual.takeIf { p -> !p.isRoll } ?: Papers.A4)) }
            _state.update { it.copy(project = project, papers = papers.filter { p -> !p.isRoll }, edgeMm = printer?.capabilities?.edgeMm ?: 0f, printerName = printer?.displayName.orEmpty()) }
            if (before != null) load(before.shapes.keys)
            add(photos)
        }
    }

    private val store: File get() = File(folder, "project.json")

    /** The page as it was before Android closed the app in the background. */
    private fun saved(): PhotoProject? = try {
        store.takeIf { it.exists() }?.readText()?.let(ProjectCodec::read)
    } catch (_: IOException) {
        // Then the page starts empty.
        null
    }

    private fun file(source: Int): File = File(folder, "photo-$source")

    // ---- Photos ----

    /** The numbers are taken at once, so that photos that arrive meanwhile get others. */
    private fun numbers(count: Int): Int {
        val first = maxOf(next, (_state.value.project.shapes.keys.maxOrNull() ?: -1) + 1)
        next = first + count
        return first
    }

    /** Photos of other apps, one from the camera, or pictures that lie in the app already. */
    fun bring(brought: Brought) {
        add(brought.uris)
        val count = brought.files.size + if (brought.picture == null) 0 else 1
        if (count == 0) return
        val first = numbers(count)
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val shapes = ArrayList<Pair<Int, Float>>()
            val error = troubleOf {
                withContext(Dispatchers.IO) {
                    brought.files.forEachIndexed { i, f -> shapes += first + i to ImageTools.ratio(f.copyTo(file(first + i), overwrite = true)) }
                    brought.picture?.let { b -> val n = first + brought.files.size; ImageTools.saveJpeg(b, file(n), 96); shapes += n to b.width / b.height.toFloat() }
                }
            }
            if (shapes.isNotEmpty()) change { it.adding(shapes, _state.value.page) }
            _state.update { it.copy(loading = false, error = error ?: it.error) }
            load(shapes.map { it.first })
        }
    }

    /** The photo in the best quality that the phone can hold, for taking out its background. */
    suspend fun whole(source: Int): Bitmap? = withContext(Dispatchers.IO) { decode(source, ImageTools.PRINT_PIXELS) }

    /** The same photo with another background, or with none. The old one stays for undo. */
    fun cut(id: Long, picture: Bitmap, seeThrough: Boolean) {
        val number = numbers(1)
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val error = troubleOf { withContext(Dispatchers.IO) { if (seeThrough) file(number).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } else ImageTools.saveJpeg(picture, file(number), 96) } }
            if (error == null) change { it.sourcing(id, number, picture.width / picture.height.toFloat()) }
            _state.update { it.copy(loading = false, error = error ?: it.error) }
            load(listOf(number))
        }
    }

    /** Puts the photos, the way they were cut and coloured here, into a layout for cards and papers. */
    fun layout(choice: LayoutChoice) {
        if (_state.value.loading) return
        val photos = _state.value.project.photos
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            val error = troubleOf {
                val id = designs.newId()
                val names = photos.map { p ->
                    val name = if (p.edit == PhotoEdit()) designs.addPhoto(id, file(p.source)) else {
                        val picture = withContext(Dispatchers.Default) { PhotoPainter.thumb(ImageTools.decode(file(p.source), ImageTools.PRINT_PIXELS), p.edit, LARGEST) }
                        designs.addPhoto(id, picture, seeThrough = ImageTools.canBeClear(file(p.source)))
                    }
                    name to designs.aspect(id, name)
                }
                designs.save(id, choice.design(names))
                _state.update { it.copy(design = id) }
            }
            _state.update { it.copy(loading = false, error = error ?: it.error) }
        }
    }

    fun add(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val first = numbers(uris.size)
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            var problem: PrintError? = null
            val files = withContext(Dispatchers.IO) {
                uris.take(MAX_PHOTOS).mapIndexedNotNull { i, uri ->
                    try {
                        first + i to copy(uri, first + i)
                    } catch (e: PrintException) {
                        problem = e.error
                        null
                    }
                }
            }
            if (files.isNotEmpty()) change { it.adding(files, _state.value.page) }
            // The other photos are still added when one of them cannot be opened.
            _state.update { it.copy(loading = false, error = problem) }
            load(files.map { it.first })
        }
    }

    /** Android can take the access back at any time, so each photo is copied at once. Returns its shape. */
    private fun copy(uri: Uri, source: Int): Float {
        val target = file(source)
        context.takeCopy(uri, target)
        try {
            return shielded({ IOException(it) }) { ImageTools.ratio(target) }
        } catch (e: IOException) {
            throw PrintException(PrintError.CorruptFile("One of the photos"), e)
        } catch (e: PrintException) {
            throw PrintException(PrintError.CorruptFile("One of the photos"), e)
        }
    }

    private suspend fun load(sources: Collection<Int>) {
        val pixels = (SCREEN_BUDGET / _state.value.project.shapes.size.coerceAtLeast(1)).coerceIn(LEAST_PIXELS, ImageTools.SCREEN_PIXELS)
        for (source in sources) {
            val bitmap = withContext(Dispatchers.IO) { decode(source, pixels) } ?: continue
            _bitmaps.update { it + (source to bitmap) }
        }
    }

    private fun decode(source: Int, pixels: Int): Bitmap? = try {
        ImageTools.decode(file(source), pixels)
    } catch (_: PrintException) {
        // The photo is shown as a grey box. The message came when it was added.
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** A sharper picture for the crop screen. */
    suspend fun large(source: Int): Bitmap? = withContext(Dispatchers.IO) { decode(source, LARGE_PIXELS) }

    // ---- Changes, with undo ----

    /** Small steps with the same [key] that follow each other quickly, like the moves of a slider, count as one step for undo. */
    fun change(key: String = "", edit: (PhotoProject) -> PhotoProject) {
        val before = _state.value.project
        val after = edit(before)
        if (after == before) return
        val now = System.currentTimeMillis()
        if (key.isEmpty() || key != lastKey || now - lastTime > SAME_STEP_MS) {
            past.addLast(before)
            if (past.size > MAX_STEPS) past.removeFirst()
        }
        lastKey = key
        lastTime = now
        future.clear()
        show(after)
    }

    private fun show(project: PhotoProject) {
        _state.update { s ->
            val selected = s.selected?.takeIf { id -> project.photo(id) != null || project.words(id) != null }
            s.copy(project = project, page = s.page.coerceIn(0, project.pageCount - 1), selected = selected, canUndo = past.isNotEmpty(), canRedo = future.isNotEmpty())
        }
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            withContext(Dispatchers.IO) { keep(project) }
        }
    }

    private fun keep(project: PhotoProject) {
        try {
            if (folder.isDirectory) store.writeText(ProjectCodec.write(project))
        } catch (_: IOException) {
            // The phone is full. The page is still on the screen and can be printed, it just would not survive a restart.
        }
    }

    fun undo() {
        val before = past.removeLastOrNull() ?: return
        future.addLast(_state.value.project)
        lastKey = ""
        show(before)
    }

    fun redo() {
        val later = future.removeLastOrNull() ?: return
        past.addLast(_state.value.project)
        lastKey = ""
        show(later)
    }

    fun select(id: Long?) = _state.update { s ->
        val page = id?.let { s.project.placeOf(it)?.page } ?: s.page
        s.copy(selected = id, page = page)
    }

    fun goTo(page: Int) = _state.update { it.copy(page = page.coerceIn(0, it.pages - 1), selected = null) }

    fun addPage() {
        change { it.addingPage() }
        _state.update { it.copy(page = it.pages - 1, selected = null) }
    }

    fun place(id: Long, place: Place) = change { it.placing(id, place) }
    fun open(id: Long?) = _state.update { it.copy(editing = id?.takeIf { p -> it.project.photo(p) != null }, selected = id ?: it.selected) }

    fun edited(id: Long, edit: PhotoEdit) {
        change { it.editing(id, edit) }
        open(null)
    }

    fun say(id: Long?, text: String, color: Int, bold: Boolean) {
        val words = text.trim()
        if (words.isEmpty()) return
        val shape = PhotoPainter.shape(words, bold)
        change { p ->
            val old = id?.let { p.words(it) }
            if (old == null) p.saying(words, color, bold, _state.value.page, shape) else p.rewording(old.id, words, color, bold, old.place.height / old.text.lines().size * words.lines().size, shape)
        }
        if (id == null) _state.update { it.copy(selected = it.project.words.lastOrNull()?.id) }
    }

    // ---- Printing ----

    fun finish(title: String) {
        val project = _state.value.project
        if (project.isEmpty || _state.value.making != null) return
        val pages = (0 until project.pageCount).map { project.page(it) }.filter { it.photos.isNotEmpty() || it.words.isNotEmpty() }
        _state.update { it.copy(making = 1) }
        viewModelScope.launch {
            val error = troubleOf {
                val document = documents.create(title, DocumentKind.CREATED) { out -> PhotoPainter.write(pages, ::file, out) { i -> _state.update { it.copy(making = i + 1) } } }
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                _state.update { it.copy(ready = document.id) }
            }
            _state.update { it.copy(making = null, error = error ?: it.error) }
        }
    }

    fun shown() = _state.update { it.copy(ready = null, design = null, error = null) }

    private companion object {
        const val FOLDER = "folder"
        const val MAX_PHOTOS = 100
        const val MAX_STEPS = 80
        const val SAME_STEP_MS = 1_500L
        const val SAVE_AFTER_MS = 600L
        const val SCREEN_BUDGET = 16_000_000
        const val LEAST_PIXELS = 200_000
        const val LARGE_PIXELS = 3_000_000
        const val LARGEST = 3_000
    }
}
