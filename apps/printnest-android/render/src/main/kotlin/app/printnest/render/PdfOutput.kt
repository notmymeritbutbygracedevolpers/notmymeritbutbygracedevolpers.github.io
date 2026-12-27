package app.printnest.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import app.printnest.core.model.Affine
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.SheetSide
import app.printnest.core.model.SizePt
import app.printnest.core.model.asPdfError
import app.printnest.core.model.shielded
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSNull
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.abs

/** Everything that writes PDF files. Text and lines from the source stay sharp because pages are embedded, not redrawn. */
object PdfOutput {
    fun init(context: Context) = PDFBoxResourceLoader.init(context.applicationContext)

    private fun load(file: File, password: String = "", scratch: File? = file.parentFile): PDDocument =
        PDDocument.load(file, password, MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(scratch))

    /** The PDF library answers some damaged files, such as half a download, with unchecked errors. Here they count as unreadable files, like all others. */
    private inline fun <T> reading(block: () -> T): T = try {
        shielded({ IOException("The PDF is damaged", it) }, block)
    } catch (e: StackOverflowError) {
        throw IOException("The PDF is damaged", e)
    }

    /** Lays [sides] out as a new PDF. A null side becomes an empty page. */
    fun compose(source: File, sides: List<SheetSide?>, out: File) = reading {
        load(source).use { input ->
            PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { output ->
                val layers = LayerUtility(output)
                val forms = HashMap<Int, PDFormXObject>()
                val blank = sides.firstNotNullOfOrNull { it?.size } ?: return@reading
                for (side in sides) {
                    val size = side?.size ?: blank
                    val page = PDPage(PDRectangle(size.width, size.height))
                    output.addPage(page)
                    if (side == null) continue
                    PDPageContentStream(output, page).use { content ->
                        for (p in side.placements) {
                            val form = forms.getOrPut(p.pageIndex) { layers.importPageAsForm(input, p.pageIndex) }
                            place(content, form, input.getPage(p.pageIndex), p.transform, size.height, p.clip.left, p.clip.top, p.clip.width, p.clip.height)
                        }
                        content.setStrokingColor(0.3f)
                        content.setLineWidth(0.7f)
                        side.cellBorders.forEach { content.addRect(it.left, size.height - it.bottom, it.width, it.height) }
                        if (side.cellBorders.isNotEmpty()) content.stroke()
                    }
                }
                output.save(out)
            }
        }
    }

    private fun place(content: PDPageContentStream, form: PDFormXObject, page: PDPage, t: Affine, sheetHeight: Float, left: Float, top: Float, width: Float, height: Float) {
        val box = page.cropBox
        val sideways = page.rotation % 180 != 0
        val shownW = if (sideways) box.height else box.width
        val shownH = if (sideways) box.width else box.height
        content.saveGraphicsState()
        content.addRect(left, sheetHeight - top - height, width, height)
        content.clip()
        // The library squeezes a rotated page into its unrotated box, so the scale is corrected here.
        content.transform(Matrix(t.a * shownW / box.width, 0f, 0f, t.d * shownH / box.height, t.tx, sheetHeight - t.ty - t.d * shownH))
        content.drawForm(form)
        content.restoreGraphicsState()
    }

    /** Pages as pictures inside a PDF. Used when a file is too unusual to be embedded. */
    fun composeAsImages(source: File, sides: List<SheetSide?>, out: File, dpi: Int = 200) {
        val blank = sides.firstNotNullOfOrNull { it?.size } ?: return
        PdfPages.open(source).use { pages ->
            PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { output ->
                for (side in sides) {
                    val size = side?.size ?: blank
                    val page = PDPage(PDRectangle(size.width, size.height))
                    output.addPage(page)
                    if (side == null) continue
                    val bitmap = SheetRenderer.preview(pages, side, (size.width * dpi / 72f).roundToInt(), PreviewLook.Color)
                    val image = JPEGFactory.createFromImage(output, bitmap, 0.9f)
                    bitmap.recycle()
                    PDPageContentStream(output, page).use { it.drawImage(image, 0f, 0f, size.width, size.height) }
                }
                output.save(out)
            }
        }
    }

    /** One page per picture, sized to the picture at 300 dpi, so Fit and Fill work on the real shape. */
    fun fromImages(bitmaps: Sequence<Bitmap>, out: File): Int {
        var count = 0
        PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { output ->
            for (bitmap in bitmaps) {
                val scale = 72f / 300f
                val w = (bitmap.width * scale).coerceIn(MIN_PAGE, MAX_PAGE)
                val h = (bitmap.height * w / bitmap.width).coerceIn(MIN_PAGE, MAX_PAGE)
                val page = PDPage(PDRectangle(w, h))
                output.addPage(page)
                val opaque = flatten(bitmap)
                val image = if (isSimple(opaque)) LosslessFactory.createFromImage(output, opaque) else JPEGFactory.createFromImage(output, opaque, 0.94f)
                PDPageContentStream(output, page).use { it.drawImage(image, 0f, 0f, w, h) }
                if (opaque !== bitmap) opaque.recycle()
                bitmap.recycle()
                count++
            }
            if (count > 0) output.save(out)
        }
        return count
    }

    /** One full-page picture for each of [sheets], drawn one after the other so that only one has to be in memory. */
    fun fromPictures(sheets: List<SizePt>, out: File, picture: (Int) -> Bitmap) {
        PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { output ->
            sheets.forEachIndexed { index, sheet ->
                val page = PDPage(PDRectangle(sheet.width, sheet.height))
                output.addPage(page)
                val bitmap = picture(index)
                val image = JPEGFactory.createFromImage(output, bitmap, PICTURE_QUALITY)
                bitmap.recycle()
                PDPageContentStream(output, page).use { it.drawImage(image, 0f, 0f, sheet.width, sheet.height) }
            }
            output.save(out)
        }
    }

    /** Adds a page that is filled by a picture in JPEG format, without packing it a second time. */
    fun addPicturePage(document: PDDocument, jpeg: ByteArray, size: SizePt, area: RectF = RectF(0f, 0f, size.width, size.height)) {
        val page = PDPage(PDRectangle(size.width, size.height))
        document.addPage(page)
        val image = JPEGFactory.createFromByteArray(document, jpeg)
        PDPageContentStream(document, page).use { it.drawImage(image, area.left, size.height - area.bottom, area.width(), area.height()) }
    }

    /** JPEG files as pages, each in the size that fits its dots at [dpi]. The files go in as they are, so nothing is lost. */
    fun fromJpegs(files: List<File>, dpi: Float, out: File) {
        PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { document ->
            for (file in files) {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.path, bounds)
                if (bounds.outWidth <= 0) throw IOException("${file.name} is no picture")
                addPicturePage(document, file.readBytes(), SizePt((bounds.outWidth * 72 / dpi).coerceIn(MIN_PAGE, MAX_PAGE), (bounds.outHeight * 72 / dpi).coerceIn(MIN_PAGE, MAX_PAGE)))
            }
            document.save(out)
        }
    }

    private fun flatten(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.WHITE)
        Canvas(out).drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        out.setHasAlpha(false)
        return out
    }

    /** Small screenshots and codes stay lossless so edges are clean. */
    private fun isSimple(bitmap: Bitmap): Boolean = bitmap.width.toLong() * bitmap.height <= 700_000

    // ---- Tools ----

    /**
     * Makes the private copy that is previewed and printed, and finds locked and damaged files on the way.
     *
     * This has to happen before Android's own renderer sees the file. On Android 8 the renderer keeps the
     * error of one bad file and then refuses every good file until the app is started again. Therefore it
     * never gets a file that is not put together properly.
     */
    fun prepare(source: File, out: File) {
        try {
            reading {
                val shape = PdfShape.of(source)
                // The last page of half a download would come out half empty, and nobody would know why.
                if (shape == PdfShape.CUT) throw PrintException(PrintError.CorruptFile(source.name))
                load(source).use { document ->
                    val pages = present(document)
                    if (pages == 0 || shape == PdfShape.OPEN && isMissingParts(document)) throw PrintException(PrintError.CorruptFile(source.name))
                    if (pages < document.numberOfPages) throw IOException("Pages are missing")
                    when {
                        document.isEncrypted -> saveOpen(document, out)
                        shape == PdfShape.TIDY -> source.copyTo(out, overwrite = true)
                        // All pages are there, only the end of the file is damaged. Written anew, Android can read it as well.
                        else -> document.save(out)
                    }
                }
            }
        } catch (e: InvalidPasswordException) {
            throw PrintException(PrintError.PasswordNeeded, e)
        } catch (e: IOException) {
            // Newer versions recover from bad files, so there the system gets a try with unusual ones.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) throw PrintException(PrintError.CorruptFile(source.name), e)
            source.copyTo(out, overwrite = true)
        }
    }

    /**
     * True when Android's renderer may have [file] as it is, without the copy that [prepare] makes. This is for small
     * pictures of files that nobody has opened yet. One half download among them would spoil the renderer for all files.
     */
    fun isSafe(file: File, scratch: File): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> true
        file.length() > MOST_CHECKED -> false
        else -> try {
            reading { PdfShape.of(file) == PdfShape.TIDY && load(file, scratch = scratch).use { !it.isEncrypted && it.numberOfPages > 0 && present(it) == it.numberOfPages } }
        } catch (_: IOException) {
            // It is locked or damaged, and says so when it is opened.
            false
        }
    }

    /** True when something refers to an object that never arrived, because the download stopped before it. */
    private fun isMissingParts(document: PDDocument): Boolean = document.document.objects.any { it.getObject().let { o -> o == null || o is COSNull } }

    /** How many of its pages a file really holds. */
    private fun present(document: PDDocument): Int = try {
        document.pages.count()
    } catch (_: IllegalStateException) {
        // Unusual page entries are no reason to refuse a file that Android may still be able to show.
        document.numberOfPages
    }

    /**
     * Puts the pages of [file] on sheets of the size [sheet], [left] and [top] points away from the corner.
     * Pages that do not have the size [area] brought their own page setup, and stay as they are.
     */
    fun addMargins(file: File, left: Float, top: Float, sheet: SizePt, area: SizePt) {
        val framed = File(file.path + ".framed")
        load(file).use { document ->
            for (page in document.pages) {
                val box = page.mediaBox
                if (abs(box.width - area.width) > 3 || abs(box.height - area.height) > 3) continue
                val up = sheet.height - top - box.height
                PDPageContentStream(document, page, PDPageContentStream.AppendMode.PREPEND, true).use { it.transform(Matrix.getTranslateInstance(left, up)) }
                for (link in page.annotations) {
                    link.rectangle?.let { link.rectangle = PDRectangle(it.lowerLeftX + left, it.lowerLeftY + up, it.width, it.height) }
                }
                page.mediaBox = PDRectangle(sheet.width, sheet.height)
                page.cropBox = page.mediaBox
            }
            document.save(framed)
        }
        if (!framed.renameTo(file)) throw IOException("The page could not be saved.")
    }

    /** Collects page pictures of the same width. One dot of a picture is [points] wide on paper. Only one picture has to be in memory. */
    class PictureBook(private val sheet: SizePt, private val left: Float, private val top: Float, private val points: Float) : Closeable {
        private val document = PDDocument()

        /** Adds a page with the first [rows] rows of [picture]. */
        fun add(picture: Bitmap, rows: Int) {
            val part = Bitmap.createBitmap(picture, 0, 0, picture.width, rows)
            val page = PDPage(PDRectangle(sheet.width, sheet.height))
            document.addPage(page)
            val image = JPEGFactory.createFromImage(document, part, PICTURE_QUALITY)
            if (part !== picture) part.recycle()
            val height = rows * points
            PDPageContentStream(document, page).use { it.drawImage(image, left, sheet.height - top - height, picture.width * points, height) }
        }

        fun save(out: File) = document.save(out)

        override fun close() = document.close()
    }

    /** Saves a copy without its password. The original file is not changed. */
    fun unlock(source: File, password: String, out: File) {
        try {
            reading { load(source, password).use { saveOpen(it, out) } }
        } catch (e: InvalidPasswordException) {
            throw PrintException(PrintError.WrongPassword, e)
        }
    }

    private fun saveOpen(document: PDDocument, out: File) {
        // The author can allow reading and still forbid printing. That choice is respected.
        if (!document.currentAccessPermission.canPrint()) throw PrintException(PrintError.PrintingNotAllowed)
        document.isAllSecurityToBeRemoved = true
        document.save(out)
    }

    fun merge(sources: List<File>, out: File) = guarded(sources.first()) {
        val merger = PDFMergerUtility()
        merger.destinationFileName = out.path
        sources.forEach { merger.addSource(it) }
        merger.mergeDocuments(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile))
    }

    /** Keeps [pages] (zero-based) in the order given, each turned by [rotate] degrees. */
    fun extract(source: File, pages: List<Int>, rotate: Int, out: File) = guarded(source) {
        load(source).use { input ->
            PDDocument(MemoryUsageSetting.setupMixed(MAX_HEAP, -1).setTempDir(out.parentFile)).use { output ->
                for (index in pages) {
                    val page = output.importPage(input.getPage(index))
                    page.rotation = (page.rotation + rotate).mod(360)
                }
                output.save(out)
            }
        }
    }

    /** Writes [text] diagonally across every page, behind nothing and in front of nothing: it is see-through. */
    fun watermark(source: File, text: String, out: File) = guarded(source) {
        val image = TextImage.draw(text, WATERMARK_PX, Color.rgb(120, 120, 130))
        load(source).use { document ->
            val picture = LosslessFactory.createFromImage(document, image)
            for (page in document.pages) {
                val box = page.cropBox
                PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use { content ->
                    val state = PDExtendedGraphicsState()
                    state.nonStrokingAlphaConstant = 0.22f
                    content.setGraphicsStateParameters(state)
                    val width = kotlin.math.hypot(box.width, box.height) * 0.7f
                    val height = width * image.height / image.width
                    val angle = kotlin.math.atan2(box.height, box.width).toDouble()
                    content.transform(Matrix.getRotateInstance(angle, box.lowerLeftX + box.width / 2, box.lowerLeftY + box.height / 2))
                    content.drawImage(picture, -width / 2, -height / 2, width, height)
                }
            }
            document.save(out)
        }
        image.recycle()
    }

    fun pageNumbers(source: File, out: File) = guarded(source) {
        load(source).use { document ->
            val total = document.numberOfPages
            document.pages.forEachIndexed { index, page ->
                val box = page.cropBox
                val label = "${index + 1} / $total"
                PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use { content ->
                    val font = PDType1Font.HELVETICA
                    val width = font.getStringWidth(label) / 1000 * NUMBER_PT
                    content.beginText()
                    content.setFont(font, NUMBER_PT)
                    content.newLineAtOffset(box.lowerLeftX + (box.width - width) / 2, box.lowerLeftY + 18f)
                    content.showText(label)
                    content.endText()
                }
            }
            document.save(out)
        }
    }

    /** Smaller file: every page becomes a JPEG picture at [dpi]. Text can no longer be selected. */
    fun compress(source: File, dpi: Int, out: File) {
        val sides = PdfPages.open(source).use { pages -> pages.sizes.mapIndexed { i, size -> wholePage(i, size) } }
        composeAsImages(source, sides, out, dpi)
    }

    fun wholePage(index: Int, size: SizePt): SheetSide = SheetSide(
        size, listOf(app.printnest.core.model.Placement(index, Affine.scale(1f), app.printnest.core.model.RectPt(0f, 0f, size.width, size.height))),
    )

    private inline fun guarded(source: File, block: () -> Unit) {
        try {
            reading(block)
        } catch (e: InvalidPasswordException) {
            throw PrintException(PrintError.PasswordNeeded, e)
        } catch (e: IOException) {
            throw PrintException(e.asPdfError(source.name), e)
        }
    }

    private const val PICTURE_QUALITY = 0.95f
    private const val MAX_HEAP = 32L * 1024 * 1024
    private const val MOST_CHECKED = 60L * 1024 * 1024
    private const val MIN_PAGE = 36f
    private const val MAX_PAGE = 14_000f
    private const val WATERMARK_PX = 1400
    private const val NUMBER_PT = 10f
}

/** One page drawn with normal Android graphics. Units are points. */
class CanvasPage(val widthPt: Float, val heightPt: Float, val draw: (Canvas) -> Unit)

/** Writes drawn pages to a PDF. Text stays text, in every script Android can shape. */
object CanvasPdf {
    fun write(pages: List<CanvasPage>, out: File) {
        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, page ->
                val info = PdfDocument.PageInfo.Builder(page.widthPt.roundToInt(), page.heightPt.roundToInt(), index + 1).create()
                val target = document.startPage(info)
                page.draw(target.canvas)
                document.finishPage(target)
            }
            out.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }
}
