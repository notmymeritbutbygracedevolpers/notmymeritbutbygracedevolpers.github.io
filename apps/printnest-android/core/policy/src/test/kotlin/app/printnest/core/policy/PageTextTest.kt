package app.printnest.core.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class PageTextTest {
    /** Every line of [text] becomes a line of the page, with letters of one width. */
    private fun page(text: String) = PageText.of(600f, 800f, text.lines().flatMapIndexed { row, line -> line.mapIndexed { i, c -> Glyph(c.toString(), 20f + i * 5f, 20f + row * 14f, 5f, 10f) } })

    @Test fun wordsAreFoundWhereTheyStand() {
        val page = page("Line 7: renew the policy\nLine 17: renew the Policy No 4711\nLine 70: call")
        assertEquals(listOf(0..1), page.find("Line 7:"))
        // "7" may go on, but "17" and "27" are other numbers.
        assertEquals(listOf(0..1, 12..13), page.find("line 7"))
        assertEquals(listOf(4..4, 9..9), page.find("POLICY"))
        assertEquals(listOf(9..11), page.find("licy  no 47"))
        assertEquals(listOf(11..11), page.find("711"))
        assertEquals(emptyList<IntRange>(), page.find("policy 4711"))
        assertEquals(emptyList<IntRange>(), page.find("call me"))
        assertEquals(emptyList<IntRange>(), page.find("  "))
    }

    @Test fun aSentenceMayGoOnInTheNextLine() {
        assertEquals(listOf(3..5), page("Line 7: renew the policy\nLine 17: call").find("the policy line"))
    }
}
