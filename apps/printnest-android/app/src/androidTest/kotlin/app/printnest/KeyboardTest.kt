package app.printnest

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** While somebody types, everything on the page can still be reached above the keyboard. */
@RunWith(AndroidJUnit4::class)
class KeyboardTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk = Walker(app, "keyboard")

    /** The height of the keyboard in pixels, or 0 while there is none. */
    private fun keyboard(): Int = app.runOnUiThread {
        val insets = ViewCompat.getRootWindowInsets(app.activity.window.decorView)
        if (insets?.isVisible(WindowInsetsCompat.Type.ime()) == true) insets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
    }

    private fun find(what: SemanticsMatcher) = app.onAllNodes(what).onFirst()

    @Test
    fun nothingHidesBehindTheKeyboard() = walk.follow("typing") {
        walk.start()
        walk.tap("Printers")
        app.waitUntil(20_000) { walk.shows("Find printers") || walk.shows("Add") }
        walk.tap(if (walk.shows("Find printers")) "Find printers" else "Add")
        walk.tap("By address")
        walk.wait("Address or name")
        find(hasText("Address or name") and hasSetTextAction()).performScrollTo().performClick()
        app.waitUntil(20_000) { keyboard() > 100 }
        find(hasText("Address or name") and hasSetTextAction()).performTextInput("10.0.2.2")
        walk.shot("typing")
        seen("Port", hasText("Port") and hasSetTextAction())
        seen("Connect", hasText("Connect") and hasClickAction())
        walk.shot("connect")
    }

    /** The studio has large buttons at the bottom. On a phone that lies on its side they must not push the fields away. */
    @Test
    fun aCoverIsFilledInAboveTheKeyboard() = walk.follow("cover") {
        walk.start()
        walk.tap("Policy cover")
        val field = hasText("Vehicle number") and hasSetTextAction()
        app.waitUntil(60_000) { app.onAllNodes(field).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        find(field).performScrollTo().performClick()
        app.waitUntil(20_000) { keyboard() > 100 }
        walk.shot("cover")
        seen("Vehicle number", field)
        seen("Add a text", hasText("Add a text") and hasClickAction())
        Espresso.closeSoftKeyboard()
        app.waitUntil(20_000) { keyboard() == 0 }
        walk.shot("cover-afterwards")
    }

    /** Scrolls to [part]. The whole of it has to be above the keyboard then. */
    private fun seen(name: String, part: SemanticsMatcher) {
        find(part).performScrollTo()
        app.waitForIdle()
        val top = app.activity.window.decorView.height - keyboard()
        val node = find(part).fetchSemanticsNode()
        val place = node.boundsInWindow
        assertTrue("$name is at $place, the keyboard starts at $top", place.height > node.size.height * 0.95f && place.bottom <= top)
    }
}
