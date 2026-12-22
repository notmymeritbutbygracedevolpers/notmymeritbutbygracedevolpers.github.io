package app.printnest.convert.office

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Finds the encoding of a text file: byte order mark first, then strict UTF-8, then UTF-16, then Windows-1252. */
object TextDecoder {
    data class Decoded(val text: String, val encoding: String)

    fun decode(bytes: ByteArray): Decoded {
        fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it].toInt() and 0xFF == b[it] }
        return when {
            starts(0xEF, 0xBB, 0xBF) -> Decoded(String(bytes, 3, bytes.size - 3, Charsets.UTF_8), "UTF-8")
            starts(0xFF, 0xFE) -> Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE), "UTF-16LE")
            starts(0xFE, 0xFF) -> Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE), "UTF-16BE")
            else -> withoutMark(bytes)
        }
    }

    private fun withoutMark(bytes: ByteArray): Decoded {
        val sample = minOf(bytes.size, SAMPLE)
        val evenZeros = (0 until sample step 2).count { bytes[it].toInt() == 0 }
        val oddZeros = (1 until sample step 2).count { bytes[it].toInt() == 0 }
        if (sample >= 4 && oddZeros > sample / 5 && evenZeros < sample / 50 + 1) return Decoded(String(bytes, Charsets.UTF_16LE), "UTF-16LE")
        if (sample >= 4 && evenZeros > sample / 5 && oddZeros < sample / 50 + 1) return Decoded(String(bytes, Charsets.UTF_16BE), "UTF-16BE")
        strict(bytes, Charsets.UTF_8)?.let { return Decoded(it, "UTF-8") }
        val windows = if (Charset.isSupported("windows-1252")) Charset.forName("windows-1252") else Charsets.ISO_8859_1
        return Decoded(String(bytes, windows), "Windows-1252")
    }

    private fun strict(bytes: ByteArray, charset: Charset): String? = try {
        val decoder = charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        val out: CharBuffer = decoder.decode(ByteBuffer.wrap(bytes))
        out.toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private const val SAMPLE = 4096
}

/** CSV and tab-separated files as a table. Handles quotes, line breaks inside cells and `;` as separator. */
object CsvConverter {
    fun parse(text: String): List<List<String>> {
        val separator = guessSeparator(text)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                quoted -> cell.append(c)
                c == separator -> { row += cell.toString(); cell.clear() }
                c == '\n' || c == '\r' -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    row += cell.toString()
                    cell.clear()
                    rows += row
                    row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    private fun guessSeparator(text: String): Char {
        val head = text.lineSequence().take(10).joinToString("\n")
        return listOf(',', '\t', ';', '|').maxBy { s -> head.count { it == s } }
    }

    fun convert(text: String): HtmlDocument {
        val all = parse(text)
        val rows = all.take(MAX_ROWS)
        val columns = rows.maxOfOrNull { it.size } ?: 0
        val landscape = columns > 6
        val body = StringBuilder("<table>")
        rows.forEachIndexed { index, row ->
            val tag = if (index == 0) "th" else "td"
            body.append("<tr>")
            for (c in 0 until columns) body.append("<$tag>").append(escapeHtml(row.getOrElse(c) { "" }).replace("\n", "<br>")).append("</$tag>")
            body.append("</tr>")
        }
        body.append("</table>")
        val size = if (columns > 14) 6 else if (columns > 9) 7.5 else 9
        val css = "@page{size:${if (landscape) "297mm 210mm" else "210mm 297mm"};margin:12mm}body{margin:0;font:${size}pt $FONT_FALLBACK;color:#000}" +
            "table{border-collapse:collapse;width:100%}td,th{border:.5pt solid #999;padding:2pt 4pt;text-align:left;vertical-align:top;overflow-wrap:anywhere}" +
            "th{background:#eee}tr{break-inside:avoid}"
        val notices = if (all.size > rows.size) setOf(LayoutNotice.TRUNCATED) else emptySet()
        return HtmlDocument(DocxConverter.page(css, body), if (landscape) 297f else 210f, if (landscape) 210f else 297f, notices, PageMargins.all(12f))
    }

    private const val MAX_ROWS = 5000
}

/** A small Markdown reader: headings, lists, quotes, code, tables, rules, bold, italic and links. */
object MarkdownConverter {
    fun convert(text: String): HtmlDocument {
        val css = "@page{size:210mm 297mm;margin:18mm}body{margin:0;font:11pt/1.45 $FONT_FALLBACK;color:#000}h1{font-size:22pt}h2{font-size:17pt}h3{font-size:14pt}" +
            "h1,h2,h3,h4{margin:14pt 0 6pt;line-height:1.2;break-after:avoid}p,ul,ol{margin:0 0 8pt}pre{background:#f3f3f3;padding:6pt;white-space:pre-wrap;font:9pt monospace}" +
            "code{font-family:monospace;background:#f3f3f3}blockquote{margin:0 0 8pt;padding-left:10pt;border-left:3pt solid #bbb}table{border-collapse:collapse;margin-bottom:8pt}td,th{border:.5pt solid #999;padding:3pt 6pt}"
        return HtmlDocument(DocxConverter.page(css, body(text)), 210f, 297f, emptySet(), PageMargins.all(18f))
    }

    internal fun body(text: String): String {
        val lines = text.replace("\r\n", "\n").split('\n')
        val out = StringBuilder()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val heading = Regex("^(#{1,6})\\s+(.*)$").find(line)
            when {
                line.isBlank() -> i++
                line.trimStart().startsWith("```") -> {
                    val end = (i + 1 until lines.size).firstOrNull { lines[it].trimStart().startsWith("```") } ?: lines.size
                    out.append("<pre>").append(escapeHtml(lines.subList(i + 1, end).joinToString("\n"))).append("</pre>")
                    i = end + 1
                }
                heading != null -> {
                    val level = heading.groupValues[1].length
                    out.append("<h$level>").append(inline(heading.groupValues[2].trimEnd('#', ' '))).append("</h$level>")
                    i++
                }
                Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$").matches(line) -> { out.append("<hr>"); i++ }
                line.startsWith(">") -> i = block(lines, i, out, "blockquote") { l -> l.takeIf { it.startsWith(">") }?.drop(1)?.trim() }
                BULLET.containsMatchIn(line) -> i = list(lines, i, out, "ul", BULLET)
                NUMBER.containsMatchIn(line) -> i = list(lines, i, out, "ol", NUMBER)
                line.contains('|') && lines.getOrNull(i + 1)?.matches(Regex("^[\\s|:-]+$")) == true && lines[i + 1].contains('-') -> i = table(lines, i, out)
                else -> {
                    val end = (i until lines.size).firstOrNull { it > i && (lines[it].isBlank() || lines[it].startsWith("#") || BULLET.containsMatchIn(lines[it])) } ?: lines.size
                    out.append("<p>").append(lines.subList(i, end).joinToString("<br>") { inline(it) }).append("</p>")
                    i = end
                }
            }
        }
        return out.toString()
    }

    private val BULLET = Regex("^\\s*[-*+]\\s+")
    private val NUMBER = Regex("^\\s*\\d+[.)]\\s+")

    private fun block(lines: List<String>, from: Int, out: StringBuilder, tag: String, content: (String) -> String?): Int {
        var i = from
        out.append("<$tag>")
        while (i < lines.size) {
            val text = content(lines[i]) ?: break
            out.append(inline(text)).append("<br>")
            i++
        }
        out.append("</$tag>")
        return i
    }

    private fun list(lines: List<String>, from: Int, out: StringBuilder, tag: String, marker: Regex): Int {
        var i = from
        out.append("<$tag>")
        while (i < lines.size && marker.containsMatchIn(lines[i])) {
            val indent = lines[i].takeWhile { it == ' ' }.length / 2
            out.append("<li style=\"margin-left:${indent * 14}pt\">").append(inline(marker.replaceFirst(lines[i], ""))).append("</li>")
            i++
        }
        out.append("</$tag>")
        return i
    }

    private fun table(lines: List<String>, from: Int, out: StringBuilder): Int {
        fun cells(l: String) = l.trim().trim('|').split('|').map { inline(it.trim()) }
        out.append("<table><tr>").append(cells(lines[from]).joinToString("") { "<th>$it</th>" }).append("</tr>")
        var i = from + 2
        while (i < lines.size && lines[i].contains('|')) out.append("<tr>").append(cells(lines[i++]).joinToString("") { "<td>$it</td>" }).append("</tr>")
        out.append("</table>")
        return i
    }

    private fun inline(text: String): String = escapeHtml(text)
        .replace(Regex("`([^`]+)`"), "<code>$1</code>")
        .replace(Regex("\\*\\*(.+?)\\*\\*|__(.+?)__")) { "<b>${it.groupValues[1]}${it.groupValues[2]}</b>" }
        .replace(Regex("(?<![\\w*])\\*([^*]+)\\*(?![\\w*])"), "<i>$1</i>")
        .replace(Regex("!?\\[([^\\]]*)]\\(([^)]*)\\)"), "<u>$1</u>")
}
