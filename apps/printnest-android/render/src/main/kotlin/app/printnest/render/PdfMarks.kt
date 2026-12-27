package app.printnest.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.printnest.core.design.Bag
import app.printnest.core.design.Face
import app.printnest.core.model.PrintException
import app.printnest.core.model.SizePt
import app.printnest.core.model.asPdfError
import app.printnest.core.model.shielded
import app.printnest.render.design.Typefaces
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.IOException
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class MarkKind { TEXT, HIGHLIGHT, UNDERLINE, STRIKE, PEN, BOX, OVAL, LINE, ARROW, COVER, PICTURE, CHECK, CROSS }

/**
 * Something that is put on top of a page. Places are parts of the page as it is seen, from 0 to 1. [points] are the
 * corners of a form or the path of a pen, x and y in turn. [size] is the height of letters or the width of a line in points.
 */
data class PageMark(val id: Long, val page: Int, val kind: MarkKind, val points: List<Float>, val color: Int = Color.BLACK, val size: Float = 14f, val text: String = "", val picture: String = "", val bold: Boolean = false, val angle: Float = 0f) {
    val left: Float get() = points.filterIndexed { i, _ -> i % 2 == 0 }.min()
    val right: Float get() = points.filterIndexed { i, _ -> i % 2 == 0 }.max()
    val top: Float get() = points.filterIndexed { i, _ -> i % 2 == 1 }.min()
    val bottom: Float get() = points.filterIndexed { i, _ -> i % 2 == 1 }.max()
    fun moved(dx: Float, dy: Float) = copy(points = points.mapIndexed { i, v -> if (i % 2 == 0) v + dx else v + dy })
}

/** Marks as text, for files that are kept on the phone. */
object MarkCodec {
    fun write(m: PageMark): Map<String, Any?> = mapOf(
        "id" to m.id, "page" to m.page, "kind" to m.kind.name, "points" to m.points, "color" to m.color, "size" to m.size, "text" to m.text, "picture" to m.picture, "bold" to m.bold, "angle" to m.angle,
    )

    fun read(b: Bag): PageMark? {
        val points = b.list("points").mapNotNull { (it as? Number)?.toFloat() }
        if (points.size < 2 || points.size % 2 != 0) return null
        return PageMark(b.long("id"), b.int("page"), b.choice("kind", MarkKind.BOX), points, b.int("color", Color.BLACK), b.num("size", 14f), b.text("text"), b.text("picture"), b.flag("bold"), b.num("angle"))
    }
}

/** Draws marks on the screen and writes them into the PDF. Both use the same drawing, so what is seen is what is saved. */
class PdfMarks(private val typefaces: Typefaces, private val picture: (String) -> Bitmap?) {
    /** Draws the marks of one page. The page is [size] points large, one point is [scale] units on the canvas. */
    fun draw(canvas: Canvas, marks: List<PageMark>, size: SizePt, scale: Float) {
        canvas.save()
        canvas.scale(scale, scale)
        for (m in marks) one(canvas, m, size)
        canvas.restore()
    }

    private fun one(canvas: Canvas, m: PageMark, size: SizePt) {
        val box = RectF(m.left * size.width, m.top * size.height, m.right * size.width, m.bottom * size.height)
        canvas.save()
        canvas.rotate(m.angle, box.centerX(), box.centerY())
        shape(canvas, m, size, box)
        canvas.restore()
    }

    private fun shape(canvas: Canvas, m: PageMark, size: SizePt, box: RectF) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = m.color; style = Paint.Style.STROKE; strokeWidth = m.size; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        when (m.kind) {
            MarkKind.TEXT -> {
                canvas.translate(box.left, box.top)
                layout(m, box.width().toInt().coerceAtLeast(8)).draw(canvas)
            }
            // A marker lets the letters below shine through.
            MarkKind.HIGHLIGHT -> canvas.drawRect(box, Paint().apply { color = Color.argb(96, Color.red(m.color), Color.green(m.color), Color.blue(m.color)) })
            MarkKind.UNDERLINE -> canvas.drawLine(box.left, box.bottom, box.right, box.bottom, line)
            MarkKind.STRIKE -> canvas.drawLine(box.left, box.centerY(), box.right, box.centerY(), line)
            MarkKind.PEN -> canvas.drawPath(path(m, size), line)
            MarkKind.BOX -> canvas.drawRect(box, line)
            MarkKind.OVAL -> canvas.drawOval(box, line)
            MarkKind.LINE, MarkKind.ARROW -> {
                val (x1, y1, x2, y2) = m.points.mapIndexed { i, v -> v * if (i % 2 == 0) size.width else size.height }
                canvas.drawLine(x1, y1, x2, y2, line)
                if (m.kind == MarkKind.ARROW) {
                    val angle = atan2(y2 - y1, x2 - x1)
                    val tip = (m.size * 4 + 5).coerceAtMost(hypot(x2 - x1, y2 - y1) / 2 + 1)
                    for (side in listOf(-0.5f, 0.5f)) canvas.drawLine(x2, y2, x2 - tip * cos(angle + side), y2 - tip * sin(angle + side), line)
                }
            }
            MarkKind.COVER -> canvas.drawRect(box, Paint().apply { color = m.color })
            MarkKind.PICTURE -> picture(m.picture)?.let { b -> canvas.drawBitmap(b, null, box, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
            MarkKind.CHECK -> canvas.drawPath(Path().apply { moveTo(box.left, box.centerY()); lineTo(box.left + box.width() * 0.38f, box.bottom); lineTo(box.right, box.top) }, line)
            MarkKind.CROSS -> {
                canvas.drawLine(box.left, box.top, box.right, box.bottom, line)
                canvas.drawLine(box.right, box.top, box.left, box.bottom, line)
            }
        }
    }

    private fun path(m: PageMark, size: SizePt) = Path().apply {
        val p = m.points.chunked(2) { (x, y) -> x * size.width to y * size.height }
        moveTo(p[0].first, p[0].second)
        // Curves through the middles make a line that looks written, not measured.
        for (i in 1 until p.size - 1) quadTo(p[i].first, p[i].second, (p[i].first + p[i + 1].first) / 2, (p[i].second + p[i + 1].second) / 2)
        lineTo(p.last().first, p.last().second + if (p.size == 1) 0.1f else 0f)
    }

    private fun layout(m: PageMark, width: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            color = m.color
            textSize = m.size
            typeface = typefaces[(if (m.bold) Face.INTER_BOLD else Face.INTER).forText(m.text)]
        }
        return StaticLayout.Builder.obtain(m.text, 0, m.text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setLineSpacing(0f, 1.1f).build()
    }

    /** The height that a text needs, as a part of the page. */
    fun textHeight(m: PageMark, size: SizePt): Float = layout(m, ((m.right - m.left) * size.width).toInt().coerceAtLeast(8)).height / size.height

    /**
     * Writes [marks] onto a copy of the PDF. The page below stays as it is: letters can still be selected. Only a page on which
     * something was covered up becomes a picture, because anybody could find the words below a white box otherwise.
     */
    fun write(source: File, marks: List<PageMark>, out: File) {
        val sizes = PdfPages.open(source).use { it.sizes }
        val mine = marks.filter { it.page in sizes.indices }.groupBy { it.page }.toSortedMap()
        // What was drawn before the last cover belongs to the picture too, because the cover can lie on top of it.
        val below = mine.mapValues { (_, on) -> on.take(on.indexOfLast { it.kind == MarkKind.COVER } + 1) }.filterValues { it.isNotEmpty() }
        val above = mine.mapValues { (page, on) -> on.drop(below[page]?.size ?: 0) }.filterValues { it.isNotEmpty() }
        val layer = File(out.path + ".layer")
        try {
            shielded({ IOException("The PDF could not be changed", it) }) {
                if (above.isNotEmpty()) CanvasPdf.write(above.map { (page, on) -> CanvasPage(sizes[page].width, sizes[page].height) { canvas -> draw(canvas, on, sizes[page], 1f) } }, layer)
                val memory = MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(out.parentFile)
                PDDocument.load(source, "", memory).use { document ->
                    if (below.isNotEmpty()) PdfPages.open(source).use { pages -> below.forEach { (page, on) -> hide(document, pages, page, on) } }
                    (if (above.isEmpty()) null else PDDocument.load(layer)).use { top ->
                        if (top != null) {
                            val layers = LayerUtility(document)
                            above.keys.forEachIndexed { i, page -> lay(document, page, layers, top, i) }
                        }
                        document.save(out)
                    }
                }
            }
        } catch (e: IOException) {
            throw PrintException(e.asPdfError(source.name), e)
        } finally {
            layer.delete()
        }
    }

    /** Makes a sharp picture of a page together with its [marks], and leaves nothing else of that page in the file. */
    private fun hide(document: PDDocument, pages: PdfPages, index: Int, marks: List<PageMark>) {
        val size = pages.sizes[index]
        val scale = min(PICTURE_DPI / 72f, sqrt(ImageTools.PRINT_PIXELS / (size.width * size.height)))
        val picture = SheetRenderer.preview(pages, PdfOutput.wholePage(index, size), (size.width * scale).roundToInt().coerceAtLeast(64), PreviewLook.Color)
        draw(Canvas(picture), marks, size, picture.width / size.width)
        val page = document.getPage(index)
        val fields = page.annotations.any { it is PDAnnotationWidget }
        // The page itself stays, because the table of contents may lead to it. All that it held goes.
        val dictionary = page.cosObject
        dictionary.keySet().filter { it != COSName.TYPE && it != COSName.PARENT }.forEach(dictionary::removeItem)
        page.mediaBox = PDRectangle(size.width, size.height)
        page.cropBox = page.mediaBox
        page.rotation = 0
        page.resources = PDResources()
        val image = JPEGFactory.createFromImage(document, picture, QUALITY)
        picture.recycle()
        PDPageContentStream(document, page).use { it.drawImage(image, 0f, 0f, size.width, size.height) }
        // The descriptions for screen readers and the answers in a form can repeat the words of a page.
        val catalog = document.documentCatalog.cosObject
        catalog.removeItem(COSName.getPDFName("StructTreeRoot"))
        if (fields) catalog.removeItem(COSName.ACRO_FORM)
    }

    private fun lay(document: PDDocument, index: Int, layers: LayerUtility, top: PDDocument, layer: Int) {
        val page = document.getPage(index)
        val form = layers.importPageAsForm(top, layer)
        val b = page.cropBox
        val fx = (if (page.rotation % 180 == 0) b.width else b.height) / form.bBox.width
        val fy = (if (page.rotation % 180 == 0) b.height else b.width) / form.bBox.height
        // The marks are placed on the page as it is seen. A page that is stored turned needs them turned as well.
        val turn = when (page.rotation.mod(360)) {
            90 -> Matrix(0f, fx, -fy, 0f, b.lowerLeftX + b.width, b.lowerLeftY)
            180 -> Matrix(-fx, 0f, 0f, -fy, b.lowerLeftX + b.width, b.lowerLeftY + b.height)
            270 -> Matrix(0f, -fx, fy, 0f, b.lowerLeftX, b.lowerLeftY + b.height)
            else -> Matrix(fx, 0f, 0f, fy, b.lowerLeftX, b.lowerLeftY)
        }
        PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use { content ->
            content.saveGraphicsState()
            content.transform(turn)
            content.drawForm(form)
            content.restoreGraphicsState()
        }
    }

    private companion object {
        const val HEAP = 48L * 1024 * 1024
        const val PICTURE_DPI = 300
        const val QUALITY = 0.93f
    }
}
