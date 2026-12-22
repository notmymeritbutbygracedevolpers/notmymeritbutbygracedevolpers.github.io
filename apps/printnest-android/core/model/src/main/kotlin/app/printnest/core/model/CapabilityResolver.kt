package app.printnest.core.model

import kotlin.math.abs

/** What will actually be sent to the printer. */
enum class OutputFormat(val label: String, val mime: String) {
    PDF("PDF", "application/pdf"),
    PWG_RASTER("PWG Raster", "image/pwg-raster"),
    URF("Apple Raster", "image/urf"),
    JPEG("JPEG", "image/jpeg"),
    POSTSCRIPT("PostScript", "application/postscript"),
    PCL("PCL 5", "application/vnd.hp-PCL"),
    ESCPR("ESC/P-R", "application/octet-stream"),
    ESC_POS("ESC/POS", "application/octet-stream"),
    TSPL("TSPL", "application/octet-stream"),
    ZPL("ZPL", "application/octet-stream"),
}

sealed interface OutputPlan {
    /** [dpi] is the resolution pages are drawn at. Zero means the file goes out unrendered. */
    data class Send(val format: OutputFormat, val dpi: Int, val color: Boolean) : OutputPlan
    data class NotSupported(val error: PrintError) : OutputPlan
}

/** Picks the first format in the table that the printer really lists. Never guesses. */
object CapabilityResolver {

    fun resolve(caps: PrinterCapabilities, endpoint: PrinterEndpoint, settings: PrintSettings): OutputPlan {
        caps.hostBasedLanguage?.let { return OutputPlan.NotSupported(PrintError.HostBasedPrinter(it)) }
        val color = caps.color && settings.color == ColorMode.COLOR
        return if (endpoint.isIpp) resolveIpp(caps, settings, color) else resolveDirect(caps, settings, color)
    }

    private fun resolveIpp(caps: PrinterCapabilities, settings: PrintSettings, color: Boolean): OutputPlan = when {
        caps.supportsFormat(OutputFormat.PDF.mime) -> OutputPlan.Send(OutputFormat.PDF, 0, color)
        caps.supportsFormat(OutputFormat.PWG_RASTER.mime) -> {
            val list = caps.pwgResolutions.ifEmpty { caps.resolutionsDpi }
            OutputPlan.Send(OutputFormat.PWG_RASTER, pickDpi(list, settings.quality), color && pwgColor(caps))
        }
        caps.supportsFormat(OutputFormat.URF.mime) -> {
            OutputPlan.Send(OutputFormat.URF, pickDpi(urfResolutions(caps.urf), settings.quality), color && "SRGB24" in caps.urf)
        }
        caps.supportsFormat(OutputFormat.JPEG.mime) ->
            OutputPlan.Send(OutputFormat.JPEG, pickDpi(caps.resolutionsDpi, settings.quality).coerceAtMost(JPEG_MAX_DPI), color)
        else -> OutputPlan.NotSupported(PrintError.NoSharedFormat(caps.formats))
    }

    private fun resolveDirect(caps: PrinterCapabilities, settings: PrintSettings, color: Boolean): OutputPlan {
        val dpi = pickDpi(caps.resolutionsDpi, settings.quality)
        return when (caps.language) {
            PageLanguage.POSTSCRIPT -> OutputPlan.Send(OutputFormat.POSTSCRIPT, dpi, color)
            PageLanguage.PCL -> OutputPlan.Send(OutputFormat.PCL, dpi, color)
            PageLanguage.PDF_DIRECT -> OutputPlan.Send(OutputFormat.PDF, 0, color)
            PageLanguage.ESCPR -> OutputPlan.Send(OutputFormat.ESCPR, EPSON_DPI, color)
            PageLanguage.ESC_POS -> OutputPlan.Send(OutputFormat.ESC_POS, THERMAL_DPI, false)
            PageLanguage.TSPL -> OutputPlan.Send(OutputFormat.TSPL, THERMAL_DPI, false)
            PageLanguage.ZPL -> OutputPlan.Send(OutputFormat.ZPL, THERMAL_DPI, false)
            null -> OutputPlan.NotSupported(PrintError.UnknownLanguage)
        }
    }

    private fun pwgColor(caps: PrinterCapabilities): Boolean =
        caps.pwgTypes.isEmpty() || caps.pwgTypes.any { it.equals("srgb_8", ignoreCase = true) }

    /** `RS300-600` in the URF list means 300 and 600 dpi. */
    fun urfResolutions(urf: List<String>): List<Int> =
        urf.firstOrNull { it.startsWith("RS") }?.removePrefix("RS")?.split('-')?.mapNotNull { it.toIntOrNull() }.orEmpty()

    fun pickDpi(available: List<Int>, quality: Quality): Int {
        val target = when (quality) {
            Quality.DRAFT -> 200
            Quality.NORMAL -> 300
            Quality.HIGH -> 600
        }
        val usable = available.filter { it in MIN_DPI..MAX_DPI }
        if (usable.isEmpty()) return available.minOrNull()?.takeIf { it > 0 } ?: 300
        return usable.minWith(compareBy({ abs(it - target) }, { -it }))
    }

    const val THERMAL_DPI = 203
    const val EPSON_DPI = 360
    private const val JPEG_MAX_DPI = 300
    private const val MIN_DPI = 100
    private const val MAX_DPI = 720
}

/** Whether an option can be used, and if not, the reason shown beside the disabled control. */
data class OptionState(val enabled: Boolean, val reason: String = "")

data class SupportedOptions(
    val papers: List<PaperSize>,
    val color: OptionState,
    val duplex: OptionState,
    val borderless: OptionState,
    val copies: OptionState,
    val qualities: List<Quality>,
    val trays: List<String>,
    val mediaTypes: List<String>,
    val layout: OptionState,
    val dither: OptionState,
    /** White edge in millimetres that the printer cannot reach. */
    val edgeMm: Float = 0f,
) {
    companion object {
        fun forPrinter(printer: Printer?, paper: PaperSize): SupportedOptions {
            if (printer == null) return savingAsPdf()
            val caps = printer.capabilities
            val on = OptionState(true)
            if (caps.isThermal) return thermal(caps)
            val borderless = when {
                caps.borderlessPapers.isEmpty() -> OptionState(false, "This printer does not report borderless printing.")
                paper.pwgName !in caps.borderlessPapers && Papers.all.none { it.sameSizeAs(paper) && it.pwgName in caps.borderlessPapers } ->
                    OptionState(false, "Not available for ${paper.label} on this printer.")
                else -> on
            }
            return SupportedOptions(
                papers = caps.papers.ifEmpty { Papers.sheets },
                color = if (caps.color) on else OptionState(false, "This printer prints in black only."),
                duplex = if (caps.duplex) on else OptionState(false, "No automatic two-sided printing. Print odd pages, turn the stack over, then print even pages."),
                borderless = borderless,
                copies = on,
                qualities = caps.qualities.ifEmpty { listOf(Quality.NORMAL) },
                trays = caps.trays,
                mediaTypes = caps.mediaTypes,
                layout = on,
                dither = OptionState(caps.language == PageLanguage.PCL && !caps.color, "Used by receipt printers and black PCL printers."),
                edgeMm = caps.edgeMm,
            )
        }

        private fun savingAsPdf(): SupportedOptions {
            val on = OptionState(true)
            return SupportedOptions(
                papers = Papers.sheets + Papers.rolls, color = on, duplex = OptionState(false, "Choose a printer first."),
                borderless = on, copies = on, qualities = Quality.entries, trays = emptyList(), mediaTypes = emptyList(),
                layout = on, dither = OptionState(false, "Choose a printer first."),
            )
        }

        private fun thermal(caps: PrinterCapabilities): SupportedOptions {
            val label = caps.language != PageLanguage.ESC_POS
            val off = OptionState(false, "Receipt and label printers print in black only.")
            return SupportedOptions(
                papers = caps.papers.ifEmpty { if (label) Papers.labels else Papers.rolls },
                color = off,
                duplex = OptionState(false, "Receipt and label printers print on one side."),
                borderless = OptionState(false, "The full print width is always used."),
                copies = OptionState(true),
                qualities = listOf(Quality.NORMAL), trays = emptyList(), mediaTypes = emptyList(),
                layout = OptionState(label, "A receipt uses the whole paper width."),
                dither = OptionState(true),
            )
        }
    }

    /** Changes [settings] so that nothing the printer cannot do is left switched on. */
    fun constrain(settings: PrintSettings): PrintSettings {
        val paper = papers.firstOrNull { it.sameSizeAs(settings.paper) }
            ?: settings.paper.takeIf { it.kind == PaperKind.CUSTOM }
            ?: papers.firstOrNull { it.sameSizeAs(Papers.A4) }
            ?: papers.firstOrNull()
            ?: settings.paper
        return settings.copy(
            paper = paper,
            color = if (color.enabled) settings.color else ColorMode.MONO,
            duplex = if (duplex.enabled) settings.duplex else Duplex.NONE,
            borderless = settings.borderless && borderless.enabled,
            // A page that is made to fit stays inside the area the printer can reach, so nothing is cut off.
            margins = if (settings.scaling == Scaling.FIT) settings.margins.atLeast(edgeMm) else settings.margins,
            quality = if (settings.quality in qualities) settings.quality else qualities.firstOrNull { it == Quality.NORMAL } ?: qualities.first(),
            tray = settings.tray?.takeIf { it in trays },
            mediaType = settings.mediaType?.takeIf { it in mediaTypes },
            pagesPerSheet = if (layout.enabled) settings.pagesPerSheet else 1,
            booklet = settings.booklet && layout.enabled,
            posterGrid = if (layout.enabled) settings.posterGrid else 1,
        )
    }
}
