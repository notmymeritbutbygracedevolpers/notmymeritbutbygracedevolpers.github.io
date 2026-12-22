package app.printnest.print.service

import android.content.Context
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.CapabilitySource
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.LanguageDetector
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.model.Quality
import app.printnest.print.discovery.DiscoveryManager
import app.printnest.print.ipp.IppClient
import app.printnest.print.ipp.IppMapping
import app.printnest.print.ipp.IppOperation
import app.printnest.print.net.ErrorMapper
import app.printnest.print.net.IppSessions
import app.printnest.print.net.NetworkIdentifier
import app.printnest.print.net.NetworkScan
import app.printnest.print.net.SnmpClient
import app.printnest.print.net.TcpLinkFactory
import app.printnest.print.transport.BleLinkFactory
import app.printnest.print.transport.BluetoothLinkFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class ProbedPrinter(val endpoint: PrinterEndpoint, val capabilities: PrinterCapabilities, val certificate: String?)

/** Opens connections to any kind of printer and asks what it can do. */
@Singleton
class PrinterGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val discovery: DiscoveryManager,
    private val printers: PrinterRepository,
) {
    fun links(endpoint: PrinterEndpoint, pinned: String?, onCertificate: (String) -> Unit): LinkFactory = when (endpoint.type) {
        ConnectionType.IPP, ConnectionType.IPPS -> IppSessions.links(endpoint, pinned, onCertificate)
        ConnectionType.RAW_9100, ConnectionType.LPD -> TcpLinkFactory(endpoint.host, endpoint.port)
        ConnectionType.BLUETOOTH -> BluetoothLinkFactory(context, endpoint.address)
        ConnectionType.BLE -> BleLinkFactory(context, endpoint.address)
        ConnectionType.USB, ConnectionType.USB_IPP -> discovery.usb.links(endpoint)
        ConnectionType.WIFI_DIRECT -> throw PrintException(PrintError.PrinterUnreachable("the Wi-Fi Direct printer"))
    }

    /** Wi-Fi Direct printers get a normal network address once their group is joined. Others are returned unchanged. */
    suspend fun reachable(endpoint: PrinterEndpoint): PrinterEndpoint {
        if (endpoint.type == ConnectionType.USB || endpoint.type == ConnectionType.USB_IPP) {
            val device = discovery.usb.find(endpoint) ?: throw PrintException(PrintError.UsbUnplugged)
            if (!discovery.usb.requestPermission(device)) throw PrintException(PrintError.UsbPermissionDenied)
            return endpoint
        }
        if (endpoint.type != ConnectionType.WIFI_DIRECT) return endpoint
        val host = discovery.wifiDirect.connect(endpoint.address)
        return runInterruptible(Dispatchers.IO) { NetworkScan.findIpp(host, IPP_PORT) }?.first ?: PrinterEndpoint(ConnectionType.RAW_9100, host, RAW_PORT)
    }

    fun release(endpoint: PrinterEndpoint) {
        if (endpoint.type == ConnectionType.WIFI_DIRECT) discovery.wifiDirect.disconnect()
    }

    /** Asks a printer what it can do. Nothing is printed. Throws [PrintException] when it cannot be reached. */
    suspend fun probe(endpoint: PrinterEndpoint, pinned: String? = null, hint: DiscoveredPrinter? = null): ProbedPrinter {
        val live = reachable(endpoint)
        return try {
            guarded(live.displayAddress) {
                var certificate: String? = pinned
                val capabilities = if (live.isIpp) {
                    val client = IppSessions.client(live, links(live, pinned) { certificate = it })
                    IppMapping.capabilities(client.getPrinterAttributes())
                } else {
                    direct(live, hint)
                }
                ProbedPrinter(endpoint, capabilities, certificate)
            }
        } finally {
            release(endpoint)
        }
    }

    private fun direct(endpoint: PrinterEndpoint, hint: DiscoveredPrinter?): PrinterCapabilities = when (endpoint.type) {
        ConnectionType.RAW_9100, ConnectionType.LPD -> {
            TcpLinkFactory(endpoint.host, endpoint.port).open().close()
            val known = NetworkIdentifier.identify(SnmpClient(endpoint.host))
            val guess = known?.language ?: LanguageGuess.Unknown
            assumed(
                (guess as? LanguageGuess.Known)?.language ?: hint?.language, known?.makeAndModel?.ifBlank { null } ?: hint?.makeAndModel.orEmpty(),
                known?.color ?: hint?.color ?: false, (guess as? LanguageGuess.HostBased)?.name ?: hint?.hostBasedLanguage,
            )
        }
        ConnectionType.USB -> {
            val id = discovery.usb.find(endpoint)?.let { discovery.usb.deviceId(it) }
            val guess = id?.let { LanguageDetector.fromCommandSets(it.commandSets) } ?: LanguageGuess.Unknown
            val name = id?.makeAndModel ?: hint?.name.orEmpty()
            assumed((guess as? LanguageGuess.Known)?.language ?: LanguageDetector.guessThermalFromName(name), name, false, (guess as? LanguageGuess.HostBased)?.name)
        }
        else -> assumed(hint?.language ?: PageLanguage.ESC_POS, hint?.name.orEmpty(), false, null)
    }

    suspend fun status(printer: Printer): PrinterStatus = try {
        guarded(printer.endpoint.displayAddress) {
            when {
                printer.endpoint.isIpp -> IppMapping.status(client(printer, links(printer)).getPrinterAttributes(STATUS_ATTRIBUTES))
                printer.endpoint.type == ConnectionType.RAW_9100 || printer.endpoint.type == ConnectionType.LPD -> {
                    TcpLinkFactory(printer.endpoint.host, printer.endpoint.port).open().close()
                    NetworkIdentifier.identify(SnmpClient(printer.endpoint.host))?.let { it.status.copy(supplies = it.supplies) } ?: PrinterStatus(PrinterState.UNKNOWN)
                }
                printer.endpoint.type == ConnectionType.USB ->
                    PrinterStatus(if (discovery.usb.find(printer.endpoint) != null) PrinterState.READY else PrinterState.OFFLINE)
                else -> PrinterStatus(PrinterState.UNKNOWN)
            }
        }
    } catch (e: PrintException) {
        PrinterStatus(PrinterState.OFFLINE, message = e.error.message)
    }

    fun client(printer: Printer, links: LinkFactory): IppClient = IppSessions.client(printer.endpoint, links)

    fun links(printer: Printer): LinkFactory = links(printer.endpoint, printer.pinnedCertificate) {}

    fun canIdentify(printer: Printer): Boolean = printer.endpoint.isIpp && IppOperation.IDENTIFY_PRINTER in printer.capabilities.operations

    suspend fun identify(printer: Printer) = guarded(printer.endpoint.displayAddress) { client(printer, links(printer)).identify() }

    /** Reads the capabilities again and stores them. */
    suspend fun refresh(printer: Printer): Printer {
        if (!printer.endpoint.isIpp) return printer
        val probed = probe(printer.endpoint, printer.pinnedCertificate)
        printers.setCapabilities(printer.id, probed.capabilities)
        if (printer.pinnedCertificate == null && probed.certificate != null) printers.setCertificate(printer.id, probed.certificate)
        return printer.copy(capabilities = probed.capabilities, pinnedCertificate = probed.certificate)
    }

    private suspend fun <T> guarded(address: String, block: () -> T): T = runInterruptible(Dispatchers.IO) {
        try {
            block()
        } catch (e: IOException) {
            throw PrintException(ErrorMapper.map(e, address), e)
        }
    }

    companion object {
        private const val IPP_PORT = 631
        private const val RAW_PORT = 9100
        private val STATUS_ATTRIBUTES = listOf("printer-state", "printer-state-reasons", "printer-state-message", "marker-names", "marker-levels", "marker-colors")

        /** Sensible values for printers that cannot describe themselves. The language must still be known before anything is sent. */
        fun assumed(language: PageLanguage?, model: String, color: Boolean, hostBased: String?): PrinterCapabilities {
            val thermal = language == PageLanguage.ESC_POS || language == PageLanguage.TSPL || language == PageLanguage.ZPL
            return PrinterCapabilities(
                source = CapabilitySource.ASSUMED, makeAndModel = model,
                papers = when (language) { PageLanguage.ESC_POS -> Papers.rolls; PageLanguage.TSPL, PageLanguage.ZPL -> Papers.labels; else -> COMMON_PAPERS },
                color = color && !thermal, duplex = false, maxCopies = 99, resolutionsDpi = if (thermal) listOf(203) else listOf(300, 600),
                qualities = if (thermal) listOf(Quality.NORMAL) else listOf(Quality.NORMAL, Quality.HIGH), language = language,
                headDots = if (thermal) DEFAULT_HEAD else 0, hostBasedLanguage = hostBased,
            )
        }

        private const val DEFAULT_HEAD = 384
        private val COMMON_PAPERS = listOf(Papers.A4, Papers.LETTER, Papers.LEGAL, Papers.A5, Papers.EXECUTIVE, Papers.B5_JIS, Papers.ENV_DL, Papers.ENV_10)
    }
}
