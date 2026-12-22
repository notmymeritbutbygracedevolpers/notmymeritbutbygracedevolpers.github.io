package app.printnest.print.raster

import app.printnest.core.model.Dither
import app.printnest.core.model.Duplex
import app.printnest.core.model.PaperSize
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * PCL 5 raster graphics. Black pages are dithered to one bit. Colour pages use 24-bit
 * device RGB (PCL 5c) and are only sent when the printer reports colour.
 */
class PclEncoder(
    private val out: OutputStream,
    private val title: String,
    private val paper: PaperSize,
    private val duplex: Duplex,
    private val dpi: Int,
    private val dither: Dither = Dither.FLOYD_STEINBERG,
    private val threshold: Int = 128,
) {
    private fun ascii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))

    fun start() {
        val safeTitle = title.filter { it.code in 32..126 && it != '"' }.take(MAX_TITLE)
        ascii("$UEL@PJL JOB NAME=\"$safeTitle\"\r\n@PJL SET RESOLUTION=$dpi\r\n@PJL ENTER LANGUAGE=PCL\r\n")
        ascii("${ESC}E")
        ascii("${ESC}&l${paperCode(paper)}A")
        ascii("${ESC}&l${when (duplex) { Duplex.NONE -> 0; Duplex.LONG_EDGE -> 1; Duplex.SHORT_EDGE -> 2 }}S")
        // Portrait, no top margin, no perforation skip, so row 0 is the top edge of the paper.
        ascii("${ESC}&l0o0e0L")
        ascii("${ESC}*t${dpi}R")
    }

    fun writePage(raster: PageRaster) {
        val left = (LEFT_OFFSET_INCH * dpi).roundToInt().coerceAtMost(raster.width / 4)
        val width = raster.width - left * 2
        ascii("${ESC}*p0x0Y${ESC}*r0F")
        if (raster.channels == 3) {
            out.write("${ESC}*v6W".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0, 3, 0, 8, 8, 8))
        }
        ascii("${ESC}*r${width}s${raster.height}T${ESC}*r0A${ESC}*b2M")
        if (raster.channels == 3) colourRows(raster, left, width) else blackRows(raster, left, width)
        ascii("${ESC}*rC")
        out.write(FORM_FEED)
    }

    private fun blackRows(raster: PageRaster, left: Int, width: Int) {
        val ditherer = RowDitherer(width, dither, threshold)
        val grey = ByteArray(width)
        val bits = ByteArray(ditherer.bytesPerRow)
        var blank = 0
        raster.forEachRow { _, row ->
            System.arraycopy(row, left, grey, 0, width)
            ditherer.process(grey, bits)
            var length = bits.size
            while (length > 0 && bits[length - 1].toInt() == 0) length--
            if (length == 0) {
                blank++
            } else {
                skip(blank)
                blank = 0
                row(PackBits.encode(bits, length))
            }
        }
    }

    private fun colourRows(raster: PageRaster, left: Int, width: Int) {
        val line = ByteArray(width * 3)
        var blank = 0
        raster.forEachRow { _, row ->
            System.arraycopy(row, left * 3, line, 0, line.size)
            if (line.all { it == WHITE }) {
                blank++
            } else {
                skip(blank)
                blank = 0
                row(PackBits.encode(line))
            }
        }
    }

    private fun skip(rows: Int) {
        var left = rows
        while (left > 0) {
            val step = minOf(left, MAX_SKIP)
            ascii("${ESC}*b${step}Y")
            left -= step
        }
    }

    private fun row(data: ByteArray) {
        ascii("${ESC}*b${data.size}W")
        out.write(data)
    }

    fun finish() = ascii("${ESC}E$UEL@PJL EOJ\r\n$UEL")

    companion object {
        private const val ESC = "\u001B"
        private const val UEL = "\u001B%-12345X"
        private const val FORM_FEED = 0x0C
        private const val WHITE = 0xFF.toByte()
        private const val MAX_TITLE = 60
        private const val MAX_SKIP = 32767

        /** A PCL 5 logical page starts a quarter inch in from the left edge of the paper. */
        private const val LEFT_OFFSET_INCH = 0.25f

        private val CODES = mapOf(
            "a4" to 26, "a3" to 27, "a5" to 25, "a6" to 24, "letter" to 2, "legal" to 3, "executive" to 1,
            "b5jis" to 45, "b5" to 100, "dl" to 90, "env10" to 81, "c5" to 91, "4x6" to 74, "postcard" to 71,
        )

        /** Unknown sizes use the custom paper code. */
        fun paperCode(paper: PaperSize): Int = CODES[paper.id] ?: 101
    }
}
