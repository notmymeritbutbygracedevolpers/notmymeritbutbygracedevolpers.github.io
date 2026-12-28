package app.printnest.core.hub

import app.printnest.core.policy.Day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import app.printnest.core.design.Json
import java.io.File

/** The two answers below are what a real browser gave for pages that were made up for this test. */
class PagesTest {
    private val table = """{"title":"table","address":"https://niconline.co.in/ubportal/quick","tables":[[["Sl","Policy No","Insured Name","Vehicle No","Expiry Date","Gross Premium"],["1","570000000000000001","ANNA PAUL","KL-99-J-2662","05/01/2027","7,371.00"],["2","570000000000000002","GEORGE K V","KL99K1000","12/01/2027","1,167.00"]]],"cards":[]}"""
    private val cards = """{"title":"cards","address":"https://atompro.starhealth.in/renewal","tables":[],"cards":[["Anna Paul","Family Health Optima","Policy No","P/181200/01/2026/000001","Expiry Date","02 Jan 2027","Renewal Premium","₹ 18,370","Call"],["George K V","Star Comprehensive","Policy No","P/181200/01/2026/000002","Expiry Date","05 Jan 2027","Renewal Premium","₹ 9,240","Call"]]}"""

    @Test
    fun aTableOnAPortalIsRead() {
        val found = Pages.policies(checkNotNull(Pages.read(table)))
        assertEquals(listOf("ANNA PAUL", "GEORGE K V"), found.map { it.name })
        assertEquals(listOf("National Insurance"), found.map { it.insurer }.distinct())
        assertEquals(737100, found[0].amount)
        assertEquals(Day(2027, 1, 12), found[1].end)
    }

    @Test
    fun theCardsOfAPhonePageAreRead() {
        val found = Pages.policies(checkNotNull(Pages.read(cards)))
        assertEquals(listOf("Anna Paul", "George K V"), found.map { it.name })
        assertEquals(listOf(1837000L, 924000L), found.map { it.amount })
        assertEquals("Star Health", found[0].insurer)
        assertEquals("P/181200/01/2026/000002", found[1].number)
    }

    @Test
    fun androidWrapsTheAnswerIntoQuotes() {
        val wrapped = "\"" + table.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        assertEquals(2, Pages.policies(checkNotNull(Pages.read(wrapped))).size)
        for (nothing in listOf(null, "null", "", "\"\"", "true", "[1]", "{broken")) assertNull(nothing, Pages.read(nothing))
        assertTrue(Pages.policies(checkNotNull(Pages.read("{}"))).isEmpty())
    }

    @Test
    fun aLoginOnlyGoesToItsOwnComputer() {
        assertEquals("niconline.co.in", Hosts.of("https://niconline.co.in/ubportal/"))
        assertEquals("niconline.co.in", Hosts.of("HTTPS://NICONLINE.CO.IN:443/x"))
        assertEquals("", Hosts.of("https://user@evil.example/"))
        assertEquals("", Hosts.of("file:///x"))
        assertTrue(Hosts.mayFill("https://niconline.co.in/ubportal/login", "niconline.co.in"))
        for (bad in listOf("http://niconline.co.in/", "https://niconline.co.in.evil.example/", "https://evil.example/?https://niconline.co.in/", "https://www.niconline.co.in/", "about:blank")) assertFalse(bad, Hosts.mayFill(bad, "niconline.co.in"))
        assertFalse(Hosts.mayFill("https:///", ""))
    }

    @Test
    fun portalsLeadToSafePagesOrToAnApp() {
        assertEquals(Portals.ALL.size, Portals.ALL.map { it.id }.distinct().size)
        for (p in Portals.ALL) {
            assertTrue(p.id, p.isApp && p.app.isNotEmpty() || p.address.startsWith("https://") && p.host.isNotEmpty())
            p.shortcuts.forEach { assertEquals(p.id, p.host, Hosts.of(it.address)) }
        }
        assertEquals("ubportal", Portals.of("https://niconline.co.in/ubportal/x")?.id)
        assertNull(Portals.of("about:blank"))
    }

    @Test
    fun aLoginIsReadAndWrittenWithAnyLetters() {
        assertEquals(LoginForm(true, "agent \"9\"", "a\\b'c", "https://portal.example/login"), LoginPage.read("\"{\\\"there\\\":true,\\\"user\\\":\\\"agent \\\\\\\"9\\\\\\\"\\\",\\\"password\\\":\\\"a\\\\\\\\b'c\\\",\\\"address\\\":\\\"https://portal.example/login\\\"}\""))
        assertEquals(null, LoginPage.read("null"))
        assertEquals(false, LoginPage.read("{\"there\":false}")?.there)
        val script = LoginPage.fill("portal.example", "x\");alert(1);(\"", "</script>'")
        assertTrue("nothing that is typed can become a part of the script", "\\\");alert(1);(\\\"" in script)
    }

    @Test
    fun theCodeThatAPortalMakesOfAPasswordIsNotKept() {
        val typed = LoginForm(true, "agent", "Secret#1")
        assertEquals(typed, LoginPage.typed(null, typed))
        assertEquals("a checksum of the same field", typed, LoginPage.typed(typed, typed.copy(password = "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8")))
        assertEquals("the form is gone", typed, LoginPage.typed(typed, LoginForm(false)))
        assertEquals("the name was emptied while it was sent", typed, LoginPage.typed(typed, typed.copy(user = "")))
        assertNull("only a code was ever seen", LoginPage.typed(null, typed.copy(password = "a".repeat(64))))
        assertEquals("a long sentence is a password too", 41, LoginPage.typed(null, typed.copy(password = "a horse eats green apples in the morning!"))?.password?.length)
    }

    @Test
    fun aFileOutOfAPageIsTakenApart() {
        fun read(held: String) = PageFiles.read(held)?.let { it.mime to it.bytes.decodeToString() }
        assertEquals("application/pdf" to "%PDF-", read("data:application/pdf;base64,JVBERi0="))
        assertEquals("text/csv" to "a", read("data:text/csv;charset=utf-8;base64,YQ=="))
        assertEquals("written as text, as many lists are", "text/csv" to "Name,Policy\nAsha + 1,ज", read("data:text/csv;charset=utf-8,Name%2CPolicy%0AAsha%20+%201,%E0%A4%9C"))
        assertEquals("a percent sign at the end is only a percent sign", "text/plain" to "5%", read("data:,5%"))
        assertEquals("the sign for sixty-two in an address", "application/pdf" to "\u00fb\u00ff".toByteArray(Charsets.ISO_8859_1).decodeToString(), read("data:application/pdf;base64,%2B/8%3D"))
        assertNull(PageFiles.read("error"))
        assertEquals(GivenFile("blob:https://a.example/1", "My \"policy\".pdf"), PageFiles.given("\"{\\\"address\\\":\\\"blob:https://a.example/1\\\",\\\"name\\\":\\\"My \\\\\\\"policy\\\\\\\".pdf\\\"}\""))
        for (nothing in listOf(null, "", "null", "\"\"")) assertNull(PageFiles.given(nothing))
        assertTrue("\\\"" in PageFiles.hold("https://a.example/?x=\"));alert(1);((\""))
    }

    /** The scripts themselves are tried out in a browser, by ci/desk/pages_check.js. */
    @Test
    fun theScriptsAreHandedToTheBrowser() {
        val scripts = mapOf(
            "watch" to PageFiles.WATCH, "hold" to PageFiles.hold("ADDRESS"), "length" to PageFiles.LENGTH, "piece" to PageFiles.piece(0), "drop" to PageFiles.DROP,
            "look" to LoginPage.LOOK, "fill" to LoginPage.fill("localhost", "agent \"7\" <b>", "p\\a's\"s</script>\u20b9"), "elsewhere" to LoginPage.fill("other.example", "a", "b"), "read" to Pages.SCRIPT,
        )
        File("build/desk").apply { mkdirs() }.resolve("pages.json").writeText(Json.write(scripts))
        assertTrue("the place for an address is there once", scripts.getValue("hold").split("ADDRESS").size == 2)
    }

    @Test
    fun loginsStayWithinTheSiteOfThePortal() {
        assertEquals("hitpa.co.in", Hosts.site("partners.hitpa.co.in"))
        assertEquals("niconline.co.in", Hosts.site("niconline.co.in"))
        assertEquals("nic.co.in", Hosts.site("nicportal.nic.co.in"))
        assertEquals("starhealth.in", Hosts.site("customer.starhealth.in"))
        assertEquals("parivahan.gov.in", Hosts.site("mparivahan.parivahan.gov.in"))
        assertEquals("google.com", Hosts.site("script.google.com"))
        assertFalse("a bank on the way is another site", Hosts.site("netbanking.bank.example") == Hosts.site("niconline.co.in"))
    }

    /** A phone with Android 8 can still have the web engine of its first day. One word that it does not know, and the whole script does nothing. */
    @Test
    fun theScriptsAreWrittenForOldWebEnginesToo() {
        for (script in listOf(LoginPage.LOOK, LoginPage.fill("a.example", "user", "word"), Pages.SCRIPT, PageFiles.WATCH, PageFiles.hold("https://a.example/x"), PageFiles.LENGTH, PageFiles.piece(5), PageFiles.DROP)) {
            for (new in listOf("=>", "?.", "??", "`", "const ", "let ", "async ", "...", ".flat(", ".replaceAll(", ".arrayBuffer(", ".at(")) assertFalse("'$new' is too new: ${script.take(60)}", new in script)
        }
    }

    @Test
    fun theUsersOwnPagesAreKeptAsWords() {
        val own = Portals.own("Bank\thttps://bank.example/login\nbroken\nUnsafe\thttp://a.example\n\thttps://b.example/x")
        assertEquals(listOf("Bank", "b.example"), own.map { it.title })
        assertEquals(own, Portals.own(Portals.words(own)))
        assertTrue(own.all { it.id.startsWith("own-") && Portals.find(it.id) == null })
    }
}
