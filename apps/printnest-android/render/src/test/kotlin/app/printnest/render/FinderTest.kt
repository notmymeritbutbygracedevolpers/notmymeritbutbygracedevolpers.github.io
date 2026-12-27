package app.printnest.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuadFinderTest {
    private val w = 150
    private val h = 200

    /** A pale sheet with lines of text on a desk, with camera noise and uneven light. */
    private fun photo(xs: List<Float>, ys: List<Float>, desk: Int, paper: Int, noise: Int): IntArray {
        val r = Random(5)
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val inside = (0..3).all { k ->
                val n = (k + 1) % 4
                (xs[n] - xs[k]) * w * (y - ys[k] * h) - (ys[n] - ys[k]) * h * (x - xs[k] * w) > 0
            }
            val text = inside && y % 12 in 4..5 && x % 5 != 0 && x > w * 0.35 && x < w * 0.65
            val light = (x - w / 2) / 6
            ((if (text) paper - 110 else if (inside) paper else desk) + light + r.nextInt(-noise, noise + 1)).coerceIn(0, 255)
        }
    }

    private fun check(xs: List<Float>, ys: List<Float>, desk: Int, paper: Int, noise: Int) {
        val found = QuadFinder.find(photo(xs, ys, desk, paper, noise), w, h)
        assertNotNull("sheet not found", found)
        for (i in 0..3) {
            assertEquals("corner $i x", xs[i], found!!.xs[i], 0.03f)
            assertEquals("corner $i y", ys[i], found.ys[i], 0.03f)
        }
    }

    @Test
    fun findsStraightTiltedAndDistantSheets() {
        check(listOf(0.15f, 0.85f, 0.85f, 0.15f), listOf(0.12f, 0.12f, 0.88f, 0.88f), 70, 225, 6)
        check(listOf(0.2f, 0.8f, 0.92f, 0.08f), listOf(0.15f, 0.18f, 0.9f, 0.86f), 90, 230, 8)
        check(listOf(0.22f, 0.86f, 0.78f, 0.12f), listOf(0.1f, 0.2f, 0.9f, 0.8f), 60, 200, 10)
    }

    @Test
    fun worksForDarkSheetsOnAPaleTable() = check(listOf(0.15f, 0.85f, 0.9f, 0.1f), listOf(0.2f, 0.2f, 0.85f, 0.85f), 220, 90, 6)

    @Test
    fun admitsWhenThereIsNoSheet() {
        assertNull(QuadFinder.find(IntArray(w * h) { 128 }, w, h))
        val r = Random(2)
        assertNull(QuadFinder.find(IntArray(w * h) { r.nextInt(90, 160) }, w, h))
        assertNull(QuadFinder.find(IntArray(4), 2, 2))
    }

    @Test
    fun movingACornerStaysInsideThePicture() {
        val q = Quad.FULL.moved(2, 1.4f, -0.2f)
        assertEquals(1f, q.xs[2], 0f)
        assertEquals(0f, q.ys[2], 0f)
    }
}

class FileKindTest {
    private fun kind(name: String, mime: String?, head: String) = FileKind.detect(name, mime, head.toByteArray(Charsets.ISO_8859_1))

    @Test
    fun contentsWinOverNames() {
        assertEquals(FileKind.PDF, kind("photo.jpg", "image/jpeg", "%PDF-1.7"))
        assertEquals(FileKind.IMAGE, kind("file", null, "\u0089PNG\r\n\u001a\n"))
        assertEquals(FileKind.RTF, kind("letter.doc", "application/msword", "{\\rtf1\\ansi Hello}"))
        assertEquals(FileKind.IMAGE, kind("fax.tif", null, "II*\u0000\u0008\u0000\u0000\u0000\u0010"))
        assertEquals(FileKind.DOCX, kind("x.bin", null, "PK\u0003\u0004....word/document.xml"))
        assertEquals(FileKind.OLD_OFFICE, kind("a.docx", null, "\u00D0\u00CF\u0011\u00E0"))
        assertEquals(FileKind.XLSX, kind("a.xlsx", null, "PK\u0003\u0004[Content_Types].xml"))
    }

    @Test
    fun fallsBackSensibly() {
        assertEquals(FileKind.TEXT, kind("notes", null, "Just words"))
        assertEquals(FileKind.CSV, kind("a.csv", "text/plain", "a,b"))
        assertEquals(FileKind.UNKNOWN, kind("a.zip", "application/zip", "PK\u0003\u0004"))
        assertEquals(FileKind.UNKNOWN, kind("a.bin", null, "\u0000\u0001\u0002\u0003\u0000\u0001"))
        assertTrue(kind("BM notes.txt", null, "BM is a text file that starts with BM") == FileKind.TEXT)
    }
}
