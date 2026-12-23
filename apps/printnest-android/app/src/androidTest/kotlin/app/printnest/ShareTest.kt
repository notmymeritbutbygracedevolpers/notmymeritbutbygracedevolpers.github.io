package app.printnest

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Files that arrive from the Share menu and the file manager. Runs on a fresh install, before anybody has seen the welcome screen. */
@RunWith(AndroidJUnit4::class)
class ShareTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun intent(action: String, name: String) = Intent(context, MainActivity::class.java).setAction(action).apply {
        val uri = Uri.parse("content://app.printnest.otherapp/$name")
        if (action == Intent.ACTION_SEND) putExtra(Intent.EXTRA_STREAM, uri).setType("application/octet-stream") else setDataAndType(uri, "application/pdf")
    }

    private fun wait(text: String, seconds: Long = 90) = compose.waitUntil(seconds * 1000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }

    @Test
    fun aFileSharedBeforeTheWelcomeOpens() {
        ActivityScenario.launch<MainActivity>(intent(Intent.ACTION_SEND, "ten.pdf")).use {
            wait("ten.pdf")
            wait("10 pages")
        }
    }

    @Test
    fun aFileSharedWhileAnotherScreenIsOpenReplacesIt() {
        ActivityScenario.launch<MainActivity>(intent(Intent.ACTION_VIEW, "ten.pdf")).use { scenario ->
            wait("10 pages")
            compose.runOnUiThread { scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            wait("What do you want to print?")
            compose.onNodeWithContentDescription("Settings").performClick()
            wait("Print from other apps")
            context.startActivity(intent(Intent.ACTION_SEND, "sample.docx").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            wait("sample.docx")
            wait("2 pages")
        }
    }

    private fun words(text: String) = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    @Test
    fun sharedWordsBecomeAPage() {
        ActivityScenario.launch<MainActivity>(words("Ward round at nine\nBring the charts")).use {
            wait("Ward round at nine")
            wait("1 of 1")
        }
    }

    @Test
    fun aSharedLinkOpensAsAWebPage() {
        ActivityScenario.launch<MainActivity>(words("http://localhost:1/notes")).use {
            wait("Print a web page")
            wait("localhost:1/notes")
        }
    }

    @Test
    fun theAppsOwnFilesAreRefused() {
        val own = Support.asset("ten.pdf")
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, own)).use {
            wait("Start")
            check(compose.onAllNodes(hasText("Print") and hasClickAction()).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty())
        }
    }
}
