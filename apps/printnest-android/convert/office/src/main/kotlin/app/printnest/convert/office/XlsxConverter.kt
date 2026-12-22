package app.printnest.convert.office

import org.w3c.dom.Element
import java.io.File
import kotlin.math.max

/** Cell text, number formats, fonts, fills, borders, merged cells and column widths from an XLSX file, as HTML tables. */
class XlsxConverter private constructor(private val pkg: OoxmlPackage) {
    private val notices = LinkedHashSet<LayoutNotice>()
    private val shared = pkg.xml("xl/sharedStrings.xml")?.children("si").orEmpty().map { si ->
        // Phonetic hints (rPh) are not part of the visible text.
        si.children().filter { it.local != "rPh" }.joinToString("") { e -> if (e.local == "t") e.textContent else e.child("t")?.textContent.orEmpty() }
    }
    private val theme = OfficeTheme(pkg.xml("xl/theme/theme1.xml"))
    private val styles = XlsxStyles(pkg.xml("xl/styles.xml"), theme)

    private class Sheet(val name: String, val rows: List<Element>, val widths: List<Double>, val merges: Map<Long, Pair<Int, Int>>, val covered: Set<Long>, val columns: Int, val landscape: Boolean)

    private fun convert(): HtmlDocument {
        val workbook = pkg.xml(BOOK) ?: throw OfficeFormatException("The workbook has no contents")
        val relations = pkg.relations(BOOK)
        val date1904 = workbook.child("workbookPr")?.attr("date1904") in setOf("1", "true")
        val sheets = workbook.child("sheets")?.children("sheet").orEmpty()
            .filter { it.attr("state") !in setOf("hidden", "veryHidden") }
            .mapNotNull { s -> relations[s.attr("id")]?.let { path -> pkg.xml(path)?.let { read(s.attr("name").orEmpty(), it) } } }
            .filter { it.rows.isNotEmpty() }
        val widest = sheets.maxOfOrNull { it.widths.sum() } ?: 0.0
        val landscape = sheets.any { it.landscape } || widest > PORTRAIT_PT
        val usable = if (landscape) LANDSCAPE_PT else PORTRAIT_PT
        val html = StringBuilder()
        sheets.forEachIndexed { i, sheet ->
            if (i > 0) html.append("<div style=\"break-before:page\"></div>")
            if (sheets.size > 1) html.append("<h2>").append(escapeHtml(sheet.name)).append("</h2>")
            table(sheet, usable, date1904, html)
        }
        if (sheets.isEmpty()) html.append("<p>This workbook has no visible cells.</p>")
        val css = "@page{size:${if (landscape) "297mm 210mm" else "210mm 297mm"};margin:10mm}" +
            "body{margin:0;font-family:$FONT_FALLBACK;color:#000}h2{font-size:12pt;margin:0 0 6pt}" +
            "table{border-collapse:collapse;table-layout:fixed}td{padding:1pt 2pt;overflow:hidden;vertical-align:bottom;white-space:nowrap}tr{break-inside:avoid}"
        return HtmlDocument(DocxConverter.page(css, html), if (landscape) 297f else 210f, if (landscape) 210f else 297f, notices, PageMargins.all(10f))
    }

    private fun read(name: String, root: Element): Sheet {
        if (root.child("drawing") != null) notices += LayoutNotice.CHART
        val allRows = root.child("sheetData")?.children("row").orEmpty().filter { it.attr("hidden") != "1" }
        val rows = allRows.take(MAX_ROWS)
        if (allRows.size > MAX_ROWS) notices += LayoutNotice.TRUNCATED
        var columns = 0
        for (row in rows) for (c in row.children("c")) if (hasContent(c)) columns = max(columns, column(c.attr("r").orEmpty()) + 1)
        val merges = HashMap<Long, Pair<Int, Int>>()
        val covered = HashSet<Long>()
        for (m in root.child("mergeCells")?.children("mergeCell").orEmpty()) {
            val (from, to) = m.attr("ref").orEmpty().split(':').takeIf { it.size == 2 } ?: continue
            val r1 = rowNumber(from)
            val c1 = column(from)
            val r2 = minOf(rowNumber(to), r1 + MAX_ROWS)
            val c2 = minOf(column(to), c1 + MAX_COLUMNS)
            merges[key(r1, c1)] = (r2 - r1 + 1) to (c2 - c1 + 1)
            columns = max(columns, c2 + 1)
            for (r in r1..r2) for (c in c1..c2) if (r != r1 || c != c1) covered += key(r, c)
        }
        if (columns > MAX_COLUMNS) notices += LayoutNotice.TRUNCATED
        columns = minOf(columns, MAX_COLUMNS)
        val default = root.child("sheetFormatPr")?.attr("defaultColWidth")?.toDoubleOrNull() ?: 8.43
        val widths = DoubleArray(columns) { default * CHAR_PT }
        for (col in root.child("cols")?.children("col").orEmpty()) {
            val width = if (col.attr("hidden") == "1") 0.0 else (col.attr("width")?.toDoubleOrNull() ?: default) * CHAR_PT
            for (i in (col.intAttr("min") ?: 1)..minOf(col.intAttr("max") ?: 1, columns)) widths[i - 1] = width
        }
        return Sheet(name, if (columns == 0) emptyList() else rows, widths.toList(), merges, covered, columns, root.child("pageSetup")?.attr("orientation") == "landscape")
    }

    private fun hasContent(c: Element) = c.child("v") != null || c.child("is") != null || styles.isVisible(c.intAttr("s") ?: 0)

    private fun table(sheet: Sheet, usable: Double, date1904: Boolean, out: StringBuilder) {
        val total = sheet.widths.sum().coerceAtLeast(1.0)
        // Wide sheets are scaled down to one page width, like the "fit to width" option in Excel.
        val zoom = minOf(1.0, usable / total)
        out.append("<table style=\"width:${fmt(total * zoom)}pt\">")
        sheet.widths.forEach { out.append("<col style=\"width:${fmt(it * zoom)}pt\">") }
        var expected = sheet.rows.firstOrNull()?.intAttr("r") ?: 1
        for (row in sheet.rows) {
            val number = row.intAttr("r") ?: expected
            // Keep small gaps so the layout looks the same, but do not print pages of nothing.
            repeat(minOf(number - expected, MAX_GAP).coerceAtLeast(0)) { out.append("<tr style=\"height:${fmt(15 * zoom)}pt\"><td colspan=\"${sheet.columns}\"></td></tr>") }
            expected = number + 1
            val height = (row.attr("ht")?.toDoubleOrNull() ?: 15.0) * zoom
            out.append("<tr style=\"height:${fmt(height)}pt\">")
            val cells = row.children("c").associateBy { column(it.attr("r").orEmpty()) }
            for (c in 0 until sheet.columns) cell(sheet, number, c, cells[c], zoom, date1904, out)
            out.append("</tr>")
        }
        out.append("</table>")
    }

    private fun cell(sheet: Sheet, row: Int, col: Int, cell: Element?, zoom: Double, date1904: Boolean, out: StringBuilder) {
        val at = key(row, col)
        if (at in sheet.covered) return
        val span = sheet.merges[at]
        val style = styles[cell?.intAttr("s") ?: 0]
        val (text, numeric) = if (cell == null) "" to false else value(cell, style, date1904)
        out.append("<td")
        if (span != null) out.append(" rowspan=\"${span.first}\" colspan=\"${span.second}\"")
        out.append(" style=\"").append(style.css(zoom))
        if (numeric && !style.wrap) {
            // A cut number would look like a different amount, so it is made smaller instead.
            val room = (sheet.widths.subList(col, minOf(col + (span?.second ?: 1), sheet.widths.size)).sum() * zoom - CELL_PADDING_PT).coerceAtLeast(1.0)
            val needed = text.length * DIGIT_EM * style.size * zoom
            if (needed > room) out.append("font-size:${fmt(style.size * zoom * room / needed)}pt;")
        }
        val align = style.horizontal ?: if (numeric) "right" else null
        if (align != null) out.append("text-align:$align;")
        // Text runs over empty neighbours, as it does in Excel.
        if (!numeric && !style.wrap && span == null && text.isNotEmpty() && (align == null || align == "left")) out.append("overflow:visible;")
        out.append("\">").append(escapeHtml(text).replace("\n", "<br>")).append("</td>")
    }

    private fun value(cell: Element, style: CellStyle, date1904: Boolean): Pair<String, Boolean> {
        val raw = cell.child("v")?.textContent.orEmpty()
        return when (cell.attr("t")) {
            "s" -> (raw.trim().toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()) to false
            "inlineStr" -> cell.child("is")?.descendants("t").orEmpty().joinToString("") { it.textContent } to false
            "str" -> raw to false
            "b" -> (if (raw.trim() == "1") "TRUE" else "FALSE") to false
            "e" -> raw to false
            else -> raw.trim().toDoubleOrNull()?.let { ExcelNumbers.format(it, style.format, date1904) to true } ?: (raw to false)
        }
    }

    private fun key(row: Int, column: Int): Long = row.toLong() shl 20 or column.toLong()

    companion object {
        private const val BOOK = "xl/workbook.xml"
        private const val MAX_ROWS = 4000
        private const val MAX_COLUMNS = 120
        private const val MAX_GAP = 3
        private const val CHAR_PT = 5.6
        private const val CELL_PADDING_PT = 4.5
        private const val DIGIT_EM = 0.58
        private const val PORTRAIT_PT = 538.0
        private const val LANDSCAPE_PT = 785.0

        fun convert(file: File): HtmlDocument = OoxmlPackage(file).use { XlsxConverter(it).convert() }

        internal fun column(ref: String): Int {
            var n = 0
            for (c in ref) if (c in 'A'..'Z') n = minOf(n * 26 + (c - 'A' + 1), 100_000) else break
            return (n - 1).coerceAtLeast(0)
        }

        internal fun rowNumber(ref: String): Int = ref.dropWhile { !it.isDigit() }.toIntOrNull() ?: 1
    }
}

internal class CellStyle(
    val format: String, private val font: String, val size: Double, private val box: String,
    val horizontal: String?, private val vertical: String?, val wrap: Boolean, val visible: Boolean,
) {
    fun css(zoom: Double): String = buildString {
        append(font).append("font-size:${fmt(size * zoom)}pt;").append(box)
        if (vertical != null) append("vertical-align:$vertical;")
        if (wrap) append("white-space:pre-wrap;overflow-wrap:break-word;")
    }
}

internal class XlsxStyles(root: Element?, private val theme: OfficeTheme) {
    private val formats = root?.child("numFmts")?.children("numFmt").orEmpty().associate { (it.intAttr("numFmtId") ?: 0) to it.attr("formatCode").orEmpty() }
    private val fonts = root?.child("fonts")?.children("font").orEmpty()
    private val fills = root?.child("fills")?.children("fill").orEmpty()
    private val borders = root?.child("borders")?.children("border").orEmpty()
    private val cells: List<CellStyle> = root?.child("cellXfs")?.children("xf").orEmpty().map(::read)
    private val fallback = CellStyle("General", "", 11.0, "", null, null, false, false)

    operator fun get(index: Int): CellStyle = cells.getOrNull(index) ?: fallback
    fun isVisible(index: Int): Boolean = this[index].visible

    private fun read(xf: Element): CellStyle {
        val font = fonts.getOrNull(xf.intAttr("fontId") ?: 0)
        val fill = fills.getOrNull(xf.intAttr("fillId") ?: 0)?.child("patternFill")?.takeIf { it.attr("patternType") !in setOf(null, "none", "gray125") }
        val background = fill?.child("fgColor")?.let(::colour)
        val border = borders.getOrNull(xf.intAttr("borderId") ?: 0)
        val lines = listOf("left", "right", "top", "bottom").mapNotNull { side ->
            val e = border?.child(side) ?: return@mapNotNull null
            val width = when (e.attr("style")) { null, "none" -> return@mapNotNull null; "thick" -> "1.5pt"; "medium" -> "1pt"; "hair" -> ".25pt"; else -> ".5pt" }
            val line = when (e.attr("style")) { "dashed", "mediumDashed" -> "dashed"; "dotted" -> "dotted"; "double" -> "double"; else -> "solid" }
            "border-$side:$width $line ${e.child("color")?.let(::colour) ?: "#000"};"
        }
        val fontCss = buildString {
            if (font?.child("b") != null) append("font-weight:bold;")
            if (font?.child("i") != null) append("font-style:italic;")
            if (font?.child("u") != null) append("text-decoration:underline;")
            font?.child("color")?.let(::colour)?.let { append("color:$it;") }
            font?.child("name")?.attr("val")?.let { append("font-family:${fontStack(it)};") }
        }
        val alignment = xf.child("alignment")
        val horizontal = when (alignment?.attr("horizontal")) { "center", "centerContinuous" -> "center"; "right" -> "right"; "left" -> "left"; "justify" -> "justify"; else -> null }
        val vertical = when (alignment?.attr("vertical")) { "center" -> "middle"; "top" -> "top"; else -> null }
        return CellStyle(
            ExcelNumbers.code(xf.intAttr("numFmtId") ?: 0, formats), fontCss, font?.child("sz")?.attr("val")?.toDoubleOrNull() ?: 11.0,
            (background?.let { "background:$it;" }.orEmpty()) + lines.joinToString(""), horizontal, vertical,
            alignment?.attr("wrapText") in setOf("1", "true"), background != null || lines.isNotEmpty(),
        )
    }

    private fun colour(e: Element): String? {
        e.attr("rgb")?.let { return hexColour(it.takeLast(6)) }
        e.intAttr("theme")?.let { return theme.spreadsheetColour(it, e.attr("tint")?.toDoubleOrNull() ?: 0.0) }
        return e.intAttr("indexed")?.let { INDEXED.getOrNull(if (it < 8) it else it - 8) }?.let { "#$it" }
    }

    private companion object {
        /** The fixed palette of older workbooks. */
        val INDEXED = (
            "000000 ffffff ff0000 00ff00 0000ff ffff00 ff00ff 00ffff 800000 008000 000080 808000 800080 008080 " +
                "c0c0c0 808080 9999ff 993366 ffffcc ccffff 660066 ff8080 0066cc ccccff 000080 ff00ff ffff00 00ffff " +
                "800080 800000 008080 0000ff 00ccff ccffff ccffcc ffff99 99ccff ff99cc cc99ff ffcc99 3366ff 33cccc " +
                "99cc00 ffcc00 ff9900 ff6600 666699 969696 003366 339966 003300 333300 993300 993366 333399 333333"
            ).split(' ')
    }
}
