package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FileNamesTest {
    @Test
    fun onlyRealEndingsAreTakenOff() {
        assertEquals("Car-policy", "Car-policy.pdf".withoutEnding())
        assertEquals("Letter 2.1", "Letter 2.1.DOCX".withoutEnding())
        // Names in Kerala often begin with initials.
        assertEquals("K.M. Varghese", "K.M. Varghese".withoutEnding())
        assertEquals("P.J.Joseph", "P.J.Joseph".withoutEnding())
        assertEquals("Policy No. 1234", "Policy No. 1234".withoutEnding())
        assertEquals("", ".pdf".withoutEnding())
    }

    @Test
    fun namesKeepTheirLetters() {
        assertEquals("K.M. Varghese (small)", "K.M. Varghese (small)".asFileName())
        val malayalam = "\u0D06\u0D26\u0D30\u0D3E\u0D1E\u0D4D\u0D1C\u0D32\u0D3F\u0D15\u0D7E"
        assertEquals("the signs around a letter belong to it", malayalam, malayalam.asFileName())
        assertEquals("bill 3_4 _new_", "bill 3/4 \"new\"".asFileName())
        assertEquals("document", " ... ".asFileName())
        assertEquals("a line_break", "a line\nbreak".asFileName())
        assertEquals(60, "x".repeat(200).asFileName().length)
        assertEquals("no half letter at the end", "x".repeat(59), ("x".repeat(59) + "\uD83C\uDF39").asFileName())
    }
}
