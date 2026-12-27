package app.printnest.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import app.printnest.convert.office.CsvConverter
import app.printnest.convert.office.DocxConverter
import app.printnest.convert.office.HtmlDocument
import app.printnest.convert.office.LayoutNotice
import app.printnest.convert.office.MarkdownConverter
import app.printnest.convert.office.OfficeFormatException
import app.printnest.convert.office.PageMargins
import app.printnest.convert.office.PptxConverter
import app.printnest.convert.office.RtfConverter
import app.printnest.convert.office.TextDecoder
import app.printnest.convert.office.XlsxConverter
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.model.isStorageFull
import app.printnest.core.model.shielded
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class DocumentKind { PDF, PHOTO, TEXT, OFFICE, WEB, SCAN, CREATED }

/** A file that is ready to preview and print. Whatever it was before, it is a PDF now. */
data class PreparedDocument(
    val id: String,
    val title: String,
    val kind: DocumentKind,
    val pageCount: Int,
    val notices: Set<LayoutNotice> = emptySet(),
)

/**
 * Copies a file of another app into [target]. This happens at once, because Android can take the access back at any time.
 * Throws a [PrintException] when the other app does not hand the file over.
 */
fun Context.takeCopy(uri: Uri, target: File) {
    try {
        shielded({ IOException(it) }) {
            val input = contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
            input.use { from -> target.outputStream().use { from.copyTo(it) } }
        }
    } catch (e: IOException) {
        target.delete()
        throw PrintException(if (e.isStorageFull) PrintError.StorageFull else PrintError.NotHandedOver, e)
    }
}

/** The private copies have names of their own, which mean nothing to anybody. Messages use the [name] that the user knows. */
private inline fun <T> naming(name: String, block: () -> T): T = try {
    block()
} catch (e: PrintException) {
    throw if (e.error is PrintError.CorruptFile) PrintException(PrintError.CorruptFile(name), e) else e
}

/** Private copies of everything the user opens. Old ones are cleared so the cache stays small. */
@Singleton
class DocumentStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val root: File get() = File(context.cacheDir, "documents").apply { mkdirs() }

    fun folder(id: String): File {
        require(id.all { it.isLetterOrDigit() || it == '-' }) { "Bad document id" }
        return File(root, id)
    }

    fun pdf(id: String): File = File(folder(id), "document.pdf")

    /** The photos that a document was made from, in their order. Empty for every other kind of document. */
    fun photos(id: String): List<File> = if (load(id)?.kind == DocumentKind.PHOTO) folder(id).listFiles { f -> f.name.startsWith(SOURCE) }.orEmpty().sortedBy { it.name.removePrefix(SOURCE).toIntOrNull() ?: 0 } else emptyList()

    fun newFolder(): File = folder(UUID.randomUUID().toString()).apply { mkdirs() }

    /**
     * Runs [write] to create the PDF, checks that it opens, and records it.
     * [own] means that the app makes it out of something that has opened before, so a failure is not the fault of the user's file.
     * A [folder] that is handed over can hold something that is still needed, for example a locked file and another try at its password.
     */
    suspend fun create(
        title: String, kind: DocumentKind, notices: Set<LayoutNotice> = emptySet(), folder: File? = null, own: Boolean = kind == DocumentKind.CREATED, write: suspend (File) -> Unit,
    ): PreparedDocument =
        withContext(Dispatchers.IO) {
            val place = folder ?: newFolder()
            val file = File(place, "document.pdf")
            var made = false
            try {
                shielded({ unmade(title, own, it) }) {
                    write(file)
                    val pages = naming(title) { PdfPages.open(file).use { it.count } }
                    if (pages == 0) throw PrintException(PrintError.CorruptFile(title))
                    PreparedDocument(place.name, title.ifBlank { "Document" }, kind, pages, notices).also { save(it) }
                }.also { made = true }
            } catch (e: IOException) {
                place.deleteRecursively()
                throw PrintException(e.asFileError(), e)
            } finally {
                // Nothing stays behind of a document that was stopped or refused.
                if (!made && folder == null) place.deleteRecursively()
            }
        }

    private fun unmade(title: String, own: Boolean, cause: Throwable): PrintException {
        Log.w("PrintNest", "A document could not be made", cause)
        return PrintException(if (own) PrintError.Unexpected(cause.message.orEmpty()) else PrintError.CorruptFile(title), cause)
    }

    private fun save(d: PreparedDocument) {
        val json = JSONObject().put("title", d.title).put("kind", d.kind.name).put("pages", d.pageCount).put("notices", JSONArray(d.notices.map { it.name }))
        File(folder(d.id), "meta.json").writeText(json.toString())
    }

    fun load(id: String): PreparedDocument? = try {
        val json = JSONObject(File(folder(id), "meta.json").readText())
        val names = json.getJSONArray("notices")
        PreparedDocument(
            id, json.getString("title"), DocumentKind.valueOf(json.getString("kind")), json.getInt("pages"),
            (0 until names.length()).mapNotNull { i -> LayoutNotice.entries.firstOrNull { it.name == names.getString(i) } }.toSet(),
        )
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Removes old copies that no unfinished job needs: those of last month, and the oldest ones when they take up too much room. */
    fun clean(keep: Set<String>) {
        val limit = System.currentTimeMillis() - KEEP_DAYS * 86_400_000L
        var room = KEEP_BYTES
        for (folder in root.listFiles().orEmpty().sortedByDescending { it.lastModified() }) {
            room -= folder.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
            if (folder.name !in keep && (folder.lastModified() < limit || room < 0)) folder.deleteRecursively()
        }
    }

    /** A small picture of the first page. It is made once and kept next to the document. */
    suspend fun thumb(id: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(folder(id), "thumb.jpg")
        if (file.exists()) return@withContext BitmapFactory.decodeFile(file.path)
        val source = pdf(id)
        if (!source.exists()) return@withContext null
        try {
            PdfPages.open(source).use { pages -> SheetRenderer.preview(pages, PdfOutput.wholePage(0, pages.sizes[0]), THUMB_PX, PreviewLook.Color) }.also { ImageTools.saveJpeg(it, file, 80) }
        } catch (_: IOException) {
            // The list shows an icon instead.
            null
        } catch (_: PrintException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    fun sizeBytes(): Long = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    fun clearAll(keep: Set<String>) = root.listFiles().orEmpty().filter { it.name !in keep }.forEach { it.deleteRecursively() }

    companion object {
        private const val KEEP_DAYS = 30
        private const val KEEP_BYTES = 700L * 1024 * 1024
        private const val THUMB_PX = 260
        internal const val SOURCE = "source-"
    }
}

/** Photos on their way from a picker or another app to the photo page. They are handed over once. */
@Singleton
class PhotoInbox @Inject constructor() {
    private var waiting: List<Uri> = emptyList()

    @Synchronized fun put(photos: List<Uri>) {
        waiting = photos
    }

    @Synchronized fun take(): List<Uri> = waiting.also { waiting = emptyList() }
}

sealed interface ImportResult {
    data class Ready(val document: PreparedDocument) : ImportResult

    /** The PDF is locked. Call [DocumentImporter.unlock] with the password. */
    data class Locked(val folderId: String, val title: String) : ImportResult

    /** An old Office format that another app has to open. */
    data class HandOff(val uri: Uri, val name: String, val mime: String) : ImportResult
    data class Failed(val error: PrintError) : ImportResult
}

/** Turns files from other apps into [PreparedDocument]s. Files are copied at once, because access can be withdrawn. */
@Singleton
class DocumentImporter @Inject constructor(@ApplicationContext private val context: Context, private val store: DocumentStore) {

    private class Copied(val file: File, val name: String, val mime: String?, val kind: FileKind)

    /** True when all of them are photos, so they can go on photo pages together. */
    fun arePhotos(uris: List<Uri>): Boolean = uris.isNotEmpty() && uris.all { uri ->
        // Files that the app reads by itself have no type, only a name.
        context.contentResolver.getType(uri)?.startsWith("image/") ?: (uri.scheme == "file" && FileKind.guess(uri.lastPathSegment.orEmpty(), "") == FileKind.IMAGE)
    }

    suspend fun import(uris: List<Uri>): ImportResult {
        val folder = withContext(Dispatchers.IO) { store.newFolder() }
        return try {
            val files = withContext(Dispatchers.IO) { uris.mapIndexed { i, uri -> copy(uri, folder, i) } }
            val old = files.indexOfFirst { it.kind == FileKind.OLD_OFFICE }
            if (old >= 0) return ImportResult.HandOff(uris[old], files[old].name, files[old].mime ?: "application/octet-stream")
            files.firstOrNull { it.kind == FileKind.UNKNOWN }?.let { throw PrintException(PrintError.UnsupportedFile(it.name)) }
            val title = if (files.size == 1) files[0].name else "${files[0].name} and ${files.size - 1} more"
            val notices = LinkedHashSet<LayoutNotice>()
            val kind = kindOf(files.map { it.kind })
            val document = store.create(title, kind, notices, folder) { out ->
                if (files.all { it.kind == FileKind.IMAGE }) images(files, out) else convertAll(files, folder, out, notices)
            }
            ImportResult.Ready(document.copy(notices = notices))
        } catch (e: PrintException) {
            if (e.error == PrintError.PasswordNeeded && uris.size == 1) ImportResult.Locked(folder.name, displayName(uris[0])) else failed(folder, e.error)
        } catch (e: IOException) {
            failed(folder, e.asFileError())
        } catch (_: OutOfMemoryError) {
            failed(folder, PrintError.NotEnoughMemory)
        } catch (_: TimeoutCancellationException) {
            failed(folder, PrintError.Unexpected("The file took too long to prepare."))
        }
    }

    private suspend fun failed(folder: File, error: PrintError): ImportResult {
        withContext(Dispatchers.IO) { folder.deleteRecursively() }
        return ImportResult.Failed(error)
    }

    suspend fun unlock(locked: ImportResult.Locked, password: String): ImportResult = try {
        val folder = store.folder(locked.folderId)
        val source = File(folder, "${DocumentStore.SOURCE}0")
        ImportResult.Ready(store.create(locked.title, DocumentKind.PDF, folder = folder) { PdfOutput.unlock(source, password, it) })
    } catch (e: PrintException) {
        ImportResult.Failed(e.error)
    }

    private suspend fun convertAll(files: List<Copied>, folder: File, out: File, notices: MutableSet<LayoutNotice>) {
        val parts = files.mapIndexed { i, f ->
            currentCoroutineContext().ensureActive()
            val part = if (files.size == 1) out else File(folder, "part-$i.pdf")
            convert(f, part)?.let { notices += it.notices }
            part
        }
        if (parts.size > 1) {
            PdfOutput.merge(parts, out)
            parts.forEach { it.delete() }
        }
    }

    private suspend fun convert(f: Copied, out: File): HtmlDocument? {
        val html: HtmlDocument? = try {
            when (f.kind) {
                FileKind.PDF -> { naming(f.name) { PdfOutput.prepare(f.file, out) }; null }
                FileKind.IMAGE -> { images(listOf(f), out); null }
                FileKind.TEXT -> { CanvasPdf.write(TextPages.layout(text(f.file), TextStyle(monospace = f.name.substringAfterLast('.') in CODE)), out); null }
                FileKind.CSV -> CsvConverter.convert(text(f.file))
                FileKind.MARKDOWN -> MarkdownConverter.convert(text(f.file))
                FileKind.HTML -> HtmlDocument(text(f.file), 210f, 297f, emptySet(), PageMargins.all(12f))
                FileKind.DOCX -> DocxConverter.convert(f.file)
                FileKind.XLSX -> XlsxConverter.convert(f.file)
                FileKind.PPTX -> PptxConverter.convert(f.file)
                FileKind.RTF -> RtfConverter.convert(f.file.readBytes())
                FileKind.OLD_OFFICE, FileKind.UNKNOWN -> throw PrintException(PrintError.UnsupportedFile(f.name))
            }
        } catch (e: OfficeFormatException) {
            throw PrintException(PrintError.CorruptFile(f.name), e)
        }
        if (html != null) WebPdf.fromHtml(context, html, out)
        return html
    }

    private fun images(files: List<Copied>, out: File) {
        PdfOutput.fromImages(files.asSequence().map { f -> naming(f.name) { ImageTools.decode(f.file, ImageTools.PRINT_PIXELS) } }, out)
    }

    private fun text(file: File): String {
        if (file.length() > MAX_TEXT) throw PrintException(PrintError.Unexpected("This text file is larger than 10 MB."))
        return TextDecoder.decode(file.readBytes()).text
    }

    private fun copy(uri: Uri, folder: File, index: Int): Copied {
        val file = File(folder, "${DocumentStore.SOURCE}$index")
        context.takeCopy(uri, file)
        val head = ByteArray(8192)
        val read = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
        val name = displayName(uri)
        val mime = context.contentResolver.getType(uri)
        // The names inside a zip can start after the first block, so Office files get a second look at the end.
        val tail = if (read > 1 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) tail(file) else ByteArray(0)
        return Copied(file, name, mime, FileKind.detect(name, mime, if (tail.isEmpty()) head.copyOf(read) else byteArrayOf(0x50, 0x4B, 3, 4) + tail))
    }

    private fun tail(file: File): ByteArray = try {
        java.util.zip.ZipFile(file).use { zip ->
            zip.entries().asSequence().map { it.name }.filter { it.startsWith("word/") || it.startsWith("xl/") || it.startsWith("ppt/") }.take(3).joinToString(" ").toByteArray()
        }
    } catch (_: IOException) {
        // Half a download. The name of the file still tells its type, and its converter then says that it is damaged.
        ByteArray(0)
    }

    private fun displayName(uri: Uri): String {
        val told = try {
            shielded({ IOException(it) }) {
                if (uri.scheme != "content") return@shielded null
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null }
            }
        } catch (_: IOException) {
            // The other app keeps the name to itself, so the address has to do.
            null
        }
        return told ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Document"
    }

    private fun kindOf(kinds: List<FileKind>): DocumentKind = when {
        kinds.all { it == FileKind.IMAGE } -> DocumentKind.PHOTO
        kinds.all { it == FileKind.PDF } -> DocumentKind.PDF
        kinds.any { it in setOf(FileKind.DOCX, FileKind.XLSX, FileKind.PPTX, FileKind.RTF) } -> DocumentKind.OFFICE
        kinds.any { it == FileKind.HTML } -> DocumentKind.WEB
        else -> DocumentKind.TEXT
    }

    private companion object {
        const val MAX_TEXT = 10L * 1024 * 1024
        val CODE = setOf("log", "json", "xml", "kt", "java", "py", "js", "css", "c", "cpp", "h", "ini", "yaml", "yml")
    }
}
