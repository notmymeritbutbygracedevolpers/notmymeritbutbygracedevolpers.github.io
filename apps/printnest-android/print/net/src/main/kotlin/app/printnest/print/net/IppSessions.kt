package app.printnest.print.net

import app.printnest.core.model.ConnectionType
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.isStorageFull
import app.printnest.print.ipp.HttpStatusException
import app.printnest.print.ipp.IppClient
import app.printnest.print.ipp.IppFormatException
import app.printnest.print.ipp.IppStatus
import app.printnest.print.ipp.IppStatusException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

object IppSessions {
    /** Paths tried when a printer is added by address only. */
    val COMMON_PATHS: List<String> = listOf("ipp/print", "ipp", "ipp/printer", "printers/ippprint", "")

    fun links(endpoint: PrinterEndpoint, pinned: String?, onFirstUse: (String) -> Unit): LinkFactory = when (endpoint.type) {
        ConnectionType.IPPS -> TlsLinkFactory(endpoint.host, endpoint.port, pinned, onFirstUse)
        else -> TcpLinkFactory(endpoint.host, endpoint.port)
    }

    fun client(endpoint: PrinterEndpoint, links: LinkFactory): IppClient {
        val path = endpoint.path.trimStart('/')
        if (endpoint.type == ConnectionType.USB_IPP) return IppClient(links, "ipp://localhost/$path", path, "localhost")
        val scheme = if (endpoint.type == ConnectionType.IPPS) "ipps" else "ipp"
        val authority = "${endpoint.hostForUri()}:${endpoint.port}"
        return IppClient(links, "$scheme://$authority/$path", path, authority)
    }
}

/** Turns low-level failures into the plain-language errors shown on screen. */
object ErrorMapper {
    fun map(error: Throwable, address: String): PrintError = when {
        error is PrintException -> error.error
        // Large jobs are prepared in a file first.
        error.isStorageFull -> PrintError.StorageFull
        else -> connection(error, address)
    }

    private fun connection(error: Throwable, address: String): PrintError = when (error) {
        is CertificateChangedException -> PrintError.CertificateChanged
        is IppStatusException -> ipp(error)
        is HttpStatusException -> PrintError.PrinterRejectedJob(error.message.orEmpty())
        is IppFormatException -> PrintError.PrinterRejectedJob("The device answered, but not like a printer.")
        is SocketTimeoutException -> if (error.message?.contains("connect", ignoreCase = true) == true) PrintError.PrinterUnreachable(address) else PrintError.Timeout
        is UnknownHostException, is NoRouteToHostException -> PrintError.PrinterUnreachable(address)
        is ConnectException -> if (error.message?.contains("refused", ignoreCase = true) == true) PrintError.ConnectionRefused(address) else PrintError.PrinterUnreachable(address)
        is SSLException -> PrintError.PrinterRejectedJob("A secure connection could not be made.")
        is SocketException -> PrintError.ConnectionLost
        is OutOfMemoryError -> PrintError.NotEnoughMemory
        is IOException -> PrintError.Unexpected(error.message.orEmpty())
        else -> PrintError.Unexpected(error.message ?: error.javaClass.simpleName)
    }

    private fun ipp(error: IppStatusException): PrintError = when (error.status) {
        IppStatus.CLIENT_ERROR_DOCUMENT_FORMAT -> PrintError.NoSharedFormat(emptyList())
        else -> PrintError.PrinterRejectedJob(error.message.orEmpty())
    }
}
