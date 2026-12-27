package app.printnest.convert.office

import app.printnest.core.policy.PageText
import app.printnest.core.policy.Run
import app.printnest.core.policy.TextLine
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** A picture of a page, for files that have to look exactly like the original. */
class PagePicture(val jpeg: ByteArray, val width: Float, val height: Float)

/** Writes Word, Excel, PowerPoint, RTF and text files from the text of a PDF. */
object OfficeWriter {
    // ---- Putting a page together again ----

    internal sealed interface Part
    internal class Paragraph(val lines: List<TextLine>, val gap: Float) : Part {
        val left: Float = lines.minOf { it.runs.first().left }
        val size: Float = lines.flatMap { it.words }.map { it.size }.sorted().let { it[it.size / 2] }
    }

    /** Rows whose words stand below each other in columns. [columns] are the left edges. */
    internal class Table(val columns: List<Float>, val rows: List<List<String>>, val bold: List<List<Boolean>>, val size: Float, private val needs: List<Float>) : Part {
        /** Room for every column up to the next one, but never less than its longest words need, within a page of the width [page]. */
        fun widths(page: Float): List<Float> {
            val room = page - 72f
            val wanted = columns.indices.map { max((columns.getOrNull(it + 1) ?: (page - 36f)) - columns[it], needs[it]) }
            val spare = wanted.indices.sumOf { (wanted[it] - needs[it]).toDouble() }.toFloat()
            val over = wanted.sum() - room
            return if (over <= 0) wanted else if (spare > over) wanted.mapIndexed { i, w -> w - (w - needs[i]) * over / spare } else needs.map { it * room / needs.sum() }
        }
    }

    internal fun parts(page: PageText): List<Part> {
        val out = ArrayList<Part>()
        var rows = ArrayList<TextLine>()
        var words = ArrayList<TextLine>()
        var foot = 0f
        var gap = 0f
        fun endWords() {
            if (words.isNotEmpty()) out += Paragraph(words, gap)
            words = ArrayList()
        }
        fun endRows() {
            if (rows.size >= 2) out += table(rows) else rows.forEach { out += Paragraph(listOf(it), 0f) }
            rows = ArrayList()
        }
        for (line in page.lines) {
            val space = line.top - foot
            val high = line.bottom - line.top
            if (line.runs.size >= 2) {
                endWords()
                if (space > high * 2.5f) endRows()
                rows += line
            } else {
                // A short line inside a table, such as the second line of a cell, still belongs to it.
                if (rows.isNotEmpty() && space < high * 0.6f && line.runs[0].left > rows[0].runs[0].left + high) rows += line else {
                    endRows()
                    val last = words.lastOrNull()
                    val same = last != null && space < high * 0.7f && abs(last.runs[0].left - line.runs[0].left) < high * 2.5f && last.runs[0].right > line.runs[0].right - (page.width * 0.12f) && abs(last.words[0].size - line.words[0].size) < 1f
                    if (!same) {
                        endWords()
                        gap = space
                    }
                    words += line
                }
            }
            foot = line.bottom
        }
        endWords()
        endRows()
        return out
    }

    private fun table(lines: List<TextLine>): Table {
        val near = lines.flatMap { it.words }.map { it.height }.average().toFloat() * 1.5f
        val columns = ArrayList<Float>()
        for (left in lines.flatMap { l -> l.runs.map { it.left } }.sorted()) if (columns.isEmpty() || left - columns.last() > near) columns += left
        fun column(r: Run) = columns.indexOfLast { it <= r.left + near }.coerceAtLeast(0)
        val cells = lines.map { l -> l.runs.groupBy { column(it) } }
        // Columns that hold nothing come from single words that stand a little off.
        val used = columns.indices.filter { c -> cells.any { c in it } }
        return Table(
            columns = used.map { columns[it] },
            rows = cells.map { row -> used.map { c -> row[c].orEmpty().joinToString(" ") { it.text } } },
            bold = cells.map { row -> used.map { c -> row[c]?.all { r -> r.words.all { it.bold } } == true } },
            size = lines.flatMap { it.words }.map { it.size }.sorted().let { it[it.size / 2] },
            needs = used.map { c -> lines.flatMap { it.runs }.filter { column(it) == c }.maxOf { it.right - it.left } * 1.12f + 6f },
        )
    }

    fun text(pages: List<PageText>): String = pages.joinToString("\n\n") { page ->
        parts(page).joinToString("\n") { p -> if (p is Paragraph) p.lines.joinToString(" ") { it.text } else (p as Table).rows.joinToString("\n") { r -> r.joinToString("\t").trimEnd() } }
    }

    fun rtf(pages: List<PageText>, out: File) {
        val b = StringBuilder("{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0 Calibri;}}\n")
        pages.forEachIndexed { i, page ->
            if (i > 0) b.append("\\page\n")
            for (part in parts(page)) when (part) {
                is Paragraph -> b.append("\\pard\\sa80\\f0\\fs${(part.size * 2).roundToInt()} ").append(part.lines.joinToString(" ") { l -> l.words.joinToString(" ") { if (it.bold) "{\\b ${rtf(it.text)}}" else rtf(it.text) } }).append("\\par\n")
                is Table -> for (row in part.rows) {
                    b.append("\\trowd\\trgaph80")
                    part.widths(page.width).runningFold(0f) { sum, w -> sum + max(w, 14f) }.drop(1).forEach { b.append("\\cellx${twips(it)}") }
                    b.append("\\pard\\intbl\\f0\\fs${(part.size * 2).roundToInt()} ").append(row.joinToString("\\cell ") { rtf(it) }).append("\\cell\\row\n")
                }
            }
        }
        out.writeText(b.append("}").toString(), Charsets.US_ASCII)
    }

    private fun rtf(s: String): String = s.map { c ->
        when {
            c == '\\' || c == '{' || c == '}' -> "\\$c"
            c.code < 128 -> c.toString()
            else -> "\\u${c.code.toShort()}?"
        }
    }.joinToString("")

    // ---- Word ----

    fun docx(pages: List<PageText>, out: File) = Pack(out).use { zip ->
        val first = pages.firstOrNull()
        val body = StringBuilder()
        pages.forEachIndexed { i, page ->
            parts(page).forEachIndexed { n, part -> body.append(if (part is Paragraph) paragraph(part, page, i > 0 && n == 0) else word(part as Table, page, i > 0 && n == 0)) }
        }
        word(zip, body.toString(), first?.width ?: 595f, first?.height ?: 842f, emptyList())
    }

    /** Each page as one picture that fills the sheet. */
    @JvmName("docxPictures")
    fun docx(pictures: List<PagePicture>, out: File) = Pack(out).use { zip ->
        val body = StringBuilder()
        pictures.forEachIndexed { i, p ->
            val cx = emu(p.width)
            val cy = emu(p.height) - 12_700
            body.append(
                "<w:p><w:pPr>${if (i > 0) "<w:pageBreakBefore/>" else ""}<w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr><w:r><w:drawing><wp:anchor distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"${i + 1}\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">" +
                    "<wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"page\"><wp:posOffset>0</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"page\"><wp:posOffset>0</wp:posOffset></wp:positionV><wp:extent cx=\"$cx\" cy=\"$cy\"/><wp:wrapNone/><wp:docPr id=\"${i + 1}\" name=\"Page ${i + 1}\"/>" +
                    "<a:graphic xmlns:a=\"$DRAWING\"><a:graphicData uri=\"$PICTURE\"><pic:pic xmlns:pic=\"$PICTURE\"><pic:nvPicPr><pic:cNvPr id=\"${i + 1}\" name=\"Page ${i + 1}\"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed=\"rIdP${i + 1}\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
                    "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r></w:p>",
            )
        }
        word(zip, body.toString(), pictures.firstOrNull()?.width ?: 595f, pictures.firstOrNull()?.height ?: 842f, pictures)
    }

    private fun word(zip: Pack, body: String, width: Float, height: Float, pictures: List<PagePicture>) {
        zip.types(
            listOf("/word/document.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml", "/word/styles.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"),
        )
        zip.xml("_rels/.rels", relations(listOf(Triple("rId1", "$RELATION/officeDocument", "word/document.xml"))))
        zip.xml("word/_rels/document.xml.rels", relations(listOf(Triple("rId1", "$RELATION/styles", "styles.xml")) + pictures.indices.map { Triple("rIdP${it + 1}", "$RELATION/image", "media/page${it + 1}.jpg") }))
        zip.xml(
            "word/styles.xml",
            "<w:styles xmlns:w=\"$WORD\"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/><w:sz w:val=\"20\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"60\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
                "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style></w:styles>",
        )
        val margin = if (pictures.isEmpty()) 720 else 0
        val turned = if (width > height) " w:orient=\"landscape\"" else ""
        zip.xml(
            "word/document.xml",
            "<w:document xmlns:w=\"$WORD\" xmlns:r=\"$RELATION\" xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\"><w:body>$body<w:sectPr><w:pgSz w:w=\"${twips(width)}\" w:h=\"${twips(height)}\"$turned/>" +
                "<w:pgMar w:top=\"$margin\" w:right=\"$margin\" w:bottom=\"$margin\" w:left=\"$margin\" w:header=\"0\" w:footer=\"0\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>",
        )
        pictures.forEachIndexed { i, p -> zip.bytes("word/media/page${i + 1}.jpg", p.jpeg) }
    }

    private fun wordRun(text: String, size: Float, bold: Boolean) = "<w:r><w:rPr>${if (bold) "<w:b/>" else ""}<w:sz w:val=\"${(size * 2).roundToInt().coerceIn(8, 200)}\"/></w:rPr><w:t xml:space=\"preserve\">${escape(text)}</w:t></w:r>"

    private fun paragraph(p: Paragraph, page: PageText, newPage: Boolean): String {
        val middle = (p.lines[0].runs[0].left + p.lines[0].runs.last().right) / 2
        val centred = p.lines.size <= 2 && p.left > page.width * 0.2f && abs(middle - page.width / 2) < page.width * 0.04f
        val indent = if (centred) "" else twips((p.left - page.lines.minOf { it.runs[0].left }).coerceAtLeast(0f)).let { if (it > 60) "<w:ind w:left=\"$it\"/>" else "" }
        val before = if (p.gap > p.size * 1.2f) (p.gap * 12).roundToInt().coerceAtMost(400) else 0
        val runs = StringBuilder()
        for ((i, line) in p.lines.withIndex()) {
            val words = line.words
            var from = 0
            while (from < words.size) {
                var to = from
                while (to + 1 < words.size && words[to + 1].bold == words[from].bold && abs(words[to + 1].size - words[from].size) < 0.6f) to++
                runs.append(wordRun(words.subList(from, to + 1).joinToString(" ") { it.text } + if (to < words.size - 1 || i < p.lines.size - 1) " " else "", words[from].size, words[from].bold))
                from = to + 1
            }
        }
        return "<w:p><w:pPr>${if (newPage) "<w:pageBreakBefore/>" else ""}<w:spacing w:before=\"$before\" w:after=\"40\"/>$indent${if (centred) "<w:jc w:val=\"center\"/>" else ""}</w:pPr>$runs</w:p>"
    }

    private fun word(t: Table, page: PageText, newPage: Boolean): String {
        val widths = t.widths(page.width).map { twips(max(it, 14f)) }
        val b = StringBuilder(if (newPage) "<w:p><w:pPr><w:pageBreakBefore/><w:spacing w:after=\"0\"/></w:pPr></w:p>" else "")
        b.append("<w:tbl><w:tblPr><w:tblW w:w=\"${widths.sum()}\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"40\" w:type=\"dxa\"/><w:right w:w=\"40\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid>")
        widths.forEach { b.append("<w:gridCol w:w=\"$it\"/>") }
        b.append("</w:tblGrid>")
        for ((i, row) in t.rows.withIndex()) {
            b.append("<w:tr>")
            row.forEachIndexed { c, text -> b.append("<w:tc><w:tcPr><w:tcW w:w=\"${widths[c]}\" w:type=\"dxa\"/></w:tcPr><w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr>${if (text.isEmpty()) "" else wordRun(text, t.size, t.bold[i][c])}</w:p></w:tc>") }
            b.append("</w:tr>")
        }
        // Word needs a paragraph after a table, or else the next table grows together with it.
        return b.append("</w:tbl><w:p><w:pPr><w:spacing w:after=\"0\" w:line=\"120\" w:lineRule=\"exact\"/></w:pPr></w:p>").toString()
    }

    // ---- Excel ----

    /** One sheet for each page. Amounts become numbers, everything else stays text. */
    fun xlsx(pages: List<PageText>, out: File) = Pack(out).use { zip ->
        val sheets = pages.ifEmpty { listOf(PageText(595f, 842f, emptyList())) }
        zip.types(
            listOf("/xl/workbook.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml", "/xl/styles.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml") +
                sheets.indices.map { "/xl/worksheets/sheet${it + 1}.xml" to "application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml" },
        )
        zip.xml("_rels/.rels", relations(listOf(Triple("rId1", "$RELATION/officeDocument", "xl/workbook.xml"))))
        zip.xml("xl/_rels/workbook.xml.rels", relations(sheets.indices.map { Triple("rId${it + 1}", "$RELATION/worksheet", "worksheets/sheet${it + 1}.xml") } + Triple("rIdS", "$RELATION/styles", "styles.xml")))
        zip.xml("xl/workbook.xml", "<workbook xmlns=\"$SHEET\" xmlns:r=\"$RELATION\"><sheets>${sheets.indices.joinToString("") { "<sheet name=\"Page ${it + 1}\" sheetId=\"${it + 1}\" r:id=\"rId${it + 1}\"/>" }}</sheets></workbook>")
        zip.xml(
            "xl/styles.xml",
            "<styleSheet xmlns=\"$SHEET\"><numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\"/></numFmts><fonts count=\"2\"><font><sz val=\"10\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"10\"/><name val=\"Calibri\"/></font></fonts>" +
                "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs>" +
                "<cellXfs count=\"4\"><xf xfId=\"0\"/><xf xfId=\"0\" fontId=\"1\" applyFont=\"1\"/><xf xfId=\"0\" numFmtId=\"164\" applyNumberFormat=\"1\"/><xf xfId=\"0\" numFmtId=\"3\" applyNumberFormat=\"1\"/></cellXfs></styleSheet>",
        )
        sheets.forEachIndexed { i, page -> zip.xml("xl/worksheets/sheet${i + 1}.xml", sheet(page)) }
    }

    private fun sheet(page: PageText): String {
        val near = 9f
        val columns = ArrayList<Float>()
        for (left in page.lines.flatMap { l -> l.runs.map { it.left } }.sorted()) if (columns.isEmpty() || left - columns.last() > near) columns += left
        val edges = columns + page.width
        val b = StringBuilder("<worksheet xmlns=\"$SHEET\">")
        if (columns.isNotEmpty()) b.append("<cols>").append(columns.indices.joinToString("") { "<col min=\"${it + 1}\" max=\"${it + 1}\" width=\"${((edges[it + 1] - edges[it]) / 5.2f).coerceIn(3f, 60f)}\" customWidth=\"1\"/>" }).append("</cols>")
        b.append("<sheetData>")
        page.lines.forEachIndexed { r, line ->
            b.append("<row r=\"${r + 1}\">")
            val cells = java.util.TreeMap<Int, MutableList<Run>>()
            line.runs.forEach { run -> cells.getOrPut(columns.indexOfLast { it <= run.left + 0.01f }.coerceAtLeast(0)) { ArrayList() } += run }
            for ((c, runs) in cells) {
                val text = runs.joinToString(" ") { it.text }
                val place = letters(c) + (r + 1)
                val number = number(text)
                if (number != null) b.append("<c r=\"$place\" s=\"${if ('.' in text) 2 else 3}\"><v>$number</v></c>")
                else b.append("<c r=\"$place\" t=\"inlineStr\"${if (runs.all { it.words.all { w -> w.bold } }) " s=\"1\"" else ""}><is><t xml:space=\"preserve\">${escape(text)}</t></is></c>")
            }
            b.append("</row>")
        }
        return b.append("</sheetData></worksheet>").toString()
    }

    private fun letters(column: Int): String {
        var n = column + 1
        var out = ""
        while (n > 0) {
            out = ('A' + (n - 1) % 26) + out
            n = (n - 1) / 26
        }
        return out
    }

    /** Only plain amounts count as numbers. Policy numbers and phone numbers would lose digits, so they stay text. */
    internal fun number(text: String): String? {
        val t = text.removePrefix("\u20B9").removePrefix("Rs.").removePrefix("`").removeSuffix("/-").trim()
        if (!Regex("-?(\\d{1,3}(,\\d{2,3})+|\\d{1,9})(\\.\\d{1,4})?").matches(t) || t.length > 1 && t[0] == '0' && t[1] != '.') return null
        return t.replace(",", "")
    }

    // ---- PowerPoint ----

    /** One slide for each page, with every piece of text at its place. */
    fun pptx(pages: List<PageText>, out: File) = slides(out, pages.map { it.width to it.height }, emptyList()) { i ->
        pages[i].lines.flatMap { it.runs }.withIndex().joinToString("") { (n, run) ->
            val size = run.words[0].size
            "<p:sp><p:nvSpPr><p:cNvPr id=\"${n + 2}\" name=\"Text ${n + 1}\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"${emu(run.left)}\" y=\"${emu(run.top)}\"/><a:ext cx=\"${emu((run.right - run.left) * 1.12f + 4)}\" cy=\"${emu(size * 1.3f)}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr>" +
                "<p:txBody><a:bodyPr wrap=\"none\" lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\"><a:noAutofit/></a:bodyPr><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-IN\" sz=\"${(size * 100).roundToInt().coerceIn(100, 40_000)}\"${if (run.words.all { it.bold }) " b=\"1\"" else ""}/><a:t>${escape(run.text)}</a:t></a:r></a:p></p:txBody></p:sp>"
        }
    }

    @JvmName("pptxPictures")
    fun pptx(pictures: List<PagePicture>, out: File) = slides(out, pictures.map { it.width to it.height }, pictures) { i ->
        "<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Page ${i + 1}\"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed=\"rId2\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${emu(pictures[i].width)}\" cy=\"${emu(pictures[i].height)}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic>"
    }

    private fun slides(out: File, sizes: List<Pair<Float, Float>>, pictures: List<PagePicture>, content: (Int) -> String) = Pack(out).use { zip ->
        val names = "xmlns:a=\"$DRAWING\" xmlns:r=\"$RELATION\" xmlns:p=\"$SLIDES\""
        val empty = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>"
        val (w, h) = sizes.firstOrNull() ?: (595f to 842f)
        val type = "application/vnd.openxmlformats-officedocument.presentationml"
        zip.types(
            listOf("/ppt/presentation.xml" to "$type.presentation.main+xml", "/ppt/slideMasters/slideMaster1.xml" to "$type.slideMaster+xml", "/ppt/slideLayouts/slideLayout1.xml" to "$type.slideLayout+xml", "/ppt/theme/theme1.xml" to "application/vnd.openxmlformats-officedocument.theme+xml") +
                sizes.indices.map { "/ppt/slides/slide${it + 1}.xml" to "$type.slide+xml" },
        )
        zip.xml("_rels/.rels", relations(listOf(Triple("rId1", "$RELATION/officeDocument", "ppt/presentation.xml"))))
        zip.xml("ppt/_rels/presentation.xml.rels", relations(listOf(Triple("rIdM", "$RELATION/slideMaster", "slideMasters/slideMaster1.xml"), Triple("rIdT", "$RELATION/theme", "theme/theme1.xml")) + sizes.indices.map { Triple("rId${it + 1}", "$RELATION/slide", "slides/slide${it + 1}.xml") }))
        zip.xml("ppt/presentation.xml", "<p:presentation $names><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rIdM\"/></p:sldMasterIdLst><p:sldIdLst>${sizes.indices.joinToString("") { "<p:sldId id=\"${256 + it}\" r:id=\"rId${it + 1}\"/>" }}</p:sldIdLst><p:sldSz cx=\"${emu(w)}\" cy=\"${emu(h)}\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>")
        zip.xml("ppt/slideMasters/_rels/slideMaster1.xml.rels", relations(listOf(Triple("rId1", "$RELATION/slideLayout", "../slideLayouts/slideLayout1.xml"), Triple("rId2", "$RELATION/theme", "../theme/theme1.xml"))))
        zip.xml(
            "ppt/slideMasters/slideMaster1.xml",
            "<p:sldMaster $names><p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree>$empty</p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>",
        )
        zip.xml("ppt/slideLayouts/_rels/slideLayout1.xml.rels", relations(listOf(Triple("rId1", "$RELATION/slideMaster", "../slideMasters/slideMaster1.xml"))))
        zip.xml("ppt/slideLayouts/slideLayout1.xml", "<p:sldLayout $names type=\"blank\"><p:cSld name=\"Blank\"><p:spTree>$empty</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>")
        zip.xml("ppt/theme/theme1.xml", THEME)
        for (i in sizes.indices) {
            zip.xml("ppt/slides/_rels/slide${i + 1}.xml.rels", relations(listOfNotNull(Triple("rId1", "$RELATION/slideLayout", "../slideLayouts/slideLayout1.xml"), if (pictures.isEmpty()) null else Triple("rId2", "$RELATION/image", "../media/page${i + 1}.jpg"))))
            zip.xml("ppt/slides/slide${i + 1}.xml", "<p:sld $names><p:cSld><p:spTree>$empty${content(i)}</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>")
        }
        pictures.forEachIndexed { i, p -> zip.bytes("ppt/media/page${i + 1}.jpg", p.jpeg) }
    }

    // ---- What all of them need ----

    private fun emu(points: Float): Long = (points * 12_700).toLong()
    private fun twips(points: Float): Int = (points * 20).roundToInt()

    private fun relations(list: List<Triple<String, String, String>>) = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">${list.joinToString("") { (id, type, target) -> "<Relationship Id=\"$id\" Type=\"$type\" Target=\"$target\"/>" }}</Relationships>"

    /** Letters that XML does not allow would make the whole file unreadable. */
    private fun escape(s: String): String = s.filter { it == '\t' || it >= ' ' && it != '\uFFFE' && it != '\uFFFF' && !it.isSurrogate() || it.isSurrogate() }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private class Pack(file: File) : java.io.Closeable {
        private val zip = ZipOutputStream(file.outputStream().buffered())

        fun xml(name: String, text: String) = entry(name, ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n$text").toByteArray(Charsets.UTF_8), false)
        fun bytes(name: String, data: ByteArray) = entry(name, data, true)

        fun types(parts: List<Pair<String, String>>) = xml(
            "[Content_Types].xml",
            "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>" +
                parts.joinToString("") { (name, type) -> "<Override PartName=\"$name\" ContentType=\"$type\"/>" } + "</Types>",
        )

        /** Photos are packed already, so they go in as they are. */
        private fun entry(name: String, data: ByteArray, stored: Boolean) {
            val e = ZipEntry(name)
            if (stored) {
                e.method = ZipEntry.STORED
                e.size = data.size.toLong()
                e.compressedSize = data.size.toLong()
                e.crc = CRC32().apply { update(data) }.value
            }
            zip.putNextEntry(e)
            zip.write(data)
            zip.closeEntry()
        }

        override fun close() = zip.close()
    }

    private const val RELATION = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val SHEET = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val SLIDES = "http://schemas.openxmlformats.org/presentationml/2006/main"
    private const val DRAWING = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val PICTURE = "http://schemas.openxmlformats.org/drawingml/2006/picture"
    private const val LINE = "<a:ln w=\"9525\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln>"
    private const val SOLID = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
    private val THEME = "<a:theme xmlns:a=\"$DRAWING\" name=\"Plain\"><a:themeElements><a:clrScheme name=\"Plain\"><a:dk1><a:srgbClr val=\"000000\"/></a:dk1><a:lt1><a:srgbClr val=\"FFFFFF\"/></a:lt1><a:dk2><a:srgbClr val=\"44546A\"/></a:dk2><a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2>" +
        listOf("00AEEF", "EC008C", "FFD400", "22B573", "FF7A2F", "3F6BE0").withIndex().joinToString("") { (i, c) -> "<a:accent${i + 1}><a:srgbClr val=\"$c\"/></a:accent${i + 1}>" } +
        "<a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink><a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme><a:fontScheme name=\"Plain\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>" +
        "<a:fmtScheme name=\"Plain\"><a:fillStyleLst>$SOLID$SOLID$SOLID</a:fillStyleLst><a:lnStyleLst>$LINE$LINE$LINE</a:lnStyleLst><a:effectStyleLst>${"<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)}</a:effectStyleLst><a:bgFillStyleLst>$SOLID$SOLID$SOLID</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"
}
