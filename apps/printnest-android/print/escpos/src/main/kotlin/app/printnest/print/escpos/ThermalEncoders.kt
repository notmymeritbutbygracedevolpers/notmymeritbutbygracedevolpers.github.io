package app.printnest.print.escpos

import app.printnest.core.model.Dither
import app.printnest.core.model.PaperSize
import app.printnest.print.raster.PageRaster
import app.printnest.print.raster.RowDitherer
import app.printnest.print.raster.forEachRow
import app.printnest.print.raster.toGrey
import java.io.OutputStream

/** Common print head widths. Every one of them can be changed per printer. */
object HeadWidth {
    const val MM_58 = 384
    const val MM_80 = 576

    fun forPaper(paper: PaperSize): Int = if (paper.widthMm >= 70f) MM_80 else MM_58
}

private fun OutputStream.bytes(vararg values: Int) = write(ByteArray(values.size) { values[it].toByte() })

/**
 * ESC/POS receipts as raster images (`GS v 0`). Text is drawn as an image too,
 * so Tamil, Hindi, Malayalam and Telugu print correctly on any head.
 */
class EscPosEncoder(
    private val out: OutputStream,
    private val dither: Dither,
    private val threshold: Int,
    private val cut: Boolean,
    private val feedLines: Int = 4,
) {
    fun start() = out.bytes(ESC, '@'.code)

    fun writePage(raster: PageRaster) {
        val ditherer = RowDitherer(raster.width, dither, threshold)
        val rowBytes = ditherer.bytesPerRow
        val grey = ByteArray(raster.width)
        val block = ByteArray(rowBytes * BLOCK_ROWS)
        var rows = 0
        raster.forEachRow { _, row ->
            toGrey(row, raster.channels, raster.width, grey)
            ditherer.process(grey, block, rows * rowBytes)
            if (++rows == BLOCK_ROWS) {
                writeBlock(block, rowBytes, rows)
                rows = 0
            }
        }
        if (rows > 0) writeBlock(block, rowBytes, rows)
        out.bytes(ESC, 'd'.code, feedLines)
        if (cut) out.bytes(GS, 'V'.code, 66, 0)
    }

    private fun writeBlock(block: ByteArray, rowBytes: Int, rows: Int) {
        out.bytes(GS, 'v'.code, '0'.code, 0, rowBytes and 0xFF, rowBytes shr 8, rows and 0xFF, rows shr 8)
        out.write(block, 0, rowBytes * rows)
        out.flush()
    }

    private companion object {
        const val ESC = 0x1B
        const val GS = 0x1D

        /** Small blocks suit printers with little memory. */
        const val BLOCK_ROWS = 128
    }
}

/** TSPL labels, used by most low-cost label printers. A zero bit is black in this language. */
class TsplEncoder(private val out: OutputStream, private val dither: Dither, private val threshold: Int, private val gapMm: Float = 3f) {
    fun writePage(raster: PageRaster, paper: PaperSize, copies: Int) {
        val ditherer = RowDitherer(raster.width, dither, threshold)
        val head = "SIZE ${fmt(paper.widthMm)} mm,${fmt(paper.heightMm)} mm\r\nGAP ${fmt(gapMm)} mm,0 mm\r\nDIRECTION 1\r\nCLS\r\n" +
            "BITMAP 0,0,${ditherer.bytesPerRow},${raster.height},0,"
        out.write(head.toByteArray(Charsets.US_ASCII))
        val grey = ByteArray(raster.width)
        val bits = ByteArray(ditherer.bytesPerRow)
        raster.forEachRow { _, row ->
            toGrey(row, raster.channels, raster.width, grey)
            ditherer.process(grey, bits)
            for (i in bits.indices) bits[i] = bits[i].toInt().inv().toByte()
            out.write(bits)
        }
        out.write("\r\nPRINT 1,$copies\r\n".toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private fun fmt(value: Float): String = if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
}

/** ZPL II labels with the image as hexadecimal text. */
class ZplEncoder(private val out: OutputStream, private val dither: Dither, private val threshold: Int) {
    fun writePage(raster: PageRaster, copies: Int) {
        val ditherer = RowDitherer(raster.width, dither, threshold)
        val total = ditherer.bytesPerRow * raster.height
        out.write("^XA^PW${raster.width}^LL${raster.height}^FO0,0^GFA,$total,$total,${ditherer.bytesPerRow},".toByteArray(Charsets.US_ASCII))
        val grey = ByteArray(raster.width)
        val bits = ByteArray(ditherer.bytesPerRow)
        val text = ByteArray(bits.size * 2 + 1)
        raster.forEachRow { _, row ->
            toGrey(row, raster.channels, raster.width, grey)
            ditherer.process(grey, bits)
            for (i in bits.indices) {
                val v = bits[i].toInt() and 0xFF
                text[i * 2] = HEX[v shr 4]
                text[i * 2 + 1] = HEX[v and 15]
            }
            text[text.size - 1] = '\n'.code.toByte()
            out.write(text)
        }
        out.write("^FS^PQ$copies^XZ\r\n".toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    private companion object {
        val HEX = "0123456789ABCDEF".toByteArray(Charsets.US_ASCII)
    }
}
