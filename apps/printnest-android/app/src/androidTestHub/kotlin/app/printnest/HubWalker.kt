package app.printnest

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry

/** The steps that all tests of the hub share. */
class HubWalker(private val app: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    private val look = InstrumentationRegistry.getArguments().getString("look")
    val walk = Walker(app, if (look == null || look == "sideways") "hub" else "hub-$look")

    fun back() = app.runOnUiThread { (app.activity as ComponentActivity).onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    /** Gets past the first page, which is shown once, and waits for the hub. */
    fun start() {
        walk.waitForOne("Start", "Portals")
        walk.place()
        if (walk.shows("Start")) {
            walk.shot("00-welcome")
            type("What is your name?", "Suresh")
            walk.tap("Start")
            walk.allowNotifications { walk.says("Good ") }
        }
        walk.waitFor("Good ", 60)
    }

    /** One of the five places at the bottom, or at the side of a wide screen. */
    fun tab(name: String) {
        val place = hasText(name) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        app.waitUntil(20_000) { app.onAllNodes(place).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        // On a phone that lies on its side there is little height, and all five have to be in sight.
        app.onAllNodes(place).onFirst().assertIsDisplayed()
        app.onAllNodes(place).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    fun type(label: String, text: String) {
        walk.find(label)
        app.onAllNodes(hasText(label) and hasSetTextAction()).onFirst().performTextReplacement(text)
        app.waitForIdle()
    }
}
