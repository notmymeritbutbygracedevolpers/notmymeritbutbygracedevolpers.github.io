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
        val top = app.activity.window.decorView.height - keyboard()
        for ((name, part) in listOf("Port" to (hasText("Port") and hasSetTextAction()), "Connect" to (hasText("Connect") and hasClickAction()))) {
            find(part).performScrollTo()
            app.waitForIdle()
            val place = find(part).fetchSemanticsNode().boundsInWindow
            assertTrue("$name is at $place, the keyboard starts at $top", place.height > 0 && place.bottom <= top)
        }
        walk.shot("connect")
    }
}
