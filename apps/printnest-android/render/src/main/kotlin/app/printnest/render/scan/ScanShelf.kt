package app.printnest.render.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.SizePt
import app.printnest.core.model.Tuning
import app.printnest.core.model.asFileError
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.MarkCodec
import app.printnest.render.PageMark
import app.printnest.render.PdfMarks
import app.printnest.render.PdfOutput
import app.printnest.render.PreparedDocument
import app.printnest.render.Quad
import app.printnest.render.design.DesignStore
import app.printnest.render.share.Signs
import app.printnest.render.takeCopy
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One scanned page. The picture itself stays as the camera or the scanner made it, and everything else is added when it
 * is shown. [dpi] is known for pages from the glass only, so those keep their real size. A [card] is as large as a bank card.
 */
data class ScanPage(
    val id: String, val file: String, val quad: Quad = Quad.FULL, val look: PageLook = PageLook.ORIGINAL, val tuning: Tuning = Tuning(), val turns: Int = 0,
    val marks: List<PageMark> = emptyList(), val dpi: Int = 0, val card: Boolean = false,
) {
    /** Nothing was changed, so the picture of the scanner can go into the PDF as it is, without any loss. */
    val isUntouched: Boolean get() = dpi > 0 && quad == Quad.FULL && look == PageLook.ORIGINAL && tuning.isNeutral && turns % 4 == 0 && marks.isEmpty()
}

/** The paper that pages are put on. */
enum class ScanPaper(val label: String) { A4("A4"), SAME("Same size as the page"), LETTER("Letter") }

data class ScanPile(val pages: List<ScanPage> = emptyList(), val paper: ScanPaper = ScanPaper.A4, val cardsTogether: Boolean = true, val name: String = "") {
    /** Cards that follow each other share a sheet, for example the front and the back of one card. */
    val sheets: List<List<ScanPage>>
        get() {
            val out = ArrayList<MutableList<ScanPage>>()
            for (page in pages) {
                val last = out.lastOrNull()
                if (cardsTogether && page.card && last != null && last.size < 2 && last[0].card) last += page else out += mutableListOf(page)
            }
            return out
        }
}

/** Keeps the pages of the current scan on the phone, so nothing is lost when Android closes the app in the background. */
@Singleton
class ScanShelf @Inject constructor(@ApplicationContext private val context: Context, private val documents: DocumentStore, designs: DesignStore, val signs: Signs) {
    private val folder = File(context.filesDir, "scan")
    private val index = File(folder, "pages.json")
    private val door = Mutex()
    private val _pile = MutableStateFlow<ScanPile?>(null)
    val marks = PdfMarks(designs.typefaces, signs::load)

    /** Null until the pages of the last time have been read. */
    val pile: StateFlow<ScanPile?> = _pile.asStateFlow()

    suspend fun open(): ScanPile = door.withLock { _pile.value ?: withContext(Dispatchers.IO) { read() }.also { _pile.value = it } }

    suspend fun change(edit: (ScanPile) -> ScanPile) {
        open()
        door.withLock {
            val next = edit(_pile.value ?: ScanPile())
            _pile.value = next
            withContext(Dispatchers.IO) { write(next) }
        }
    }

    suspend fun changePage(id: String, edit: (ScanPage) -> ScanPage) = change { p -> p.copy(pages = p.pages.map { if (it.id == id) edit(it) else it }) }

    /** Cuts or turns a page. What was written on it stays on the same place of the paper. */
    suspend fun reshape(id: String, edit: (ScanPage) -> ScanPage) {
        val page = open().pages.firstOrNull { it.id == id } ?: return
        val picture = if (page.marks.isEmpty()) null else withContext(Dispatchers.IO) { ImageTools.decode(file(page), SMALL_PIXELS) }
        changePage(id) { old ->
            val next = edit(old)
            if (picture == null) next else {
                val from = PageView(old.quad, old.turns, picture.width, picture.height)
                val to = PageView(next.quad, next.turns, picture.width, picture.height)
                next.copy(marks = old.marks.map { it.carried(from, to) })
            }
        }
        picture?.recycle()
    }

    /** Starts again with nothing. */
    suspend fun clear() {
        change { ScanPile(paper = it.paper) }
        withContext(Dispatchers.IO) { folder.listFiles().orEmpty().filter { it != index }.forEach { it.delete() } }
    }

    /** A place for a new picture. */
    fun newFile(): File {
        folder.mkdirs()
        return File(folder, "${UUID.randomUUID()}.jpg")
    }

    fun file(page: ScanPage): File = File(folder, page.file)

    /** Copies pictures of other apps. */
    suspend fun bring(uris: List<Uri>): List<File> = withContext(Dispatchers.IO) { uris.map { uri -> newFile().also { context.takeCopy(uri, it); ImageTools.usual(it) } } }

    /** Looks for the paper in new pictures and puts them at the end of the pile, or in place of the page [instead]. Returns the new pages. */
    suspend fun add(files: List<File>, look: PageLook, findEdges: Boolean, card: Boolean = false, dpi: Int = 0, instead: String? = null): List<ScanPage> {
        val pages = withContext(Dispatchers.Default) {
            files.map { file ->
                val quad = if (findEdges) ImageTools.decode(file, FIND_PIXELS).let { b -> ImageTools.findPage(b).also { b.recycle() } } else null
                ScanPage(UUID.randomUUID().toString(), file.name, quad ?: Quad.FULL, look, dpi = dpi, card = card)
            }
        }
        change { p ->
            val at = p.pages.indexOfFirst { it.id == instead }
            if (at < 0) p.copy(pages = p.pages + pages) else p.copy(pages = p.pages.subList(0, at) + pages + p.pages.subList(at + 1, p.pages.size))
        }
        return pages
    }

    // ---- Pictures of the pages ----

    /** The page as it will be printed, with at most [pixels] pixels. */
    fun develop(page: ScanPage, pixels: Int): Bitmap {
        val source = ImageTools.decode(file(page), pixels)
        val flat = if (page.quad == Quad.FULL) source else ImageTools.straighten(source, page.quad).also { source.recycle() }
        val turned = ImageTools.apply(flat, ImageEdit(quarterTurns = page.turns))
        val out = ImageTools.treat(turned, page.look, page.tuning)
        if (page.marks.isEmpty()) return out
        val drawable = if (out.isMutable) out else out.copy(Bitmap.Config.ARGB_8888, true).also { out.recycle() }
        marks.draw(Canvas(drawable), page.marks, markPage(drawable), drawable.width / MARK_WIDTH)
        return drawable
    }

    // ---- Results ----

    /** A page the way it looks now, as a file of its own for another part of the app. It lies in the cache and is taken from there. */
    suspend fun flat(page: ScanPage): File = withContext(Dispatchers.Default) {
        val picture = develop(page, ImageTools.PRINT_PIXELS)
        File(context.cacheDir, "page-${UUID.randomUUID()}.jpg").also { ImageTools.saveJpeg(picture, it, 96); picture.recycle() }
    }

    /** All pages as a PDF that can be printed, shared and found again. */
    suspend fun document(title: String): PreparedDocument {
        val pile = open()
        return documents.create(title, DocumentKind.SCAN) { out ->
            withContext(Dispatchers.Default) {
                PDDocument(MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(out.parentFile)).use { pdf ->
                    for (sheet in pile.sheets) addSheet(pdf, sheet, pile.paper)
                    pdf.save(out)
                }
            }
        }
    }

    fun pdfOf(document: PreparedDocument): File = documents.pdf(document.id)

    private fun addSheet(pdf: PDDocument, sheet: List<ScanPage>, paper: ScanPaper) {
        val first = sheet[0]
        if (first.card) return PdfOutput.addPicturePage(pdf, jpeg(cards(sheet)), A4)
        if (first.isUntouched) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file(first).path, bounds)
            if (bounds.outWidth > 0) return place(pdf, file(first).readBytes(), bounds.outWidth * 72f / first.dpi, bounds.outHeight * 72f / first.dpi, paper, real = true)
        }
        val picture = develop(first, ImageTools.PRINT_PIXELS)
        val w = picture.width.toFloat()
        val h = picture.height.toFloat()
        val dots = if (first.dpi > 0 && first.quad == Quad.FULL) w / (real(first) * 72f) else 0f
        place(pdf, jpeg(picture), if (dots > 0) w / dots else w, if (dots > 0) h / dots else h, paper, real = dots > 0)
    }

    /** The width of a page from the glass in inches, after it was turned. */
    private fun real(page: ScanPage): Float {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file(page).path, bounds)
        return (if (page.turns % 2 == 0) bounds.outWidth else bounds.outHeight) / page.dpi.toFloat()
    }

    /** Puts a picture on the paper. A picture whose [real] size is known keeps it, others fill the paper as far as they can. */
    private fun place(pdf: PDDocument, jpeg: ByteArray, w: Float, h: Float, paper: ScanPaper, real: Boolean) {
        val upright = h >= w
        val sheet = when (paper) {
            ScanPaper.A4 -> A4
            ScanPaper.LETTER -> SizePt(612f, 792f)
            ScanPaper.SAME -> if (real) SizePt(w, h) else SizePt(A4.width, A4.width * h / w)
        }.let { if (paper == ScanPaper.SAME || upright) it else SizePt(it.height, it.width) }
        val scale = if (real && w <= sheet.width * 1.03f && h <= sheet.height * 1.03f) 1f else min(sheet.width / w, sheet.height / h)
        // A page that has nearly the shape of the paper fills it completely. A white hair line at the edge helps nobody.
        val nearly = !real && abs(w / h - sheet.width / sheet.height) < NEARLY
        PdfOutput.addPicturePage(pdf, jpeg, sheet, if (nearly) RectF(0f, 0f, sheet.width, sheet.height) else middle(sheet, w * scale, h * scale))
    }

    private fun middle(sheet: SizePt, w: Float, h: Float) = RectF((sheet.width - w) / 2, (sheet.height - h) / 2, (sheet.width + w) / 2, (sheet.height + h) / 2)

    /** One or two cards in their real size on A4, below each other as copy shops do it. */
    private fun cards(sheet: List<ScanPage>): Bitmap {
        val out = Bitmap.createBitmap((210 * CARD_DOTS).toInt(), (297 * CARD_DOTS).toInt(), Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.WHITE)
        val canvas = Canvas(out)
        sheet.forEachIndexed { i, page ->
            val picture = develop(page, CARD_PIXELS)
            val wide = picture.width >= picture.height
            val w = if (wide) CARD_LONG else CARD_SHORT
            val h = min(w * picture.height / picture.width, if (wide) 60f else 92f)
            val top = 32f + i * (if (wide) 70f else 104f)
            ImageTools.drawInto(canvas, picture, RectF((105 - w / 2) * CARD_DOTS, top * CARD_DOTS, (105 + w / 2) * CARD_DOTS, (top + h) * CARD_DOTS), fill = false)
            picture.recycle()
        }
        return out
    }

    private fun jpeg(picture: Bitmap): ByteArray = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray().also { picture.recycle() }

    /** Every page as a picture file. Pages from the glass that were not changed keep every dot. */
    suspend fun pictures(format: Bitmap.CompressFormat, extension: String, target: (String) -> File): List<File> = withContext(Dispatchers.Default) {
        val pile = open()
        val name = pile.name.ifBlank { "Scan" }
        try {
            pile.pages.mapIndexed { i, page ->
                val out = target(if (pile.pages.size == 1) "$name.$extension" else "$name ${i + 1}.$extension")
                if (page.isUntouched && format == Bitmap.CompressFormat.JPEG) file(page).copyTo(out, overwrite = true) else {
                    val picture = develop(page, ImageTools.PRINT_PIXELS)
                    out.outputStream().use { picture.compress(format, QUALITY, it) }
                    picture.recycle()
                }
                out
            }
        } catch (e: IOException) {
            throw PrintException(e.asFileError(), e)
        } catch (e: OutOfMemoryError) {
            throw PrintException(PrintError.NotEnoughMemory, e)
        }
    }

    // ---- The file ----

    private fun read(): ScanPile {
        val bag = try {
            if (index.exists()) Bag.of(index.readText()) else null
        } catch (_: IOException) {
            // Without the list the pile starts empty.
            null
        } ?: return ScanPile()
        val pages = bag.bags("pages").filter { File(folder, it.text("file")).length() > 0 }.map { b ->
            val xs = b.list("xs").mapNotNull { (it as? Number)?.toFloat() }
            val ys = b.list("ys").mapNotNull { (it as? Number)?.toFloat() }
            ScanPage(
                b.text("id"), b.text("file"), if (xs.size == 4 && ys.size == 4) Quad(xs, ys) else Quad.FULL, b.choice("look", PageLook.ORIGINAL), Tuning(b.num("brightness"), b.num("contrast"), b.num("warmth"), b.num("color")),
                b.int("turns"), b.bags("marks").mapNotNull { MarkCodec.read(it) }, b.int("dpi"), b.flag("card"),
            )
        }
        return ScanPile(pages, bag.choice("paper", ScanPaper.A4), bag.flag("cards", true), bag.text("name"))
    }

    private fun write(p: ScanPile) {
        folder.mkdirs()
        val text = Json.write(
            mapOf(
                "paper" to p.paper.name, "cards" to p.cardsTogether, "name" to p.name,
                "pages" to p.pages.map {
                    mapOf(
                        "id" to it.id, "file" to it.file, "xs" to it.quad.xs, "ys" to it.quad.ys, "look" to it.look.name, "turns" to it.turns, "dpi" to it.dpi, "card" to it.card, "marks" to it.marks.map { m -> MarkCodec.write(m) },
                        "brightness" to it.tuning.brightness, "contrast" to it.tuning.contrast, "warmth" to it.tuning.warmth, "color" to it.tuning.color,
                    )
                },
            ),
        )
        val fresh = File(folder, "pages.new")
        try {
            fresh.writeText(text)
            fresh.renameTo(index)
        } catch (_: IOException) {
            // The phone is full. The pages stay on the screen, and the next change tries again.
            fresh.delete()
        }
    }

    companion object {
        /** Marks are measured on a page of this width, whatever the size of the picture is. */
        const val MARK_WIDTH = 595f

        fun markPage(picture: Bitmap) = SizePt(MARK_WIDTH, MARK_WIDTH * picture.height / max(picture.width, 1))

        private val A4 = SizePt(595.28f, 841.89f)
        private const val FIND_PIXELS = 1_000_000
        private const val SMALL_PIXELS = 100_000
        private const val CARD_PIXELS = 3_000_000
        private const val CARD_DOTS = 300f / 25.4f
        private const val CARD_LONG = 85.6f
        private const val CARD_SHORT = 54f
        private const val QUALITY = 93
        private const val NEARLY = 0.045f
        private const val HEAP = 48L * 1024 * 1024
    }
}
