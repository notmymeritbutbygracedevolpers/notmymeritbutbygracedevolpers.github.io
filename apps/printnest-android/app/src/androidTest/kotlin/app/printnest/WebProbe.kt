package app.printnest

import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.print.PdfPrintBridge
import android.print.PrintAttributes
import android.util.Log
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.convert.office.DocxConverter
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Temporary experiment: which markup stops the print engine? */
@RunWith(AndroidJUnit4::class)
class WebProbe {
    private val main = Handler(Looper.getMainLooper())
    private val start = SystemClock.elapsedRealtime()
    private val plan = InstrumentationRegistry.getArguments().getString("plan") ?: "0"
    private fun note(text: String) = Log.i("WebProbe", "$plan +${SystemClock.elapsedRealtime() - start} $text")

    @Test
    fun probe() {
        val latch = CountDownLatch(1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = File(context.cacheDir, "probe.docx")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sample.docx").use { i -> source.outputStream().use { i.copyTo(it) } }
        val base = DocxConverter.convert(source).html
        val span = "<span style=\"display:block;break-after:page\"></span>"
        val html = when (plan) {
            "1" -> base.replace(span, "")
            "2" -> base.replace("tr{break-inside:avoid}", "")
            "3" -> base.replace(Regex("<img[^>]*>"), "")
            "4" -> base.replace("rowspan=\"2\"", "")
            "5" -> base.replace(Regex("[^\\x00-\\x7F]"), "x")
            "6" -> base.replace(Regex("(?s)<table.*?</table>"), "")
            "7" -> base.replace("display:flex", "display:block")
            "8" -> base.replace(Regex("<p[^>]*><span[^>]*>" + Regex.escape(span) + "</span></p>"), "<div style=\"break-after:page\"></div>")
            "9" -> base.replace(Regex("@page\\{[^}]*\\}"), "")
            else -> base
        }
        note("length ${base.length} -> ${html.length}")
        val out = File(context.cacheDir, "probe.pdf")
        lateinit var web: WebView
        main.post {
            WebView.enableSlowWholeDocumentDraw()
            web = WebView(context)
            web.settings.javaScriptEnabled = false
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            web.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
            web.layout(0, 0, 1000, 1000)
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    main.postDelayed({
                        val attributes = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize("page", "page", 8268, 11693)).setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300)).setMinMargins(PrintAttributes.Margins(1250, 1000, 1250, 1000)).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
                        note("asked")
                        PdfPrintBridge.write(view.createPrintDocumentAdapter("x"), attributes, ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE), CancellationSignal(), object : PdfPrintBridge.Result {
                            override fun onWritten() { note("written ${out.length()}"); latch.countDown() }
                            override fun onFailed(reason: String) { note("failed $reason"); latch.countDown() }
                        })
                    }, 250)
                }
            }
            web.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null)
        }
        note(if (latch.await(12, TimeUnit.SECONDS)) "RESULT answered" else "RESULT silent")
        main.post { web.destroy() }
        Thread.sleep(500)
    }
}
