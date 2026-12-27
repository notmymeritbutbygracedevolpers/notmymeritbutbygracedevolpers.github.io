package app.printnest.render

import android.graphics.Bitmap
import app.printnest.core.model.shielded
import app.printnest.core.policy.PageText
import app.printnest.core.policy.Run
import app.printnest.core.policy.TextLine
import app.printnest.core.policy.Word
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads the letters in pictures. The reader is part of the app, so it works without the internet. It knows Latin letters and digits only. */
object TextEyes {
    /** The text of a picture of a page that is [width] points wide. */
    suspend fun read(picture: Bitmap, width: Float): PageText = shielded({ IOException("The text could not be read", it) }) { look(picture, width) }

    private suspend fun look(picture: Bitmap, width: Float): PageText {
        val scale = width / picture.width
        val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val found = try {
            suspendCancellableCoroutine { waiting ->
                reader.process(InputImage.fromBitmap(picture, 0)).addOnSuccessListener { if (waiting.isActive) waiting.resume(it) }
                    .addOnFailureListener { if (waiting.isActive) waiting.resumeWithException(IOException("The text could not be read", it)) }
            }
        } finally {
            reader.close()
        }
        val lines = found.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val words = line.elements.mapNotNull { e -> e.boundingBox?.let { Word(e.text, it.left * scale, it.top * scale, it.right * scale, it.bottom * scale) } }
            if (words.isEmpty()) null else Run(words)
        }
        // Pieces of one row that lie far apart come as lines of their own. They are put next to each other again.
        val rows = ArrayList<MutableList<Run>>()
        for (run in lines.sortedBy { it.top }) {
            val middle = (run.top + run.bottom) / 2
            val row = rows.lastOrNull { r -> middle > r[0].top && middle < r[0].bottom && r.none { it.left < run.right && it.right > run.left } }
            if (row != null) row += run else rows += mutableListOf(run)
        }
        return PageText(width, picture.height * scale, rows.map { r -> TextLine(r.sortedBy { it.left }) })
    }

    /**
     * Lays the letters of scanned pages invisibly over them, so that they can be searched and copied. A page that has letters
     * already stays as it is: [plain] says what is there. Returns how many words were added.
     */
    suspend fun overlay(source: File, plain: List<PageText>, out: File, progress: (Float) -> Unit): Int {
        var words = 0
        PDDocument.load(source).use { document ->
            PdfPages.open(source).use { pages ->
                pages.sizes.forEachIndexed { i, size ->
                    progress(i / pages.sizes.size.toFloat())
                    if (plain.getOrNull(i)?.isEmpty != false) {
                        val picture = SheetRenderer.preview(pages, PdfOutput.wholePage(i, size), WIDTH, PreviewLook.Color)
                        val text = read(picture, size.width)
                        picture.recycle()
                        hide(document, document.getPage(i), text)
                        words += text.lines.sumOf { it.words.size }
                    }
                }
            }
            document.save(out)
        }
        return words
    }

    /** Puts [text] on a page so that it can be selected and searched, but not seen. */
    private fun hide(document: PDDocument, page: PDPage, text: PageText) {
        val font = PDType1Font.HELVETICA
        PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true).use { content ->
            content.saveGraphicsState()
            content.transform(page.seen(text.width, text.height))
            content.beginText()
            content.setRenderingMode(RenderingMode.NEITHER)
            for (word in text.lines.flatMap { it.words }) {
                val letters = word.text.map { if (it.code in PLAIN) it else '?' }.joinToString("") + " "
                val size = (word.height * LETTER).coerceAtLeast(1f)
                val natural = font.getStringWidth(letters.trimEnd()) / 1000 * size
                if (natural <= 0) continue
                content.setFont(font, size)
                val stretch = (word.right - word.left) / natural
                content.setTextMatrix(Matrix(stretch, 0f, 0f, 1f, word.left, text.height - word.bottom + word.height * FOOT))
                content.showText(letters)
            }
            content.endText()
            content.restoreGraphicsState()
        }
    }

    /** How many dots wide a page is drawn for reading. */
    const val WIDTH = 1800
    private val PLAIN = 32..126
    private const val LETTER = 0.86f
    private const val FOOT = 0.16f
}
