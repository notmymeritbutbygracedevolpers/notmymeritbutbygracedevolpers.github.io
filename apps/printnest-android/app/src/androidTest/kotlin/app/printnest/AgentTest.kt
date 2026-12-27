package app.printnest

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DirectCapabilities
import app.printnest.core.model.JobState
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverAlign
import app.printnest.core.policy.CoverField
import app.printnest.render.cover.CoverPainter
import app.printnest.render.design.Typefaces
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** The daily work of an insurance agent: a policy in colour, two copies in black and white, then its cover, with four taps. */
@RunWith(AndroidJUnit4::class)
class AgentTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "agent") }

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    @Test
    fun aPolicyAndItsCover() = walk.follow("policy") {
        val before = runBlocking {
            Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
            val seal = AgentSeal("test", "Insurance Advisor\nAll kinds of policies", "AGENT PERSON\nMob:9400000001")
            Support.hooks.covers().change { it.copy(seals = listOf(seal), seal = seal.id) }
            Support.hooks.settings().forgetHabits()
            Support.hooks.jobs().jobs.first().map { it.id }.toSet()
        }
        walk.start()
        Support.share(app.activity, Support.file("policy.pdf"))
        walk.wait("Policy of ASHA THOMAS", 90)
        Thread.sleep(2_500)
        walk.shot("01-policy")
        walk.tap("Check the cover")
        walk.wait("Print cover", 60)
        Thread.sleep(1_500)
        walk.shot("02-cover")
        // What is corrected here has to be on the paper later.
        app.onAllNodes(hasText("\u20B9 14,267./-") and hasSetTextAction()).onFirst().performTextReplacement(CORRECTED)
        Espresso.closeSoftKeyboard()
        walk.press("Open large")
        Thread.sleep(1_500)
        walk.shot("03-cover-large")
        back()
        walk.tap("Done")
        walk.waitFor(CORRECTED)
        walk.tap("Print all")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows("Ready to print the cover?") }
        walk.shot("04-printing")
        walk.wait("Ready to print the cover?", 180)
        walk.shot("05-place-the-cover")
        val papers = runBlocking { Support.hooks.jobs().jobs.first() }.filter { it.id !in before }.sortedBy { it.id }
        assertEquals("one in colour, two in black and white", listOf(ColorMode.COLOR to 1, ColorMode.MONO to 2), papers.map { it.settings.color to it.settings.copies })
        assertTrue(papers.toString(), papers.all { it.state == JobState.PRINTED || it.state == JobState.SENT })
        walk.tap("It is in, print now")
        walk.wait(PRINTED, 120)
        walk.shot("06-done")
        val cover = runBlocking { Support.hooks.jobs().jobs.first() }.filter { it.id !in before }.maxBy { it.id }
        assertEquals("PolicyCover_KL-99-J-1234", cover.title.removeSuffix(".pdf"))
        assertEquals(ColorMode.COLOR, cover.settings.color)
        assertEquals("the correction was printed", CORRECTED, runBlocking { Support.hooks.covers().open() }.kept.first().cover.text(CoverField.AMOUNT))
        walk.tap("Send the PDF to the customer")
        walk.wait("Save on this phone", 30)
        walk.shot("07-send")
        walk.closeSheet()
        walk.tap("Next document")
        walk.wait(HOME)
        // The next policy is offered the same way, because the app has learned it.
        Support.share(app.activity, Support.file("policy-health.pdf"))
        walk.wait("Policy of MR ANIL K V", 90)
        Thread.sleep(2_000)
        walk.shot("08-next-policy")
    }

    /** The button for printing comes when it is known what kind of paper this is. Nobody is so quick that copies and cover are forgotten. */
    @Test
    fun aQuickTapForgetsNothing() = walk.follow("quick") {
        val before = runBlocking {
            Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
            Support.hooks.settings().forgetHabits()
            Support.hooks.jobs().jobs.first().map { it.id }.toSet()
        }
        walk.start()
        Support.share(app.activity, Support.file("policy.pdf"))
        // The first moment at which a finger can press it.
        walk.wait("Print", 90)
        walk.tap("Print")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows("Ready to print the cover?") }
        walk.wait("Ready to print the cover?", 180)
        val papers = runBlocking { Support.hooks.jobs().jobs.first() }.filter { it.id !in before }.sortedBy { it.id }
        assertEquals(listOf(ColorMode.COLOR to 1, ColorMode.MONO to 2), papers.map { it.settings.color to it.settings.copies })
        walk.tap("Not now")
        walk.tap("Next document")
        walk.wait(HOME)
    }

    /** The app itself says that one can go back while papers come out. The cards on the first page have to come and go by themselves then. */
    @Test
    fun papersComeOutWhileTheFirstPageIsOpen() = walk.follow("home-open") {
        val printer = runBlocking { Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print")) }
        walk.start()
        walk.wait(HOME)
        // A job that is printed again from the queue has a card of its own.
        runBlocking { Support.open("ten.pdf").let { Support.hooks.manager().submit("Once more", printer, Support.hooks.documents().pdf(it.id), it.pageCount, PrintSettings()) } }
        walk.waitFor(" on Office Jet")
        app.waitUntil(120_000) { !walk.says(" on Office Jet") }
        walk.wait(HOME)
        // Papers that were sent from the preview have another one.
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait(PREVIEW, 90)
        walk.tap("Print")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows(PRINTED) }
        back()
        walk.wait(HOME)
        app.waitUntil(120_000) { !walk.shows("Printing") }
        walk.wait(HOME)
        walk.shot("17-home-afterwards")
    }

    /** Whoever stops everything is told so. The cover is not asked for then, and the first page does not wait for anything. */
    @Test
    fun aStoppedRunSaysSo() = walk.follow("stopped") {
        val printers = Support.hooks.printers()
        val usual = runBlocking { printers.default.first() }
        val far = runBlocking { Support.printer("Far Jet", PrinterEndpoint(ConnectionType.RAW_9100, NOBODY, 9100), DirectCapabilities.of(PageLanguage.PCL, "Far Jet", true)).also { printers.setDefault(it.id) } }
        try {
            walk.start()
            Support.share(app.activity, Support.file("policy.pdf"))
            walk.wait("Policy of ASHA THOMAS", 90)
            walk.wait("Far Jet")
            walk.tap("Print all")
            walk.allowNotifications { walk.shows(PRINTING) || walk.shows("Go on without it") }
            val end = System.currentTimeMillis() + 90_000
            while (!walk.shows("Printing was stopped") && System.currentTimeMillis() < end) {
                // On a slow phone the first one may have given up already. Then it is left out.
                for (word in listOf("Go on without it", "Stop")) if (walk.shows(word)) walk.tap(word)
                Thread.sleep(300)
            }
            walk.wait("Printing was stopped")
            walk.shot("16-stopped")
            walk.tap("Next document")
            walk.wait(HOME)
            Thread.sleep(1_000)
            assertFalse("nothing is being printed any more", walk.shows("Printing"))
        } finally {
            runBlocking {
                printers.remove(far.id)
                usual?.let { printers.setDefault(it.id) }
            }
        }
    }

    /** The insurer shows two digits of the phone number. The contact that fits is offered, and one tap puts it on the cover. */
    @Test
    fun aHiddenNumberComesFromTheContacts() = walk.follow("contact") {
        Support.contact("Anil_Kumily", "9876543284")
        Support.contact("Somebody_Else", "9123456789")
        Support.shell("pm grant ${Support.context.packageName} android.permission.READ_CONTACTS")
        walk.start()
        Support.share(app.activity, Support.file("policy-health.pdf"))
        walk.wait("Policy of MR ANIL K V", 90)
        walk.wait("Anil_Kumily \u00b7 9876543284")
        Thread.sleep(1_500)
        walk.shot("20-hidden-number")
        walk.tap("Anil_Kumily \u00b7 9876543284")
        walk.waitFor("MOB: 98765 43284")
        walk.shot("21-picked-number")
        walk.tap("Check the cover")
        walk.wait("Print cover", 60)
        walk.waitFor("MOB: 98765 43284")
        walk.tap("Done")
        walk.wait("Check the cover")
        walk.waitFor("MOB: 98765 43284")
    }

    @Test
    fun aCoverWithoutAPolicy() = walk.follow("cover") {
        walk.start()
        walk.tap("Policy cover")
        walk.wait("Print cover", 60)
        walk.tap("Places and colours")
        walk.shot("10-places")
        walk.tap("Your seal")
        walk.shot("11-seal")
        walk.tap("Earlier covers")
        walk.shot("12-earlier")
    }

    /** Every control has to change the cover that the phone keeps. */
    @Test
    fun everyControlOfTheCoverWorks() = walk.follow("controls") {
        val covers = Support.hooks.covers()
        fun desk() = runBlocking { covers.open() }
        fun amount() = desk().current.style(CoverField.AMOUNT)
        fun press(name: String, nth: Int = 0) = app.onAllNodes(hasContentDescription(name, substring = true) and hasClickAction())[nth].performSemanticsAction(SemanticsActions.OnClick).also { app.waitForIdle() }
        fun type(label: String, text: String) = app.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performTextReplacement(text)
        fun step(what: String, act: () -> Unit, arrived: () -> Boolean) {
            act()
            try {
                app.waitUntil(15_000) { arrived() }
            } catch (e: ComposeTimeoutException) {
                throw AssertionError("'$what' has not changed the cover: ${desk().current}", e)
            }
        }
        runBlocking { Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print")) }
        val before = desk()
        walk.start()
        walk.tap("Policy cover")
        walk.wait("Print cover", 60)
        step("the amount", { type("Amount", CORRECTED) }) { desk().current.text(CoverField.AMOUNT) == CORRECTED }
        step("a text", { type("Vehicle number", "KL-01-A-1") }) { desk().current.text(CoverField.VEHICLE) == "KL-01-A-1" }
        Espresso.closeSoftKeyboard()
        val notes = desk().current.notes.size
        step("a text of one's own", { walk.tap("Add a text"); type("Free text", "VIP") }) { desk().current.notes.lastOrNull()?.text == "VIP" }
        Espresso.closeSoftKeyboard()
        step("without it", { press("Delete", notes) }) { desk().current.notes.size == notes }

        walk.tap("Places and colours")
        walk.tap("Amount")
        val first = amount()
        step("to the right", { press("More: From the left, %") }) { amount().left > first.left }
        step("down", { press("More: From the top, %") }) { amount().top > first.top }
        step("larger", { press("More: Size") }) { amount().size > first.size }
        step("turned", { press("More: Angle") }) { amount().angle > first.angle }
        step("more room", { press("More: Line height, %") }) { amount().lineHeight > first.lineHeight }
        step("bold", { walk.tap("Bold") }) { amount().bold != first.bold }
        step("a frame", { walk.tap("Frame around it") }) { amount().border != first.border }
        step("on the right side", { walk.tap("Right") }) { amount().align == CoverAlign.RIGHT }
        step("another colour", { press("Colour", 4) }) { amount().color != first.color }
        walk.shot("13-changed-places")
        // In the large view a text follows the finger.
        press("Open large")
        walk.tap("Move texts")
        val here = amount()
        val corners = checkNotNull(CoverPainter(Typefaces(Support.context)).corners(desk().current)[CoverField.AMOUNT.ordinal]).toList().chunked(2)
        step("pulled with a finger", {
            app.onAllNodes(hasContentDescription("Policy cover")).onFirst().performTouchInput {
                val x = corners.map { it[0] }.average().toFloat() / Cover.WIDTH * width
                val y = corners.map { it[1] }.average().toFloat() / Cover.HEIGHT * height
                swipe(Offset(x, y), Offset(x - width * 0.15f, y + height * 0.2f), 500)
            }
        }) { abs(amount().left - here.left + 15f) < 3f && abs(amount().top - here.top - 20f) < 3f }
        step("turned by a button", { walk.tap("Turn") }) { amount().angle != here.angle }
        walk.shot("15-pulled")
        walk.tap("Close")
        step("these places for every cover", { walk.tap("Use these places for every cover") }) { desk().styles[CoverField.AMOUNT] == amount() && desk().styles != before.styles }
        step("everything back", { walk.tap("Put everything back to its place") }) { amount() == Cover.STYLES[CoverField.AMOUNT] && desk().styles == Cover.STYLES }
        step("undone", { press("Undo") }) { amount().align == CoverAlign.RIGHT }

        walk.tap("Your seal")
        step("a new seal", { walk.tap("New seal"); type("Top lines, for example Insurance Advisor", "Second seal"); type("Name, place and phone numbers", "AGENT TWO"); walk.tap("Save") }) { desk().chosen?.title == "Second seal" && desk().current.text(CoverField.AGENT_DETAILS) == "AGENT TWO" }
        walk.shot("14-second-seal")
        step("without the new seal", { press("Delete", desk().seals.lastIndex); walk.tap("Delete") }) { desk().seals == before.seals }
        runBlocking { covers.change { before } }
    }

    private companion object {
        const val CORRECTED = "\u20B9 14,300./-"
    }
}
