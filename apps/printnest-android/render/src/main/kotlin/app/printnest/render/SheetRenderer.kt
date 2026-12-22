package app.printnest.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import app.printnest.core.model.Affine
import app.printnest.core.model.Dither
import app.printnest.core.model.SheetSide
import app.printnest.print.raster.PageRaster
import app.printnest.print.raster.RowDitherer
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws one laid-out side. The preview and every raster format go through [draw]. */
object SheetRenderer {

    /** [toPixels] maps sheet points to pixels of [bitmap]. */
    fun draw(pages: PdfPages, side: SheetSide, bitmap: Bitmap, toPixels: Affine, forPrint: Boolean) {
        val bounds = Rect(0, 0, bitmap.width, bitmap.height)
        for (placement in side.placements) {
            val clip = mapRect(toPixels, placement.clip.left, placement.clip.top, placement.clip.right, placement.clip.bottom)
            if (!clip.intersect(bounds) || clip.isEmpty) continue
            pages.draw(placement.pageIndex, bitmap, placement.transform.then(toPixels).toMatrix(), clip, forPrint)
        }
        if (side.cellBorders.isNotEmpty()) {
            val canvas = Canvas(bitmap)
            val paint = Paint().apply {
                style = Paint.Style.STROKE
                color = Color.DKGRAY
                strokeWidth = max(1f, scaleOf(toPixels) * BORDER_PT)
            }
            side.cellBorders.forEach { canvas.drawRect(RectF(mapRect(toPixels, it.left, it.top, it.right, it.bottom)), paint) }
        }
    }

    /** A preview bitmap in the reading orientation, [widthPx] wide. */
    fun preview(pages: PdfPages, side: SheetSide, widthPx: Int, look: PreviewLook): Bitmap {
        val scale = widthPx / side.size.width
        val height = (side.size.height * scale).roundToInt().coerceIn(1, MAX_PREVIEW_PX)
        val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        draw(pages, side, bitmap, Affine.scale(scale), forPrint = false)
        when (look) {
            PreviewLook.Color -> Unit
            PreviewLook.Grey -> toGrey(bitmap)
            is PreviewLook.OneBit -> toOneBit(bitmap, look.dither, look.threshold)
        }
        return bitmap
    }

    private fun toGrey(bitmap: Bitmap) = eachRow(bitmap) { row ->
        for (x in row.indices) {
            val g = luma(row[x])
            row[x] = Color.rgb(g, g, g)
        }
    }

    private fun toOneBit(bitmap: Bitmap, dither: Dither, threshold: Int) {
        val ditherer = RowDitherer(bitmap.width, dither, threshold)
        val grey = ByteArray(bitmap.width)
        val bits = ByteArray(ditherer.bytesPerRow)
        eachRow(bitmap) { row ->
            for (x in row.indices) grey[x] = luma(row[x]).toByte()
            ditherer.process(grey, bits)
            for (x in row.indices) row[x] = if (bits[x shr 3].toInt() and (0x80 shr (x and 7)) != 0) Color.BLACK else Color.WHITE
        }
    }

    private inline fun eachRow(bitmap: Bitmap, change: (IntArray) -> Unit) {
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            change(row)
            bitmap.setPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        }
    }

    private fun luma(c: Int): Int = (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8

    private fun mapRect(t: Affine, l: Float, tp: Float, r: Float, b: Float): Rect {
        val x1 = t.mapX(l, tp)
        val y1 = t.mapY(l, tp)
        val x2 = t.mapX(r, b)
        val y2 = t.mapY(r, b)
        return Rect(floor(min(x1, x2)).toInt(), floor(min(y1, y2)).toInt(), ceil(max(x1, x2)).toInt(), ceil(max(y1, y2)).toInt())
    }

    private fun scaleOf(t: Affine): Float = max(kotlin.math.abs(t.a), kotlin.math.abs(t.b))

    private const val BORDER_PT = 0.7f
    private const val MAX_PREVIEW_PX = 8_000
}

sealed interface PreviewLook {
    data object Color : PreviewLook
    data object Grey : PreviewLook
    data class OneBit(val dither: Dither, val threshold: Int) : PreviewLook
}

fun Affine.toMatrix(): Matrix = Matrix().also { it.setValues(floatArrayOf(a, c, tx, b, d, ty, 0f, 0f, 1f)) }

/**
 * One side as pixels in feed direction, rendered band by band. A landscape side is turned
 * by 90 degrees so its long edge follows the paper.
 */
class SheetRaster(
    private val pages: PdfPages,
    private val side: SheetSide,
    override val width: Int,
    override val height: Int,
    override val dpi: Int,
    color: Boolean,
    turnLandscape: Boolean = true,
) : PageRaster {
    override val channels: Int = if (color) 3 else 1
    override val bandRows: Int = (BAND_PIXELS / width.coerceAtLeast(1)).coerceIn(16, 2048)

    private val toPixels: Affine = run {
        val turned = turnLandscape && side.isLandscape && height > width
        if (turned) {
            Affine(0f, 1f, -1f, 0f, side.size.height, 0f).then(scale(width / side.size.height, height / side.size.width))
        } else {
            scale(width / side.size.width, height / side.size.height)
        }
    }
    private var band: Bitmap? = null
    private var pixels: ByteBuffer? = null

    private fun scale(x: Float, y: Float) = Affine(x, 0f, 0f, y, 0f, 0f)

    override fun read(y: Int, rows: Int, buffer: ByteArray) {
        val bitmap = band?.takeIf { it.height >= rows } ?: Bitmap.createBitmap(width, max(rows, min(bandRows, height)), Bitmap.Config.ARGB_8888).also {
            band?.recycle()
            band = it
            pixels = ByteBuffer.allocate(it.byteCount)
        }
        bitmap.eraseColor(Color.WHITE)
        SheetRenderer.draw(pages, side, bitmap, toPixels.then(Affine.translate(0f, -y.toFloat())), forPrint = true)
        val raw = checkNotNull(pixels)
        raw.clear()
        bitmap.copyPixelsToBuffer(raw)
        convert(raw.array(), bitmap.rowBytes, rows, buffer)
    }

    /** ARGB_8888 is stored as R, G, B, A bytes. */
    private fun convert(rgba: ByteArray, stride: Int, rows: Int, out: ByteArray) {
        var o = 0
        for (r in 0 until rows) {
            var i = r * stride
            for (x in 0 until width) {
                if (channels == 3) {
                    out[o++] = rgba[i]
                    out[o++] = rgba[i + 1]
                    out[o++] = rgba[i + 2]
                } else {
                    out[o++] = (((rgba[i].toInt() and 0xFF) * 77 + (rgba[i + 1].toInt() and 0xFF) * 150 + (rgba[i + 2].toInt() and 0xFF) * 29) shr 8).toByte()
                }
                i += 4
            }
        }
    }

    fun release() {
        band?.recycle()
        band = null
        pixels = null
    }

    private companion object {
        /** About 8 MB of ARGB per band, whatever the resolution is. */
        const val BAND_PIXELS = 2_000_000
    }
}
