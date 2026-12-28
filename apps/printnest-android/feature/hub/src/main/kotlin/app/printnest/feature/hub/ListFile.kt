package app.printnest.feature.hub

import android.content.Context
import android.net.Uri
import app.printnest.convert.office.XlsxConverter
import app.printnest.core.hub.Found
import app.printnest.core.hub.ListReader
import java.io.File
import java.io.IOException
import java.util.UUID

/** Reads the lists that insurers let their agents download: Excel files, CSV files, and web pages that only call themselves Excel. */
internal object ListFile {
    /** Throws [IOException] when the file cannot be opened. */
    fun read(context: Context, uri: Uri): List<Found> {
        val copy = File(context.cacheDir, "lists/${UUID.randomUUID()}").apply { parentFile?.mkdirs() }
        try {
            (context.contentResolver.openInputStream(uri) ?: throw IOException("The file cannot be opened")).use { from -> copy.outputStream().use { from.copyTo(it) } }
            return tables(copy).flatMap { ListReader.table(it) }.distinctBy { f -> listOf(f.number, f.vehicle, f.name, f.end) }
        } finally {
            copy.delete()
        }
    }

    private fun tables(file: File): List<List<List<String>>> {
        val head = file.inputStream().use { s -> ByteArray(HEAD).let { b -> String(b, 0, s.read(b).coerceAtLeast(0), Charsets.ISO_8859_1) } }
        return when {
            head.startsWith("PK") -> html(XlsxConverter.convert(file).html)
            "<table" in head.lowercase() || "<html" in head.lowercase() -> html(file.readText())
            else -> listOf(ListReader.split(text(file)))
        }
    }

    /** Some lists are written with two bytes for each letter. */
    private fun text(file: File): String = file.readBytes().let { b -> if (b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) String(b, Charsets.UTF_16) else String(b, Charsets.UTF_8) }

    /** The rows of all tables of a page. Only the words in the cells count. */
    private fun html(page: String): List<List<List<String>>> = TABLE.findAll(page).map { table ->
        ROW.findAll(table.value).map { row -> CELL.findAll(row.value).map { cell -> plain(cell.groupValues[1]) }.toList() }.filter { it.any(String::isNotEmpty) }.toList()
    }.toList()

    private fun plain(html: String): String = androidx.core.text.HtmlCompat.fromHtml(html, androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT).toString().replace(Regex("\\s+"), " ").trim()

    private const val HEAD = 4096
    private val TABLE = Regex("<table\\b.*?</table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ROW = Regex("<tr\\b.*?</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val CELL = Regex("<t[dh]\\b[^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
}
