package app.printnest.render

import app.printnest.core.model.shielded
import app.printnest.core.policy.Glyph
import app.printnest.core.policy.PageText
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.IOException
import java.io.Writer

/** Reads the text of a PDF together with its places on the page. */
object PdfText {
    /** The text of the first [most] pages. After each page, [enough] can say that the rest is not needed. A page that cannot be read comes back empty. */
    fun read(file: File, most: Int = Int.MAX_VALUE, first: Int = 0, enough: (List<PageText>) -> Boolean = { false }): List<PageText> = shielded({ IOException("The PDF is damaged", it) }) {
        PDDocument.load(file, "", MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(file.parentFile)).use { document ->
            val pages = ArrayList<PageText>()
            for (i in first until minOf(document.numberOfPages, first + most.coerceAtMost(document.numberOfPages))) {
                pages += page(document, i)
                if (enough(pages)) break
            }
            pages
        }
    }

    private fun page(document: PDDocument, index: Int): PageText {
        val page = document.getPage(index)
        val box = page.cropBox
        val sideways = page.rotation % 180 != 0
        val collector = Collector()
        collector.startPage = index + 1
        collector.endPage = index + 1
        collector.writeText(document, Nowhere)
        return PageText.of(if (sideways) box.height else box.width, if (sideways) box.width else box.height, collector.upright())
    }

    /** Takes the characters as they come. How they form words is decided by [PageText]. */
    private class Collector : PDFTextStripper() {
        private val glyphs = HashMap<Int, MutableList<Glyph>>()

        override fun processTextPosition(text: TextPosition) {
            val direction = text.dir.toInt()
            glyphs.getOrPut(direction) { ArrayList() } += Glyph(text.unicode.orEmpty(), text.xDirAdj, text.yDirAdj, text.widthDirAdj, text.fontSizeInPt.takeIf { it > 0.5f } ?: text.heightDir.coerceAtLeast(1f), text.font?.name.orEmpty().contains("bold", ignoreCase = true))
        }

        /** Text that runs up or down the page, such as a watermark, would only get mixed up with the rest. */
        fun upright(): List<Glyph> = glyphs[0] ?: glyphs.maxByOrNull { it.value.size }?.value.orEmpty()
    }

    private object Nowhere : Writer() {
        override fun write(buffer: CharArray, offset: Int, length: Int) = Unit
        override fun flush() = Unit
        override fun close() = Unit
    }

    private const val HEAP = 32L * 1024 * 1024
}
