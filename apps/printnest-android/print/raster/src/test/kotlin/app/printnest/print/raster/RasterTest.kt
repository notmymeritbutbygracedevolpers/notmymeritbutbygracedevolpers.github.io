package app.printnest.print.raster

import app.printnest.core.model.Dither
import app.printnest.core.model.Duplex
import app.printnest.core.model.Papers
import app.printnest.core.model.Quality
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Inflater
import kotlin.random.Random

/** Whole page held in memory, for tests only. */
class ArrayRaster(
    override val width: Int,
    override val height: Int,
    override val channels: Int,
    override val dpi: Int = 300,
    override val bandRows: Int = 7,
    val data: ByteArray,
) : PageRaster {
    override fun read(y: Int, rows: Int, buffer: ByteArray) {
        System.arraycopy(data, y * rowBytes, buffer, 0, rows * rowBytes)
    }

    companion object {
        /** Runs, noise, repeated rows and white space: every path through the compressor. */
        fun mixed(width: Int, height: Int, channels: Int, seed: Int = 3): ArrayRaster {
            val r = Random(seed)
            val rowBytes = width * channels
            val data = ByteArray(rowBytes * height)
            var row = ByteArray(rowBytes) { -1 }
            for (y in 0 until height) {
                if (r.nextInt(4) != 0) row = randomRow(r, width, channels)
                row.copyInto(data, y * rowBytes)
            }
            return ArrayRaster(width, height, channels, data = data)
        }

        private fun randomRow(r: Random, width: Int, channels: Int): ByteArray {
            val row = ByteArray(width * channels)
            var x = 0
            while (x < width) {
                val run = minOf(width - x, if (r.nextBoolean()) 1 else r.nextInt(1, 300))
                val pixel = r.nextBytes(channels)
                repeat(run) { i -> pixel.copyInto(row, (x + i) * channels) }
                x += run
            }
            return row
        }
    }
}

/** Independent decoder for the row coding that PWG Raster and Apple Raster share. */
fun decodeRows(input: ByteBuffer, width: Int, height: Int, channels: Int): ByteArray {
    val rowBytes = width * channels
    val out = ByteArray(rowBytes * height)
    var y = 0
    while (y < height) {
        val repeats = (input.get().toInt() and 0xFF) + 1
        val row = ByteArray(rowBytes)
        var x = 0
        while (x < rowBytes) {
            val code = input.get().toInt() and 0xFF
            check(code != 128) { "128 is reserved" }
            if (code < 128) {
                val pixel = ByteArray(channels).also { input.get(it) }
                repeat(code + 1) {
                    pixel.copyInto(row, x)
                    x += channels
                }
            } else {
                val n = (257 - code) * channels
                input.get(row, x, n)
                x += n
            }
        }
        repeat(repeats) {
            row.copyInto(out, y * rowBytes)
            y++
        }
    }
    check(y == height) { "row repeats ran past the page" }
    return out
}

fun unpackBits(data: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < data.size) {
        val n = data[i++].toInt()
        if (n >= 0) {
            out.write(data, i, n + 1)
            i += n + 1
        } else {
            repeat(1 - n) { out.write(data[i].toInt()) }
            i++
        }
    }
    return out.toByteArray()
}

class PwgAndUrfTest {
    private fun job(pages: Int, duplex: Duplex = Duplex.NONE, back: SheetBack = SheetBack.NORMAL) =
        RasterJob(Papers.A4, duplex, Quality.NORMAL, pages, back)

    @Test
    fun pwgRoundTripAndHeader() {
        for (channels in listOf(1, 3)) {
            for (width in listOf(1, 2, 127, 128, 129, 500)) checkPwg(ArrayRaster.mixed(width, 600, channels))
        }
    }

    private fun checkPwg(page: ArrayRaster) {
        val stream = ByteArrayOutputStream()
        PwgRasterEncoder(stream, job(1)).apply {
            start()
            writePage(page)
        }
        val bytes = stream.toByteArray()
        val b = ByteBuffer.wrap(bytes)
        val h = 4
        assertEquals("RaS2", String(bytes, 0, 4))
        assertEquals("PwgRaster", String(bytes, h, 9))
        assertEquals(300, b.getInt(h + 276))
        assertEquals(page.width, b.getInt(h + 372))
        assertEquals(600, b.getInt(h + 376))
        assertEquals(8, b.getInt(h + 384))
        assertEquals(8 * page.channels, b.getInt(h + 388))
        assertEquals(page.rowBytes, b.getInt(h + 392))
        assertEquals(if (page.channels == 1) 18 else 19, b.getInt(h + 400))
        assertEquals(1, b.getInt(h + 452))
        assertEquals("iso_a4_210x297mm", String(bytes, h + 1732, 16))
        b.position(h + 1796)
        assertArrayEquals(page.data, decodeRows(b, page.width, 600, page.channels))
        assertEquals("no stray bytes", 0, b.remaining())
    }

    @Test
    fun urfRoundTripAndHeader() {
        val pages = listOf(ArrayRaster.mixed(333, 270, 3, 5), ArrayRaster.mixed(333, 270, 3, 6))
        val stream = ByteArrayOutputStream()
        UrfEncoder(stream, job(2, Duplex.LONG_EDGE)).apply {
            start()
            pages.forEach { writePage(it) }
        }
        val b = ByteBuffer.wrap(stream.toByteArray())
        assertEquals("UNIRAST\u0000", String(ByteArray(8).also { b.get(it) }))
        assertEquals(2, b.getInt())
        for (page in pages) {
            val at = b.position()
            assertEquals(listOf(24, 1, 3, 4), (0..3).map { b.get(at + it).toInt() })
            assertEquals(333, b.getInt(at + 12))
            assertEquals(270, b.getInt(at + 16))
            assertEquals(300, b.getInt(at + 20))
            b.position(at + 32)
            assertArrayEquals(page.data, decodeRows(b, 333, 270, 3))
        }
        assertEquals(0, b.remaining())
    }

    @Test
    fun backSidesAreTurnedTheWayThePrinterAsks() {
        val front = ArrayRaster.mixed(40, 20, 1, 1)
        val back = ArrayRaster.mixed(40, 20, 1, 2)
        val stream = ByteArrayOutputStream()
        PwgRasterEncoder(stream, job(2, Duplex.LONG_EDGE, SheetBack.ROTATED)).apply {
            start()
            writePage(front)
            writePage(back)
        }
        val b = ByteBuffer.wrap(stream.toByteArray())
        b.position(4 + 1796)
        assertArrayEquals("front stays as it is", front.data, decodeRows(b, 40, 20, 1))
        val header = b.position()
        assertEquals(-1, b.getInt(header + 456))
        assertEquals(-1, b.getInt(header + 460))
        b.position(header + 1796)
        assertArrayEquals(back.data.reversedArray(), decodeRows(b, 40, 20, 1))
    }

    @Test
    fun mirrorsWorkAcrossBandEdges() {
        val page = ArrayRaster.mixed(11, 23, 3, 9)
        val flipped = ByteArrayOutputStream()
        MirroredRaster(page, mirrorX = false, mirrorY = true).forEachRow { _, row -> flipped.write(row) }
        val expected = (22 downTo 0).flatMap { y -> page.data.copyOfRange(y * 33, (y + 1) * 33).toList() }.toByteArray()
        assertArrayEquals(expected, flipped.toByteArray())
    }
}

class DitherAndPackBitsTest {
    @Test
    fun packBitsRoundTrip() {
        val r = Random(4)
        repeat(2_000) {
            val source = ByteArray(r.nextInt(0, 700)) { if (r.nextInt(3) == 0) r.nextInt().toByte() else 0 }
            val packed = PackBits.encode(source)
            assertArrayEquals(source, unpackBits(packed))
            assertTrue(packed.size <= source.size + source.size / 128 + 2)
        }
    }

    @Test
    fun ditherKeepsAverageBrightness() {
        for (mode in listOf(Dither.FLOYD_STEINBERG, Dither.ORDERED)) {
            for (level in listOf(32, 128, 220)) {
                val ditherer = RowDitherer(256, mode)
                val bits = ByteArray(32)
                var black = 0
                repeat(256) {
                    ditherer.process(ByteArray(256) { level.toByte() }, bits)
                    black += bits.sumOf { Integer.bitCount(it.toInt() and 0xFF) }
                }
                assertEquals("$mode at $level", 1 - level / 255.0, black / 65536.0, 0.02)
            }
        }
    }

    @Test
    fun ditherExtremesAreClean() {
        for (mode in Dither.entries) {
            val bits = ByteArray(2)
            RowDitherer(13, mode).process(ByteArray(13) { -1 }, bits)
            assertArrayEquals("$mode white", byteArrayOf(0, 0), bits)
            RowDitherer(13, mode).process(ByteArray(13), bits)
            assertArrayEquals("$mode black", byteArrayOf(-1, 0xF8.toByte()), bits)
        }
    }
}

/** Reads the PCL subset the encoder may use and rebuilds each page. Anything else is an error. */
class PclReader(private val data: ByteArray) {
    class Page(val width: Int, val rows: MutableList<ByteArray>, val colour: Boolean)

    val pages = ArrayList<Page>()
    val setup = ArrayList<String>()
    private var i = 0

    fun read(): PclReader {
        val headEnd = String(data, Charsets.ISO_8859_1).indexOf("LANGUAGE=PCL\r\n")
        check(headEnd > 0) { "no PJL header" }
        i = headEnd + "LANGUAGE=PCL\r\n".length
        var page = Page(0, ArrayList(), false)
        var width = 0
        var colour = false
        while (true) {
            val c = data[i++].toInt()
            if (c == 0x0C) {
                pages += page
                colour = false
                continue
            }
            check(c == 0x1B) { "stray byte $c at ${i - 1}" }
            when (data[i].toInt().toChar()) {
                'E' -> i++
                '%' -> return this
                else -> for ((command, value) in sequence()) {
                    when (command) {
                        "*vW" -> {
                            assertArrayEquals(byteArrayOf(0, 3, 0, 8, 8, 8), take(value))
                            colour = true
                        }
                        "*rS" -> width = value
                        "*rA" -> page = Page(width, ArrayList(), colour)
                        "*bY" -> repeat(value) { page.rows += ByteArray(0) }
                        "*bW" -> page.rows += unpackBits(take(value))
                        else -> setup += "$command=$value"
                    }
                }
            }
        }
    }

    /** One escape sequence, including the combined form such as `ESC &l0o0e0L`. */
    private fun sequence(): List<Pair<String, Int>> {
        val group = "${data[i].toInt().toChar()}${data[i + 1].toInt().toChar()}"
        i += 2
        val out = ArrayList<Pair<String, Int>>()
        while (true) {
            val start = i
            while (data[i].toInt().toChar() in "0123456789+-") i++
            val value = String(data, start, i - start, Charsets.US_ASCII).ifEmpty { "0" }.toInt()
            val end = data[i++].toInt().toChar()
            out += group + end.uppercaseChar() to value
            if (end.isUpperCase()) return out
        }
    }

    private fun take(n: Int): ByteArray = data.copyOfRange(i, i + n).also { i += n }
}

class PclTest {
    private val left = 75

    @Test
    fun blackPagesDecodeToTheSource() {
        val width = 600
        val black = { x: Int, y: Int -> (x / 40 + y / 40) % 2 == 0 && y !in 80..140 }
        val source = ArrayRaster(width, 200, 1, data = ByteArray(width * 200) { if (black(it % width, it / width)) 0 else -1 })
        val pcl = encode(Duplex.LONG_EDGE, source, source)
        assertEquals(2, pcl.pages.size)
        assertTrue(pcl.setup.containsAll(listOf("&lA=26", "&lS=1", "&lO=0", "&lE=0", "&lL=0", "*tR=300", "*bM=2")))
        for (page in pcl.pages) {
            assertEquals(width - 2 * left, page.width)
            page.rows.forEachIndexed { y, row ->
                for (x in 0 until page.width) {
                    val bit = row.getOrElse(x / 8) { 0 }.toInt() and (0x80 shr (x % 8)) != 0
                    assertEquals("dot $x,$y", black(x + left, y), bit)
                }
            }
        }
    }

    @Test
    fun colourPagesDecodeToTheSource() {
        val source = ArrayRaster.mixed(400, 90, 3, 8)
        val page = encode(Duplex.NONE, source).pages.single()
        assertTrue(page.colour)
        val white = ByteArray(page.width * 3) { -1 }
        page.rows.forEachIndexed { y, row ->
            val from = y * source.rowBytes + left * 3
            assertArrayEquals("row $y", source.data.copyOfRange(from, from + page.width * 3), if (row.isEmpty()) white else row)
        }
    }

    private fun encode(duplex: Duplex, vararg pages: ArrayRaster): PclReader {
        val out = ByteArrayOutputStream()
        PclEncoder(out, "Quote\" and \u0BA4", Papers.A4, duplex, 300, Dither.THRESHOLD).apply {
            start()
            pages.forEach { writePage(it) }
            finish()
        }
        assertTrue(out.toString("ISO-8859-1").startsWith("\u001B%-12345X@PJL JOB NAME=\"Quote and \"\r\n"))
        return PclReader(out.toByteArray()).read()
    }
}

class PostScriptTest {
    @Test
    fun ascii85MatchesAKnownVector() {
        val out = ByteArrayOutputStream()
        Ascii85Stream(out).apply {
            write("Man sure.".toByteArray())
            finish()
        }
        assertEquals("9jqo^F*2M7/c~>", out.toString())
        val zeros = ByteArrayOutputStream()
        Ascii85Stream(zeros).apply {
            write(ByteArray(4))
            finish()
        }
        assertEquals("z~>", zeros.toString())
    }

    @Test
    fun imageDataDecodesToTheSource() {
        val source = ArrayRaster.mixed(301, 97, 3, 2)
        val out = ByteArrayOutputStream()
        PostScriptEncoder(out, "T(x)", Papers.A4, Duplex.SHORT_EDGE, 1).apply {
            start()
            writePage(source)
            finish()
        }
        val text = out.toString("US-ASCII")
        assertTrue(text.contains("%%Title: (Tx)") && text.contains("/PageSize [595.28 841.89]") && text.contains("/Tumble true"))
        assertTrue(text.contains("/Width 301 /Height 97 ") && text.contains("/ImageMatrix [301 0 0 -97 0 97]"))
        val inflater = Inflater().apply { setInput(decode85(text.substringAfter(">> image\n").substringBefore("~>"))) }
        val pixels = ByteArray(source.data.size + 1)
        assertEquals(source.data.size, inflater.inflate(pixels))
        assertTrue(inflater.finished())
        assertArrayEquals(source.data, pixels.copyOf(source.data.size))
        inflater.end()
    }

    private fun decode85(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        val group = ArrayList<Int>()
        fun flush(count: Int) {
            var v = 0L
            for (i in 0 until 5) v = v * 85 + group.getOrElse(i) { 84 }
            for (i in 0 until count) out.write((v shr (24 - 8 * i)).toInt() and 0xFF)
            group.clear()
        }
        for (c in text) {
            when {
                c == '\n' -> Unit
                c == 'z' -> out.write(ByteArray(4))
                else -> {
                    group += c.code - 33
                    if (group.size == 5) flush(4)
                }
            }
        }
        if (group.isNotEmpty()) flush(group.size - 1)
        return out.toByteArray()
    }
}
