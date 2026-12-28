package app.printnest.feature.viewer

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.SizePt
import app.printnest.core.model.withoutEnding
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.policy.PageText
import app.printnest.core.policy.Policy
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.FormField
import app.printnest.render.ImportResult
import app.printnest.render.PageMark
import app.printnest.render.PagePlace
import app.printnest.render.PdfMarks
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PdfPagesTool
import app.printnest.render.PdfText
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.TextEyes
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.design.DesignStore
import app.printnest.render.share.Signs
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class ViewerMode { READ, MARK, PAGES }

/** A place in the text: a page, and the words from [from] to [to] in reading order. */
data class TextSpan(val page: Int, val from: Int, val to: Int) {
    val range: IntRange get() = minOf(from, to)..maxOf(from, to)
}

data class ViewerState(
    val document: PreparedDocument? = null, val sizes: List<SizePt> = emptyList(), val texts: Map<Int, PageText> = emptyMap(), val mode: ViewerMode = ViewerMode.READ, val query: String = "", val hits: List<TextSpan> = emptyList(), val hit: Int = 0,
    val chosen: TextSpan? = null, val fields: List<FormField> = emptyList(), val policy: Policy? = null, val busy: Boolean = false, val error: PrintError? = null, val result: String? = null, val gone: Boolean = false,
)

@HiltViewModel
class ViewerViewModel @Inject constructor(
    saved: SavedStateHandle, private val documents: DocumentStore, private val importer: DocumentImporter, private val recents: RecentDao, private val policies: PolicyDesk, designs: DesignStore, val signs: Signs,
) : ViewModel(Mishaps.scope()) {
    private val id: String = checkNotNull(saved["id"])
    private val _state = MutableStateFlow(ViewerState(mode = ViewerMode.entries.firstOrNull { it.name == saved.get<String>("mode") } ?: ViewerMode.READ))
    val state: StateFlow<ViewerState> = _state.asStateFlow()
    val marks = PdfMarks(designs.typefaces, signs::load)
    private var pages: PdfPages? = null
    private val drawing = Mutex()
    private val reading = Mutex()
    private var searching: Job? = null
    private val cache = object : LruCache<String, Bitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    init {
        viewModelScope.launch {
            val error = troubleOf {
                val document = withContext(Dispatchers.IO) { documents.load(id) } ?: throw PrintException(PrintError.FileGone)
                val open = withContext(Dispatchers.IO) { PdfPages.open(documents.pdf(id)) }
                pages = open
                _state.update { it.copy(document = document, sizes = open.sizes) }
            }
            if (error != null) {
                _state.update { it.copy(error = error, gone = true) }
                return@launch
            }
            // A page can be read and printed although its form is damaged. It just cannot be filled in then.
            val damaged = troubleOf {
                val fields = withContext(Dispatchers.IO) { PdfPagesTool.fields(documents.pdf(id)) }
                _state.update { it.copy(fields = fields) }
            }
            if (damaged != null) Log.w("PrintNest", "The form cannot be read: ${damaged.title}")
            val policy = policies.policy(id)
            _state.update { it.copy(policy = policy) }
        }
    }

    fun setMode(mode: ViewerMode) = _state.update { it.copy(mode = mode, chosen = null) }

    /** A page as a picture that is [width] pixels wide. */
    suspend fun page(index: Int, width: Int): Bitmap? {
        val size = _state.value.sizes.getOrNull(index) ?: return null
        val key = "$index|$width"
        return cache[key] ?: withContext(Dispatchers.IO) {
            drawing.withLock {
                cache[key] ?: try {
                    pages?.let { SheetRenderer.preview(it, PdfOutput.wholePage(index, size), width, PreviewLook.Color) }?.also { cache.put(key, it) }
                } catch (_: IOException) {
                    // The screen was closed while this page was waiting for its turn.
                    null
                } catch (_: OutOfMemoryError) {
                    // It is drawn again when it comes back to the screen.
                    cache.evictAll()
                    null
                }
            }
        }
    }

    // ---- Text ----

    /** The words of a page. Pages that are only pictures are read with the eyes of the app when [look] is on. */
    suspend fun text(index: Int, look: Boolean = false): PageText? {
        _state.value.texts[index]?.takeIf { !it.isEmpty || !look }?.let { return it }
        return reading.withLock {
            _state.value.texts[index]?.takeIf { !it.isEmpty || !look } ?: try {
                val plain = withContext(Dispatchers.IO) { PdfText.read(documents.pdf(id), 1, index) }.firstOrNull()
                val text = if (look && (plain == null || plain.isEmpty)) page(index, READ_WIDTH)?.let { TextEyes.read(it, _state.value.sizes[index].width) } ?: plain else plain
                text?.also { t -> _state.update { it.copy(texts = it.texts + (index to t)) } }
            } catch (_: PrintException) {
                // Without letters the page can still be looked at and printed.
                null
            } catch (_: IOException) {
                null
            }
        }
    }

    fun choose(span: TextSpan?) = _state.update { it.copy(chosen = span) }

    /** The words that are chosen, with line breaks where the page has them. */
    fun chosenText(): String {
        val span = _state.value.chosen ?: return ""
        val page = _state.value.texts[span.page] ?: return ""
        var at = 0
        return page.lines.mapNotNull { line ->
            val words = line.words.filterIndexed { i, _ -> at + i in span.range }
            at += line.words.size
            words.joinToString(" ") { it.text }.ifEmpty { null }
        }.joinToString("\n")
    }

    suspend fun allText(): String {
        _state.update { it.copy(busy = true) }
        return try {
            _state.value.sizes.indices.mapNotNull { text(it, look = true)?.text }.joinToString("\n\n")
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    fun search(query: String) {
        _state.update { it.copy(query = query, hits = emptyList(), hit = 0) }
        searching?.cancel()
        if (query.isBlank()) return
        searching = viewModelScope.launch {
            delay(TYPING_MS)
            for (i in _state.value.sizes.indices) {
                val found = text(i)?.find(query).orEmpty().map { TextSpan(i, it.first, it.last) }
                if (found.isNotEmpty()) _state.update { it.copy(hits = it.hits + found) }
            }
        }
    }

    fun nextHit(by: Int) = _state.update { s -> if (s.hits.isEmpty()) s else s.copy(hit = (s.hit + by).mod(s.hits.size)) }

    // ---- Changes. Each one makes a new document, and the old one stays as it was. ----

    fun saveMarks(marks: List<PageMark>) = make { source, out -> this.marks.write(source, marks, out) }
    fun arrange(places: List<PagePlace>) = make { source, out -> PdfPagesTool.arrange(source, places, out) }
    fun crop(left: Float, top: Float, right: Float, bottom: Float, pages: Set<Int>?) = make { source, out -> PdfPagesTool.crop(source, left, top, right, bottom, pages, out) }
    fun fill(values: Map<String, String>, fixed: Boolean) = make { source, out -> PdfPagesTool.fill(source, values, fixed, out) }

    /** Puts the pages of other files in front of page [at]. */
    fun insert(uris: List<Uri>, at: Int) {
        if (uris.isEmpty()) return
        work {
            when (val other = importer.import(uris)) {
                is ImportResult.Ready -> create { source, out -> PdfPagesTool.insert(source, documents.pdf(other.document.id), at, out) }
                is ImportResult.Failed -> throw PrintException(other.error)
                is ImportResult.Locked -> throw PrintException(PrintError.PasswordNeeded)
                is ImportResult.HandOff -> throw PrintException(PrintError.UnsupportedFile(other.name))
            }
        }
    }

    private fun make(change: (File, File) -> Unit) = work { create(change) }

    private suspend fun create(change: (File, File) -> Unit) {
        val document = _state.value.document ?: return
        val next = documents.create(document.title, DocumentKind.PDF, own = true) { out -> withContext(Dispatchers.IO) { change(documents.pdf(id), out) } }
        recents.save(RecentEntity(next.id, next.title, next.kind.name, next.pageCount, System.currentTimeMillis()))
        _state.update { it.copy(result = next.id) }
    }

    /** One thing at a time, so that a quick second tap does not make a second file. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    suspend fun parcel(): Parcel? {
        val document = _state.value.document ?: return null
        val name = document.title.withoutEnding().ifBlank { "document" }
        return Parcel(document.title, listOf(FileChoice.PDF, FileChoice.TEXT), policies.corrected(id), policies.text(id), id) { choice, target ->
            listOf(target("$name.${choice.extension}").also { out -> if (choice == FileChoice.PDF) documents.pdf(id).copyTo(out, overwrite = true) else out.writeText(allText()) })
        }
    }

    fun dismiss() = _state.update { it.copy(error = null) }
    fun opened() = _state.update { it.copy(result = null) }

    override fun onCleared() {
        pages?.close()
    }

    private companion object {
        const val CACHE_KB = 56 * 1024
        const val READ_WIDTH = 1700
        const val TYPING_MS = 250L
    }
}
