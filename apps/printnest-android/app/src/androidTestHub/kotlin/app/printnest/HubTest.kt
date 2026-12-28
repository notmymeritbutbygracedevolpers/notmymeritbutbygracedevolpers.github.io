package app.printnest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.design.PhotoItem
import app.printnest.core.hub.BookKind
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.hub.Stage
import app.printnest.render.cover.PolicyStep
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipException
import android.os.Build
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Uses PrintNest Hub the way an insurance agent would, and keeps a picture of every page. */
@RunWith(AndroidJUnit4::class)
class HubTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val hub by lazy { HubWalker(app) }
    private val walk get() = hub.walk
    private val store get() = Agency.hooks.store()

    @Test
    fun everyPageOpens() = walk.follow("pages") {
        hub.start()
        Agency.fill()
        walk.find("Next renewals")
        walk.shot("01-hub")
        walk.find("To do")
        walk.shot("02-hub-jobs")
        walk.find("Portals and recharge")
        walk.shot("03-hub-portals")
        clients()
        renewals()
        jobs()
        books()
        portals()
        calculators()
        settings()
        printNest()
    }

    private fun clients() {
        hub.tab("Clients")
        walk.find("Leela Nair")
        Thread.sleep(800)
        walk.shot("04-clients")
        hub.type("Name, place, phone, vehicle", "4411")
        Thread.sleep(800)
        walk.shot("05-clients-search")
        Espresso.closeSoftKeyboard()
        walk.find("Mathew Varghese")
        assertFalse("the vehicle leads to its owner alone", walk.shows("Leela Nair"))
        walk.find("In your contacts")
        walk.press("Empty this field")
        walk.tap("Leela Nair")
        walk.find("Papers")
        Thread.sleep(1_000)
        walk.shot("06-client")
        walk.press("Change the photo")
        walk.find("From the contacts")
        walk.shot("07-client-photo")
        walk.closeSheet()
        walk.press("Change the details")
        walk.find("Phone numbers, with commas")
        walk.shot("08-client-details")
        walk.closeSheet()
        hub.back()
    }

    private fun renewals() {
        hub.tab("Hub")
        walk.tap("Renewals")
        walk.find("All policies")
        walk.shot("09-renewals")
        walk.press("Add policies")
        walk.find("From a portal")
        walk.shot("10-renewals-add")
        walk.closeSheet()
        walk.tap("Leela Nair")
        walk.find("How far is the renewal?")
        walk.shot("11-policy")
        walk.tap("Remind on WhatsApp")
        walk.find("Words for the customer")
        Thread.sleep(800)
        walk.shot("12-policy-remind")
        walk.closeSheet()
        walk.tap(Stage.entries.first { it == Stage.DONE }.label)
        app.waitUntil(20_000) { store.state.value?.contract("contract-1")?.stage == Stage.DONE }
        hub.back()
        hub.back()
    }

    private fun jobs() {
        walk.tap("Jobs")
        walk.find("Late")
        walk.shot("13-jobs")
        walk.press("New job")
        walk.find("What is to be done?")
        walk.tap("CD recharge")
        walk.tap("Tomorrow")
        walk.shot("14-job-new")
        walk.tap("Save")
        app.waitUntil(20_000) { store.state.value?.tasks?.any { it.title == "CD recharge" && it.day != null } == true }
        hub.back()
    }

    private fun books() {
        hub.tab("Books")
        walk.find("NIC register")
        walk.shot("15-books")
        walk.tap("NIC register")
        walk.find("Write a line")
        walk.shot("16-book")
        walk.tap("Write a line")
        walk.find("New line")
        hub.type("Name", "Tony Jacob")
        hub.type("Income", "7900")
        Espresso.closeSoftKeyboard()
        walk.shot("17-book-line")
        walk.tap("Save")
        app.waitUntil(20_000) { store.state.value?.lines?.any { it.name == "Tony Jacob" && it.income == 790_000L && it.spent == 790_000L } == true }
        walk.press("Print")
        walk.find("Twelve months at a glance")
        walk.shot("18-book-print")
        walk.tap("Twelve months at a glance")
        walk.find(PREVIEW, 120)
        Thread.sleep(2_000)
        walk.shot("19-book-year")
        hub.back()
        walk.press("Print")
        walk.find("This page, on A4")
        walk.tap("This page, on A4")
        walk.find(PREVIEW, 120)
        Thread.sleep(2_000)
        walk.shot("20-book-page")
        hub.back()
        hub.back()
    }

    private fun portals() {
        hub.tab("Portals")
        walk.find("NIC UB Portal")
        walk.shot("21-portals")
        walk.find("LIC Digital")
        walk.shot("22-portals-apps")
    }

    private fun calculators() {
        hub.tab("Hub")
        walk.tap("Premium")
        walk.find("Motor premium")
        hub.type("Engine in cc", "1197")
        hub.type("Insured value (IDV)", "450000")
        Espresso.closeSoftKeyboard()
        walk.shot("23-premium")
        walk.bring("Total")
        walk.shot("23-premium-total")
        hub.back()
        walk.tap("Age")
        walk.find("Date of birth")
        walk.shot("24-age")
        hub.back()
    }

    private fun settings() {
        walk.press("Google Sheet")
        walk.find("Get the script")
        walk.shot("25-sheet")
        hub.back()
        walk.press("Settings")
        walk.find("Settings of the hub")
        walk.shot("26-settings")
        hub.back()
        walk.tap("Widgets")
        walk.waitFor("A widget can be pulled")
        walk.shot("27-widgets")
        hub.back()
        walk.tap("Magnifier")
        walk.waitForOne("Magnifier", "Continue")
        walk.shot("28-magnifier")
        hub.back()
    }

    /** All of PrintNest is inside. */
    private fun printNest() {
        hub.tab("Print")
        walk.find(HOME)
        walk.shot("29-print")
        for (page in listOf("Create", "Printers", "Queue")) {
            walk.tap(page)
            walk.waitForName("Back")
            walk.shot("30-${page.lowercase()}")
            hub.back()
        }
    }

    /** The RC book and the Aadhaar card on one sheet: ticked in the folder, placed by themselves, changed in the editor, printed. */
    @Test
    fun papersGoOnOnePage() = walk.follow("papers") {
        hub.start()
        Agency.fill()
        hub.tab("Clients")
        walk.tap("Leela Nair")
        walk.find("Papers")
        fun paper(name: String) = app.onAllNodes(hasContentDescription(name) and hasClickAction()).onFirst()
        // The first one is held, the others are only tapped.
        walk.findName("RC book, front")
        paper("RC book, front").performTouchInput { longClick() }
        walk.find("1 ticked")
        for (name in listOf("RC book, back", "Aadhaar, front")) paper(name.also(walk::findName)).performSemanticsAction(SemanticsActions.OnClick).also { app.waitForIdle() }
        walk.find("3 ticked")
        walk.shot("31-papers-ticked")
        walk.tap("Put on one page")
        walk.find("Choose a layout")
        Thread.sleep(1_500)
        walk.shot("32-papers-layouts")
        walk.tap("2 in a row")
        walk.find("Elements", 60)
        Thread.sleep(1_500)
        walk.shot("33-papers-page")
        val made = checkNotNull(store.state.value).papers.first { it.title.startsWith("layout:") }
        val design = runBlocking { Support.hooks.designs().load(made.title.substringAfter(':')) }
        assertEquals("all three papers are on the page", 3, checkNotNull(design).pages.sumOf { p -> p.items.count { it is PhotoItem && it.photo.isNotEmpty() } })
        walk.tap("Print")
        walk.find(PREVIEW, 90)
        Thread.sleep(1_500)
        walk.shot("34-papers-preview")
        hub.back()
        hub.back()
        walk.find("Pages made from them")
        walk.shot("35-papers-kept")
    }

    /** What PrintNest hands over arrives complete, and a file with bad names in it cannot get out of its places. */
    @Test
    fun thingsOfPrintNestAreTakenOver() = runBlocking {
        val handover = Agency.hooks.handover()
        val home = Support.context.filesDir
        val printer = Support.hooks.printers().add(Printer("moved", "Desk printer", endpoint = PrinterEndpoint(ConnectionType.IPP, "192.168.1.77", 631, "ipp/print")))
        val things = mapOf("lessons.txt" to "a lesson", "designs/moved-design/design.json" to "a design", "signs/sign-1.png" to "a sign").mapKeys { File(home, it.key) }
        things.forEach { (file, text) -> file.parentFile?.mkdirs(); file.writeText(text) }
        val parcel = ByteArrayOutputStream().also { handover.pack(it) }.toByteArray()
        things.keys.forEach { it.delete() }
        Support.hooks.printers().remove(printer.id)
        // The same parcel, with a name that wants to lead out of the app's folder, and one that nobody has asked for.
        val bad = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                ZipInputStream(parcel.inputStream()).use { old -> generateSequence { old.nextEntry }.forEach { zip.putNextEntry(ZipEntry(it.name)); old.copyTo(zip); zip.closeEntry() } }
                for (name in listOf("designs/../../escaped.txt", "hub/other.txt")) { zip.putNextEntry(ZipEntry(name)); zip.write(1); zip.closeEntry() }
            }
        }.toByteArray()
        // Android 14 and newer do not even open a parcel with such a name. Older versions leave the decision to the app.
        val refused = try { handover.unpack(bad.inputStream()); false } catch (_: ZipException) { true }
        assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE, refused)
        if (refused) handover.unpack(parcel.inputStream())
        things.forEach { (file, text) -> assertEquals(file.name, text, file.readText()) }
        assertTrue("nothing gets out of its place", !File(home, "../escaped.txt").exists() && !File(home, "escaped.txt").exists() && !File(home, "hub/other.txt").exists())
        val back = Support.hooks.printers().list().filter { it.endpoint.host == "192.168.1.77" }
        assertEquals("the printer is there once, with everything", listOf(printer), back)
        handover.unpack(parcel.inputStream())
        assertEquals("a second time changes nothing", 1, Support.hooks.printers().list().count { it.endpoint.host == "192.168.1.77" })
        Support.hooks.printers().remove(printer.id)
        things.keys.forEach { it.delete() }
    }

    /** Whoever prints a policy has done all the writing with it: a folder, a renewal and a line in the register. */
    @Test
    fun aPrintedPolicyWritesTheBooks() = walk.follow("policy") {
        hub.start()
        Agency.fill()
        runBlocking {
            val document = Support.open("policy.pdf")
            Support.hooks.desk().tell(PolicyStep.PRINTED, document.id)
        }
        app.waitUntil(30_000) { store.state.value?.contracts?.any { it.name.contains("ASHA THOMAS", ignoreCase = true) && it.paper.isNotEmpty() } == true }
        val state = checkNotNull(store.state.value)
        val contract = state.contracts.first { it.paper.isNotEmpty() }
        val client = checkNotNull(state.client(contract.client))
        assertEquals("one folder, not two for the same person", 1, state.clients.count { it.name.equals(client.name, ignoreCase = true) })
        assertTrue("the policy is in the folder", state.papers.any { it.client == client.id && it.file == contract.paper })
        val register = state.books.first { it.kind == BookKind.REGISTER }
        app.waitUntil(20_000) { store.state.value?.lines?.any { it.book == register.id && it.contract == contract.id && it.filed } == true }
        walk.shot("36-after-printing")
    }
}
