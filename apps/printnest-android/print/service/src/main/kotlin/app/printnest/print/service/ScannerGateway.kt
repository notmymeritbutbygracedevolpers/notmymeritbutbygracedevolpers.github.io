package app.printnest.print.service

import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Printer
import app.printnest.core.model.shielded
import app.printnest.print.discovery.DiscoveryManager
import app.printnest.print.net.ErrorMapper
import app.printnest.print.net.LinkRegistry
import app.printnest.print.net.TcpLinkFactory
import app.printnest.print.net.TlsLinkFactory
import app.printnest.scan.epson.EpsonScanException
import app.printnest.scan.epson.EpsonScanJob
import app.printnest.scan.epson.EpsonScanner
import app.printnest.scan.epson.JpegHead
import app.printnest.scan.epson.NetworkWire
import app.printnest.scan.epson.ScanArea
import app.printnest.scan.epson.ScanTone
import app.printnest.scan.epson.ScanWire
import app.printnest.scan.escl.EsclClient
import app.printnest.scan.escl.EsclException
import app.printnest.scan.escl.ScanColor
import app.printnest.scan.escl.ScanRequest
import app.printnest.scan.escl.ScanSource
import app.printnest.scan.escl.ScannerCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** The way to a scanner. [CABLE] and [EPSON] use Epson's own language, [AIRSCAN] is the driverless one. */
enum class ScannerWay { CABLE, AIRSCAN, EPSON }

/** A scanner that can be opened. [address] is a web address for [ScannerWay.AIRSCAN] and a host for [ScannerWay.EPSON]. */
data class ScannerChoice(val name: String, val way: ScannerWay, val address: String = "") {
    val key: String get() = "$way|$address"
}

/** What a scanner can do, whatever language it speaks. */
data class GlassDetails(val name: String, val widthMm: Float, val heightMm: Float, val resolutions: List<Int>, val color: Boolean, val feeder: Boolean)

/** [clean] makes paper white and letters black while the scanner is reading. */
data class GlassJob(val dpi: Int, val color: Boolean, val area: ScanArea, val clean: Boolean = false, val feeder: Boolean = false)

/** An open scanner. The calls block, so they belong on a background thread. */
interface GlassScanner : Closeable {
    val details: GlassDetails

    /** Scans one sheet from the glass, or everything in the feeder. [next] gives the file for a page, [onData] hears how much of it is there. */
    fun scan(job: GlassJob, next: () -> File, onData: (File, Long) -> Unit, stopped: () -> Boolean): List<File>
}

/** Finds and opens scanners on the cable and on the network. */
@Singleton
class ScannerGateway @Inject constructor(private val discovery: DiscoveryManager, private val printers: PrinterRepository) {
    /** Fingerprints seen since the app was started, so that a scanner cannot change its identity halfway. */
    private val certificates = ConcurrentHashMap<String, String>()

    /** The scanner on the cable first, then the scanners of the saved printers. */
    val known: Flow<List<ScannerChoice>> = combine(discovery.usb.changes().onStart { emit(Unit) }, discovery.usb.on, printers.printers) { _, _, saved -> listOfNotNull(cable()) + saved.mapNotNull { network(it) } }.distinctUntilChanged()

    fun cable(): ScannerChoice? = discovery.usb.scanner()?.let { ScannerChoice(discovery.usb.name(it), ScannerWay.CABLE) }

    /** Everything that answers on the Wi-Fi network right now. */
    fun search(): Flow<List<ScannerChoice>> = discovery.printers(bluetooth = false).map { found ->
        found.mapNotNull { p -> choice(p.name, p.makeAndModel, p.scannerUrl, p.endpoints.firstOrNull { it.host.isNotBlank() }?.host.orEmpty()) }.distinctBy { it.key }
    }

    private fun network(p: Printer): ScannerChoice? {
        val host = if (p.endpoint.type in NETWORK) p.endpoint.host else ""
        return choice(p.displayName, p.capabilities.makeAndModel.ifBlank { p.name }, p.scannerUrl, host)
    }

    private fun choice(name: String, model: String, url: String?, host: String): ScannerChoice? = when {
        !url.isNullOrBlank() -> ScannerChoice(name, ScannerWay.AIRSCAN, url)
        host.isNotBlank() && ("epson" in model.lowercase() || "epson" in name.lowercase()) -> ScannerChoice(name, ScannerWay.EPSON, host)
        else -> null
    }

    /** Connects to a scanner and asks what it can do. Throws [PrintException]. */
    suspend fun open(choice: ScannerChoice): GlassScanner {
        if (choice.way == ScannerWay.CABLE) {
            val device = discovery.usb.scanner() ?: throw PrintException(if (discovery.usb.on.value) PrintError.UsbUnplugged else PrintError.UsbSwitchedOff)
            if (!discovery.usb.requestPermission(device)) throw PrintException(PrintError.UsbPermissionDenied)
            return talking(choice) { epson(discovery.usb.scanWire(device), choice) }
        }
        return talking(choice) {
            if (choice.way == ScannerWay.AIRSCAN) AirScanner(choice, ::certified) else epson(NetworkWire(TcpLinkFactory(choice.address, NetworkWire.PORT).open()).also { it.greet() }, choice)
        }
    }

    private fun certified(url: String, host: String, port: Int): LinkFactory = TlsLinkFactory(host, port, certificates[url]) { certificates[url] = it }

    private fun epson(wire: ScanWire, choice: ScannerChoice): GlassScanner {
        val scanner = EpsonScanner(wire)
        try {
            return EpsonGlass(scanner, choice)
        } catch (e: IOException) {
            scanner.close()
            throw e
        } catch (e: PrintException) {
            scanner.close()
            throw e
        }
    }

    /** Runs [block] on a background thread and turns every failure into one that can be shown. */
    suspend fun <T> talking(choice: ScannerChoice, block: () -> T): T = withContext(Dispatchers.IO) {
        try {
            shielded({ IOException("The scanner sent an answer that PrintNest does not understand", it) }, block)
        } catch (e: IOException) {
            throw PrintException(explain(e, choice.name.ifBlank { "the scanner" }), e)
        }
    }

    private fun explain(e: IOException, name: String): PrintError = when ((e as? EpsonScanException)?.kind) {
        null -> if (e is EsclException) PrintError.ScannerProblem(e.message.orEmpty(), "Wait until the printer is quiet, then scan again.") else ErrorMapper.map(e, name)
        EpsonScanException.Kind.BUSY -> PrintError.ScannerProblem("The scanner is busy.", "Wait until the printer is quiet, then scan again. If it stays busy, switch it off and on.")
        EpsonScanException.Kind.COVER_OPEN -> PrintError.ScannerProblem("A cover of the printer is open.", "Close it and scan again.")
        EpsonScanException.Kind.JAMMED -> PrintError.ScannerProblem("Paper is stuck in the feeder.", "Take it out and scan again.")
        EpsonScanException.Kind.NO_PAPER -> PrintError.ScannerProblem("There is no paper in the feeder.", "Put the paper in and scan again.")
        EpsonScanException.Kind.REFUSED -> PrintError.ScannerProblem("The scanner did not accept these settings.", "Choose another sharpness or scan the whole glass.")
        EpsonScanException.Kind.CANCELLED -> PrintError.ScannerProblem("The scan was stopped.", "Scan again when you are ready.")
        EpsonScanException.Kind.OLD -> PrintError.ScannerProblem("This scanner cannot send pictures in a format that PrintNest reads.", "Use the camera instead. It makes clean pages too.")
        EpsonScanException.Kind.FAILED, EpsonScanException.Kind.CONFUSED -> PrintError.ScannerProblem("${e.message}.", "Switch the printer off and on again, wait until it is quiet, and scan once more.")
    }

    private companion object {
        val NETWORK = setOf(ConnectionType.IPP, ConnectionType.IPPS, ConnectionType.RAW_9100, ConnectionType.LPD)
    }
}

/** Counts what goes through, for the progress on the screen. */
private class Counted(private val file: File, private val onData: (File, Long) -> Unit) : FilterOutputStream(file.outputStream()) {
    private var total = 0L

    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
        total += len
        onData(file, total)
    }
}

private class EpsonGlass(private val scanner: EpsonScanner, choice: ScannerChoice) : GlassScanner {
    private val told = scanner.open()
    override val details = GlassDetails(choice.name.ifBlank { told.model }, told.widthMm, told.heightMm, told.resolutions, told.color, feeder = false)

    override fun scan(job: GlassJob, next: () -> File, onData: (File, Long) -> Unit, stopped: () -> Boolean): List<File> {
        val file = next()
        val size = Counted(file, onData).use { sink ->
            scanner.scan(told, EpsonScanJob(told.nearest(job.dpi), job.color && told.color, job.area, if (job.clean) ScanTone.DOCUMENT else ScanTone.NATURAL), sink, stopped = stopped)
        }
        JpegHead.correct(file, size.height)
        return listOf(file)
    }

    override fun close() = scanner.close()
}

private class AirScanner(choice: ScannerChoice, secure: (String, String, Int) -> LinkFactory) : GlassScanner {
    private val registry = LinkRegistry()
    private val client: EsclClient
    private val abilities: ScannerCapabilities
    override val details: GlassDetails

    init {
        val uri = URI(choice.address)
        val tls = uri.scheme == "https"
        val port = if (uri.port > 0) uri.port else if (tls) 443 else 80
        client = EsclClient(registry.track(if (tls) secure(choice.address, uri.host, port) else TcpLinkFactory(uri.host, port)), "${uri.host}:$port", uri.path.ifBlank { "eSCL" })
        abilities = client.capabilities()
        val glass = abilities.sources[ScanSource.GLASS] ?: abilities.sources.values.first()
        details = GlassDetails(
            choice.name.ifBlank { abilities.makeAndModel }, glass.maxWidth * MM_PER_UNIT, glass.maxHeight * MM_PER_UNIT, glass.resolutions, ScanColor.COLOR in glass.colors, ScanSource.FEEDER in abilities.sources,
        )
    }

    override fun scan(job: GlassJob, next: () -> File, onData: (File, Long) -> Unit, stopped: () -> Boolean): List<File> {
        val source = if (job.feeder && ScanSource.FEEDER in abilities.sources || ScanSource.GLASS !in abilities.sources) ScanSource.FEEDER else ScanSource.GLASS
        val limits = abilities.sources.getValue(source)
        val color = (if (job.color) ScanColor.COLOR else ScanColor.GREY).takeIf { it in limits.colors } ?: limits.colors.first()
        val dpi = limits.resolutions.filter { it <= job.dpi }.maxOrNull() ?: limits.resolutions.min()
        val work = client.start(abilities, ScanRequest(source, color, dpi, job.area.widthMm, job.area.heightMm, job.area.leftMm, job.area.topMm))
        val files = ArrayList<File>()
        var waits = 0
        while (waits < MAX_WAITS) {
            if (stopped()) {
                client.cancel(work)
                throw EpsonScanException(EpsonScanException.Kind.CANCELLED)
            }
            val file = next()
            when (Counted(file, onData).use { client.nextPage(work, it) }) {
                EsclClient.PageResult.PAGE -> {
                    files += file
                    waits = 0
                    if (source == ScanSource.GLASS) return files
                }
                EsclClient.PageResult.WAIT -> {
                    waits++
                    Thread.sleep(WAIT_MS)
                }
                EsclClient.PageResult.DONE -> break
            }
        }
        if (files.isEmpty()) throw EpsonScanException(EpsonScanException.Kind.FAILED, " (it finished without sending a page)")
        return files
    }

    override fun close() = registry.close()

    private companion object {
        const val MM_PER_UNIT = 25.4f / 300
        const val WAIT_MS = 700L
        const val MAX_WAITS = 130
    }
}
