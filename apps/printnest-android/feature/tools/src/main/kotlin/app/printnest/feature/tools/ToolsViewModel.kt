package app.printnest.feature.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.convert.office.OfficeWriter
import app.printnest.convert.office.PagePicture
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PageRange
import app.printnest.core.model.PageRangeResult
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.policy.PageText
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.explained
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PdfPagesTool
import app.printnest.render.PdfSqueeze
import app.printnest.render.PdfText
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.SqueezeWay
import app.printnest.render.Squeezed
import app.printnest.render.TextEyes
import app.printnest.render.design.DesignStore
import app.printnest.render.share.Outbox
import com.tom_roush.pdfbox.pdmodel.PDDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tool { SHRINK, SPLIT, JOIN, CONVERT, WRITE, PAGES, READ, LOCK, UNLOCK, NUMBER, STAMP, TURN }

/** How a PDF is taken apart. */
enum class SplitWay { EACH, EVERY, RANGES, SIZE }

/** Files that a tool has made. [document] is set when there is one PDF that can be opened and printed. */
class Made(
    val title: String, val files: List<File>, val choice: FileChoice, val document: PreparedDocument? = null, val before: Long = 0, val reached: Boolean = true, val lossless: Boolean = false, val asPictures: Boolean = false,
    /** Dots per inch of the pictures after shrinking, 0 when they were left alone. */
    val dpi: Int = 0,
    /** False when only the user's own choice stands in the way of an even smaller file. */
    val everything: Boolean = true,
)

data class ToolsState(
    val tool: Tool? = null, val document: PreparedDocument? = null, val size: Long = 0, val locked: ImportResult.Locked? = null, val busy: Boolean = false, val progress: Float = 0f, val error: PrintError? = null, val made: Made? = null, val view: Pair<String, String>? = null,
)

@HiltViewModel
class ToolsViewModel @Inject constructor(private val importer: DocumentImporter, private val documents: DocumentStore, private val recents: RecentDao, private val outbox: Outbox) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(ToolsState())
    val state: StateFlow<ToolsState> = _state.asStateFlow()

    fun start(tool: Tool) = _state.update { ToolsState(tool) }
    fun back() = _state.update { if (it.made != null && it.document != null) it.copy(made = null) else ToolsState() }
    fun shown() = _state.update { ToolsState() }

    // ---- Opening ----

    fun open(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = importer.import(uris)) {
                is ImportResult.Ready -> opened(result.document)
                is ImportResult.Locked -> _state.update { it.copy(busy = false, locked = result) }
                is ImportResult.HandOff -> _state.update { it.copy(busy = false, error = PrintError.UnsupportedFile(result.name)) }
                is ImportResult.Failed -> _state.update { it.copy(busy = false, error = result.error) }
            }
        }
    }

    fun unlock(password: String) {
        val locked = _state.value.locked ?: return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = importer.unlock(locked, password)) {
                is ImportResult.Ready -> opened(result.document)
                is ImportResult.Failed -> _state.update { it.copy(busy = false, error = result.error) }
                else -> _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun opened(document: PreparedDocument) {
        remember(document)
        when (_state.value.tool) {
            // The importer has joined several files into one, or has opened the lock, so these two are done.
            Tool.JOIN, Tool.UNLOCK -> _state.update { it.copy(busy = false, locked = null, made = Made(document.title, listOf(documents.pdf(document.id)), FileChoice.PDF, document)) }
            Tool.WRITE -> _state.update { it.copy(busy = false, view = document.id to "MARK") }
            Tool.PAGES -> _state.update { it.copy(busy = false, view = document.id to "PAGES") }
            else -> _state.update { it.copy(busy = false, locked = null, document = document, size = documents.pdf(document.id).length()) }
        }
    }

    private suspend fun remember(d: PreparedDocument) = recents.save(RecentEntity(d.id, d.title, d.kind.name, d.pageCount, System.currentTimeMillis()))

    // ---- Tools ----

    /** Makes the file as small as [goal] bytes, or as small as it gets without any loss when there is no goal. */
    fun shrink(goal: Long?, pictures: Boolean) = work { document, source ->
        var result: Squeezed? = null
        val small = documents.create(name(document, "small"), DocumentKind.PDF, own = true) { out -> withContext(Dispatchers.Default) { result = PdfSqueeze.run(source, out, goal, pictures) { p -> progress(p) } } }
        val r = checkNotNull(result)
        Made(small.title, listOf(documents.pdf(small.id)), FileChoice.PDF, small, r.before, r.reached, r.way == SqueezeWay.TIDIED || r.way == SqueezeWay.SAME, r.way == SqueezeWay.PAGES, r.dpi, pictures)
    }

    fun split(way: SplitWay, every: Int, ranges: String, most: Long) = work { document, source ->
        val count = document.pageCount
        val groups = withContext(Dispatchers.IO) {
            when (way) {
                SplitWay.EACH -> (0 until count).map { listOf(it) }
                SplitWay.EVERY -> (0 until count).chunked(every.coerceAtLeast(1))
                SplitWay.RANGES -> ranges.split(',', ';').filter { it.isNotBlank() }.map { part -> (PageRange.parse(part, count) as? PageRangeResult.Valid)?.pages ?: throw PrintException(PrintError.InvalidPageRange(part)) }
                SplitWay.SIZE -> PdfPagesTool.groupsBySize(source, most) { progress(it * 0.7f) }
            }
        }
        if (groups.isEmpty()) throw PrintException(PrintError.InvalidPageRange(ranges))
        val folder = checkNotNull(outbox.target("part.pdf").parentFile)
        val files = withContext(Dispatchers.IO) { PdfPagesTool.split(source, groups, folder, base(document)) { progress(0.7f + it * 0.3f) } }
        Made(base(document), files, FileChoice.PDF, before = source.length())
    }

    /** [looks] keeps the exact look and gives up that the text can be changed. */
    fun convert(choice: FileChoice, looks: Boolean) = work { document, source ->
        val name = base(document)
        if (choice == FileChoice.JPG || choice == FileChoice.PNG) return@work Made(name, pictures(source, document, choice, name), choice)
        val out = outbox.target("$name.${choice.extension}")
        withContext(Dispatchers.Default) {
            if (looks && (choice == FileChoice.WORD || choice == FileChoice.SLIDES)) {
                val pages = pagePictures(source)
                if (choice == FileChoice.WORD) OfficeWriter.docx(pages, out) else OfficeWriter.pptx(pages, out)
            } else {
                val text = texts(source)
                when (choice) {
                    FileChoice.WORD -> OfficeWriter.docx(text, out)
                    FileChoice.EXCEL -> OfficeWriter.xlsx(text, out)
                    FileChoice.SLIDES -> OfficeWriter.pptx(text, out)
                    FileChoice.RTF -> OfficeWriter.rtf(text, out)
                    else -> out.writeText(OfficeWriter.text(text))
                }
            }
        }
        Made(name, listOf(out), choice)
    }

    /** The letters of every page. Pages that are only pictures are read with the eyes of the app. */
    private suspend fun texts(source: File): List<PageText> {
        val plain = PdfText.read(source)
        if (plain.none { it.isEmpty }) return plain
        return PdfPages.open(source).use { pages ->
            pages.sizes.mapIndexed { i, size ->
                progress(i / pages.sizes.size.toFloat())
                plain.getOrNull(i)?.takeIf { !it.isEmpty } ?: SheetRenderer.preview(pages, PdfOutput.wholePage(i, size), READ_WIDTH, PreviewLook.Color).let { b -> TextEyes.read(b, size.width).also { b.recycle() } }
            }
        }
    }

    private fun pagePictures(source: File): List<PagePicture> = PdfPages.open(source).use { pages ->
        pages.sizes.mapIndexed { i, size ->
            progress(i / pages.sizes.size.toFloat())
            val b = SheetRenderer.preview(pages, PdfOutput.wholePage(i, size), (size.width / 72 * LOOK_DPI).toInt().coerceIn(400, MOST_WIDE), PreviewLook.Color)
            PagePicture(ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray(), size.width, size.height).also { b.recycle() }
        }
    }

    private suspend fun pictures(source: File, document: PreparedDocument, choice: FileChoice, name: String): List<File> = withContext(Dispatchers.Default) {
        val folder = checkNotNull(outbox.target("page.${choice.extension}").parentFile)
        PdfPages.open(source).use { pages ->
            pages.sizes.mapIndexed { i, size ->
                progress(i / pages.sizes.size.toFloat())
                val b = SheetRenderer.preview(pages, PdfOutput.wholePage(i, size), (size.width / 72 * PICTURE_DPI).toInt().coerceIn(400, MOST_WIDE), PreviewLook.Color)
                val file = File(folder, if (document.pageCount == 1) "$name.${choice.extension}" else "$name ${i + 1}.${choice.extension}")
                file.outputStream().use { b.compress(if (choice == FileChoice.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 94, it) }
                b.recycle()
                file
            }
        }
    }

    /** Lays invisible letters over scanned pages, so that they can be searched and copied. */
    fun read() = work { document, source ->
        val done = documents.create(name(document, "searchable"), DocumentKind.PDF, own = true) { out ->
            withContext(Dispatchers.Default) {
                val plain = PdfText.read(source)
                PDDocument.load(source).use { pdf ->
                    PdfPages.open(source).use { pages ->
                        pages.sizes.forEachIndexed { i, size ->
                            progress(i / pages.sizes.size.toFloat())
                            if (plain.getOrNull(i)?.isEmpty != false && pdf.getPage(i).rotation % 360 == 0) {
                                val b = SheetRenderer.preview(pages, PdfOutput.wholePage(i, size), READ_WIDTH, PreviewLook.Color)
                                TextEyes.hide(pdf, pdf.getPage(i), TextEyes.read(b, size.width))
                                b.recycle()
                            }
                        }
                    }
                    pdf.save(out)
                }
            }
        }
        remember(done)
        Made(done.title, listOf(documents.pdf(done.id)), FileChoice.PDF, done)
    }

    fun lock(password: String) = work { document, source ->
        val out = outbox.target("${base(document)}.pdf")
        withContext(Dispatchers.IO) { PdfPagesTool.protect(source, password, out) }
        Made(base(document), listOf(out), FileChoice.PDF)
    }

    fun turn(degrees: Int) = change("turned") { d, source, out -> PdfOutput.extract(source, (0 until d.pageCount).toList(), degrees, out) }
    fun stamp(text: String) = change("stamped") { _, source, out -> PdfOutput.watermark(source, text, out) }
    fun number() = change("numbered") { _, source, out -> PdfOutput.pageNumbers(source, out) }

    private fun change(suffix: String, action: (PreparedDocument, File, File) -> Unit) = work { document, source ->
        val done = documents.create(name(document, suffix), DocumentKind.PDF, own = true) { out -> withContext(Dispatchers.IO) { action(document, source, out) } }
        remember(done)
        Made(done.title, listOf(documents.pdf(done.id)), FileChoice.PDF, done)
    }

    private fun base(d: PreparedDocument) = DesignStore.safe(d.title.substringBeforeLast('.'))
    private fun name(d: PreparedDocument, suffix: String) = "${base(d)} ($suffix)"
    private fun progress(value: Float) = _state.update { it.copy(progress = value) }

    private fun work(block: suspend (PreparedDocument, File) -> Made) {
        val document = _state.value.document ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null, progress = 0f) }
        viewModelScope.launch {
            try {
                val made = explained { block(document, documents.pdf(document.id)) }
                _state.update { it.copy(busy = false, made = made) }
            } catch (e: PrintException) {
                // The private copy has a name of its own. The message uses the one that the user knows.
                _state.update { it.copy(busy = false, error = if (e.error is PrintError.CorruptFile) PrintError.CorruptFile(document.title) else e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(busy = false, error = e.asFileError()) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    /** The finished files for the sheet that saves and sends. */
    fun parcel(made: Made): Parcel = Parcel(made.title, listOf(made.choice)) { _, target -> made.files.map { f -> target(if (made.document != null) "${DesignStore.safe(made.title.substringBeforeLast('.'))}.pdf" else f.name).also { f.copyTo(it, overwrite = true) } } }

    private companion object {
        const val READ_WIDTH = 1800
        const val LOOK_DPI = 170f
        const val PICTURE_DPI = 250f
        const val MOST_WIDE = 4000
    }
}
