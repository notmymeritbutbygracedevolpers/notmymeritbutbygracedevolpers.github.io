package app.printnest.core.data

import app.printnest.core.model.CapabilitySource
import app.printnest.core.model.ColorMode
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.Dither
import app.printnest.core.model.Duplex
import app.printnest.core.model.Margins
import app.printnest.core.model.Orientation
import app.printnest.core.model.PageFilter
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PaperKind
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.Quality
import app.printnest.core.model.Scaling
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Saves settings and capabilities as JSON. Missing or unknown values fall back to defaults, so old data always loads. */
object JsonCodec {
    fun settings(s: PrintSettings): String = JSONObject()
        .put("paper", paper(s.paper)).put("copies", s.copies).put("collate", s.collate).put("range", s.pageRange).put("filter", s.pageFilter.name)
        .put("reverse", s.reverseOrder).put("orientation", s.orientation.name).put("color", s.color.name).put("duplex", s.duplex.name).put("borderless", s.borderless)
        .put("margins", JSONArray(listOf(s.margins.leftMm, s.margins.topMm, s.margins.rightMm, s.margins.bottomMm).map { it.toDouble() }))
        .put("quality", s.quality.name).putOpt("tray", s.tray).putOpt("media", s.mediaType).put("nup", s.pagesPerSheet).put("scaling", s.scaling.name)
        .put("percent", s.customScalePercent).put("poster", s.posterGrid).put("booklet", s.booklet).put("borders", s.pageBorders).put("dither", s.dither.name)
        .put("threshold", s.threshold).toString()

    fun settings(text: String?): PrintSettings? {
        val o = parse(text) ?: return null
        val d = PrintSettings()
        val m = o.optJSONArray("margins")
        return PrintSettings(
            paper = o.optJSONObject("paper")?.let(::paper) ?: d.paper, copies = o.optInt("copies", 1).coerceIn(1, PrintSettings.MAX_COPIES), collate = o.optBoolean("collate", true),
            pageRange = o.optString("range"), pageFilter = o.enum("filter", d.pageFilter), reverseOrder = o.optBoolean("reverse"),
            orientation = o.enum("orientation", d.orientation), color = o.enum("color", d.color), duplex = o.enum("duplex", d.duplex), borderless = o.optBoolean("borderless"),
            margins = if (m != null && m.length() == 4) Margins(m.optDouble(0).toFloat(), m.optDouble(1).toFloat(), m.optDouble(2).toFloat(), m.optDouble(3).toFloat()) else d.margins,
            quality = o.enum("quality", d.quality), tray = o.text("tray"), mediaType = o.text("media"),
            pagesPerSheet = o.optInt("nup", 1).takeIf { it in PrintSettings.PAGES_PER_SHEET } ?: 1, scaling = o.enum("scaling", d.scaling),
            customScalePercent = o.optInt("percent", 100), posterGrid = o.optInt("poster", 1), booklet = o.optBoolean("booklet"), pageBorders = o.optBoolean("borders"),
            dither = o.enum("dither", d.dither), threshold = o.optInt("threshold", d.threshold),
        )
    }

    fun capabilities(c: PrinterCapabilities): String = JSONObject()
        .put("source", c.source.name).put("model", c.makeAndModel).put("formats", JSONArray(c.formats)).put("papers", JSONArray(c.papers.map(::paper)))
        .put("borderless", JSONArray(c.borderlessPapers.toList())).put("color", c.color).put("duplex", c.duplex).put("copies", c.maxCopies)
        .put("dpi", JSONArray(c.resolutionsDpi)).put("qualities", JSONArray(c.qualities.map { it.name })).put("trays", JSONArray(c.trays)).put("media", JSONArray(c.mediaTypes))
        .put("ranges", c.pageRanges).put("urf", JSONArray(c.urf)).put("pwgDpi", JSONArray(c.pwgResolutions)).put("pwgTypes", JSONArray(c.pwgTypes)).put("back", c.pwgSheetBack)
        .put("operations", JSONArray(c.operations.toList())).putOpt("language", c.language?.name).put("dots", c.headDots).put("cuts", c.cutsPaper).put("edge", c.edgeMm.toDouble()).putOpt("private", c.hostBasedLanguage).toString()

    fun capabilities(text: String?): PrinterCapabilities {
        val o = parse(text) ?: return PrinterCapabilities()
        return PrinterCapabilities(
            source = o.enum("source", CapabilitySource.ASSUMED), makeAndModel = o.optString("model"), formats = o.strings("formats"),
            papers = o.optJSONArray("papers")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::paper) } }.orEmpty(),
            borderlessPapers = o.strings("borderless").toSet(), color = o.optBoolean("color"), duplex = o.optBoolean("duplex"), maxCopies = o.optInt("copies", 1),
            resolutionsDpi = o.ints("dpi"), qualities = o.strings("qualities").mapNotNull { n -> Quality.entries.firstOrNull { it.name == n } }.ifEmpty { listOf(Quality.NORMAL) },
            trays = o.strings("trays"), mediaTypes = o.strings("media"), pageRanges = o.optBoolean("ranges"), urf = o.strings("urf"), pwgResolutions = o.ints("pwgDpi"),
            pwgTypes = o.strings("pwgTypes"), pwgSheetBack = o.optString("back", "normal"), operations = o.ints("operations").toSet(),
            language = o.text("language")?.let { n -> PageLanguage.entries.firstOrNull { it.name == n } }, headDots = o.optInt("dots"), cutsPaper = o.optBoolean("cuts"),
            edgeMm = o.optDouble("edge", 0.0).toFloat(), hostBasedLanguage = o.text("private"),
        )
    }

    fun endpoint(e: PrinterEndpoint): String = JSONObject().put("type", e.type.name).put("host", e.host).put("port", e.port).put("path", e.path).put("address", e.address)
        .put("vid", e.usbVendorId).put("pid", e.usbProductId).put("serial", e.usbSerial).toString()

    fun endpoint(text: String): PrinterEndpoint {
        val o = parse(text) ?: return PrinterEndpoint(ConnectionType.IPP)
        return PrinterEndpoint(
            o.enum("type", ConnectionType.IPP), o.optString("host"), o.optInt("port"), o.optString("path"), o.optString("address"), o.optInt("vid"), o.optInt("pid"), o.optString("serial"),
        )
    }

    private fun paper(p: PaperSize): JSONObject = JSONObject().put("id", p.id).put("label", p.label).put("w", p.widthMm.toDouble()).put("h", p.heightMm.toDouble()).put("pwg", p.pwgName).put("kind", p.kind.name)

    private fun paper(o: JSONObject): PaperSize? {
        val width = o.optDouble("w", 0.0).toFloat()
        if (width <= 0f) return Papers.byId(o.optString("id"))
        return PaperSize(o.optString("id"), o.optString("label"), width, o.optDouble("h", 0.0).toFloat(), o.optString("pwg"), o.enum("kind", PaperKind.SHEET))
    }

    private fun parse(text: String?): JSONObject? = try {
        if (text.isNullOrBlank()) null else JSONObject(text)
    } catch (_: JSONException) {
        null
    }

    private inline fun <reified T : Enum<T>> JSONObject.enum(key: String, fallback: T): T = enumValues<T>().firstOrNull { it.name == optString(key) } ?: fallback
    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).ifBlank { null }
    private fun JSONObject.strings(key: String): List<String> = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
    private fun JSONObject.ints(key: String): List<Int> = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
}
