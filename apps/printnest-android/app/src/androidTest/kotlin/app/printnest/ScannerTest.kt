package app.printnest

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The smart scanner belongs to Google Play services, which an emulator may refuse. Either way the app has to stay
 * alive, also without the usage logging that is removed in the manifest.
 */
@RunWith(AndroidJUnit4::class)
class ScannerTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun tap(text: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun smartScannerOpensOrExplains() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ActivityScenario.launch(MainActivity::class.java).use {
            // The first picture appears when the settings are read. Asking earlier finds no screen at all.
            compose.waitUntil(30_000) { listOf("Start", "Scan").any { compose.onAllNodesWithText(it).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() } }
            if (compose.onAllNodesWithText("Start").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) tap("Start")
            tap("Scan")
            tap("Smart scanner")
            // Either Google's scanner comes to the front, or PrintNest says what is going on.
            val answered = (1..25).any {
                Thread.sleep(1_000)
                device.currentPackageName != Support.context.packageName || compose.onAllNodesWithText("works just as well", substring = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            Support.screenshot("smart-scanner")
            if (device.currentPackageName != Support.context.packageName) device.pressBack()
            assertTrue("nothing happened after the tap", answered)
        }
    }

    @Test
    fun usageLoggingHasNowhereToGo() {
        val senders = Support.context.packageManager.queryIntentServices(Intent().setClassName(Support.context, "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery"), 0)
        assertTrue(senders.toString(), senders.isEmpty())
    }
}
