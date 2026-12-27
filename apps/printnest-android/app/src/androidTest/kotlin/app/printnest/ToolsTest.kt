package app.printnest

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.convert.office.OfficeWriter
import app.printnest.core.model.PageLook
import app.printnest.feature.tools.Tool
import app.printnest.feature.tools.ToolsState
import app.printnest.feature.tools.ToolsViewModel
import app.printnest.render.DocumentKind
import app.printnest.render.ImageTools
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PdfPagesTool
import app.printnest.render.PdfSqueeze
import app.printnest.render.PdfText
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.SqueezeWay
import app.printnest.render.TextEyes
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import java.util.Random
import java.util.zip.ZipFile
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

/** Shrinking, splitting, converting, reading and locking PDF files, and the page that shows a document. */
@RunWith(AndroidJUnit4::class)
class ToolsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "tools") }
    private val cache get() = Support.context.cacheDir

    private fun back() = app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }.also { app.waitForIdle() }
    private fun source(name: String): File = runBlocking { Support.hooks.documents().pdf(Support.open(name).id) }
    private fun pages(file: File) = PdfPages.open(file).use { it.count }

    /** Like a scan from a phone: three pages, each a large photo with fine grain that packs badly. */
    private fun scans(): File {
        val file = File(cache, "scans.pdf")
        val grain = Random(7)
        PDDocument().use { pdf ->
            repeat(3) { n ->
                val b = Bitmap.createBitmap(1654, 2339, Bitmap.Config.ARGB_8888)
                val row = IntArray(b.width)
                for (y in 0 until b.height) {
                    for (x in row.indices) row[x] = (200 + grain.nextInt(50)).let { v -> if ((y / 40) % 2 == 0 && x in 150..1500 && (x / 14) % 3 != 0) Color.rgb(v / 4, v / 5, v / 4) else Color.rgb(v, v - 4, v - 10 * n) }
                    b.setPixels(row, 0, b.width, 0, y, b.width, 1)
                }
                val page = PDPage(PDRectangle.A4)
                pdf.addPage(page)
                PDPageContentStream(pdf, page).use { it.drawImage(JPEGFactory.createFromImage(pdf, b, 0.95f), 0f, 0f, PDRectangle.A4.width, PDRectangle.A4.height) }
                b.recycle()
            }
            pdf.save(file)
        }
        return file
    }

    @Test
    fun aFileBecomesAsSmallAsWanted() {
        val big = scans()
        val out = File(cache, "small.pdf")
        for (goal in listOf(1_000_000L, 500_000L, 200_000L)) {
            val r = PdfSqueeze.run(big, out, goal, pages = false)
            println("RAN: ${big.length()} bytes, wanted $goal, got ${out.length()} by ${r.way} at ${r.dpi} dpi, quality ${r.quality}")
            assertTrue("$goal: ${out.length()} ${r.way}", r.reached && out.length() <= goal && out.length() == r.after)
            assertEquals(3, pages(out))
        }
        // Without a goal not a single dot changes.
        val same = PdfSqueeze.run(big, out, null, pages = false)
        assertTrue(same.way.name, same.way == SqueezeWay.TIDIED || same.way == SqueezeWay.SAME)
        // A text has no photos that could shrink. The app has to say that it cannot be done, instead of spoiling it.
        val text = source("ten.pdf")
        val impossible = PdfSqueeze.run(text, out, 3_000, pages = false)
        assertTrue("nobody can do that", !impossible.reached)
        assertEquals(10, pages(out))
        assertTrue("the text is still text", PdfText.read(out).all { "quick brown fox" in it.text })
    }

    /** Whoever goes back while a tool is still working must not find its answer on the page of another tool. */
    @Test
    fun aToolThatWasLeftStaysSilent() {
        val hooks = Support.hooks
        val tools = ToolsViewModel(hooks.importer(), hooks.documents(), hooks.recents(), hooks.outbox())
        fun wait(what: (ToolsState) -> Boolean) = runBlocking { withTimeout(90_000) { tools.state.first(what) } }
        tools.start(Tool.SHRINK)
        tools.open(listOf(Support.made("scans.pdf", scans().readBytes())))
        wait { it.document != null && !it.busy }
        tools.shrink(200_000, true)
        wait { it.busy && it.progress > 0.1f }
        tools.back()
        assertTrue("one step back, to the questions", tools.state.value.let { !it.busy && it.made == null && it.document != null })
        tools.start(Tool.SPLIT)
        Thread.sleep(15_000)
        assertEquals(ToolsState(Tool.SPLIT), tools.state.value)
    }

    /** The programs of insurers store the same logo several times and pack it badly. All of that goes without changing a dot. */
    @Test
    fun aFileIsPackedWithoutAnyLoss() {
        val file = File(cache, "logos.pdf")
        val logo = ImageTools.decode(Support.file("photo-1.jpg"), 300_000)
        PDDocument().use { pdf ->
            repeat(3) {
                val page = PDPage(PDRectangle.A4)
                pdf.addPage(page)
                // Each time the picture is stored anew, as those programs do.
                PDPageContentStream(pdf, page).use { it.drawImage(LosslessFactory.createFromImage(pdf, logo), 40f, 500f, 400f, 260f) }
            }
            pdf.save(file)
        }
        for (source in listOf(file, source("ten.pdf"), source("policy.pdf"))) {
            val out = File(cache, "tidy.pdf")
            val r = PdfSqueeze.run(source, out, null, pages = false)
            println("RAN: ${source.length()} bytes became ${out.length()} without loss")
            assertEquals(SqueezeWay.TIDIED, r.way)
            assertTrue("${source.length()} ${out.length()}", out.length() < source.length() * 0.45)
            assertEquals(PdfText.read(source).map { it.text }, PdfText.read(out).map { it.text })
            PdfPages.open(source).use { a ->
                PdfPages.open(out).use { b ->
                    assertEquals(a.sizes, b.sizes)
                    for (i in 0 until minOf(3, a.count)) assertTrue("page $i", SheetRenderer.preview(a, PdfOutput.wholePage(i, a.sizes[i]), 900, PreviewLook.Color).sameAs(SheetRenderer.preview(b, PdfOutput.wholePage(i, b.sizes[i]), 900, PreviewLook.Color)))
                }
            }
        }
    }

    @Test
    fun filesAreSplitAndLocked() {
        val source = source("ten.pdf")
        val folder = File(cache, "parts").apply { deleteRecursively(); mkdirs() }
        val parts = PdfPagesTool.split(source, listOf(listOf(0, 1, 2), listOf(3), listOf(4, 5, 6, 7, 8, 9)), folder, "Ward report")
        assertEquals(listOf(3, 1, 6), parts.map(::pages))
        assertTrue(parts.joinToString { it.name }, parts.all { it.name.startsWith("Ward report") } && parts.map { it.name }.distinct().size == 3)
        val hundred = source("hundred.pdf")
        val groups = PdfPagesTool.groupsBySize(hundred, 250_000)
        assertEquals((0 until 100).toList(), groups.flatten())
        val pieces = PdfPagesTool.split(hundred, groups, folder, "By size")
        println("RAN: ${hundred.length()} bytes in ${pieces.size} files of ${pieces.map { it.length() }}")
        assertTrue(pieces.all { it.length() <= 250_000 } && pieces.size < 12)
        val locked = File(cache, "locked-now.pdf")
        PdfPagesTool.protect(source, "secret", locked)
        PDDocument.load(locked, "secret").use { assertEquals(10, it.numberOfPages) }
        val refused = try {
            PDDocument.load(locked).use { false }
        } catch (_: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            true
        }
        assertTrue("opens without its password", refused)
    }

    @Test
    fun wordsBecomeOfficeFiles() {
        val text = PdfText.read(source("ten.pdf"))
        val out = File(cache, "text.docx")
        OfficeWriter.docx(text, out)
        val words = ZipFile(out).use { zip -> zip.getInputStream(zip.getEntry("word/document.xml")).readBytes().decodeToString() }
        assertTrue("quick brown fox" in words && "Page 10 of 10" in words)
        // The app can open what it has written.
        val again = runBlocking { Support.hooks.importer().import(listOf(Support.made("again.docx", out.readBytes()))) }
        assertTrue(again.toString(), again is ImportResult.Ready)
    }

    /** The eyes of the app are part of the APK, so they work without Google services and without the internet. */
    @Test
    fun scannedLettersAreRead() = runBlocking {
        val picture = PdfPages.open(source("ten.pdf")).use { p -> SheetRenderer.preview(p, PdfOutput.wholePage(2, p.sizes[2]), 1800, PreviewLook.Color) }
        val text = TextEyes.read(picture, 595f)
        Support.save(ImageTools.treat(picture, PageLook.PLAIN), "tools-read-page")
        println("RAN: read ${text.text.length} letters")
        assertTrue(text.text.take(400), "quick brown fox" in text.text && "Page 3 of 10" in text.text)
    }

    /** Many scanners store a page as it lay on the glass, and only note how it has to be turned. */
    @Test
    fun turnedScansAreRead() = runBlocking {
        val picture = PdfPages.open(source("ten.pdf")).use { p -> SheetRenderer.preview(p, PdfOutput.wholePage(2, p.sizes[2]), 1800, PreviewLook.Color) }
        val lying = Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, Matrix().apply { postRotate(-90f) }, true)
        val scan = File(cache, "turned-scan.pdf")
        PDDocument().use { d ->
            val page = PDPage(PDRectangle(842f, 595f)).also { it.rotation = 90 }
            d.addPage(page)
            PDPageContentStream(d, page).use { it.drawImage(JPEGFactory.createFromImage(d, lying), 0f, 0f, 842f, 595f) }
            d.save(scan)
        }
        val plain = PdfText.read(scan)
        assertTrue("a scan has no letters", plain.single().isEmpty)
        val out = File(cache, "turned-read.pdf")
        val words = TextEyes.overlay(scan, plain, out) {}
        val text = PdfText.read(out).single()
        assertTrue("$words words: ${text.text.take(300)}", "quick brown fox" in text.text && "Page 3 of 10" in text.text)
        // The letters lie where they are seen: the title at the upper left, above everything else.
        val first = text.lines.first().words.first()
        assertTrue("${first.text} at ${first.left}, ${first.top}", first.text == "Page" && first.left < 120 && first.top < 120)
        assertEquals("reading again finds nothing to do", 0, TextEyes.overlay(out, PdfText.read(out), File(cache, "turned-again.pdf")) {})
    }

    /** Android's own list hands over the file, so this needs the download that emulator.sh has put there. */
    @Test
    fun everythingWithAFinger() = walk.follow("tools") {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        walk.start()
        walk.tap("PDF tools")
        walk.wait("Make smaller")
        walk.shot("01-all")
        walk.tap("Make smaller")
        walk.tap("Choose a PDF")
        checkNotNull(walk.outside("Ward-report(\\.pdf)?", 40)) { "Android's list does not show the download" }.click()
        walk.wait("How large may it be?", 60)
        app.onAllNodes(hasText("Your own size") and hasSetTextAction()).onFirst().performTextInput("60")
        Espresso.closeSoftKeyboard()
        walk.shot("02-shrink")
        app.onAllNodes(hasText("Make smaller") and androidx.compose.ui.test.hasClickAction()).onFirst().let { walk.tap("Make smaller") }
        walk.wait("Save or send", 90)
        walk.shot("03-smaller")
        walk.tap("Save or send")
        walk.wait("Save on this phone")
        walk.shot("04-send")
        walk.closeSheet()
        back()
        back()
        walk.tap("Split")
        walk.tap("Choose a PDF")
        checkNotNull(walk.outside("Ward-report(\\.pdf)?", 40)) { "Android's list does not show the download" }.click()
        walk.wait("Every page alone", 60)
        walk.tap("My own parts")
        walk.shot("05-split")
        walk.tap("Split")
        walk.wait("Save or send", 60)
        walk.shot("06-parts")
        back()
        back()
        walk.tap("Convert PDF")
        walk.tap("Choose a PDF")
        checkNotNull(walk.outside("Ward-report(\\.pdf)?", 40)) { "Android's list does not show the download" }.click()
        walk.wait("Into which format?", 60)
        walk.shot("07-convert")
        walk.tap("Convert")
        walk.wait("Save or send", 90)
        walk.shot("08-converted")
    }

    @Test
    fun aDocumentIsReadSearchedAndMarked() = walk.follow("viewer") {
        walk.start()
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait(PREVIEW, 90)
        walk.tap("Read, copy text, edit")
        walk.wait("Copy all text", 60)
        Thread.sleep(2_000)
        walk.shot("20-viewer")
        walk.press("Search")
        app.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Line 7")
        Espresso.closeSoftKeyboard()
        walk.waitFor("1/10", 60)
        walk.press("Next")
        walk.waitFor("2/10")
        walk.waitFor("2 of 10")
        walk.shot("21-search")
        walk.press("Close")
        walk.tap("Copy all text")
        // Android 8 can only make its clipboard on the main thread.
        val clipboard = checkNotNull(app.runOnUiThread { Support.context.getSystemService(ClipboardManager::class.java) })
        app.waitUntil(60_000) { clipboard.primaryClip?.getItemAt(0)?.text?.let { "Page 10 of 10" in it && "quick brown fox" in it } == true }
        walk.tap("Write, sign")
        walk.wait("Marker", 30)
        walk.tap("Pen")
        Thread.sleep(1_500)
        walk.shot("22-write")
        back()
        walk.wait("Sort pages")
        walk.tap("Sort pages")
        walk.waitForName("Pick all")
        Thread.sleep(2_000)
        walk.shot("23-pages")
    }

    /** The document that was made or opened last. */
    private fun newest(): PreparedDocument = runBlocking { Support.hooks.recents().latest().first().first() }.let { PreparedDocument(it.documentId, it.title, DocumentKind.PDF, it.pages) }

    private fun touch(name: String, block: TouchInjectionScope.() -> Unit) = app.onAllNodes(hasContentDescription(name)).onFirst().performTouchInput(block).also { app.waitForIdle() }

    /** A stroke and a signature are on the page afterwards, even when somebody goes back without saving. Pages that are taken out stay away. */
    @Test
    fun marksAndPagesAreKept() = walk.follow("marks") {
        walk.start()
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait(PREVIEW, 60)
        walk.tap("Read, copy text, edit")
        walk.wait("Copy all text", 60)
        val plain = Support.ink(newest())
        walk.tap("Write, sign")
        walk.waitForName(PAPER)
        walk.tap("Pen")
        touch(PAPER) { swipe(Offset(width * 0.2f, height * 0.75f), Offset(width * 0.8f, height * 0.8f), 400) }
        walk.tap("Sign")
        walk.waitForName(PAD)
        touch(PAD) { swipe(Offset(width * 0.1f, height * 0.7f), Offset(width * 0.5f, height * 0.2f), 300) }
        // For more room somebody turns the phone. Everything that was drawn has to stay.
        walk.turned {
            walk.waitForName(PAD)
            touch(PAD) { swipe(Offset(width * 0.5f, height * 0.2f), Offset(width * 0.9f, height * 0.7f), 300) }
            walk.shot("24-sign")
            app.onNode(hasText("Use it")).assertIsDisplayed()
            walk.tap("Use it")
            app.waitUntil(20_000) { !walk.names(PAD) }
        }
        walk.shot("25-signed")
        back()
        walk.wait("Keep your changes?")
        walk.tap("Keep them")
        walk.wait("Copy all text", 60)
        val signed = newest()
        val ink = Support.ink(signed, saveAs = "signed-page")
        assertTrue("the stroke and the signature are missing: $plain, then $ink", ink > plain + 0.002f)
        assertEquals("the words are still words", true, PdfText.read(Support.hooks.documents().pdf(signed.id)).first().text.contains("quick brown fox"))
        walk.tap("Sort pages")
        walk.waitForName("Page 2")
        app.onAllNodes(hasContentDescription("Page 2")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        walk.tap("Take out")
        walk.press("Done")
        walk.wait("Copy all text", 60)
        assertEquals(9, newest().pageCount)
    }

    /** Covers some lines and writes over them, which is how somebody corrects a paper. The words must not be as white as the cover. */
    @Test
    fun wordsOverACoveredPlaceAreSeen() = walk.follow("covered") {
        val plain = Support.file("ten.pdf")
        walk.start()
        Support.share(app.activity, plain)
        walk.wait(PREVIEW, 60)
        walk.tap("Read, copy text, edit")
        walk.wait("Copy all text", 60)
        walk.tap("Write, sign")
        walk.waitForName(PAPER)
        walk.tap("Cover up")
        walk.wait("What you cover is gone for good. The page becomes a picture.")
        touch(PAPER) { swipe(Offset(width * 0.01f, height * 0.02f), Offset(width * 0.99f, height * 0.55f), 400) }
        walk.tap("Text")
        touch(PAPER) { click(Offset(width * 0.2f, height * 0.2f)) }
        walk.wait("Bold")
        app.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Corrected words")
        Espresso.closeSoftKeyboard()
        walk.tap("Done")
        app.waitUntil(20_000) { !walk.shows("Bold") }
        walk.shot("26-corrected")
        walk.press("Done")
        walk.wait("Copy all text", 60)
        val page = newest()
        val file = Support.hooks.documents().pdf(page.id)
        assertEquals("nothing that was covered can be copied", "Corrected words", PdfText.read(file).first().text.trim())
        assertEquals("the other pages are untouched", PdfText.read(plain)[1].text, PdfText.read(file)[1].text)
        // Not even somebody who takes the file apart finds the title of the old page. This file writes its letters as numbers.
        val title = "Page 1 of 10".map { "%02x".format(it.code) }.joinToString("")
        assertTrue("the search itself works", holds(plain, title))
        assertFalse("the old page is still in the file", holds(file, title))
        assertEquals("the place is covered", 0f, Support.ink(page, saveAs = "corrected-page", rows = 0.35f..0.5f), 0f)
        assertTrue("the words cannot be seen", Support.ink(page, rows = 0.15f..0.3f) > 0.001f)
    }

    /** True when any part of the file has these letters, also a part that no program shows. */
    private fun holds(file: File, letters: String): Boolean = PDDocument.load(file).use { pdf ->
        pdf.document.objects.any { o -> (o.`object` as? COSStream)?.takeIf { it.getNameAsString(COSName.SUBTYPE) != "Image" }?.createInputStream()?.use { it.readBytes() }?.toString(Charsets.ISO_8859_1)?.contains(letters) == true }
    }

    /** A form with a line to write on and a choice of two towns. */
    private fun form(): File {
        val file = File(File(cache, "shared").apply { mkdirs() }, "form.pdf")
        PDDocument().use { pdf ->
            val page = PDPage(PDRectangle.A4)
            pdf.addPage(page)
            val form = PDAcroForm(pdf)
            pdf.documentCatalog.acroForm = form
            form.defaultResources = PDResources().apply { put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA) }
            form.defaultAppearance = "/Helv 12 Tf 0 g"
            val customer = PDTextField(form).apply { partialName = "Customer" }
            val town = PDComboBox(form).apply { partialName = "Town"; options = listOf("Kottayam", "Pala") }
            listOf(customer, town).forEachIndexed { i, field ->
                form.fields.add(field)
                val box = field.widgets[0]
                box.rectangle = PDRectangle(60f, 700f - 60 * i, 300f, 24f)
                box.page = page
                box.isPrinted = true
                page.annotations.add(box)
            }
            pdf.save(file)
        }
        return file
    }

    @Test
    fun aFormIsFilledIn() = walk.follow("form") {
        walk.start()
        Support.share(app.activity, form())
        walk.wait(PREVIEW, 60)
        walk.tap("Read, copy text, edit")
        walk.wait("Fill in", 60)
        val empty = newest().id
        walk.tap("Fill in")
        walk.wait("Fill in the form")
        app.onAllNodes(hasText("Customer") and hasSetTextAction()).onFirst().performTextReplacement("ASHA THOMAS")
        Espresso.closeSoftKeyboard()
        walk.tap("Pala")
        walk.tap("Nobody can change the answers")
        walk.shot("27-form")
        walk.tap("Done")
        app.waitUntil(60_000) { newest().id != empty }
        val words = PdfText.read(Support.hooks.documents().pdf(newest().id)).first().text
        assertTrue("the answers are not on the page: $words", "ASHA THOMAS" in words && "Pala" in words)
    }

    /** Android ends an app that hands more than a megabyte to the clipboard. */
    @Test
    fun aVeryLongTextIsNotCopied() = walk.follow("long") {
        val file = File(File(cache, "shared").apply { mkdirs() }, "long.pdf")
        PDDocument().use { pdf ->
            repeat(70) {
                val page = PDPage(PDRectangle.A4)
                pdf.addPage(page)
                PDPageContentStream(pdf, page).use { s ->
                    s.beginText()
                    s.setFont(PDType1Font.HELVETICA, 9f)
                    s.setLeading(12f)
                    s.newLineAtOffset(40f, 800f)
                    repeat(62) { s.showText("The quick brown fox jumps over the lazy dog and runs home again, 0123456789"); s.newLine() }
                    s.endText()
                }
            }
            pdf.save(file)
        }
        walk.start()
        Support.share(app.activity, file)
        walk.wait(PREVIEW, 90)
        walk.tap("Read, copy text, edit")
        walk.wait("Copy all text", 60)
        walk.tap("Copy all text")
        walk.wait("Too long to copy. Tap Send and choose Text", 120)
    }

    /** Through the sheet that every page of the app uses. */
    @Test
    fun aFileIsSavedOnThePhone() = walk.follow("save") {
        walk.start()
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait(PREVIEW, 60)
        walk.tap("Read, copy text, edit")
        walk.wait("Copy all text", 60)
        walk.tap("Send")
        walk.tap("Save on this phone")
        // Android 9 and older ask, unless the test below was faster.
        if (Support.hooks.outbox().savingNeedsPermission) walk.outside("allow", 10)?.click()
        walk.waitFor("Saved in Download/PrintNest", 60)
        walk.shot("26-saved")
        val size = Support.hooks.documents().pdf(newest().id).length()
        assertTrue("the file is not in Downloads: ${Support.shell("ls -l $SAVED")}", Support.shell("ls -l $SAVED").lines().any { "ten" in it && " $size " in it })
        Support.shell("rm -r $SAVED")
    }

    /** Android itself refuses the 33rd file with the same name. An agent has that many covers after a month. */
    @Test
    fun theSameNameCanBeSavedAgainAndAgain() = runBlocking<Unit> {
        allowSaving()
        val file = File(cache, "bill.txt").apply { writeText("Paid") }
        repeat(36) { Support.hooks.outbox().save(file, "Same bill.txt", "text/plain") }
        assertEquals(36, Support.shell("ls $SAVED").lines().count { it.startsWith("Same bill") })
        Support.shell("rm -r $SAVED")
    }

    /** What a tap on "Allow" does on Android 9 and older. */
    private fun allowSaving() {
        if (Support.hooks.outbox().savingNeedsPermission) listOf("READ", "WRITE").forEach { Support.shell("pm grant ${Support.context.packageName} android.permission.${it}_EXTERNAL_STORAGE") }
    }

    private companion object {
        const val PAPER = "Marks on this page"
        const val PAD = "Place to sign"
        const val SAVED = "/sdcard/Download/PrintNest"
    }
}
