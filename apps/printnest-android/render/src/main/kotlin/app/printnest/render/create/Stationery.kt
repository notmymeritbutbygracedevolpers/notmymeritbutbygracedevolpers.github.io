package app.printnest.render.create

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.text.Layout
import app.printnest.core.model.PaperSize
import app.printnest.render.CanvasPage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

enum class RuledKind(val label: String) {
    LINES("Ruled lines"), GRID("5 mm grid"), DOTS("Dot grid"), FOUR_LINE("Four-line handwriting"),
    CORNELL("Cornell notes"), MUSIC("Music staves"), CHECKLIST("Checklist"), WEEK("Week planner"),
}

enum class CodeKind(val label: String) { QR("QR code"), CODE_128("Barcode (Code 128)"), EAN_13("Barcode (EAN-13)"), NONE("Text only") }

data class LabelLayout(val label: String, val columns: Int, val rows: Int, val widthMm: Float, val heightMm: Float) {
    companion object {
        val ALL = listOf(
            LabelLayout("24 per A4 (70 x 37 mm)", 3, 8, 70f, 37f), LabelLayout("65 per A4 (38 x 21 mm)", 5, 13, 38.1f, 21.2f),
            LabelLayout("40 per A4 (52 x 29 mm)", 4, 10, 52.5f, 29.7f), LabelLayout("21 per A4 (63 x 38 mm)", 3, 7, 63.5f, 38.1f), LabelLayout("14 per A4 (99 x 38 mm)", 2, 7, 99.1f, 38.1f),
            LabelLayout("12 per A4 (100 x 44 mm)", 2, 6, 99.1f, 44f), LabelLayout("8 per A4 (99 x 67 mm)", 2, 4, 99.1f, 67.7f),
        )

        /** A sheet that is cut into [columns] times [rows] equal labels. */
        fun own(columns: Int, rows: Int) = LabelLayout("", columns, rows, 210f / columns, 297f / rows)
    }
}

/** How labels are filled: [each] times the same one, beginning at place [start] of a sheet that was used before. [letters] makes the words larger or smaller. */
data class LabelLook(val each: Int = 1, val start: Int = 1, val border: Boolean = false, val letters: Float = 1f, val words: Boolean = true, val color: Int = Color.BLACK)

/** One label: what is written on it, and what its code says. A line like "Ward 5 | https://..." has both. */
data class LabelText(val words: String, val code: String) {
    companion object {
        fun of(line: String): LabelText {
            val parts = line.split('|', limit = 2).map { it.trim() }
            return if (parts.size == 2 && parts[1].isNotEmpty()) LabelText(parts[0], parts[1]) else LabelText(line.trim(), line.trim())
        }
    }
}

object Stationery {
    fun ruled(kind: RuledKind, color: Int, title: String, paper: PaperSize): List<CanvasPage> = listOf(
        CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
            val m = 12.mm
            val area = RectF(m, if (title.isBlank()) m else 26.mm, paper.widthPt - m, paper.heightPt - m)
            canvas.text(title, m, 12.mm, area.width(), 18f, Creations.shade(color, 0.75f), bold = true, maxLines = 1)
            val soft = Creations.shade(color, 1.55f)
            when (kind) {
                RuledKind.LINES -> lines(canvas, area, 8.mm, soft)
                RuledKind.GRID -> { lines(canvas, area, 5.mm, soft); columns(canvas, area, 5.mm, soft) }
                RuledKind.DOTS -> dots(canvas, area, soft)
                RuledKind.FOUR_LINE -> fourLine(canvas, area, color, soft)
                RuledKind.CORNELL -> cornell(canvas, area, color, soft)
                RuledKind.MUSIC -> music(canvas, area)
                RuledKind.CHECKLIST -> checklist(canvas, area, color, soft)
                RuledKind.WEEK -> week(canvas, area, color, soft)
            }
        },
    )

    private fun lines(canvas: Canvas, a: RectF, step: Float, color: Int) {
        val p = stroke(color, 0.6f)
        var y = a.top
        while (y <= a.bottom + 0.1f) { canvas.drawLine(a.left, y, a.right, y, p); y += step }
    }

    private fun columns(canvas: Canvas, a: RectF, step: Float, color: Int) {
        val p = stroke(color, 0.6f)
        var x = a.left
        while (x <= a.right + 0.1f) { canvas.drawLine(x, a.top, x, a.bottom, p); x += step }
    }

    private fun dots(canvas: Canvas, a: RectF, color: Int) {
        val p = fill(Creations.shade(color, 0.85f))
        var y = a.top
        while (y <= a.bottom) {
            var x = a.left
            while (x <= a.right) { canvas.drawCircle(x, y, 0.8f, p); x += 5.mm }
            y += 5.mm
        }
    }

    /** Red outer lines and blue inner lines, as used in school handwriting books. */
    private fun fourLine(canvas: Canvas, a: RectF, color: Int, soft: Int) {
        var y = a.top + 2.mm
        while (y + 15.mm <= a.bottom) {
            for (i in 0..3) canvas.drawLine(a.left, y + i * 4.5f.mm, a.right, y + i * 4.5f.mm, stroke(if (i == 0 || i == 3) color else soft, 0.7f))
            y += 20.mm
        }
    }

    private fun cornell(canvas: Canvas, a: RectF, color: Int, soft: Int) {
        val split = a.left + a.width() * 0.3f
        val summary = a.bottom - 45.mm
        lines(canvas, RectF(split, a.top + 8.mm, a.right, summary), 8.mm, soft)
        val p = stroke(color, 1.2f)
        canvas.drawLine(split, a.top, split, summary, p)
        canvas.drawLine(a.left, summary, a.right, summary, p)
        for ((text, x, y) in listOf(Triple("Key words", a.left, a.top), Triple("Notes", split + 3.mm, a.top), Triple("Summary", a.left, summary + 2.mm))) {
            canvas.text(text, x, y, 60.mm, 10f, color, bold = true)
        }
    }

    private fun music(canvas: Canvas, a: RectF) {
        val p = stroke(Color.DKGRAY, 0.6f)
        var y = a.top + 4.mm
        while (y + 8.mm <= a.bottom) {
            for (i in 0..4) canvas.drawLine(a.left, y + i * 2.mm, a.right, y + i * 2.mm, p)
            canvas.drawLine(a.left, y, a.left, y + 8.mm, p)
            canvas.drawLine(a.right, y, a.right, y + 8.mm, p)
            y += 20.mm
        }
    }

    private fun checklist(canvas: Canvas, a: RectF, color: Int, soft: Int) {
        var y = a.top + 3.mm
        while (y + 8.mm <= a.bottom) {
            canvas.drawRoundRect(RectF(a.left, y, a.left + 5.5f.mm, y + 5.5f.mm), 1.2f.mm, 1.2f.mm, stroke(color, 1.1f))
            canvas.drawLine(a.left + 9.mm, y + 6.mm, a.right, y + 6.mm, stroke(soft, 0.7f))
            y += 11.mm
        }
    }

    private fun week(canvas: Canvas, a: RectF, color: Int, soft: Int) {
        val gap = 4.mm
        val w = (a.width() - gap) / 2
        val h = (a.height() - 3 * gap) / 4
        for (i in 0..7) {
            val x = a.left + i % 2 * (w + gap)
            val y = a.top + i / 2 * (h + gap)
            val box = RectF(x, y, x + w, y + h)
            canvas.drawRoundRect(box, 3.mm, 3.mm, stroke(soft, 1f))
            val name = if (i == 7) "Notes" else DayOfWeek.of(i + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())
            canvas.text(name, x + 4.mm, y + 3.mm, w - 8.mm, 12f, color, bold = true, maxLines = 1)
            lines(canvas, RectF(x + 4.mm, y + 16.mm, x + w - 4.mm, y + h - 4.mm), 8.mm, soft)
        }
    }

    /** Label sheets. [entries] repeat to fill the sheet when [fillSheet] is on. */
    fun labels(entries: List<String>, layout: LabelLayout, code: CodeKind, fillSheet: Boolean, paper: PaperSize, look: LabelLook = LabelLook()): List<CanvasPage> {
        val perSheet = layout.columns * layout.rows
        val used = (look.start - 1).coerceIn(0, perSheet - 1)
        val texts = entries.map(LabelText::of).flatMap { t -> List(look.each.coerceAtLeast(1)) { t } }
        val items = List<LabelText?>(used) { null } + if (fillSheet) List(perSheet - used) { texts[it % texts.size] } else texts
        val w = layout.widthMm.mm
        val h = layout.heightMm.mm
        val left = (paper.widthPt - layout.columns * w) / 2
        val top = (paper.heightPt - layout.rows * h) / 2
        val codes = texts.map { it.code }.distinct().associateWith { encode(it, code) }
        return items.chunked(perSheet).map { group ->
            CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
                group.forEachIndexed { i, text ->
                    val x = left + i % layout.columns * w
                    val y = top + i / layout.columns * h
                    if (text != null) label(canvas, RectF(x, y, x + w, y + h), text.words, codes[text.code], code, look)
                }
            }
        }
    }

    private fun label(canvas: Canvas, a: RectF, text: String, matrix: BitMatrix?, code: CodeKind, look: LabelLook) {
        val pad = minOf(2.5f.mm, a.height() * 0.08f)
        val size = (a.height() * 0.16f).coerceIn(6f, 14f) * look.letters
        if (look.border) canvas.drawRoundRect(RectF(a).apply { inset(0.8f.mm, 0.8f.mm) }, 1.5f.mm, 1.5f.mm, stroke(look.color, 0.8f))
        if (matrix == null) {
            canvas.text(text, a.left + pad, a.top + pad, a.width() - 2 * pad, size * 1.2f, look.color, bold = true, align = Layout.Alignment.ALIGN_CENTER, maxLines = 5)
        } else if (code == CodeKind.QR) {
            val side = minOf(a.height() - 2 * pad, if (look.words) a.width() * 0.45f else a.width() - 2 * pad)
            val x = if (look.words) a.left + pad else a.centerX() - side / 2
            bars(canvas, matrix, RectF(x, a.centerY() - side / 2, x + side, a.centerY() + side / 2))
            if (look.words) canvas.text(text, a.left + 2 * pad + side, a.centerY() - side / 2, a.width() - 3 * pad - side, size, look.color, bold = true, maxLines = 5)
        } else {
            bars(canvas, matrix, RectF(a.left + 2 * pad, a.top + pad, a.right - 2 * pad, a.bottom - pad - if (look.words) size * 1.4f else 0f))
            if (look.words) canvas.text(text, a.left + pad, a.bottom - pad - size * 1.2f, a.width() - 2 * pad, size, look.color, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1)
        }
    }

    /** Codes are drawn as shapes, so they stay sharp at any resolution. */
    private fun bars(canvas: Canvas, m: BitMatrix, area: RectF) {
        val black = fill(Color.BLACK).apply { isAntiAlias = false }
        val sx = area.width() / m.width
        val sy = area.height() / m.height
        for (y in 0 until m.height) {
            var x = 0
            while (x < m.width) {
                if (!m[x, y]) { x++; continue }
                val start = x
                while (x < m.width && m[x, y]) x++
                canvas.drawRect(area.left + start * sx, area.top + y * sy, area.left + x * sx, area.top + (y + 1) * sy, black)
            }
        }
    }

    /** False when [text] does not fit this kind of code, for example letters in an EAN-13 number. */
    fun canEncode(text: String, code: CodeKind): Boolean = encode(text, code) != null

    /** The dark and the light fields of a code, row by row. Null when [text] does not fit. */
    fun pattern(text: String, code: CodeKind): Array<BooleanArray>? = encode(text, code)?.let { m -> Array(m.height) { y -> BooleanArray(m.width) { x -> m[x, y] } } }

    private fun encode(text: String, code: CodeKind): BitMatrix? {
        val format = when (code) {
            CodeKind.QR -> BarcodeFormat.QR_CODE
            CodeKind.CODE_128 -> BarcodeFormat.CODE_128
            CodeKind.EAN_13 -> BarcodeFormat.EAN_13
            CodeKind.NONE -> return null
        }
        return try {
            MultiFormatWriter().encode(text, format, 0, if (format == BarcodeFormat.QR_CODE) 0 else 1, mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8"))
        } catch (_: WriterException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
