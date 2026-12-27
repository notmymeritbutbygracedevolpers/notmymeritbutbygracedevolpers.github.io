package app.printnest

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.core.data.UsualPaper
import app.printnest.core.model.JobState
import app.printnest.core.model.PaperSize
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterEndpoint
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.io.File

/** The computer that runs the emulator, where the virtual printers live. */
const val HOST = "10.0.2.2"

/** An address that is kept free for examples, so nobody ever answers there. */
const val NOBODY = "192.0.2.9"

object Support {
    val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val hooks: TestHooks by lazy { EntryPointAccessors.fromApplication(context.applicationContext, TestHooks::class.java) }
    /** Android 11 keeps the computer out of the outer folders of apps. Pictures stay inside the app there, and `ci/emulator.sh` asks the app for them. */
    private val output: File get() = File(if (Build.VERSION.SDK_INT == Build.VERSION_CODES.R) context.filesDir else context.getExternalFilesDir(null), "shots").apply { mkdirs() }

    /** Copies a test file to where the app itself would receive it. */
    fun file(name: String): File {
        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    /** True while a job keeps the phone from falling asleep. */
    fun keptAwake(): Boolean {
        val answer = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys power")
        val text = ParcelFileDescriptor.AutoCloseInputStream(answer).bufferedReader().use { it.readText() }
        return Regex("PARTIAL_WAKE_LOCK\\s+'PrintNest:printing'").containsMatchIn(text)
    }

    /** A file with these contents, handed over like one from another app. */
    fun made(name: String, bytes: ByteArray): Uri = address(File(File(context.cacheDir, "shared").apply { mkdirs() }, name).apply { writeBytes(bytes) })

    private fun address(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    fun asset(name: String): Uri = address(file(name))

    /** The paper that a photo page starts with when no printer has been used yet. */
    val photoPaper: PaperSize get() = UsualPaper.here()

    /** Hands files to the open app the way another app's share menu does. */
    fun share(activity: MainActivity, vararg files: File) = activity.runOnUiThread { ViewModelProvider(activity)[AppViewModel::class.java].shared.value = files.map(::address) }

    /** What a command of Android's shell answers. Its parts are separated by spaces, so none of them can hold one. */
    fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    /** Puts somebody into the contacts of the test phone. */
    fun contact(name: String, number: String) {
        val people = "content://com.android.contacts"
        shell("content insert --uri $people/raw_contacts --bind starred:i:0")
        val id = Regex("_id=(\\d+)").findAll(shell("content query --uri $people/raw_contacts --projection _id")).maxOf { it.groupValues[1].toLong() }
        shell("content insert --uri $people/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:$name")
        shell("content insert --uri $people/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:$number --bind data2:i:2")
    }

    suspend fun open(vararg names: String): PreparedDocument = when (val result = hooks.importer().import(names.map(::asset))) {
        is ImportResult.Ready -> result.document
        else -> error("${names.toList()} did not open: $result")
    }

    /** Sometimes the network between an emulator and its computer stands still for some seconds. That is no fault of the app. */
    private suspend fun probe(endpoint: PrinterEndpoint): PrinterCapabilities {
        repeat(2) {
            try {
                return hooks.gateway().probe(endpoint).capabilities
            } catch (e: PrintException) {
                if (e.error !is PrintError.PrinterUnreachable) throw e
                println("REPEATED: the pretend printer at port ${endpoint.port} did not answer at first")
                delay(5_000)
            }
        }
        return hooks.gateway().probe(endpoint).capabilities
    }

    suspend fun printer(name: String, endpoint: PrinterEndpoint, capabilities: PrinterCapabilities? = null): Printer {
        return hooks.printers().add(Printer("", name, endpoint = endpoint, capabilities = capabilities ?: probe(endpoint)))
    }

    suspend fun print(document: PreparedDocument, printer: Printer, settings: PrintSettings = PrintSettings(), seconds: Long = 150): PrintJob {
        val id = hooks.manager().submit(document.title, printer, hooks.documents().pdf(document.id), document.pageCount, settings)
        return withTimeout(seconds * 1000) { hooks.jobs().watch(id).first { it != null && it.state.finished } }.let(::checkNotNull)
    }

    fun expect(job: PrintJob, vararg states: JobState) = check(job.state in states) { "${job.title}: ${job.state} ${job.errorTitle} ${job.errorMessage}" }

    fun save(bitmap: Bitmap, name: String) = File(output, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The height of the keyboard in pixels, or 0 while there is none. Has to be asked on the main thread. */
    fun keyboard(activity: Activity): Int {
        val insets = ViewCompat.getRootWindowInsets(activity.window.decorView)
        return if (insets?.isVisible(WindowInsetsCompat.Type.ime()) == true) insets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
    }

    fun screenshot(name: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { save(it, name) }
    }

    /** The height of the lowest thing on a page, in millimetres. A line that was cut in two leaves a very thin one. */
    fun lowestLine(document: PreparedDocument, page: Int = 0): Float = PdfPages.open(hooks.documents().pdf(document.id)).use { pages ->
        val bitmap = SheetRenderer.preview(pages, PdfOutput.wholePage(page, pages.sizes[page]), 2000, PreviewLook.Color)
        fun inked(y: Int) = (0 until bitmap.width).any { (bitmap.getPixel(it, y) and 0xFF00) < 0xB000 }
        val end = (bitmap.height - 1 downTo 0).first(::inked)
        val start = (end downTo 0).firstOrNull { !inked(it) } ?: 0
        (end - start) * 25.4f / 72 * pages.sizes[page].width / bitmap.width
    }

    fun pageSize(document: PreparedDocument) = PdfPages.open(hooks.documents().pdf(document.id)).use { it.sizes[0] }

    /** The white space to the left of everything on a page, and above it, in millimetres. */
    fun whiteSpace(document: PreparedDocument, page: Int = 0): Pair<Float, Float> = PdfPages.open(hooks.documents().pdf(document.id)).use { pages ->
        val bitmap = SheetRenderer.preview(pages, PdfOutput.wholePage(page, pages.sizes[page]), 1400, PreviewLook.Color)
        val mm = 25.4f / 72 * pages.sizes[page].width / bitmap.width
        fun dark(x: Int, y: Int) = (bitmap.getPixel(x, y) and 0xFF00) < 0xB000
        val left = (0 until bitmap.width).first { x -> (0 until bitmap.height).any { dark(x, it) } }
        val top = (0 until bitmap.height).first { y -> (0 until bitmap.width).any { dark(it, y) } }
        left * mm to top * mm
    }

    /** Draws a page and returns the share of pixels that are not white, on the whole page or between two heights of it. */
    fun ink(document: PreparedDocument, page: Int = 0, saveAs: String? = null, rows: ClosedFloatingPointRange<Float> = 0f..1f): Float {
        PdfPages.open(hooks.documents().pdf(document.id)).use { pages ->
            val bitmap = SheetRenderer.preview(pages, PdfOutput.wholePage(page, pages.sizes[page]), 700, PreviewLook.Color)
            saveAs?.let { save(bitmap, it) }
            val from = (rows.start * bitmap.height).toInt()
            val pixels = IntArray(bitmap.width * ((rows.endInclusive * bitmap.height).toInt() - from))
            bitmap.getPixels(pixels, 0, bitmap.width, 0, from, bitmap.width, pixels.size / bitmap.width)
            return pixels.count { it and 0xFFFFFF != 0xFFFFFF } / pixels.size.toFloat()
        }
    }
}
