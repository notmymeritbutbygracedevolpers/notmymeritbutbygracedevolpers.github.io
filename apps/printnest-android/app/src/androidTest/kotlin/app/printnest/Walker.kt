package app.printnest

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.AssumptionViolatedException

/** What the page says while papers are printed, and when all of them are with the printer. */
const val PRINTING = "Your printer is working"
const val PRINTED = "Everything is with the printer"

/** The title over every error that the app has not foreseen. */
const val MISHAP = "Something went wrong"

/** Words that are always on the first page, and always in the preview. */
const val HOME = "USB cable (OTG)"
const val PREVIEW = "Add a document"

/** Some tests run once more with the phone on its side. Their pictures are kept apart. */
private const val SIDEWAYS = "sideways"

/** Finds things on the screen and presses them. The name of the test is the start of the name of every picture that is kept. Only a test about errors [expects] one. */
class Walker(private val app: ComposeTestRule, name: String, private val expects: Boolean = false) {
    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val onItsSide = InstrumentationRegistry.getArguments().getString("look") == SIDEWAYS
    private val prefix = if (name != SIDEWAYS && onItsSide) "$SIDEWAYS-$name" else name

    fun shows(text: String): Boolean = app.onAllNodesWithText(text).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    fun names(description: String): Boolean = app.onAllNodes(hasContentDescription(description, substring = true)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    fun says(part: String): Boolean = app.onAllNodesWithText(part, substring = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    fun waitFor(part: String, seconds: Long = 30) = app.waitUntil(seconds * 1000) { says(part) }
    fun wait(text: String, seconds: Long = 30) = app.waitUntil(seconds * 1000) { shows(text) }
    fun waitForName(description: String, seconds: Long = 30) = app.waitUntil(seconds * 1000) { names(description) }

    /** The first of these that is a text or the name of a picture. */
    fun waitForOne(vararg words: String, seconds: Long = 30) = app.waitUntil(seconds * 1000) { words.any { shows(it) || names(it) } }

    fun shot(name: String) {
        app.waitForIdle()
        Thread.sleep(700)
        Support.screenshot("$prefix-$name")
        calm()
    }

    /** A test could press what is behind an error, but a finger cannot. So an error that nobody expects ends the test. */
    private fun calm() {
        if (!expects && shows(MISHAP)) {
            val words = app.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(isDialog())).fetchSemanticsNodes(atLeastOneRootRequired = false)
            throw AssertionError("The app shows an error: ${words.map { it.config[SemanticsProperties.Text] }}")
        }
    }

    fun button(text: String): SemanticsNodeInteraction = app.onAllNodes(hasText(text) and hasClickAction()).onFirst()

    /** The action is called directly, because the floating bar can cover the middle of a tile. */
    fun tap(text: String) {
        find(text)
        calm()
        button(text).performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    /** Waits for [text] and scrolls down to it. What is further down on a long page only exists after scrolling there. */
    fun find(text: String, seconds: Long = 30) = seek(hasText(text), text, seconds) { shows(text) }

    private fun seek(wanted: SemanticsMatcher, name: String, seconds: Long, there: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!there()) {
            app.waitForIdle()
            // Rows of small page pictures also scroll, but sideways, and moving them would change what is picked.
            val pages = app.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            for (i in pages.fetchSemanticsNodes(atLeastOneRootRequired = false).indices) {
                try {
                    pages[i].performScrollToNode(wanted)
                    return
                } catch (_: AssertionError) {
                    // It is not in this list. The next one may have it, or it has not come yet.
                }
            }
            if (System.currentTimeMillis() > end) throw AssertionError("'$name' is nowhere on the screen")
            Thread.sleep(300)
        }
    }

    /** The same for a picture or a button without words. */
    fun findName(description: String) = seek(hasContentDescription(description, substring = true), description, 30) { names(description) }

    /** Moves the page with a finger until [text] can really be seen. A page can know a text that is still below the edge. */
    fun bring(text: String) {
        find(text)
        val (x, height) = device.displayWidth / 2 to device.displayHeight
        // A finger has less way on a phone that lies on its side.
        repeat(if (onItsSide) 30 else 10) {
            if (app.onAllNodesWithText(text).onFirst().isDisplayed()) return
            device.swipe(x, height * 3 / 5, x, height * 2 / 5, 30)
            app.waitForIdle()
        }
        app.onAllNodesWithText(text).onFirst().assertIsDisplayed()
    }

    /** Presses a button that has a picture instead of words. */
    fun press(description: String) {
        // Most buttons are there or come by themselves. Only after a while the page is moved, because that can change what it shows.
        val patience = System.currentTimeMillis() + 5_000
        while (!names(description) && System.currentTimeMillis() < patience) Thread.sleep(100)
        seek(hasContentDescription(description, substring = true), description, 30) { names(description) }
        calm()
        app.onAllNodes(hasContentDescription(description, substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        app.waitForIdle()
    }

    /** Does some steps with the phone turned on its side, and turns it back. */
    fun turned(steps: () -> Unit) {
        device.setOrientationLeft()
        settle(wide = true)
        steps()
        if (onItsSide) return
        device.setOrientationNatural()
        settle(wide = false)
    }

    /** The page is laid out anew a little after the phone was turned, and on a slow phone much later. */
    private fun settle(wide: Boolean) {
        app.waitUntil(30_000) {
            val page = app.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = false).maxByOrNull { it.size.width * it.size.height }
            page != null && page.size.width > page.size.height == wide
        }
        Thread.sleep(1_500)
        app.waitForIdle()
    }

    /** A sheet or a menu is a window of its own, so it is Android's Back that closes it, not the page below. */
    fun closeSheet() {
        device.pressBack()
        app.waitForIdle()
        Thread.sleep(600)
        app.waitForIdle()
    }

    /** Holds the phone the way this run wants it. An earlier test may have left it on its side. */
    fun place() {
        if (onItsSide) turned {} else if (!device.isNaturalOrientation) {
            device.setOrientationNatural()
            settle(wide = false)
        }
        app.waitForIdle()
    }

    fun start() {
        place()
        if (shows("Start")) {
            shot("00-welcome")
            tap("Start")
        }
        wait("PrintNest")
    }

    /** Something in a window that belongs to Android or another app. */
    fun outside(pattern: String, seconds: Long = 20): UiObject2? = device.wait(Until.findObject(By.text(Pattern.compile(pattern, Pattern.CASE_INSENSITIVE))), seconds * 1000)

    /** Takes [count] pictures from Android's own photo page. When only one is wanted, a tap on it is enough. */
    fun takePhotos(count: Int, picture: String = "") {
        val photo = By.desc(Pattern.compile("photo.* taken.*", Pattern.CASE_INSENSITIVE))
        val there = device.wait(Until.hasObject(photo), 40_000)
        if (picture.isNotEmpty()) Support.screenshot(picture)
        check(there == true) { "Android shows no photos" }
        device.findObjects(photo).take(count).forEach { it.click() }
        if (count > 1) checkNotNull(outside("(add|done|select).*", 20)) { "no button to take the photos" }.click()
    }

    /** Android's question can take a while to appear, and covers the app until it is answered. */
    fun allowNotifications(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 60_000
        while (!done() && System.currentTimeMillis() < end) outside("allow", 2)?.click()
    }

    /** Runs [steps] and keeps a picture of what a person would have seen when one of them goes wrong. */
    fun follow(name: String, steps: () -> Unit) = try {
        steps()
        calm()
    } catch (e: Throwable) {
        // A test that does not suit this phone is left out, which is no failure.
        if (e !is AssumptionViolatedException) Support.screenshot("$prefix-failed-$name")
        throw e
    }
}
