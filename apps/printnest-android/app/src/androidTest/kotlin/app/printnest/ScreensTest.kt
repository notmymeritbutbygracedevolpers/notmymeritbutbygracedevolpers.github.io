package app.printnest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.PrinterEndpoint
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Walks through the app the way a person would and keeps a picture of every screen. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, InstrumentationRegistry.getArguments().getString("look") ?: "phone") }

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    @Test
    fun everyScreenOpens() = walk.follow("screens") {
        walk.start()
        walk.shot("01-home")
        walk.tap("Printers")
        walk.shot("02-printers")
        walk.tap("Create")
        walk.shot("03-create")
        walk.tap("Queue")
        walk.shot("04-queue")
        walk.tap("Home")
        makers()
        smallScreens()
        webPage()
        cable()
        printing()
    }

    private fun makers() {
        for ((name, file) in listOf("Lined paper" to "paper", "Postcard" to "postcard")) {
            walk.tap("Create")
            app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(name))
            walk.tap(name)
            walk.wait("Continue to print")
            walk.shot("05-make-$file")
            back()
        }
        walk.tap("Business cards")
        app.onAllNodes(hasText("Name") and hasSetTextAction()).onFirst().performScrollTo().performTextReplacement("Asha Kumar")
        app.onAllNodes(hasText("Job or role") and hasSetTextAction()).onFirst().performTextReplacement("Nursing student")
        app.onAllNodes(hasText("Phone") and hasSetTextAction()).onFirst().performTextReplacement("+91 90000 00000")
        Espresso.closeSoftKeyboard()
        walk.shot("05-make-cards")
        back()
        // The next time nothing has to be typed again.
        walk.tap("Business cards")
        walk.wait("Asha Kumar")
        back()
        walk.tap("Home")
    }

    private fun smallScreens() {
        for ((tile, words, file) in listOf(Triple("Scan", "Scan with the camera", "06-scan"), Triple("PDF tools", "Make smaller", "07-tools"), Triple("Web page", "Any page, on paper", "08-web"), Triple("Files", "Newest in your folders", "18-files"))) {
            walk.tap(tile)
            walk.find(words)
            walk.shot(file)
            back()
        }
        twice()
        walk.press("Settings")
        walk.wait("Look")
        walk.shot("09-settings")
        app.onAllNodesWithText("User guide").onFirst().performScrollTo().performClick()
        walk.wait("Add your printer")
        walk.shot("10-guide")
        back()
        back()
    }

    /** The page that the printer of the test shows about itself. */
    private fun webPage() {
        val ready = hasText("Print this page") and isEnabled()
        walk.tap("Web page")
        app.onAllNodes(hasSetTextAction()).onFirst().performClick()
        app.waitUntil(20_000) { app.runOnUiThread { Support.keyboard(app.activity) } > 100 }
        app.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("http://$HOST:8631/")
        walk.press("Go")
        app.waitUntil(60_000) { app.onAllNodes(ready).fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(1_500)
        check(app.runOnUiThread { Support.keyboard(app.activity) } == 0) { "the keyboard covers the page that was opened" }
        walk.shot("08-web-page")
        walk.tap("Print this page")
        walk.wait(PREVIEW, 90)
        back()
        walk.waitForName("Go")
        back()
        walk.find(HOME)
    }

    /** Two quick taps, before the page has moved. A tile opens one page, and the arrow does not close Home as well. */
    private fun twice() {
        fun quickly(node: SemanticsNodeInteraction) {
            app.mainClock.autoAdvance = false
            repeat(2) { node.performSemanticsAction(SemanticsActions.OnClick) }
            app.mainClock.autoAdvance = true
            app.waitForIdle()
        }
        quickly(walk.button("Files"))
        walk.find("Newest in your folders")
        quickly(app.onAllNodes(hasContentDescription("Back") and hasClickAction()).onFirst())
        walk.wait(HOME)
        Thread.sleep(800)
        check(walk.shows(HOME) && !walk.shows("Newest in your folders")) { "two quick taps on the arrow closed too much or too little" }
    }

    /** No printer is plugged into the emulator, so the page explains what to do. */
    private fun cable() {
        walk.tap("On. Tap for help")
        walk.wait("What the phone sees")
        walk.wait("No USB device")
        walk.shot("19-usb")
        back()
    }

    private fun printing() {
        val document = runBlocking {
            Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
            Support.open("sample.docx")
        }
        check(document.pageCount == 2)
        walk.tap("Printers")
        walk.wait("Office Jet")
        Thread.sleep(3_000)
        walk.shot("11-printers")
        app.onAllNodesWithText("Office Jet").onFirst().performClick()
        walk.wait("Print test page")
        Thread.sleep(2_500)
        walk.shot("12-printer")
        back()
        walk.tap("Home")
        walk.shot("13-home-printer")
        Support.share(app.activity, Support.file("sample.docx"))
        walk.wait(PREVIEW, 180)
        Thread.sleep(2_500)
        walk.shot("14-preview")
        fullScreen()
        app.onAllNodesWithText("More options").onFirst().performScrollTo().performClick()
        walk.shot("15-preview-options")
        walk.tap("Print")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows(PRINTED) }
        walk.wait(PRINTED, 120)
        walk.shot("16-printed")
        walk.tap("Next document")
        walk.tap("Queue")
        walk.wait("Printed", 90)
        walk.shot("16-queue-done")
        walk.tap("Home")
        walk.shot("17-home-recent")
    }

    private fun fullScreen() {
        walk.press("Full screen")
        walk.waitFor("1 of 2")
        Thread.sleep(1_500)
        walk.shot("14-preview-full")
        walk.press("Leave full screen")
        walk.wait(PREVIEW)
    }
}
