package app.printnest.print.transport

import app.printnest.core.model.ByteLink
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException

/** The few USB operations of a print job. Android's USB host is behind it in the app, a pretend printer in the tests. */
interface UsbPort {
    /** False as soon as the cable is pulled out or the printer is switched off. */
    val attached: Boolean

    /** Starts to send the first [length] bytes of [block]. Blocks go out in the order in which they are queued. */
    fun queue(block: ByteArray, length: Int)

    /** How many bytes of the oldest queued block the printer has taken. Null while it still waits after [timeoutMs]. */
    fun finished(timeoutMs: Long): Int?

    /** Reads an answer into [buffer]. Returns 0 when there is none within [timeoutMs]. */
    fun receive(buffer: ByteArray, timeoutMs: Long): Int

    /** [clean] is false when a job was cut off, so the printer has to forget what it got so far. */
    fun close(clean: Boolean)
}

/**
 * A job on a USB cable. Several blocks are always on their way, so the printer never has to wait for the phone.
 *
 * A printer that is busy or out of paper takes no data for a while. The queued blocks then simply wait. No block is
 * given up and sent again, because nobody knows how much of it has arrived, and a gap in the data ruins the page.
 */
class UsbLink(private val port: UsbPort) : ByteLink {
    private val waiting = ArrayDeque<Int>()
    private var block = ByteArray(BLOCK)
    private var filled = 0
    private var broken = false
    @Volatile private var closed = false

    override val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()))

        override fun write(b: ByteArray, off: Int, len: Int) {
            var at = off
            while (at < off + len) {
                val n = minOf(BLOCK - filled, off + len - at)
                System.arraycopy(b, at, block, filled, n)
                filled += n
                at += n
                if (filled == BLOCK) submit()
            }
        }

        override fun flush() {
            submit()
            while (waiting.isNotEmpty()) settle()
        }
    }

    private fun submit() {
        if (filled == 0) return
        while (waiting.size >= IN_FLIGHT) settle()
        checkOpen()
        port.queue(block, filled)
        waiting.addLast(filled)
        filled = 0
    }

    /** Waits for the oldest block. This can take as long as the printer needs, for example until somebody adds paper. */
    private fun settle() {
        while (true) {
            checkOpen()
            val sent = port.finished(TICK_MS)
            if (sent == null) {
                if (!port.attached) lost()
                continue
            }
            if (sent < waiting.removeFirst()) lost()
            return
        }
    }

    private fun lost(): Nothing {
        broken = true
        throw PrintException(if (port.attached) PrintError.ConnectionLost else PrintError.UsbUnplugged)
    }

    private fun checkOpen() {
        if (closed) throw IOException("The job was cancelled")
    }

    override val input: InputStream = object : InputStream() {
        private val buffer = ByteArray(BLOCK)
        private var at = 0
        private var end = 0

        override fun read(): Int {
            val one = ByteArray(1)
            read(one, 0, 1)
            return one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (at == end) fill()
            val n = minOf(len, end - at)
            System.arraycopy(buffer, at, b, off, n)
            at += n
            return n
        }

        private fun fill() {
            var quiet = 0L
            while (true) {
                checkOpen()
                val read = port.receive(buffer, TICK_MS)
                if (read > 0) {
                    at = 0
                    end = read
                    return
                }
                if (!port.attached) lost()
                quiet += TICK_MS
                if (quiet >= ANSWER_MS) throw SocketTimeoutException("The USB printer did not answer")
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        port.close(clean = !broken && waiting.isEmpty() && filled == 0)
    }

    companion object {
        /** The largest block that every Android version can hand to the USB driver at once. */
        const val BLOCK = 16 * 1024
        const val IN_FLIGHT = 8
        private const val TICK_MS = 250L
        private const val ANSWER_MS = 45_000L
    }
}
