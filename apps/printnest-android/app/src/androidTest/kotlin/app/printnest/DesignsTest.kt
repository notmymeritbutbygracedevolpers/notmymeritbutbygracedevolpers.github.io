package app.printnest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.design.CalendarPlan
import app.printnest.core.design.CalendarStyle
import app.printnest.core.design.Calendars
import app.printnest.core.design.CardSheets
import app.printnest.core.design.Design
import app.printnest.core.design.Memorials
import app.printnest.core.design.MonthWords
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.Post
import app.printnest.core.design.PostStyle
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.design.TextItem
import app.printnest.render.ImageTools
import app.printnest.render.PdfPages
import app.printnest.render.design.PictureFormat
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Funeral cards, calendars, addresses, copies of cards and passport photos: drawn by the phone, and opened through the screen. */
@RunWith(AndroidJUnit4::class)
class DesignsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "design") }
    private val store get() = Support.hooks.designs()

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }

    /** The first photo goes into every place for one, so that the pictures show what a user would see. */
    private fun filled(id: String, design: Design, photo: String): Design = design.copy(pages = design.pages.map { p -> p.copy(items = p.items.map { if (it is PhotoItem) it.copy(photo = photo) else it }) }).also { check(id.isNotEmpty()) }

    /** Draws all [designs] and puts them into one picture. Every one has to have something on it. */
    private fun board(name: String, designs: List<Pair<String, Design>>, width: Int = 300, columns: Int = 5) = runBlocking {
        val id = store.newId()
        val photo = store.addPhoto(id, ImageTools.decode(Support.file("photo-1.jpg"), 400_000))
        val pictures = designs.map { (label, d) ->
            val b = store.picture(id, filled(id, d, photo), 0, width, empties = true)
            val first = b.getPixel(3, 3)
            val dots = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            assertTrue("$name $label is empty", dots.count { it != first } > dots.size / 100)
            b
        }
        val high = pictures.maxOf { it.height } + 12
        val all = Bitmap.createBitmap(columns * (width + 12), ceil(pictures.size / columns.toFloat()).toInt() * high, Bitmap.Config.ARGB_8888)
        all.eraseColor(Color.GRAY)
        pictures.forEachIndexed { i, b -> Canvas(all).drawBitmap(b, 6f + i % columns * (width + 12), 6f + i / columns * high, null) }
        Support.save(all, "design-board-$name")
        store.delete(id)
    }

    @Test
    fun everyTemplateIsDrawn() {
        board("memorials", Memorials.ALL.map { it.label to it.on(Sheets.CARD_4X6) })
        board("memorials-a4-sideways", Memorials.ALL.map { it.label to it.on(Sheet("A4", 297f, 210f)) }, columns = 4)
        val plan = CalendarPlan(2027, notes = Calendars.usualDays(2027))
        board("calendars", CalendarStyle.entries.map { it.label to Calendars.make(it, plan, Sheets.A4) }, columns = 6)
        board("calendars-year", CalendarStyle.entries.map { it.label to Calendars.make(it, plan.copy(perPage = 12, words = MonthWords.MALAYALAM), Sheets.A3) }, columns = 6)
        board("cards", CardSheets.ALL.map { it.label to it.on(Sheets.A4) })
        val from = "ASHA THOMAS\nVellarapallil House\nParathode P.O, Kottayam 686512\nPh: 99999 00010"
        board("post", PostStyle.entries.flatMap { s -> listOf(Sheets.NO10, Sheets.A4).map { "${s.label} ${it.label}" to Post.make(from, listOf("SUNIL JOSE\nKallarackal House\nMundakayam\nKerala 686513\nPh: 99999 00020"), s, it) } }, columns = 4)
    }

    /** One page for each month, as PDF, SVG and picture. */
    @Test
    fun aWholeYearInEveryFormat() = runBlocking<Unit> {
        val id = store.newId()
        val photo = store.addPhoto(id, ImageTools.decode(Support.file("photo-0.jpg"), 1_500_000))
        val year = filled(id, Calendars.make(CalendarStyle.PHOTO_TOP, CalendarPlan(2027, words = MonthWords.BOTH, notes = Calendars.usualDays(2027)), Sheets.A4), photo).copy(name = "Year 2027")
        store.save(id, year)
        assertEquals(year, store.load(id))
        val document = store.document(id, year)
        assertEquals(12, document.pageCount)
        val size = PdfPages.open(Support.hooks.documents().pdf(document.id)).use { it.sizes.first() }
        assertEquals(210f, size.width / 72 * 25.4f, 0.4f)
        assertEquals(297f, size.height / 72 * 25.4f, 0.4f)
        val folder = File(Support.context.cacheDir, "formats").apply { mkdirs() }
        val svg = store.export(id, year, PictureFormat.SVG, listOf(0, 11), 300, folder)
        assertEquals(2, svg.size)
        svg.forEach { f -> f.readText().let { assertTrue(it.take(200), "<svg" in it && "</svg>" in it && "data:" in it) } }
        for (format in listOf(PictureFormat.PNG, PictureFormat.JPG, PictureFormat.WEBP)) {
            val file = store.export(id, year, format, listOf(3), 150, folder).single()
            val seen = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }
            assertEquals(format.name, (210 / 25.4f * 150).roundToInt().toFloat(), seen.outWidth.toFloat(), 2f)
        }
        store.delete(id)
    }

    private fun gallery(tile: String, words: String, picture: String) {
        walk.tap("Create")
        app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(tile))
        walk.tap(tile)
        walk.wait(words)
        Thread.sleep(3_000)
        walk.shot(picture)
    }

    @Test
    fun galleriesAndTheEditor() = walk.follow("editor") {
        walk.start()
        gallery("Passport photos", "Choose the photo", "01-passport")
        back()
        gallery("Card copies", "Front and back, large", "02-cards")
        back()
        gallery("Addresses", "Classic", "03-addresses")
        back()
        gallery("Calendar", "Whole year", "04-calendar")
        app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Modern shapes"))
        Thread.sleep(3_000)
        walk.shot("05-calendar-styles")
        walk.tap("Photo on top")
        walk.wait("My days", 60)
        Thread.sleep(2_000)
        walk.shot("06-calendar-editor")
        walk.tap("My days")
        walk.wait("Add this day")
        walk.shot("07-my-days")
        back()
        back()
        back()
        gallery("Funeral cards", "Upright", "08-memorials")
        app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(Memorials.ALL[0].label))
        walk.tap(Memorials.ALL[0].label)
        walk.wait("Drawing", 60)
        Thread.sleep(2_000)
        walk.shot("09-memorial-editor")
        val name = Memorials.ALL[0].on(Sheets.CARD_4X6).pages[0].items.filterIsInstance<TextItem>().first { it.role.contains("name", ignoreCase = true) }
        app.onAllNodes(hasText(name.text) and hasSetTextAction()).onFirst().performTextReplacement("THOMAS JOSEPH")
        Espresso.closeSoftKeyboard()
        walk.press("Letters and colour")
        Thread.sleep(1_500)
        walk.shot("10-memorial-letters")
        walk.tap("Print")
        walk.wait(PREVIEW, 60)
        Thread.sleep(2_000)
        walk.shot("11-memorial-preview")
    }
}
