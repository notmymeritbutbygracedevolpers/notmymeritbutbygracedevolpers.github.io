package app.printnest.print.ipp

import app.printnest.core.model.Duplex
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.OutputFormat
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterAlert
import app.printnest.core.model.PrinterState
import app.printnest.core.model.Quality
import app.printnest.core.model.StreamLink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.random.Random

class IppCodecTest {
    private fun kw(name: String, vararg v: String) = IppAttribute(name, v.map { IppValue.TextValue(it, IppTag.KEYWORD) })

    /** The Get-Printer-Attributes layout from RFC 8010, written out by hand. */
    @Test fun exactBytes() {
        val message = IppMessage(
            IppOperation.GET_PRINTER_ATTRIBUTES, 1,
            listOf(IppGroup(IppTag.OPERATION, listOf(IppAttribute("attributes-charset", IppValue.TextValue("utf-8", IppTag.CHARSET)), kw("requested-attributes", "a", "bc")))),
        )
        val expected = ByteArrayOutputStream().apply {
            write(byteArrayOf(2, 0, 0, 0x0B, 0, 0, 0, 1, 1))
            write(byteArrayOf(0x47, 0, 18)); write("attributes-charset".toByteArray()); write(byteArrayOf(0, 5)); write("utf-8".toByteArray())
            write(byteArrayOf(0x44, 0, 20)); write("requested-attributes".toByteArray()); write(byteArrayOf(0, 1)); write("a".toByteArray())
            write(byteArrayOf(0x44, 0, 0, 0, 2)); write("bc".toByteArray())
            write(3)
        }.toByteArray()
        assertArrayEquals(expected, IppEncoder.encode(message))
    }

    @Test fun everyValueTypeSurvivesARoundTrip() {
        val attributes = listOf(
            IppAttribute("i", listOf(IppValue.IntValue(-5), IppValue.IntValue(7))),
            IppAttribute("e", IppValue.IntValue(4, IppTag.ENUM)),
            IppAttribute("b", listOf(IppValue.BoolValue(true), IppValue.BoolValue(false))),
            IppAttribute("r", IppValue.Range(1, 99)),
            IppAttribute("res", IppValue.Resolution(600, 1200)),
            IppAttribute("name", IppValue.TextValue("\u0BA4\u0BAE\u0BBF\u0BB4\u0BCD", IppTag.NAME)),
            IppAttribute("lang", IppValue.TextValue("Hallo", IppTag.TEXT, "de")),
            IppAttribute("none", IppValue.Empty(IppTag.NO_VALUE)),
            IppAttribute("raw", IppValue.Bytes(listOf(1, 2, 3), IppTag.OCTET_STRING)),
            IppAttribute(
                "media-col",
                listOf(
                    IppValue.Collection(
                        listOf(
                            IppAttribute("media-size", IppValue.Collection(listOf(IppAttribute("x-dimension", IppValue.IntValue(21000))))),
                            IppAttribute("tags", listOf(IppValue.TextValue("a", IppTag.KEYWORD), IppValue.TextValue("b", IppTag.KEYWORD))),
                        ),
                    ),
                    IppValue.Collection(listOf(IppAttribute("x", IppValue.IntValue(1)))),
                ),
            ),
            kw("after", "still-here"),
        )
        val message = IppMessage(0, 42, listOf(IppGroup(IppTag.OPERATION, emptyList()), IppGroup(IppTag.PRINTER, attributes)))
        assertEquals(message, IppDecoder.decode(IppEncoder.encode(message)))
    }

    @Test fun truncatedInputAlwaysFailsCleanly() {
        val whole = IppEncoder.encode(
            IppMessage(0, 1, listOf(IppGroup(IppTag.PRINTER, listOf(IppAttribute("c", IppValue.Collection(listOf(IppAttribute("m", IppValue.IntValue(1))))), kw("k", "v"))))),
        )
        for (length in 0 until whole.size) {
            try {
                IppDecoder.decode(whole.copyOf(length))
                fail("Accepted a message cut at $length")
            } catch (expected: IppFormatException) {
                assertTrue(expected.message!!.isNotBlank())
            }
        }
    }

    @Test fun randomBytesNeverCrash() {
        val random = Random(7)
        repeat(20_000) {
            val bytes = random.nextBytes(random.nextInt(0, 200))
            if (bytes.size > 9) { bytes[0] = 2; bytes[8] = 4 }
            try { IppDecoder.decode(bytes) } catch (expected: IppFormatException) { assertTrue(expected.message != null) }
        }
    }

    @Test fun deepNestingIsRefused() {
        var value: IppValue = IppValue.IntValue(1)
        repeat(40) { value = IppValue.Collection(listOf(IppAttribute("m", value))) }
        val bytes = IppEncoder.encode(IppMessage(0, 1, listOf(IppGroup(IppTag.PRINTER, listOf(IppAttribute("deep", value))))))
        try { IppDecoder.decode(bytes); fail() } catch (expected: IppFormatException) { assertTrue(expected.message!!.contains("nested")) }
    }

    @Test fun longNamesAreCutOnACharacterBoundary() {
        val cut = IppClient.limitUtf8("\u0BA4".repeat(100), 255)
        assertEquals(85, cut.length)
        assertEquals("ab", IppClient.limitUtf8("ab\uD83D\uDE00", 5))
    }
}

/** Plays back one canned HTTP answer per connection and records what was sent. */
private class ScriptedPrinter(private vararg val answers: ByteArray) : LinkFactory {
    val requests = ArrayList<ByteArrayOutputStream>()
    private var next = 0
    override fun open(): StreamLink {
        val sent = ByteArrayOutputStream().also { requests += it }
        return StreamLink(ByteArrayInputStream(answers[next++]), sent)
    }

    fun requestBody(index: Int): ByteArray {
        val raw = requests[index].toByteArray()
        val text = String(raw, Charsets.ISO_8859_1)
        var pos = text.indexOf("\r\n\r\n") + 4
        val body = ByteArrayOutputStream()
        while (true) {
            val end = text.indexOf("\r\n", pos)
            val size = text.substring(pos, end).toInt(16)
            if (size == 0) break
            body.write(raw, end + 2, size)
            pos = end + 2 + size + 2
        }
        return body.toByteArray()
    }
}

class IppClientTest {
    private fun http(body: ByteArray, status: String = "200 OK", chunked: Boolean = false): ByteArray = ByteArrayOutputStream().apply {
        write("HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 $status\r\nContent-Type: application/ipp\r\n".toByteArray())
        if (chunked) {
            write("Transfer-Encoding: chunked\r\n\r\n".toByteArray())
            body.toList().chunked(7).forEach { part -> write("${part.size.toString(16)};x=1\r\n".toByteArray()); write(part.toByteArray()); write("\r\n".toByteArray()) }
            write("0\r\n\r\n".toByteArray())
        } else {
            write("Content-Length: ${body.size}\r\n\r\n".toByteArray())
            write(body)
        }
    }.toByteArray()

    private fun answer(code: Int, vararg groups: IppGroup) = IppEncoder.encode(IppMessage(code, 1, groups.toList()))
    private fun client(printer: LinkFactory) = IppClient(printer, "ipp://p:631/ipp/print", "ipp/print", "p:631")

    @Test fun printJobStreamsAttributesThenDocument() {
        val printer = ScriptedPrinter(http(answer(0, IppGroup(IppTag.JOB, listOf(IppAttribute("job-id", IppValue.IntValue(17))))), chunked = true))
        val document = Random(1).nextBytes(100_000)
        val id = client(printer).printJob("Test", "application/pdf", listOf(IppAttribute("copies", IppValue.IntValue(2)))) { it.write(document) }
        assertEquals(17, id)
        val body = printer.requestBody(0)
        val message = IppDecoder.decode(body)
        assertEquals(IppOperation.PRINT_JOB, message.code)
        assertEquals(listOf("attributes-charset", "attributes-natural-language", "printer-uri", "requesting-user-name"), message.groups[0].attributes.take(4).map { it.name })
        assertArrayEquals(document, body.copyOfRange(body.size - document.size, body.size))
        assertTrue(String(printer.requests[0].toByteArray(), Charsets.ISO_8859_1).startsWith("POST /ipp/print HTTP/1.1\r\nHost: p:631\r\n"))
    }

    @Test fun fallsBackToIpp11() {
        val printer = ScriptedPrinter(http(answer(IppStatus.SERVER_ERROR_VERSION)), http(answer(0, IppGroup(IppTag.PRINTER, listOf(IppAttribute("printer-state", IppValue.IntValue(3, IppTag.ENUM)))))))
        assertEquals(3, client(printer).getPrinterAttributes().int("printer-state"))
        assertEquals(1, IppDecoder.decode(printer.requestBody(1)).versionMajor)
        assertEquals(1, IppDecoder.decode(printer.requestBody(1)).versionMinor)
    }

    @Test fun errorsAreReadable() {
        val refused = ScriptedPrinter(http(answer(IppStatus.CLIENT_ERROR_DOCUMENT_FORMAT)))
        try { client(refused).printJob("x", "a/b", emptyList()) {}; fail() } catch (e: IppStatusException) { assertTrue(e.message!!.contains("document format")) }
        val missing = ScriptedPrinter(http(ByteArray(0), "404 Not Found"))
        try { client(missing).identify(); fail() } catch (e: HttpStatusException) { assertEquals(404, e.status) }
    }

    @Test fun brokenAnswersEndInIoErrors() {
        val whole = http(answer(0, IppGroup(IppTag.JOB, listOf(IppAttribute("job-id", IppValue.IntValue(1))))))
        for (cut in listOf(0, 3, 20, 40, whole.size - 1)) {
            try { client(ScriptedPrinter(whole.copyOf(cut))).createJob("x", emptyList()); fail("cut $cut") } catch (expected: IOException) { assertTrue(true) }
        }
        try { client(ScriptedPrinter("SSH-2.0-OpenSSH\r\n\r\n".toByteArray())).identify(); fail() } catch (expected: IOException) { assertTrue(true) }
    }
}

class IppMappingTest {
    private fun kw(name: String, vararg v: String) = IppAttribute(name, v.map { IppValue.TextValue(it, IppTag.KEYWORD) })
    private fun num(name: String, vararg v: Int) = IppAttribute(name, v.map { IppValue.IntValue(it) })
    private val group = IppGroup(
        IppTag.PRINTER,
        listOf(
            kw("printer-make-and-model", "Example 5000"), kw("document-format-supported", "application/pdf", "image/pwg-raster"),
            kw("media-ready", "na_letter_8.5x11in"), kw("media-supported", "iso_a4_210x297mm", "na_letter_8.5x11in", "custom_min_10x10mm", "custom_max_900x900mm"),
            IppAttribute("color-supported", IppValue.BoolValue(true)), kw("sides-supported", "one-sided", "two-sided-long-edge"),
            IppAttribute("copies-supported", IppValue.Range(1, 999)), IppAttribute("printer-resolution-supported", listOf(IppValue.Resolution(300, 300), IppValue.Resolution(600, 600))),
            num("print-quality-supported", 3, 4, 5), kw("media-source-supported", "auto", "tray-1"), num("printer-state", 5),
            kw("printer-state-reasons", "media-empty-error", "toner-low-warning"),
            kw("marker-names", "Black", "Colour"), kw("marker-colors", "#000000", "#00FFFF#FF00FF#FFFF00"), num("marker-levels", 40, -2),
            IppAttribute(
                "media-col-ready",
                IppValue.Collection(
                    listOf(IppAttribute("media-size", IppValue.Collection(listOf(num("x-dimension", 10160), num("y-dimension", 15240))))) +
                        listOf("left", "top", "right", "bottom").map { num("media-$it-margin", 0) },
                ),
            ),
        ),
    )

    @Test fun readsCapabilities() {
        val caps = IppMapping.capabilities(group)
        assertEquals("Example 5000", caps.makeAndModel)
        assertEquals("loaded paper comes first and repeats are gone", listOf("letter", "a4"), caps.papers.map { it.id })
        assertTrue(caps.color && caps.duplex)
        assertEquals(999, caps.maxCopies)
        assertEquals(listOf(300, 600), caps.resolutionsDpi)
        assertEquals(listOf(Quality.DRAFT, Quality.NORMAL, Quality.HIGH), caps.qualities)
        assertEquals(listOf("tray-1"), caps.trays)
        assertEquals(setOf("na_index-4x6_4x6in"), caps.borderlessPapers)
    }

    @Test fun readsStatusAndSupplies() {
        val status = IppMapping.status(group)
        assertEquals(PrinterState.STOPPED, status.state)
        assertEquals(listOf(PrinterAlert.PAPER_OUT, PrinterAlert.INK_LOW), status.alerts)
        assertEquals("Out of paper", status.label)
        assertEquals(40, status.supplies[0].percent)
        assertNull("unknown levels are not shown as a number", status.supplies[1].percent)
        assertEquals("#00FFFF", status.supplies[1].colorHex)
    }

    @Test fun jobAttributesFollowThePrinter() {
        val caps = IppMapping.capabilities(group).copy(pageRanges = true)
        val sent = IppMapping.jobAttributes(PrintSettings(duplex = Duplex.LONG_EDGE), caps, OutputFormat.PDF, 3, listOf(0, 1, 4), originalPdf = true)
        fun find(name: String) = sent.first { it.name == name }
        assertEquals(3, find("copies").ints.single())
        assertEquals(listOf(IppValue.Range(1, 2), IppValue.Range(5, 5)), find("page-ranges").values)
        assertEquals("two-sided-long-edge", find("sides").strings.single())
        assertEquals("fit", find("print-scaling").strings.single())
        val mono = caps.copy(color = false, duplex = false)
        val rendered = IppMapping.jobAttributes(PrintSettings(), mono, OutputFormat.PWG_RASTER, 1, null, originalPdf = false)
        assertFalse(rendered.any { it.name in setOf("copies", "sides", "print-color-mode", "page-ranges") })
        assertEquals("none", rendered.first { it.name == "print-scaling" }.strings.single())
    }
}
