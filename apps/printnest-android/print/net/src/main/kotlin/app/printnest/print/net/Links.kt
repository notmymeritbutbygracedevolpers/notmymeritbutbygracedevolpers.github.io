package app.printnest.print.net

import app.printnest.core.model.ByteLink
import app.printnest.core.model.LinkFactory
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.IdentityHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** A plain TCP connection. */
class TcpLinkFactory(
    private val host: String,
    private val port: Int,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) : LinkFactory {
    override fun open(): ByteLink = SocketLink(connect(host, port, connectTimeoutMs, readTimeoutMs))

    companion object {
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 45_000

        internal fun connect(host: String, port: Int, connectTimeoutMs: Int, readTimeoutMs: Int): Socket {
            val socket = Socket()
            try {
                socket.tcpNoDelay = true
                socket.soTimeout = readTimeoutMs
                socket.connect(InetSocketAddress(host.trim('[', ']'), port), connectTimeoutMs)
                return socket
            } catch (e: IOException) {
                socket.close()
                throw e
            }
        }
    }
}

internal class SocketLink(private val socket: Socket) : ByteLink {
    override val input: InputStream = socket.getInputStream()
    override val output: OutputStream = socket.getOutputStream()

    /**
     * Ends our side first and then reads until the printer ends its side. Closing at once while a
     * status message is waiting would reset the connection and could lose the end of the job.
     */
    override fun finish() {
        output.flush()
        if (socket is SSLSocket) return
        socket.shutdownOutput()
        try {
            socket.soTimeout = FINISH_TIMEOUT_MS
            val scrap = ByteArray(1024)
            var reads = 0
            while (input.read(scrap) >= 0 && reads < MAX_SCRAP_READS) reads++
        } catch (_: IOException) {
            // Everything has been handed over by now. Some printers keep the line open until the wait ends,
            // and others drop it without a goodbye. Neither says anything about the job.
        }
    }

    override fun close() = socket.close()

    private companion object {
        const val FINISH_TIMEOUT_MS = 3_000
        const val MAX_SCRAP_READS = 64
    }
}

/** The certificate is not the one that was accepted for this printer. */
class CertificateChangedException(val expected: String, val actual: String) : IOException("The printer's certificate has changed")

/**
 * TLS with trust on first use. Printers sign their own certificates, so the first fingerprint is
 * handed to [onFirstUse] to be saved, and every later connection must show the same one.
 * This applies to one printer only. It never changes what the rest of the app trusts.
 */
class TlsLinkFactory(
    private val host: String,
    private val port: Int,
    private val pinned: String?,
    private val onFirstUse: (String) -> Unit,
) : LinkFactory {

    override fun open(): ByteLink {
        val pin = PinningTrustManager(pinned)
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf(pin), null)
        val plain = TcpLinkFactory.connect(host, port, TcpLinkFactory.CONNECT_TIMEOUT_MS, TcpLinkFactory.READ_TIMEOUT_MS)
        try {
            val socket = context.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            socket.startHandshake()
            val seen = pin.seen ?: throw IOException("The printer did not show a certificate")
            if (pinned == null) onFirstUse(seen)
            return SocketLink(socket)
        } catch (e: IOException) {
            plain.close()
            val seen = pin.seen
            if (pinned != null && seen != null && seen != pinned) throw CertificateChangedException(pinned, seen).apply { initCause(e) }
            throw e
        }
    }

    private class PinningTrustManager(private val pinned: String?) : X509TrustManager {
        var seen: String? = null
            private set

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            val leaf = chain.firstOrNull() ?: throw CertificateException("No certificate")
            val actual = fingerprint(leaf)
            seen = actual
            if (pinned != null && pinned != actual) throw CertificateException("The certificate is not the saved one")
        }

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            throw CertificateException("Client certificates are not used")

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        fun fingerprint(certificate: X509Certificate): String =
            MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString(":") { "%02X".format(it) }
    }
}

/** Remembers every open link so that cancelling a job can close them and end any blocked read or write. */
class LinkRegistry : Closeable {
    private val open: MutableSet<ByteLink> = Collections.synchronizedSet(Collections.newSetFromMap(IdentityHashMap()))

    @Volatile private var closed = false

    fun track(factory: LinkFactory): LinkFactory = LinkFactory {
        if (closed) throw IOException("The job was cancelled")
        val link = factory.open()
        val tracked = object : ByteLink by link {
            override fun close() {
                open.remove(this)
                link.close()
            }
        }
        open += tracked
        if (closed) {
            tracked.close()
            throw IOException("The job was cancelled")
        }
        tracked
    }

    override fun close() {
        closed = true
        val links = synchronized(open) { open.toList() }
        for (link in links) {
            try {
                link.close()
            } catch (_: IOException) {
                // The link is being thrown away, so a failure to close it politely changes nothing.
            }
        }
    }
}
