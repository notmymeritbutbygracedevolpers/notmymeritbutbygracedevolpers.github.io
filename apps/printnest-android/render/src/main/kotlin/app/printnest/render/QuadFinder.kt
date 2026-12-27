package app.printnest.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Corner points from 0 to 1 across the picture, clockwise from the top left. */
data class Quad(val xs: List<Float>, val ys: List<Float>) {
    fun moved(corner: Int, x: Float, y: Float): Quad = Quad(
        xs.mapIndexed { i, v -> if (i == corner) x.coerceIn(0f, 1f) else v },
        ys.mapIndexed { i, v -> if (i == corner) y.coerceIn(0f, 1f) else v },
    )

    /** The same cut when the picture is turned to the right, [times] quarters. The first corner is always the upper left one. */
    fun turned(times: Int = 1): Quad = (0 until times.mod(4)).fold(this) { q, _ -> Quad(List(4) { 1 - q.ys[(it + 3) % 4] }, List(4) { q.xs[(it + 3) % 4] }) }

    companion object {
        val FULL = Quad(listOf(0f, 1f, 1f, 0f), listOf(0f, 0f, 1f, 1f))
        fun inset(by: Float) = Quad(listOf(by, 1 - by, 1 - by, by), listOf(by, by, 1 - by, 1 - by))
    }
}

/**
 * Finds a sheet of paper in a photo. Edges vote for straight lines (a Hough transform), then the
 * four lines whose sides are best covered by real edges win. Returns null when nothing is clear enough.
 */
object QuadFinder {
    private class Line(val angle: Int, val rho: Int, val votes: Float) {
        val cos = cos(angle * PI / 180).toFloat()
        val sin = sin(angle * PI / 180).toFloat()
    }

    /** [grey] holds width x height values, 0 to 255. About 200 pixels on the long side is enough. */
    fun find(grey: IntArray, width: Int, height: Int): Quad? {
        if (width < MIN_SIDE || height < MIN_SIDE) return null
        val smooth = blur(blur(grey, width, height), width, height)
        val magnitude = FloatArray(width * height)
        val direction = IntArray(width * height)
        gradients(smooth, width, height, magnitude, direction)
        val limit = max(threshold(magnitude), MIN_GRADIENT)
        val edges = BooleanArray(magnitude.size) { magnitude[it] >= limit }
        val lines = lines(edges, magnitude, direction, width, height)
        // A line's angle is that of its normal: near 0 or 180 it runs up and down, near 90 it runs across.
        val across = lines.filter { it.angle in 90 - TILT..90 + TILT }
        val upright = lines.filter { it.angle <= TILT || it.angle >= 180 - TILT }
        return best(across, upright, edges, width, height)
    }

    private fun blur(src: IntArray, w: Int, h: Int): IntArray {
        val out = src.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            out[i] = (src[i - w - 1] + 2 * src[i - w] + src[i - w + 1] + 2 * src[i - 1] + 4 * src[i] + 2 * src[i + 1] + src[i + w - 1] + 2 * src[i + w] + src[i + w + 1]) / 16
        }
        return out
    }

    private fun gradients(g: IntArray, w: Int, h: Int, magnitude: FloatArray, direction: IntArray) {
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val dx = g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]
            val dy = g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]
            magnitude[i] = hypot(dx.toFloat(), dy.toFloat())
            direction[i] = ((atan2(dy.toFloat(), dx.toFloat()) * 180 / PI).roundToInt() + 360) % 180
        }
    }

    private fun threshold(magnitude: FloatArray): Float = magnitude.sortedArray()[(magnitude.size * 0.90f).toInt()]

    private fun lines(edges: BooleanArray, magnitude: FloatArray, direction: IntArray, w: Int, h: Int): List<Line> {
        val reach = hypot(w.toFloat(), h.toFloat()).roundToInt() + 1
        val rhos = 2 * reach + 1
        val votes = FloatArray(180 * rhos)
        val cosines = FloatArray(180) { cos(it * PI / 180).toFloat() }
        val sines = FloatArray(180) { sin(it * PI / 180).toFloat() }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (!edges[i]) continue
            val weight = min(magnitude[i], 400f) / 400f + 0.3f
            for (d in -SPREAD..SPREAD) {
                val a = (direction[i] + d + 180) % 180
                votes[a * rhos + (x * cosines[a] + y * sines[a]).roundToInt() + reach] += weight
            }
        }
        val need = min(w, h) * 0.12f
        val found = ArrayList<Line>()
        val order = votes.indices.filter { votes[it] >= need }.sortedByDescending { votes[it] }
        for (cell in order) {
            val candidate = Line(cell / rhos, cell % rhos - reach, votes[cell])
            if (found.none { same(it, candidate) }) found += candidate
            if (found.size == MAX_LINES) break
        }
        return found
    }

    private fun same(a: Line, b: Line): Boolean {
        val turn = abs(a.angle - b.angle)
        return if (turn <= 90) turn < 9 && abs(a.rho - b.rho) < 7 else 180 - turn < 9 && abs(a.rho + b.rho) < 7
    }

    private fun best(across: List<Line>, upright: List<Line>, edges: BooleanArray, w: Int, h: Int): Quad? {
        var winner: Quad? = null
        var top = MIN_SCORE
        for (i in across.indices) for (j in i + 1 until across.size) for (k in upright.indices) for (l in k + 1 until upright.size) {
            val quad = corners(across[i], across[j], upright[k], upright[l], w, h) ?: continue
            val area = area(quad)
            if (area < MIN_AREA) continue
            val support = (0..3).map { side(quad, it, edges, w, h) }
            if (support.min() < MIN_SIDE_SUPPORT) continue
            val score = support.average().toFloat() + area * 0.35f
            if (score > top) {
                top = score
                winner = quad
            }
        }
        return winner
    }

    private fun corners(a: Line, b: Line, c: Line, d: Line, w: Int, h: Int): Quad? {
        val points = listOf(cross(a, c), cross(a, d), cross(b, c), cross(b, d)).map { it ?: return null }
        if (points.any { (x, y) -> x < -w * OUTSIDE || x > w * (1 + OUTSIDE) || y < -h * OUTSIDE || y > h * (1 + OUTSIDE) }) return null
        val byHeight = points.sortedBy { it.second }
        val (tl, tr) = byHeight.take(2).sortedBy { it.first }
        val (bl, br) = byHeight.drop(2).sortedBy { it.first }
        val ordered = listOf(tl, tr, br, bl)
        if (!isConvex(ordered)) return null
        return Quad(ordered.map { (it.first / w).coerceIn(0f, 1f) }, ordered.map { (it.second / h).coerceIn(0f, 1f) })
    }

    private fun cross(a: Line, b: Line): Pair<Float, Float>? {
        val det = a.cos * b.sin - a.sin * b.cos
        if (abs(det) < 0.2f) return null
        return (a.rho * b.sin - b.rho * a.sin) / det to (a.cos * b.rho - b.cos * a.rho) / det
    }

    private fun isConvex(p: List<Pair<Float, Float>>): Boolean = (0..3).all { i ->
        val (ax, ay) = p[i]
        val (bx, by) = p[(i + 1) % 4]
        val (cx, cy) = p[(i + 2) % 4]
        (bx - ax) * (cy - by) - (by - ay) * (cx - bx) > 0
    }

    private fun area(q: Quad): Float = abs((0..3).map { i -> q.xs[i] * q.ys[(i + 1) % 4] - q.xs[(i + 1) % 4] * q.ys[i] }.sum()) / 2

    /** Share of a side that has a real edge under it. */
    private fun side(q: Quad, i: Int, edges: BooleanArray, w: Int, h: Int): Float {
        val n = (i + 1) % 4
        var hits = 0
        for (s in 0 until SAMPLES) {
            val t = (s + 0.5f) / SAMPLES
            val x = ((q.xs[i] + (q.xs[n] - q.xs[i]) * t) * w).roundToInt()
            val y = ((q.ys[i] + (q.ys[n] - q.ys[i]) * t) * h).roundToInt()
            val near = (-2..2).any { dy -> (-2..2).any { dx -> (x + dx) in 0 until w && (y + dy) in 0 until h && edges[(y + dy) * w + x + dx] } }
            if (near) hits++
        }
        return hits / SAMPLES.toFloat()
    }

    private const val MIN_SIDE = 24
    private const val MIN_GRADIENT = 36f
    private const val TILT = 32
    private const val SPREAD = 4
    private const val MAX_LINES = 18
    private const val OUTSIDE = 0.06f
    private const val MIN_AREA = 0.12f
    private const val MIN_SIDE_SUPPORT = 0.45f
    private const val MIN_SCORE = 0.62f
    private const val SAMPLES = 40
}
