package app.printnest.scan.epson

import app.printnest.core.model.ByteLink
import app.printnest.core.model.StreamLink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A scanner made of a list of answers. It notes everything it is told. */
private class Glass(private val busy: Int = 0, private val ending: String = "#peni0002480i0003504", private val parts: List<ByteArray> = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5)), private val able: String = CAPA, private val told: String = INFO) : ScanWire {
    val heard = ArrayList<String>()
    private val out = ArrayDeque<ByteArray>()
    private var refusals = busy
    private var payload = false
    private var next = 0
    var closed = false

    override fun send(data: ByteArray, answer: Int) {
        val text = String(data, Charsets.ISO_8859_1)
        heard += text
        when {
            payload -> { payload = false; out += block("PARA", "#parOK  ") }
            text == "\u001CX" -> out += if (refusals-- > 0) byteArrayOf(0x15) else byteArrayOf(0x06)
            text.startsWith("PARA") -> payload = true
            text.startsWith("INFO") -> { out += block("INFO", "", told.length); out += told.toByteArray(Charsets.ISO_8859_1) }
            text.startsWith("CAPA") -> { out += block("CAPA", "", able.length); out += able.toByteArray(Charsets.ISO_8859_1) }
            text.startsWith("IMG ") -> if (next < parts.size) { out += block("IMG ", "", parts[next].size); out += parts[next++] } else out += block("IMG ", ending)
            else -> out += block(text.take(4), "")
        }
    }

    override fun receive(count: Int): ByteArray = if (count == 0) ByteArray(0) else out.removeFirst().also { assertEquals(count, it.size) }
    override fun fetch(count: Int): ByteArray = receive(count)
    override fun close() { closed = true }

    private fun block(word: String, facts: String, more: Int = 0) = ("$word" + "x%07x".format(more) + facts + "#---").toByteArray(Charsets.ISO_8859_1).copyOf(64)

    companion object {
        const val INFO = "#PRDh00cL3150 Series#VERh0041.00#S/Nh005AB#CD#FB AREAi0000850i0001170#FB RESOi0001200#---"
        const val CAPA = "#COLLISTC024M008M001#FMTLISTRAW JPG #RSMLISTd075d150d300d600i0001200#---"
    }
}

class EpsonScannerTest {
    private val whole = ScanArea(0f, 0f, 210f, 297f)

    @Test fun readsWhatTheScannerSaysAboutItself() {
        val glass = Glass(busy = 2)
        var waited = 0L
        val details = EpsonScanner(glass) { waited += it }.open()
        assertEquals(ScannerDetails("L3150 Series", 850, 1170, listOf(75, 150, 300, 600, 1200), color = true, feeder = false), details)
        assertEquals(2_000L, waited)
        assertEquals(300, details.nearest(400))
        assertEquals(75, details.nearest(50))
        // A glass without any size cannot be drawn on the screen. The answer is damaged, and the usual size is taken.
        assertEquals(850 to 1170, EpsonScanner(Glass(told = Glass.INFO.replace("i0001170", "i0000000"))).open().let { it.width to it.height })
    }

    @Test fun aRangeOfResolutionsBecomesTheUsualSteps() {
        val details = EpsonScanner(Glass(able = "#RSMRANGi0000050i0000600#---")).open()
        assertEquals(listOf(75, 100, 150, 200, 300, 400, 600), details.resolutions)
    }

    @Test fun scansThePageAndSaysGoodbye() {
        val glass = Glass()
        val sink = ByteArrayOutputStream()
        var seen = 0L
        EpsonScanner(glass).use { s -> assertEquals(ScannedSize(2480, 3504), s.scan(s.open(), EpsonScanJob(300, true, whole), sink, { seen = it })) }
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), sink.toByteArray())
        assertEquals(5L, seen)
        val words = glass.heard.single { it.startsWith("#FB ") }
        assertTrue(words, words.startsWith("#FB #COLC024#FMTJPG #JPGd095#GMMUG18#RSMd300#RSSd300#BSZi1048576#ACQi0000000i0000000i0002480i0003507#GMTRED h100"))
        assertEquals(words.length, glass.heard[glass.heard.indexOf(words) - 1].drop(5).toInt(16))
        assertEquals("FIN x0000000", glass.heard.last())
        assertTrue(glass.closed)
    }

    @Test fun aStoppedScanIsCalledOff() {
        val glass = Glass()
        val e = assertThrows(EpsonScanException::class.java) { EpsonScanner(glass).use { s -> s.scan(s.open(), EpsonScanJob(300, false, whole), ByteArrayOutputStream(), stopped = { true }) } }
        assertEquals(EpsonScanException.Kind.CANCELLED, e.kind)
        assertEquals(listOf("CAN x0000000", "FIN x0000000"), glass.heard.takeLast(2))
    }

    @Test fun problemsOfTheScannerAreNamed() {
        fun problem(ending: String) = assertThrows(EpsonScanException::class.java) {
            EpsonScanner(Glass(ending = ending, parts = emptyList())).use { s -> s.scan(s.open(), EpsonScanJob(300, true, whole), ByteArrayOutputStream()) }
        }.kind
        assertEquals(EpsonScanException.Kind.COVER_OPEN, problem("#errFB  OPN "))
        assertEquals(EpsonScanException.Kind.NO_PAPER, problem("#errADF PE  "))
        assertEquals(EpsonScanException.Kind.CANCELLED, problem("#atnCAN "))
        assertEquals(EpsonScanException.Kind.OLD, assertThrows(EpsonScanException::class.java) { EpsonScanner(Glass(able = "#FMTLISTRAW #---")).open() }.kind)
        assertEquals(EpsonScanException.Kind.BUSY, assertThrows(EpsonScanException::class.java) { EpsonScanner(Glass(busy = 99)) {}.open() }.kind)
    }

    @Test fun theAreaStaysOnTheGlassAndItsWidthFitsTheScanner() {
        val details = ScannerDetails("", 850, 1170, listOf(300), color = true, feeder = false)
        assertArrayEquals(intArrayOf(0, 0, 2544, 3510), EpsonScanner.pixels(details, EpsonScanJob(300, true, ScanArea(-5f, 0f, 400f, 400f))))
        assertArrayEquals(intArrayOf(1181, 590, 1008, 637), EpsonScanner.pixels(details, EpsonScanJob(300, true, ScanArea(100f, 50f, 85.6f, 54f))))
    }

    @Test fun marksInsideDataDoNotStartANewFact() {
        val facts = Esci2.facts("#S/Nh005AB#CD#ADFTYPEPAGE#---#XYZ".toByteArray())
        assertEquals(listOf("S/N", "ADF"), facts.map { it.name })
        assertEquals("AB#CD", facts[0].words())
    }

    @Test fun theNetworkVersionPacksAndUnpacks() {
        fun packet(kind: Int, body: ByteArray) = byteArrayOf('I'.code.toByte(), 'S'.code.toByte(), (kind shr 8).toByte(), kind.toByte(), 0, 12, 0, 0, 0, body.size.toByte(), 0, 0) + body
        val answers = packet(0x8000, ByteArray(5)) + packet(0xA100, byteArrayOf(6)) + packet(0xA000, byteArrayOf(6)) + packet(0xA000, byteArrayOf(1, 2)) + packet(0xA000, byteArrayOf(3))
        val sent = ByteArrayOutputStream()
        val wire = NetworkWire(StreamLink(ByteArrayInputStream(answers), sent))
        wire.greet()
        sent.reset()
        wire.send(byteArrayOf(0x1C, 0x58), 1)
        assertArrayEquals(byteArrayOf(6), wire.receive(1))
        assertArrayEquals(packet(0x2000, byteArrayOf(0, 0, 0, 2, 0, 0, 0, 1, 0x1C, 0x58)), sent.toByteArray())
        assertArrayEquals(byteArrayOf(1, 2, 3), wire.fetch(3))
    }

    @Test fun theHeightInThePictureIsCorrected() {
        val head = byteArrayOf(-1, -40, -1, -32, 0, 4, 9, 9, -1, -64, 0, 17, 8, 0, 100, 0, 50, 3, 1, 0x22, 0)
        assertEquals(ScannedSize(50, 100), JpegHead.size(head))
        assertTrue(JpegHead.correct(head, 80))
        assertEquals(ScannedSize(50, 80), JpegHead.size(head))
        assertFalse(JpegHead.correct(head, 80))
        assertNull(JpegHead.size(byteArrayOf(1, 2, 3, 4)))
    }

    /** A scanner that still waits in the middle of an earlier conversation. */
    private class OldVisit : ByteLink {
        val asked = ArrayList<String>()
        private val answers = ArrayDeque<ByteArray>()
        private var inside = true

        override val output = object : OutputStream() {
            override fun write(b: Int) = throw IOException("One byte at a time")
            override fun write(b: ByteArray, off: Int, len: Int) {
                val text = String(b, off, len, Charsets.ISO_8859_1)
                asked += text.trim()
                if (text.startsWith("FIN ")) inside = false
                answers += if (text.length > 2) block(text.take(4)) else if (inside) block("UNKN") else byteArrayOf(6)
            }
        }
        override val input = object : InputStream() {
            override fun read(): Int = throw IOException("One byte at a time")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val first = answers.removeFirst()
                val n = minOf(len, first.size)
                first.copyInto(b, off, 0, n)
                if (n < first.size) answers.addFirst(first.copyOfRange(n, first.size))
                return n
            }
        }

        fun forget() = answers.clear()
        override fun close() = Unit
        private fun block(word: String) = "%-4sx0000000".format(word).toByteArray(Charsets.ISO_8859_1).copyOf(64)
    }

    @Test fun aVisitThatWasCutOffIsEndedFirst() {
        val link = OldVisit()
        EpsonScanner(CableWire(link, link::forget)) {}.use { it.open() }
        assertEquals(listOf("X", "FIN x0000000", "X", "INFOx0000000", "CAPAx0000000", "FIN x0000000"), link.asked)
    }
}
