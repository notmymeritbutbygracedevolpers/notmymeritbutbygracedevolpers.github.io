package app.printnest.print.net

import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.PrinterEndpoint
import app.printnest.print.ipp.IppMapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

sealed interface ScanEvent {
    data class Progress(val done: Int, val total: Int) : ScanEvent
    data class Found(val printer: DiscoveredPrinter) : ScanEvent
}

/** Looks at every address on the local network. Used when automatic discovery is blocked by the router. */
class NetworkScan(private val connectTimeoutMs: Int = 450, private val ports: Ports = Ports()) {
    data class Ports(val ipp: Int = 631, val raw: Int = 9100, val lpd: Int = 515, val snmp: Int = 161)

    fun scan(hosts: List<String>): Flow<ScanEvent> = channelFlow {
        val gate = Semaphore(PARALLEL)
        val done = AtomicInteger()
        for (host in hosts) {
            launch {
                gate.withPermit {
                    ensureActive()
                    probe(host)?.let { send(ScanEvent.Found(it)) }
                    send(ScanEvent.Progress(done.incrementAndGet(), hosts.size))
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun probe(host: String): DiscoveredPrinter? = coroutineScope {
        val (ipp, raw, lpd) = listOf(ports.ipp, ports.raw, ports.lpd).map { async(Dispatchers.IO) { isOpen(host, it) } }.awaitAll()
        if (!ipp && !raw && !lpd) return@coroutineScope null
        val viaIpp = if (ipp) withContext(Dispatchers.IO) { findIpp(host, ports.ipp) } else null
        val known = if (viaIpp == null) runInterruptible(Dispatchers.IO) { NetworkIdentifier.identify(SnmpClient(host, ports.snmp)) } else null
        val endpoints = listOfNotNull(
            viaIpp?.first,
            if (raw) PrinterEndpoint(ConnectionType.RAW_9100, host, ports.raw) else null,
            if (lpd) PrinterEndpoint(ConnectionType.LPD, host, ports.lpd, "lp") else null,
        )
        if (endpoints.isEmpty()) return@coroutineScope null
        val name = viaIpp?.second ?: known?.makeAndModel.orEmpty()
        DiscoveredPrinter(
            name = name.ifBlank { host }, makeAndModel = name, endpoints = endpoints, color = known?.color,
            language = (known?.language as? LanguageGuess.Known)?.language,
            hostBasedLanguage = (known?.language as? LanguageGuess.HostBased)?.name,
        )
    }

    private fun isOpen(host: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(host, port), connectTimeoutMs) }
        true
    } catch (_: IOException) {
        false
    }

    companion object {
        private const val PARALLEL = 40

        /** Asks the usual IPP paths until one answers. Returns the endpoint and the model name. */
        fun findIpp(host: String, port: Int): Pair<PrinterEndpoint, String>? {
            for (path in IppSessions.COMMON_PATHS) {
                val endpoint = PrinterEndpoint(ConnectionType.IPP, host, port, path)
                try {
                    val attributes = IppSessions.client(endpoint, TcpLinkFactory(host, port, 2_000, 5_000)).getPrinterAttributes()
                    if (attributes.attributes.isNotEmpty()) return endpoint to IppMapping.capabilities(attributes).makeAndModel
                } catch (_: IOException) {
                    // This path is not the printer's. The next one is tried.
                }
            }
            return null
        }

        /** Every host address in the /24 around [ip], nearest first, without [ip] itself. */
        fun neighbours(ip: String): List<String> {
            val parts = ip.split('.')
            val own = parts.getOrNull(3)?.toIntOrNull()
            if (parts.size != 4 || own == null) return emptyList()
            val prefix = parts.take(3).joinToString(".")
            return (1..254).filter { it != own }.sortedBy { kotlin.math.abs(it - own) }.map { "$prefix.$it" }
        }
    }
}
