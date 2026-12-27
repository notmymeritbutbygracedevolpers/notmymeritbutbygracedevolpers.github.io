package app.printnest.convert.office

import app.printnest.core.policy.Glyph
import app.printnest.core.policy.PageText
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

class OfficeWriterTest {
    private fun page(vararg lines: Triple<Float, Float, String>) = PageText.of(595f, 842f, lines.flatMap { (x, y, text) -> text.mapIndexed { i, c -> Glyph(c.toString(), x + i * 5f, y, 5f, 10f, bold = text.startsWith("Total")) } })

    private val pages = listOf(
        page(Triple(40f, 50f, "A letter & <more>"), Triple(40f, 62f, "that goes on \u0D05"), Triple(40f, 120f, "Item"), Triple(300f, 120f, "Amount"), Triple(40f, 134f, "Policy"), Triple(300f, 134f, "1,928.00"), Triple(40f, 148f, "Total"), Triple(300f, 148f, "2,000")),
        page(Triple(40f, 50f, "Second page")),
    )

    private fun check(file: File, vararg names: String): Map<String, String> {
        ZipFile(file).use { zip ->
            val all = zip.entries().asSequence().map { it.name }.toList()
            names.forEach { assertTrue("$it in $all", it in all) }
            return all.filter { it.endsWith(".xml") || it.endsWith(".rels") }.associateWith { n ->
                val text = zip.getInputStream(zip.getEntry(n)).use { String(it.readBytes(), Charsets.UTF_8) }
                assertNotNull(n, DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream()))
                text
            }
        }
    }

    private fun temp(kind: String) = File.createTempFile("export", ".$kind").apply { deleteOnExit() }

    @Test fun wordKeepsParagraphsAndTables() {
        val file = temp("docx").also { OfficeWriter.docx(pages, it) }
        val body = check(file, "[Content_Types].xml", "word/document.xml", "word/styles.xml").getValue("word/document.xml")
        assertTrue("A letter &amp; &lt;more&gt; that goes on \u0D05" in body.replace(Regex("<[^>]*>"), ""))
        assertEquals(1, Regex("<w:tbl>").findAll(body).count())
        assertEquals(3, Regex("<w:tr>").findAll(body).count())
        assertEquals(1, Regex("<w:pageBreakBefore/>").findAll(body).count())
        assertTrue("<w:b/>" in body)
        // The own reader of the app understands it as well.
        assertTrue("1,928.00" in DocxConverter.convert(file).html)
    }

    @Test fun excelGetsRealNumbers() {
        val file = temp("xlsx").also { OfficeWriter.xlsx(pages, it) }
        val sheet = check(file, "xl/workbook.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml").getValue("xl/worksheets/sheet1.xml")
        assertTrue("<v>1928.00</v>" in sheet && "<v>2000</v>" in sheet)
        assertTrue(sheet.contains("<t xml:space=\"preserve\">Item</t>"))
        assertEquals("14267", OfficeWriter.number("Rs. 14,267/-"))
        assertNull(OfficeWriter.number("990000000000000004"))
        assertNull(OfficeWriter.number("0486200000"))
        assertNull(OfficeWriter.number("22/12/2027"))
    }

    @Test fun slidesAndPicturesAreComplete() {
        val slides = check(temp("pptx").also { OfficeWriter.pptx(pages, it) }, "ppt/presentation.xml", "ppt/slides/slide2.xml", "ppt/theme/theme1.xml")
        assertTrue("Second page" in slides.getValue("ppt/slides/slide2.xml"))
        val picture = PagePicture(byteArrayOf(1, 2, 3), 595f, 842f)
        for (file in listOf(temp("pptx").also { OfficeWriter.pptx(listOf(picture), it) } to "ppt/media/page1.jpg", temp("docx").also { OfficeWriter.docx(listOf(picture), it) } to "word/media/page1.jpg")) {
            check(file.first, file.second)
            ZipFile(file.first).use { zip -> assertArrayEquals(picture.jpeg, zip.getInputStream(zip.getEntry(file.second)).use { it.readBytes() }) }
        }
    }

    @Test fun plainTextAndRtf() {
        val text = OfficeWriter.text(pages)
        assertTrue(text, text.startsWith("A letter & <more> that goes on \u0D05\nItem\tAmount\nPolicy\t1,928.00"))
        val rtf = temp("rtf").also { OfficeWriter.rtf(pages, it) }.readText()
        assertTrue(rtf.startsWith("{\\rtf1") && rtf.endsWith("}") && "\\u3333?" in rtf && "\\row" in rtf)
        assertEquals(rtf.count { it == '{' }, rtf.count { it == '}' })
    }
}
