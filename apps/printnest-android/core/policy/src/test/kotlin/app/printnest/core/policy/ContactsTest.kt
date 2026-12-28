package app.printnest.core.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsTest {
    private val people = listOf(
        Person("Asha Thomas Parathode", listOf("+91 99999 00010")), Person("Asha Tailor", listOf("9999911111")), Person("Thomas Uncle", listOf("098888 22210", "9888833333")), Person("Plumber", listOf("9777700010")), Person("Car 1234 Kottayam", listOf("9666644444")),
    )
    private val policy = Policy(name = "MRS ASHA THOMAS", address = listOf("VELLARAPALLIL HOUSE", "PARATHODU P.O", "KOTTAYAM"), vehicle = "KL-99-J-1234", mobile = "********10")

    @Test fun nameAndLastDigitsTogetherWin() {
        val best = ContactMatcher.rank(policy, people)
        assertEquals("9999900010", best.first().number)
        assertEquals(setOf(Hint.NUMBER, Hint.NAME, Hint.PLACE), best.first().hints)
        assertTrue(best.none { it.name == "Plumber" })
        assertTrue(best.any { Hint.VEHICLE in it.hints })
    }

    @Test fun withoutAnythingElseTheDigitsAreShown() {
        val best = ContactMatcher.rank(Policy(name = "XAVIER", mobile = "********10"), people)
        assertEquals(setOf("9999900010", "9888822210", "9777700010"), best.map { it.number }.toSet())
    }

    @Test fun searchingFindsNamesAndNumbers() {
        assertEquals(listOf("9999900010"), ContactMatcher.search("asha para", people).map { it.number })
        assertEquals("Thomas Uncle", ContactMatcher.search("8833", people).single().name)
        assertEquals(6, ContactMatcher.search("", people).size)
    }

    @Test fun spellingsThatSoundTheSameAreClose() {
        assertEquals(12, ContactMatcher.likeness("NEDUMKANDAM", "NEDUNKANDAM"))
        assertEquals(0, ContactMatcher.likeness("BABU", "SAJU"))
    }

    @Test fun phoneNumbersInText() {
        assertEquals(listOf("9999900010", "9888822210"), PhoneNumbers.mobiles("Mob: 99999 00010, Res: +91-9888822210, Tel 04862 200000, ID 9999900010123"))
        assertEquals("919999900010", PhoneNumbers.international("99999 00010"))
        assertEquals("919999900010", PhoneNumbers.international("+91 99999 00010"))
    }

    @Test fun aSecondNumberCanBeChosen() {
        val two = Person("Asha Paravoor", listOf("+91 99999 00010", "9999900010", "98888 22299", "100"))
        val found = listOf(Suggestion("Asha Paravoor", "9999900010", 40, setOf(Hint.NAME)), Suggestion("", "9777700010", 0, emptySet()))
        assertEquals(listOf("9999900010", "9888822299", "9777700010"), ContactMatcher.withOthers(found, listOf(two, Person("Somebody", listOf("9666600010")))).map { it.number })
    }
}
