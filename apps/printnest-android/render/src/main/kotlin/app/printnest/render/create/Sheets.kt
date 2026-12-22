package app.printnest.render.create

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import app.printnest.core.model.POINTS_PER_MM
import app.printnest.core.model.PaperSize
import app.printnest.render.CanvasPage
import app.printnest.render.ImageTools
import kotlin.math.floor
import kotlin.math.min

internal val Float.mm: Float get() = this * POINTS_PER_MM
internal val Int.mm: Float get() = this * POINTS_PER_MM

internal fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

internal fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color
    style = Paint.Style.STROKE
    strokeWidth = width
}

/** Draws wrapped text and returns its height. Text that does not fit in [maxLines] ends with an ellipsis. */
internal fun Canvas.text(
    text: String, x: Float, y: Float, width: Float, size: Float, color: Int,
    bold: Boolean = false, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, maxLines: Int = 100, serif: Boolean = false,
): Float {
    if (text.isBlank() || width < 1f) return 0f
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color
        textSize = size
        typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
        .setAlignment(align).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
    save()
    translate(x, y)
    layout.draw(this)
    restore()
    return layout.height.toFloat()
}

/** Identical boxes on a sheet, centred, with cut marks between them. Sizes are exact: one millimetre is one millimetre. */
class CutGrid(val paper: PaperSize, val itemW: Float, val itemH: Float, gapMm: Float, marginMm: Float) {
    private val gap = gapMm.mm
    val columns: Int = floor((paper.widthPt - 2 * marginMm.mm + gap + 0.01f) / (itemW + gap)).toInt().coerceAtLeast(1)
    val rows: Int = floor((paper.heightPt - 2 * marginMm.mm + gap + 0.01f) / (itemH + gap)).toInt().coerceAtLeast(1)
    val perSheet: Int = columns * rows
    private val left = (paper.widthPt - columns * itemW - (columns - 1) * gap) / 2
    private val top = (paper.heightPt - rows * itemH - (rows - 1) * gap) / 2

    fun cell(index: Int): RectF {
        val x = left + index % columns * (itemW + gap)
        val y = top + index / columns * (itemH + gap)
        return RectF(x, y, x + itemW, y + itemH)
    }

    fun drawCutLines(canvas: Canvas, count: Int) {
        val line = stroke(Color.rgb(170, 170, 170), 0.35f).apply { pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f) }
        for (i in 0 until min(count, perSheet)) canvas.drawRect(cell(i), line)
    }

    fun pages(count: Int, cutLines: Boolean, draw: (Canvas, RectF, Int) -> Unit): List<CanvasPage> =
        (0 until count).chunked(perSheet).map { items ->
            CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
                items.forEachIndexed { slot, item -> draw(canvas, cell(slot), item) }
                if (cutLines) drawCutLines(canvas, items.size)
            }
        }
}

data class PassportSize(val label: String, val widthMm: Float, val heightMm: Float) {
    companion object {
        val ALL = listOf(
            PassportSize("Passport 35 x 45 mm (India, UK, Schengen)", 35f, 45f),
            PassportSize("Passport 2 x 2 in (USA, OCI)", 50.8f, 50.8f),
            PassportSize("Stamp size 20 x 25 mm", 20f, 25f),
            PassportSize("PAN card 25 x 35 mm", 25f, 35f),
            PassportSize("China 33 x 48 mm", 33f, 48f),
            PassportSize("Canada 50 x 70 mm", 50f, 70f),
        )
    }
}

enum class CardDesign(val label: String) { BAND("Colour band"), CORNER("Corner arc"), SPLIT("Split"), DOTS("Halftone") }

data class CardDetails(
    val name: String = "", val role: String = "", val organisation: String = "", val phone: String = "",
    val email: String = "", val website: String = "", val address: String = "",
)

enum class PostcardDesign(val label: String) { FULL("Full picture"), FRAME("White frame"), STRIP("Picture and message") }

data class ContactRow(val name: String, val phones: List<String>, val email: String)

/** Every printable that is made inside the app. All designs are original to PrintNest. */
object Creations {
    const val CARD_W_MM = 90f
    const val CARD_H_MM = 54f
    const val ID_W_MM = 85.6f
    const val ID_H_MM = 53.98f

    /** [perSheet] pictures on each page: 1, 2, 4, 6 or 9. */
    fun collage(pictures: List<Bitmap>, perSheet: Int, paper: PaperSize, gapMm: Float, fill: Boolean, rounded: Boolean): List<CanvasPage> {
        val landscape = perSheet == 2
        val w = if (landscape) paper.heightPt else paper.widthPt
        val h = if (landscape) paper.widthPt else paper.heightPt
        val (cols, rows) = when (perSheet) { 2 -> 2 to 1; 4 -> 2 to 2; 6 -> 2 to 3; 9 -> 3 to 3; else -> 1 to 1 }
        val gap = gapMm.mm
        val margin = maxOf(gap, 5.mm)
        val cellW = (w - 2 * margin - gap * (cols - 1)) / cols
        val cellH = (h - 2 * margin - gap * (rows - 1)) / rows
        return pictures.chunked(cols * rows).map { group ->
            CanvasPage(w, h) { canvas ->
                group.forEachIndexed { i, bitmap ->
                    val x = margin + i % cols * (cellW + gap)
                    val y = margin + i / cols * (cellH + gap)
                    val area = RectF(x, y, x + cellW, y + cellH)
                    if (rounded && fill) picture(canvas, bitmap, area, 5.mm) else ImageTools.drawInto(canvas, bitmap, area, fill)
                }
            }
        }
    }

    /** A picture with round corners. */
    private fun picture(canvas: Canvas, bitmap: Bitmap, area: RectF, radius: Float) {
        val path = Path().apply { addRoundRect(area, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        ImageTools.drawInto(canvas, bitmap, area, fill = true)
        canvas.restore()
    }

    fun passport(photo: Bitmap, size: PassportSize, copies: Int, paper: PaperSize, border: Boolean): List<CanvasPage> {
        val grid = CutGrid(paper, size.widthMm.mm, size.heightMm.mm, gapMm = 3f, marginMm = 5f)
        return grid.pages(copies, cutLines = true) { canvas, area, _ ->
            ImageTools.drawInto(canvas, photo, area, fill = true)
            if (border) canvas.drawRect(area, stroke(Color.BLACK, 0.5f))
        }
    }

    /** Both sides of an identity card at real size on one page. */
    fun idCard(front: Bitmap, back: Bitmap?, paper: PaperSize, enlarge: Boolean): List<CanvasPage> {
        val scale = if (enlarge) 1.5f else 1f
        val w = ID_W_MM.mm * scale
        val h = ID_H_MM.mm * scale
        val sides = listOfNotNull(front, back)
        return listOf(
            CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
                val gap = 12.mm
                var y = (paper.heightPt - sides.size * h - (sides.size - 1) * gap) / 3
                for (side in sides) {
                    val area = RectF((paper.widthPt - w) / 2, y, (paper.widthPt + w) / 2, y + h)
                    picture(canvas, side, area, 3.mm * scale)
                    canvas.drawRoundRect(area, 3.mm * scale, 3.mm * scale, stroke(Color.LTGRAY, 0.5f))
                    y += h + gap
                }
            },
        )
    }

    fun businessCards(details: CardDetails, design: CardDesign, color: Int, copies: Int, paper: PaperSize): List<CanvasPage> {
        val grid = CutGrid(paper, CARD_W_MM.mm, CARD_H_MM.mm, gapMm = 0f, marginMm = 5f)
        return grid.pages(copies, cutLines = true) { canvas, area, _ ->
            canvas.save()
            canvas.clipRect(area)
            canvas.translate(area.left, area.top)
            card(canvas, area.width(), area.height(), details, design, color)
            canvas.restore()
        }
    }

    fun card(canvas: Canvas, w: Float, h: Float, d: CardDetails, design: CardDesign, color: Int) {
        canvas.drawRect(0f, 0f, w, h, fill(Color.WHITE))
        val ink = Color.rgb(28, 27, 46)
        val lines = listOf(d.phone, d.email, d.website, d.address).filter { it.isNotBlank() }.joinToString("\n")
        val pad = 6.mm
        when (design) {
            CardDesign.BAND -> {
                canvas.drawRect(0f, 0f, w, 17.mm, fill(color))
                canvas.drawRect(0f, 17.mm, w, 18.2f.mm, fill(shade(color, 0.7f)))
                canvas.text(d.name, pad, 4.mm, w - 2 * pad, 15f, Color.WHITE, bold = true, maxLines = 1)
                canvas.text(d.role, pad, 11.2f.mm, w - 2 * pad, 8f, Color.WHITE, maxLines = 1)
                canvas.text(d.organisation, pad, 21.mm, w - 2 * pad, 10f, color, bold = true, maxLines = 1)
                canvas.text(lines, pad, 27.mm, w - 2 * pad, 8f, ink, maxLines = 6)
            }
            CardDesign.CORNER -> {
                canvas.drawCircle(w, 0f, 27.mm, fill(color))
                canvas.drawCircle(w, 0f, 18.mm, fill(shade(color, 1.35f)))
                canvas.drawCircle(w, 0f, 9.mm, fill(Color.WHITE))
                canvas.text(d.name, pad, 9.mm, w * 0.62f, 15f, ink, bold = true, maxLines = 2)
                canvas.text(listOf(d.role, d.organisation).filter { it.isNotBlank() }.joinToString("\n"), pad, 21.mm, w * 0.62f, 8.5f, color, bold = true, maxLines = 2)
                canvas.text(lines, pad, 31.mm, w - 2 * pad, 8f, ink, maxLines = 5)
            }
            CardDesign.SPLIT -> {
                canvas.drawRect(0f, 0f, w * 0.36f, h, fill(color))
                val initials = d.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
                canvas.text(initials, 0f, h / 2 - 15f, w * 0.36f, 26f, Color.WHITE, bold = true, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1)
                val x = w * 0.36f + 5.mm
                canvas.text(d.name, x, 7.mm, w - x - 4.mm, 13f, ink, bold = true, maxLines = 2)
                canvas.text(listOf(d.role, d.organisation).filter { it.isNotBlank() }.joinToString("\n"), x, 19.mm, w - x - 4.mm, 8f, color, bold = true, maxLines = 2)
                canvas.text(lines, x, 28.mm, w - x - 4.mm, 7.5f, ink, maxLines = 6)
            }
            CardDesign.DOTS -> {
                val dot = fill(color)
                for (row in 0..9) for (col in 0..7) {
                    val r = (8 - col) * 0.22f
                    if (r > 0) canvas.drawCircle(w - 3.mm - col * 3.4f.mm, 3.mm + row * 5.4f.mm, r.mm, dot)
                }
                canvas.text(d.organisation, pad, 6.mm, w * 0.6f, 9f, color, bold = true, maxLines = 1)
                canvas.text(d.name, pad, 13.mm, w * 0.62f, 15f, ink, bold = true, maxLines = 2)
                canvas.text(d.role, pad, 25.mm, w * 0.62f, 8.5f, ink, maxLines = 1)
                canvas.text(lines, pad, 32.mm, w * 0.66f, 8f, ink, maxLines = 5)
            }
        }
    }

    fun postcard(photo: Bitmap?, title: String, message: String, design: PostcardDesign, color: Int, paper: PaperSize): List<CanvasPage> {
        val w = maxOf(paper.widthPt, paper.heightPt)
        val h = minOf(paper.widthPt, paper.heightPt)
        return listOf(
            CanvasPage(w, h) { canvas ->
                when (design) {
                    PostcardDesign.FULL -> {
                        area(canvas, photo, RectF(0f, 0f, w, h), color)
                        if (title.isNotBlank()) {
                            canvas.drawRect(0f, h - 20.mm, w, h, fill(Color.argb(150, 0, 0, 0)))
                            canvas.text(title, 8.mm, h - 16.mm, w - 16.mm, 24f, Color.WHITE, bold = true, maxLines = 1)
                        }
                    }
                    PostcardDesign.FRAME -> {
                        canvas.drawRect(0f, 0f, w, h, fill(Color.WHITE))
                        area(canvas, photo, RectF(7.mm, 7.mm, w - 7.mm, h - 22.mm), color)
                        canvas.text(title, 7.mm, h - 18.mm, w - 14.mm, 20f, shade(color, 0.7f), bold = true, align = Layout.Alignment.ALIGN_CENTER, maxLines = 1, serif = true)
                    }
                    PostcardDesign.STRIP -> {
                        canvas.drawRect(0f, 0f, w, h, fill(Color.WHITE))
                        area(canvas, photo, RectF(0f, 0f, w * 0.5f, h), color)
                        canvas.drawRect(w * 0.5f, 0f, w * 0.5f + 2.mm, h, fill(color))
                        val used = canvas.text(title, w * 0.5f + 8.mm, 9.mm, w * 0.5f - 14.mm, 18f, shade(color, 0.7f), bold = true, maxLines = 3)
                        canvas.text(message, w * 0.5f + 8.mm, 12.mm + used, w * 0.5f - 14.mm, 11f, Color.rgb(40, 40, 50), maxLines = 14)
                    }
                }
            },
        )
    }

    private fun area(canvas: Canvas, photo: Bitmap?, area: RectF, color: Int) {
        if (photo != null) {
            ImageTools.drawInto(canvas, photo, area, fill = true)
            return
        }
        canvas.save()
        canvas.clipRect(area)
        canvas.drawRect(area, fill(color))
        val pale = fill(shade(color, 1.35f))
        canvas.drawCircle(area.left + area.width() * 0.78f, area.top + area.height() * 0.3f, area.height() * 0.17f, fill(Color.rgb(255, 214, 64)))
        val hill = Path().apply {
            moveTo(area.left, area.bottom)
            lineTo(area.left, area.top + area.height() * 0.72f)
            cubicTo(area.left + area.width() * 0.3f, area.top + area.height() * 0.45f, area.left + area.width() * 0.55f, area.top + area.height() * 0.95f, area.right, area.top + area.height() * 0.6f)
            lineTo(area.right, area.bottom)
            close()
        }
        canvas.drawPath(hill, pale)
        canvas.restore()
    }

    fun contacts(rows: List<ContactRow>, title: String, paper: PaperSize, color: Int): List<CanvasPage> {
        val margin = 15.mm
        val top = 30.mm
        val rowH = 11.mm
        val perPage = ((paper.heightPt - top - margin - 8.mm) / rowH).toInt().coerceAtLeast(1)
        val groups = rows.chunked(perPage)
        return groups.mapIndexed { p, group ->
            CanvasPage(paper.widthPt, paper.heightPt) { canvas ->
                val w = paper.widthPt - 2 * margin
                canvas.text(title, margin, 13.mm, w, 18f, Color.BLACK, bold = true, maxLines = 1)
                canvas.drawRect(margin, 23.mm, margin + w, 24.mm, fill(color))
                group.forEachIndexed { i, row ->
                    val y = top + i * rowH
                    if (i % 2 == 1) canvas.drawRect(margin, y - 1.5f.mm, margin + w, y + rowH - 1.5f.mm, fill(Color.rgb(244, 245, 250)))
                    canvas.text(row.name, margin + 2.mm, y, w * 0.36f, 10.5f, Color.BLACK, bold = true, maxLines = 2)
                    canvas.text(row.phones.joinToString("\n"), margin + w * 0.4f, y, w * 0.27f, 9.5f, Color.BLACK, maxLines = 2)
                    canvas.text(row.email, margin + w * 0.69f, y, w * 0.3f, 9f, Color.DKGRAY, maxLines = 2)
                }
                canvas.text("${p + 1} / ${groups.size}", margin, paper.heightPt - 11.mm, w, 8f, Color.GRAY, align = Layout.Alignment.ALIGN_CENTER)
            }
        }
    }

    /** Huge letters across several landscape sheets. */
    fun banner(text: String, paper: PaperSize, color: Int): List<CanvasPage> {
        val w = maxOf(paper.widthPt, paper.heightPt)
        val h = minOf(paper.widthPt, paper.heightPt)
        val margin = 8.mm
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { this.color = color; typeface = Typeface.DEFAULT_BOLD; textSize = 100f }
        val m = paint.fontMetrics
        paint.textSize = 100f * (h - 2 * margin) / (m.descent - m.ascent)
        val shown = text.ifBlank { " " }
        val total = paint.measureText(shown)
        val step = w - 2 * margin
        val count = kotlin.math.ceil(total / step).toInt().coerceIn(1, MAX_BANNER)
        return List(count) { i ->
            CanvasPage(w, h) { canvas ->
                canvas.save()
                canvas.clipRect(margin, 0f, w - margin, h)
                canvas.drawText(shown, margin - i * step + (count * step - total) / 2, margin - paint.fontMetrics.ascent, paint)
                canvas.restore()
                val mark = stroke(Color.LTGRAY, 0.4f)
                canvas.drawLine(w - margin, 0f, w - margin, h, mark)
            }
        }
    }

    fun shade(color: Int, factor: Float): Int = if (factor <= 1f) {
        Color.rgb((Color.red(color) * factor).toInt(), (Color.green(color) * factor).toInt(), (Color.blue(color) * factor).toInt())
    } else {
        val t = (factor - 1f).coerceIn(0f, 1f)
        fun up(v: Int) = (v + (255 - v) * t).toInt()
        Color.rgb(up(Color.red(color)), up(Color.green(color)), up(Color.blue(color)))
    }

    private const val MAX_BANNER = 40
}
