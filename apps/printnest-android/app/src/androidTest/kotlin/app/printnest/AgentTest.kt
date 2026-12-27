package app.printnest

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.JobState
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.CoverField
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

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

    private companion object {
        const val CORRECTED = "\u20B9 14,300./-"
    }
}
