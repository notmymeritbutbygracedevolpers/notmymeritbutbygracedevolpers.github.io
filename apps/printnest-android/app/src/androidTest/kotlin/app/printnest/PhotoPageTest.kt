package app.printnest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.core.model.Arrange
import app.printnest.core.model.CropBox
import app.printnest.core.model.PhotoEdit
import app.printnest.core.model.PhotoProject
import app.printnest.core.model.PhotoSetup
import app.printnest.render.DocumentKind
import app.printnest.render.ImageTools
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.create.PhotoPainter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Several photos on a page: next to each other, whole, and moved by hand. */
@RunWith(AndroidJUnit4::class)
class PhotoPageTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, InstrumentationRegistry.getArguments().getString("look") ?: "phone") }

    private fun paper(): SemanticsNodeInteraction = app.onAllNodes(hasContentDescription("Page 1 of", substring = true)).onFirst()

    /** A point of upright A4 or Letter paper, which stands in the middle of the canvas. 0 is the left or upper edge, 1 the other one. */
    private fun TouchInjectionScope.on(x: Float, y: Float): Offset {
        val shape = Support.photoPaper.let { it.widthMm / it.heightMm }
        val tall = minOf(height - 88f, (width - 88f) / shape)
        return Offset(width / 2f + (x - 0.5f) * tall * shape, height / 2f + (y - 0.5f) * tall)
    }

    @Test
    fun photosAreArrangedByHandAndPrinted() = walk.follow("photos") {
        walk.start()
        Support.share(app.activity, *Array(4) { Support.file("photo-$it.jpg") })
        walk.waitForName("Page 1 of 1, 4 photos", 60)
        Thread.sleep(1_500)
        walk.shot("20-photos")
        walk.tap("Another arrangement")
        walk.shot("20-photos-other")
        walk.tap("Side by side")
        walk.tap("Spaces")
        repeat(5) { walk.press("More: Space between photos") }
        walk.shot("21-photos-spaces")
        walk.tap("Layout")
        walk.tap("By hand")
        // Drags the photo in the top left corner to the middle of the page.
        paper().performTouchInput {
            val from = on(0.25f, 0.3f)
            val step = (on(0.5f, 0.5f) - from) / 12f
            down(from)
            repeat(12) { moveBy(step, 30) }
        }
        walk.shot("22-photos-dragging")
        paper().performTouchInput { up() }
        app.onAllNodes(hasContentDescription("Undo")).onFirst().assertIsEnabled()
        paper().performTouchInput { click(on(0.5f, 0.5f)) }
        walk.wait("Crop and colour")
        walk.shot("23-photo-tools")
        crop()
        walk.press("Full screen")
        Thread.sleep(1_200)
        walk.shot("26-photos-full")
        walk.press("Leave full screen")
        walk.tap("Continue to print")
        walk.wait("Copies", 90)
        Thread.sleep(2_500)
        walk.shot("27-photos-preview")
    }

    private fun crop() {
        walk.tap("Crop and colour")
        walk.wait("Edit photo")
        Thread.sleep(1_500)
        walk.shot("24-crop")
        walk.press("Full screen")
        walk.waitForName("Leave full screen")
        Thread.sleep(1_000)
        walk.shot("24-crop-full")
        walk.press("Leave full screen")
        walk.tap("Square")
        walk.tap("Filters")
        walk.tap("Vivid")
        walk.shot("25-filters")
        walk.tap("Done")
        walk.waitForName("Page 1 of 1, 4 photos")
    }

    @Test
    fun aDoubleTapOpensTheCropScreenAndNothingIsLost() = walk.follow("double-tap") {
        walk.start()
        Support.share(app.activity, Support.file("photo-0.jpg"), Support.file("photo-1.jpg"))
        walk.waitForName("Page 1 of 1, 2 photos", 60)
        paper().performTouchInput { doubleClick(on(0.5f, 0.4f)) }
        walk.wait("Edit photo")
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        walk.waitForName("Page 1 of 1, 2 photos")
        // Turning the phone, or coming back later, keeps the page.
        app.activityRule.scenario.recreate()
        walk.waitForName("Page 1 of 1, 2 photos", 60)
    }

    /** A single photo opens in the preview, and gets to the photo page from there. */
    @Test
    fun aSinglePhotoGetsWords() = walk.follow("words") {
        walk.start()
        Support.share(app.activity, Support.file("photo-1.jpg"))
        walk.wait("Copies", 60)
        walk.tap("Edit photos")
        walk.waitForName("Page 1 of 1, 1 photo", 60)
        walk.tap("Add")
        walk.tap("Text")
        app.onNode(hasSetTextAction()).performTextInput("Happy birthday")
        walk.tap("OK")
        walk.wait("Change text")
        walk.shot("28-words")
        walk.tap("Done")
        walk.tap("Continue to print")
        walk.wait("Copies", 90)
        Thread.sleep(2_000)
        walk.shot("29-words-preview")
    }

    // ---- What ends up on the paper ----

    /** A grey photo with a red, green, blue and yellow square in its corners, so a missing edge or a wrong turn is noticed. */
    private fun marked(number: Int, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val side = minOf(width, height) / 6f
        val canvas = Canvas(bitmap)
        for ((i, color) in COLOURS.withIndex()) {
            val x = if (i % 2 == 0) 0f else width - side
            val y = if (i < 2) 0f else height - side
            canvas.drawRect(x, y, x + side, y + side, Paint().apply { this.color = color })
        }
        return File(Support.context.cacheDir, "marked-$number.jpg").also { f -> f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
    }

    private val files by lazy { listOf(900 to 1200, 1200 to 900, 900 to 1200, 1600 to 900).mapIndexed { i, (w, h) -> marked(i, w, h) } }

    private fun project(setup: PhotoSetup) = PhotoProject(setup = setup).adding(files.mapIndexed { i, f -> i to ImageTools.ratio(f) }, 0)

    private fun printed(project: PhotoProject, name: String): Bitmap = runBlocking {
        val document: PreparedDocument = Support.hooks.documents().create(name, DocumentKind.CREATED) { out -> PhotoPainter.write(listOf(project.page(0)), { files[it] }, out) }
        PdfPages.open(Support.hooks.documents().pdf(document.id)).use { SheetRenderer.preview(it, PdfOutput.wholePage(0, it.sizes[0]), 1800, PreviewLook.Color) }.also { Support.save(it, name) }
    }

    /** Which corner colour is printed near a corner of photo [index]. -1 when it is none of them. */
    private fun corner(page: Bitmap, project: PhotoProject, index: Int, x: Int, y: Int): Int {
        val place = project.page(0).photos.first { it.source == index }.place
        val inset = minOf(place.width, place.height) / 12
        val (px, py) = place.toPaper(x * (place.width / 2 - inset), y * (place.height / 2 - inset))
        val scale = page.width / project.sheet.width
        val at = page.getPixel((px * scale).toInt(), (py * scale).toInt())
        return COLOURS.indexOfFirst { c -> listOf(Color.red(c) - Color.red(at), Color.green(c) - Color.green(at), Color.blue(c) - Color.blue(at)).all { it in -60..60 } }
    }

    private fun corners(page: Bitmap, project: PhotoProject, index: Int) = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1).map { (x, y) -> corner(page, project, index, x, y) }

    /** The complaint that started this page: photos were cut off, or stood far apart. */
    @Test
    fun wholePhotosStandNextToEachOther() {
        val project = project(PhotoSetup(marginMm = 5f, gapMm = 2f, landscape = false))
        val page = printed(project, "photos-side-by-side")
        for (i in files.indices) assertEquals("corners of photo $i", listOf(0, 1, 2, 3), corners(page, project, i))
        val places = project.page(0).photos.map { it.place }
        assertEquals(4, places.size)
        val covered = places.sumOf { (it.width * it.height).toDouble() } / (project.sheet.width * project.sheet.height)
        assertTrue("only $covered of the paper is used", covered > 0.8)
    }

    @Test
    fun turnedMirroredAndCroppedPhotosArePrintedThatWay() {
        val start = project(PhotoSetup(arrange = Arrange.GRID))
        val ids = start.photos.map { it.id }
        val whole = PhotoEdit()
        val project = start.editing(ids[0], whole.turnedRight()).editing(ids[1], whole.mirrored()).editing(ids[2], whole.copy(crop = CropBox(0.25f, 0.25f, 0.75f, 0.75f)))
        val page = printed(project, "photos-turned")
        assertEquals("turned to the right, the lower left corner comes to the top", listOf(2, 0, 3, 1), corners(page, project, 0))
        assertEquals("mirrored", listOf(1, 0, 3, 2), corners(page, project, 1))
        assertEquals("the middle of a photo has no coloured corners", listOf(-1, -1, -1, -1), corners(page, project, 2))
    }

    private companion object {
        val COLOURS = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)
    }
}
