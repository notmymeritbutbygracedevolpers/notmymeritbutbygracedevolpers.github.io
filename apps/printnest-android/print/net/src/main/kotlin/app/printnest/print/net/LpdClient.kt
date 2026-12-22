package app.printnest.print.net

import app.printnest.core.model.LinkFactory
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Line Printer Daemon client (RFC 1179). The protocol needs the exact size first, so jobs come from a file. */
class LpdClient(private val links: LinkFactory, private val queue: String) {

    fun print(title: String, data: File, onProgress: (Long) -> Unit = {}) {
        links.open().use { link ->
            val name = queue.ifBlank { "lp" }.filter { it.code in 33..126 }
            command(link.output, link.input, "\u0002$name\n", "The printer has no queue called \"$name\"")
            val safeTitle = title.filter { it.code in 32..126 }.take(MAX_TITLE).ifBlank { "Document" }
            val control = "H$HOST\nPPrintNest\nJ$safeTitle\nldfA$NUMBER$HOST\nUdfA$NUMBER$HOST\nN$safeTitle\n".toByteArray(Charsets.US_ASCII)
            command(link.output, link.input, "\u0002${control.size} cfA$NUMBER$HOST\n", "The printer refused the job")
            link.output.write(control)
            link.output.write(0)
            acknowledge(link.output, link.input, "The printer refused the job details")
            command(link.output, link.input, "\u0003${data.length()} dfA$NUMBER$HOST\n", "The printer refused the document")
            copy(data, link.output, onProgress)
            link.output.write(0)
            acknowledge(link.output, link.input, "The printer did not confirm the document")
        }
    }

    private fun copy(data: File, out: OutputStream, onProgress: (Long) -> Unit) {
        val buffer = ByteArray(BUFFER)
        var sent = 0L
        data.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                sent += read
                onProgress(sent)
            }
        }
    }

    private fun command(out: OutputStream, input: InputStream, text: String, failure: String) {
        out.write(text.toByteArray(Charsets.US_ASCII))
        acknowledge(out, input, failure)
    }

    private fun acknowledge(out: OutputStream, input: InputStream, failure: String) {
        out.flush()
        val answer = input.read()
        if (answer != 0) throw IOException(if (answer < 0) "The printer closed the connection" else failure)
    }

    private companion object {
        const val HOST = "printnest"
        const val NUMBER = "001"
        const val BUFFER = 16 * 1024
        const val MAX_TITLE = 80
    }
}
