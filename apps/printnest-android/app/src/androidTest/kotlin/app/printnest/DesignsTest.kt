package app.printnest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.design.ArtItem
import app.printnest.core.design.CalendarPlan
import app.printnest.core.design.CalendarStyle
import app.printnest.core.design.Calendars
import app.printnest.core.design.CardSheets
import app.printnest.core.design.CodeItem
import app.printnest.core.design.CodeShape
import app.printnest.core.design.Design
import app.printnest.core.design.Face
import app.printnest.core.design.Memorials
import app.printnest.core.design.MonthWords
import app.printnest.core.design.Ornament
import app.printnest.core.design.Passports
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.PhotoShape
import app.printnest.core.design.PictureItem
import app.printnest.core.design.Post
import app.printnest.core.design.PostStyle
import app.printnest.core.design.RealKind
import app.printnest.core.design.Reals
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.design.Side
import app.printnest.core.design.TextItem
import app.printnest.core.design.TextStyles
import app.printnest.core.design.Tributes
import app.printnest.core.model.PageLook
import app.printnest.render.ImageTools
import app.printnest.render.PdfPages
import app.printnest.render.design.PictureFormat
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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
    private fun board(name: String, designs: List<Pair<String, Design>>, width: Int = 300, columns: Int = 5, picture: String = "photo-1.jpg") = runBlocking {
        val id = store.newId()
        val photo = store.addPhoto(id, ImageTools.decode(Support.file(picture), 400_000))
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

    /** The cards with real frames, flowers and fabrics. The person in the frame is drawn too. */
    @Test
    fun everyRealCardIsDrawn() {
        board("real", Tributes.ALL.map { it.label to it.on(Sheets.CARD_4X6) }, columns = 7, picture = "portrait.jpg")
        board("real-wide", Tributes.ALL.map { it.label to it.on(Sheet("A4", 297f, 210f)) }, columns = 7, picture = "portrait.jpg")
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
        walk.tap(tile)
        walk.find(words)
        Thread.sleep(3_000)
        walk.shot(picture)
    }

    /** Does something on the screen and waits until it has reached the design that the phone keeps. */
    private fun step(what: String, id: String, act: () -> Unit, arrived: (Design) -> Boolean) {
        act()
        fun now(): Design? = runBlocking { store.load(id) }
        try {
            app.waitUntil(15_000) { now()?.let(arrived) == true }
        } catch (e: ComposeTimeoutException) {
            Support.screenshot("design-failed-step")
            throw AssertionError("'$what' has not changed the design. Its first page: ${now()?.pages?.first()}", e)
        }
    }

    private fun press(description: String, nth: Int = 0) = app.onAllNodes(hasContentDescription(description, substring = true) and hasClickAction())[nth].performSemanticsAction(SemanticsActions.OnClick).also { app.waitForIdle() }

    /** Pulls a finger over the page, from one place in millimetres to another. */
    private fun pull(d: Design, fromX: Float, fromY: Float, toX: Float, toY: Float) {
        app.onAllNodes(hasContentDescription("Page 1")).onFirst().performTouchInput { swipe(Offset(fromX / d.width * width, fromY / d.height * height), Offset(toX / d.width * width, toY / d.height * height), 600) }
        app.waitForIdle()
    }

    /** Every tool has to change the design. Version 1.0.75 had tools that looked right and did nothing. */
    @Test
    fun everyToolOfTheEditorWorks() = walk.follow("tools") {
        walk.start()
        walk.tap("Create")
        walk.tap("Funeral cards")
        walk.tap(Memorials.ALL[0].label)
        walk.wait("Elements", 60)
        // The newest one in the list is the one on the screen.
        val id = runBlocking { store.list().first().id }
        val start = checkNotNull(runBlocking { store.load(id) })
        val first = start.pages[0].items.filterIsInstance<TextItem>().first { it.role.contains("name", ignoreCase = true) }
        fun Design.name() = pages[0].items.first { it.id == first.id } as TextItem
        fun Design.count() = pages[0].items.size
        val more = start.count()

        app.onAllNodes(hasText(first.text) and hasSetTextAction()).onFirst().performTextReplacement("THOMAS")
        Espresso.closeSoftKeyboard()
        val row = start.pages[0].items.filter { it is TextItem && it.role.isNotEmpty() }.indexOfFirst { it.id == first.id }
        step("the text", id, { press("Letters and colour", row) }) { it.name().text == "THOMAS" }
        val style = TextStyles.ALL.first { !it.isOn(first.look) }
        step("another style", id, { walk.tap("Style"); press(style.label) }) { style.isOn(it.name().look) }
        step("another font", id, { walk.tap("Letters"); press(Face.OSWALD.label) }) { it.name().look.face == Face.OSWALD }
        step("a larger size", id, { walk.tap("Size"); press("More: Size, mm") }) { it.name().look.size > first.look.size }
        step("more room between the lines", id, { press("More: Between the lines, %") }) { it.name().look.line > first.look.line }
        val paint = checkNotNull(runBlocking { store.load(id) }).name().look.paint
        step("another colour", id, { walk.tap("Colour"); press("Colour", 5) }) { it.name().look.paint != paint }
        step("a rim around the letters", id, { walk.tap("Rim, shadow"); press("More: Rim, % of the size") }) { it.name().look.outlineWidth > 0f }
        step("to the left", id, { walk.tap("Place"); walk.tap("Text left") }) { it.name().look.align == Side.START }
        step("capital letters", id, { walk.tap("Words"); walk.tap("Capital letters") }) { it.name().look.capitals != first.look.capitals }
        step("a copy", id, { walk.tap("Copy") }) { it.count() == more + 1 }
        step("deleting the copy", id, { walk.tap("Delete") }) { it.count() == more }
        step("back", id, { press("Undo") }) { it.count() == more + 1 }
        step("forward", id, { press("Redo") }) { it.count() == more }

        // With the finger: moved, made narrower, turned.
        val still = checkNotNull(runBlocking { store.load(id) })
        val f = still.name().frame
        press("Letters and colour", row)
        step("moving", id, { pull(still, f.cx, f.cy, f.cx - 6f, f.cy - 9f) }) { abs(it.name().frame.y - (f.y - 9f)) < 2f && abs(it.name().frame.x - (f.x - 6f)) < 2f }
        val moved = checkNotNull(runBlocking { store.load(id) }).name().frame
        step("a new size", id, { pull(still, moved.x + moved.w, moved.y + moved.h, moved.x + moved.w - 14f, moved.y + moved.h + 5f) }) { it.name().frame.w < moved.w - 8f && it.name().frame.h > moved.h + 2f }
        val small = checkNotNull(runBlocking { store.load(id) }).name().frame
        step("turning", id, {
            app.onAllNodes(hasContentDescription("Page 1")).onFirst().performTouchInput {
                val scale = width / still.width
                swipe(Offset(small.cx * scale, small.y * scale - 19.dp.toPx()), Offset((small.cx + 25f) * scale, small.cy * scale), 600)
            }
            app.waitForIdle()
        }) { it.name().frame.angle in 80f..100f }
        walk.shot("12-pulled")
        step("straight again", id, { walk.tap("Place"); walk.tap("Straight") }) { it.name().frame.angle == 0f }
        step("the middle", id, { walk.tap("Middle") }) { abs(it.name().frame.cx - it.width / 2) < 0.1f }
        walk.tap("Done")
        // A tap on the page picks what is there.
        pull(still, f.cx, small.cy, f.cx, small.cy)
        walk.wait("To the front")
        walk.tap("Done")

        // Real frames, flowers and papers, as they come with the app.
        fun Design.photo() = pages[0].items.first { it is PhotoItem } as PhotoItem
        val frame = Reals.kind(RealKind.FRAME).first { it.name != start.photo().rim?.picture }
        step("another frame around the photo", id, { app.onAllNodes(hasText("best with", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); walk.tap("Frame"); press(frame.label) }) { it.photo().rim?.picture == frame.name }
        walk.shot("13-another-frame")
        walk.tap("Done")
        val flower = Reals.kind(RealKind.FLOWERS).first()
        step("a flower", id, { walk.tap("Elements"); walk.tap("Flowers"); walk.tap(flower.label) }) { d -> d.count() == more + 1 && (d.pages[0].items.last() as? PictureItem)?.picture == flower.name }
        step("the flower in another colour", id, { walk.tap("Colour"); press("More: Turn the colours") }) { (it.pages[0].items.last() as PictureItem).hue != 0 }
        step("without the flower", id, { walk.tap("Delete") }) { it.count() == more }
        val paper = Reals.kind(RealKind.PAPER).first()
        step("a real paper behind everything", id, { walk.tap("Background"); press(paper.label) }) { d -> d.pages[0].items.any { it is PictureItem && it.cover && it.picture == paper.name } }
        step("no paper again", id, { walk.tap("No picture") }) { d -> d.pages[0].items.none { it is PictureItem && it.cover } }
        step("another background", id, { press("Colour", 4) }) { it.pages[0].paper != start.pages[0].paper }
        val now = checkNotNull(runBlocking { store.load(id) }).count()
        step("a new text", id, { walk.tap("Text"); walk.tap("Add text") }) { it.count() == now + 1 }
        walk.tap("Done")
        step("a drawing", id, { walk.tap("Elements"); walk.tap("Drawings"); walk.tap(Ornament.entries.first().label) }) { it.count() == now + 2 && it.pages[0].items.last() is ArtItem }
        step("behind the others", id, { walk.tap("To the back") }) { it.pages[0].items.last() !is ArtItem }
        walk.tap("Done")
        step("a code", id, { walk.tap("Shapes, lines, codes"); walk.tap("Code") }) { it.pages[0].items.last() is CodeItem }
        step("what the code says", id, { app.onAllNodes(hasText("https://") and hasSetTextAction()).onFirst().performTextReplacement("PRINTNEST"); Espresso.closeSoftKeyboard() }) { (it.pages[0].items.last() as CodeItem).text == "PRINTNEST" }
        step("a barcode", id, { walk.tap(CodeShape.entries.last().label) }) { (it.pages[0].items.last() as CodeItem).code == CodeShape.entries.last() }
        walk.shot("13-with-everything")
        walk.tap("Done")
        walk.tap("Layers")
        walk.shot("13-layers")
        val upper = checkNotNull(runBlocking { store.load(id) }).pages[0].items.last().id
        step("one layer down", id, { press("Down") }) { it.pages[0].items.last().id != upper }
        step("a hidden layer", id, { press("Hide") }) { it.pages[0].items.last().opacity == 0f }
        step("a second page", id, { walk.tap("Pages"); walk.tap("Copy page") }) { it.pages.size == 2 }
        step("without it", id, { walk.tap("Delete page") }) { it.pages.size == 1 }
        walk.tap("Fill in")
        // A change that is only a moment old survives when the page is left at once.
        app.onAllNodes(hasText("THOMAS") and hasSetTextAction()).onFirst().performTextReplacement("THOMAS JOSEPH")
        // The text field hands its letters on with the next picture on the screen. No finger is faster than that.
        walk.waitFor("THOMAS JOSEPH")
        app.waitForIdle()
        step("leaving at once", id, { back() }) { it.name().text == "THOMAS JOSEPH" }
        runBlocking { store.delete(id) }
    }

    /** Several notes on one day, as somebody has who watches over many policies. */
    @Test
    fun daysOfMyOwnAreKept() = walk.follow("days") {
        walk.start()
        walk.tap("Create")
        walk.tap("Calendar")
        walk.tap("Photo on top")
        walk.wait("My days", 60)
        val id = runBlocking { store.list().first().id }
        val before = checkNotNull(runBlocking { store.load(id) }).notes.size
        walk.tap("My days")
        walk.wait("Add this day")
        walk.tap("15")
        for ((n, text) in listOf("Renewal KL-01", "Birthday of Asha").withIndex()) {
            step(text, id, {
                app.onAllNodes(hasText("Birthday, renewal, code or note") and hasSetTextAction()).onFirst().performTextReplacement(text)
                Espresso.closeSoftKeyboard()
                walk.tap("Add this day")
            }) { d -> d.notes.size == before + n + 1 && d.notes.any { it.text == text && it.month == 1 && it.day == 15 } }
        }
        walk.shot("17-days")
        walk.closeSheet()
        runBlocking { store.delete(id) }
    }

    /** The address counts from the first letter on, also when nobody taps "Add this address". */
    @Test
    fun aTypedAddressIsOnThePaper() = walk.follow("address") {
        walk.start()
        walk.tap("Create")
        walk.tap("Addresses")
        app.onAllNodes(hasText("To: name and address") and hasSetTextAction()).onFirst().performTextReplacement("SUNIL JOSE\nMundakayam")
        Espresso.closeSoftKeyboard()
        walk.tap(PostStyle.entries.first().label)
        walk.wait("Elements", 60)
        val id = runBlocking { store.list().first().id }
        val words = checkNotNull(runBlocking { store.load(id) }).pages.single().items.filterIsInstance<TextItem>().map { it.text }
        assertTrue("$words", words.any { "SUNIL JOSE" in it })
        runBlocking { store.delete(id) }
    }

    /** From the phone's own photos to a sheet of passport photos: choose, cut, clean, look at it. */
    @Test
    fun aPassportSheetGetsItsPhoto() = walk.follow("passport") {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        walk.start()
        walk.tap("Create")
        walk.tap("Passport photos")
        walk.tap("Choose the photo")
        walk.tap("From your photos")
        walk.takePhotos(1)
        walk.wait("Pull the edges or the corners", 60)
        // The photo is seen turned at once, and the cut stays upright.
        walk.tap("Turn")
        walk.shot("14-passport-cut")
        repeat(3) { walk.tap("Turn") }
        walk.tap("Done")
        // The person is found, and the wall becomes white. The tools for the edge are there in case something was missed.
        walk.wait("Wipe away", 60)
        app.waitUntil(60_000) { app.onAllNodes(hasText("Done") and hasClickAction() and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        assertTrue("the person in the portrait was not found", !walk.says("Nobody was found"))
        Thread.sleep(1_500)
        walk.shot("14b-passport-background")
        walk.tap("Done")
        walk.wait("Elements", 60)
        val id = runBlocking { store.list().first().id }
        fun Design.places() = pages.flatMap { it.items }.filterIsInstance<PhotoItem>()
        val start = checkNotNull(runBlocking { store.load(id) }).places()
        assertEquals("a photo card is filled", 8, start.size)
        assertTrue("every place has the photo", start.all { it.photo.isNotEmpty() && it.photo == start[0].photo })
        val clean = ImageTools.decode(store.photo(id, start[0].photo), 500_000)
        for (x in listOf(3, clean.width - 4)) assertTrue("the wall behind the head is white", ImageTools.luma(clean.getPixel(x, 4)) > 245)
        assertEquals("the photo has the shape of a passport photo", Passports.SIZES[0].let { it.width / it.height }, ImageTools.ratio(store.photo(id, start[0].photo)), 0.02f)
        app.onAllNodes(hasText("best with", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        step("a border on all of them", id, { walk.tap("Frame"); press("More: Border, mm") }) { d -> d.places().all { it.borderWidth > 0 } }
        walk.tap("Filters")
        step("another look", id, { walk.tap(PageLook.AUTO.label) }) { d -> d.places().all { it.photo != start[0].photo } }
        walk.tap("Change all copies together")
        step("one of them alone", id, { walk.tap("Frame"); walk.tap(PhotoShape.ROUND.label) }) { d -> d.places().count { it.shape != start[0].shape } == 1 }
        walk.shot("15-passport-sheet")
        walk.tap("Print")
        walk.wait(PREVIEW, 60)
        Thread.sleep(2_000)
        walk.shot("16-passport-preview")
        runBlocking { store.delete(id) }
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
        walk.find("Modern shapes")
        Thread.sleep(3_000)
        walk.shot("05-calendar-styles")
        walk.tap("Photo on top")
        walk.wait("My days", 60)
        Thread.sleep(2_000)
        walk.shot("06-calendar-editor")
        walk.tap("My days")
        walk.wait("Add this day")
        walk.shot("07-my-days")
        walk.closeSheet()
        back()
        back()
        gallery("Funeral cards", "Upright", "08-memorials")
        walk.tap(Memorials.ALL[0].label)
        walk.wait("Elements", 60)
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
