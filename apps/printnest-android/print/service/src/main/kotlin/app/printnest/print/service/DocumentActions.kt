package app.printnest.print.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import app.printnest.core.model.LayoutEngine
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.shielded
import app.printnest.render.CanvasPage
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreparedDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Save as PDF, Share, the system print dialog and the test page. */
@Singleton
class DocumentActions @Inject constructor(@ApplicationContext private val context: Context, private val documents: DocumentStore) {

    /** Writes the document with the chosen layout to [target], which the user picked. */
    suspend fun savePdf(document: PreparedDocument, settings: PrintSettings, target: Uri) = withContext(Dispatchers.IO) {
        val laidOut = laidOut(document, settings)
        try {
            openForWriting(target).use { stream -> laidOut.inputStream().use { it.copyTo(stream) } }
        } finally {
            laidOut.delete()
        }
    }

    private fun openForWriting(target: Uri): OutputStream {
        var problem: IOException? = null
        // "wt" also empties a file that was there before. Some cloud apps only know the plain way.
        for (mode in listOf("wt", "w")) {
            try {
                shielded({ IOException(it) }) { context.contentResolver.openOutputStream(target, mode) }?.let { return it }
            } catch (e: IOException) {
                problem = e
            }
        }
        throw IOException("The chosen place cannot be written to", problem)
    }

    private fun laidOut(document: PreparedDocument, settings: PrintSettings): File {
        val source = documents.pdf(document.id)
        val sides = PdfPages.open(source).use { LayoutEngine.layout(it.sizes, settings) }
        val out = File.createTempFile("export", ".pdf", context.cacheDir)
        try {
            PdfOutput.compose(source, sides, out)
        } catch (_: IOException) {
            // Unusual files are saved as pictures of their pages instead.
            PdfOutput.composeAsImages(source, sides, out)
        }
        return out
    }

    /** A share sheet for the prepared PDF. */
    fun shareIntent(document: PreparedDocument): Intent {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        val safe = document.title.substringBeforeLast('.').map { if (it.isLetterOrDigit() || it in " -_") it else '_' }.joinToString("").take(60).ifBlank { "document" }
        val copy = File(folder, "$safe.pdf")
        documents.pdf(document.id).copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, document.title)
    }

    /** Opens Android's print dialog, where the printer maker's own service can take the job. */
    fun systemPrint(activity: Context, document: PreparedDocument) {
        val manager = activity.getSystemService(PrintManager::class.java) ?: return
        manager.print(document.title, FileAdapter(documents.pdf(document.id), document), PrintAttributes.Builder().build())
    }

    /** Opens a file in another app, for old Office formats. Returns false when no app can open it. */
    fun openElsewhere(activity: Context, uri: Uri, mime: String): Boolean = try {
        activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    suspend fun testPage(printer: Printer): PreparedDocument = documents.create("Test page", DocumentKind.CREATED) { file ->
        val language = printer.capabilities.language
        val roll = language == PageLanguage.ESC_POS || language == PageLanguage.TSPL || language == PageLanguage.ZPL
        CanvasPdf.write(listOf(if (roll) TestPages.receipt(printer) else TestPages.sheet(printer)), file)
    }

    private class FileAdapter(private val file: File, private val document: PreparedDocument) : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, signal: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
            if (signal.isCanceled) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(document.title).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(document.pageCount).build()
            callback.onLayoutFinished(info, old != new)
        }

        override fun onWrite(pages: Array<out PageRange>, target: ParcelFileDescriptor, signal: CancellationSignal, callback: WriteResultCallback) {
            try {
                file.inputStream().use { input -> ParcelFileDescriptor.AutoCloseOutputStream(target).use { input.copyTo(it) } }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: IOException) {
                callback.onWriteFailed(e.message)
            }
        }
    }
}

internal object TestPages {
    fun sheet(printer: Printer): CanvasPage = CanvasPage(595.28f, 841.89f) { c -> TestPageArt.sheet(c, printer) }
    fun receipt(printer: Printer): CanvasPage = CanvasPage(200f, 250f) { c -> TestPageArt.receipt(c, printer) }
}
