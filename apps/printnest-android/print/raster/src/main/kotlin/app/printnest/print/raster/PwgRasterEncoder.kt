package app.printnest.print.raster

import app.printnest.core.model.Duplex
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Quality
import java.io.OutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class RasterJob(
    val paper: PaperSize,
    val duplex: Duplex,
    val quality: Quality,
    val totalPages: Int,
    /** `pwg-raster-document-sheet-back`, or its URF equivalent. */
    val sheetBack: SheetBack = SheetBack.NORMAL,
    val mediaType: String = "",
)

/** How the printer wants the back of a double-sided sheet to be turned. */
enum class SheetBack {
    NORMAL, FLIPPED, ROTATED, MANUAL_TUMBLE;

    /** Cross-feed and feed direction (1 or -1) for a back side. */
    fun transform(duplex: Duplex): Pair<Int, Int> = when (this) {
        NORMAL -> 1 to 1
        FLIPPED -> if (duplex == Duplex.SHORT_EDGE) -1 to 1 else 1 to -1
        ROTATED -> if (duplex == Duplex.SHORT_EDGE) 1 to 1 else -1 to -1
        MANUAL_TUMBLE -> if (duplex == Duplex.SHORT_EDGE) -1 to -1 else 1 to 1
    }

    companion object {
        fun fromIpp(keyword: String): SheetBack = when (keyword) {
            "flipped" -> FLIPPED
            "rotated" -> ROTATED
            "manual-tumble" -> MANUAL_TUMBLE
            else -> NORMAL
        }

        /** `DM1` to `DM4` in the printer's URF list. */
        fun fromUrf(urf: List<String>): SheetBack = when {
            "DM2" in urf -> FLIPPED
            "DM3" in urf -> ROTATED
            "DM4" in urf -> MANUAL_TUMBLE
            else -> NORMAL
        }
    }
}

/** PWG Raster (PWG 5102.4): `RaS2`, then a 1796-byte header and compressed rows for every page. */
class PwgRasterEncoder(private val out: OutputStream, private val job: RasterJob) {
    private var page = 0

    fun start() = out.write("RaS2".toByteArray(Charsets.US_ASCII))

    fun writePage(raster: PageRaster) {
        val back = job.duplex != Duplex.NONE && page % 2 == 1
        val (cross, feed) = if (back) job.sheetBack.transform(job.duplex) else 1 to 1
        val turned = if (cross == 1 && feed == 1) raster else MirroredRaster(raster, cross < 0, feed < 0)
        out.write(header(turned, cross, feed))
        val writer = RasterRowWriter(out, turned.rowBytes, turned.channels)
        turned.forEachRow { _, row -> writer.writeRow(row) }
        writer.flush()
        page++
    }

    private fun header(raster: PageRaster, cross: Int, feed: Int): ByteArray {
        val b = ByteBuffer.allocate(HEADER_SIZE)
        fun text(offset: Int, value: String) {
            val bytes = value.toByteArray(Charsets.US_ASCII)
            b.position(offset)
            b.put(bytes, 0, minOf(bytes.size, TEXT_SIZE - 1))
        }
        val points = { px: Int -> (px * 72f / raster.dpi).roundToInt() }
        text(0, "PwgRaster")
        text(128, job.mediaType)
        text(1732, job.paper.pwgName)
        b.putInt(272, if (job.duplex == Duplex.NONE) 0 else 1)
        b.putInt(276, raster.dpi)
        b.putInt(280, raster.dpi)
        b.putInt(340, 1)
        b.putInt(352, points(raster.width))
        b.putInt(356, points(raster.height))
        b.putInt(368, if (job.duplex == Duplex.SHORT_EDGE) 1 else 0)
        b.putInt(372, raster.width)
        b.putInt(376, raster.height)
        b.putInt(384, 8)
        b.putInt(388, raster.channels * 8)
        b.putInt(392, raster.rowBytes)
        b.putInt(396, 0)
        b.putInt(400, if (raster.channels == 1) COLORSPACE_SGRAY else COLORSPACE_SRGB)
        b.putInt(420, raster.channels)
        b.putInt(452, job.totalPages)
        b.putInt(456, cross)
        b.putInt(460, feed)
        b.putInt(464, 0)
        b.putInt(468, 0)
        b.putInt(472, raster.width)
        b.putInt(476, raster.height)
        b.putInt(480, if (raster.channels == 1) 0 else WHITE_RGB)
        b.putInt(484, job.quality.ippValue)
        return b.array()
    }

    private companion object {
        const val HEADER_SIZE = 1796
        const val TEXT_SIZE = 64
        const val COLORSPACE_SGRAY = 18
        const val COLORSPACE_SRGB = 19
        const val WHITE_RGB = 0xFFFFFF
    }
}

/** Apple Raster: `UNIRAST`, a page count, then a 32-byte header and compressed rows for every page. */
class UrfEncoder(private val out: OutputStream, private val job: RasterJob) {
    private var page = 0

    fun start() {
        out.write("UNIRAST\u0000".toByteArray(Charsets.US_ASCII))
        out.write(ByteBuffer.allocate(4).putInt(job.totalPages).array())
    }

    fun writePage(raster: PageRaster) {
        val back = job.duplex != Duplex.NONE && page % 2 == 1
        val (cross, feed) = if (back) job.sheetBack.transform(job.duplex) else 1 to 1
        val turned = if (cross == 1 && feed == 1) raster else MirroredRaster(raster, cross < 0, feed < 0)
        val b = ByteBuffer.allocate(HEADER_SIZE)
        b.put(0, (turned.channels * 8).toByte())
        b.put(1, (if (turned.channels == 1) 0 else 1).toByte())
        b.put(2, (when (job.duplex) { Duplex.NONE -> 1; Duplex.SHORT_EDGE -> 2; Duplex.LONG_EDGE -> 3 }).toByte())
        b.put(3, job.quality.ippValue.toByte())
        b.putInt(12, turned.width)
        b.putInt(16, turned.height)
        b.putInt(20, turned.dpi)
        out.write(b.array())
        val writer = RasterRowWriter(out, turned.rowBytes, turned.channels)
        turned.forEachRow { _, row -> writer.writeRow(row) }
        writer.flush()
        page++
    }

    private companion object {
        const val HEADER_SIZE = 32
    }
}
