package app.printnest.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PdfPrintBridge
import android.print.PrintAttributes
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import app.printnest.convert.office.HtmlDocument
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.SizePt
import app.printnest.core.model.shielded
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Page setup for turning web content into a PDF. Lengths are in millimetres. */
data class WebPageSetup(val widthMm: Float, val heightMm: Float, val topMm: Float, val rightMm: Float, val bottomMm: Float, val leftMm: Float)

/** Web content to PDF: first through the WebView's own print engine, then by drawing the page if that is not possible. */
object WebPdf {
    private var wholeDrawing = false

    /** Must run before the first WebView exists, so that long pages can be drawn completely. */
    fun prepare() {
        if (wholeDrawing) return
        wholeDrawing = true
        WebView.enableSlowWholeDocumentDraw()
    }

    /** Null while this phone has no web engine. That is the case for a minute whenever Android updates it. */
    fun newWebView(context: Context): WebView? = try {
        shielded({ IOException(it) }) {
            prepare()
            WebView(context)
        }
    } catch (_: IOException) {
        // The callers tell the user to wait a moment.
        null
    }

    /** WebView draws in a process of its own, and Android may end that one when memory runs low. */
    private class RendererGone : Exception()

    /** Renders a converted Office file. It runs with scripts, network and file access switched off. */
    suspend fun fromHtml(context: Context, document: HtmlDocument, out: File) {
        try {
            convert(context, document, out)
        } catch (_: RendererGone) {
            try {
                convert(context, document, out)
            } catch (e: RendererGone) {
                throw PrintException(PrintError.NotEnoughMemory, e)
            }
        }
    }

    private suspend fun convert(context: Context, document: HtmlDocument, out: File) = withContext(Dispatchers.Main) {
        val setup = WebPageSetup(
            document.pageWidthMm, document.pageHeightMm, document.margins.top, document.margins.right, document.margins.bottom, document.margins.left,
        )
        val web = newWebView(context) ?: throw PrintException(PrintError.Unexpected("Android is updating its web engine right now. Wait a minute and try again."))
        try {
            web.settings.apply {
                javaScriptEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                blockNetworkLoads = true
                textZoom = 100
            }
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            val loaded = CompletableDeferred<Unit>()
            val gone = CompletableDeferred<Unit>()
            web.webViewClient = object : WebViewClient() {
                /** Without this answer Android would end the whole app as well. */
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true.also { gone.complete(Unit) }

                override fun onPageFinished(view: WebView, url: String?) {
                    loaded.complete(Unit)
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    if (request.url.scheme in BLOCKED) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
            }
            val widthPx = contentWidthPx(web, setup)
            layout(web, widthPx, widthPx)
            coroutineScope {
                val watch = launch {
                    gone.await()
                    throw RendererGone()
                }
                web.loadDataWithBaseURL("about:blank", document.html + "<style>$NO_PAGE_MARGIN</style>", "text/html", "utf-8", null)
                withTimeout(LOAD_TIMEOUT_MS) { loaded.await() }
                delay(SETTLE_MS)
                write(web, setup, out, patienceMs(document.html.length))
                watch.cancel()
            }
        } finally {
            web.destroy()
        }
    }

    /** How long the print engine may take. Long documents get more time, but nobody should stare at a stuck one. */
    private fun patienceMs(characters: Int): Long = (PRINT_PATIENCE_MS + characters / 20).coerceAtMost(PRINT_PATIENCE_MAX_MS)

    /** Saves the page a WebView is showing. Call on the main thread. */
    suspend fun write(web: WebView, setup: WebPageSetup, out: File, patienceMs: Long = PRINT_PATIENCE_MS * 2) {
        val done = try {
            withTimeoutOrNull(patienceMs) { throughPrintEngine(web, setup, out) } ?: false
        } catch (_: LinkageError) {
            // This phone hides the callback classes. The drawing fallback below does the job instead.
            false
        }
        if (!done || out.length() < MIN_PDF_BYTES) drawPages(web, setup, out)
        if (out.length() < MIN_PDF_BYTES) throw PrintException(PrintError.Unexpected("The page could not be turned into a PDF."))
    }

    /**
     * The engine only gets the area inside the margins, and the margins are added to its PDF afterwards.
     * WebView 133, which Android 16 came with, never answers when it is asked for wide margins itself.
     */
    private suspend fun throughPrintEngine(web: WebView, setup: WebPageSetup, out: File): Boolean {
        if (web.settings.javaScriptEnabled) removePageMargin(web)
        val adapter = web.createPrintDocumentAdapter("PrintNest")
        // A hair more room than needed, or a slide that fills its page exactly would spill onto a second one after rounding.
        val area = PrintAttributes.MediaSize("page", "page", mils(setup.widthMm - setup.leftMm - setup.rightMm) + SPARE_MILS, mils(setup.heightMm - setup.topMm - setup.bottomMm) + SPARE_MILS)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(area)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", PDF_DPI, PDF_DPI))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        val signal = CancellationSignal()
        val written = ParcelFileDescriptor.open(out, WRITE_MODE).use { descriptor ->
            suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { signal.cancel() }
                PdfPrintBridge.write(adapter, attributes, descriptor, signal, object : PdfPrintBridge.Result {
                    override fun onWritten() {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onFailed(reason: String) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                })
            }
        }
        if (written && out.length() >= MIN_PDF_BYTES) {
            withContext(Dispatchers.IO) { PdfOutput.addMargins(out, pt(setup.leftMm), pt(setup.topMm), SizePt(pt(setup.widthMm), pt(setup.heightMm)), SizePt(area.widthMils * MIL_PT, area.heightMils * MIL_PT)) }
        }
        return written
    }

    /** Pages from the web may ask for margins of their own, and old WebViews add some unasked. The chosen margins replace both. */
    private suspend fun removePageMargin(web: WebView) = suspendCancellableCoroutine { continuation ->
        val script = "(function(){var s=document.createElement('style');s.textContent='$NO_PAGE_MARGIN';(document.head||document.documentElement).appendChild(s)})()"
        web.evaluateJavascript(script) { if (continuation.isActive) continuation.resume(Unit) }
    }

    /** Draws every page once into a sharp picture and ends it in a gap between two lines. */
    private suspend fun drawPages(web: WebView, setup: WebPageSetup, out: File) {
        val density = web.resources.displayMetrics.density
        val widthPx = if (web.width > 0) web.width else contentWidthPx(web, setup)
        val totalPx = (web.contentHeight * density).roundToInt().coerceAtLeast(1)
        if (web.width == 0 || web.parent == null) layout(web, widthPx, totalPx)
        // Whole steps only. WebView rounds other sizes, and then the pages would not join.
        val zoom = if (widthPx < SHARP_WIDTH) 2 else 1
        val area = SizePt(pt(setup.widthMm - setup.leftMm - setup.rightMm), pt(setup.heightMm - setup.topMm - setup.bottomMm))
        val points = area.width / (widthPx * zoom)
        val slice = (area.height / points).toInt()
        val picture = Bitmap.createBitmap(widthPx * zoom, slice, Bitmap.Config.ARGB_8888)
        try {
            PdfOutput.PictureBook(SizePt(pt(setup.widthMm), pt(setup.heightMm)), pt(setup.leftMm), pt(setup.topMm), points).use { book ->
                var top = 0
                var number = 1
                while (number == 1 || (top < totalPx * zoom && number <= MAX_PAGES)) {
                    picture.eraseColor(Color.WHITE)
                    Canvas(picture).apply {
                        translate(0f, -top.toFloat())
                        scale(zoom.toFloat(), zoom.toFloat())
                        web.draw(this)
                    }
                    val last = top + slice >= totalPx * zoom
                    withContext(Dispatchers.Default) {
                        val rows = if (last) slice else cleanEnd(picture)
                        book.add(picture, rows)
                        top += rows
                    }
                    number++
                }
                withContext(Dispatchers.IO) { book.save(out) }
            }
        } catch (e: IOException) {
            throw PrintException(PrintError.Unexpected("The page could not be saved."), e)
        } finally {
            picture.recycle()
        }
    }

    /** The number of rows to keep, so that the page ends in the emptiest gap near its foot and nothing is cut in two. */
    private fun cleanEnd(picture: Bitmap): Int {
        val first = (picture.height * (1 - BREAK_WINDOW)).toInt()
        val line = IntArray(picture.width)
        val changes = IntArray(picture.height - first) { y ->
            picture.getPixels(line, 0, picture.width, 0, first + y, picture.width, 1)
            (1 until picture.width).count { line[it] != line[it - 1] }
        }
        val fewest = changes.min()
        val end = changes.indexOfLast { it == fewest }
        var start = end
        while (start > 0 && end - start < GAP_ROWS && changes[start - 1] == fewest) start--
        return first + (start + end) / 2 + 1
    }

    private fun layout(web: WebView, width: Int, height: Int) {
        web.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        web.layout(0, 0, width, height)
    }

    /** The printable width in screen pixels. The web counts 96 of its own pixels to the inch, whatever the screen has. */
    private fun contentWidthPx(web: WebView, setup: WebPageSetup): Int =
        ((setup.widthMm - setup.leftMm - setup.rightMm) / 25.4f * 96 * web.resources.displayMetrics.density).roundToInt().coerceAtLeast(200)

    private fun mils(mm: Float): Int = (mm / 25.4f * 1000).roundToInt()
    private fun pt(mm: Float): Float = mm / 25.4f * 72

    private val BLOCKED = setOf("http", "https", "file", "content", "ftp")
    private const val WRITE_MODE = ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
    private const val NO_PAGE_MARGIN = "@page{margin:0}"
    private const val PDF_DPI = 300
    private const val MIL_PT = 0.072f
    private const val SPARE_MILS = 15
    private const val LOAD_TIMEOUT_MS = 60_000L
    private const val PRINT_PATIENCE_MS = 12_000L
    private const val PRINT_PATIENCE_MAX_MS = 90_000L
    private const val BREAK_WINDOW = 0.25f
    private const val SHARP_WIDTH = 1500
    private const val GAP_ROWS = 40
    private const val SETTLE_MS = 250L
    private const val MIN_PDF_BYTES = 200L
    private const val MAX_PAGES = 500
}
