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
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Temporary experiment: when does the print engine of a fresh process answer? */
@RunWith(AndroidJUnit4::class)
class WebProbe {
    private val main = Handler(Looper.getMainLooper())
    private val start = SystemClock.elapsedRealtime()
    private val plan = InstrumentationRegistry.getArguments().getString("plan") ?: "A"
    private fun note(text: String) = Log.i("WebProbe", "$plan +${SystemClock.elapsedRealtime() - start} $text")

    private fun print(web: WebView, file: File, tag: String, done: () -> Unit) {
        val attributes = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300)).setMinMargins(PrintAttributes.Margins.NO_MARGINS).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
        note("$tag asked")
        PdfPrintBridge.write(web.createPrintDocumentAdapter("x"), attributes, ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE), CancellationSignal(), object : PdfPrintBridge.Result {
            override fun onWritten() { note("$tag written ${file.length()}"); done() }
            override fun onFailed(reason: String) { note("$tag failed $reason"); done() }
        })
    }

    @Test
    fun probe() {
        val latch = CountDownLatch(1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val out = File(context.cacheDir, "probe.pdf")
        lateinit var web: WebView
        main.post {
            if (plan != "F") WebView.enableSlowWholeDocumentDraw()
            web = WebView(context)
            web.settings.javaScriptEnabled = false
            if (plan != "E") web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            if (plan == "C") web.settings.offscreenPreRaster = true
            web.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
            web.layout(0, 0, 1000, 1000)
            var asked = false
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    note("finished progress=${view.progress} height=${view.contentHeight}")
                    if (asked) return
                    asked = true
                    when (plan) {
                        "B" -> main.postDelayed({ print(view, out, "late") { latch.countDown() } }, 3000)
                        "C" -> view.postVisualStateCallback(1, object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) { note("visual"); print(view, out, "visual") { latch.countDown() } }
                        })
                        "D" -> {
                            main.postDelayed({ print(view, out, "first") { latch.countDown() } }, 250)
                            main.postDelayed({ if (latch.count > 0) print(view, File(context.cacheDir, "again.pdf"), "again") { latch.countDown() } }, 5000)
                        }
                        else -> main.postDelayed({ print(view, out, "plain") { latch.countDown() } }, 250)
                    }
                }
            }
            note("loading")
            web.loadDataWithBaseURL("about:blank", "<html><body><h1>Hello</h1><p>" + "words ".repeat(500) + "</p></body></html>", "text/html", "utf-8", null)
        }
        val ok = latch.await(20, TimeUnit.SECONDS)
        note(if (ok) "RESULT answered" else "RESULT silent")
        main.post { web.destroy() }
        Thread.sleep(500)
    }
}
