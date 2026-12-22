package app.printnest.render

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.SizePt
import java.io.Closeable
import java.io.File
import java.io.IOException

/**
 * A PDF opened with Android's renderer, which allows one open page at a time and is not thread-safe.
 * Every call takes the same lock, and the last page stays open so bands of it render quickly.
 */
class PdfPages private constructor(private val descriptor: ParcelFileDescriptor, private val renderer: PdfRenderer) : Closeable {
    private val lock = Any()
    private var page: PdfRenderer.Page? = null
    private var closed = false

    val count: Int = renderer.pageCount

    val sizes: List<SizePt> = List(count) { index ->
        renderer.openPage(index).use { SizePt(it.width.toFloat().coerceAtLeast(1f), it.height.toFloat().coerceAtLeast(1f)) }
    }

    /** Draws page [index] over what is already in [bitmap]. [matrix] maps page points to bitmap pixels. */
    fun draw(index: Int, bitmap: Bitmap, matrix: Matrix, clip: Rect, forPrint: Boolean) {
        synchronized(lock) {
            if (closed) throw IOException("The document is closed")
            val current = page
            val open = if (current != null && current.index == index) {
                current
            } else {
                current?.close()
                page = null
                renderer.openPage(index).also { page = it }
            }
            open.render(bitmap, clip, matrix, if (forPrint) PdfRenderer.Page.RENDER_MODE_FOR_PRINT else PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            page?.close()
            page = null
            renderer.close()
            descriptor.close()
        }
    }

    companion object {
        fun open(file: File): PdfPages {
            if (!file.exists()) throw PrintException(PrintError.FileGone)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                return PdfPages(descriptor, PdfRenderer(descriptor))
            } catch (e: SecurityException) {
                descriptor.close()
                throw PrintException(PrintError.PasswordNeeded, e)
            } catch (e: IOException) {
                descriptor.close()
                throw PrintException(PrintError.CorruptFile(file.name), e)
            } catch (e: IllegalStateException) {
                descriptor.close()
                throw PrintException(PrintError.CorruptFile(file.name), e)
            }
        }
    }
}
