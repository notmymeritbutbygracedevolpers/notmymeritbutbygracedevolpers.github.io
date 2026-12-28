package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Some pages in colour and some in black and white, in one go and in the right order. */
class PrintPartTest {
    private val plain = PrintSettings(collate = true)
    private fun runs(part: PrintPart, count: Int, settings: PrintSettings = plain) = part.runs(settings, count).map { "${it.copies}${if (it.color == ColorMode.COLOR) "c" else "m"}${it.pages}" }

    @Test fun withoutMarkedPagesNothingChanges() {
        assertEquals(listOf("2c"), runs(PrintPart(2, ColorMode.COLOR), 9))
        assertEquals(listOf("2m"), runs(PrintPart(2, ColorMode.MONO, mono = "1-3"), 9))
        assertEquals("marked pages that are not printed do not count", listOf("1c1-2"), runs(PrintPart(1, ColorMode.COLOR, "1-2", "3-9"), 9))
    }

    @Test fun thePagesComeOutInTheirOrder() {
        assertEquals(listOf("1c1-2", "1m3-6", "1c7"), runs(PrintPart(1, ColorMode.COLOR, mono = "3-6"), 7))
        assertEquals(listOf("1m1", "1c2", "1m3"), runs(PrintPart(1, ColorMode.COLOR, mono = "1,3"), 3))
        assertEquals(listOf("1m"), runs(PrintPart(1, ColorMode.COLOR, mono = "1-3"), 3))
    }

    @Test fun severalCopiesStayTogetherWhenTheyShould() {
        assertEquals(listOf("1c1", "1m2-3", "1c1", "1m2-3"), runs(PrintPart(2, ColorMode.COLOR, mono = "2-3"), 3))
        assertEquals(listOf("2c1", "2m2-3"), runs(PrintPart(2, ColorMode.COLOR, mono = "2-3"), 3, plain.copy(collate = false)))
    }

    @Test fun aSheetIsNeverTakenApart() {
        // Pages 1 and 2 are on one sheet. One of them is in colour, so the whole sheet is.
        assertEquals(listOf("1c1-2", "1m3-5"), runs(PrintPart(1, ColorMode.COLOR, mono = "2-5"), 5, plain.copy(duplex = Duplex.LONG_EDGE)))
        assertEquals(listOf("1m1-2", "1c3-4"), runs(PrintPart(1, ColorMode.COLOR, mono = "1-2,4"), 4, plain.copy(pagesPerSheet = 2)))
        assertEquals(listOf("1c"), runs(PrintPart(1, ColorMode.COLOR, mono = "1-2,4"), 4, plain.copy(booklet = true)))
    }

    @Test fun lastPageFirstAndOddPages() {
        val back = PrintPart(1, ColorMode.COLOR, mono = "1-2").runs(plain.copy(reverseOrder = true), 4)
        assertEquals(listOf("3-4", "1-2"), back.map { it.pages })
        // Each job turns its own pages around, so 4, 3, 2, 1 come out.
        assertEquals(listOf(3, 2, 1, 0), back.flatMap { LayoutEngine.selectPages(4, it.applyTo(plain.copy(reverseOrder = true))) })
        assertEquals(listOf("1c1", "1m3,5"), runs(PrintPart(1, ColorMode.COLOR, mono = "2-5"), 5, plain.copy(pageFilter = PageFilter.ODD)))
    }

    @Test fun everyPageIsPrintedOnce() {
        for (mask in 0 until 128) {
            val grey = (0 until 7).filter { mask shr it and 1 == 1 }
            for (s in listOf(plain, plain.copy(duplex = Duplex.LONG_EDGE), plain.copy(pagesPerSheet = 2), plain.copy(reverseOrder = true))) {
                val parts = PrintPart(1, ColorMode.COLOR, mono = PageTicks.exactly(grey)).runs(s, 7)
                val out = parts.flatMap { p -> LayoutEngine.selectPages(7, p.applyTo(s)) }
                assertEquals("$grey $s", LayoutEngine.selectPages(7, s), out)
                // What was not marked is never printed in black and white.
                for (p in parts) if (p.color == ColorMode.MONO) assertTrue(LayoutEngine.selectPages(7, p.applyTo(s)).all { it in grey })
            }
        }
    }

    @Test fun habitsRememberThePagesAndFitTheDocument() {
        val way = listOf(PrintPart(1, ColorMode.COLOR, mono = "3-13"), PrintPart(2, ColorMode.MONO))
        val known = PrintHabits.learn(emptyList(), listOf("policy:13", "policy"), way, 1)
        assertEquals(listOf(way), PrintHabits.suggest(known, listOf("policy:13"), 13))
        assertTrue("a shorter document has no page 13", PrintHabits.suggest(known, listOf("policy"), 4).isEmpty())
    }

    @Test
    fun aListOfPagesIsWrittenShort() {
        assertEquals("2-10", PageTicks.inOrder((1..9).toList()))
        assertEquals("the order stays", "5,1-3", PageTicks.inOrder(listOf(4, 0, 1, 2)))
        assertEquals("backwards and twice", "3,2,1,1", PageTicks.inOrder(listOf(2, 1, 0, 0)))
        assertEquals("", PageTicks.inOrder(emptyList()))
        for (text in listOf("2-10", "5,1-3", "3,2,1,1")) assertEquals(text, PageTicks.inOrder((PageRange.parse(text, 10) as PageRangeResult.Valid).pages))
    }
}
