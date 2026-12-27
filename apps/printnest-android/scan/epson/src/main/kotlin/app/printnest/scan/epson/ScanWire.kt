package app.printnest.scan.epson

import app.printnest.core.model.ByteLink
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

/** The line to the scanner half of an Epson all-in-one. A USB cable and a network carry the same words, packed differently. */
interface ScanWire : Closeable {
    /** Sends [data] and tells the scanner to answer with [answer] bytes. */
    fun send(data: ByteArray, answer: Int)

    /** Reads the answer to the last [send]. */
    fun receive(count: Int): ByteArray

    /** Reads [count] bytes that an answer has announced. */
    fun fetch(count: Int): ByteArray

    /** Throws away what is left of an earlier conversation, for example after the app was closed in the middle of a scan. */
    fun freshen() = Unit
}

/**
 * The version for a USB cable. The words go out as they are, and an answer is read until it is complete. [drain] throws
 * away what the scanner still wants to send.
 */
class CableWire(private val link: ByteLink, private val drain: () -> Unit = {}) : ScanWire {
    override fun send(data: ByteArray, answer: Int) {
        if (data.isEmpty()) return
        link.output.write(data)
        link.output.flush()
    }

    override fun receive(count: Int): ByteArray = fetch(count)

    override fun fetch(count: Int): ByteArray {
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            val n = link.input.read(out, done, count - done)
            if (n < 0) throw EOFException("The scanner ended the conversation")
            done += n
        }
        return out
    }

    override fun freshen() = drain()
    override fun close() = link.close()
}

/**
 * The network version, on port 1865. Every message is a packet with a small header, and the scanner confirms each one.
 * The numbers in the header are written with the largest part first.
 */
class NetworkWire(private val link: ByteLink) : ScanWire {
    private val input: InputStream = link.input
    private var rest = ByteArray(0)
    private var at = 0

    /** Waits for the greeting of the scanner and reserves it for this phone. */
    fun greet() {
        packet()
        write(RESERVE, byteArrayOf(0x01, 0xA0.toByte(), 0x04, 0, 0, 0x01, 0x2C))
        val answer = packet()
        if (answer.isEmpty() || answer[0] != ACK) throw EpsonScanException(EpsonScanException.Kind.BUSY)
    }

    override fun send(data: ByteArray, answer: Int) {
        val inner = ByteArray(INNER) + data
        number(inner, 0, data.size)
        number(inner, 4, answer)
        write(PASS_ON, inner)
        rest = ByteArray(0)
        at = 0
    }

    override fun receive(count: Int): ByteArray {
        if (at >= rest.size) {
            rest = packet()
            at = 0
        }
        if (rest.size - at < count) throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
        return rest.copyOfRange(at, at + count).also { at += count }
    }

    override fun fetch(count: Int): ByteArray {
        send(ByteArray(0), count)
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            val part = packet()
            if (part.isEmpty() || part.size > count - done) throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
            part.copyInto(out, done)
            done += part.size
        }
        return out
    }

    private fun write(kind: Int, body: ByteArray) {
        val head = ByteArray(HEADER)
        head[0] = 'I'.code.toByte()
        head[1] = 'S'.code.toByte()
        head[2] = (kind shr 8).toByte()
        head[3] = kind.toByte()
        head[5] = HEADER.toByte()
        number(head, 6, body.size)
        link.output.write(head + body)
        link.output.flush()
    }

    private fun packet(): ByteArray {
        val head = read(HEADER)
        if (head[0] != 'I'.code.toByte() || head[1] != 'S'.code.toByte()) throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
        val size = (6..9).fold(0L) { sum, i -> sum shl 8 or (head[i].toLong() and 0xFF) }
        if (size > LARGEST) throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
        return read(size.toInt())
    }

    private fun read(count: Int): ByteArray {
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            val n = input.read(out, done, count - done)
            if (n < 0) throw EOFException("The scanner ended the conversation")
            done += n
        }
        return out
    }

    private fun number(into: ByteArray, offset: Int, value: Int) {
        for (i in 0..3) into[offset + i] = (value ushr (24 - 8 * i)).toByte()
    }

    override fun close() {
        try {
            write(RELEASE, ByteArray(0))
        } catch (_: IOException) {
            // The line is dead already. The scanner frees itself after a while.
        } finally {
            link.close()
        }
    }

    companion object {
        const val PORT = 1865
        internal const val ACK: Byte = 0x06
        private const val HEADER = 12
        private const val INNER = 8
        private const val PASS_ON = 0x2000
        private const val RESERVE = 0x2100
        private const val RELEASE = 0x2101
        private const val LARGEST = 16L * 1024 * 1024
    }
}

class EpsonScanException(val kind: Kind, detail: String = "") : IOException("${kind.words}$detail") {
    enum class Kind(val words: String) {
        BUSY("The scanner is busy"),
        COVER_OPEN("The scanner lid or a cover is open"),
        JAMMED("Paper is stuck in the feeder"),
        NO_PAPER("There is no paper in the feeder"),
        CANCELLED("The scan was stopped"),
        REFUSED("The scanner refused these settings"),
        FAILED("The scanner reported a problem"),
        CONFUSED("The scanner sent an answer that does not make sense"),
        OLD("This scanner cannot send pictures in a format that PrintNest reads"),
    }
}
