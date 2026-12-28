package app.printnest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.design.Design
import app.printnest.core.design.PhotoItem
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.PageLook
import app.printnest.core.model.PrinterEndpoint
import app.printnest.render.CutOut
import app.printnest.render.ImageTools
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A person without the wall behind, pictures that go straight into a layout, pages in colour and in black and white, and the magnifying glass. */
@RunWith(AndroidJUnit4::class)
class LayersTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "layers") }
    private val designs get() = Support.hooks.designs()

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    private fun Design.places() = pages.flatMap { it.items }.filterIsInstance<PhotoItem>()

    /** The portrait is drawn, so it is known for every dot whether it belongs to the person. */
    @Test
    fun aPersonIsCutOutPrecisely() = runBlocking {
        val picture = ImageTools.decode(Support.file("portrait.jpg"), 2_000_000)
        val truth = BitmapFactory.decodeFile(Support.file("portrait-mask.png").path)
        val small = CutOut.working(picture)
        val matte = checkNotNull(CutOut.people(small)) { "nobody was found in the portrait" }
        var both = 0
        var either = 0
        for (y in 0 until truth.height step 4) for (x in 0 until truth.width step 4) {
            val real = Color.red(truth.getPixel(x, y)) > 127
            val found = matte.at(x / truth.width.toFloat(), y / truth.height.toFloat()) > 127
            if (real && found) both++
            if (real || found) either++
        }
        val blue = 0xFF1E5AA8.toInt()
        val done = CutOut.compose(picture, matte, blue)
        Support.save(Bitmap.createScaledBitmap(done, 720, 720 * done.height / done.width, true), "layers-cut-out")
        println("RAN: the person was found with ${both * 100 / either} percent agreement")
        assertTrue("the person was found with ${both * 100 / either} percent agreement", both > either * 0.95)
        for ((x, y) in listOf(0.03f to 0.03f, 0.95f to 0.04f, 0.9f to 0.2f, 0.03f to 0.55f)) assertEquals("the wall is blue now", blue, done.getPixel((x * done.width).toInt(), (y * done.height).toInt()))
        val face = done.getPixel((done.width * 0.47f).toInt(), (done.height * 0.42f).toInt())
        assertTrue("the face kept its colour", Color.red(face) > Color.blue(face) + 30)
    }

    /** Two photos of the photo page become a page with cards, and every one of them can still be moved. */
    @Test
    fun photosGoIntoALayout() = walk.follow("photos") {
        walk.start()
        Support.share(app.activity, Support.file("photo-0.jpg"), Support.file("photo-1.jpg"))
        walk.waitForName("Page 1 of 1, 2 photos", 60)
        walk.tap("Layout")
        walk.tap("Cards, papers")
        pick("01-choose")
        val made = newest()
        assertEquals("both photos stand on the page", 2, made.places().count { it.photo.isNotEmpty() })
        walk.shot("02-page")
        walk.tap("Print")
        walk.wait(PREVIEW, 90)
        walk.shot("03-preview")
    }

    /** Pages of a scan go the same way, and an empty layout can be filled by the scanner later. */
    @Test
    fun scansGoIntoALayout() = walk.follow("scans") {
        val shelf = Support.hooks.shelf()
        runBlocking {
            shelf.clear()
            shelf.add(shelf.bring(listOf(Support.asset("page-photo.jpg"), Support.asset("photo-0.jpg"))), PageLook.AUTO, findEdges = true)
        }
        walk.start()
        walk.tap("Scan")
        walk.wait("Scan into a layout")
        walk.shot("04-scan")
        walk.tap("Scan into a layout")
        walk.wait("Choose a layout")
        walk.shot("05-scan-empty-layout")
        walk.closeSheet()
        walk.tap("Go on")
        walk.wait("Into a layout", 30)
        walk.tap("Into a layout")
        pick("06-scan-choose")
        assertEquals("both pages stand on one sheet", 2, newest().places().count { it.photo.isNotEmpty() })
        walk.shot("07-scan-page")
        runBlocking { shelf.clear() }
    }

    private fun pick(picture: String) {
        walk.wait("Choose a layout")
        Thread.sleep(1_500)
        walk.shot(picture)
        walk.tap("2 in a row")
        walk.wait("Elements", 60)
        Thread.sleep(1_500)
    }

    private fun newest(): Design = runBlocking { checkNotNull(designs.load(designs.list().first().id)) }

    /** The first page in colour and the rest in black and white, chosen with one tap, printed as two runs. */
    @Test
    fun pagesInColourAndInBlackAndWhite() = walk.follow("colours") {
        runBlocking { Support.printer("Office Jet", PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print")) }
        walk.start()
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait(PREVIEW, 60)
        walk.tap("Colour or B&W")
        walk.tap("Only the first in colour")
        Thread.sleep(2_000)
        walk.shot("08-page-colours")
        val before = runBlocking { Support.hooks.jobs().jobs.first() }.map { it.id }.toSet()
        walk.tap("Print")
        walk.allowNotifications { walk.shows(PRINTING) || walk.shows(PRINTED) }
        walk.wait(PRINTED, 150)
        val jobs = runBlocking { Support.hooks.jobs().jobs.first() }.filter { it.id !in before }.sortedBy { it.id }
        assertEquals("one run in colour, one without", listOf(ColorMode.COLOR, ColorMode.MONO), jobs.map { it.settings.color })
        assertEquals("only the first page is in colour", listOf("1", "2-10"), jobs.map { it.settings.pageRange })
        walk.shot("09-page-colours-printed")
    }

    /** Only some of the test phones have a camera. The others show that the page copes without one. */
    @Test
    fun theMagnifyingGlass() = walk.follow("glass") {
        walk.start()
        walk.tap("Magnifier")
        walk.waitForOne("Continue", "Hold")
        if (walk.shows("Continue")) walk.tap("Continue")
        val end = System.currentTimeMillis() + 60_000
        while (!walk.shows("Hold") && System.currentTimeMillis() < end) walk.outside("(while using the app|allow|only this time)", 2)?.click()
        walk.wait("Hold")
        Thread.sleep(5_000)
        walk.shot("10-magnifier")
        if (Build.VERSION.SDK_INT !in setOf(30, 34)) {
            walk.waitFor("The camera does not answer", 40)
            return@follow
        }
        walk.tap("Hold")
        walk.wait("Go on")
        walk.tap("White on black")
        walk.shot("11-magnifier-held")
        app.waitUntil(20_000) { app.onAllNodes(hasText("Read the text") and hasClickAction() and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        walk.tap("Read the text")
        walk.wait("What is written there", 60)
        walk.shot("12-magnifier-text")
        walk.closeSheet()
        back()
    }
}
