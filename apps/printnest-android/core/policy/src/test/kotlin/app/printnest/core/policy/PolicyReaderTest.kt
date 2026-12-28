package app.printnest.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyReaderTest {
    private fun read(pages: List<PageText>) = checkNotNull(PolicyReader(pages, PinDirectory.kerala).read()) { "Not seen as a policy" }

    private fun check(p: Policy, name: String, lines: List<String>, pin: String, vehicle: String, expiry: Day, amount: String, mobile: String) {
        assertEquals(name, p.name)
        assertEquals(lines, AddressPieces.lines(p.address))
        assertEquals("KERALA" to pin, p.state to p.pin)
        assertEquals(vehicle, p.vehicle)
        assertEquals(expiry, p.expiry)
        assertEquals(amount to true, p.amount to p.amountChecked)
        assertEquals(mobile, p.mobile)
    }

    @Test fun nationalMotorWithTheFullNumberFromTheCertificate() = read(Layouts.nationalMotor()).let {
        assertEquals("National Insurance", it.insurer)
        assertEquals("111222333444555666", it.number)
        assertEquals(PolicyKind.VEHICLE, it.kind)
        assertEquals(Day(2026, 12, 23), it.start)
        check(it, "ASHA THOMAS", listOf("VELLARAPALLIL HOUSE,", "PARATHODE P.O,", "KANJIRAPPALLY KOTTAYAM,"), "686512", "KL-99-J-1234", Day(2027, 12, 22), "14,267", "9999900010")
    }

    @Test fun nationalTwoWheelerFromThePortal() =
        check(read(Layouts.nationalPortal()), "Mr BABU K R", listOf("PUTHENPURACKAL HOUSE,", "PARATHODE P.O,", "KANJIRAPPALLY,KOTTAYAM,"), "686512", "KL-99-F-8119", Day(2027, 12, 29), "1,928", "********36")

    @Test fun nationalHealth() = read(Layouts.nationalHealth()).let {
        assertEquals(PolicyKind.HEALTH, it.kind)
        check(it, "MR ANIL K V", listOf("KUNNEL HOUSE,", "PARATHODE P.O,", "KANJIRAPPALLY,MUNDAKAYAM,KOTTAYAM,"), "686513", "", Day(2026, 12, 22), "12,636", "********84")
    }

    @Test fun unitedIndia() =
        check(read(Layouts.united()), "MR SHAJI PAUL", listOf("MELEDATHU HOUSE,", "NEAR SCHOOL PALA RAMAPURAM,", "KOTTAYAM,"), "686576", "KL-35-A-7404", Day(2027, 7, 9), "3,477", "******8544")

    @Test fun newIndia() = check(read(Layouts.newIndia()), "LEENA MATHEW", listOf("PLATHOTTAM HOUSE,", "MANJOOR,", "KOTTAYAM,"), "686603", "KL-99-2662", Day(2027, 8, 28), "5,748", "******7246")

    @Test fun starHealth() = read(Layouts.starHealth()).let {
        assertEquals(PolicyKind.HEALTH to "Star Health", it.kind to it.insurer)
        check(it, "SUNIL JOSE", listOf("KALLARACKAL HOUSE,", "PARATHODE,", "MUNDAKAYAM,KOTTAYAM,KANJIRAPPALLY TALUK,"), "686513", "", Day(2027, 5, 12), "18,370", "9999900020")
    }

    @Test fun otherPapersAreNoPolicies() {
        assertNull(PolicyReader(listOf(Sheet().at(20.0, 40.0, "Minutes of the meeting").page())).read())
        assertNull(PolicyReader(listOf(Sheet().at(20.0, 40.0, "Our insurance policy is to wear a helmet").page())).read())
        assertNull(PolicyReader(emptyList()).read())
    }

    /** The button for printing waits until it is known whether a paper is a policy. All others must be put aside quickly. */
    @Test fun otherPapersArePutAsideEarly() {
        val policies = listOf(Layouts.nationalMotor(), Layouts.nationalPortal(), Layouts.nationalHealth(), Layouts.united(), Layouts.newIndia(), Layouts.starHealth())
        policies.forEachIndexed { i, pages -> assertTrue("layout $i", PolicyReader.likely(pages.take(2))) }
        assertFalse(PolicyReader.likely(listOf(Sheet().at(20.0, 40.0, "Minutes of the meeting").page(), Sheet().at(20.0, 40.0, "The roof has to be repaired").page())))
        assertFalse(PolicyReader.likely(emptyList()))
    }

    @Test fun theCoverIsFilledTheWayTheOriginalLooks() {
        val before = Cover.EMPTY.with(AgentSeal("1", "INSURANCE ADVISOR", "AGENT PERSON\nMob:9400000001"))
        val cover = CoverFiller.fill(before, read(Layouts.nationalMotor()))
        assertEquals("\u20B9 14,267./-", cover.text(CoverField.AMOUNT))
        assertEquals("KL-99-J-1234", cover.text(CoverField.VEHICLE))
        assertEquals("Expiry Date\n22/12/2027", cover.text(CoverField.EXPIRY))
        assertEquals("ASHA THOMAS,", cover.text(CoverField.NAME))
        assertEquals("KERALA.P\u0399\u039D. 686512.", cover.text(CoverField.REGION))
        assertEquals("MOB: 99999 00010", cover.text(CoverField.MOBILE))
        assertEquals("AGENT PERSON\nMob:9400000001", cover.text(CoverField.AGENT_DETAILS))
        assertEquals("PolicyCover_KL-99-J-1234", cover.fileName)
        val health = CoverFiller.fill(before, read(Layouts.nationalHealth()), AmountStyle.SLASH)
        assertEquals("Mediclaim", health.text(CoverField.VEHICLE))
        assertEquals("MOB: ***** ***84", health.text(CoverField.MOBILE))
        assertEquals("\u20B9 12,636/-", health.text(CoverField.AMOUNT))
    }

    /** Insurers hide most digits. What was picked from the contacts once has not to be picked again next year. */
    @Test fun aPickedPhoneNumberIsRemembered() {
        val policy = read(Layouts.nationalHealth())
        val fresh = CoverFiller.fill(Cover(emptyMap()), policy)
        assertTrue(fresh.phoneMissing)
        val name = fresh.text(CoverField.NAME)
        fun old(number: String, who: String = name, house: String = "OTHER HOUSE,") = Cover(mapOf(CoverField.NAME to who, CoverField.ADDRESS1 to house, CoverField.MOBILE to number))
        val right = old("MOB: 98765 43284")
        assertEquals("MOB: 98765 43284", CoverFiller.remembered(fresh, policy, listOf(old("MOB: ***** ***84"), old("MOB: 98765 43211"), old("MOB: 91234 56784", "SOMEBODY ELSE,"), right)).text(CoverField.MOBILE))
        assertEquals(fresh, CoverFiller.remembered(fresh, policy, listOf(old("MOB: 98765 43211"))))
        // Without a single digit the name alone is not enough, because two people can share it.
        val blind = policy.copy(mobile = "")
        val empty = CoverFiller.fill(Cover(emptyMap()), blind)
        assertEquals(empty, CoverFiller.remembered(empty, blind, listOf(right)))
        assertEquals("MOB: 98765 43284", CoverFiller.remembered(empty, blind, listOf(old("MOB: 98765 43284", house = empty.text(CoverField.ADDRESS1)))).text(CoverField.MOBILE))
        // A number that the policy tells is never replaced.
        val open = read(Layouts.nationalMotor())
        val whole = CoverFiller.fill(Cover(emptyMap()), open)
        assertEquals(whole, CoverFiller.remembered(whole, open, listOf(Cover(whole.texts + (CoverField.MOBILE to "MOB: 98765 43210")))))
    }

    @Test fun addressesFindTheirLines() {
        fun lines(text: String, district: String = "IDUKKI") = AddressPieces.lines(AddressPieces.split(text, district, "KERALA"))
        assertEquals(listOf("KUNNEL HOUSE,", "PARATHODE P.O,", "KUMILY,IDUKKI,"), lines("KUNNEL HOUSE PARATHODE PO KUMILY KERALA 685509"))
        assertEquals(listOf("12/345 A,", "PARATHODE P.O,", "IDUKKI,"), lines("12/345 A, PARATHODE P.O, PARATHODU, IDUKKI"))
        assertEquals(listOf("FLAT 4B,", "GREEN VILLA,MAIN ROAD,KATTAPPANA P.O,", "NEDUMKANDAM,IDUKKI,"), lines("FLAT 4B, GREEN VILLA, MAIN ROAD, KATTAPPANA P.O, NEDUMKANDAM"))
        assertEquals(listOf("", "", ""), AddressPieces.lines(emptyList()))
    }

    @Test fun amountsAndWordsAgree() {
        assertEquals("12,34,567", Amounts.commas(1_234_567))
        assertEquals("999", Amounts.commas(999))
        assertEquals("twelve lakh thirty four thousand five hundred sixty seven", Amounts.words(1_234_567))
        assertTrue("one thousand nine hundred twenty eight" in Amounts.wordsIn("(RUPEES ONE THOUSAND NINE HUNDRED AND TWENTY-EIGHT ONLY)"))
        assertEquals(14_267L, Amounts.first("` 14,267.00"))
        assertEquals(18_370L, Amounts.first(": Rs. 18,370/-"))
        assertEquals(500L, Amounts.first("Rs. 499.60"))
        assertNull(Amounts.first("22/12/2027"))
    }

    @Test fun datesAreReadInEveryStyle() {
        val day = Day(2027, 5, 12)
        for (text in listOf("12/05/2027", "12-May-2027", "12.05.2027", "12th May, 2027", "May 12, 2027", "2027-05-12", "12-05-2027")) assertEquals(text, listOf(day), Dates.all(text).map { it.second })
        assertEquals("12/05/2027", day.toString())
        assertEquals(364, Day(2027, 12, 22).count - Day(2026, 12, 23).count)
    }

    @Test fun thePostOfficesAreThere() {
        val all = PinDirectory.kerala
        assertTrue(all.places.size > 1500)
        assertEquals("KOTTAYAM", all.district("686603"))
        assertEquals("KUMILY", all.search("kumily").first().name)
        assertTrue(all.search("6855").all { "6855" in it.pin })
    }
}
