package app.printnest

import kotlinx.coroutines.async
import android.webkit.RenderProcessGoneDetail
import android.graphics.Bitmap
import android.graphics.Color
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.data.UsualPaper
import app.printnest.core.design.CardSheets
import app.printnest.core.design.Passports
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.Sheets
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DirectCapabilities
import app.printnest.core.model.Duplex
import app.printnest.core.model.JobState
import app.printnest.core.model.LayoutEngine
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PageLook
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.PrinterState
import app.printnest.core.model.Quality
import app.printnest.print.raster.PageRaster
import app.printnest.print.raster.forEachRow
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentKind
import app.printnest.render.ImageTools
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRaster
import app.printnest.render.SheetRenderer
import app.printnest.render.WebPageSetup
import app.printnest.render.WebPdf
import app.printnest.render.create.CodeKind
import app.printnest.render.create.LabelLayout
import app.printnest.render.create.LabelLook
import app.printnest.render.create.Stationery
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Files in, pages out, on a real Android system with virtual printers. */
@RunWith(AndroidJUnit4::class)
class PipelineTest {
    private val everything = PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print")
    private val pwgOnly = PrinterEndpoint(ConnectionType.IPP, HOST, 8632, "ipp/print")
    private val urfOnly = PrinterEndpoint(ConnectionType.IPP, HOST, 8633, "ipp/print")

    // ---- Opening files ----

    @Test
    fun openOfficeFiles() = runBlocking {
        val docx = Support.open("sample.docx")
        assertEquals(2, docx.pageCount)
        assertTrue(Support.ink(docx, saveAs = "file-docx") > 0.01f)
        val pptx = Support.open("sample.pptx")
        // Slides fill their page exactly. A page that is a hair too small would split every slide in two.
        assertEquals(3, pptx.pageCount)
        val slide = Support.pageSize(pptx)
        assertEquals("slide shape", 16f / 9, slide.width / slide.height, 0.01f)
        assertTrue(Support.ink(pptx, 2, "file-pptx") > 0.2f)
        val xlsx = Support.open("sample.xlsx")
        assertEquals(2, xlsx.pageCount)
        assertTrue(Support.ink(xlsx, saveAs = "file-xlsx") > 0.01f)
    }

    /** WebView 133 on Android 16 never answered when it was asked for the margins of a Word file, so every one took 90 seconds. */
    @Test
    fun wordMarginsAreKeptWithoutWaiting() = runBlocking<Unit> {
        Support.open("table.csv")
        val start = android.os.SystemClock.elapsedRealtime()
        val document = Support.open("sample.docx")
        val seconds = (android.os.SystemClock.elapsedRealtime() - start) / 1000
        assertTrue("took $seconds seconds", seconds < 11)
        val (left, top) = Support.whiteSpace(document)
        assertEquals("left margin", 31.75f, left, 1.5f)
        assertTrue("top margin $top", top in 25f..36f)
        assertEquals(2, document.pageCount)
    }

    private suspend fun webDocument(html: String, patienceMs: Long) = Support.hooks.documents().create("Web page", DocumentKind.WEB) { out ->
        withContext(Dispatchers.Main) {
            WebPdf.prepare()
            val web = WebView(Support.context)
            web.settings.javaScriptEnabled = true
            web.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
            val loaded = CompletableDeferred<Unit>()
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    loaded.complete(Unit)
                }
            }
            val width = (186 / 25.4f * 96 * web.resources.displayMetrics.density).toInt()
            web.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY))
            web.layout(0, 0, width, width)
            web.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null)
            loaded.await()
            delay(800)
            WebPdf.write(web, WebPageSetup(210f, 297f, 12f, 12f, 12f, 12f), out, patienceMs)
            web.destroy()
        }
    }

    /** The browser screen prints the page it shows. The black bar touches every margin, so the margins can be measured. */
    @Test
    fun webPagesGetTheChosenMargins() = runBlocking<Unit> {
        val document = webDocument("<!DOCTYPE html><style>@page{margin:3cm}body{margin:0}</style><hr style='margin:0;border:0;border-top:60px solid #000'><p>Hello</p>", 20_000)
        val (left, top) = Support.whiteSpace(document)
        assertEquals("left margin", 12f, left, 1.5f)
        assertEquals("top margin", 12f, top, 1.5f)
        assertEquals(1, document.pageCount)
    }

    /** Android ends the process that draws web content when memory runs low. That used to end the app, too. */
    @Test
    fun aDyingWebProcessDoesNotEndTheApp() = runBlocking<Unit> {
        val died = CompletableDeferred<Unit>()
        val opening = async(Dispatchers.Default) { Support.open("sample.docx") }
        delay(400)
        val other = withContext(Dispatchers.Main) {
            WebView(Support.context).apply {
                webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true.also { died.complete(Unit) }
                }
                // An address of WebView's own that ends its drawing process on purpose.
                loadUrl("chrome://crash")
            }
        }
        withTimeout(20_000) { died.await() }
        assertEquals(2, opening.await().pageCount)
        withContext(Dispatchers.Main) { other.destroy() }
        assertEquals("and the next file opens", 2, Support.open("sample.docx").pageCount)
    }

    /** A phone whose WebView cannot print. With no patience at all, the app has to draw the pages itself. */
    @Test
    fun pagesAreDrawnWhenThePrintEngineIsSilent() = runBlocking<Unit> {
        val lines = (1..90).joinToString("") { "<p style='margin:0;padding:4px 0'>Paragraph $it with enough words to be seen</p>" }
        val document = webDocument("<!DOCTYPE html><meta name=viewport content='width=device-width'><body style='margin:0;font:16px sans-serif'>$lines</body>", 0)
        assertTrue("pages: ${document.pageCount}", document.pageCount in 2..4)
        assertTrue(Support.ink(document, saveAs = "file-drawn-1") > 0.01f)
        assertTrue(Support.ink(document, 1, "file-drawn-2") > 0.005f)
        val (left, top) = Support.whiteSpace(document)
        assertEquals("left margin", 12f, left, 1.5f)
        assertEquals("top margin", 13f, top, 2f)
        // A line that was cut in two would start right at the margin of the next page.
        val next = Support.whiteSpace(document, 1).second
        assertTrue("the second page starts at $next mm", next > 12.3f)
        for (page in 0..1) {
            val line = Support.lowestLine(document, page)
            assertTrue("the last line of page ${page + 1} is $line mm high", line > 2f)
        }
    }

    @Test
    fun openTextAndMixedFiles() = runBlocking {
        val text = Support.open("notes.txt")
        assertTrue(text.pageCount >= 2)
        assertTrue(Support.ink(text, saveAs = "file-txt") > 0.01f)
        val csv = Support.open("table.csv")
        assertTrue(Support.ink(csv, saveAs = "file-csv") > 0.005f)
        val mixed = Support.open("photo.jpg", "ten.pdf", "notes.txt")
        assertEquals(1 + 10 + text.pageCount, mixed.pageCount)
    }

    @Test
    fun lockedAndDamagedPdf() = runBlocking {
        val importer = Support.hooks.importer()
        val locked = importer.import(listOf(Support.asset("locked.pdf")))
        assertTrue("$locked", locked is ImportResult.Locked)
        val wrong = importer.unlock(locked as ImportResult.Locked, "nope")
        assertTrue("$wrong", wrong is ImportResult.Failed)
        val opened = importer.unlock(locked, "secret")
        assertTrue("$opened", opened is ImportResult.Ready)
        assertTrue(importer.import(listOf(Support.asset("broken.pdf"))) is ImportResult.Failed)
        // Android 8 used to refuse every good file after a bad one.
        assertEquals(10, Support.open("ten.pdf").pageCount)
    }

    /** Half downloads are common. Whatever is wrong with a file, the answer names it, and the next good file still opens. */
    @Test
    fun damagedFilesNeverEndTheApp() = runBlocking {
        val importer = Support.hooks.importer()
        val whole = Support.file("ten.pdf").readBytes()
        val word = Support.file("sample.docx").readBytes()
        val photo = Support.file("photo-0.jpg").readBytes()
        fun pdf(objects: String) = "%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n${objects}trailer<</Root 1 0 R>>\n%%EOF".toByteArray()
        val bad = LinkedHashMap<String, ByteArray>()
        // Behind the pages there is only the table that says where they are.
        val table = String(whole, Charsets.ISO_8859_1).lastIndexOf("\nxref") + 1
        for (percent in listOf(1, 20, 50, 80, 99)) bad["Half $percent.pdf"] = whole.copyOf(table * percent / 100)
        bad["No table.pdf"] = whole.copyOf(table)
        bad["Cut table.pdf"] = whole.copyOf((table + whole.size) / 2)
        bad["Junk behind.pdf"] = whole + "<html>".repeat(1000).toByteArray()
        bad["No pages.pdf"] = pdf("")
        bad["Odd pages.pdf"] = pdf("2 0 obj 5 endobj\n")
        bad["Circle.pdf"] = pdf("2 0 obj<</Type/Pages/Count 1/Kids[2 0 R]>>endobj\n")
        bad["Lost pages.pdf"] = pdf("2 0 obj<</Type/Pages/Count 2/Kids[3 0 R 4 0 R]>>endobj\n3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\n")
        bad["Empty.pdf"] = ByteArray(0)
        bad["Half.docx"] = word.copyOf(word.size / 2)
        bad["Not a sheet.xlsx"] = word
        bad["Tiny.jpg"] = photo.copyOf(60)
        bad["Text.png"] = "not a picture".toByteArray()
        for ((name, bytes) in bad) {
            val result = importer.import(listOf(Support.made(name, bytes)))
            if (result is ImportResult.Failed) assertTrue("$name: ${result.error}", name in result.error.message) else assertTrue("$name: $result", result is ImportResult.Ready)
            if (name.startsWith("Half")) assertTrue("$name would print with holes: $result", result is ImportResult.Failed)
            // All pages of these are there, only the end is damaged.
            if ("table" in name || name == "Junk behind.pdf") assertEquals("$name: $result", 10, (result as? ImportResult.Ready)?.document?.pageCount)
            val next = importer.import(listOf(Support.asset("ten.pdf")))
            assertTrue("a good file after $name: $next", next is ImportResult.Ready)
        }
    }

    @Test
    fun hugePhotoOpens() = runBlocking {
        val photo = Support.open("photo50mp.jpg")
        assertEquals(1, photo.pageCount)
        assertTrue(Support.ink(photo) > 0.5f)
    }

    // ---- Rendering ----

    @Test
    fun bandsMatchTheWholePage() = runBlocking {
        val document = Support.open("ten.pdf")
        PdfPages.open(Support.hooks.documents().pdf(document.id)).use { pages ->
            val side = LayoutEngine.layout(pages.sizes, PrintSettings(pagesPerSheet = 2)).first()
            assertTrue(side.isLandscape)
            val inBands = pixels(SheetRaster(pages, side, 827, 1169, 100, color = false))
            // The same page drawn at once and turned by hand has to give the same picture. Letter edges are
            // smoothed differently after a turn, so a dark point may be up to two pixels away.
            val whole = SheetRenderer.preview(pages, side, 1169, PreviewLook.Grey)
            fun printed(x: Int, y: Int) = x in 0 until 827 && y in 0 until 1169 && (inBands[y * 827 + x].toInt() and 0xFF) < 190
            fun shown(x: Int, y: Int) = y in 0 until whole.width && whole.height - 1 - x in 0 until whole.height && Color.red(whole.getPixel(y, whole.height - 1 - x)) < 190
            fun near(test: (Int, Int) -> Boolean, x: Int, y: Int) = (-2..2).any { dy -> (-2..2).any { dx -> test(x + dx, y + dy) } }
            var dark = 0
            var lost = 0
            for (y in 0 until 1169 step 2) for (x in 0 until 827 step 2) {
                if (shown(x, y)) { dark++; if (!near(::printed, x, y)) lost++ }
                if (printed(x, y)) { dark++; if (!near(::shown, x, y)) lost++ }
            }
            assertTrue("the page should not be empty", dark > 3_000)
            assertTrue("$lost of $dark points differ", lost * 200 < dark)
        }
    }

    private fun pixels(raster: PageRaster): ByteArray {
        val out = ByteArray(raster.width * raster.height)
        raster.forEachRow { y, row -> row.copyInto(out, y * raster.width) }
        return out
    }

    @Test
    fun toolsKeepPagesRight() = runBlocking {
        val store = Support.hooks.documents()
        val source = store.pdf(Support.open("ten.pdf").id)
        val out = File(Support.context.cacheDir, "tool.pdf")
        fun pages() = PdfPages.open(out).use { it.count to it.sizes.first() }
        PdfOutput.extract(source, listOf(4, 0, 2), 90, out)
        assertEquals(3, pages().first)
        assertTrue("turned", pages().second.width > pages().second.height)
        PdfOutput.watermark(source, "DRAFT", out)
        assertEquals(10, pages().first)
        PdfOutput.pageNumbers(source, out)
        assertEquals(10, pages().first)
        PdfOutput.merge(listOf(source, source), out)
        assertEquals(20, pages().first)
        PdfOutput.compress(source, 90, out)
        assertEquals(10, pages().first)
        val sides = PdfPages.open(source).use { LayoutEngine.layout(it.sizes, PrintSettings(pagesPerSheet = 4, pageBorders = true)) }
        PdfOutput.compose(source, sides, out)
        assertEquals(3, pages().first)
    }

    /** Printed sizes have to be right to within one millimetre. */
    @Test
    fun templatesHaveTrueSizes() = runBlocking<Unit> {
        val designs = Support.hooks.designs()
        val id = designs.newId()
        val photo = Bitmap.createBitmap(350, 450, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        val name = designs.addPhoto(id, photo)
        val file = File(Support.context.cacheDir, "sizes.pdf")
        val size = Passports.SIZES.first()
        designs.writePdf(id, Passports.make(size, Sheets.A4, count = 1, photo = name), file)
        val (w, h) = blackBox(file)
        assertEquals(size.width, w, 1f)
        assertEquals(size.height, h, 1f)
        val cards = CardSheets.ALL.first { it.id == "card-real" }.on(Sheets.A4)
        var first = true
        designs.writePdf(id, cards.edit(0) { page -> page.copy(items = page.items.map { item -> if (item is PhotoItem && first) item.copy(photo = name).also { first = false } else item }) }, file)
        val (cw, ch) = blackBox(file)
        assertEquals(CardSheets.CARD_W, cw, 1f)
        assertEquals(CardSheets.CARD_H, ch, 1f)
        designs.delete(id)
        assertTrue(Stationery.labels(listOf("PrintNest"), LabelLayout.ALL.first(), CodeKind.QR, true, Papers.A4).size == 1)
        assertFalse(Stationery.canEncode("abc", CodeKind.EAN_13))
        // Fifty labels, three of each, on a sheet of 24 whose first five are gone.
        val many = Stationery.labels(List(50) { "Ward $it | https://example.org/$it" }, LabelLayout.ALL.first(), CodeKind.QR, false, Papers.A4, LabelLook(each = 3, start = 6, border = true))
        assertEquals((150 + 5 + 23) / 24, many.size)
        CanvasPdf.write(many, file)
        PdfPages.open(file).use { Support.save(SheetRenderer.preview(it, PdfOutput.wholePage(0, it.sizes[0]), 900, PreviewLook.Color), "labels") }
    }

    /** Many phones in India are set to "English (United States)". Their owners have A4 in the tray. */
    @Test
    fun theClockDecidesAboutThePaper() {
        for (india in listOf("Asia/Kolkata", "Asia/Calcutta")) assertEquals(Papers.A4, UsualPaper.here(india, Locale.US))
        assertEquals(Papers.LETTER, UsualPaper.here("America/New_York", Locale.UK))
        // These clocks belong to no country, so the language has to do.
        for (nowhere in listOf("Etc/UTC", "GMT", "GMT+05:30")) {
            assertEquals(Papers.LETTER, UsualPaper.here(nowhere, Locale.US))
            assertEquals(Papers.A4, UsualPaper.here(nowhere, Locale.UK))
        }
        if (TimeZone.getDefault().id.startsWith("Asia/")) assertEquals(Papers.A4, UsualPaper.here())
    }

    /** Width and height in millimetres of everything dark on the first page. */
    private fun blackBox(file: File): Pair<Float, Float> = PdfPages.open(file).use { pages ->
        val size = pages.sizes.first()
        val b = SheetRenderer.preview(pages, PdfOutput.wholePage(0, size), 2100, PreviewLook.Color)
        val dark = { x: Int, y: Int -> Color.red(b.getPixel(x, y)) < 90 }
        val xs = (0 until b.width).filter { x -> (0 until b.height step 5).any { y -> dark(x, y) } }
        val ys = (0 until b.height).filter { y -> (0 until b.width step 5).any { x -> dark(x, y) } }
        val mm = size.width / 72f * 25.4f / b.width
        (xs.last() - xs.first()) * mm to (ys.last() - ys.first()) * mm
    }

    @Test
    fun photographedPageIsStraightened() {
        val photo = ImageTools.decode(Support.context, Support.asset("page-photo.jpg"), ImageTools.SCREEN_PIXELS)
        val quad = ImageTools.findPage(photo)
        assertNotNull("edges not found", quad)
        val flat = ImageTools.straighten(photo, checkNotNull(quad))
        val clean = ImageTools.treat(flat, PageLook.AUTO)
        Support.save(clean, "scan-enhanced")
        assertTrue("the paper should be white after cleaning", Color.red(clean.getPixel(clean.width / 2, clean.height / 30)) > 235)
    }

    // ---- Printing ----

    @Test
    fun printsPdfToAnIppPrinter() = runBlocking {
        val printer = Support.printer("Office Jet", everything)
        assertTrue(printer.capabilities.papers.isNotEmpty())
        assertEquals(PrinterState.READY, Support.hooks.gateway().status(printer).state)
        val job = Support.print(Support.open("ten.pdf"), printer, PrintSettings(pageRange = "2-4"))
        Support.expect(job, JobState.PRINTED)
        assertTrue(job.format.startsWith("PDF"))
    }

    @Test
    fun printsRasterWhenPdfIsNotAccepted() = runBlocking {
        val pwg = Support.print(Support.open("ten.pdf"), Support.printer("PWG only", pwgOnly), PrintSettings(pageRange = "1-3", copies = 2, duplex = Duplex.LONG_EDGE))
        Support.expect(pwg, JobState.PRINTED, JobState.SENT)
        assertTrue(pwg.format, pwg.format.startsWith("PWG"))
        val urf = Support.print(Support.open("photo.jpg"), Support.printer("URF only", urfOnly), PrintSettings())
        Support.expect(urf, JobState.PRINTED, JobState.SENT)
        assertTrue(urf.format, urf.format.startsWith("Apple"))
    }

    @Test
    fun printsAHundredPagesAndAHugePhoto() = runBlocking {
        val printer = Support.printer("PWG only", pwgOnly)
        Support.expect(Support.print(Support.open("hundred.pdf"), printer, PrintSettings(quality = Quality.NORMAL), 900), JobState.PRINTED, JobState.SENT)
        Support.expect(Support.print(Support.open("photo50mp.jpg"), printer, PrintSettings(quality = Quality.HIGH), 300), JobState.PRINTED, JobState.SENT)
    }

    @Test
    fun sendsPrinterLanguagesToPort9100() = runBlocking {
        val document = Support.open("ten.pdf")
        for ((language, port) in listOf(PageLanguage.PCL to 9101, PageLanguage.POSTSCRIPT to 9102, PageLanguage.ESC_POS to 9103, PageLanguage.TSPL to 9104)) {
            val endpoint = PrinterEndpoint(ConnectionType.RAW_9100, HOST, port)
            val printer = Support.printer(language.label, endpoint, DirectCapabilities.of(language, language.label, color = false, hostBased = null))
            val job = Support.print(document, printer, PrintSettings(pageRange = "1-2"))
            Support.expect(job, JobState.SENT)
        }
        val lpd = Support.printer("LPD", PrinterEndpoint(ConnectionType.LPD, HOST, 9515, "lp"), DirectCapabilities.of(PageLanguage.PCL, "LPD", color = true, hostBased = null))
        Support.expect(Support.print(document, lpd, PrintSettings(pageRange = "1")), JobState.SENT)
    }

    /**
     * The printer that version 1.0.21 refused with "This printer needs its own driver": an Epson L3150 that the network
     * knows only as "port 9100". It has to be recognised, and get its own language.
     */
    @Test
    fun printsOnAnEpsonL3150ByItsAddress() = runBlocking {
        val endpoint = PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9107)
        val capabilities = Support.hooks.gateway().probe(endpoint).capabilities
        assertEquals("EPSON L3150 Series", capabilities.makeAndModel)
        assertEquals(PageLanguage.ESCPR, capabilities.language)
        assertTrue("colour", capabilities.color)
        val printer = Support.printer("Epson L3150", endpoint)
        val text = Support.print(Support.open("ten.pdf"), printer, PrintSettings(pageRange = "1-3"))
        Support.expect(text, JobState.SENT)
        assertEquals("ESC/P-R, 360 dpi", text.format)
        val small = checkNotNull(capabilities.papers.firstOrNull { it.widthMm in 101f..102f && it.heightMm in 152f..153f }) { "4 x 6 paper is missing" }
        val photo = PrintSettings(paper = small, borderless = true, mediaType = "photographic-glossy", quality = Quality.HIGH)
        Support.expect(Support.print(Support.open("photo.jpg"), printer, photo), JobState.SENT)
        Support.expect(Support.print(Support.open("photo.jpg"), printer, PrintSettings(color = ColorMode.MONO)), JobState.SENT)
    }

    @Test
    fun failuresAreExplained() = runBlocking {
        val nobody = Support.printer("Nobody", PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9999), DirectCapabilities.of(PageLanguage.PCL, "x", color = false, hostBased = null))
        val refused = Support.print(Support.open("photo.jpg"), nobody)
        Support.expect(refused, JobState.FAILED)
        assertTrue(refused.errorNextStep.isNotBlank())
        val private = Support.printer("Private", PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9101), DirectCapabilities.of(null, "x", color = false, hostBased = "ZJS"))
        val blocked = Support.print(Support.open("photo.jpg"), private)
        Support.expect(blocked, JobState.FAILED)
        assertTrue("nothing may be sent to a printer with a private language", blocked.errorMessage.contains("ZJS"))
        // Port 9105 takes the first part of a job and then drops the line, like a printer that is switched off.
        val dying = Support.printer("Dying", PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9105), DirectCapabilities.of(PageLanguage.PCL, "x", color = true, hostBased = null))
        val lost = Support.print(Support.open("ten.pdf"), dying, PrintSettings(quality = Quality.HIGH))
        Support.expect(lost, JobState.FAILED)
        assertTrue(lost.errorTitle, lost.errorTitle == "Connection lost" && lost.errorNextStep.isNotBlank())
        for (p in listOf(nobody, private, dying)) Support.hooks.printers().remove(p.id)
    }

    /**
     * Android ends the app when a job starts at the very moment in which the service of the last one stops itself. Jobs for a
     * printer that is switched off end at once, so this moment comes up again and again.
     */
    @Test
    fun jobsInQuickSuccessionDoNotEndTheApp() = runBlocking {
        val nobody = Support.printer("Nobody", PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9999), DirectCapabilities.of(PageLanguage.PCL, "x", color = false, hostBased = null))
        val document = Support.open("photo.jpg")
        repeat(60) { n ->
            Support.expect(Support.print(document, nobody, seconds = 60), JobState.FAILED)
            delay(n % 12L)
        }
        // The message of Android comes a little later.
        delay(6_000)
        Support.hooks.printers().remove(nobody.id)
    }

    @Test
    fun runningJobCanBeCancelled() = runBlocking {
        val printer = Support.printer("PWG only", pwgOnly)
        val document = Support.open("hundred.pdf")
        val id = Support.hooks.manager().submit("Cancel me", printer, Support.hooks.documents().pdf(document.id), document.pageCount, PrintSettings(quality = Quality.HIGH))
        launch {
            withTimeout(60_000) { Support.hooks.jobs().watch(id).first { it?.state == JobState.SENDING && it.sheetsDone > 0 } }
            delay(300)
            assertTrue("the phone could fall asleep in the middle of a job", Support.keptAwake())
            Support.hooks.manager().cancel(id)
        }
        val job = withTimeout(90_000) { Support.hooks.jobs().watch(id).first { it != null && it.state.finished } }
        assertEquals(JobState.CANCELLED, job?.state)
        withTimeout(10_000) { while (Support.keptAwake()) delay(200) }
    }
}
