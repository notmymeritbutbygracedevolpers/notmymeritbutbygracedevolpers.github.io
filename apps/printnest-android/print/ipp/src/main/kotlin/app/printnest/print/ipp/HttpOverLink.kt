package app.printnest.print.ipp

import app.printnest.core.model.LinkFactory
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class HttpStatusException(val status: Int, message: String) : IOException(message)

data class HttpResponse(val status: Int, val headers: Map<String, String>, val body: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is HttpResponse && status == other.status && headers == other.headers && body.contentEquals(other.body)
    override fun hashCode(): Int = 31 * status + body.contentHashCode()
}

/**
 * A small HTTP/1.1 client that runs over any [LinkFactory]: a socket, TLS, or an IPP-over-USB pipe.
 * One connection per request. Uploads are chunked so nothing has to fit in memory.
 */
class HttpOverLink(private val links: LinkFactory, private val hostHeader: String) {

    fun post(path: String, contentType: String, writeBody: (OutputStream) -> Unit): HttpResponse =
        exchange("POST", path, contentType, writeBody)

    fun get(path: String): HttpResponse = exchange("GET", path, null, null)

    fun delete(path: String): HttpResponse = exchange("DELETE", path, null, null)

    /** Streams a GET response body to [sink] and returns the response without its body. */
    fun download(path: String, sink: OutputStream): HttpResponse = links.open().use { link ->
        val out = BufferedOutputStream(link.output, BUFFER)
        writeHead(out, "GET", path, null)
        out.flush()
        val input = BufferedInputStream(link.input, BUFFER)
        val (status, headers) = readFinalHead(input)
        copyBody(input, status, headers, sink, Long.MAX_VALUE)
        HttpResponse(status, headers, ByteArray(0))
    }

    private fun exchange(method: String, path: String, contentType: String?, writeBody: ((OutputStream) -> Unit)?): HttpResponse =
        links.open().use { link ->
            val out = BufferedOutputStream(link.output, BUFFER)
            writeHead(out, method, path, contentType)
            var uploadFailure: IOException? = null
            if (writeBody != null) {
                try {
                    val chunked = ChunkedOutputStream(out)
                    writeBody(chunked)
                    chunked.finish()
                } catch (e: IOException) {
                    // A printer may refuse early and close its side. Its answer explains why, so try to read it.
                    uploadFailure = e
                }
            }
            try {
                if (uploadFailure == null) out.flush()
                val input = BufferedInputStream(link.input, BUFFER)
                val (status, headers) = readFinalHead(input)
                val body = ByteArrayOutputStream()
                copyBody(input, status, headers, body, MAX_BODY)
                HttpResponse(status, headers, body.toByteArray())
            } catch (e: IOException) {
                uploadFailure?.let { it.addSuppressed(e); throw it }
                throw e
            }
        }

    private fun writeHead(out: OutputStream, method: String, path: String, contentType: String?) {
        val head = buildString {
            append(method).append(' ').append('/').append(path.trimStart('/')).append(" HTTP/1.1\r\n")
            append("Host: ").append(hostHeader).append("\r\n")
            append("User-Agent: PrintNest/1.0\r\n")
            append("Accept-Encoding: identity\r\n")
            append("Connection: close\r\n")
            if (contentType != null) {
                append("Content-Type: ").append(contentType).append("\r\n")
                append("Transfer-Encoding: chunked\r\n")
            }
            append("\r\n")
        }
        out.write(head.toByteArray(Charsets.ISO_8859_1))
    }

    /** Skips interim 1xx answers such as `100 Continue`. */
    private fun readFinalHead(input: InputStream): Pair<Int, Map<String, String>> {
        repeat(MAX_INTERIM) {
            val statusLine = readLine(input) ?: throw EOFException("The printer closed the connection without answering")
            val parts = statusLine.split(' ', limit = 3)
            if (!statusLine.startsWith("HTTP/") || parts.size < 2) throw IOException("Not an HTTP answer")
            val status = parts[1].toIntOrNull() ?: throw IOException("Not an HTTP answer")
            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: throw EOFException("The answer ended inside its headers")
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                if (headers.size > MAX_HEADERS) throw IOException("Too many headers")
            }
            if (status !in 100..199) return status to headers
        }
        throw IOException("Too many interim answers")
    }

    private fun copyBody(input: InputStream, status: Int, headers: Map<String, String>, sink: OutputStream, limit: Long) {
        if (status == 204 || status == 304) return
        when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true -> copyChunked(input, sink, limit)
            headers["content-length"] != null -> {
                val length = headers.getValue("content-length").toLongOrNull() ?: throw IOException("Bad Content-Length")
                if (length > limit) throw IOException("The answer is too large")
                copyExactly(input, sink, length)
            }
            else -> copyToEnd(input, sink, limit)
        }
    }

    private fun copyChunked(input: InputStream, sink: OutputStream, limit: Long) {
        var total = 0L
        while (true) {
            val line = readLine(input) ?: throw EOFException("The answer ended inside a chunk header")
            val size = line.substringBefore(';').trim().toLongOrNull(16) ?: throw IOException("Bad chunk size")
            if (size < 0) throw IOException("Bad chunk size")
            if (size == 0L) break
            total += size
            if (total > limit) throw IOException("The answer is too large")
            copyExactly(input, sink, size)
            readLine(input)
        }
        while (true) {
            val trailer = readLine(input) ?: return
            if (trailer.isEmpty()) return
        }
    }

    private fun copyExactly(input: InputStream, sink: OutputStream, length: Long) {
        val buffer = ByteArray(BUFFER)
        var left = length
        while (left > 0) {
            val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (read < 0) throw EOFException("The answer ended early")
            sink.write(buffer, 0, read)
            left -= read
        }
    }

    private fun copyToEnd(input: InputStream, sink: OutputStream, limit: Long) {
        val buffer = ByteArray(BUFFER)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            total += read
            if (total > limit) throw IOException("The answer is too large")
            sink.write(buffer, 0, read)
        }
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            when {
                c < 0 -> return if (line.isEmpty()) null else line.toString()
                c == '\n'.code -> return line.toString().trimEnd('\r')
                line.length > MAX_LINE -> throw IOException("Header line is too long")
                else -> line.append(c.toChar())
            }
        }
    }

    private companion object {
        const val BUFFER = 16 * 1024
        const val MAX_BODY = 8L * 1024 * 1024
        const val MAX_LINE = 16 * 1024
        const val MAX_HEADERS = 200
        const val MAX_INTERIM = 5
    }
}

/** HTTP chunked transfer coding with 16 KB chunks. */
internal class ChunkedOutputStream(out: OutputStream) : FilterOutputStream(out) {
    private val buffer = ByteArray(CHUNK)
    private var used = 0

    override fun write(b: Int) {
        if (used == buffer.size) flushChunk()
        buffer[used++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var offset = off
        var left = len
        while (left > 0) {
            if (used == buffer.size) flushChunk()
            val n = minOf(left, buffer.size - used)
            System.arraycopy(b, offset, buffer, used, n)
            used += n
            offset += n
            left -= n
        }
    }

    override fun flush() {
        flushChunk()
        out.flush()
    }

    fun finish() {
        flushChunk()
        out.write("0\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
    }

    private fun flushChunk() {
        if (used == 0) return
        out.write((used.toString(16) + "\r\n").toByteArray(Charsets.ISO_8859_1))
        out.write(buffer, 0, used)
        out.write(CRLF)
        used = 0
    }

    private companion object {
        const val CHUNK = 16 * 1024
        val CRLF = byteArrayOf(13, 10)
    }
}
