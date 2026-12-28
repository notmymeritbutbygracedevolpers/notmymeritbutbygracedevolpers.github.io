package app.printnest.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Papers that look a little different from the known ones: other labels, moved cells, amounts only in words. */
class NewLayoutsTest {
    private val pins = PinDirectory.parse("IDUKKI|THODUPUZHA,685584;UDUMBANNOOR,685595\nKOTTAYAM|MANJOOR,686603")

    /** The schedule of New India. [name] draws the cell with the name in its own way. */
    private fun schedule(name: Sheet.() -> Sheet) = listOf(
        Sheet().at(43.2, 53.0, "THE NEW INDIA ASSURANCE CO. LTD.").at(43.2, 70.0, "Private Car Package Policy").at(40.0, 178.8, "POLICY ISSUING OFFICE:").at(200.0, 178.8, "BUSINESS CHANNEL:").at(200.0, 189.0, "NAME: SOME AGENT").at(40.0, 210.8, "KERALA , 685584.").name()
            .at(351.4, 273.0, "Customer ID").at(456.4, 273.0, "PO20000000 (PAN No :NA)").at(40.0, 286.0, "Insured Address").at(143.8, 286.0, "PLATHOTTAM HOUSE UDUMBANNOOR P.O,").at(351.4, 286.0, "Contact Number").at(456.4, 286.0, "/ / XXXXXX7246")
            .at(143.8, 295.0, "THODUPUZHA,IDUKKI ,KERALA, 685595").at(38.0, 361.0, "Period of cover").at(143.8, 361.0, "30/12/2026 12:00:01 AM to 29/12/2027 11:59:59 PM").at(38.0, 416.5, "Registration Number").at(143.8, 416.5, "KL-99-J-2662").page(),
        Sheet().at(38.0, 141.5, "Total Payable in Rs").at(300.0, 141.5, "7,371").at(38.0, 154.5, "Total Payable in Rs(in words):").at(300.0, 154.5, "RUPEES SEVEN THOUSAND THREE HUNDRED SEVENTY-ONE ONLY").page(),
    )

    private fun read(pages: List<PageText>) = checkNotNull(PolicyReader(pages, pins).read()) { "This is a policy" }

    @Test
    fun theNameIsFoundHoweverItIsPrinted() {
        val ways = mapOf<String, Sheet.() -> Sheet>(
            "in its cell" to { at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "GEORGE K V .") },
            "a little lower than its label" to { at(40.0, 268.0, "Insured Name").at(143.8, 273.0, "GEORGE K V") },
            "on two lines beside the label" to { at(40.0, 273.0, "Insured Name").at(143.8, 268.0, "GEORGE KURIAKOSE").at(143.8, 277.2, "PLATHOTTAM") },
            "with a number glued to it" to { at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "GEORGE K V (2100000)") },
            "with his father" to { at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "GEORGE K V S/O VARGHESE") },
            "as a firm" to { at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "M/S GEORGE TRADERS") },
            "with a label that nobody knows" to { at(40.0, 273.0, "Assured party").at(143.8, 273.0, "GEORGE K V") },
            "of the owner" to { at(40.0, 273.0, "Name of the Registered Owner").at(170.0, 273.0, "GEORGE K V") },
            "below its label" to { at(40.0, 258.0, "Name of the Insured").at(40.0, 268.5, "GEORGE K V") },
        )
        for ((way, draw) in ways) {
            val policy = read(schedule(draw))
            assertTrue("$way: ${policy.name}", policy.name.contains("GEORGE"))
            assertFalse("$way: ${policy.name}", policy.name.any { it.isDigit() } || policy.name.contains("VARGHESE") || policy.name.contains("/O"))
            assertEquals(way, "KL-99-J-2662", policy.vehicle)
            assertEquals(way, "685595", policy.pin)
            assertEquals(way, "7,371", policy.amount)
            assertEquals(way, "29/12/2027", policy.expiry.toString())
        }
        assertEquals("M/s GEORGE TRADERS", read(schedule(ways.getValue("as a firm"))).name)
        assertEquals("GEORGE KURIAKOSE PLATHOTTAM", read(schedule(ways.getValue("on two lines beside the label"))).name)
    }

    @Test
    fun theTitlePageAloneIsEnough() {
        val page = Sheet().at(43.2, 49.0, "THE NEW INDIA ASSURANCE CO. LTD.").at(197.6, 228.4, "Policy Number: 76000000000000000000").at(240.0, 340.0, "Insured Details").at(260.0, 352.4, "GEORGE K V .").at(109.4, 367.4, "To: PLATHOTTAM HOUSE UDUMBANNOOR P.O, THODUPUZHA ,KERALA, 685595")
            .at(200.0, 290.0, "Period of Cover").at(200.0, 300.0, "From: 30/12/2026 12:00:01 AM").at(200.0, 310.0, "To: 29/12/2027 11:59:59 PM").page()
        val policy = read(listOf(page))
        assertEquals("GEORGE K V", policy.name)
        assertEquals("29/12/2027", policy.expiry.toString())
    }

    @Test
    fun amountsOnlyInWordsAreRead() {
        val page = Sheet().at(40.0, 40.0, "Some General Insurance Company").at(40.0, 60.0, "Policy No : 3300/1234567/00").at(40.0, 80.0, "Proposer Name : LISA MATHEW").at(40.0, 92.0, "Address : ROSE VILLA, MANJOOR P.O, KOTTAYAM, KERALA 686603")
            .at(40.0, 120.0, "Expiry Date").at(200.0, 120.0, "Vehicle No").at(40.0, 131.0, "28-Dec-2027").at(200.0, 131.0, "KL 99 B 77").at(40.0, 300.0, "Premium payable : Rupees Twelve Thousand Three Hundred and Five Only").page()
        val policy = read(listOf(page))
        assertEquals("12,305", policy.amount)
        assertEquals("28/12/2027", policy.expiry.toString())
        assertEquals("KL-99-B-77", policy.vehicle)
    }

    @Test
    fun aPolicyWithoutAnEndLastsOneYear() {
        val page = Sheet().at(40.0, 40.0, "Some General Insurance Company").at(40.0, 60.0, "Policy No : 3300/1234567/00").at(40.0, 80.0, "Proposer Name : LISA MATHEW").at(40.0, 92.0, "Address : ROSE VILLA, MANJOOR P.O, KOTTAYAM, KERALA 686603")
            .at(40.0, 120.0, "Risk Start Date : 01/03/2027").at(40.0, 140.0, "Total Premium").at(200.0, 140.0, "4,310.00").page()
        val policy = read(listOf(page))
        assertEquals("01/03/2027", policy.start.toString())
        assertEquals("29/02/2028", policy.expiry.toString())
    }

    @Test
    fun aNewBikeIsRenewedWhenItsFirstCoverEnds() {
        val page = Sheet().at(40.0, 40.0, "Some General Insurance Company").at(40.0, 50.0, "Two Wheeler bundled policy").at(40.0, 60.0, "Policy No : 3300/1234567/00").at(40.0, 80.0, "Proposer Name : LISA MATHEW").at(40.0, 92.0, "Address : ROSE VILLA, MANJOOR P.O, KOTTAYAM, KERALA 686603")
            .at(40.0, 120.0, "Third party period : from 05/01/2027 to 04/01/2032").at(40.0, 131.0, "Own damage period : from 05/01/2027 to 04/01/2028").at(40.0, 143.0, "Reg No : KL-99-C-5151").page()
        val policy = read(listOf(page))
        assertEquals("04/01/2028", policy.expiry.toString())
        assertEquals("Bike", policy.type)
    }

    @Test
    fun theTypeIsNamedInOneWord() {
        assertEquals("Car", read(schedule { at(40.0, 273.0, "Insured Name").at(143.8, 273.0, "GEORGE K V") }).type)
        assertEquals("Health", checkNotNull(PolicyReader(Layouts.starHealth()).read()).type)
        assertEquals("Health", checkNotNull(PolicyReader(Layouts.nationalHealth()).read()).type)
        assertEquals("Bike", checkNotNull(PolicyReader(Layouts.nationalPortal()).read()).type)
    }

    // ---- Showing the app where a value stands ----

    private fun strange(name: String, amount: String, end: String, shift: Double = 0.0) = Sheet().at(40.0, 40.0, "Some General Insurance Company").at(40.0, 60.0, "Policy No : 3300/1234567/00").at(40.0, 100.0 + shift, "Party").at(150.0, 100.0 + shift, name).at(40.0, 112.0 + shift, "Address : ROSE VILLA, MANJOOR P.O, KOTTAYAM, KERALA 686603")
        .at(300.0, 200.0 + shift, "You have paid").at(300.0, 214.0 + shift, amount).at(40.0, 240.0 + shift, "Cover lasts until $end").at(40.0, 260.0 + shift, "Reg No : KL-99-C-5151").page()

    private fun wordsOf(page: PageText, text: String) = page.find(text).first().toList()

    @Test
    fun whatWasShownOnceIsFoundOnTheNextPaper() {
        val first = strange("MARY JOHN", "9,120.00", "11/11/2027")
        val insurer = "Some General"
        var lessons = emptyList<Lesson>()
        lessons = Lessons.with(lessons, checkNotNull(Lessons.learn(listOf(first), 0, wordsOf(first, "MARY JOHN"), Taught.NAME, insurer)))
        lessons = Lessons.with(lessons, checkNotNull(Lessons.learn(listOf(first), 0, wordsOf(first, "9,120.00"), Taught.AMOUNT, insurer)))
        lessons = Lessons.with(lessons, checkNotNull(Lessons.learn(listOf(first), 0, wordsOf(first, "11/11/2027"), Taught.EXPIRY, insurer)))
        assertEquals(listOf(Beside.RIGHT, Beside.BELOW, Beside.SAME), lessons.map { it.beside })
        // The phone keeps them as text.
        lessons = Lessons.read(Lessons.write(lessons))
        assertEquals(3, lessons.size)
        val next = strange("P T THOMAS", "14,002.00", "02/05/2028", shift = 31.0)
        val policy = Lessons.use(lessons, listOf(next), Policy(insurer = insurer))
        assertEquals("P T THOMAS", policy.name)
        assertEquals("14,002", policy.amount)
        assertEquals("02/05/2028", policy.expiry.toString())
        // Another insurer has its own places.
        assertEquals("", Lessons.use(lessons, listOf(next), Policy(insurer = "Other")).name)
    }

    @Test
    fun aLessonThatDoesNotFitChangesNothing() {
        val first = strange("MARY JOHN", "9,120.00", "11/11/2027")
        val lesson = checkNotNull(Lessons.learn(listOf(first), 0, wordsOf(first, "9,120.00"), Taught.AMOUNT, "X"))
        val other = Sheet().at(300.0, 200.0, "You have paid").at(300.0, 214.0, "nothing yet").page()
        assertEquals("55", Lessons.use(listOf(lesson), listOf(other), Policy(insurer = "X", amount = "55")).amount)
        assertEquals("55", Lessons.use(listOf(lesson), emptyList(), Policy(insurer = "X", amount = "55")).amount)
        assertEquals(null, Lessons.learn(listOf(first), 0, emptyList(), Taught.AMOUNT, "X"))
        assertEquals(null, Lessons.learn(listOf(first), 7, listOf(1), Taught.AMOUNT, "X"))
    }

    @Test
    fun anAddressIsShownOnSeveralLines() {
        val page = Sheet().at(40.0, 80.0, "Party details").at(150.0, 100.0, "ROSE VILLA, MANJOOR P.O").at(150.0, 110.0, "KOTTAYAM").at(150.0, 120.0, "KERALA 686603").page()
        val lesson = checkNotNull(Lessons.learn(listOf(page), 0, wordsOf(page, "ROSE VILLA, MANJOOR P.O") + wordsOf(page, "KOTTAYAM") + wordsOf(page, "KERALA 686603"), Taught.ADDRESS, "X"))
        assertEquals(3, lesson.lines)
        val policy = Lessons.use(listOf(lesson), listOf(page), Policy(insurer = "X"))
        assertEquals("686603", policy.pin)
        assertEquals("KERALA", policy.state)
        assertEquals("ROSE VILLA", policy.address.first())
    }

    // ---- Numbers and days ----

    @Test
    fun wordsBecomeNumbers() {
        for (n in listOf(5L, 19, 20, 71, 100, 325, 1_167, 7_371, 14_267, 100_000, 119_001, 1_234_567, 23_400_050)) assertEquals(n, Amounts.number(Amounts.words(n)))
        assertEquals(null, Amounts.number("seven apples"))
        assertEquals(null, Amounts.number(""))
    }

    @Test
    fun daysCanBeCounted() {
        var day = Day(1899, 12, 28)
        val start = day.count
        for (i in 0..60_000) {
            assertEquals(start + i, day.count)
            assertEquals(day, Day.of(start + i))
            day = if (day.day < Day.monthLength(day.year, day.month)) day.copy(day = day.day + 1) else if (day.month < 12) Day(day.year, day.month + 1, 1) else Day(day.year + 1, 1, 1)
        }
        assertEquals("28/02/2029", Day(2028, 2, 29).plusYears(1).toString())
        assertEquals(Day(2027, 1, 1), Day(2026, 12, 31).plusDays(1))
        assertEquals(Day(2026, 12, 28), Day.parse("2026-12-28"))
        assertEquals(null, Day.parse("2026-13-28"))
        assertEquals(null, Day.parse("tomorrow"))
        assertEquals("2026-02-03", Day(2026, 2, 3).iso)
        assertNotNull(Day.parse("1966-04-11"))
        assertFalse(Day(1966, 4, 11).isReal)
    }
}
