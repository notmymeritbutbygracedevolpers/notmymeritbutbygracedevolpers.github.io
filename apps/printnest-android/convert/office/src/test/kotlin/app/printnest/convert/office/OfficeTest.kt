package app.printnest.convert.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ExcelNumbersTest {
    private fun f(value: Double, code: String) = ExcelNumbers.format(value, code)

    @Test
    fun commonFormats() {
        assertEquals("42", f(42.0, "General"))
        assertEquals("0.1", f(0.1, "General"))
        assertEquals("1,234,567.89", f(1234567.891, "#,##0.00"))
        assertEquals("-5.0", f(-5.0, "0.0"))
        assertEquals("(1,200)", f(-1200.0, "#,##0;(#,##0)"))
        assertEquals("12.5%", f(0.125, "0.0%"))
        assertEquals("0.50", f(0.5, "0.00"))
        assertEquals(".5", f(0.5, "#.##"))
        assertEquals("007", f(7.0, "000"))
        assertEquals("\u20B92,755.00", f(2755.0, "\"\u20B9\"#,##0.00"))
        assertEquals("\u20B9 99", f(99.0, "[\$\u20B9-4009]\\ 0"))
        assertEquals("1.2K", f(1234.0, "0.0,\"K\""))
        assertEquals("0", f(-0.2, "0"))
    }

    @Test
    fun damagedNumbersAndFormats() {
        assertEquals("#NUM!", f(Double.POSITIVE_INFINITY, "0.00"))
        assertEquals("#NUM!", f(Double.NaN, "General"))
        assertEquals("5", f(5.0, "[>=1.2.3]0;0.0"))
    }

    @Test
    fun indianGrouping() {
        val code = "[>=10000000]##\\,##\\,##\\,##0;[>=100000]##\\,##\\,##0;##,##0"
        assertEquals("12,34,568", f(1234568.0, code))
        assertEquals("1,23,45,678", f(12345678.0, code))
        assertEquals("99,999", f(99999.0, code))
        assertEquals("5", f(5.0, code))
    }

    @Test
    fun datesAndTimes() {
        assertEquals("20-Dec-2026", f(46376.0, "dd-mmm-yyyy"))
        assertEquals("20/12/2026", f(46376.0, "dd/mm/yyyy"))
        assertEquals("1:05 PM", f(46376.0 + 13.0 / 24 + 5.0 / 1440, "h:mm AM/PM"))
        assertEquals("30:00:00", f(1.25, "[h]:mm:ss"))
        assertEquals("05:09", f(5.0 / 1440 + 9.0 / 86400, "mm:ss"))
        assertEquals("1/1/00", f(1.0, "d/m/yy"))
    }
}

class ConverterTest {
    private fun sample(name: String) = File(checkNotNull(javaClass.classLoader?.getResource(name)).toURI())

    /** A copy of a sample in which one part has been changed. */
    private fun changed(name: String, part: String, change: (String) -> String): File {
        val out = File.createTempFile("changed", name).apply { deleteOnExit() }
        ZipFile(sample(name)).use { zip ->
            ZipOutputStream(out.outputStream()).use { target ->
                for (entry in zip.entries()) {
                    val bytes = zip.getInputStream(entry).readBytes()
                    target.putNextEntry(ZipEntry(entry.name))
                    target.write(if (entry.name == part) change(String(bytes)).also { check(it != String(bytes)) }.toByteArray() else bytes)
                }
            }
        }
        return out
    }

    @Test
    fun oddColumnsAndValuesInASheet() {
        val odd = changed("sample.xlsx", "xl/worksheets/sheet1.xml") { x ->
            x.replace(Regex("<col [^>]*/>"), "<col min=\"0\" max=\"3\" width=\"12\"/>").replace("<v>2755</v>", "<v>1e999</v>")
        }
        assertTrue(XlsxConverter.convert(odd).html.contains("#NUM!"))
    }

    @Test
    fun docx() {
        val doc = DocxConverter.convert(sample("sample.docx"))
        assertEquals(210f, doc.pageWidthMm, 0.5f)
        assertTrue(doc.html.contains("Community Health Report") && doc.html.contains("\u0BB5\u0BA3\u0B95\u0BCD\u0B95\u0BAE\u0BCD"))
        assertTrue("text is escaped", doc.html.contains("&lt;tag&gt; &amp; &quot;quote&quot;"))
        assertTrue("merged cells", doc.html.contains("colspan=\"2\"") && doc.html.contains("rowspan=\"2\""))
        assertTrue("picture", doc.html.contains("data:image/png;base64,"))
        assertTrue("numbered list", doc.html.contains(">3.</span>"))
        assertTrue("page break", doc.html.contains("break-after:page"))
    }

    @Test
    fun xlsx() {
        val sheet = XlsxConverter.convert(sample("sample.xlsx"))
        assertTrue(sheet.html.contains("\u20B91,234,567.89") && sheet.html.contains("22-Dec-2026") && sheet.html.contains("Second sheet"))
        assertFalse("hidden sheets stay hidden", sheet.html.contains(">Hidden<"))
        val price = Regex("<td style=\"([^\"]*)\">1,234,567\\.89</td>").findAll(sheet.html).map { it.groupValues[1] }.first()
        assertTrue("a wide number is made smaller, never cut", Regex("font-size").findAll(price).count() == 2)
    }

    @Test
    fun pptx() {
        val show = PptxConverter.convert(sample("sample.pptx"))
        assertTrue(show.fixedPages)
        assertEquals(3, Regex("class=\"s\"").findAll(show.html).count())
        assertTrue(show.html.contains("Postnatal Care"))
        assertTrue(show.html.contains("background:#e61e6e", ignoreCase = true) && show.html.contains("background:#ebf5ff", ignoreCase = true))
    }

    @Test
    fun damagedFilesGiveAClearError() {
        val bad = File.createTempFile("bad", ".docx").apply { writeText("not a zip"); deleteOnExit() }
        for (convert in listOf(DocxConverter::convert, XlsxConverter::convert, PptxConverter::convert)) {
            try {
                convert(bad)
                fail()
            } catch (expected: OfficeFormatException) {
                assertTrue(expected.message!!.isNotBlank())
            }
        }
        try {
            DocxConverter.convert(sample("sample.xlsx"))
            fail("a spreadsheet is not a document")
        } catch (expected: OfficeFormatException) {
            assertTrue(expected.message!!.contains("text part"))
        }
    }

    @Test
    fun csvKeepsQuotedCells() {
        val rows = CsvConverter.parse("Name;Note\r\n\"Priya; A\";\"She said \"\"ok\"\"\"\r\nRavi;\"two\nlines\"")
        assertEquals(listOf(listOf("Name", "Note"), listOf("Priya; A", "She said \"ok\""), listOf("Ravi", "two\nlines")), rows)
    }

    @Test
    fun markdownEscapesAndFormats() {
        val html = MarkdownConverter.body("# A <b>\n\n**x** and *y*\n\n- one\n- two\n\n| a | b |\n|---|---|\n| 1 | 2 |")
        assertTrue(html.contains("<h1>A &lt;b&gt;</h1>") && html.contains("<b>x</b> and <i>y</i>") && html.contains("<td>2</td>"))
        assertEquals(2, Regex("<li").findAll(html).count())
    }

    @Test
    fun textEncodings() {
        val tamil = "\u0BA4\u0BAE\u0BBF\u0BB4\u0BCD text"
        assertEquals("UTF-8" to tamil, TextDecoder.decode(tamil.toByteArray()).let { it.encoding to it.text })
        assertEquals("UTF-16LE" to "Hello there", TextDecoder.decode("Hello there".toByteArray(Charsets.UTF_16LE)).let { it.encoding to it.text })
        assertEquals("UTF-16BE", TextDecoder.decode(byteArrayOf(-2, -1) + "Hi".toByteArray(Charsets.UTF_16BE)).encoding)
        assertEquals("caf\u00E9", TextDecoder.decode(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte())).text)
        assertEquals("", TextDecoder.decode(ByteArray(0)).text)
    }
}
