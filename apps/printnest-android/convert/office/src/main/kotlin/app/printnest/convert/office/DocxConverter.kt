package app.printnest.convert.office

import org.w3c.dom.Element
import java.io.File

/** Text, headings, lists, tables, pictures and basic styles from a DOCX file, as HTML. */
class DocxConverter private constructor(private val pkg: OoxmlPackage) {
    private val relations = pkg.relations(MAIN)
    private val styles = DocxStyles(pkg.xml("word/styles.xml"))
    private val numbering = DocxNumbering(pkg.xml("word/numbering.xml"))
    private val notices = LinkedHashSet<LayoutNotice>()

    private fun convert(): HtmlDocument {
        val body = pkg.xml(MAIN)?.child("body") ?: throw OfficeFormatException("The document has no text part")
        val section = body.child("sectPr") ?: body.descendants("sectPr").lastOrNull()
        val size = section?.child("pgSz")
        val margin = section?.child("pgMar")
        val widthMm = twipsToMm(size?.intAttr("w") ?: A4_W_TWIPS)
        val heightMm = twipsToMm(size?.intAttr("h") ?: A4_H_TWIPS)
        if (section?.children("headerReference")?.isNotEmpty() == true || section?.children("footerReference")?.isNotEmpty() == true) {
            notices += LayoutNotice.HEADERS
        }
        val html = StringBuilder()
        blocks(body, html)
        val (top, right, bottom, left) = listOf("top", "right", "bottom", "left").map { side ->
            twipsToMm((margin?.intAttr(side) ?: DEFAULT_MARGIN).coerceAtLeast(MIN_MARGIN))
        }
        val margins = PageMargins(top, right, bottom, left)
        val sides = listOf(top, right, bottom, left).joinToString(" ") { fmt(it.toDouble()) + "mm" }
        val css = "@page{size:${fmt(widthMm.toDouble())}mm ${fmt(heightMm.toDouble())}mm;margin:$sides}" +
            "body{margin:0;font-family:${fontStack(styles.defaults.font)};font-size:${styles.defaults.sizePt ?: 11.0}pt;line-height:1.2;color:#000}" +
            "p{margin:0;min-height:1em;overflow-wrap:break-word}table{border-collapse:collapse;max-width:100%}td{vertical-align:top;padding:0 5.4pt}" +
            "tr{break-inside:avoid}img{max-width:100%}.li{display:flex}.li>span:first-child{flex:none}.pb{break-before:page}"
        return HtmlDocument(page(css, html), widthMm, heightMm, notices, margins)
    }

    private fun blocks(parent: Element, out: StringBuilder) {
        for (e in parent.children()) {
            when (e.local) {
                "p" -> paragraph(e, out)
                "tbl" -> table(e, out)
                "sdt" -> e.child("sdtContent")?.let { blocks(it, out) }
                "ins", "smartTag", "customXml", "moveTo" -> blocks(e, out)
            }
        }
    }

    private fun paragraph(p: Element, out: StringBuilder) {
        val pPr = p.child("pPr")
        val style = styles.paragraph(pPr?.child("pStyle")?.attr("val"))
        val props = style.paragraph.overlay(ParagraphProps.read(pPr))
        val runDefaults = style.run
        val css = StringBuilder(props.css())
        val inline = StringBuilder()
        runs(p, runDefaults, inline)
        val number = numbering.next(pPr?.child("numPr") ?: style.numPr)
        val classes = if (props.pageBreakBefore) "pb" else ""
        css.append(runDefaults.css())
        if (number != null) {
            val indent = props.leftTwips ?: number.leftTwips
            val hang = (props.hangingTwips ?: number.hangingTwips).coerceAtLeast(MIN_HANG)
            css.append("padding-left:${fmt((indent - hang).coerceAtLeast(0) / TWIPS_PER_PT)}pt;")
            out.append("<div class=\"li $classes\" style=\"").append(css).append("\"><span style=\"width:${fmt(hang / TWIPS_PER_PT)}pt\">")
                .append(escapeHtml(number.label)).append("</span><p style=\"flex:1\">").append(inline).append("</p></div>")
            return
        }
        props.leftTwips?.let { css.append("padding-left:${fmt(it.coerceAtLeast(0) / TWIPS_PER_PT)}pt;") }
        props.firstLineTwips?.let { css.append("text-indent:${fmt(it / TWIPS_PER_PT)}pt;") }
        val tag = style.headingLevel?.let { "h${it.coerceIn(1, 6)}" } ?: "p"
        if (tag != "p") css.insert(0, "margin:0;font-size:inherit;font-weight:inherit;")
        out.append('<').append(tag).append(" class=\"").append(classes).append("\" style=\"").append(css).append("\">")
            .append(inline).append("</").append(tag).append('>')
    }

    private fun runs(parent: Element, defaults: RunProps, out: StringBuilder) {
        for (e in parent.children()) {
            when (e.local) {
                "r" -> run(e, defaults, out)
                "hyperlink", "ins", "smartTag", "fldSimple", "moveTo" -> runs(e, defaults, out)
                "sdt" -> e.child("sdtContent")?.let { runs(it, defaults, out) }
                "oMath", "oMathPara" -> {
                    notices += LayoutNotice.EQUATION
                    out.append("<i>").append(escapeHtml(e.descendants("t").joinToString("") { it.textContent })).append("</i>")
                }
            }
        }
    }

    private fun run(r: Element, defaults: RunProps, out: StringBuilder) {
        val rPr = r.child("rPr")
        val props = defaults.overlay(styles.character(rPr?.child("rStyle")?.attr("val"))).overlay(RunProps.read(rPr))
        if (props.hidden) return
        val text = StringBuilder()
        for (e in r.children()) {
            when (e.local) {
                "t" -> text.append(escapeHtml(e.textContent).replace("  ", " &nbsp;"))
                "tab", "ptab" -> text.append("<span style=\"display:inline-block;min-width:24pt\">&nbsp;</span>")
                "br" -> text.append(if (e.attr("type") == "page") "<span style=\"display:block;break-after:page\"></span>" else "<br>")
                "cr" -> text.append("<br>")
                "noBreakHyphen" -> text.append("&#8209;")
                "sym" -> text.append(symbol(e))
                "drawing", "pict" -> drawing(e, text)
                "object" -> notices += LayoutNotice.EMBEDDED
                "AlternateContent" -> alternate(e, text)
            }
        }
        if (text.isEmpty()) return
        out.append("<span style=\"").append(props.css()).append("\">").append(text).append("</span>")
    }

    /** Word stores new shapes twice. The newer form is used when it holds text or a picture. */
    private fun alternate(e: Element, out: StringBuilder) {
        val choice = e.child("Choice") ?: e.child("Fallback") ?: return
        choice.children().forEach { drawing(it, out) }
    }

    private fun drawing(e: Element, out: StringBuilder) {
        if (e.descendants("chart").isNotEmpty()) notices += LayoutNotice.CHART
        if (e.descendants("relIds").isNotEmpty()) notices += LayoutNotice.SMART_ART
        if (e.descendants("anchor").isNotEmpty()) notices += LayoutNotice.FLOATING
        for (box in e.descendants("txbxContent")) {
            notices += LayoutNotice.FLOATING
            val inner = StringBuilder()
            blocks(box, inner)
            out.append("<span style=\"display:block;border:.5pt solid #999;padding:3pt\">").append(inner).append("</span>")
        }
        val extent = e.descendants("extent").firstOrNull()
        val ids = e.descendants("blip").mapNotNull { it.attr("embed") } + e.descendants("imagedata").mapNotNull { it.attr("id") }
        for (id in ids) picture(relations[id] ?: continue, extent, out)
    }

    private fun picture(path: String, extent: Element?, out: StringBuilder) {
        val data = pkg.bytes(path) ?: return
        val uri = imageDataUri(path, data)
        if (uri == null) {
            notices += LayoutNotice.VECTOR_IMAGE
            return
        }
        val width = extent?.attr("cx")?.toDoubleOrNull()?.let { "width:${fmt(it / EMU_PER_PT)}pt;height:auto;" }.orEmpty()
        out.append("<img alt=\"\" style=\"").append(width).append("\" src=\"").append(uri).append("\">")
    }

    private fun symbol(e: Element): String {
        val code = e.attr("char")?.toIntOrNull(16) ?: return ""
        // Symbol fonts use a private range. The common bullets and ticks are mapped to real characters.
        return when (code and 0xFF) {
            0xB7, 0xA7 -> "&#8226;"
            0xFC -> "&#10003;"
            0xA8 -> "&#9633;"
            0xFE -> "&#9745;"
            else -> if (code in 0xF000..0xF0FF) "" else "&#$code;"
        }
    }

    private fun table(tbl: Element, out: StringBuilder) {
        val pr = tbl.child("tblPr")
        val styled = pr?.child("tblStyle")?.attr("val")?.contains("Grid", ignoreCase = true) == true
        val borders = pr?.child("tblBorders")
        val defaultBorder = when {
            borders != null -> border(borders.child("insideH") ?: borders.child("top"))
            styled -> ".5pt solid #000"
            else -> null
        }
        val grid = tbl.child("tblGrid")?.children("gridCol").orEmpty().map { it.intAttr("w") ?: 0 }
        val total = grid.sum()
        out.append("<table style=\"margin:0 0 2pt;").append(if (total > 0) "width:${fmt(total / TWIPS_PER_PT)}pt;" else "").append(align(pr?.child("jc")?.attr("val"))).append("\">")
        if (total > 0) grid.forEach { out.append("<col style=\"width:${fmt(it * 100.0 / total)}%\">") }
        val rows = tbl.children().flatMap { if (it.local == "sdt") it.child("sdtContent")?.children("tr").orEmpty() else listOf(it) }.filter { it.local == "tr" }
        rows.forEachIndexed { index, row -> tableRow(rows, index, row, defaultBorder, out) }
        out.append("</table>")
    }

    private fun tableRow(rows: List<Element>, index: Int, row: Element, defaultBorder: String?, out: StringBuilder) {
        val height = row.path("trPr", "trHeight")?.intAttr("val")
        out.append("<tr").append(if (height != null) " style=\"height:${fmt(height / TWIPS_PER_PT)}pt\">" else ">")
        var column = 0
        for (cell in cellsOf(row)) {
            val tcPr = cell.child("tcPr")
            val span = spanOf(cell)
            val merge = tcPr?.child("vMerge")
            if (merge != null && merge.attr("val") != "restart") {
                column += span
                continue
            }
            val rowSpan = if (merge == null) 1 else countMerged(rows, index, column)
            val css = StringBuilder()
            for (side in listOf("top", "left", "bottom", "right")) {
                val own = tcPr?.child("tcBorders")?.let { it.child(side) ?: it.child(if (side == "left") "start" else if (side == "right") "end" else side) }
                (if (own != null) border(own) ?: "none" else defaultBorder)?.let { css.append("border-$side:$it;") }
            }
            hexColour(tcPr?.child("shd")?.attr("fill"))?.let { css.append("background:$it;") }
            tcPr?.child("vAlign")?.attr("val")?.let { css.append("vertical-align:${if (it == "center") "middle" else if (it == "bottom") "bottom" else "top"};") }
            out.append("<td")
            if (span > 1) out.append(" colspan=\"$span\"")
            if (rowSpan > 1) out.append(" rowspan=\"$rowSpan\"")
            out.append(" style=\"").append(css).append("\">")
            blocks(cell, out)
            out.append("</td>")
            column += span
        }
        out.append("</tr>")
    }

    private fun cellsOf(row: Element): List<Element> =
        row.children().flatMap { if (it.local == "sdt") it.child("sdtContent")?.children("tc").orEmpty() else listOf(it) }.filter { it.local == "tc" }

    private fun spanOf(cell: Element): Int = cell.path("tcPr", "gridSpan")?.intAttr("val")?.coerceIn(1, 100) ?: 1

    private fun countMerged(rows: List<Element>, from: Int, column: Int): Int {
        var count = 1
        for (i in from + 1 until rows.size) {
            var at = 0
            val cell = cellsOf(rows[i]).firstOrNull { c -> (at == column).also { found -> if (!found) at += spanOf(c) } } ?: break
            val merge = cell.path("tcPr", "vMerge") ?: break
            if (merge.attr("val") == "restart") break
            count++
        }
        return count
    }

    private fun border(e: Element?): String? {
        val kind = e?.attr("val") ?: return null
        if (kind == "nil" || kind == "none") return null
        val width = ((e.intAttr("sz") ?: 4) / 8.0).coerceIn(0.25, 6.0)
        val line = when (kind) { "double" -> "double"; "dashed" -> "dashed"; "dotted" -> "dotted"; else -> "solid" }
        return "${fmt(width)}pt $line ${hexColour(e.attr("color")) ?: "#000"}"
    }

    private fun align(jc: String?): String = when (jc) {
        "center" -> "margin-left:auto;margin-right:auto;"
        "right", "end" -> "margin-left:auto;"
        else -> ""
    }

    companion object {
        private const val MAIN = "word/document.xml"
        private const val A4_W_TWIPS = 11906
        private const val A4_H_TWIPS = 16838
        private const val DEFAULT_MARGIN = 1440
        private const val MIN_MARGIN = 280
        private const val MIN_HANG = 240
        internal const val TWIPS_PER_PT = 20.0
        internal const val EMU_PER_PT = 12700.0

        private fun twipsToMm(twips: Int): Float = twips / 1440f * 25.4f

        fun convert(file: File): HtmlDocument = OoxmlPackage(file).use { DocxConverter(it).convert() }

        internal fun page(css: String, body: CharSequence): String =
            "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><style>$css</style></head><body>$body</body></html>"
    }
}
