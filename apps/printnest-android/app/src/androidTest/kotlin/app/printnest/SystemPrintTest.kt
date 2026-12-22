package app.printnest

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.JobState
import app.printnest.core.model.PrinterEndpoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Prints through Android's own Print dialog, which is what Chrome, Gmail and Gallery use. */
@RunWith(AndroidJUnit4::class)
class SystemPrintTest {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** Hands a finished PDF to Android, like any app with a Print command. */
    private class TenPages : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, signal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) =
            callback.onLayoutFinished(PrintDocumentInfo.Builder(TITLE).setPageCount(10).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), false)

        override fun onWrite(pages: Array<out PageRange>, target: ParcelFileDescriptor, signal: CancellationSignal, callback: WriteResultCallback) {
            InstrumentationRegistry.getInstrumentation().context.assets.open("ten.pdf").use { input -> ParcelFileDescriptor.AutoCloseOutputStream(target).use { input.copyTo(it) } }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        }
    }

    private fun find(selector: BySelector, seconds: Long = 40): UiObject2 = checkNotNull(device.wait(Until.findObject(selector), seconds * 1000)) { "not on the screen: $selector" }

    @Test
    fun printsFromTheSystemDialog() {
        try {
            runBlocking { Support.printer(PRINTER, PrinterEndpoint(ConnectionType.IPP, HOST, 8631, "ipp/print")) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { it.getSystemService(PrintManager::class.java).print(TITLE, TenPages(), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()) }
                choosePrinter()
                val button = find(By.res(Pattern.compile(".*:id/print_button")))
                button.wait(Until.enabled(true), 30_000)
                Support.screenshot("system-dialog")
                button.click()
                // Android asks once whether the print service may be used.
                device.wait(Until.findObject(By.res("android:id/button1")), 6_000)?.click()
                val job = runBlocking { withTimeout(120_000) { Support.hooks.jobs().jobs.first { list -> list.any { it.title.startsWith(TITLE) && it.state.finished } } } }.first { it.title.startsWith(TITLE) }
                Support.expect(job, JobState.PRINTED)
                check(job.pageCount == 10) { "pages: ${job.pageCount}" }
            }
        } catch (e: IllegalStateException) {
            Support.screenshot("system-dialog-failed")
            throw e
        }
    }

    private fun choosePrinter() {
        find(By.res(Pattern.compile(".*:id/destination_spinner"))).click()
        val direct = device.wait(Until.findObject(By.text(PRINTER)), 5_000)
        if (direct != null) return direct.click()
        find(By.text(Pattern.compile("(All|See all) printers.*"))).click()
        find(By.text(PRINTER)).click()
    }

    private companion object {
        const val TITLE = "From another app"
        const val PRINTER = "System Jet"
    }
}
