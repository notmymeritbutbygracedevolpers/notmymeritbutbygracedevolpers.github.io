package app.printnest.print.escpos

import app.printnest.core.model.Dither
import app.printnest.core.model.Papers
import app.printnest.print.raster.PageRaster
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** A test card: border, diagonal and a solid block. */
private class Card(override val width: Int, override val height: Int) : PageRaster {
    override val dpi = 203
    override val channels = 1
    override val bandRows = 50

    fun black(x: Int, y: Int): Boolean =
        x == 0 || y == 0 || x == width - 1 || y == height - 1 || x == y || (x in 40..80 && y in 100..180)

    override fun read(y: Int, rows: Int, buffer: ByteArray) {
        for (r in 0 until rows) {
            for (x in 0 until width) buffer[r * width + x] = if (black(x, y + r)) 0 else -1
        }
    }

    fun bits() = BooleanArray(width * height) { black(it % width, it / width) }
}

/** Turns an ESC/POS byte stream back into an image and fails on anything unexpected. */
private class EscPosReader(private val data: ByteArray, private val width: Int) {
    private val dots = ArrayList<Boolean>()
    private var i = 0
    private fun next() = data[i++].toInt() and 0xFF

    fun read(): BooleanArray {
        while (i < data.size) {
            when (val c = next()) {
                0x1B -> escape(next().toChar())
                0x1D -> group(next().toChar())
                else -> error("stray byte $c")
            }
        }
        return dots.toBooleanArray()
    }

    private fun escape(op: Char) {
        when (op) {
            '@' -> Unit
            'd' -> next()
            else -> error("ESC $op")
        }
    }

    private fun group(op: Char) {
        when (op) {
            'v' -> image()
            'V' -> repeat(2) { next() }
            else -> error("GS $op")
        }
    }

    private fun image() {
        check(next() == '0'.code && next() == 0)
        val bytes = next() or (next() shl 8)
        val rows = next() or (next() shl 8)
        repeat(rows) {
            val row = List(bytes) { next() }
            for (x in 0 until width) dots += row[x / 8] and (0x80 shr (x % 8)) != 0
        }
    }
}

class ThermalTest {
    @Test
    fun receiptDecodesToTheSourceAtBothWidths() {
        for (width in listOf(HeadWidth.MM_58, HeadWidth.MM_80)) {
            val card = Card(width, 300)
            val out = ByteArrayOutputStream()
            EscPosEncoder(out, Dither.THRESHOLD, 128, cut = true).apply {
                start()
                writePage(card)
            }
            assertArrayEquals(card.bits(), EscPosReader(out.toByteArray(), width).read())
        }
    }

    @Test
    fun exactBytesForATinyImage() {
        val tiny = object : PageRaster {
            override val width = 8
            override val height = 1
            override val dpi = 203
            override val channels = 1
            override val bandRows = 1
            override fun read(y: Int, rows: Int, buffer: ByteArray) {
                for (x in 0 until 8) buffer[x] = if (x % 2 == 0) 0 else -1
            }
        }
        val out = ByteArrayOutputStream()
        EscPosEncoder(out, Dither.THRESHOLD, 128, cut = false).apply {
            start()
            writePage(tiny)
        }
        val expected = byteArrayOf(0x1B, 0x40, 0x1D, 0x76, 0x30, 0, 1, 0, 1, 0, 0xAA.toByte(), 0x1B, 0x64, 4)
        assertArrayEquals(expected, out.toByteArray())
    }

    @Test
    fun labelsCarryTheRightAmountOfData() {
        val card = Card(400, 200)
        val stream = ByteArrayOutputStream()
        TsplEncoder(stream, Dither.THRESHOLD, 128).writePage(card, Papers.LABEL_50X25, 2)
        val tspl = stream.toByteArray()
        val text = String(tspl, Charsets.ISO_8859_1)
        val marker = "BITMAP 0,0,50,200,0,"
        val tail = "\r\nPRINT 1,2\r\n"
        assertTrue(text.startsWith("SIZE 50 mm,25 mm\r\nGAP 3 mm,0 mm\r\n"))
        assertTrue(text.endsWith(tail))
        val start = text.indexOf(marker) + marker.length
        assertEquals(50 * 200, tspl.size - start - tail.length)
        assertEquals("the first row is a black border, and black is zero", 0, tspl[start].toInt())

        val zplStream = ByteArrayOutputStream()
        ZplEncoder(zplStream, Dither.THRESHOLD, 128).writePage(card, 1)
        val zpl = zplStream.toString()
        assertTrue(zpl.startsWith("^XA^PW400^LL200^FO0,0^GFA,10000,10000,50,"))
        assertEquals(20_000, zpl.substringAfter(",10000,50,").substringBefore("^FS").count { it.isLetterOrDigit() })
    }

    @Test
    fun headWidths() {
        assertEquals(384, HeadWidth.forPaper(Papers.ROLL_58))
        assertEquals(576, HeadWidth.forPaper(Papers.ROLL_80))
    }
}
