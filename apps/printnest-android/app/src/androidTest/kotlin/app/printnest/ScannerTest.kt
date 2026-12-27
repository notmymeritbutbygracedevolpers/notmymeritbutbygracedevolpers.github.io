package app.printnest

import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterEndpoint
import app.printnest.print.service.GlassJob
import app.printnest.print.service.ScannerChoice
import app.printnest.print.service.ScannerWay
import app.printnest.render.ImageTools
import app.printnest.render.MarkKind
import app.printnest.render.PageMark
import app.printnest.render.Quad
import app.printnest.render.scan.ScanPaper
import app.printnest.scan.epson.ScanArea
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Scanning with the camera and with the glass of a printer. ci/epson_scanner.py plays the scanner of an Epson L3150 on the network. */
@RunWith(AndroidJUnit4::class)
class ScannerTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "scan") }
    private val shelf get() = Support.hooks.shelf()

    /** Which phones have a camera is decided in the workflow file. The others show that the app copes without one. */
    private val hasCamera get() = Build.VERSION.SDK_INT in setOf(30, 34)

    @Test
    fun theCameraTakesPages() = walk.follow("camera") {
        runBlocking { shelf.clear() }
        walk.start()
        walk.tap("Scan")
        walk.wait("Scan with the camera")
        walk.shot("01-hub")
        walk.tap("Scan with the camera")
        // The app says first what the camera is for. Then Android asks once.
        walk.waitForOne("Continue", "Close the camera")
        if (walk.shows("Continue")) walk.tap("Continue")
        val end = System.currentTimeMillis() + 60_000
        while (!walk.names("Close the camera") && System.currentTimeMillis() < end) walk.outside("(while using the app|allow|only this time)", 2)?.click()
        walk.waitForName("Close the camera")
        Thread.sleep(6_000)
        walk.shot("02-camera")
        if (hasCamera) {
            walk.press("Take the page")
            runBlocking { withTimeout(60_000) { shelf.pile.first { it != null && it.pages.isNotEmpty() } } }
            walk.press("Take the page")
            runBlocking { withTimeout(60_000) { shelf.pile.first { it != null && it.pages.size >= 2 } } }
            walk.shot("03-camera-two-pages")
            walk.press("Close the camera")
            walk.wait("Filters", 30)
            Thread.sleep(2_000)
            walk.shot("04-pages")
            // One page more. Whoever presses the number while the camera still works on a page sees that page too.
            walk.tap("Add page")
            walk.waitForName("Take the page")
            walk.tap("Auto")
            Thread.sleep(6_000)
            app.waitUntil(40_000) { app.onAllNodes(hasContentDescription("Take the page") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            val before = runBlocking { shelf.open().pages.size }
            walk.press("Take the page")
            walk.tap("$before")
            walk.wait("Page ${before + 1} of ${before + 1}", 60)
        } else {
            walk.wait("The camera does not answer", 40)
            walk.press("Close the camera")
        }
        println("RAN: camera on Android ${Build.VERSION.SDK_INT}, ${runBlocking { shelf.open().pages.size }} pages")
        runBlocking { shelf.clear() }
    }

    private val glass = ScannerChoice("EPSON L3150 Series", ScannerWay.EPSON, HOST)

    /** The same way as in the app: look first, then scan a part of the glass in fine quality. */
    @Test
    fun aScannerOnTheNetworkScans() = runBlocking {
        val gateway = Support.hooks.scanners()
        val scanner = gateway.open(glass)
        println("RAN: ${scanner.details}")
        assertTrue(scanner.details.color && 600 in scanner.details.resolutions && scanner.details.widthMm > 210)
        val file = File(Support.context.cacheDir, "glass.jpg")
        var heard = 0L
        gateway.talking(glass) { scanner.scan(GlassJob(150, true, ScanArea(0f, 0f, 210f, 297f)), { file }, { _, bytes -> heard = bytes }) { false } }
        gateway.talking(glass) { scanner.close() }
        val picture = ImageTools.decode(file, ImageTools.PRINT_PIXELS)
        Support.save(ImageTools.decode(file, 700_000), "scan-glass")
        assertEquals(210 / 25.4f * 150, picture.width.toFloat(), 12f)
        assertEquals(297 / 25.4f * 150, picture.height.toFloat(), 12f)
        assertEquals(file.length(), heard)
    }

    @Test
    fun theGlassWithAFinger() = walk.follow("glass") {
        runBlocking {
            shelf.clear()
            Support.printer("EPSON L3150 Series", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print"))
        }
        walk.start()
        walk.tap("Scan")
        walk.wait("Scan with the printer")
        // The same printer can be saved under another name by an earlier test.
        walk.waitFor("L3150", 40)
        walk.shot("10-hub")
        walk.tap(if (walk.shows("EPSON L3150 Series")) "EPSON L3150 Series" else "Epson L3150")
        walk.wait("Look first", 60)
        walk.shot("11-glass")
        walk.tap("Look first")
        app.waitUntil(90_000) { !walk.shows("Taking a quick look") && walk.shows("Look first") }
        Thread.sleep(1_500)
        walk.shot("12-looked")
        walk.tap("Scan")
        runBlocking { withTimeout(120_000) { shelf.pile.first { it != null && it.pages.isNotEmpty() } } }
        walk.wait("Filters", 60)
        Thread.sleep(2_000)
        walk.shot("13-page")
        walk.tap("Done")
        walk.wait("Your scan is ready")
        walk.shot("14-ready")
        walk.tap("Save or send")
        walk.wait("Save on this phone")
        walk.shot("15-send")
        walk.closeSheet()
        walk.tap("Done")
        walk.wait("Your scan is ready")
        walk.tap("Print")
        walk.wait(PREVIEW, 60)
        walk.shot("16-print")
    }

    /** A scanner that is switched off. The page says so and can try again, and nothing more is heard of it once the page was left. */
    @Test
    fun aScannerThatDoesNotAnswer() = walk.follow("silent") {
        val name = "EPSON L3150 upstairs"
        val far = runBlocking {
            shelf.clear()
            Support.printer(name, PrinterEndpoint(ConnectionType.IPP, NOBODY, 8631, "ipp/print"), PrinterCapabilities(makeAndModel = "EPSON L3150 Series"))
        }
        try {
            walk.start()
            walk.tap("Scan")
            walk.wait(name, 40)
            walk.tap(name)
            walk.wait("Waking the scanner")
            app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
            walk.wait("Scan with the printer")
            Thread.sleep(12_000)
            assertFalse("The user has left, but still hears of it", walk.shows("OK"))
            walk.tap(name)
            repeat(2) {
                walk.wait("OK", 60)
                walk.shot("20-no-answer")
                walk.tap("OK")
                app.waitUntil(10_000) { app.onAllNodes(hasText("Try again") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
                if (it == 0) walk.tap("Try again")
            }
        } finally {
            runBlocking { Support.hooks.printers().remove(far.id) }
        }
    }

    /** Android may close an app while its pages wait. They have to be there again. */
    @Test
    fun pagesSurviveAndBecomeAPdf() = runBlocking {
        shelf.clear()
        val files = shelf.bring(listOf(Support.asset("page-photo.jpg"), Support.asset("photo-0.jpg")))
        shelf.add(files, PageLook.AUTO, findEdges = true)
        assertEquals(2, shelf.open().pages.size)
        assertTrue("kept in a file", File(Support.context.filesDir, "scan").walkTopDown().any { it.extension == "json" && it.length() > 20 })
        val clean = shelf.develop(shelf.open().pages[0], 900_000)
        Support.save(clean, "scan-cleaned")
        shelf.change { it.copy(paper = ScanPaper.entries.first()) }
        assertEquals(2, shelf.document("Two pages").pageCount)
        shelf.clear()
        assertEquals(0, shelf.open().pages.size)
    }

    /** What was written on a page stays on the same place of the paper when the page is turned or cut afterwards. */
    @Test
    fun writingStaysOnItsPlace() = runBlocking {
        shelf.clear()
        shelf.add(shelf.bring(listOf(Support.asset("photo-0.jpg"))), PageLook.ORIGINAL, findEdges = false)
        val id = shelf.open().pages.single().id
        val marks = listOf(
            PageMark(1, 0, MarkKind.COVER, listOf(0.2f, 0.1f, 0.5f, 0.3f), Color.GREEN), PageMark(2, 0, MarkKind.CHECK, listOf(0.6f, 0.45f, 0.8f, 0.6f), Color.RED, 9f),
            PageMark(3, 0, MarkKind.TEXT, listOf(0.1f, 0.7f, 0.9f, 0.85f), Color.BLUE, 44f, "Signed here", bold = true), PageMark(4, 0, MarkKind.UNDERLINE, listOf(0.1f, 0.85f, 0.7f, 0.9f), Color.BLACK, 6f),
        )
        shelf.changePage(id) { it.copy(marks = marks) }
        val before = shelf.develop(shelf.open().pages.single(), 400_000)
        shelf.reshape(id) { it.copy(turns = 1) }
        val turned = shelf.develop(shelf.open().pages.single(), 400_000)
        assertEquals(before.width to before.height, turned.height to turned.width)
        val places = (0 until before.height step 2).flatMap { y -> (0 until before.width step 2).map { it to y } }
        val wrong = places.count { (x, y) -> abs(ImageTools.luma(before.getPixel(x, y)) - ImageTools.luma(turned.getPixel(before.height - 1 - y, x))) > 60 }
        Support.save(turned, "written-and-turned")
        assertTrue("$wrong of ${places.size} places are different", wrong < places.size / 50)
        // A tenth is cut off on each side. The middle of the green box was at 0.35 and 0.2 of the paper.
        shelf.reshape(id) { it.copy(quad = Quad.inset(0.1f)) }
        val cut = shelf.develop(shelf.open().pages.single(), 400_000)
        Support.save(cut, "written-and-cut")
        assertEquals("the green box", Color.GREEN, cut.getPixel(((1 - (0.2f - 0.1f) / 0.8f) * cut.width).toInt(), ((0.35f - 0.1f) / 0.8f * cut.height).toInt()))
        shelf.clear()
    }

    @Test
    fun usageLoggingHasNowhereToGo() {
        assumeTrue(Build.VERSION.SDK_INT >= 26)
        val senders = Support.context.packageManager.queryIntentServices(Intent().setClassName(Support.context, "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery"), 0)
        assertTrue(senders.toString(), senders.isEmpty())
    }
}
