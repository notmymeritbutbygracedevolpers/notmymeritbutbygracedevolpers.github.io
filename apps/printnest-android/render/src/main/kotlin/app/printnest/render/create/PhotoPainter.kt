package app.printnest.render.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.printnest.core.model.DrawnPhoto
import app.printnest.core.model.PageWords
import app.printnest.core.model.PhotoEdit
import app.printnest.core.model.PhotoFilter
import app.printnest.core.model.PhotoLook
import app.printnest.core.model.PhotoPage
import app.printnest.core.model.PhotoSetup
import app.printnest.core.model.Place
import app.printnest.core.model.SizePt
import app.printnest.render.ImageTools
import app.printnest.render.PdfOutput
import app.printnest.render.toMatrix
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Draws photo pages. The editor on the screen and the printed page both use [draw], so they always look the same. Units are points. */
object PhotoPainter {

    /** [bitmap] gives the upright photo for a source, in any size. Photos that are still loading are drawn as grey boxes. */
    fun draw(canvas: Canvas, page: PhotoPage, bitmap: (DrawnPhoto) -> Bitmap?) {
        if (page.setup.background != PhotoSetup.WHITE) canvas.drawColor(page.setup.background)
        for (p in page.photos) photo(canvas, p.place, p.edit, page.setup, bitmap(p))
        if (page.setup.cutLines) {
            val line = stroke(Color.rgb(150, 150, 150), 0.4f).apply { pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f) }
            for (p in page.photos) inBox(canvas, p.place) { canvas.drawRect(it, line) }
        }
        for (w in page.words) words(canvas, w)
    }

    private inline fun inBox(canvas: Canvas, place: Place, draw: (RectF) -> Unit) {
        canvas.save()
        canvas.translate(place.x, place.y)
        canvas.rotate(place.angle)
        draw(RectF(-place.width / 2, -place.height / 2, place.width / 2, place.height / 2))
        canvas.restore()
    }

    private fun photo(canvas: Canvas, place: Place, edit: PhotoEdit, setup: PhotoSetup, bitmap: Bitmap?) = inBox(canvas, place) { box ->
        val radius = min(setup.cornerMm.mm, min(place.width, place.height) / 2)
        val outline = Path().apply { if (radius > 0) addRoundRect(box, radius, radius, Path.Direction.CW) else addRect(box, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(outline)
        if (bitmap == null) canvas.drawColor(Color.rgb(222, 225, 232)) else canvas.drawBitmap(bitmap, edit.transform(bitmap.width, bitmap.height, place.width, place.height).toMatrix(), paint(edit.look))
        if (setup.borderMm > 0) canvas.drawPath(outline, stroke(setup.borderColor, setup.borderMm.mm * 2))
        canvas.restore()
    }

    private fun paint(look: PhotoLook) = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { colours(look)?.let { colorFilter = ColorMatrixColorFilter(it) } }

    /** Null when the photo keeps its colours. */
    fun colours(look: PhotoLook): ColorMatrix? {
        if (look == PhotoLook()) return null
        val m = when (look.filter) {
            PhotoFilter.NONE -> ColorMatrix()
            PhotoFilter.VIVID -> saturation(1.35f).then(contrast(1.1f))
            PhotoFilter.WARM -> channels(1.08f, 1.01f, 0.88f)
            PhotoFilter.COOL -> channels(0.9f, 1f, 1.1f)
            PhotoFilter.GREY -> saturation(0f)
            PhotoFilter.SEPIA -> saturation(0f).then(channels(1.07f, 0.95f, 0.78f))
            PhotoFilter.FADED -> saturation(0.75f).then(contrast(0.8f)).then(brightness(14f))
            PhotoFilter.INK -> saturation(0f).then(contrast(1.5f))
        }
        return m.then(saturation(1 + look.saturation)).then(channels(1 + look.warmth * WARMTH, 1f, 1 - look.warmth * WARMTH))
            .then(contrast(if (look.contrast >= 0) 1 + look.contrast else 1 + look.contrast * 0.7f)).then(brightness(look.brightness * BRIGHTNESS))
    }

    private fun ColorMatrix.then(next: ColorMatrix) = apply { postConcat(next) }
    private fun saturation(s: Float) = ColorMatrix().apply { setSaturation(s) }
    private fun channels(r: Float, g: Float, b: Float) = ColorMatrix().apply { setScale(r, g, b, 1f) }
    private fun brightness(add: Float) = ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, add, 0f, 1f, 0f, 0f, add, 0f, 0f, 1f, 0f, add, 0f, 0f, 0f, 1f, 0f))
    private fun contrast(s: Float): ColorMatrix {
        val add = 127.5f * (1 - s)
        return ColorMatrix(floatArrayOf(s, 0f, 0f, 0f, add, 0f, s, 0f, 0f, add, 0f, 0f, s, 0f, add, 0f, 0f, 0f, 1f, 0f))
    }

    // ---- Words ----

    /** Width divided by height of [text]. The letters grow and shrink with their box, so this never changes while it is resized. */
    fun shape(text: String, bold: Boolean): Float = letters(text, bold, 0).let { it.width.toFloat() / it.height.coerceAtLeast(1) }

    private fun words(canvas: Canvas, w: PageWords) = inBox(canvas, w.place) { box ->
        val letters = letters(w.text, w.bold, w.color)
        val scale = min(box.width() / letters.width, box.height() / letters.height)
        canvas.scale(scale, scale)
        canvas.translate(-letters.width / 2f, -letters.height / 2f)
        letters.draw(canvas)
    }

    private fun letters(text: String, bold: Boolean, color: Int): StaticLayout {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            textSize = LETTERS_PX
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val width = text.lines().maxOf { paint.measureText(it) }.toInt() + 2
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(2)).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
    }

    // ---- Printing ----

    /** Writes the pages as they will be printed. Every photo is read again in the size that the paper needs, one after the other. */
    fun write(pages: List<PhotoPage>, file: (Int) -> File, out: File, step: (Int) -> Unit = {}) {
        PdfOutput.fromPictures(pages.map { it.sheet }, out) { index ->
            step(index)
            picture(pages[index], file)
        }
    }

    private fun picture(page: PhotoPage, file: (Int) -> File): Bitmap {
        val inches = page.sheet.width * page.sheet.height / (72f * 72f)
        var dpi = min(PRINT_DPI, sqrt(MAX_PAGE_PIXELS / inches))
        while (true) {
            try {
                return picture(page, file, dpi)
            } catch (e: OutOfMemoryError) {
                // A phone with little free memory gets a page with fewer dots instead of none.
                dpi *= 0.7f
                if (dpi < LEAST_DPI) throw e
            }
        }
    }

    private fun picture(page: PhotoPage, file: (Int) -> File, dpi: Float): Bitmap {
        val scale = dpi / 72f
        val bitmap = Bitmap.createBitmap((page.sheet.width * scale).roundToInt(), (page.sheet.height * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        bitmap.setHasAlpha(false)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        draw(canvas, page) { p ->
            val shown = p.place.width * scale * p.place.height * scale / (p.edit.crop.width * p.edit.crop.height)
            // Reading a photo only halves its size step by step, so a little more is asked for than the paper needs.
            ImageTools.decode(file(p.source), (shown * 2).coerceIn(LEAST_PIXELS, ImageTools.PRINT_PIXELS.toFloat()).toInt())
        }
        return bitmap
    }

    /** One photo with everything the user did to it, for lists and buttons. */
    fun thumb(bitmap: Bitmap, edit: PhotoEdit, side: Int): Bitmap {
        val ratio = edit.ratio(bitmap.width / bitmap.height.toFloat())
        val w = (if (ratio >= 1) side.toFloat() else side * ratio).coerceAtLeast(1f)
        val h = (if (ratio >= 1) side / ratio else side.toFloat()).coerceAtLeast(1f)
        val out = Bitmap.createBitmap(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val page = PhotoPage(SizePt(w, h), PhotoSetup(), listOf(DrawnPhoto(0, 0, Place(0, w / 2, h / 2, w, h), edit)), emptyList())
        draw(Canvas(out), page) { bitmap }
        return out
    }

    private const val LETTERS_PX = 100f
    private const val WARMTH = 0.18f
    private const val BRIGHTNESS = 90f
    private const val PRINT_DPI = 360f
    private const val LEAST_DPI = 100f
    private const val MAX_PAGE_PIXELS = 13_000_000f
    private const val LEAST_PIXELS = 200_000f
}
