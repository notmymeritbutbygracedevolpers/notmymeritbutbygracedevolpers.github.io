package app.printnest.convert.office

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

class OfficeFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Parts of a document that this light renderer leaves out or simplifies. Shown to the user before printing. */
enum class LayoutNotice(val label: String) {
    CHART("Charts are left out"),
    SMART_ART("SmartArt is left out"),
    FLOATING("Floating shapes may move"),
    EMBEDDED("Embedded objects are left out"),
    EQUATION("Equations are shown as plain text"),
    HEADERS("Page headers and footers are left out"),
    TRUNCATED("Only the first part of a very large file is shown"),
    VECTOR_IMAGE("Pictures in EMF or WMF format are left out"),
    CUSTOM_SHAPE("Special shapes are drawn as rectangles"),
}

/** A converted document. Sizes are in millimetres and describe the page the file asks for. */
data class HtmlDocument(
    val html: String,
    val pageWidthMm: Float,
    val pageHeightMm: Float,
    val notices: Set<LayoutNotice>,
    val margins: PageMargins,
    /** True when pages have a fixed layout with no margins, as slides do. */
    val fixedPages: Boolean = false,
)

/** Page margins in millimetres. */
data class PageMargins(val top: Float, val right: Float, val bottom: Float, val left: Float) {
    companion object {
        fun all(mm: Float): PageMargins = PageMargins(mm, mm, mm, mm)
    }
}

/** Read access to a zipped Office file, with limits that stop zip bombs and external XML entities. */
internal class OoxmlPackage(file: File) : AutoCloseable {
    private val zip = try {
        ZipFile(file)
    } catch (e: ZipException) {
        throw OfficeFormatException("Not a DOCX, XLSX or PPTX file", e)
    }
    private var budget = MAX_TOTAL

    fun has(path: String): Boolean = zip.getEntry(path) != null

    fun bytes(path: String): ByteArray? {
        val entry: ZipEntry = zip.getEntry(path) ?: return null
        val out = ByteArrayOutputStream()
        zip.getInputStream(entry).use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                budget -= read
                if (budget < 0) throw OfficeFormatException("The file is too large to open safely")
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    fun xml(path: String): Element? {
        val data = bytes(path) ?: return null
        return try {
            parse(data).documentElement
        } catch (e: SAXException) {
            throw OfficeFormatException("$path is damaged", e)
        }
    }

    /** Relationship id to target path, resolved against the part that owns it. */
    fun relations(partPath: String): Map<String, String> {
        val folder = partPath.substringBeforeLast('/', "")
        val name = partPath.substringAfterLast('/')
        val root = xml("$folder/_rels/$name.rels".trimStart('/')) ?: return emptyMap()
        return root.children("Relationship").filter { it.getAttribute("TargetMode") != "External" }
            .associate { it.getAttribute("Id") to resolve(folder, it.getAttribute("Target")) }
    }

    override fun close() = zip.close()

    private fun resolve(folder: String, target: String): String {
        if (target.startsWith("/")) return target.trimStart('/')
        val parts = ArrayList(folder.split('/').filter { it.isNotEmpty() })
        for (step in target.split('/')) {
            when (step) {
                ".." -> parts.removeLastOrNull()
                "." -> Unit
                else -> parts += step
            }
        }
        return parts.joinToString("/")
    }

    companion object {
        private const val BUFFER = 16 * 1024
        private const val MAX_TOTAL = 300L * 1024 * 1024

        private fun parse(data: ByteArray): Document {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            factory.isExpandEntityReferences = false
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: ParserConfigurationException) {
                // Android's parser has no such switch. The empty resolver below still blocks external entities.
            }
            val builder = factory.newDocumentBuilder()
            builder.setEntityResolver { _, _ -> InputSource(StringReader("")) }
            builder.setErrorHandler(null)
            return builder.parse(ByteArrayInputStream(data))
        }
    }
}

internal fun Element.children(): List<Element> {
    val out = ArrayList<Element>()
    var node: Node? = firstChild
    while (node != null) {
        if (node is Element) out += node
        node = node.nextSibling
    }
    return out
}

internal val Element.local: String get() = localName ?: tagName.substringAfter(':')
internal fun Element.children(name: String): List<Element> = children().filter { it.local == name }
internal fun Element.child(name: String): Element? = children().firstOrNull { it.local == name }
internal fun Element.path(vararg names: String): Element? = names.fold(this as Element?) { at, name -> at?.child(name) }

/** Attribute by local name, whatever its prefix is. */
internal fun Element.attr(name: String): String? {
    for (i in 0 until attributes.length) {
        val a = attributes.item(i)
        if ((a.localName ?: a.nodeName.substringAfter(':')) == name) return a.nodeValue
    }
    return null
}

internal fun Element.intAttr(name: String): Int? = attr(name)?.toDoubleOrNull()?.toInt()

/** All matching elements below this one, at any depth. */
internal fun Element.descendants(name: String): List<Element> {
    val out = ArrayList<Element>()
    fun walk(e: Element) {
        for (c in e.children()) {
            if (c.local == name) out += c
            walk(c)
        }
    }
    walk(this)
    return out
}

internal fun escapeHtml(text: String): String = buildString(text.length + 16) {
    for (c in text) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(c)
        }
    }
}

/** A value that is safe inside a style attribute: letters, digits and a little punctuation only. */
internal fun cssSafe(value: String): String = value.filter { it.isLetterOrDigit() || it in " -_.,%#" }

internal fun hexColour(value: String?): String? =
    value?.takeIf { it.length == 6 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }?.let { "#$it" }

internal fun imageDataUri(path: String, data: ByteArray): String? {
    val mime = when (path.substringAfterLast('.').lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg", "jfif" -> "image/jpeg"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        else -> return null
    }
    return "data:$mime;base64," + Base64.getEncoder().encodeToString(data)
}

internal fun fmt(value: Double): String {
    val hundredths = Math.round(value * 100)
    return if (hundredths % 100 == 0L) (hundredths / 100).toString() else (hundredths / 100.0).toString()
}

/** Fallback fonts that cover Indian scripts as well as Latin. */
internal const val FONT_FALLBACK =
    "sans-serif, 'Noto Sans', 'Noto Sans Tamil', 'Noto Sans Malayalam', 'Noto Sans Telugu', 'Noto Sans Devanagari'"

internal fun fontStack(name: String?): String {
    val safe = name?.let(::cssSafe)?.trim().orEmpty()
    val serif = listOf("Times", "Cambria", "Georgia", "Garamond", "Book Antiqua", "Palatino").any { safe.startsWith(it) }
    val mono = listOf("Courier", "Consolas", "Lucida Console").any { safe.startsWith(it) }
    val fallback = when {
        serif -> "serif"
        mono -> "monospace"
        else -> FONT_FALLBACK
    }
    return if (safe.isEmpty()) fallback else "'$safe', $fallback"
}
