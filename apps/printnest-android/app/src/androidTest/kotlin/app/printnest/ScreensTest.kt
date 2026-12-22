package app.printnest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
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

    private val prefix = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("look") ?: "phone"

    private fun wait(text: String, seconds: Long = 30) = app.waitUntil(seconds * 1000) { app.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
    private fun shot(name: String) {
        app.waitForIdle()
        Thread.sleep(700)
        Support.screenshot("$prefix-$name")
    }

    private fun button(text: String): SemanticsNodeInteraction = app.onAllNodes(hasText(text) and hasClickAction()).onFirst()
    private fun tap(text: String) {
        wait(text)
        // The action is called directly, because the floating bar can cover the middle of a tile.
        button(text).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    @Test
    fun everyScreenOpens() = try {
        walk()
    } catch (e: Throwable) {
        // The picture shows what the person would have seen when it went wrong.
        Support.screenshot("$prefix-failed")
        throw e
    }

    private fun walk() {
        app.waitForIdle()
        if (app.onAllNodesWithText("Start").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
            shot("00-welcome")
            tap("Start")
        }
        wait("PrintNest")
        shot("01-home")
        tap("Printers")
        shot("02-printers")
        tap("Create")
        shot("03-create")
        tap("Queue")
        shot("04-queue")
        tap("Home")
        makers()
        smallScreens()
        printing()
    }

    private fun makers() {
        for ((name, file) in listOf("Lined paper" to "paper", "Calendar" to "calendar")) {
            tap("Create")
            app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(name))
            tap(name)
            wait("Continue to print")
            shot("05-make-$file")
            back()
        }
        tap("Business cards")
        app.onAllNodes(hasText("Name") and androidx.compose.ui.test.hasSetTextAction()).onFirst().performScrollTo().performTextInput("Asha Kumar")
        app.onAllNodes(hasText("Job or role") and androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("Nursing student")
        app.onAllNodes(hasText("Phone") and androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("+91 90000 00000")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        shot("05-make-cards")
        back()
        tap("Home")
    }

    private fun smallScreens() {
        app.onAllNodes(hasText("Scan") and hasClickAction()).onFirst().performClick()
        wait("Smart scanner")
        shot("06-scan")
        back()
        tap("PDF tools")
        wait("Join files")
        shot("07-tools")
        back()
        tap("Web page")
        wait("Any page, on paper")
        shot("08-web")
        back()
        app.onNodeWithContentDescription("Settings").performClick()
        wait("Look")
        shot("09-settings")
        app.onAllNodesWithText("User guide").onFirst().performScrollTo().performClick()
        wait("Add your printer")
        shot("10-guide")
        back()
        back()
    }

    private fun printing() {
        val document = runBlocking {
            Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
            Support.open("sample.docx")
        }
        tap("Printers")
        wait("Office Jet")
        Thread.sleep(3_000)
        shot("11-printers")
        app.onAllNodesWithText("Office Jet").onFirst().performClick()
        wait("Print test page")
        Thread.sleep(2_500)
        shot("12-printer")
        back()
        tap("Home")
        shot("13-home-printer")
        val uri = androidx.core.content.FileProvider.getUriForFile(Support.context, "${Support.context.packageName}.files", java.io.File(Support.context.cacheDir, "shared/sample.docx"))
        check(document.pageCount == 2)
        open(uri)
        wait("Copies", 180)
        Thread.sleep(2_500)
        shot("14-preview")
        app.onAllNodesWithText("More options").onFirst().performScrollTo().performClick()
        shot("15-preview-options")
        app.onAllNodes(hasText("Print") and hasClickAction()).onFirst().performClick()
        allowNotifications { app.onAllNodesWithText("Print queue").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        wait("Print queue")
        app.waitUntil(90_000) { app.onAllNodesWithText("Printed").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        shot("16-queue-done")
        tap("Home")
        shot("17-home-recent")
    }

    /** Sends the file the way another app's share menu does. */
    private fun open(uri: android.net.Uri) = app.runOnUiThread {
        val model = androidx.lifecycle.ViewModelProvider(app.activity)[AppViewModel::class.java]
        model.shared.value = listOf(uri)
    }

    /** Android's question can take a while to appear, and covers the app until it is answered. */
    private fun allowNotifications(done: () -> Boolean) {
        val device = androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
        val allow = androidx.test.uiautomator.By.text(java.util.regex.Pattern.compile("allow", java.util.regex.Pattern.CASE_INSENSITIVE))
        val end = System.currentTimeMillis() + 60_000
        while (!done() && System.currentTimeMillis() < end) device.wait(androidx.test.uiautomator.Until.findObject(allow), 2_000)?.click()
    }
}
