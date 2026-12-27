package app.printnest.render.scan

import app.printnest.core.model.SizePt
import app.printnest.render.MarkKind
import app.printnest.render.PageMark
import app.printnest.render.Quad
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/** From a flat square to the four corners of a sheet that is seen at an angle, and back. */
private class Warp(corners: Quad) {
    private val there: DoubleArray
    private val back: DoubleArray

    init {
        val x = corners.xs.map { it.toDouble() }
        val y = corners.ys.map { it.toDouble() }
        val sx = x[0] - x[1] + x[2] - x[3]
        val sy = y[0] - y[1] + y[2] - y[3]
        val ax = x[1] - x[2]
        val ay = y[1] - y[2]
        val bx = x[3] - x[2]
        val by = y[3] - y[2]
        val area = ax * by - bx * ay
        val g = if (area == 0.0) 0.0 else (sx * by - bx * sy) / area
        val h = if (area == 0.0) 0.0 else (ax * sy - sx * ay) / area
        val m = doubleArrayOf(x[1] - x[0] + g * x[1], x[3] - x[0] + h * x[3], x[0], y[1] - y[0] + g * y[1], y[3] - y[0] + h * y[3], y[0], g, h, 1.0)
        there = m
        back = doubleArrayOf(
            m[4] * m[8] - m[5] * m[7], m[2] * m[7] - m[1] * m[8], m[1] * m[5] - m[2] * m[4],
            m[5] * m[6] - m[3] * m[8], m[0] * m[8] - m[2] * m[6], m[2] * m[3] - m[0] * m[5],
            m[3] * m[7] - m[4] * m[6], m[1] * m[6] - m[0] * m[7], m[0] * m[4] - m[1] * m[3],
        )
    }

    fun out(x: Float, y: Float) = through(there, x, y)
    fun into(x: Float, y: Float) = through(back, x, y)

    private fun through(m: DoubleArray, x: Float, y: Float): Pair<Float, Float> {
        val w = m[6] * x + m[7] * y + m[8]
        // Corners that lie on one line are no sheet of paper. Things simply stay where they are then.
        if (w == 0.0) return x to y
        return ((m[0] * x + m[1] * y + m[2]) / w).toFloat() to ((m[3] * x + m[4] * y + m[5]) / w).toFloat()
    }
}

/** How a page is cut out of its picture and turned. Places are parts from 0 to 1, of the picture or of the page as it is seen. */
class PageView(cut: Quad, private val turns: Int, width: Int, height: Int) {
    private val warp = Warp(cut)

    /** The size on which marks are measured. */
    val size: SizePt

    init {
        fun side(a: Int, b: Int) = hypot((cut.xs[a] - cut.xs[b]) * width, (cut.ys[a] - cut.ys[b]) * height)
        val w = max(side(0, 1), side(3, 2)).coerceAtLeast(1f)
        val h = max(side(1, 2), side(0, 3)).coerceAtLeast(1f)
        size = SizePt(ScanShelf.MARK_WIDTH, ScanShelf.MARK_WIDTH * if (turns % 2 == 0) h / w else w / h)
    }

    fun inPicture(x: Float, y: Float): Pair<Float, Float> {
        val (a, b) = (0 until turns.mod(4)).fold(x to y) { p, _ -> p.second to 1 - p.first }
        return warp.out(a, b)
    }

    fun onPage(x: Float, y: Float): Pair<Float, Float> = (0 until turns.mod(4)).fold(warp.into(x, y)) { p, _ -> 1 - p.second to p.first }
}

/** Keeps something that was written on a page on the same place of the paper when the page is cut or turned in another way. */
fun PageMark.carried(from: PageView, to: PageView): PageMark {
    fun at(x: Float, y: Float) = from.inPicture(x, y).let { (a, b) -> to.onPage(a, b) }
    val (x, y) = at((left + right) / 2, (top + bottom) / 2)
    // One small step to the right, as it lies on the new page. It tells how much larger things are now, and how far they are turned.
    val (nextX, nextY) = at((left + right) / 2 + STEP, (top + bottom) / 2)
    val dx = (nextX - x) * to.size.width
    val dy = (nextY - y) * to.size.height
    val scale = hypot(dx, dy) / (STEP * from.size.width)
    val turn = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    fun line(height: Float) = copy(kind = MarkKind.LINE, points = listOf(at(left, height), at(right, height)).flatMap { it.toList() }, size = size * scale)
    return when {
        kind in UPRIGHT -> {
            val w = (right - left) * from.size.width * scale / to.size.width / 2
            val h = (bottom - top) * from.size.height * scale / to.size.height / 2
            copy(points = listOf(x - w, y - h, x + w, y + h), size = size * scale, angle = (angle + turn + 540).mod(360f) - 180)
        }
        // These two are drawn from left to right. On a turned page they are lines like any other.
        kind == MarkKind.UNDERLINE && abs(turn) > 1 -> line(bottom)
        kind == MarkKind.STRIKE && abs(turn) > 1 -> line((top + bottom) / 2)
        else -> copy(points = points.chunked(2).flatMap { (a, b) -> at(a, b).toList() }, size = size * scale)
    }
}

/** What has an upper side, and so an angle of its own. */
private val UPRIGHT = setOf(MarkKind.TEXT, MarkKind.PICTURE, MarkKind.CHECK, MarkKind.CROSS)
private const val STEP = 0.01f
