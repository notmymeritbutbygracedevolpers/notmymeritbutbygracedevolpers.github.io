package app.printnest.core.model

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

/** An open two-way byte connection to a printer: a socket, a Bluetooth channel or a USB pipe. */
interface ByteLink : Closeable {
    val input: InputStream
    val output: OutputStream

    /** Call after the last byte. Gives the printer time to take in what is still on its way before the link closes. */
    fun finish() = output.flush()
}

/** Opens a fresh [ByteLink]. Each HTTP request and each raw job uses its own link. */
fun interface LinkFactory {
    fun open(): ByteLink
}

class StreamLink(
    override val input: InputStream,
    override val output: OutputStream,
    private val onClose: () -> Unit = {},
) : ByteLink {
    override fun close() = onClose()
}
