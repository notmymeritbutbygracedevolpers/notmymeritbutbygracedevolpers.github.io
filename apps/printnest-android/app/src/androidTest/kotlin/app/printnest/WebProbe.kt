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

    private val a4 = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setMinMargins(PrintAttributes.Margins.NO_MARGINS)
    private fun own() = PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize("page", "page", 8268, 11693)).setMinMargins(PrintAttributes.Margins(1250, 1000, 1250, 1000))

    @Test
    fun probe() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = File(context.cacheDir, "probe.docx")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sample.docx").use { i -> source.outputStream().use { i.copyTo(it) } }
        val base = DocxConverter.convert(source).html
        val css = base.substringAfter("<style>").substringBefore("</style>")
        val body = base.substringAfter("<body>").substringBefore("</body>")
        fun page(style: String, inner: String) = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><style>$style</style></head><body>$inner</body></html>"
        val hello = "<h1>Hello</h1><p>" + "words ".repeat(300) + "</p>"
        val plans = LinkedHashMap<String, Pair<String, PrintAttributes.Builder>>()
        plans["simple+a4"] = page("", hello) to a4
        plans["simple+own"] = page("", hello) to own()
        plans["simple+ownsize"] = page("", hello) to own().setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        plans["simple+ownmargins"] = page("", hello) to PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).setMinMargins(PrintAttributes.Margins(1250, 1000, 1250, 1000))
        plans["base+a4"] = base to a4
        plans["css+simple+a4"] = page(css, hello) to a4
        plans["nocss+body+a4"] = page("", body) to a4
        plans["nostyle+body+a4"] = page("", body.replace(Regex(" style=\"[^\"]*\""), "")) to a4
        Regex("[^}]*\\}").findAll(css).forEach { plans["rule ${it.value.take(40)}"] = page(it.value, hello) to a4 }
        val flat = body.replace(Regex("(?s)<table.*?</table>"), "")
        flat.split(Regex("(?=<p class|<h1 class|<div class=\"li)")).filter { it.isNotBlank() }.forEachIndexed { i, chunk -> plans["chunk $i ${chunk.replace(Regex("<[^>]*>"), "").take(18)}"] = page("", chunk) to a4 }
        plans["table"] = page("", Regex("(?s)<table.*?</table>").find(body)?.value.orEmpty()) to a4
        plans["again simple+a4"] = page("", hello) to a4
        plans["again simple+own"] = page("", hello) to own()
        main.post { WebView.enableSlowWholeDocumentDraw() }
        for ((name, plan) in plans) note((if (answers(plan.first, plan.second)) "RESULT answered " else "RESULT silent   ") + name)
    }

    private fun answers(html: String, builder: PrintAttributes.Builder): Boolean {
        val latch = CountDownLatch(1)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val out = File(context.cacheDir, "probe.pdf")
        lateinit var web: WebView
        main.post {
            web = WebView(context)
            web.settings.javaScriptEnabled = false
            web.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            web.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
            web.layout(0, 0, 1000, 1000)
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    main.postDelayed({
                        val attributes = builder.setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300)).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
                        PdfPrintBridge.write(view.createPrintDocumentAdapter("x"), attributes, ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE), CancellationSignal(), object : PdfPrintBridge.Result {
                            override fun onWritten() = latch.countDown()
                            override fun onFailed(reason: String) = latch.countDown()
                        })
                    }, 250)
                }
            }
            web.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null)
        }
        val ok = latch.await(6, TimeUnit.SECONDS)
        main.post { web.destroy() }
        Thread.sleep(300)
        return ok
    }
}
