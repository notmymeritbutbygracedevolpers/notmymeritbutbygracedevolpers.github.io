package app.printnest.print.ipp

import app.printnest.core.model.CapabilitySource
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Duplex
import app.printnest.core.model.OutputFormat
import app.printnest.core.model.PageRange
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterAlert
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.model.Quality
import app.printnest.core.model.SupplyLevel
import kotlin.math.roundToInt

/** Turns printer attributes into the app's own model, and settings into job attributes. */
object IppMapping {

    fun capabilities(group: IppGroup): PrinterCapabilities {
        val formats = group.strings("document-format-supported").map { it.lowercase() }.distinct()
        return PrinterCapabilities(
            source = CapabilitySource.REPORTED,
            makeAndModel = group.string("printer-make-and-model").orEmpty(),
            formats = formats,
            papers = papers(group),
            borderlessPapers = borderless(group),
            color = group.boolean("color-supported")
                ?: group.strings("print-color-mode-supported").any { it == "color" },
            duplex = group.strings("sides-supported").any { it.startsWith("two-sided") },
            maxCopies = (group["copies-supported"]?.values?.firstOrNull() as? IppValue.Range)?.high ?: 1,
            resolutionsDpi = resolutions(group, "printer-resolution-supported"),
            qualities = group["print-quality-supported"]?.ints.orEmpty()
                .mapNotNull { value -> Quality.entries.firstOrNull { it.ippValue == value } }
                .ifEmpty { listOf(Quality.NORMAL) },
            trays = group.strings("media-source-supported").filter { it != "auto" }.distinct(),
            mediaTypes = group.strings("media-type-supported").filter { it != "auto" }.distinct(),
            pageRanges = group.boolean("page-ranges-supported") ?: false,
            urf = group.strings("urf-supported"),
            pwgResolutions = resolutions(group, "pwg-raster-document-resolution-supported"),
            pwgTypes = group.strings("pwg-raster-document-type-supported"),
            pwgSheetBack = group.string("pwg-raster-document-sheet-back") ?: "normal",
            operations = group["operations-supported"]?.ints.orEmpty().toSet(),
        )
    }

    private fun resolutions(group: IppGroup, name: String): List<Int> =
        group[name]?.values.orEmpty().mapNotNull { value ->
            (value as? IppValue.Resolution)?.let { if (it.dpi) it.x else (it.x * CM_PER_INCH).roundToInt() }
        }.distinct().sorted()

    /** Loaded paper first, then everything else the printer lists, without repeats. */
    private fun papers(group: IppGroup): List<PaperSize> {
        val names = group.strings("media-ready") + group.strings("media-default") + group.strings("media-supported")
        val seen = ArrayList<PaperSize>()
        for (name in names) {
            if (name.startsWith("custom_min") || name.startsWith("custom_max")) continue
            val paper = Papers.fromPwgName(name) ?: continue
            if (paper.widthMm < MIN_SHEET_MM || seen.any { it.sameSizeAs(paper, SAME_SIZE_MM) }) continue
            seen += paper
        }
        return seen
    }

    /** A paper counts as borderless when the printer lists zero margins for it. */
    private fun borderless(group: IppGroup): Set<String> {
        val out = LinkedHashSet<String>()
        for (name in listOf("media-col-ready", "media-col-database")) {
            for (collection in group[name]?.collections.orEmpty()) {
                val col = IppGroup(IppTag.PRINTER, collection.members)
                val margins = MARGIN_NAMES.map { col.int("media-$it-margin") ?: return@map -1 }
                val size = col["media-size"]?.collections?.firstOrNull()?.let { IppGroup(IppTag.PRINTER, it.members) } ?: continue
                val x = size.int("x-dimension") ?: continue
                val y = size.int("y-dimension") ?: continue
                if (margins.all { it == 0 }) out += paperFor(x, y).pwgName
            }
        }
        if (out.isNotEmpty()) return out
        val allZero = MARGIN_NAMES.all { side -> group["media-$side-margin-supported"]?.ints.orEmpty().contains(0) }
        return if (allZero) papers(group).filter { it.widthMm <= PHOTO_MAX_MM || it.id == "a4" || it.id == "letter" }.map { it.pwgName }.toSet() else emptySet()
    }

    private fun paperFor(x: Int, y: Int): PaperSize {
        val w = x / HUNDREDTHS
        val h = y / HUNDREDTHS
        val candidate = PaperSize("", "", w, h, "custom_${w}x${h}mm")
        return Papers.sheets.firstOrNull { it.sameSizeAs(candidate, SAME_SIZE_MM) } ?: candidate
    }

    fun status(group: IppGroup): PrinterStatus {
        val reasons = group.strings("printer-state-reasons").filter { it != "none" }
        val alerts = reasons.mapNotNull(::alert).distinct().sortedByDescending { it.blocking }
        val state = when (group.int("printer-state")) {
            3 -> PrinterState.READY
            4 -> PrinterState.BUSY
            5 -> PrinterState.STOPPED
            else -> PrinterState.UNKNOWN
        }
        return PrinterStatus(state, alerts, supplies(group), group.string("printer-state-message").orEmpty())
    }

    private fun alert(reason: String): PrinterAlert? {
        val r = reason.removeSuffix("-report").removeSuffix("-warning").removeSuffix("-error")
        return when {
            r.startsWith("media-empty") || r.startsWith("media-needed") -> PrinterAlert.PAPER_OUT
            r.startsWith("media-low") -> PrinterAlert.PAPER_LOW
            r.startsWith("media-jam") -> PrinterAlert.PAPER_JAM
            r.startsWith("door-open") || r.startsWith("cover-open") || r.startsWith("interlock-open") -> PrinterAlert.DOOR_OPEN
            r.startsWith("toner-low") || r.startsWith("marker-supply-low") -> PrinterAlert.INK_LOW
            r.startsWith("toner-empty") || r.startsWith("marker-supply-empty") -> PrinterAlert.INK_EMPTY
            r.startsWith("input-tray-missing") -> PrinterAlert.TRAY_MISSING
            r.startsWith("output-area-full") || r.startsWith("output-tray-missing") -> PrinterAlert.OUTPUT_FULL
            r.startsWith("paused") || r.startsWith("moving-to-paused") -> PrinterAlert.PAUSED
            reason.endsWith("-error") || reason.endsWith("-warning") -> PrinterAlert.OTHER
            else -> null
        }
    }

    private fun supplies(group: IppGroup): List<SupplyLevel> {
        val names = group.strings("marker-names")
        val levels = group["marker-levels"]?.ints.orEmpty()
        val colors = group.strings("marker-colors")
        return names.mapIndexed { i, name ->
            // Negative levels mean unknown or "some left", so no number is shown for them.
            SupplyLevel(name, colors.getOrNull(i)?.takeIf { it.startsWith("#") }?.take(HEX_COLOR), levels.getOrNull(i)?.takeIf { it in 0..100 })
        }
    }

    /**
     * Job attributes for [settings]. Choices the printer does not list are left out.
     * [originalPdf] is true when the untouched PDF goes out, so the printer must apply page ranges and fitting.
     */
    fun jobAttributes(
        settings: PrintSettings,
        caps: PrinterCapabilities,
        format: OutputFormat,
        copies: Int,
        pages: List<Int>?,
        originalPdf: Boolean,
        landscape: Boolean = false,
    ): List<IppAttribute> = buildList {
        if (copies > 1) {
            add(int("copies", copies))
            add(keyword("multiple-document-handling", if (settings.collate) "separate-documents-collated-copies" else "separate-documents-uncollated-copies"))
        }
        add(mediaCollection(settings, caps))
        if (caps.duplex) {
            val sides = when (settings.duplex) {
                Duplex.NONE -> "one-sided"
                Duplex.LONG_EDGE -> "two-sided-long-edge"
                Duplex.SHORT_EDGE -> "two-sided-short-edge"
            }
            add(keyword("sides", sides))
        }
        if (settings.quality in caps.qualities) add(IppAttribute("print-quality", IppValue.IntValue(settings.quality.ippValue, IppTag.ENUM)))
        if (caps.color) add(keyword("print-color-mode", if (settings.color == ColorMode.COLOR) "color" else "monochrome"))
        if (originalPdf) {
            if (pages != null && caps.pageRanges) {
                add(IppAttribute("page-ranges", PageRange.toRanges(pages).map { IppValue.Range(it.first, it.last) }))
            }
            add(keyword("print-scaling", if (settings.borderless) "fill" else "fit"))
        } else {
            // Pages are already laid out at the exact paper size, so the printer must not scale them again.
            add(keyword("print-scaling", "none"))
        }
        if (format == OutputFormat.JPEG && landscape) add(IppAttribute("orientation-requested", IppValue.IntValue(ORIENTATION_LANDSCAPE, IppTag.ENUM)))
    }

    private fun mediaCollection(settings: PrintSettings, caps: PrinterCapabilities): IppAttribute {
        val paper = caps.papers.firstOrNull { it.sameSizeAs(settings.paper) } ?: settings.paper
        val members = buildList {
            add(
                IppAttribute(
                    "media-size",
                    IppValue.Collection(
                        listOf(int("x-dimension", (paper.widthMm * HUNDREDTHS).roundToInt()), int("y-dimension", (paper.heightMm * HUNDREDTHS).roundToInt())),
                    ),
                ),
            )
            if (settings.borderless) MARGIN_NAMES.forEach { add(int("media-$it-margin", 0)) }
            settings.tray?.let { add(keyword("media-source", it)) }
            settings.mediaType?.let { add(keyword("media-type", it)) }
        }
        return IppAttribute("media-col", IppValue.Collection(members))
    }

    private fun int(name: String, value: Int) = IppAttribute(name, IppValue.IntValue(value))
    private fun keyword(name: String, value: String) = IppAttribute(name, IppValue.TextValue(value, IppTag.KEYWORD))

    /** `photographic-glossy` becomes `Photographic glossy`. */
    fun readable(keyword: String): String = keyword.replace('-', ' ').replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

    private val MARGIN_NAMES = listOf("left", "top", "right", "bottom")
    private const val HUNDREDTHS = 100f
    private const val CM_PER_INCH = 2.54f
    private const val MIN_SHEET_MM = 40f
    private const val SAME_SIZE_MM = 0.6f
    private const val PHOTO_MAX_MM = 130f
    private const val ORIENTATION_LANDSCAPE = 4
    private const val HEX_COLOR = 7
}
