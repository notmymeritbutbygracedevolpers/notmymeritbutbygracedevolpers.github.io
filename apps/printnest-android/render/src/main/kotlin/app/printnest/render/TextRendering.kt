package app.printnest.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import kotlin.math.ceil

/** A line of text as a tight, transparent picture. */
internal object TextImage {
    fun draw(text: String, widthPx: Int, color: Int): Bitmap {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.DEFAULT_BOLD
            textSize = 100f
        }
        val shown = text.ifBlank { " " }
        paint.textSize = (100f * widthPx / paint.measureText(shown).coerceAtLeast(1f)).coerceAtMost(widthPx / 3f)
        val metrics = paint.fontMetrics
        val height = ceil(metrics.descent - metrics.ascent).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawText(shown, (widthPx - paint.measureText(shown)) / 2, -metrics.ascent, paint)
        return bitmap
    }
}

data class TextStyle(val sizePt: Float = 11f, val monospace: Boolean = false, val marginMm: Float = 18f, val paper: PaperSize = Papers.A4)

/** Plain text to pages. Android's own text engine does the line breaking, so all scripts work. */
object TextPages {
    fun layout(text: String, style: TextStyle): List<CanvasPage> {
        val margin = style.marginMm * 72f / 25.4f
        val width = (style.paper.widthPt - 2 * margin).toInt().coerceAtLeast(72)
        val height = style.paper.heightPt - 2 * margin
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            color = Color.BLACK
            textSize = style.sizePt
            typeface = if (style.monospace) Typeface.MONOSPACE else Typeface.DEFAULT
        }
        val clean = text.replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")
        val pages = ArrayList<CanvasPage>()
        // Very long files are laid out in pieces, because one layout object for megabytes of text is slow.
        for (part in split(clean.ifEmpty { " " })) {
            val layout = StaticLayout.Builder.obtain(part, 0, part.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.25f).setIncludePad(false).build()
            var line = 0
            while (line < layout.lineCount) {
                val top = layout.getLineTop(line)
                var end = line + 1
                while (end < layout.lineCount && layout.getLineBottom(end) - top <= height) end++
                val bottom = layout.getLineBottom(end - 1)
                pages += CanvasPage(style.paper.widthPt, style.paper.heightPt) { canvas ->
                    canvas.save()
                    canvas.translate(margin, margin)
                    canvas.clipRect(0f, 0f, width.toFloat(), (bottom - top).toFloat())
                    canvas.translate(0f, -top.toFloat())
                    layout.draw(canvas)
                    canvas.restore()
                }
                line = end
            }
        }
        return pages
    }

    private fun split(text: String): List<String> {
        if (text.length <= PART) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + PART, text.length)
            if (end < text.length) end = text.lastIndexOf('\n', end).takeIf { it > start }?.plus(1) ?: end
            out += text.substring(start, end).removeSuffix("\n")
            start = end
        }
        return out
    }

    private const val PART = 60_000
}
