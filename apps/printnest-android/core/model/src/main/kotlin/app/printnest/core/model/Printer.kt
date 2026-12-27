package app.printnest.core.model

/** The page description language a printer understands when it is fed directly, without IPP. */
enum class PageLanguage(val label: String) {
    PCL("PCL 5"),
    POSTSCRIPT("PostScript"),
    PDF_DIRECT("PDF direct"),
    ESCPR("Epson inkjet"),
    ESC_POS("ESC/POS receipt"),
    TSPL("TSPL label"),
    ZPL("ZPL label"),
}

enum class ConnectionType(val label: String) {
    IPP("Wi-Fi or network (IPP)"),
    IPPS("Wi-Fi or network (secure IPP)"),
    RAW_9100("Network port 9100"),
    LPD("Network LPD"),
    BLUETOOTH("Bluetooth"),
    BLE("Bluetooth LE"),
    USB("USB cable"),
    USB_IPP("USB cable (IPP over USB)"),
    WIFI_DIRECT("Wi-Fi Direct"),
}

/** Where a printer lives. Only the fields that its [ConnectionType] needs are filled in. */
data class PrinterEndpoint(
    val type: ConnectionType,
    val host: String = "",
    val port: Int = 0,
    /** IPP resource path without the leading slash, or the LPD queue name. */
    val path: String = "",
    /** Bluetooth MAC address or Wi-Fi Direct device address. */
    val address: String = "",
    val usbVendorId: Int = 0,
    val usbProductId: Int = 0,
    val usbSerial: String = "",
) {
    /** Stable key used to spot the same endpoint twice. */
    val key: String
        get() = when (type) {
            ConnectionType.BLUETOOTH, ConnectionType.BLE, ConnectionType.WIFI_DIRECT -> "$type|${address.uppercase()}"
            ConnectionType.USB, ConnectionType.USB_IPP -> "USB|$usbVendorId|$usbProductId|$usbSerial"
            else -> "$type|${host.lowercase()}|$port|${path.trim('/')}"
        }

    val displayAddress: String
        get() = when (type) {
            ConnectionType.IPP, ConnectionType.IPPS -> {
                val scheme = if (type == ConnectionType.IPPS) "ipps" else "ipp"
                "$scheme://${hostForUri()}:$port/${path.trimStart('/')}"
            }
            ConnectionType.RAW_9100 -> "${hostForUri()}:$port"
            ConnectionType.LPD -> "lpd://${hostForUri()}:$port/${path.ifBlank { "lp" }}"
            ConnectionType.BLUETOOTH, ConnectionType.BLE, ConnectionType.WIFI_DIRECT -> address
            ConnectionType.USB, ConnectionType.USB_IPP -> "USB ${hex(usbVendorId)}:${hex(usbProductId)}"
        }

    /** IPv6 literals need square brackets inside a URI. */
    fun hostForUri(): String = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

    val isIpp: Boolean get() = type == ConnectionType.IPP || type == ConnectionType.IPPS || type == ConnectionType.USB_IPP

    private fun hex(value: Int): String = value.toString(16).padStart(4, '0')
}

enum class CapabilitySource { REPORTED, ASSUMED }

data class PrinterCapabilities(
    val source: CapabilitySource = CapabilitySource.ASSUMED,
    val makeAndModel: String = "",
    /** MIME types the printer lists. Empty for printers that are not IPP. */
    val formats: List<String> = emptyList(),
    val papers: List<PaperSize> = emptyList(),
    /** PWG names of papers that can print to the edge. */
    val borderlessPapers: Set<String> = emptySet(),
    val color: Boolean = false,
    val duplex: Boolean = false,
    val maxCopies: Int = 1,
    val resolutionsDpi: List<Int> = emptyList(),
    val qualities: List<Quality> = listOf(Quality.NORMAL),
    val trays: List<String> = emptyList(),
    val mediaTypes: List<String> = emptyList(),
    val pageRanges: Boolean = false,
    val urf: List<String> = emptyList(),
    val pwgResolutions: List<Int> = emptyList(),
    val pwgTypes: List<String> = emptyList(),
    val pwgSheetBack: String = "normal",
    val operations: Set<Int> = emptySet(),
    val language: PageLanguage? = null,
    /** Printable dots across, for receipt and label printers. */
    val headDots: Int = 0,
    val cutsPaper: Boolean = false,
    /** White edge that the printer cannot reach, in millimetres. Zero when nobody knows. */
    val edgeMm: Float = 0f,
    /** Set when the printer only accepts a private vendor language. */
    val hostBasedLanguage: String? = null,
) {
    val isThermal: Boolean
        get() = language == PageLanguage.ESC_POS || language == PageLanguage.TSPL || language == PageLanguage.ZPL

    fun supportsFormat(mime: String): Boolean = formats.any { it.equals(mime, ignoreCase = true) }
}

data class Printer(
    val id: String,
    val name: String,
    val nickname: String = "",
    val endpoint: PrinterEndpoint,
    val capabilities: PrinterCapabilities = PrinterCapabilities(),
    val isDefault: Boolean = false,
    val lastSettings: PrintSettings? = null,
    /** SHA-256 of the certificate accepted the first time this printer was used over TLS. */
    val pinnedCertificate: String? = null,
    val location: String = "",
    val scannerUrl: String? = null,
) {
    val displayName: String get() = nickname.ifBlank { name.ifBlank { endpoint.displayAddress } }

    /** The line below the name: the model, unless that is the name already, and the connection. */
    val details: String get() = listOf(capabilities.makeAndModel.takeIf { !it.equals(displayName, ignoreCase = true) }.orEmpty(), endpoint.type.label).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
}

/** A printer seen on the network or a cable but not saved yet. */
data class DiscoveredPrinter(
    val name: String,
    val makeAndModel: String,
    val endpoints: List<PrinterEndpoint>,
    val location: String = "",
    val uuid: String = "",
    val color: Boolean? = null,
    val duplex: Boolean? = null,
    val language: PageLanguage? = null,
    val hostBasedLanguage: String? = null,
    val scannerUrl: String? = null,
) {
    /** The endpoint that is tried first. */
    val best: PrinterEndpoint get() = endpoints.minBy { RANK.indexOf(it.type).let { rank -> if (rank < 0) RANK.size else rank } }

    companion object {
        /** A cable comes first: somebody has just plugged it in, and it needs no network. */
        private val RANK = listOf(
            ConnectionType.USB_IPP, ConnectionType.USB, ConnectionType.IPP, ConnectionType.IPPS, ConnectionType.RAW_9100,
            ConnectionType.LPD, ConnectionType.BLUETOOTH, ConnectionType.BLE, ConnectionType.WIFI_DIRECT,
        )

        /** Merges several records for the same physical printer into one entry. */
        fun merge(records: List<DiscoveredPrinter>): List<DiscoveredPrinter> {
            val merged = ArrayList<DiscoveredPrinter>()
            for (record in records) {
                val at = merged.indexOfFirst { it.isSamePrinterAs(record) }
                if (at < 0) merged += record else merged[at] = merged[at].combinedWith(record)
            }
            return merged
        }
    }

    private fun isSamePrinterAs(other: DiscoveredPrinter): Boolean {
        if (uuid.isNotBlank() && uuid.equals(other.uuid, ignoreCase = true)) return true
        val hosts = hosts()
        val otherHosts = other.hosts()
        // One address can hold several queues (a print server), so the names must agree as well.
        if (otherHosts.any { it in hosts }) {
            val differentQueues = uuid.isNotBlank() && other.uuid.isNotBlank()
            return !differentQueues && (name.equals(other.name, ignoreCase = true) || name.isBlank() || other.name.isBlank() || ipOnly || other.ipOnly || samePlace(other))
        }
        return samePlace(other)
    }

    /** After a printer has got a new name, the network still tells the old one for a while. Both lead to one place. */
    private fun samePlace(other: DiscoveredPrinter): Boolean = endpoints.any { mine -> other.endpoints.any { it.key == mine.key } }

    /** A record for a network scanner has no print endpoint, only its own address. */
    private fun hosts(): Set<String> {
        val scanner = scannerUrl?.substringAfter("://")?.substringBefore('/')?.substringBeforeLast(':')?.trim('[', ']')
        return (endpoints.map { it.host } + listOfNotNull(scanner)).map { it.lowercase() }.filter { it.isNotBlank() }.toSet()
    }

    private val ipOnly: Boolean get() = endpoints.any { it.host.isNotBlank() && it.host == name }

    private fun combinedWith(other: DiscoveredPrinter): DiscoveredPrinter = copy(
        name = if (ipOnly && !other.ipOnly && other.name.isNotBlank()) other.name else name.ifBlank { other.name },
        makeAndModel = makeAndModel.ifBlank { other.makeAndModel },
        endpoints = (endpoints + other.endpoints).distinctBy { it.key },
        location = location.ifBlank { other.location },
        uuid = uuid.ifBlank { other.uuid },
        color = color ?: other.color,
        duplex = duplex ?: other.duplex,
        language = language ?: other.language,
        hostBasedLanguage = hostBasedLanguage ?: other.hostBasedLanguage,
        scannerUrl = scannerUrl ?: other.scannerUrl,
    )
}

enum class PrinterState { READY, BUSY, STOPPED, OFFLINE, UNKNOWN }

enum class PrinterAlert(val label: String, val blocking: Boolean) {
    PAPER_OUT("Out of paper", true),
    PAPER_LOW("Paper is low", false),
    PAPER_JAM("Paper jam", true),
    DOOR_OPEN("A door or cover is open", true),
    INK_LOW("Ink or toner is low", false),
    INK_EMPTY("Ink or toner is empty", true),
    PAUSED("Printer is paused", true),
    TRAY_MISSING("Paper tray is missing", true),
    OUTPUT_FULL("Output tray is full", true),
    OTHER("Printer needs attention", false),
}

data class SupplyLevel(val name: String, val colorHex: String?, val percent: Int?)

data class PrinterStatus(
    val state: PrinterState,
    val alerts: List<PrinterAlert> = emptyList(),
    val supplies: List<SupplyLevel> = emptyList(),
    val message: String = "",
) {
    val label: String
        get() = alerts.firstOrNull { it.blocking }?.label ?: when (state) {
            PrinterState.READY -> "Ready"
            PrinterState.BUSY -> "Busy"
            PrinterState.STOPPED -> "Stopped"
            PrinterState.OFFLINE -> "Offline"
            PrinterState.UNKNOWN -> "Status not available"
        }
}
