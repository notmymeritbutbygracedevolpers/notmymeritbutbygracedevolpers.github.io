package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.policy.Day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.GZIPOutputStream

class SyncTest {
    private val key = "k".repeat(32)

    @Test
    fun recordsGoOverAndComeBack() {
        val records = listOf(Client("c", "ANNA \"A\" PAUL\nof Pala", phones = listOf("9999900010"), changed = 5), Contract("k", "c", "ANNA", end = Day(2027, 1, 5), amount = 737150, changed = 6), Line("l", "b", "2026-12", 1, name = "\u0D05\u0D28\u0D4D\u0D28", changed = 7, gone = true))
        val bag = checkNotNull(Bag.of(Sync.request(key, 99, records)))
        assertEquals("sync", bag.text("action"))
        assertEquals(99, bag.long("since"))
        val rows = checkNotNull(bag.inner("rows"))
        assertEquals(listOf("Clients", "Policies", "Ledger"), listOf("Clients", "Policies", "Ledger").filter { rows.bags(it).size == 1 })
        val answer = Sync.answer("""{"ok":true,"stamp":1234567890123,"rows":${Sync.request(key, 0, records).substringAfter("\"rows\":").dropLast(1)}}""")
        assertEquals(Answer.Rows(1234567890123, records), answer)
    }

    @Test
    fun answersThatAreNoRowsAreUnderstood() {
        assertEquals(Answer.Hello("My sheet", "https://x"), Sync.answer("""{"ok":true,"name":"My sheet","address":"https://x"}"""))
        assertEquals(Answer.Stored("f1", "https://d"), Sync.answer("""{"ok":true,"id":"f1","address":"https://d"}"""))
        assertEquals(Answer.File("a.jpg", "image/jpeg", "QUJD"), Sync.answer("""{"ok":true,"name":"a.jpg","mime":"image/jpeg","data":"QUJD"}"""))
        assertEquals(Reason.WRONG_KEY, (Sync.answer("""{"ok":false,"error":"key"}""") as Answer.No).reason)
        assertEquals(Reason.BUSY, (Sync.answer("""{"ok":false,"error":"busy"}""") as Answer.No).reason)
        assertEquals(Reason.NOT_A_SHEET, (Sync.answer("<!DOCTYPE html><title>Sign in</title>") as Answer.No).reason)
        assertEquals(Answer.Rows(3, emptyList()), Sync.answer("""{"ok":true,"stamp":3,"rows":{}}"""))
    }

    @Test
    fun onlyWhatIsNewerIsTaken() {
        val own = listOf(Client("a", "old", changed = 5), Client("b", "mine", changed = 9))
        val incoming = listOf(Client("a", "new", changed = 6), Client("b", "theirs", changed = 8), Client("c", "fresh", changed = 1), Client("b", "same", changed = 9))
        assertEquals(listOf("new", "fresh"), Sync.newer(incoming) { r -> own.firstOrNull { it.id == r.id } }.map { (it as Client).name })
    }

    @Test
    fun theScriptCarriesTheKeyAndTheTables() {
        val script = Sync.script(key, "QUJD")
        assertTrue(script.contains("var KEY = '$key';"))
        assertFalse(script.contains(Regex("@(KEY|TABLES|DESK)@")))
        for (table in Tables.ALL) assertTrue(table.name, script.contains("\"${table.name}\":["))
        for (bad in listOf("short", "k".repeat(30) + "'")) try {
            Sync.script(bad, "")
            fail(bad)
        } catch (_: IllegalArgumentException) {
            // A key that could end the line in the script is refused.
        }
    }

    @Test
    fun dataOnlyGoesToAppsScript() {
        val id = "AKfycb" + "x".repeat(60)
        for (good in listOf("https://script.google.com/macros/s/$id/exec", " https://script.google.com/macros/s/$id/exec ", "https://script.google.com/a/macros/example.com/s/$id/exec", "https://script.google.com/a/example.com/macros/s/$id/exec")) assertTrue(good, Sync.isAddress(good))
        for (bad in listOf("http://script.google.com/macros/s/$id/exec", "https://script.google.com.evil.example/macros/s/$id/exec", "https://script.google.com/macros/s/$id/dev", "https://evil.example/?https://script.google.com/macros/s/$id/exec", "")) assertFalse(bad, Sync.isAddress(bad))
    }

    // ---- Campus Print ----

    @Test
    fun theOrdersOfThePrintDeskAreRead() {
        val text = """{"ok":true,"data":{"rev":"r7","settings":{"prices":{"bw":2}},"jobs":[{"id":"j1","token":12,"code":"AB12","name":"Student One","note":"please staple","type":"print","status":"pending","color":"colour","sides":"double","copies":2,"paper":"A4","price":40,"paid":false,"created":1767000000,"files":[{"id":"f1","name":"notes.pdf","ext":"pdf","pages":4,"size":12345},{"id":"f2","name":"a.JPG","ext":"JPG","pages":1,"size":99}]},{"id":"j2","type":"xerox","status":"finished","pages":3,"copies":1,"files":[]}]}}"""
        val (rev, jobs) = checkNotNull(Campus.jobs(text))
        assertEquals("r7", rev)
        assertEquals("Token 12 \u00B7 Student One", jobs[0].title)
        assertTrue(jobs[0].waiting && jobs[0].color && jobs[0].twoSided)
        assertEquals(listOf("pdf", "jpg"), jobs[0].files.map { it.ext })
        assertTrue(jobs[1].walkIn)
        assertNull(Campus.jobs("""{"ok":true,"data":{"same":true}}"""))
        assertEquals("abc", Campus.session("""{"ok":true,"data":{"session":"abc"}}"""))
        assertEquals("application/pdf" to "QUJD", Campus.file("""{"ok":true,"data":{"mime":"application/pdf","data":"QUJD"}}"""))
        try {
            Campus.session("""{"ok":false,"error":"Wrong password","status":401}""")
            fail("Refused")
        } catch (e: CampusTrouble) {
            assertEquals("Wrong password", e.message)
            assertEquals(401, e.status)
        }
        val id = "AKfycb" + "x".repeat(60)
        assertEquals("https://script.google.com/macros/s/$id/exec", Campus.server("<script>const WEB_APP_URL = \"https://script.google.com/macros/s/$id/exec\";</script>"))
        assertNull(Campus.server("<html></html>"))
        assertTrue(Campus.request("/api/login", mapOf("pin" to "1234"), "w", "").contains("\"path\":\"/api/login\""))
    }

    /** The page for the computer, as it lies in the hub. */
    private val desk = File("../../hub/data/src/main/assets/desk.html")

    @Test
    fun thePageForTheComputerKnowsTheSameColumns() {
        val page = desk.readText()
        for (table in Tables.ALL) {
            val columns = Regex("\\n  ${table.name}: \\[([^]]*)]").find(page)?.groupValues?.get(1)?.split(',')?.map { it.trim().trim('\'') }
            assertEquals(table.name, table.columns, columns)
        }
        fun words(name: String) = Regex("const $name = \\{([^}]*)}").find(page)?.groupValues?.get(1).orEmpty()
        for (kind in PaperKind.entries) assertTrue(kind.name, "${kind.name.lowercase()}: '${kind.label}'" in words("KINDS"))
        for (stage in Stage.entries) assertTrue(stage.name, "${stage.name.lowercase()}: '${stage.label}'" in words("STAGES"))
        for (every in Every.entries) assertTrue(every.name, "${every.name.lowercase()}: '${every.label}'" in words("EVERY"))
        for (paid in Paid.entries) assertTrue(paid.name, "${paid.letter.ifEmpty { "''" }}: '${paid.label}'" in words("PAID"))
        for (book in BookKind.entries) assertTrue(book.name, "${book.name.lowercase()}: '${book.label}'" in words("BOOKS"))
    }

    /** Writes the script as the phone makes it. `ci/desk/check.js` lets the script, the page and a phone work together. */
    @Test
    fun theScriptCarriesThePage() {
        val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(desk.readBytes()) } }.toByteArray()
        val script = Sync.script(KEY, Base64.getEncoder().encodeToString(packed))
        assertTrue("Google takes files of this size", script.length < 400_000)
        val out = File("build/desk").apply { mkdirs() }
        File(out, "script.gs").writeText(script)
        val now = System.currentTimeMillis()
        val anna = Client("c-1", "Anna Paul", "Rose Villa", "Pala", "686575", listOf("9000000201"), changed = now - 5000)
        val car = Contract("p-1", "c-1", "Anna Paul", "9000000201", "National Insurance", "Car", "KL-05-AB-0001", "35070131266120000001", 845000, Day(2026, 1, 2), Day(2027, 1, 1), changed = now - 5000)
        val books = Ledgers.first(1) { "book-$it" }
        File(out, "first.json").writeText(Sync.request(KEY, 0, listOf(anna, car, Ledgers.of(car, books[0], Day(2026, 12, 28), emptyList(), "l-1", now - 4000)) + books))
    }

    private companion object {
        const val KEY = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJ"
    }
}
