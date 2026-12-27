package app.printnest.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.exifinterface.media.ExifInterface
import app.printnest.core.model.OtherPictures
import app.printnest.core.model.PageLook
import app.printnest.core.model.PagePaint
import app.printnest.core.model.PaperLight
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Tuning
import app.printnest.core.model.shielded
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ScanFilter(val label: String) { ORIGINAL("Original"), ENHANCED("Enhanced"), GREY("Grey"), BLACK_WHITE("B&W") }

/** Text placed on a scan or photo. Positions run from 0 to 1 across the picture. */
data class TextOverlay(val text: String, val x: Float, val y: Float, val size: Float, val color: Int)

/** Changes to a picture. The original file is never touched. */
data class ImageEdit(
    val quarterTurns: Int = 0,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
) {
    val isIdentity: Boolean get() = quarterTurns % 4 == 0 && cropLeft == 0f && cropTop == 0f && cropRight == 1f && cropBottom == 1f
}

object ImageTools {
    /** Enough for sharp A4 at about 350 dpi, and safe on phones with little memory. */
    const val PRINT_PIXELS = 12_000_000
    const val SCREEN_PIXELS = 1_600_000

    fun decode(context: Context, uri: Uri, maxPixels: Int): Bitmap = decode("This picture", maxPixels) {
        context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException(uri.toString())
    }

    fun decode(file: File, maxPixels: Int): Bitmap = decode(file.name, maxPixels) { file.inputStream() }

    /** Reads the size first and then only as many pixels as needed, so a 50-megapixel photo is safe. */
    private fun decode(name: String, maxPixels: Int, open: () -> InputStream): Bitmap {
        try {
            return shielded({ if (it is SecurityException) PrintException(PrintError.NotHandedOver, it) else IOException(it) }) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                open().use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return other(name, maxPixels, open)
                val options = BitmapFactory.Options()
                options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxPixels)
                val raw = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw PrintException(PrintError.CorruptFile(name))
                val turn = open().use { orientation(it) }
                if (turn.isIdentity) raw else transformed(raw, turn)
            }
        } catch (e: FileNotFoundException) {
            throw PrintException(PrintError.NotHandedOver, e)
        } catch (e: IOException) {
            throw PrintException(PrintError.CorruptFile(name), e)
        }
    }

    /** TIFF and Photoshop pictures, which Android cannot read by itself. */
    private fun other(name: String, maxPixels: Int, open: () -> InputStream): Bitmap {
        val data = open().use { it.readBytes() }
        if (!OtherPictures.knows(data)) throw PrintException(PrintError.CorruptFile(name))
        val dots = OtherPictures.read(data)
        val whole = Bitmap.createBitmap(dots.pixels, dots.width, dots.height, Bitmap.Config.ARGB_8888)
        val sample = sampleSize(dots.width, dots.height, maxPixels)
        return if (sample == 1) whole else Bitmap.createScaledBitmap(whole, dots.width / sample, dots.height / sample, true).also { whole.recycle() }
    }

    /** Turns a picture in a rare format into a JPEG file, so that everything else can work with it. */
    fun usual(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) decode(file, PRINT_PIXELS * 2).let { saveJpeg(it, file, 96); it.recycle() }
    }

    /** Width divided by height of a photo the way it is seen. Reads only the first bytes. */
    fun ratio(file: File): Float {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        file.inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw PrintException(PrintError.CorruptFile(file.name))
        val sideways = when (file.inputStream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }) {
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSPOSE, ExifInterface.ORIENTATION_TRANSVERSE -> true
            else -> false
        }
        return if (sideways) bounds.outHeight / bounds.outWidth.toFloat() else bounds.outWidth / bounds.outHeight.toFloat()
    }

    fun sampleSize(width: Int, height: Int, maxPixels: Int): Int {
        var sample = 1
        while ((width / sample).toLong() * (height / sample) > maxPixels) sample *= 2
        return sample
    }

    private fun orientation(input: InputStream): Matrix {
        val matrix = Matrix()
        when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
        return matrix
    }

    private fun transformed(source: Bitmap, matrix: Matrix): Bitmap {
        val out = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (out !== source) source.recycle()
        return out
    }

    /** Turns first and then crops, which is the order people see on screen. Takes over [source]. */
    fun apply(source: Bitmap, edit: ImageEdit): Bitmap {
        if (edit.isIdentity) return source
        val turns = edit.quarterTurns.mod(4)
        val turned = if (turns == 0) source else transformed(source, Matrix().apply { postRotate(turns * 90f) })
        val x = (edit.cropLeft * turned.width).roundToInt().coerceIn(0, turned.width - 1)
        val y = (edit.cropTop * turned.height).roundToInt().coerceIn(0, turned.height - 1)
        val w = ((edit.cropRight - edit.cropLeft) * turned.width).roundToInt().coerceIn(1, turned.width - x)
        val h = ((edit.cropBottom - edit.cropTop) * turned.height).roundToInt().coerceIn(1, turned.height - y)
        if (w == turned.width && h == turned.height) return turned
        return Bitmap.createBitmap(turned, x, y, w, h).also { if (it !== turned) turned.recycle() }
    }

    fun saveJpeg(bitmap: Bitmap, file: File, quality: Int = 95) {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    // ---- Scanning ----

    fun findPage(bitmap: Bitmap): Quad? {
        val scale = FIND_SIDE / max(bitmap.width, bitmap.height).toFloat()
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        for (i in pixels.indices) pixels[i] = luma(pixels[i])
        return QuadFinder.find(pixels, w, h)
    }

    /** The part of a scan that is not empty, for things that lie on the glass without clear edges. Null when all of it is empty. */
    fun contentBox(bitmap: Bitmap): Quad? {
        val w = bitmap.width
        val h = bitmap.height
        val row = IntArray(w)
        val across = IntArray(w)
        val down = IntArray(h)
        for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) if (luma(row[x]) < EMPTY) {
                across[x]++
                down[y]++
            }
        }
        // A few dark dots in a line are dust or the edge of the lid.
        val left = across.indexOfFirst { it > h / 100 }
        val right = across.indexOfLast { it > h / 100 }
        val top = down.indexOfFirst { it > w / 100 }
        val bottom = down.indexOfLast { it > w / 100 }
        if (left < 0 || top < 0 || right - left < w / 20 || bottom - top < h / 20) return null
        val l = (left / w.toFloat() - 0.01f).coerceAtLeast(0f)
        val t = (top / h.toFloat() - 0.01f).coerceAtLeast(0f)
        val r = (right / w.toFloat() + 0.01f).coerceAtMost(1f)
        val b = (bottom / h.toFloat() + 0.01f).coerceAtMost(1f)
        return Quad(listOf(l, r, r, l), listOf(t, t, b, b))
    }

    /** Pulls the four corners of [quad] out to a flat rectangle. */
    fun straighten(source: Bitmap, quad: Quad): Bitmap {
        val x = quad.xs.map { it * source.width }
        val y = quad.ys.map { it * source.height }
        fun side(a: Int, b: Int) = hypot(x[a] - x[b], y[a] - y[b])
        val w = max(side(0, 1), side(3, 2)).roundToInt().coerceIn(16, source.width * 2)
        val h = max(side(1, 2), side(0, 3)).roundToInt().coerceIn(16, source.height * 2)
        val from = floatArrayOf(x[0], y[0], x[1], y[1], x[2], y[2], x[3], y[3])
        val to = floatArrayOf(0f, 0f, w.toFloat(), 0f, w.toFloat(), h.toFloat(), 0f, h.toFloat())
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(from, 0, to, 0, 4)) return source.copy(Bitmap.Config.ARGB_8888, false)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.eraseColor(Color.WHITE)
        Canvas(out).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /**
     * Enhanced and B&W first estimate the light falling on the page from its brightest nearby spots
     * and divide by it, which removes shadows and yellow light.
     */
    fun filter(source: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) return source.copy(Bitmap.Config.ARGB_8888, true)
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = out.width
        val light = if (filter == ScanFilter.GREY) null else LightMap.of(out)
        val row = IntArray(w)
        for (y in 0 until out.height) {
            out.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) row[x] = filtered(row[x], filter, light?.at(x, y) ?: 255f)
            out.setPixels(row, 0, w, 0, y, w, 1)
        }
        return out
    }

    private fun filtered(c: Int, filter: ScanFilter, light: Float): Int = when (filter) {
        ScanFilter.ORIGINAL -> c
        ScanFilter.GREY -> luma(c).let { Color.rgb(it, it, it) }
        ScanFilter.BLACK_WHITE -> if (luma(c) < light * BLACK_LIMIT) Color.BLACK else Color.WHITE
        ScanFilter.ENHANCED -> Color.rgb(lift(Color.red(c), light), lift(Color.green(c), light), lift(Color.blue(c), light))
    }

    private fun lift(v: Int, light: Float): Int {
        val even = v / light
        return ((even - 0.08f) / 0.84f * 255).roundToInt().coerceIn(0, 255)
    }

    /** Brightest value in each block, smoothed and read back with interpolation. */
    private class LightMap(private val cells: FloatArray, private val cols: Int, private val rows: Int) {
        fun at(x: Int, y: Int): Float {
            val fx = ((x + 0.5f) / BLOCK - 0.5f).coerceIn(0f, cols - 1f)
            val fy = ((y + 0.5f) / BLOCK - 0.5f).coerceIn(0f, rows - 1f)
            val x0 = fx.toInt()
            val y0 = fy.toInt()
            val x1 = min(x0 + 1, cols - 1)
            val y1 = min(y0 + 1, rows - 1)
            val top = cells[y0 * cols + x0] + (cells[y0 * cols + x1] - cells[y0 * cols + x0]) * (fx - x0)
            val bottom = cells[y1 * cols + x0] + (cells[y1 * cols + x1] - cells[y1 * cols + x0]) * (fx - x0)
            return top + (bottom - top) * (fy - y0)
        }

        companion object {
            const val BLOCK = 32

            fun of(b: Bitmap): LightMap {
                val cols = (b.width + BLOCK - 1) / BLOCK
                val rows = (b.height + BLOCK - 1) / BLOCK
                val peak = FloatArray(cols * rows)
                val line = IntArray(b.width)
                for (y in 0 until b.height step 2) {
                    b.getPixels(line, 0, b.width, 0, y, b.width, 1)
                    for (x in line.indices step 2) {
                        val cell = y / BLOCK * cols + x / BLOCK
                        peak[cell] = max(peak[cell], luma(line[x]).toFloat())
                    }
                }
                var smooth = peak
                repeat(3) { smooth = average(smooth, cols, rows) }
                for (i in smooth.indices) smooth[i] = smooth[i].coerceAtLeast(40f)
                return LightMap(smooth, cols, rows)
            }

            private fun average(src: FloatArray, cols: Int, rows: Int) = FloatArray(src.size) { i ->
                val cx = i % cols
                val cy = i / cols
                var sum = 0f
                var n = 0
                for (y in max(0, cy - 1)..min(rows - 1, cy + 1)) for (x in max(0, cx - 1)..min(cols - 1, cx + 1)) {
                    sum += src[y * cols + x]
                    n++
                }
                sum / n
            }
        }
    }

    /** Treats the picture of a page: takes out shadows, makes paper white, turns ink black, and so on. Takes over [source]. */
    fun treat(source: Bitmap, look: PageLook, tuning: Tuning = Tuning()): Bitmap {
        if (look == PageLook.ORIGINAL && tuning.isNeutral) return source
        val out = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) source else source.copy(Bitmap.Config.ARGB_8888, true).also { source.recycle() }
        val w = out.width
        val light = if (PagePaint.needsLight(look)) PaperLight.of(w, out.height) { y, row -> out.getPixels(row, 0, w, 0, y, w, 1) } else null
        val paint = PagePaint(look, tuning, light, w)
        val row = IntArray(w)
        for (y in 0 until out.height) {
            out.getPixels(row, 0, w, 0, y, w, 1)
            paint.row(y, row)
            out.setPixels(row, 0, w, 0, y, w, 1)
        }
        return out
    }

    fun drawText(target: Bitmap, overlays: List<TextOverlay>) {
        val canvas = Canvas(target)
        for (o in overlays) {
            if (o.text.isBlank()) continue
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                color = o.color
                textSize = o.size * target.width
                typeface = Typeface.DEFAULT_BOLD
            }
            val room = (target.width * (1 - o.x)).toInt().coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(o.text, 0, o.text.length, paint, room).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            canvas.save()
            canvas.translate(o.x * target.width, o.y * target.height)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    fun luma(c: Int): Int = (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8

    /** Draws [bitmap] in [area]: whole picture with borders, or filling the area with the overflow cut off. */
    fun drawInto(canvas: Canvas, bitmap: Bitmap, area: RectF, fill: Boolean) {
        val scale = if (fill) max(area.width() / bitmap.width, area.height() / bitmap.height) else min(area.width() / bitmap.width, area.height() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val left = area.left + (area.width() - w) / 2
        val top = area.top + (area.height() - h) / 2
        canvas.save()
        canvas.clipRect(area)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    }

    private const val EMPTY = 222
    private const val FIND_SIDE = 200f
    private const val BLACK_LIMIT = 0.72f
}
