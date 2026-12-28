package app.printnest

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.data.CampusPlace
import app.printnest.core.data.Wire
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.PrinterEndpoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The print desk of Campus Print on the phone. The desk itself is a stand-in with invented orders, see ci/world.js. */
@RunWith(AndroidJUnit4::class)
class CampusTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "campus") }

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    @Test
    fun anOrderIsPrintedAsAskedFor() = walk.follow("orders") {
        walk.start()
        walk.tap("Campus Print")
        walk.wait("Password of the desk")
        walk.shot("01-sign-in")
        back()
        runBlocking {
            Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
            Support.hooks.vault().put("campus.pin", "4321")
            Support.hooks.settings().setCampus(CampusPlace(server = "$WORLD/campus"))
        }
        walk.tap("Campus Print")
        walk.wait("Asha", 60)
        assertTrue("both orders are waiting", walk.shows("Waiting  2") && walk.shows("Benny"))
        walk.shot("02-orders")
        // The orders stand in the way in which they came, so the first button belongs to Asha.
        walk.tap("Print")
        walk.wait(PREVIEW, 90)
        Thread.sleep(1_500)
        walk.shot("03-order-preview")
        walk.tap("Print")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows(PRINTED) }
        walk.wait(PRINTED, 150)
        val job = runBlocking { Support.hooks.jobs().jobs.first() }.maxByOrNull { it.createdAt }
        assertEquals("copies as asked for", 2, checkNotNull(job).settings.copies)
        assertEquals("black and white as asked for", ColorMode.MONO, job.settings.color)
        walk.tap("Next document")
        walk.tap("Campus Print")
        walk.tap("Printing  1")
        walk.wait("It is ready")
        // A quick finger does not wait for the internet. The page shows both changes at once, and the desk gets them one after the other.
        walk.tap("Paid in cash")
        walk.tap("It is ready")
        walk.tap("Ready  1")
        walk.wait("Handed over")
        app.waitUntil(120_000) { state().let { "j1 paid true cash" in it && "j1 status finished" in it } }
        walk.shot("04-order-ready")
        walk.press("Sign out")
        walk.tap("Sign out")
        walk.wait("Password of the desk")
    }

    private fun state(): String = runBlocking { Wire.get("$WORLD/state") }

    private companion object {
        const val WORLD = "https://$HOST:9443"
    }
}
