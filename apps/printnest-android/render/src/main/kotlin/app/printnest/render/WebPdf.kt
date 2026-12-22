package app.printnest.render

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PdfPrintBridge
import android.print.PrintAttributes
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import app.printnest.convert.office.HtmlDocument
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.math.ceil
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

    /** Renders a converted Office file. It runs with scripts, network and file access switched off. */
    suspend fun fromHtml(context: Context, document: HtmlDocument, out: File) = withContext(Dispatchers.Main) {
        prepare()
        val setup = WebPageSetup(
            document.pageWidthMm, document.pageHeightMm, document.margins.top, document.margins.right, document.margins.bottom, document.margins.left,
        )
        val web = WebView(context)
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
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    loaded.complete(Unit)
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    if (request.url.scheme in BLOCKED) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
            }
            val widthPx = contentWidthPx(setup)
            layout(web, widthPx, widthPx)
            // A file is used because very large pages do not fit in a data address.
            web.loadDataWithBaseURL("about:blank", document.html, "text/html", "utf-8", null)
            withTimeout(LOAD_TIMEOUT_MS) { loaded.await() }
            delay(SETTLE_MS)
            write(web, setup, out)
        } finally {
            web.destroy()
        }
    }

    /** Saves the page a WebView is showing. Call on the main thread. */
    suspend fun write(web: WebView, setup: WebPageSetup, out: File) {
        val done = try {
            withTimeoutOrNull(PRINT_TIMEOUT_MS) { throughPrintEngine(web, setup, out) } ?: false
        } catch (_: LinkageError) {
            // This phone hides the callback classes. The drawing fallback below does the job instead.
            false
        }
        if (!done || out.length() < MIN_PDF_BYTES) drawPages(web, setup, out)
        if (out.length() < MIN_PDF_BYTES) throw PrintException(PrintError.Unexpected("The page could not be turned into a PDF."))
    }

    private suspend fun throughPrintEngine(web: WebView, setup: WebPageSetup, out: File): Boolean {
        val adapter = web.createPrintDocumentAdapter("PrintNest")
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize("page", "page", mils(setup.widthMm), mils(setup.heightMm)))
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", PDF_DPI, PDF_DPI))
            .setMinMargins(PrintAttributes.Margins(mils(setup.leftMm), mils(setup.topMm), mils(setup.rightMm), mils(setup.bottomMm)))
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        val signal = CancellationSignal()
        return ParcelFileDescriptor.open(out, WRITE_MODE).use { descriptor ->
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
    }

    private fun drawPages(web: WebView, setup: WebPageSetup, out: File) {
        val density = web.resources.displayMetrics.density
        val widthPx = if (web.width > 0) web.width else contentWidthPx(setup)
        val totalPx = (web.contentHeight * density).roundToInt().coerceAtLeast(1)
        if (web.width == 0 || web.parent == null) layout(web, widthPx, totalPx)
        val pageW = pt(setup.widthMm)
        val pageH = pt(setup.heightMm)
        val scale = (pageW - pt(setup.leftMm) - pt(setup.rightMm)) / widthPx
        val sliceH = pageH - pt(setup.topMm) - pt(setup.bottomMm)
        val count = ceil(totalPx * scale / sliceH).toInt().coerceIn(1, MAX_PAGES)
        val document = PdfDocument()
        try {
            for (i in 0 until count) {
                val page = document.startPage(PdfDocument.PageInfo.Builder(pageW.roundToInt(), pageH.roundToInt(), i + 1).create())
                page.canvas.apply {
                    translate(pt(setup.leftMm), pt(setup.topMm))
                    clipRect(0f, 0f, widthPx * scale, sliceH)
                    translate(0f, -i * sliceH)
                    scale(scale, scale)
                    web.draw(this)
                }
                document.finishPage(page)
            }
            out.outputStream().use { document.writeTo(it) }
        } catch (e: IOException) {
            throw PrintException(PrintError.Unexpected("The page could not be saved."), e)
        } finally {
            document.close()
        }
    }

    private fun layout(web: WebView, width: Int, height: Int) {
        web.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        web.layout(0, 0, width, height)
    }

    private fun contentWidthPx(setup: WebPageSetup): Int = ((setup.widthMm - setup.leftMm - setup.rightMm) / 25.4f * 160).roundToInt().coerceAtLeast(200)
    private fun mils(mm: Float): Int = (mm / 25.4f * 1000).roundToInt()
    private fun pt(mm: Float): Float = mm / 25.4f * 72

    private val BLOCKED = setOf("http", "https", "file", "content", "ftp")
    private const val WRITE_MODE = ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
    private const val PDF_DPI = 300
    private const val LOAD_TIMEOUT_MS = 60_000L
    private const val PRINT_TIMEOUT_MS = 90_000L
    private const val SETTLE_MS = 250L
    private const val MIN_PDF_BYTES = 200L
    private const val MAX_PAGES = 500
}
