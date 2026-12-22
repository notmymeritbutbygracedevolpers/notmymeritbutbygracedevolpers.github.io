package app.printnest.render

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfShapeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val objects = "%PDF-1.4\n1 0 obj\n<</Type/Catalog/Pages 2 0 R>>\nendobj\n2 0 obj\n<</Type/Pages/Count 1/Kids[3 0 R]>>\nendobj\n" +
        "3 0 obj\n<</Type/Page/Parent 2 0 R/Contents 4 0 R>>\nendobj\n4 0 obj\n<</Length 40>>\nstream\n${"x".repeat(40)}\nendstream\nendobj\n"
    private val whole = objects + "xref\n0 5\n" + "0000000000 65535 f \n".repeat(5) + "trailer\n<</Root 1 0 R/Size 5>>\nstartxref\n${objects.length}\n%%EOF\n"

    private fun check(expected: PdfShape, text: String) =
        assertEquals("...${text.takeLast(40)}", expected, PdfShape.of(folder.newFile().apply { writeText(text, Charsets.ISO_8859_1) }))

    @Test
    fun goodFilesAreTidy() {
        check(PdfShape.TIDY, whole)
        check(PdfShape.TIDY, whole.trimEnd())
        check(PdfShape.TIDY, "some mail header\n$whole")
        check(PdfShape.TIDY, objects + "5 0 obj\n<</Type/XRef/Size 6>>\nstream\nabc\nendstream\nendobj\nstartxref\n${objects.length}\n%%EOF")
    }

    @Test
    fun onlyTheTableIsDamaged() {
        check(PdfShape.WHOLE, whole.replace("startxref\n${objects.length}", "startxref\n12"))
        check(PdfShape.WHOLE, whole.substringBefore("trailer"))
        check(PdfShape.WHOLE, whole + "<html>".repeat(900))
        check(PdfShape.WHOLE, objects + "5 0 obj\n<</Type/XRef/Size 6>>\nstream\nab")
    }

    @Test
    fun anEndBehindAnObjectNeedsASecondLook() {
        check(PdfShape.OPEN, objects)
        check(PdfShape.OPEN, objects.substringBefore("3 0 obj"))
        check(PdfShape.OPEN, objects + "xr")
    }

    @Test
    fun halfDownloadsAreCut() {
        val stream = objects.indexOf("4 0 obj")
        for (length in listOf(0, 1, 30, objects.indexOf("endobj") + 2, stream + 3, stream + 30, objects.length - 4)) check(PdfShape.CUT, whole.take(length))
        // A picture can be larger than the piece that is looked at first.
        check(PdfShape.CUT, whole.take(stream + 25) + "y".repeat(200_000))
    }
}
