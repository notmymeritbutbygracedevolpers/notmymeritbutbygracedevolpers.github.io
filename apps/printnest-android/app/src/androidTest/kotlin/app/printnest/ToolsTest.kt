package app.printnest

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.convert.office.OfficeWriter
import app.printnest.core.model.PageLook
import app.printnest.render.ImageTools
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PdfPagesTool
import app.printnest.render.PdfSqueeze
import app.printnest.render.PdfText
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.SqueezeWay
import app.printnest.render.TextEyes
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import java.util.Random
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
