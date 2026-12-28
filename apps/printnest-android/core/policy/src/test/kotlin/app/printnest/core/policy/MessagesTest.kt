package app.printnest.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
    private val policy = Policy("New India Assurance", PolicyKind.VEHICLE, "76000/1", "GEORGE K V", vehicle = "KL-99-J-2662", expiry = Day(2027, 12, 29), amount = "7,371", type = "Car")

    @Test
    fun theColumnsStandStraight() {
        val text = Messages.policy(policy, "cash", sender = "Agent Person\n94000 00001")
        val lines = text.substringAfter("```").substringBefore("```").lines()
        assertEquals(listOf("Policy       : KL-99-J-2662", "Insurer      : New India Assurance", "Amount       : \u20B97,371/- cash", "Next renewal : 29-12-2027"), lines)
        assertEquals(1, lines.map { it.indexOf(" : ") }.distinct().size)
        assertTrue(text.startsWith("Dear GEORGE K V,"))
        assertTrue(text.endsWith("94000 00001"))
        assertFalse(text.contains("calendar"))
    }

    @Test
    fun whatIsNotKnownIsLeftOut() {
        val text = Messages.policy(Policy(insurer = "X"), "cash")
        assertFalse(text.contains("Amount"))
        assertFalse(text.contains("renewal"))
        assertEquals("", Messages.columns(emptyList()))
        assertEquals("", Messages.calendar(Policy()))
    }

    @Test
    fun remindersFitTheDay() {
        assertTrue(Messages.reminder(policy, Day(2027, 12, 20)).contains("ends on *29-12-2027*"))
        assertTrue(Messages.reminder(policy, Day(2027, 12, 29)).contains("ends *today*"))
        assertTrue(Messages.reminder(policy, Day(2028, 1, 2)).contains("ended on"))
        assertTrue(Messages.reminder(policy.copy(expiry = null), Day(2028, 1, 2)).contains("due for renewal"))
        assertTrue(Messages.reminder(policy.copy(vehicle = "", type = "Health"), Day(2027, 12, 20)).contains("Your *Health insurance*"))
        for (text in listOf(Messages.reminder(policy, Day(2027, 12, 20), Tongue.MALAYALAM), Messages.policy(policy, "G Pay", Tongue.MALAYALAM))) {
            assertTrue(text.contains("29-12-2027") && text.contains("KL-99-J-2662") && text.any { it in '\u0D00'..'\u0D7F' })
        }
    }

    @Test
    fun aCalendarTakesTheReminder() {
        val link = Messages.calendar(policy)
        assertTrue(link.contains("dates=20271222/20271223"))
        assertTrue(link.contains("Insurance%20renewal%20KL-99-J-2662"))
        assertFalse(link.contains(' ') || link.contains('\n'))
        val file = Messages.calendarFile(policy, "abc")
        assertTrue(file.startsWith("BEGIN:VCALENDAR\r\n") && file.endsWith("END:VCALENDAR\r\n"))
        assertTrue(file.contains("DTSTART;VALUE=DATE:20271222"))
        assertTrue(file.contains("DESCRIPTION:GEORGE K V\\nNew India Assurance"))
        assertTrue(Messages.policy(policy, link = true).contains("https://calendar.google.com/"))
    }

    @Test fun correctionsOnTheCoverCount() {
        val read = Policy(insurer = "National Insurance", name = "ANIL VARGHESE K", vehicle = "KL-99-A-1234", amount = "7,371", expiry = Day(2027, 12, 29), mobile = "*******010")
        val cover = CoverFiller.fill(Cover.EMPTY, read)
        assertEquals("nothing was changed, and hidden digits are no number", read, CoverFiller.corrected(read, cover))
        assertEquals(read, CoverFiller.corrected(read, null))
        val better = cover.with(CoverField.MOBILE, CoverFiller.mobile("9999900010")).with(CoverField.NAME, "ANIL VARGHESE KURIAN,").with(CoverField.AMOUNT, AmountStyle.POINT.write("7,400")).with(CoverField.EXPIRY, "Expiry Date\n28/12/2027")
        assertEquals(read.copy(name = "ANIL VARGHESE KURIAN", mobile = "9999900010", amount = "7,400", expiry = Day(2027, 12, 28)), CoverFiller.corrected(read, better))
    }
}
