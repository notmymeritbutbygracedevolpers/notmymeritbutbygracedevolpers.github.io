package app.printnest

import android.app.NotificationManager
import android.webkit.WebView
import android.view.ViewGroup
import android.view.View
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import app.printnest.core.data.Wire
import app.printnest.core.design.Bag
import app.printnest.core.hub.Client
import app.printnest.core.hub.PaperKind
import app.printnest.core.hub.Reason
import app.printnest.core.hub.Source
import app.printnest.hub.data.SyncResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** The hub and the world outside: a portal of an insurer, and the user's own Google Sheet. Both are stand-ins, see ci/world.js. */
@RunWith(AndroidJUnit4::class)
class WorldTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val hub by lazy { HubWalker(app) }
    private val walk get() = hub.walk
    private val store get() = Agency.hooks.store()

    private suspend fun world(): Bag = checkNotNull(Bag.of(Wire.get("$WORLD/state"))) { "the stand-ins do not answer" }

    /** A field of the page in the portal. A finger and the keyboard fill it in, as a user would. */
    private fun write(nth: Int, text: String) {
        val field = By.clazz("android.widget.EditText")
        checkNotNull(walk.device.wait(Until.findObject(field), 60_000)) { "the page of the portal has no fields" }
        walk.device.findObjects(field)[nth].click()
        Thread.sleep(1_200)
        Support.shell("input text $text")
        Thread.sleep(600)
    }

    /** The page itself, as it stands in the app right now. */
    private fun page(): WebView? {
        fun find(view: View): WebView? = view as? WebView ?: (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) } }
        return app.runOnUiThread { find(app.activity.window.decorView) }
    }

    private fun ask(script: String): String {
        val answer = LinkedBlockingQueue<String>()
        app.runOnUiThread { page()?.evaluateJavascript(script) { answer.offer(it) } }
        return answer.poll(10, TimeUnit.SECONDS).orEmpty().trim('"')
    }

    private fun waitOnPage(what: String, script: String): String {
        val end = System.currentTimeMillis() + 40_000
        while (System.currentTimeMillis() < end) {
            ask(script).takeIf { it.isNotEmpty() && it != "null" && it != "false" }?.let { return it }
            Thread.sleep(400)
        }
        error("$what is not on the page of the portal. There is: ${ask("document.body.innerText")}")
    }

    /** Where something stands in the window of the page, in dots of the screen. */
    private class Spot(val left: Int, val top: Int, val wide: Int, val high: Int, val x: Float, val y: Float) {
        val seen: Boolean get() = x > EDGE && x < wide - EDGE && y > EDGE && y < high - EDGE
        override fun toString() = "at ${x.toInt()}, ${y.toInt()} of $wide x $high"
    }

    private fun spot(text: String, find: String): Spot {
        val (x, y) = waitOnPage("'$text'", "(function () { $find var r = e.getBoundingClientRect(); return [r.left + r.width / 2 + window.pageXOffset, r.top + r.height / 2 + window.pageYOffset].join(' '); })()").split(' ').map { it.toFloat() }
        return app.runOnUiThread {
            checkNotNull(page()).run {
                val corner = IntArray(2).also(::getLocationOnScreen)
                // Pages ask for other widths than that of the phone, and engines count them in different ways. The view knows how large it draws the page.
                @Suppress("DEPRECATION") val large = scale
                Spot(corner[0], corner[1], width, height, x * large - scrollX, y * large - scrollY)
            }
        }
    }

    /**
     * Presses a link or a button in the page with a finger. The page says where it stands, because the tools of Android do not
     * see into every web engine. What is not to be seen yet is brought into view the way a person does it, by swiping.
     */
    private fun tapOnPage(text: String) {
        val find = "var e = [].filter.call(document.querySelectorAll('a,button'), function (x) { return x.textContent.trim() === '$text'; })[0];"
        waitOnPage("'$text'", "(function () { $find if (!e) return ''; e.scrollIntoView(false); return 'there'; })()")
        val seen = mutableListOf<Spot>()
        repeat(8) {
            Thread.sleep(700)
            val spot = spot(text, find).also { seen += it }
            if (spot.seen) {
                println("RAN: '$text' is $spot")
                walk.device.click(spot.left + spot.x.toInt(), spot.top + spot.y.toInt())
                return
            }
            val (from, to) = if (spot.y > 0) 0.8f to 0.35f else 0.35f to 0.8f
            val middle = spot.left + spot.wide / 2
            walk.device.swipe(middle, spot.top + (spot.high * from).toInt(), middle, spot.top + (spot.high * to).toInt(), 40)
        }
        error("'$text' does not come into the visible part of the page: $seen")
    }

    /** Signing in once, taking over the list of renewals, fetching a policy, and coming back without typing anything. */
    @Test
    fun aPortalKeepsItsLogin() = walk.follow("portal") {
        hub.start()
        Agency.fill()
        val before = runBlocking { Agency.hooks.logins().forget(HOST); world() }.int("logins")
        hub.tab("Portals")
        walk.press("Add a page")
        walk.wait("Address")
        hub.type("Name", "Example Insurance")
        hub.type("Address", "$HOST:9443/login")
        Espresso.closeSoftKeyboard()
        walk.tap("Add")
        walk.tap("Example Insurance")
        write(0, "agent7")
        write(1, "Example-7!")
        walk.device.pressBack()
        walk.shot("40-portal-login")
        tapOnPage("Sign in")
        walk.wait("Keep this login on the phone?", 60)
        assertNull("nothing is kept before the user says so", runBlocking { Agency.hooks.logins().of("$WORLD/login") })
        walk.shot("41-portal-keep")
        walk.tap("Keep")
        app.waitUntil(20_000) { runBlocking { Agency.hooks.logins().of("$WORLD/login") } != null }

        walk.tap("Read this page")
        walk.wait("3 policies found")
        walk.shot("42-portal-found")
        walk.tap("Take over 3 policies")
        walk.waitFor("3 new")
        walk.tap("Done")
        val taken = checkNotNull(store.state.value).contracts.filter { it.source == Source.PORTAL }
        assertEquals(setOf("Mathew Varghese", "Leela Nair", "Thomas Kurian"), taken.map { it.name }.toSet())
        assertTrue("each has a last day, an amount and a folder", taken.all { it.end != null && it.amount > 0 && it.client.isNotEmpty() })
        assertEquals("a customer who is known keeps the one folder", 1, checkNotNull(store.state.value).clients.count { it.name == "Mathew Varghese" })

        val lists = runBlocking { world() }.int("lists")
        download("Download policy", "43-portal-policy")
        walk.tap("Open its page in the hub")
        walk.wait("How far is the renewal?")
        walk.waitFor("Print or send the policy")
        walk.shot("44-portal-policy-page")
        hub.back()
        // Whoever comes back from a policy finds the list as it was. The portal is not asked again, and the policy does not come a second time.
        waitOnPage("the list", "document.body.innerText.indexOf('Mathew Varghese') >= 0")
        Thread.sleep(2_000)
        assertEquals("the page went on living", lists, runBlocking { world() }.int("lists"))
        assertFalse("nothing arrives twice", walk.shows("The policy is ready to print"))

        tapOnPage("Sign out")
        walk.wait("Login filled in", 60)
        assertEquals("agent7 10", waitOnPage("the login", "document.getElementById('user').value + ' ' + document.querySelector('[type=password]').value.length"))
        walk.shot("45-portal-filled")
        tapOnPage("Sign in")
        // This one is made by a script in the page, which no download tool could fetch by its address.
        download("Download again", "46-portal-policy-again")
        walk.closeSheet()
        assertFalse("a login that is kept is not asked for again", walk.shows("Keep this login on the phone?"))
        // Android's Back goes through the pages of the portal first. There the form is filled in again, although the page knows the name already.
        walk.press("Back")
        hub.tab("Hub")
        hub.tab("Portals")
        walk.waitForName("The login is kept. Tap to forget it")
        walk.press("The login is kept. Tap to forget it")
        walk.tap("Forget it")
        app.waitUntil(20_000) { runBlocking { Agency.hooks.logins().of("$WORLD/login") } == null }
        assertEquals("signed in twice, once typed and once filled in", before + 2, runBlocking { world() }.int("logins"))
    }

    private fun download(button: String, picture: String) {
        tapOnPage(button)
        walk.wait("The policy is ready to print", 120)
        Thread.sleep(1_000)
        walk.shot(picture)
        val manager = Support.context.getSystemService(NotificationManager::class.java)
        if (manager.areNotificationsEnabled()) app.waitUntil(20_000) { manager.activeNotifications.any { it.notification.channelId == "policies" } }
    }

    /** What is on the phone is in the sheet, what is written at the computer is on the phone, and papers go into Drive and come back. */
    @Test
    fun theSheetAndThePhoneAgree() = runBlocking {
        hub.start()
        Agency.fill()
        val sync = Agency.hooks.sync()
        val prefs = Agency.hooks.prefs()
        prefs.change { it.copy(sheet = "$WORLD/exec", sheetName = "Test sheet", stamp = 0) }
        store.sendAll()
        sync.setKey("a wrong key")
        assertEquals("a wrong key opens nothing", Reason.WRONG_KEY, sync.run().reason)
        sync.setKey(KEY)
        val first = settled { sync.run() }
        assertTrue("$first", first.worked && first.sent > 40)
        var state = store.open()
        val rows = checkNotNull(world().inner("sheets"))
        assertTrue("every client has a line in the sheet", rows.int("Clients") >= state.clients.size)
        assertTrue("every policy has a line in the sheet", rows.int("Policies") >= state.contracts.size)
        assertTrue("every line of the books is there", rows.int("Ledger") >= state.lines.size)

        // Papers are sent a few at a time.
        repeat(6) { sync.run() }
        state = store.open()
        assertTrue("all papers are in Drive", state.papers.filter { it.file.isNotEmpty() }.all { it.drive.isNotEmpty() })
        assertEquals(state.papers.count { it.file.isNotEmpty() }, world().int("drive"))
        val paper = state.papers.first { it.kind == PaperKind.RC_FRONT }
        Agency.hooks.files().delete(paper.file)
        assertFalse(Agency.hooks.files().has(paper.file))
        assertTrue("a paper comes back from Drive", sync.fetch(paper))
        assertNotNull(Agency.hooks.files().picture(paper.file, 200))

        Wire.get("$WORLD/computer?job=Call%20Mary")
        val second = settled { sync.run() }
        assertTrue("$second", second.worked && second.got >= 1)
        assertTrue("a job from the computer", store.open().tasks.any { it.title == "Call Mary" && !it.done })
        // A change on the phone goes out by itself a few seconds later, without any button.
        val before = world().int("sheet")
        store.save(Client("client-new", "Nina George", place = "Pala"))
        var waited = 0
        while (world().int("sheet") <= before + 1 && waited++ < 40) delay(500)
        delay(1_500)
        assertEquals("nothing is left to be sent", 0, store.countWaiting())
        assertTrue(checkNotNull(world().inner("sheets")).int("Clients") > rows.int("Clients"))
        sync.unlink()
        assertTrue(prefs.now().sheet.isEmpty())
    }

    /** Sometimes the network between an emulator and its computer stands still for a moment. */
    private suspend fun settled(run: suspend () -> SyncResult): SyncResult {
        repeat(3) {
            val result = run()
            if (!result.offline) return result
            println("REPEATED: the sheet did not answer at first: ${result.detail}")
            delay(4_000)
        }
        return run()
    }

    private companion object {
        const val WORLD = "https://$HOST:9443"
        const val EDGE = 12

        /** The same key stands in the script that the test of core/hub has written. */
        const val KEY = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJ"
    }
}
