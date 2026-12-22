package app.printnest.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfShapeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val objects = "%PDF-1.4\n1 0 obj\n<</Type/Catalog/Pages 2 0 R>>\nendobj\n2 0 obj\n<</Type/Pages/Count 1/Kids[3 0 R]>>\nendobj\n" +
        "3 0 obj\n<</Type/Page/Parent 2 0 R/Contents 4 0 R>>\nendobj\n4 0 obj\n<</Length 40>>\nstream\n${"x".repeat(40)}\nendstream\nendobj\n"
    private val whole = objects + "xref\n0 5\n" + "0000000000 65535 f \n".repeat(5) + "trailer\n<</Root 1 0 R/Size 5>>\nstartxref\n${objects.length}\n%%EOF\n"

    private fun file(text: String): File = folder.newFile().apply { writeText(text, Charsets.ISO_8859_1) }

    @Test
    fun wholeFilesAreTidy() {
        assertTrue(PdfShape.isTidy(file(whole)))
        assertTrue("without the last line break", PdfShape.isTidy(file(whole.trimEnd())))
        assertTrue("bytes before the PDF", PdfShape.isTidy(file("some mail header\n$whole")))
        val packed = objects + "5 0 obj\n<</Type/XRef/Size 6>>\nstream\nabc\nendstream\nendobj\nstartxref\n${objects.length}\n%%EOF"
        assertTrue("a packed table", PdfShape.isTidy(file(packed)))
    }

    @Test
    fun aMissingOrWrongEndIsNotTidyButNothingIsLost() {
        val answers = listOf(objects, whole.replace("startxref\n${objects.length}", "startxref\n12"), whole.substringBefore("trailer"), whole + "<html>".repeat(900))
        for (text in answers) {
            assertFalse(text.takeLast(40), PdfShape.isTidy(file(text)))
            assertFalse(text.takeLast(40), PdfShape.isCut(file(text)))
        }
        assertFalse("only the packed table is cut", PdfShape.isCut(file(objects + "5 0 obj\n<</Type/XRef/Size 6>>\nstream\nab")))
    }

    @Test
    fun halfDownloadsAreRecognised() {
        val stream = objects.indexOf("4 0 obj")
        for (length in listOf(1, 30, objects.indexOf("endobj") + 2, stream + 3, stream + 30, objects.length - 4)) {
            val part = file(whole.take(length))
            assertFalse("$length", PdfShape.isTidy(part))
            assertTrue("$length", PdfShape.isCut(part))
        }
        // A picture can be larger than the piece that is looked at first.
        assertTrue(PdfShape.isCut(file(whole.take(stream + 25) + "y".repeat(200_000))))
        assertEquals(false, PdfShape.isTidy(file("")))
    }
}
