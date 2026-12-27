package app.printnest.scan.escl

import app.printnest.core.model.LinkFactory
import app.printnest.print.ipp.HttpOverLink
import app.printnest.print.ipp.HttpResponse
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.OutputStream
import java.io.StringReader
import java.net.URI
import java.net.URISyntaxException
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

enum class ScanSource(val wire: String, val label: String) { GLASS("Platen", "Glass"), FEEDER("Feeder", "Document feeder") }

enum class ScanColor(val wire: String, val label: String) {
    COLOR("RGB24", "Colour"),
    GREY("Grayscale8", "Grey"),
    BLACK("BlackAndWhite1", "Black and white"),
}

/** Limits for one scan source. Lengths are in 1/300 inch, the unit eSCL uses. */
data class SourceLimits(val maxWidth: Int, val maxHeight: Int, val resolutions: List<Int>, val colors: List<ScanColor>)

data class ScannerCapabilities(val version: String, val makeAndModel: String, val sources: Map<ScanSource, SourceLimits>)

enum class ScannerState { IDLE, BUSY, TESTING, STOPPED, UNKNOWN }

data class ScanRequest(
    val source: ScanSource,
    val color: ScanColor,
    val dpi: Int,
    val widthMm: Float,
    val heightMm: Float,
    val leftMm: Float = 0f,
    val topMm: Float = 0f,
    val format: String = "image/jpeg",
)

class EsclException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Driverless network scanning (eSCL, also called AirScan) over HTTP. */
class EsclClient(links: LinkFactory, hostHeader: String, resource: String = "eSCL") {
    private val http = HttpOverLink(links, hostHeader)
    private val root = resource.trim('/').ifEmpty { "eSCL" }

    fun capabilities(): ScannerCapabilities = parseCapabilities(ok(http.get("$root/ScannerCapabilities"), "read the scanner details").body)

    fun state(): ScannerState {
        val xml = parse(ok(http.get("$root/ScannerStatus"), "read the scanner status").body)
        return when (xml.find("State")?.textContent?.trim()) {
            "Idle" -> ScannerState.IDLE
            "Processing" -> ScannerState.BUSY
            "Testing" -> ScannerState.TESTING
            "Stopped", "Down" -> ScannerState.STOPPED
            else -> ScannerState.UNKNOWN
        }
    }

    /** Starts a scan and returns the job path on the scanner. */
    fun start(capabilities: ScannerCapabilities, request: ScanRequest): String {
        val body = settingsXml(capabilities, request)
        val response = http.post("$root/ScanJobs", "text/xml") { it.write(body.toByteArray(Charsets.UTF_8)) }
        if (response.status == 503) throw EsclException("The scanner is busy. Wait a moment and try again.")
        if (response.status == 409) throw EsclException("The scanner refused these settings. Check that paper is in the feeder.")
        ok(response, "start the scan", 201)
        val location = response.headers["location"] ?: throw EsclException("The scanner did not say where the scan is")
        return jobPath(location)
    }

    /**
     * Copies the next page to [sink]. Returns false when there are no more pages.
     * While the scanner is still warming up it answers 503, so the caller waits and asks again.
     */
    fun nextPage(job: String, sink: OutputStream): PageResult {
        val response = http.download("$job/NextDocument", sink)
        return when (response.status) {
            200 -> PageResult.PAGE
            404, 410 -> PageResult.DONE
            503 -> PageResult.WAIT
            else -> throw EsclException("The scanner stopped with status ${response.status}")
        }
    }

    fun cancel(job: String) {
        http.delete(job)
    }

    enum class PageResult { PAGE, WAIT, DONE }

    /** Some scanners return a full address, others a path. Only the path is used, so a wrong host name does no harm. */
    private fun jobPath(location: String): String = try {
        (URI(location).rawPath ?: location).trim('/')
    } catch (e: URISyntaxException) {
        throw EsclException("The scanner returned an address that cannot be used", e)
    }

    private fun ok(response: HttpResponse, action: String, vararg accepted: Int = intArrayOf(200)): HttpResponse {
        if (response.status !in accepted && response.status != 200) throw EsclException("Could not $action (status ${response.status})")
        return response
    }

    companion object {
        private const val UNITS_PER_MM = 300f / 25.4f

        fun parseCapabilities(xml: ByteArray): ScannerCapabilities {
            val root = parse(xml)
            val sources = LinkedHashMap<ScanSource, SourceLimits>()
            root.find("PlatenInputCaps")?.let { sources[ScanSource.GLASS] = limits(it) }
            (root.find("AdfSimplexInputCaps") ?: root.find("AdfDuplexInputCaps"))?.let { sources[ScanSource.FEEDER] = limits(it) }
            if (sources.isEmpty()) throw EsclException("The scanner did not describe any scan source")
            return ScannerCapabilities(root.find("Version")?.textContent?.trim() ?: "2.0", root.find("MakeAndModel")?.textContent?.trim().orEmpty(), sources)
        }

        private fun limits(e: Element): SourceLimits {
            fun number(name: String) = e.find(name)?.textContent?.trim()?.toIntOrNull()?.takeIf { it > 0 }
            val discrete = e.all("DiscreteResolution").mapNotNull { r -> r.find("XResolution")?.textContent?.trim()?.toIntOrNull()?.takeIf { it > 0 } }
            val range = e.find("XResolutionRange")
            val low = range?.find("Min")?.textContent?.trim()?.toIntOrNull()
            val high = range?.find("Max")?.textContent?.trim()?.toIntOrNull()
            val ranged = if (low != null && high != null) STANDARD_DPI.filter { it in low..high } else emptyList()
            val modes = e.all("ColorMode").map { it.textContent.trim() }.toSet()
            return SourceLimits(
                number("MaxWidth") ?: DEFAULT_WIDTH, number("MaxHeight") ?: DEFAULT_HEIGHT,
                (discrete + ranged).distinct().sorted().ifEmpty { listOf(300) },
                ScanColor.entries.filter { it.wire in modes }.ifEmpty { listOf(ScanColor.COLOR) },
            )
        }

        fun settingsXml(capabilities: ScannerCapabilities, request: ScanRequest): String {
            val limits = capabilities.sources[request.source] ?: throw EsclException("This scanner has no ${request.source.label.lowercase()}")
            val left = (request.leftMm * UNITS_PER_MM).toInt().coerceIn(0, limits.maxWidth - 1)
            val top = (request.topMm * UNITS_PER_MM).toInt().coerceIn(0, limits.maxHeight - 1)
            val width = (request.widthMm * UNITS_PER_MM).toInt().coerceIn(1, limits.maxWidth - left)
            val height = (request.heightMm * UNITS_PER_MM).toInt().coerceIn(1, limits.maxHeight - top)
            return """<?xml version="1.0" encoding="UTF-8"?>
<scan:ScanSettings xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03" xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">
<pwg:Version>${capabilities.version.filter { it.isDigit() || it == '.' }}</pwg:Version>
<pwg:ScanRegions><pwg:ScanRegion><pwg:Height>$height</pwg:Height><pwg:Width>$width</pwg:Width><pwg:XOffset>$left</pwg:XOffset><pwg:YOffset>$top</pwg:YOffset><pwg:ContentRegionUnits>escl:ThreeHundredthsOfInches</pwg:ContentRegionUnits></pwg:ScanRegion></pwg:ScanRegions>
<pwg:InputSource>${request.source.wire}</pwg:InputSource>
<scan:ColorMode>${request.color.wire}</scan:ColorMode>
<scan:XResolution>${request.dpi}</scan:XResolution><scan:YResolution>${request.dpi}</scan:YResolution>
<pwg:DocumentFormat>${request.format}</pwg:DocumentFormat><scan:DocumentFormatExt>${request.format}</scan:DocumentFormatExt>
</scan:ScanSettings>"""
        }

        private val STANDARD_DPI = listOf(75, 100, 150, 200, 300, 600)
        private const val DEFAULT_WIDTH = 2550
        private const val DEFAULT_HEIGHT = 3508

        private fun parse(bytes: ByteArray): Element {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            factory.isExpandEntityReferences = false
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: ParserConfigurationException) {
                // Android's parser has no such switch. The empty resolver still blocks external entities.
            }
            val builder = factory.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            builder.setErrorHandler(null)
            return try {
                builder.parse(ByteArrayInputStream(bytes)).documentElement
            } catch (e: SAXException) {
                throw EsclException("The scanner sent an answer that cannot be read", e)
            }
        }

        private fun Element.all(name: String): List<Element> {
            val out = ArrayList<Element>()
            fun walk(e: Element) {
                var node: Node? = e.firstChild
                while (node != null) {
                    if (node is Element) {
                        if ((node.localName ?: node.tagName) == name) out += node
                        walk(node)
                    }
                    node = node.nextSibling
                }
            }
            walk(this)
            return out
        }

        private fun Element.find(name: String): Element? = all(name).firstOrNull()
    }
}
