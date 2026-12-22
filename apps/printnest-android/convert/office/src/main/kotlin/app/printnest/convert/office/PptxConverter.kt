package app.printnest.convert.office

import org.w3c.dom.Element
import java.io.File

/** Slides as fixed-size pages: text boxes, bullets, pictures, tables, basic shapes, fills and backgrounds. */
class PptxConverter private constructor(private val pkg: OoxmlPackage) {
    private val notices = LinkedHashSet<LayoutNotice>()

    private class Part(val path: String, val root: Element, val relations: Map<String, String>)
    private data class Box(val x: Double, val y: Double, val w: Double, val h: Double, val rotation: Double = 0.0)
    private class Slide(val slide: Part, val layout: Part?, val master: Part?, val theme: OfficeTheme, val colourMap: Map<String, String>)

    private fun part(path: String?): Part? = path?.let { p -> pkg.xml(p)?.let { Part(p, it, pkg.relations(p)) } }

    private fun convert(): HtmlDocument {
        val show = part(SHOW) ?: throw OfficeFormatException("The presentation has no contents")
        val size = show.root.child("sldSz")
        val w = (size?.attr("cx")?.toDoubleOrNull() ?: 12_192_000.0) / EMU
        val h = (size?.attr("cy")?.toDoubleOrNull() ?: 6_858_000.0) / EMU
        val ids = show.root.child("sldIdLst")?.children("sldId").orEmpty()
        val html = StringBuilder()
        var count = 0
        for (id in ids) {
            // sldId has a plain id as well as r:id, so the namespaced one is read by its URI.
            val slide = part(show.relations[id.getAttributeNS(REL_NS, "id")]) ?: continue
            if (slide.root.attr("show") == "0") continue
            html.append("<div class=\"s\" style=\"width:${fmt(w)}pt;height:${fmt(h - ROUNDING_PT)}pt;")
            render(slide, html)
            html.append("</div>")
            count++
        }
        if (count == 0) throw OfficeFormatException("The presentation has no visible slides")
        val css = "@page{size:${fmt(w)}pt ${fmt(h)}pt;margin:0}*{box-sizing:border-box}body{margin:0;font-family:$FONT_FALLBACK}" +
            ".s{position:relative;overflow:hidden;break-after:page;break-inside:avoid;background:#fff}.s:last-child{break-after:auto}" +
            ".b{position:absolute;display:flex;flex-direction:column}.b p{margin:0;overflow-wrap:break-word}.l{display:flex}.l>span:first-child{flex:none}" +
            "table{border-collapse:collapse}td{border:.75pt solid #bbb;padding:3pt 6pt;vertical-align:top}"
        return HtmlDocument(DocxConverter.page(css, html), (w / 72 * 25.4).toFloat(), (h / 72 * 25.4).toFloat(), notices, PageMargins.all(0f), fixedPages = true)
    }

    private fun render(slide: Part, out: StringBuilder) {
        val layout = part(slide.relations.values.firstOrNull { "/slideLayouts/" in it })
        val master = part(layout?.relations?.values?.firstOrNull { "/slideMasters/" in it })
        val theme = OfficeTheme(master?.relations?.values?.firstOrNull { "/theme/" in it }?.let { pkg.xml(it) })
        val map = master?.root?.child("clrMap")?.let { e -> (0 until e.attributes.length).associate { e.attributes.item(it).nodeName to e.attributes.item(it).nodeValue } }.orEmpty()
        val context = Slide(slide, layout, master, theme, map)
        for (p in listOf(slide, layout, master)) {
            val bg = p?.root?.path("cSld", "bg") ?: continue
            background(bg, p, context)?.let { out.append(it) }
            break
        }
        out.append("\">")
        val showMaster = slide.root.attr("showMasterSp") != "0"
        if (showMaster) {
            if (layout?.root?.attr("showMasterSp") != "0") master?.let { tree(it, context, decoration = true, out) }
            layout?.let { tree(it, context, decoration = true, out) }
        }
        tree(slide, context, decoration = false, out)
    }

    private fun background(bg: Element, part: Part, c: Slide): String? {
        val pr = bg.child("bgPr")
        if (pr != null) return fill(pr, part, c)
        return bg.child("bgRef")?.children()?.firstOrNull()?.let { colour(it, c) }?.let { "background:$it;" }
    }

    private fun tree(part: Part, c: Slide, decoration: Boolean, out: StringBuilder) {
        part.root.path("cSld", "spTree")?.let { shapes(it, part, c, decoration, { b -> b }, out) }
    }

    private fun shapes(parent: Element, part: Part, c: Slide, decoration: Boolean, map: (Box) -> Box, out: StringBuilder) {
        for (e in parent.children()) {
            when (e.local) {
                "sp" -> if (!decoration || e.path("nvSpPr", "nvPr", "ph") == null) shape(e, part, c, map, out)
                "pic" -> picture(e, part, map, out)
                "cxnSp" -> line(e, c, map, out)
                "graphicFrame" -> frame(e, c, map, out)
                "grpSp" -> shapes(e, part, c, decoration, groupMap(e, map), out)
                "AlternateContent" -> (e.child("Fallback") ?: e.child("Choice"))?.let { shapes(it, part, c, decoration, map, out) }
            }
        }
    }

    private fun groupMap(group: Element, outer: (Box) -> Box): (Box) -> Box {
        val x = group.path("grpSpPr", "xfrm") ?: return outer
        val target = box(x) ?: return outer
        val cx = x.child("chOff")?.attr("x")?.toDoubleOrNull()?.div(EMU) ?: target.x
        val cy = x.child("chOff")?.attr("y")?.toDoubleOrNull()?.div(EMU) ?: target.y
        val cw = x.child("chExt")?.attr("cx")?.toDoubleOrNull()?.div(EMU)?.takeIf { it > 0 } ?: target.w
        val ch = x.child("chExt")?.attr("cy")?.toDoubleOrNull()?.div(EMU)?.takeIf { it > 0 } ?: target.h
        val sx = if (cw > 0) target.w / cw else 1.0
        val sy = if (ch > 0) target.h / ch else 1.0
        return { b -> outer(Box(target.x + (b.x - cx) * sx, target.y + (b.y - cy) * sy, b.w * sx, b.h * sy, b.rotation)) }
    }

    private fun box(xfrm: Element?): Box? {
        val off = xfrm?.child("off") ?: return null
        val ext = xfrm.child("ext") ?: return null
        fun n(e: Element, name: String) = (e.attr(name)?.toDoubleOrNull() ?: 0.0) / EMU
        return Box(n(off, "x"), n(off, "y"), n(ext, "cx"), n(ext, "cy"), (xfrm.attr("rot")?.toDoubleOrNull() ?: 0.0) / 60_000)
    }

    private fun css(b: Box): String = "left:${fmt(b.x)}pt;top:${fmt(b.y)}pt;width:${fmt(b.w)}pt;height:${fmt(b.h)}pt;" +
        if (b.rotation != 0.0) "transform:rotate(${fmt(b.rotation)}deg);" else ""

    /** The same placeholder on the layout and the master, which supply position and text defaults. */
    private fun inherited(e: Element, c: Slide): List<Element> {
        val ph = e.path("nvSpPr", "nvPr", "ph") ?: return emptyList()
        val type = ph.attr("type") ?: "body"
        val idx = ph.attr("idx")
        fun find(p: Part?, byIndex: Boolean): Element? = p?.root?.path("cSld", "spTree")?.descendants("sp")?.firstOrNull { sp ->
            val other = sp.path("nvSpPr", "nvPr", "ph") ?: return@firstOrNull false
            if (byIndex && idx != null) other.attr("idx") == idx else sameType(other.attr("type") ?: "body", type)
        }
        return listOfNotNull(find(c.layout, true) ?: find(c.layout, false), find(c.master, false))
    }

    private fun sameType(a: String, b: String): Boolean {
        fun norm(t: String) = when (t) { "ctrTitle" -> "title"; "subTitle", "obj" -> "body"; else -> t }
        return norm(a) == norm(b)
    }

    private fun shape(e: Element, part: Part, c: Slide, map: (Box) -> Box, out: StringBuilder) {
        val parents = inherited(e, c)
        val placed = (listOf(e) + parents).firstNotNullOfOrNull { box(it.path("spPr", "xfrm")) } ?: return
        val spPr = e.child("spPr")
        val style = StringBuilder(css(map(placed)))
        when (val geometry = spPr?.child("prstGeom")?.attr("prst")) {
            "roundRect" -> style.append("border-radius:${fmt(minOf(placed.w, placed.h) * 0.16)}pt;")
            "ellipse" -> style.append("border-radius:50%;")
            null, "rect" -> Unit
            else -> if (!geometry.startsWith("line")) notices += LayoutNotice.CUSTOM_SHAPE
        }
        val fill = (listOf(e) + parents).firstNotNullOfOrNull { s -> s.child("spPr")?.takeIf { p -> p.children().any { it.local.endsWith("Fill") } } }
        val hasOwnNoFill = spPr?.child("noFill") != null
        if (!hasOwnNoFill) {
            val css = fill?.let { fill(it, part, c) } ?: e.path("style", "fillRef")?.takeIf { it.attr("idx") != "0" }?.children()?.firstOrNull()?.let { colour(it, c) }?.let { "background:$it;" }
            css?.let { style.append(it) }
        }
        outline(spPr?.child("ln"), e.path("style", "lnRef"), c)?.let { style.append("border:$it;") }
        out.append("<div class=\"b\" style=\"").append(style)
        val body = e.child("txBody")
        if (body == null) {
            out.append("\"></div>")
            return
        }
        text(e, body, parents, c, out)
        out.append("</div>")
    }

    private fun outline(ln: Element?, ref: Element?, c: Slide): String? {
        if (ln?.child("noFill") != null) return null
        val own = ln?.child("solidFill")?.children()?.firstOrNull()?.let { colour(it, c) }
        val colour = own ?: ref?.takeIf { it.attr("idx") != "0" }?.children()?.firstOrNull()?.let { colour(it, c) } ?: return null
        val width = (ln?.attr("w")?.toDoubleOrNull() ?: 9525.0) / EMU
        return "${fmt(width.coerceAtLeast(0.5))}pt solid $colour"
    }

    private fun line(e: Element, c: Slide, map: (Box) -> Box, out: StringBuilder) {
        val b = map(box(e.path("spPr", "xfrm")) ?: return)
        val stroke = outline(e.path("spPr", "ln"), e.path("style", "lnRef"), c) ?: "1pt solid #000"
        val length = Math.hypot(b.w, b.h)
        val flip = e.path("spPr", "xfrm")?.let { (it.attr("flipV") == "1") != (it.attr("flipH") == "1") } ?: false
        val angle = Math.toDegrees(Math.atan2(if (flip) -b.h else b.h, b.w))
        val top = if (flip) b.y + b.h else b.y
        out.append("<div style=\"position:absolute;left:${fmt(b.x)}pt;top:${fmt(top)}pt;width:${fmt(length)}pt;border-top:$stroke;transform-origin:0 0;transform:rotate(${fmt(angle)}deg)\"></div>")
    }

    private fun picture(e: Element, part: Part, map: (Box) -> Box, out: StringBuilder) {
        val b = box(e.path("spPr", "xfrm")) ?: return
        val blip = e.path("blipFill", "blip") ?: return
        val path = part.relations[blip.attr("embed")] ?: return
        val uri = pkg.bytes(path)?.let { imageDataUri(path, it) }
        if (uri == null) {
            notices += LayoutNotice.VECTOR_IMAGE
            return
        }
        val crop = e.path("blipFill", "srcRect")
        fun side(n: String) = (crop?.attr(n)?.toDoubleOrNull() ?: 0.0) / 100_000
        val sx = 1 / (1 - side("l") - side("r")).coerceAtLeast(0.01)
        val sy = 1 / (1 - side("t") - side("b")).coerceAtLeast(0.01)
        out.append("<div style=\"position:absolute;overflow:hidden;").append(css(map(b))).append("\"><img alt=\"\" src=\"").append(uri)
            .append("\" style=\"position:absolute;width:${fmt(sx * 100)}%;height:${fmt(sy * 100)}%;left:${fmt(-side("l") * sx * 100)}%;top:${fmt(-side("t") * sy * 100)}%\"></div>")
    }

    private fun frame(e: Element, c: Slide, map: (Box) -> Box, out: StringBuilder) {
        val data = e.path("graphic", "graphicData") ?: return
        val table = data.child("tbl")
        if (table == null) {
            notices += if (data.attr("uri").orEmpty().contains("diagram")) LayoutNotice.SMART_ART else if (data.attr("uri").orEmpty().contains("chart")) LayoutNotice.CHART else LayoutNotice.EMBEDDED
            return
        }
        val b = map(box(e.child("xfrm")) ?: return)
        out.append("<table style=\"position:absolute;left:${fmt(b.x)}pt;top:${fmt(b.y)}pt;width:${fmt(b.w)}pt;table-layout:fixed\">")
        val columns = table.child("tblGrid")?.children("gridCol").orEmpty().map { it.attr("w")?.toDoubleOrNull() ?: 0.0 }
        columns.forEach { out.append("<col style=\"width:${fmt(it * 100 / columns.sum().coerceAtLeast(1.0))}%\">") }
        val banded = table.child("tblPr")?.attr("bandRow") == "1"
        val header = table.child("tblPr")?.attr("firstRow") == "1"
        table.children("tr").forEachIndexed { r, row ->
            out.append("<tr style=\"height:${fmt((row.attr("h")?.toDoubleOrNull() ?: 0.0) / EMU)}pt\">")
            for (tc in row.children("tc")) {
                if (tc.attr("hMerge") == "1" || tc.attr("vMerge") == "1") continue
                val accent = c.theme.colour("accent1") ?: "#4472c4"
                val fill = tc.child("tcPr")?.child("solidFill")?.children()?.firstOrNull()?.let { colour(it, c) }
                val shade = fill ?: if (header && r == 0) accent else if (banded && r % 2 == 1) OfficeTheme.mix(accent, "#ffffff", 0.8) else null
                out.append("<td colspan=\"${tc.intAttr("gridSpan") ?: 1}\" rowspan=\"${tc.intAttr("rowSpan") ?: 1}\" style=\"")
                shade?.let { out.append("background:$it;") }
                val base = TextBase(18.0, if (header && r == 0 && fill == null) "#ffffff" else c.theme.colour("dk1") ?: "#000", header && r == 0, c.theme.bodyFont)
                out.append("\">")
                tc.child("txBody")?.children("p")?.forEach { paragraph(it, listOfNotNull(tc.child("txBody")?.child("lstStyle")), base, 1.0, null, c, IntArray(9), out) }
                out.append("</td>")
            }
            out.append("</tr>")
        }
        out.append("</table>")
    }

    private data class TextBase(val size: Double, val colour: String, val bold: Boolean, val font: String?)

    private fun text(e: Element, body: Element, parents: List<Element>, c: Slide, out: StringBuilder) {
        val props = (listOf(e) + parents).mapNotNull { it.path("txBody", "bodyPr") }
        fun inset(n: String, d: Double) = (props.firstNotNullOfOrNull { it.attr(n) }?.toDoubleOrNull() ?: d) / EMU
        val anchor = when (props.firstNotNullOfOrNull { it.attr("anchor") }) { "ctr" -> "center"; "b" -> "flex-end"; else -> "flex-start" }
        out.append("justify-content:$anchor;padding:${fmt(inset("tIns", 45_720.0))}pt ${fmt(inset("rIns", 91_440.0))}pt ${fmt(inset("bIns", 45_720.0))}pt ${fmt(inset("lIns", 91_440.0))}pt\">")
        val type = e.path("nvSpPr", "nvPr", "ph")?.let { it.attr("type") ?: "body" }
        val masterStyle = c.master?.root?.child("txStyles")?.let { s ->
            when (type) { "title", "ctrTitle" -> s.child("titleStyle"); null -> s.child("otherStyle"); "body", "subTitle", "obj" -> s.child("bodyStyle"); else -> s.child("otherStyle") }
        }
        val title = type == "title" || type == "ctrTitle"
        val reference = e.path("style", "fontRef")?.children()?.firstOrNull()?.let { colour(it, c) }
        // A shape's own style colour wins over the master's text defaults.
        val lists = listOfNotNull(body.child("lstStyle")) + parents.mapNotNull { it.path("txBody", "lstStyle") } +
            listOfNotNull(masterStyle.takeIf { reference == null })
        val base = TextBase(18.0, reference ?: mapped("tx1", c) ?: "#000", false, if (title) c.theme.headingFont else c.theme.bodyFont)
        val fit = body.child("bodyPr")?.child("normAutofit")
        val scale = (fit?.attr("fontScale")?.toDoubleOrNull() ?: 100_000.0) / 100_000
        val counters = IntArray(9)
        body.children("p").forEach { paragraph(it, lists, base, scale, type, c, counters, out) }
    }

    private fun paragraph(p: Element, lists: List<Element>, base: TextBase, scale: Double, type: String?, c: Slide, counters: IntArray, out: StringBuilder) {
        val pPr = p.child("pPr")
        val level = (pPr?.intAttr("lvl") ?: 0).coerceIn(0, 8)
        val chain = listOfNotNull(pPr) + lists.mapNotNull { it.child("lvl${level + 1}pPr") }
        val defaults = chain.mapNotNull { it.child("defRPr") }
        val align = when (chain.firstNotNullOfOrNull { it.attr("algn") }) { "ctr" -> "center"; "r" -> "right"; "just" -> "justify"; else -> "left" }
        val left = (chain.firstNotNullOfOrNull { it.attr("marL") }?.toDoubleOrNull() ?: 0.0) / EMU
        val indent = (chain.firstNotNullOfOrNull { it.attr("indent") }?.toDoubleOrNull() ?: 0.0) / EMU
        val size = runSize(null, defaults, base) * scale
        val before = chain.firstNotNullOfOrNull { it.child("spcBef") }?.let { s -> s.child("spcPts")?.attr("val")?.toDoubleOrNull()?.div(100) ?: s.child("spcPct")?.attr("val")?.toDoubleOrNull()?.div(100_000)?.times(size) } ?: 0.0
        val spacing = chain.firstNotNullOfOrNull { it.path("lnSpc", "spcPct")?.attr("val") }?.toDoubleOrNull()?.div(100_000) ?: 1.0
        val inline = StringBuilder()
        for (r in p.children()) {
            when (r.local) {
                "r", "fld" -> run(r, defaults, base, scale, c, inline)
                "br" -> inline.append("<br>")
            }
        }
        val bullet = if (inline.isEmpty()) null else bullet(chain, level, counters, type)
        out.append("<p style=\"text-align:$align;margin-top:${fmt(before)}pt;line-height:${fmt(spacing * 1.2)};font-size:${fmt(size)}pt;")
        if (bullet != null) {
            val hang = (-indent).coerceAtLeast(size * 0.8)
            val colour = chain.firstNotNullOfOrNull { it.child("buClr") }?.children()?.firstOrNull()?.let { colour(it, c) } ?: runColour(null, defaults, base, c)
            out.append("padding-left:${fmt((left - hang).coerceAtLeast(0.0))}pt\" class=\"l\"><span style=\"width:${fmt(hang)}pt;color:$colour\">").append(escapeHtml(bullet)).append("</span><span style=\"flex:1\">").append(inline).append("</span></p>")
        } else {
            out.append("padding-left:${fmt((left + minOf(indent, 0.0)).coerceAtLeast(0.0))}pt\">").append(if (inline.isEmpty()) "&nbsp;" else inline).append("</p>")
        }
    }

    private fun bullet(chain: List<Element>, level: Int, counters: IntArray, type: String?): String? {
        val source = chain.firstOrNull { p -> p.children().any { it.local in setOf("buNone", "buChar", "buAutoNum", "buBlip") } }
        for (i in level + 1 until counters.size) counters[i] = 0
        val auto = source?.child("buAutoNum")
        if (auto == null) counters[level] = 0
        if (source == null || source.child("buNone") != null || type in setOf("title", "ctrTitle", "subTitle")) return null
        if (auto != null) {
            counters[level]++
            val n = counters[level] + (auto.intAttr("startAt") ?: 1) - 1
            val kind = auto.attr("type").orEmpty()
            val format = when { kind.startsWith("alphaLc") -> "lowerLetter"; kind.startsWith("alphaUc") -> "upperLetter"; kind.startsWith("romanLc") -> "lowerRoman"; kind.startsWith("romanUc") -> "upperRoman"; else -> null }
            val label = DocxNumbering.number(n, format)
            return if (kind.endsWith("ParenR")) "$label)" else if (kind.endsWith("ParenBoth")) "($label)" else "$label."
        }
        val c = source.child("buChar")?.attr("char")?.firstOrNull() ?: '\u2022'
        return if (c.code in 0xE000..0xF8FF || c == '\u00A7') "\u25AA" else if (c == '\u00FC') "\u2713" else c.toString()
    }

    private fun runSize(rPr: Element?, defaults: List<Element>, base: TextBase): Double =
        (rPr?.attr("sz") ?: defaults.firstNotNullOfOrNull { it.attr("sz") })?.toDoubleOrNull()?.div(100) ?: base.size

    private fun runColour(rPr: Element?, defaults: List<Element>, base: TextBase, c: Slide): String =
        (listOfNotNull(rPr) + defaults).firstNotNullOfOrNull { it.child("solidFill")?.children()?.firstOrNull()?.let { e -> colour(e, c) } } ?: base.colour

    private fun run(r: Element, defaults: List<Element>, base: TextBase, scale: Double, c: Slide, out: StringBuilder) {
        val rPr = r.child("rPr")
        fun attribute(n: String) = rPr?.attr(n) ?: defaults.firstNotNullOfOrNull { it.attr(n) }
        val font = (rPr?.child("latin") ?: defaults.firstNotNullOfOrNull { it.child("latin") })?.attr("typeface").let {
            when { it == null -> base.font; it.startsWith("+mj") -> c.theme.headingFont; it.startsWith("+mn") -> c.theme.bodyFont; else -> it }
        }
        out.append("<span style=\"font-size:${fmt(runSize(rPr, defaults, base) * scale)}pt;color:${runColour(rPr, defaults, base, c)};font-family:${fontStack(font)};")
        if (attribute("b") == "1" || (attribute("b") == null && base.bold)) out.append("font-weight:bold;")
        if (attribute("i") == "1") out.append("font-style:italic;")
        if (attribute("u").let { it != null && it != "none" }) out.append("text-decoration:underline;")
        if (attribute("cap") == "all") out.append("text-transform:uppercase;")
        out.append("\">").append(escapeHtml(r.child("t")?.textContent.orEmpty())).append("</span>")
    }

    private fun fill(e: Element, part: Part, c: Slide): String? {
        e.child("solidFill")?.children()?.firstOrNull()?.let { colour(it, c) }?.let { return "background:$it;" }
        e.child("gradFill")?.let { g ->
            val stops = g.child("gsLst")?.children("gs").orEmpty().mapNotNull { gs ->
                gs.children().firstOrNull()?.let { colour(it, c) }?.let { it to (gs.attr("pos")?.toDoubleOrNull() ?: 0.0) / 1000 }
            }.sortedBy { it.second }
            if (stops.isNotEmpty()) {
                val angle = (g.child("lin")?.attr("ang")?.toDoubleOrNull() ?: 5_400_000.0) / 60_000 + 90
                return "background:linear-gradient(${fmt(angle)}deg,${stops.joinToString(",") { "${it.first} ${fmt(it.second)}%" }});"
            }
        }
        e.child("blipFill")?.child("blip")?.attr("embed")?.let { part.relations[it] }?.let { path ->
            val uri = pkg.bytes(path)?.let { imageDataUri(path, it) } ?: return null
            return "background:url($uri) center/100% 100% no-repeat;"
        }
        return null
    }

    private fun mapped(name: String, c: Slide): String? {
        val slot = c.colourMap[name] ?: when (name) { "tx1" -> "dk1"; "bg1" -> "lt1"; "tx2" -> "dk2"; "bg2" -> "lt2"; else -> name }
        return c.theme.colour(slot)
    }

    private fun colour(e: Element, c: Slide): String? {
        val base = when (e.local) {
            "srgbClr" -> hexColour(e.attr("val"))
            "schemeClr" -> mapped(e.attr("val").orEmpty(), c)
            "sysClr" -> hexColour(e.attr("lastClr"))
            "prstClr" -> PRESETS[e.attr("val")]
            else -> null
        } ?: return null
        val solid = OfficeTheme.modify(base, e)
        val alpha = e.child("alpha")?.attr("val")?.toDoubleOrNull()?.div(100_000) ?: return solid
        val (r, g, b) = OfficeTheme.parts(solid)
        return "rgba($r,$g,$b,${fmt(alpha)})"
    }

    companion object {
        private const val SHOW = "ppt/presentation.xml"
        private const val EMU = 12700.0

        /** A slide a hair shorter than its page can never spill onto an empty extra page. */
        private const val ROUNDING_PT = 0.75
        private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private val PRESETS = mapOf("black" to "#000000", "white" to "#ffffff", "red" to "#ff0000", "green" to "#008000", "blue" to "#0000ff", "yellow" to "#ffff00", "gray" to "#808080")

        fun convert(file: File): HtmlDocument = OoxmlPackage(file).use { PptxConverter(it).convert() }
    }
}
