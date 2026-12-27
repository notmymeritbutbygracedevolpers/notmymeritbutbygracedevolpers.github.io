package app.printnest.render.cover

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.printnest.core.design.Face
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverAlign
import app.printnest.core.policy.CoverStyle
import app.printnest.render.CanvasPage
import app.printnest.render.design.Typefaces
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws a policy cover the way a browser draws the original page, dot for dot: 794 x 1123 dots, each 1/96 inch.
 * A text hangs on its anchor and turns around it. It breaks into lines where the page ends, as it does in a browser.
 */
class CoverPainter(private val typefaces: Typefaces) {
    private class Row(val text: String, val x: Float, val y: Float)

    /** A text that has been set. [box] lies around the anchor, before turning. */
    private class Block(val rows: List<Row>, val box: RectF, val paint: TextPaint)

    private fun paint(style: CoverStyle) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = typefaces[if (style.bold) Face.INTER_BOLD else Face.INTER]
        textSize = style.size
        color = style.color
        hinting = Paint.HINTING_OFF
        letterSpacing = Cover.LETTER_SPACING
    }

    private fun letters(text: String): Int {
        val breaks = BreakIterator.getCharacterInstance().apply { setText(text) }
        var n = 0
        while (breaks.next() != BreakIterator.DONE) n++
        return n
    }

    /**
     * The width as a browser counts it, with the spacing after every letter, and how far the first letter has to be moved.
     * Android puts half of the spacing before a letter, and since version 15 none at the ends of a line.
     */
    private fun measure(text: String, paint: TextPaint): Pair<Float, Float> {
        if (text.isEmpty()) return 0f to 0f
        val step = Cover.LETTER_SPACING * paint.textSize
        val n = letters(text)
        paint.letterSpacing = 0f
        val plain = paint.measureText(text)
        paint.letterSpacing = Cover.LETTER_SPACING
        val spaced = paint.measureText(text)
        val halfBefore = abs(spaced - plain - n * step) < abs(spaced - plain - (n - 1) * step)
        return plain + n * step to if (halfBefore) -step / 2 else 0f
    }

    @android.annotation.SuppressLint("WrongConstant")
    private fun lines(text: String, paint: TextPaint, room: Float): List<String> = text.split('\n').flatMap { part ->
        if (measure(part, paint).first <= room) return@flatMap listOf(part)
        val layout = StaticLayout.Builder.obtain(part, 0, part.length, paint, ceil(room).toInt().coerceAtLeast(1)).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).build()
        (0 until layout.lineCount).map { part.substring(layout.getLineStart(it), layout.getLineEnd(it)).trimEnd() }
    }

    private fun set(text: String, style: CoverStyle, guide: Boolean): Block {
        val paint = paint(style)
        // The box starts at the left end of the anchor and may reach the edge of the page, whatever the alignment is.
        val room = if (style.border) Float.MAX_VALUE else (Cover.WIDTH - style.left / 100 * Cover.WIDTH - if (guide) 2 * (GUIDE_PAD + GUIDE_LINE) else 0f).coerceAtLeast(style.size)
        val lines = lines(text, paint, room)
        val wide = lines.size > text.count { it == '\n' } + 1
        val widths = lines.map { measure(it, paint) }
        val inner = if (wide) maxOf(room, widths.maxOf { it.first }) else widths.maxOfOrNull { it.first } ?: 0f
        val step = style.size * style.lineHeight
        val padX = if (style.border) Cover.BORDER_PAD_X + Cover.BORDER else if (guide) GUIDE_PAD + GUIDE_LINE else 0f
        val padY = if (style.border) Cover.BORDER_PAD_Y + Cover.BORDER else if (guide) GUIDE_PAD + GUIDE_LINE else 0f
        val w = inner + 2 * padX
        val h = lines.size * step + 2 * padY
        val left = when (style.align) {
            CoverAlign.LEFT -> 0f
            CoverAlign.CENTER -> -w / 2
            CoverAlign.RIGHT -> -w
        }
        val face = Face.INTER
        // Browsers round these two to whole dots.
        val up = (face.up * style.size).roundToInt()
        val down = (face.down * style.size).roundToInt()
        val rows = lines.mapIndexed { i, line ->
            val (width, shift) = widths[i]
            val x = when (style.align) {
                CoverAlign.LEFT -> 0f
                CoverAlign.CENTER -> (inner - width) / 2
                CoverAlign.RIGHT -> inner - width
            }
            Row(line, left + padX + x + shift, -h / 2 + padY + i * step + (step - up - down) / 2 + up)
        }
        return Block(rows, RectF(left, -h / 2, left + w, h / 2), paint)
    }

    /** Draws the cover on a page of 794 x 1123 dots, made [scale] times as large. [guides] shows the box of every text. */
    fun draw(canvas: Canvas, cover: Cover, scale: Float, background: Bitmap? = null, guides: Boolean = false) {
        canvas.save()
        canvas.scale(scale, scale)
        if (background != null) {
            // Like "cover" in a browser: the picture fills the page, what sticks out is cut off.
            val f = maxOf(Cover.WIDTH / background.width.toFloat(), Cover.HEIGHT / background.height.toFloat())
            val w = background.width * f
            val h = background.height * f
            canvas.save()
            canvas.clipRect(0, 0, Cover.WIDTH, Cover.HEIGHT)
            canvas.drawBitmap(background, null, RectF((Cover.WIDTH - w) / 2, (Cover.HEIGHT - h) / 2, (Cover.WIDTH + w) / 2, (Cover.HEIGHT + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        for ((text, style) in cover.parts) {
            if (text.isBlank()) continue
            val block = set(text, style, guides && !style.border)
            canvas.save()
            canvas.translate(style.left / 100 * Cover.WIDTH, style.top / 100 * Cover.HEIGHT)
            canvas.rotate(style.angle)
            if (style.border) {
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = Cover.BORDER; color = style.color }
                val half = Cover.BORDER / 2
                canvas.drawRoundRect(RectF(block.box).apply { inset(half, half) }, Cover.BORDER_RADIUS - half, Cover.BORDER_RADIUS - half, line)
            } else if (guides) {
                val area = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66D3E3FD }
                canvas.drawRoundRect(block.box, 12f, 12f, area)
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = GUIDE_LINE; color = 0xFF0B57D0.toInt(); pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f) }
                canvas.drawRoundRect(RectF(block.box).apply { inset(1f, 1f) }, 11f, 11f, line)
            }
            block.rows.forEach { canvas.drawText(it.text, it.x, it.y, block.paint) }
            canvas.restore()
        }
        canvas.restore()
    }

    /** The four corners of each part on the page, for picking and moving parts with a finger. Empty parts have none. */
    fun corners(cover: Cover): List<FloatArray?> = cover.parts.map { (text, style) ->
        if (text.isBlank()) return@map null
        val b = set(text, style, guide = false).box
        val t = Math.toRadians(style.angle.toDouble())
        val x = style.left / 100 * Cover.WIDTH
        val y = style.top / 100 * Cover.HEIGHT
        listOf(b.left to b.top, b.right to b.top, b.right to b.bottom, b.left to b.bottom).flatMap { (px, py) -> listOf((x + px * cos(t) - py * sin(t)).toFloat(), (y + px * sin(t) + py * cos(t)).toFloat()) }.toFloatArray()
    }

    /** One A4 page at its real size. */
    fun page(cover: Cover, background: Bitmap? = null) = CanvasPage(PAGE_W, PAGE_H) { canvas -> draw(canvas, cover, POINTS, background) }

    fun picture(cover: Cover, width: Int, background: Bitmap? = null, guides: Boolean = false): Bitmap {
        val scale = width / Cover.WIDTH.toFloat()
        val bitmap = Bitmap.createBitmap(width, (Cover.HEIGHT * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.WHITE)
        draw(Canvas(bitmap), cover, scale, background, guides)
        return bitmap
    }

    companion object {
        const val PAGE_W = 595.28f
        const val PAGE_H = 841.89f

        /** One dot is 1/96 inch, three quarters of a point. */
        const val POINTS = 0.75f
        private const val GUIDE_PAD = 8f
        private const val GUIDE_LINE = 2f

        /** True when the point lies inside the four [corners], or up to [slack] dots beside them. */
        fun holds(corners: FloatArray, x: Float, y: Float, slack: Float): Boolean {
            var inside = true
            var nearest = Float.MAX_VALUE
            for (i in 0..3) {
                val ax = corners[2 * i]
                val ay = corners[2 * i + 1]
                val bx = corners[(2 * i + 2) % 8]
                val by = corners[(2 * i + 3) % 8]
                if ((bx - ax) * (y - ay) - (by - ay) * (x - ax) < 0) inside = false
                val long = (bx - ax) * (bx - ax) + (by - ay) * (by - ay)
                val t = if (long == 0f) 0f else (((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / long).coerceIn(0f, 1f)
                nearest = min(nearest, kotlin.math.hypot(ax + t * (bx - ax) - x, ay + t * (by - ay) - y))
            }
            return inside || nearest <= slack
        }

        fun typefaceOf(typefaces: Typefaces, bold: Boolean): Typeface = typefaces[if (bold) Face.INTER_BOLD else Face.INTER]
    }
}
