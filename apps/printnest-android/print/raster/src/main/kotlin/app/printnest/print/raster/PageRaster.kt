package app.printnest.print.raster

/**
 * One page of pixels that is produced in horizontal bands, so a 600 dpi page never has to exist
 * in memory as a whole. Rows can be asked for in any order.
 */
interface PageRaster {
    val width: Int
    val height: Int
    val dpi: Int

    /** 1 for 8-bit grey (0 is black), 3 for 8-bit RGB. */
    val channels: Int

    /** Rows that are cheap to read in one go. */
    val bandRows: Int

    /** Fills [buffer] with [rows] tightly packed rows starting at row [y]. */
    fun read(y: Int, rows: Int, buffer: ByteArray)

    val rowBytes: Int get() = width * channels
}

/** Calls [action] for each row from top to bottom. The array is reused between calls. */
inline fun PageRaster.forEachRow(action: (y: Int, row: ByteArray) -> Unit) {
    val band = bandRows.coerceIn(1, height.coerceAtLeast(1))
    val buffer = ByteArray(rowBytes * band)
    val row = ByteArray(rowBytes)
    var y = 0
    while (y < height) {
        val rows = minOf(band, height - y)
        read(y, rows, buffer)
        for (i in 0 until rows) {
            System.arraycopy(buffer, i * rowBytes, row, 0, rowBytes)
            action(y + i, row)
        }
        y += rows
    }
}

/** Mirrors a page. Both flags together turn it by 180 degrees, which some printers need for the back side. */
class MirroredRaster(
    private val source: PageRaster,
    private val mirrorX: Boolean,
    private val mirrorY: Boolean,
) : PageRaster by source {

    override fun read(y: Int, rows: Int, buffer: ByteArray) {
        source.read(if (mirrorY) source.height - y - rows else y, rows, buffer)
        if (mirrorY) flipRows(buffer, rows)
        if (mirrorX) for (r in 0 until rows) flipPixels(buffer, r * rowBytes)
    }

    private fun flipRows(buffer: ByteArray, rows: Int) {
        val temp = ByteArray(rowBytes)
        var top = 0
        var bottom = rows - 1
        while (top < bottom) {
            System.arraycopy(buffer, top * rowBytes, temp, 0, rowBytes)
            System.arraycopy(buffer, bottom * rowBytes, buffer, top * rowBytes, rowBytes)
            System.arraycopy(temp, 0, buffer, bottom * rowBytes, rowBytes)
            top++
            bottom--
        }
    }

    private fun flipPixels(buffer: ByteArray, start: Int) {
        var left = start
        var right = start + rowBytes - channels
        while (left < right) {
            for (c in 0 until channels) {
                val t = buffer[left + c]
                buffer[left + c] = buffer[right + c]
                buffer[right + c] = t
            }
            left += channels
            right -= channels
        }
    }
}

/** An empty page, used for blank backs between double-sided copies. */
class BlankRaster(override val width: Int, override val height: Int, override val dpi: Int, override val channels: Int) : PageRaster {
    override val bandRows: Int get() = 64
    override fun read(y: Int, rows: Int, buffer: ByteArray) = buffer.fill(0xFF.toByte(), 0, rows * rowBytes)
}
