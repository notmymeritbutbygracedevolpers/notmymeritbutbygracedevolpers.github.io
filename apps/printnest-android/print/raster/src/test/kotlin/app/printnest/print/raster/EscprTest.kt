package app.printnest.print.raster

import app.printnest.core.model.EpsonPaperType
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.Quality
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.LocalDateTime

/** One command of an ESC/P-R stream. */
class EscprCommand(val name: String, val data: ByteArray) {
    val numbers: ByteBuffer get() = ByteBuffer.wrap(data)
}

/** Takes an ESC/P-R stream apart. Written from the format alone, it shares no code with the encoder. */
object EscprReader {
    fun read(stream: ByteArray): List<EscprCommand> {
        val b = ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN)
        val out = ArrayList<EscprCommand>()
        val hello = "\u0000\u0000\u0000\u001B\u0001@EJL 1284.4\n@EJL     \n".toByteArray(Charsets.ISO_8859_1)
        assertArrayEquals("leaves packet mode first", hello, take(b, hello.size))
        var remote = false
        while (b.hasRemaining()) {
            if (remote && b.get(b.position()) != ESC) {
                out += EscprCommand(String(take(b, 2)), take(b, b.short.toInt()))
                continue
            }
            assertEquals("every command starts with escape", ESC, b.get())
            when (val kind = b.get().toInt().toChar()) {
                '\u0000' -> { take(b, 2); remote = false }
                '@' -> out += EscprCommand("reset", ByteArray(0))
                '(' -> { b.get(); val name = String(take(b, b.short.toInt())).trim('\u0000'); out += EscprCommand(name, ByteArray(0)); remote = name.startsWith("REMOTE") }
                else -> { val length = b.int; out += EscprCommand("$kind:" + String(take(b, 4)), take(b, length)) }
            }
        }
        return out
    }

    /** The pixels of every page, white where nothing was sent. */
    fun pages(commands: List<EscprCommand>): List<ByteArray> {
        val job = commands.first { it.name == "j:setj" }.numbers
        val width = job.getInt(12)
        val height = job.getInt(16)
        val pages = ArrayList<ByteArray>()
        for (c in commands) {
            if (c.name == "p:sttp") pages += ByteArray(width * height * 3) { -1 }
            if (c.name == "d:dsnd") row(c.numbers, width).copyInto(pages.last(), c.numbers.getShort(2).toInt() * width * 3)
        }
        return pages
    }

    private fun row(b: ByteBuffer, width: Int): ByteArray {
        val packed = b.get(4).toInt() == 1
        val size = b.getShort(5).toInt() and 0xFFFF
        b.position(7)
        assertEquals(size, b.remaining())
        val row = ByteBuffer.allocate(width * 3)
        while (b.hasRemaining()) {
            if (!packed) { row.put(b); break }
            val count = b.get().toInt() and 0xFF
            if (count >= 128) { val pixel = take(b, 3); repeat(257 - count) { row.put(pixel) } } else row.put(take(b, (count + 1) * 3))
        }
        assertEquals("a row fills the width", 0, row.remaining())
        return row.array()
    }

    private fun take(b: ByteBuffer, n: Int) = ByteArray(n).also { b.get(it) }
    private const val ESC: Byte = 0x1B
}

class EscprTest {
    private val clock = LocalDateTime.of(2026, 12, 22, 9, 5, 7)

    private fun encode(area: EscprArea, type: EpsonPaperType, quality: Quality, color: Boolean, vararg pages: PageRaster): ByteArray {
        val out = ByteArrayOutputStream()
        EscprEncoder(out, area, type, quality, color, pages.size, clock).run {
            start()
            pages.forEach { writePage(it) }
            finish()
        }
        return out.toByteArray()
    }

    /** The test picture, placed where the printer can reach. The unprintable edge is filled with red, which must never arrive. */
    private fun picture(area: EscprArea, channels: Int): ArrayRaster {
        val row = area.canvasWidth * channels
        val data = ByteArray(row * area.canvasHeight)
        for (y in 0 until area.canvasHeight) for (x in 0 until area.canvasWidth) {
            val px = x - area.skipX
            val py = y - area.skipY
            val inside = px in 0 until area.width && py in 0 until area.height
            val on = (px / 9 + py / 7) % 5 == 0 && py % 200 > 40
            val color = when {
                !inside -> intArrayOf(255, 0, 0)
                on -> intArrayOf((px * 3 + py) % 256, (px / 4 + py * 5) % 256, (px + py) / 8 % 256)
                else -> intArrayOf(255, 255, 255)
            }
            for (c in 0 until channels) data[y * row + x * channels + c] = color[c].toByte()
        }
        return ArrayRaster(area.canvasWidth, area.canvasHeight, channels, EscprArea.DPI, 97, data)
    }

    /** The clock is the only part that differs from run to run. */
    private fun fingerprint(stream: ByteArray): String {
        val at = String(stream, 0, 200, Charsets.ISO_8859_1).indexOf("TI") + 4
        stream.fill(0, at, at + 8)
        return MessageDigest.getInstance("SHA-256").digest(stream).joinToString("") { "%02x".format(it) }
    }

    /** The expected values were made with Epson's own driver for the L3150 from the same pictures. */
    @Test fun sameBytesAsEpsonsDriver() {
        val a6 = EscprArea.of(Papers.A6, borderless = false)
        val page = picture(a6, 3)
        assertEquals("0abaf80edc480235f22ebfe27c0837c03c68b06165c36c115c39d915c72f1394", fingerprint(encode(a6, EpsonPaperType.PLAIN, Quality.NORMAL, true, page, page)))
        val edge = EscprArea.of(Papers.PHOTO_4X6, borderless = true)
        assertEquals("42f426f2c30e4b4e77addf99f5d3db8ddd6c1a2f2f522b1cec7a88d154c9a477", fingerprint(encode(edge, EpsonPaperType.PREMIUM_GLOSSY, Quality.HIGH, true, picture(edge, 3))))
        val a5 = EscprArea.of(Papers.A5, borderless = false)
        val grey = picture(a5, 1)
        assertEquals("a5f5768133b0526b0ef08d4f6741ff68083541fe0034db04e7b713bf292d961c", fingerprint(encode(a5, EpsonPaperType.MATTE, Quality.HIGH, false, grey, grey, grey)))
    }

    /** Paper and printable area in dots, as Epson's driver sends them. */
    @Test fun knowsWhereThePrinterCanReach() {
        fun check(paper: PaperSize, borderless: Boolean, vararg expected: Int) {
            val a = EscprArea.of(paper, borderless)
            assertEquals(paper.label, expected.toList(), listOf(a.paperWidth, a.paperHeight, a.top, a.left, a.width, a.height))
        }
        check(Papers.A4, false, 2976, 4209, 42, 42, 2892, 4125)
        check(Papers.LETTER, false, 3060, 3960, 42, 42, 2976, 3876)
        check(Papers.LEGAL, false, 3060, 5040, 42, 42, 2976, 4956)
        check(Papers.PHOTO_5X7, false, 1800, 2522, 42, 42, 1716, 2438)
        check(Papers.PHOTO_WIDE, false, 1440, 2560, 42, 42, 1356, 2476)
        check(Papers.B5_JIS, false, 2580, 3643, 42, 42, 2496, 3559)
        check(Papers.ENV_10, false, 1485, 3420, 42, 70, 1345, 3095)
        check(Papers.ENV_C6, false, 1616, 2296, 42, 70, 1476, 1971)
        check(Papers.PHOTO_L, true, 1261, 1800, -42, -36, 1333, 1912)
        check(Papers.POSTCARD, true, 1417, 2098, -42, -36, 1489, 2210)
    }

    @Test fun everyPixelArrivesOnceAndTheEdgeStaysClean() {
        val area = EscprArea.of(Papers.A6, borderless = false)
        val noise = ArrayRaster.mixed(area.canvasWidth, area.canvasHeight, 3, seed = 11)
        val commands = EscprReader.read(encode(area, EpsonPaperType.PLAIN, Quality.NORMAL, true, noise))
        val expected = ByteArray(area.width * area.height * 3)
        for (y in 0 until area.height) System.arraycopy(noise.data, ((y + area.skipY) * area.canvasWidth + area.skipX) * 3, expected, y * area.width * 3, area.width * 3)
        assertArrayEquals(expected, EscprReader.pages(commands).single())
        assertEquals("rows are sent once", commands.count { it.name == "d:dsnd" }, commands.filter { it.name == "d:dsnd" }.map { it.numbers.getShort(2) }.distinct().size)
    }

    @Test fun printerLearnsHowManyPagesFollow() {
        val area = EscprArea.of(Papers.PHOTO_L, borderless = false)
        val blank = BlankRaster(area.canvasWidth, area.canvasHeight, EscprArea.DPI, 3)
        val commands = EscprReader.read(encode(area, EpsonPaperType.PLAIN, Quality.NORMAL, true, blank, blank, blank, blank))
        assertEquals(listOf(2, 2, 1, 0), commands.filter { it.name == "p:setn" }.map { it.data[0].toInt() })
        assertEquals("white rows are not sent", 0, commands.count { it.name == "d:dsnd" })
        assertEquals(4, commands.count { it.name == "p:endp" })
    }

    /** A cancelled job must leave the printer ready: the page, the job and the mode are all closed. */
    @Test fun stoppingInTheMiddleOfAPageEndsTheJobProperly() {
        val area = EscprArea.of(Papers.A6, borderless = false)
        val source = ArrayRaster.mixed(area.canvasWidth, area.canvasHeight, 3)
        val stopping = object : PageRaster by source {
            override fun read(y: Int, rows: Int, buffer: ByteArray) {
                check(y < 700) { "stop" }
                source.read(y, rows, buffer)
            }
        }
        val out = ByteArrayOutputStream()
        val encoder = EscprEncoder(out, area, EpsonPaperType.PLAIN, Quality.NORMAL, true, 1, clock)
        encoder.start()
        assertTrue(runCatching { encoder.writePage(stopping) }.isFailure)
        encoder.finish()
        encoder.finish()
        val names = EscprReader.read(out.toByteArray()).map { it.name }
        assertTrue(names.count { it == "d:dsnd" } > 100)
        assertEquals(listOf("p:endp", "j:endj", "reset", "REMOTE1", "JE"), names.takeLast(5))
    }
}
