package app.printnest.convert.office

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

/** Reads RTF, the format that nearly every word processor can write: text with its looks, tables and pictures. */
class RtfConverter private constructor(private val data: ByteArray) {
    /** How letters look. Copied when a group opens and forgotten when it closes. */
    private data class Look(
        val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false, val strike: Boolean = false, val capitals: Boolean = false, val hidden: Boolean = false,
        val size: Int = 24, val font: Int = -1, val color: Int = 0, val back: Int = 0, val rise: Int = 0,
    )

    private data class Lines(val align: String = "left", val left: Int = 0, val first: Int = 0, val right: Int = 0, val before: Int = 0, val after: Int = 0, val spacing: Int = 0, val inTable: Boolean = false)

    private enum class Place { TEXT, SKIP, FONTS, COLORS, PICTURE }

    /** The words of the cells of one row, and where each cell ends, with the left edge of the row in front. */
    private class Row(val cells: List<String>, val edges: List<Int>)

    private class Group(val look: Look, val lines: Lines, val place: Place, val skip: Int)

    private var at = 0
    private var look = Look()
    private var lines = Lines()
    private var place = Place.TEXT
    private var unicodeSkip = 1
    private val groups = ArrayDeque<Group>()

    private val fonts = HashMap<Int, StringBuilder>()
    private val sets = HashMap<Int, Int>()
    private var font = 0
    private var firstFont = 0
    private val colors = ArrayList<Int?>()
    private var red = 0
    private var green = 0
    private var blue = 0
    private var colorSeen = false
    private var page = 1252

    private val body = StringBuilder()
    private val paragraph = StringBuilder()
    private val run = StringBuilder()
    private var runLook = Look()
    private val bytes = ByteArrayOutputStream()

    private var cell = StringBuilder()
    private val cells = ArrayList<String>()
    private val edges = ArrayList<Int>()
    private var rowLeft = 0
    private val rows = ArrayList<Row>()

    private val hex = StringBuilder()
    private var pictureType = ""
    private var pictureWide = 0
    private var pictureHigh = 0

    private var paperW = 11_906
    private var paperH = 16_838
    private var marginL = 1_440
    private var marginR = 1_440
    private var marginT = 1_440
    private var marginB = 1_440
    private val notices = HashSet<LayoutNotice>()

    private fun convert(): HtmlDocument {
        while (at < data.size) {
            when (val c = data[at++].toInt().toChar()) {
                '{' -> open()
                '}' -> close()
                '\\' -> control()
                '\r', '\n', '\u0000' -> Unit
                else -> letter(c)
            }
        }
        if (paragraph.isNotEmpty() || run.isNotEmpty() || bytes.size() > 0) endParagraph()
        endTable()
        val css = "body{margin:0;font:12pt $FONT_FALLBACK;color:#000}p{margin:0;min-height:1em}table{border-collapse:collapse;table-layout:fixed}td{border:.5pt solid #777;padding:2pt 4pt;vertical-align:top;overflow-wrap:anywhere}img{max-width:100%}"
        fun mm(twips: Int) = (twips / 1440f * 25.4f)
        val margins = PageMargins(mm(marginT).coerceIn(0f, 80f), mm(marginR).coerceIn(0f, 80f), mm(marginB).coerceIn(0f, 80f), mm(marginL).coerceIn(0f, 80f))
        return HtmlDocument(DocxConverter.page(css, body), mm(paperW).coerceIn(50f, 1000f), mm(paperH).coerceIn(50f, 1500f), notices, margins)
    }

    // ---- Groups and words ----

    private fun open() {
        flush()
        groups.addLast(Group(look, lines, place, unicodeSkip))
        if (groups.size > MOST_GROUPS) throw OfficeFormatException("The RTF file is damaged")
    }

    private fun close() {
        if (place == Place.PICTURE && groups.lastOrNull()?.place != Place.PICTURE) picture()
        flush()
        val g = groups.removeLastOrNull() ?: return
        // The way a paragraph stands belongs to the paragraph, also when its group ends before the paragraph does.
        look = g.look
        place = g.place
        unicodeSkip = g.skip
        if (g.place != Place.TEXT) lines = g.lines
    }

    private fun control() {
        val c = data.getOrNull(at)?.toInt()?.toChar() ?: return
        if (!c.isAsciiLetter()) {
            at++
            symbol(c)
            return
        }
        val start = at
        while (at < data.size && data[at].toInt().toChar().isAsciiLetter()) at++
        val word = String(data, start, at - start, Charsets.ISO_8859_1)
        val from = at
        if (data.getOrNull(at) == '-'.code.toByte()) at++
        while (at < data.size && data[at] in '0'.code.toByte()..'9'.code.toByte()) at++
        val number = String(data, from, at - from, Charsets.ISO_8859_1).toIntOrNull()
        if (data.getOrNull(at) == ' '.code.toByte()) at++
        if (word == "bin") {
            at = (at + (number ?: 0).coerceAtLeast(0)).coerceAtMost(data.size)
            return
        }
        word(word, number)
    }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    private fun symbol(c: Char) {
        when (c) {
            '\'' -> {
                val value = String(data, at, 2.coerceAtMost(data.size - at), Charsets.ISO_8859_1).toIntOrNull(16)
                at = (at + 2).coerceAtMost(data.size)
                if (value != null && place == Place.TEXT && !look.hidden) byte(value)
            }
            '*' -> place = Place.SKIP
            '~' -> text("\u00A0")
            '_' -> text("\u2011")
            '-' -> text("\u00AD")
            '\\', '{', '}' -> letter(c)
            '\r', '\n' -> endParagraph()
            else -> Unit
        }
    }

    private fun letter(c: Char) {
        when (place) {
            Place.TEXT -> if (c.code in 0..127) text(c.toString()) else byte(c.code and 0xFF)
            Place.FONTS -> if (c != ';') fonts.getOrPut(font) { StringBuilder() }.append(c)
            Place.COLORS -> if (c == ';') {
                colors += if (colorSeen) red shl 16 or (green shl 8) or blue else null
                colorSeen = false
            }
            Place.PICTURE -> if (c.isLetterOrDigit()) hex.append(c)
            Place.SKIP -> Unit
        }
    }

    private fun word(word: String, n: Int?) {
        val on = n != 0
        when (word) {
            in SKIPPED -> place = Place.SKIP
            "fonttbl" -> place = Place.FONTS
            "colortbl" -> place = Place.COLORS
            "pict" -> if (place == Place.TEXT) {
                place = Place.PICTURE
                hex.clear()
                pictureType = ""
            }
            "shppict", "fldrslt", "result", "shptxt" -> if (place == Place.SKIP) place = groups.lastOrNull()?.place ?: Place.TEXT
            "object" -> notices += LayoutNotice.EMBEDDED
            "ansicpg" -> page = n ?: 1252
            "deff" -> firstFont = n ?: 0
            "fcharset" -> sets[font] = n ?: 0
            "red" -> { red = n ?: 0; colorSeen = true }
            "green" -> { green = n ?: 0; colorSeen = true }
            "blue" -> { blue = n ?: 0; colorSeen = true }
            "pngblip" -> pictureType = "png"
            "jpegblip" -> pictureType = "jpeg"
            "wmetafile", "emfblip", "macpict", "dibitmap", "wbitmap" -> pictureType = ""
            "picwgoal" -> pictureWide = n ?: 0
            "pichgoal" -> pictureHigh = n ?: 0
            "f" -> if (place == Place.FONTS) font = n ?: 0 else look { it.copy(font = n ?: 0) }
            "u" -> unicode(n ?: 0)
            "uc" -> unicodeSkip = (n ?: 1).coerceIn(0, 8)
            "plain" -> look { Look() }
            "b" -> look { it.copy(bold = on) }
            "i" -> look { it.copy(italic = on) }
            "ul", "uld", "uldb", "ulw" -> look { it.copy(underline = on) }
            "ulnone" -> look { it.copy(underline = false) }
            "strike" -> look { it.copy(strike = on) }
            "caps" -> look { it.copy(capitals = on) }
            "v" -> look { it.copy(hidden = on) }
            "fs" -> look { it.copy(size = (n ?: 24).coerceIn(2, 800)) }
            "cf" -> look { it.copy(color = n ?: 0) }
            "highlight", "cb", "chcbpat" -> look { it.copy(back = n ?: 0) }
            "super" -> look { it.copy(rise = if (on) 1 else 0) }
            "sub" -> look { it.copy(rise = if (on) -1 else 0) }
            "nosupersub" -> look { it.copy(rise = 0) }
            else -> layout(word, n)
        }
    }

    private fun layout(word: String, n: Int?) {
        val v = n ?: 0
        if (place != Place.TEXT) return
        when (word) {
            "par" -> endParagraph()
            "pard" -> lines = Lines()
            "sect", "page" -> { endParagraph(); endTable(); body.append("<div style=\"break-before:page\"></div>") }
            "line" -> mark("<br>")
            "tab" -> text("\u2003")
            "emdash" -> text("\u2014")
            "endash" -> text("\u2013")
            "bullet" -> text("\u2022")
            "lquote" -> text("\u2018")
            "rquote" -> text("\u2019")
            "ldblquote" -> text("\u201C")
            "rdblquote" -> text("\u201D")
            "emspace" -> text("\u2003")
            "enspace" -> text("\u2002")
            "ql" -> lines = lines.copy(align = "left")
            "qc" -> lines = lines.copy(align = "center")
            "qr" -> lines = lines.copy(align = "right")
            "qj" -> lines = lines.copy(align = "justify")
            "li", "lin" -> lines = lines.copy(left = v)
            "ri", "rin" -> lines = lines.copy(right = v)
            "fi" -> lines = lines.copy(first = v)
            "sb" -> lines = lines.copy(before = v)
            "sa" -> lines = lines.copy(after = v)
            "sl" -> lines = lines.copy(spacing = v)
            "intbl" -> lines = lines.copy(inTable = true)
            "trowd" -> { edges.clear(); rowLeft = 0 }
            "trleft" -> rowLeft = v
            "cellx" -> edges += v
            "cell" -> { endParagraph(inCell = true); cells += cell.toString(); cell = StringBuilder() }
            "row" -> endRow()
            "paperw" -> paperW = v
            "paperh" -> paperH = v
            "margl" -> marginL = v
            "margr" -> marginR = v
            "margt" -> marginT = v
            "margb" -> marginB = v
            else -> Unit
        }
    }

    // ---- Letters ----

    private fun look(change: (Look) -> Look) {
        if (place != Place.TEXT) return
        val next = change(look)
        if (next != look) flush()
        look = next
    }

    private fun byte(value: Int) {
        bytes.write(value)
    }

    /** Letters outside of English were written as single bytes, whose meaning depends on the font. */
    private fun settle() {
        if (bytes.size() == 0) return
        val kind = sets[look.font.takeIf { it >= 0 } ?: firstFont]
        if (kind == SYMBOLS) {
            bytes.toByteArray().forEach { b -> run.append(if (b in 32..126) b.toInt().toChar().toString() else SIGNS[b.toInt() and 0xFF] ?: "\u2022") }
            bytes.reset()
            return
        }
        val name = when (kind) {
            128 -> "windows-31j"; 129 -> "x-windows-949"; 134 -> "GBK"; 136 -> "Big5"; 161 -> "windows-1253"; 162 -> "windows-1254"; 177 -> "windows-1255"; 178 -> "windows-1256"; 186 -> "windows-1257"; 204 -> "windows-1251"; 222 -> "x-windows-874"; 238 -> "windows-1250"
            else -> "windows-$page"
        }
        val set = if (Charset.isSupported(name)) Charset.forName(name) else Charsets.ISO_8859_1
        val words = String(bytes.toByteArray(), set)
        bytes.reset()
        run.append(words)
    }

    private fun text(words: String) {
        if (place != Place.TEXT || look.hidden) return
        settle()
        run.append(words)
    }

    private fun unicode(value: Int) {
        val code = if (value < 0) value + 65_536 else value
        // Lists use signs of the font Symbol, which phones do not have.
        text(if (code in 0xF000..0xF0FF) SIGNS[code and 0xFF] ?: "\u2022" else code.toChar().toString())
        // Behind it stands the same letter once more for programs that do not know Unicode.
        var left = unicodeSkip
        while (left > 0 && at < data.size) {
            val c = data[at].toInt().toChar()
            if (c == '{' || c == '}') return
            if (c == '\\' && data.getOrNull(at + 1) == '\''.code.toByte()) at += 4 else if (c == '\\') return else at++
            left--
        }
    }

    /** Puts something into the paragraph that is no letter. */
    private fun mark(html: String) {
        if (place != Place.TEXT) return
        flush()
        paragraph.append(html)
    }

    /** Closes the letters that share one look. */
    private fun flush() {
        settle()
        if (run.isEmpty()) return
        runLook = look
        val words = escapeHtml(if (runLook.capitals) run.toString().uppercase() else run.toString())
        run.clear()
        val css = StringBuilder("font-size:${runLook.size / 2f}pt")
        family(runLook.font.takeIf { it >= 0 } ?: firstFont)?.let { css.append(";font-family:'$it',$FONT_FALLBACK") }
        color(runLook.color)?.let { css.append(";color:$it") }
        color(runLook.back)?.let { css.append(";background:$it") }
        if (runLook.bold) css.append(";font-weight:bold")
        if (runLook.italic) css.append(";font-style:italic")
        val under = listOfNotNull("underline".takeIf { runLook.underline }, "line-through".takeIf { runLook.strike }).joinToString(" ")
        if (under.isNotEmpty()) css.append(";text-decoration:$under")
        if (runLook.rise != 0) css.append(";vertical-align:${if (runLook.rise > 0) "super" else "sub"};line-height:0")
        paragraph.append("<span style=\"$css\">").append(words).append("</span>")
    }

    private fun family(number: Int): String? = fonts[number]?.toString()?.trim()?.filter { it.isLetterOrDigit() || it in " -" }?.takeIf { it.isNotEmpty() }
    private fun color(number: Int): String? = colors.getOrNull(number)?.let { "#%06x".format(it) }

    // ---- Paragraphs, tables, pictures ----

    private fun endParagraph(inCell: Boolean = false) {
        if (place != Place.TEXT) return
        flush()
        if (inCell && paragraph.isEmpty()) return
        val css = StringBuilder("text-align:${lines.align}")
        fun points(twips: Int) = "${twips / 20f}pt"
        if (lines.left != 0) css.append(";margin-left:${points(lines.left)}")
        if (lines.right != 0) css.append(";margin-right:${points(lines.right)}")
        if (lines.first != 0) css.append(";text-indent:${points(lines.first)}")
        if (lines.before != 0) css.append(";margin-top:${points(lines.before)}")
        if (lines.after != 0) css.append(";margin-bottom:${points(lines.after)}")
        if (lines.spacing > 240) css.append(";line-height:${lines.spacing / 200f}")
        val html = "<p style=\"$css\">${paragraph.ifEmpty { "&nbsp;" }}</p>"
        paragraph.clear()
        if (lines.inTable || inCell) cell.append(html) else {
            endTable()
            body.append(html)
        }
    }

    private fun endRow() {
        flush()
        if (cells.isEmpty()) return
        val ends = ArrayList(listOf(rowLeft))
        for (i in cells.indices) ends += maxOf(edges.getOrNull(i) ?: (ends.last() + 1_440), ends.last() + 1)
        rows += Row(cells.toList(), ends)
        cells.clear()
    }

    /** Writes the rows that belong together. A cell that reaches over several columns of other rows covers all of them. */
    private fun endTable() {
        if (rows.isEmpty()) return
        // Programs round the edges of cells differently from row to row, so edges that nearly meet count as one.
        val grid = ArrayList<Int>()
        for (edge in rows.flatMap { it.edges }.sorted()) if (grid.isEmpty() || edge - grid.last() > SAME_EDGE) grid += edge
        fun column(edge: Int) = grid.indices.minBy { kotlin.math.abs(grid[it] - edge) }
        body.append("<table>")
        for (row in rows) {
            body.append("<tr>")
            val indent = column(row.edges[0])
            if (indent > 0) body.append("<td colspan=\"$indent\" style=\"border:0\"></td>")
            row.cells.forEachIndexed { i, words ->
                val span = (column(row.edges[i + 1]) - column(row.edges[i])).coerceAtLeast(1)
                body.append("<td${if (span > 1) " colspan=\"$span\"" else ""} style=\"width:${(row.edges[i + 1] - row.edges[i]) / 20f}pt\">").append(words.ifEmpty { "&nbsp;" }).append("</td>")
            }
            body.append("</tr>")
        }
        body.append("</table>")
        rows.clear()
    }

    private fun picture() {
        val digits = hex.toString()
        hex.clear()
        place = groups.lastOrNull()?.place ?: Place.TEXT
        if (pictureType.isEmpty()) {
            if (digits.isNotEmpty()) notices += LayoutNotice.VECTOR_IMAGE
            return
        }
        val raw = ByteArray(digits.length / 2) { i -> ((Character.digit(digits[2 * i], 16) shl 4) + Character.digit(digits[2 * i + 1], 16)).toByte() }
        val size = if (pictureWide > 0 && pictureHigh > 0) " style=\"width:${pictureWide / 20f}pt;height:${pictureHigh / 20f}pt\"" else ""
        pictureWide = 0
        pictureHigh = 0
        mark("<img$size src=\"data:image/$pictureType;base64,${Base64.getEncoder().encodeToString(raw)}\">")
    }

    companion object {
        private const val MOST_GROUPS = 2_000
        private const val SAME_EDGE = 40
        private const val SYMBOLS = 2
        private val SIGNS = mapOf(0xB7 to "\u2022", 0xA7 to "\u25AA", 0xD8 to "\u27A2", 0xFC to "\u2713", 0x6F to "\u25CB", 0xA8 to "\u25AB", 0x76 to "\u2756")
        private val SKIPPED = setOf(
            "stylesheet", "info", "header", "headerl", "headerr", "headerf", "footer", "footerl", "footerr", "footerf", "footnote", "annotation", "fldinst", "listtable", "listoverridetable", "rsidtbl", "generator", "themedata",
            "colorschememapping", "latentstyles", "datastore", "xmlnstbl", "mmathPr", "nonshppict", "bkmkstart", "bkmkend", "objdata", "filetbl", "revtbl", "pgdsctbl",
        )

        fun knows(head: ByteArray): Boolean = head.size > 5 && String(head, 0, 5, Charsets.ISO_8859_1) == "{\\rtf"

        fun convert(data: ByteArray): HtmlDocument {
            if (!knows(data)) throw OfficeFormatException("Not an RTF file")
            return RtfConverter(data).convert()
        }
    }
}
