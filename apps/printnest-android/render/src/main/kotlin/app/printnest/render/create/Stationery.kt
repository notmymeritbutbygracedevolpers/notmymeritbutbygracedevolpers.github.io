package app.printnest.render.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.text.Layout
import app.printnest.core.model.PaperSize
import app.printnest.render.CanvasPage
import app.printnest.render.ImageTools
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import java.time.DayOfWeek
import java.time.YearMonth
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
            LabelLayout("12 per A4 (100 x 44 mm)", 2, 6, 99.1f, 44f), LabelLayout("8 per A4 (99 x 67 mm)", 2, 4, 99.1f, 67.7f),
        )
    }
}

object Stationery {
    /** One month per page, with an optional picture on the upper half. */
    fun calendar(months: List<YearMonth>, picture: Bitmap?, weekStart: DayOfWeek, color: Int, paper: PaperSize, locale: Locale): List<CanvasPage> = months.map { month ->
        CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
            val margin = 12.mm
            val w = paper.widthPt - 2 * margin
            var top = margin
            if (picture != null) {
                val area = RectF(margin, top, margin + w, paper.heightPt * 0.45f)
                ImageTools.drawInto(canvas, picture, area, fill = true)
                top = area.bottom + 8.mm
            }
            canvas.text(month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale), margin, top, w * 0.7f, 30f, color, bold = true, maxLines = 1)
            canvas.text(month.year.toString(), margin, top + 6f, w, 22f, Color.DKGRAY, align = Layout.Alignment.ALIGN_OPPOSITE, maxLines = 1)
            top += 18.mm
            monthGrid(canvas, month, weekStart, RectF(margin, top, margin + w, paper.heightPt - margin), color, locale)
        }
    }

    private fun monthGrid(canvas: Canvas, month: YearMonth, weekStart: DayOfWeek, area: RectF, color: Int, locale: Locale) {
        val cell = area.width() / 7
        val head = 8.mm
        val blanks = (month.atDay(1).dayOfWeek.value - weekStart.value + 7) % 7
        val rows = (blanks + month.lengthOfMonth() + 6) / 7
        val rowH = (area.height() - head) / rows
        canvas.drawRoundRect(RectF(area.left, area.top, area.right, area.top + head), 2.mm, 2.mm, fill(color))
        for (d in 0..6) {
            val name = weekStart.plus(d.toLong()).getDisplayName(TextStyle.SHORT, locale)
            canvas.text(name, area.left + d * cell, area.top + 2.mm, cell, 10f, Color.WHITE, bold = true, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1)
        }
        val line = stroke(Color.rgb(205, 208, 220), 0.5f)
        for (day in 1..month.lengthOfMonth()) {
            val slot = blanks + day - 1
            val x = area.left + slot % 7 * cell
            val y = area.top + head + slot / 7 * rowH
            canvas.drawRect(x, y, x + cell, y + rowH, line)
            val sunday = month.atDay(day).dayOfWeek == DayOfWeek.SUNDAY
            canvas.text(day.toString(), x + 2.mm, y + 1.5f.mm, cell - 3.mm, 14f, if (sunday) color else Color.BLACK, bold = true, maxLines = 1)
        }
    }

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
    fun labels(entries: List<String>, layout: LabelLayout, code: CodeKind, fillSheet: Boolean, paper: PaperSize): List<CanvasPage> {
        val perSheet = layout.columns * layout.rows
        val items = if (fillSheet) List(perSheet) { entries[it % entries.size] } else entries
        val w = layout.widthMm.mm
        val h = layout.heightMm.mm
        val left = (paper.widthPt - layout.columns * w) / 2
        val top = (paper.heightPt - layout.rows * h) / 2
        val codes = items.distinct().associateWith { encode(it, code) }
        return items.chunked(perSheet).map { group ->
            CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
                group.forEachIndexed { i, text ->
                    label(canvas, RectF(left + i % layout.columns * w, top + i / layout.columns * h, left + (i % layout.columns + 1) * w, top + (i / layout.columns + 1) * h), text, codes[text], code)
                }
            }
        }
    }

    private fun label(canvas: Canvas, a: RectF, text: String, matrix: BitMatrix?, code: CodeKind) {
        val pad = 2.5f.mm
        val size = (a.height() * 0.16f).coerceIn(6f, 14f)
        if (matrix == null) {
            canvas.text(text, a.left + pad, a.top + pad, a.width() - 2 * pad, size * 1.2f, Color.BLACK, bold = true, align = Layout.Alignment.ALIGN_CENTER, maxLines = 5)
        } else if (code == CodeKind.QR) {
            val side = minOf(a.height() - 2 * pad, a.width() * 0.45f)
            bars(canvas, matrix, RectF(a.left + pad, a.centerY() - side / 2, a.left + pad + side, a.centerY() + side / 2))
            canvas.text(text, a.left + 2 * pad + side, a.centerY() - side / 2, a.width() - 3 * pad - side, size, Color.BLACK, bold = true, maxLines = 5)
        } else {
            bars(canvas, matrix, RectF(a.left + 2 * pad, a.top + pad, a.right - 2 * pad, a.bottom - pad - size * 1.4f))
            canvas.text(text, a.left + pad, a.bottom - pad - size * 1.2f, a.width() - 2 * pad, size, Color.BLACK, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1)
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
