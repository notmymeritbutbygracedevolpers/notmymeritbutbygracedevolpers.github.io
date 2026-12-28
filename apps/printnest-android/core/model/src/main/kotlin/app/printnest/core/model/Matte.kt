package app.printnest.core.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How much of each dot of a picture stays when its background is taken out: 0 is gone, 255 stays, hair lies in between. */
class Matte(val width: Int, val height: Int, private val dots: ByteArray = ByteArray(width * height)) {
    operator fun get(x: Int, y: Int): Int = dots[y * width + x].toInt() and 0xFF
    operator fun set(x: Int, y: Int, value: Int) { dots[y * width + x] = value.coerceIn(0, 255).toByte() }

    fun copy(): Matte = Matte(width, height, dots.copyOf())

    /** The value at a place given in parts of the picture, smooth between the dots. */
    fun at(u: Float, v: Float): Float {
        val x = (u * width - 0.5f).coerceIn(0f, width - 1f)
        val y = (v * height - 0.5f).coerceIn(0f, height - 1f)
        val x0 = x.toInt()
        val y0 = y.toInt()
        val x1 = min(x0 + 1, width - 1)
        val y1 = min(y0 + 1, height - 1)
        val fx = x - x0
        val fy = y - y0
        return (this[x0, y0] * (1 - fx) + this[x1, y0] * fx) * (1 - fy) + (this[x0, y1] * (1 - fx) + this[x1, y1] * fx) * fy
    }

    /** Which part of the picture stays. */
    val share: Float get() = dots.sumOf { (it.toInt() and 0xFF).toLong() } / 255f / dots.size

    /** Brings back or takes away what lies below a round brush. Its edge is soft. */
    fun brush(cx: Float, cy: Float, radius: Float, keep: Boolean) {
        val soft = max(1f, radius * 0.25f)
        for (y in max(0, (cy - radius).toInt())..min(height - 1, (cy + radius).toInt() + 1)) for (x in max(0, (cx - radius).toInt())..min(width - 1, (cx + radius).toInt() + 1)) {
            val d = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy))
            val strength = ((radius - d) / soft).coerceIn(0f, 1f)
            if (strength > 0f) this[x, y] = (this[x, y] + ((if (keep) 255 else 0) - this[x, y]) * strength).roundToInt()
        }
    }

    /** The brush on its way from one place to the next. */
    fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, radius: Float, keep: Boolean) {
        val steps = (max(abs(x2 - x1), abs(y2 - y1)) / max(1f, radius * 0.3f)).toInt() + 1
        for (i in 1..steps) brush(x1 + (x2 - x1) * i / steps, y1 + (y2 - y1) * i / steps, radius, keep)
    }

    /** Brings back or takes away all marked dots. */
    fun fill(marked: BooleanArray, keep: Boolean) {
        for (i in marked.indices) if (marked[i]) dots[i] = if (keep) -1 else 0
    }

    /** Moves the edge by [by] dots: inwards for negative numbers, which takes away a rim of the old background. */
    fun moved(by: Float): Matte {
        if (by == 0f) return copy()
        val r = max(1, abs(by).roundToInt())
        val values = Mattes.blur(FloatArray(dots.size) { (dots[it].toInt() and 0xFF) / 255f }, width, height, r)
        val shift = by / (2f * r + 1)
        // In the blurred picture the edge runs evenly from 0 to 1, so another threshold is another place of the edge.
        return Matte(width, height, ByteArray(dots.size) { i -> (((values[i] - 0.5f + shift) * (r + 0.5f) + 0.5f) * 255).roundToInt().coerceIn(0, 255).toByte() })
    }

    fun turnedAround(): Matte = Matte(width, height, ByteArray(dots.size) { (255 - (dots[it].toInt() and 0xFF)).toByte() })
}

/** The arithmetic of taking out a background. Everything happens on the phone. */
object Mattes {
    /** The mean of a square around each dot, in the same time for every size. */
    fun blur(values: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val across = FloatArray(values.size)
        for (y in 0 until h) {
            var sum = 0f
            val row = y * w
            for (x in 0..min(r, w - 1)) sum += values[row + x]
            var n = min(r, w - 1) + 1
            for (x in 0 until w) {
                across[row + x] = sum / n
                if (x + r + 1 < w) { sum += values[row + x + r + 1]; n++ }
                if (x - r >= 0) { sum -= values[row + x - r]; n-- }
            }
        }
        val out = FloatArray(values.size)
        val sums = FloatArray(w)
        for (y in 0..min(r, h - 1)) for (x in 0 until w) sums[x] += across[y * w + x]
        var n = min(r, h - 1) + 1
        for (y in 0 until h) {
            for (x in 0 until w) out[y * w + x] = sums[x] / n
            if (y + r + 1 < h) { for (x in 0 until w) sums[x] += across[(y + r + 1) * w + x]; n++ }
            if (y - r >= 0) { for (x in 0 until w) sums[x] -= across[(y - r) * w + x]; n-- }
        }
        return out
    }

    /**
     * Pulls a rough mask onto the real edges of the picture: a guided filter that follows the three colours. [rough] has
     * values from 0 to 1 for each dot of [pixels].
     */
    fun refine(pixels: IntArray, w: Int, h: Int, rough: FloatArray): Matte {
        // A wide look finds the edge although the mask is far off, and a close one follows it exactly.
        val side = max(w, h)
        val near = guided(pixels, w, h, rough, max(3, side / 36), 0.001f)
        val exact = guided(pixels, w, h, near, max(2, side / 110), 0.0004f)
        return Matte(w, h, ByteArray(w * h) { k -> (exact[k] * 255).roundToInt().toByte() })
    }

    private fun guided(pixels: IntArray, w: Int, h: Int, rough: FloatArray, r: Int, eps: Float): FloatArray {
        val n = w * h
        fun part(shift: Int) = FloatArray(n) { (pixels[it] ushr shift and 0xFF) / 255f }
        val i = arrayOf(part(16), part(8), part(0))
        fun mean(a: FloatArray) = blur(a, w, h, r)
        fun product(a: FloatArray, b: FloatArray) = FloatArray(n) { a[it] * b[it] }
        val m = Array(3) { mean(i[it]) }
        val mp = mean(rough)
        val cov = Array(3) { c -> mean(product(i[c], rough)).also { v -> for (k in 0 until n) v[k] -= m[c][k] * mp[k] } }
        fun variance(a: Int, b: Int) = mean(product(i[a], i[b])).also { v -> for (k in 0 until n) v[k] -= m[a][k] * m[b][k] }
        val rr = variance(0, 0)
        val rg = variance(0, 1)
        val rb = variance(0, 2)
        val gg = variance(1, 1)
        val gb = variance(1, 2)
        val bb = variance(2, 2)
        val a = Array(3) { FloatArray(n) }
        val b = FloatArray(n)
        for (k in 0 until n) {
            // A small system of three equations for each dot, solved by hand.
            val a11 = rr[k] + eps
            val a22 = gg[k] + eps
            val a33 = bb[k] + eps
            val c11 = a22 * a33 - gb[k] * gb[k]
            val c12 = gb[k] * rb[k] - rg[k] * a33
            val c13 = rg[k] * gb[k] - a22 * rb[k]
            val det = a11 * c11 + rg[k] * c12 + rb[k] * c13
            val c22 = a11 * a33 - rb[k] * rb[k]
            val c23 = rg[k] * rb[k] - a11 * gb[k]
            val c33 = a11 * a22 - rg[k] * rg[k]
            val x = (c11 * cov[0][k] + c12 * cov[1][k] + c13 * cov[2][k]) / det
            val y = (c12 * cov[0][k] + c22 * cov[1][k] + c23 * cov[2][k]) / det
            val z = (c13 * cov[0][k] + c23 * cov[1][k] + c33 * cov[2][k]) / det
            a[0][k] = x
            a[1][k] = y
            a[2][k] = z
            b[k] = mp[k] - x * m[0][k] - y * m[1][k] - z * m[2][k]
        }
        val ma = Array(3) { mean(a[it]) }
        val mb = mean(b)
        val inside = blur(rough, w, h, r * 2)
        return FloatArray(n) { k ->
            var v = ma[0][k] * i[0][k] + ma[1][k] * i[1][k] + ma[2][k] * i[2][k] + mb[k]
            // Far from every edge the rough mask is right, whatever the colours say.
            if (inside[k] > 0.985f) v = 1f else if (inside[k] < 0.015f) v = 0f
            val t = ((v - LOW) / (HIGH - LOW)).coerceIn(0f, 1f)
            t * t * (3 - 2 * t)
        }
    }

    /** All dots around ([x], [y]) that hang together and have nearly the same colour. [tolerance] goes from 0 to 255. */
    fun wand(pixels: IntArray, w: Int, h: Int, x: Int, y: Int, tolerance: Int): BooleanArray {
        val marked = BooleanArray(w * h)
        if (x !in 0 until w || y !in 0 until h) return marked
        val first = pixels[y * w + x]
        fun like(k: Int): Boolean {
            val p = pixels[k]
            return max(max(abs((p ushr 16 and 0xFF) - (first ushr 16 and 0xFF)), abs((p ushr 8 and 0xFF) - (first ushr 8 and 0xFF))), abs((p and 0xFF) - (first and 0xFF))) <= tolerance
        }
        // Whole lines are filled at once, which needs far less memory than single dots.
        val stack = ArrayDeque<Int>()
        stack.addLast(y * w + x)
        while (stack.isNotEmpty()) {
            val k = stack.removeLast()
            if (marked[k] || !like(k)) continue
            val row = k / w * w
            var l = k
            while (l > row && !marked[l - 1] && like(l - 1)) l--
            var e = k
            while (e < row + w - 1 && !marked[e + 1] && like(e + 1)) e++
            for (c in l..e) marked[c] = true
            for (next in intArrayOf(-w, w)) {
                if (row + next < 0 || row + next >= w * h) continue
                var open = false
                for (c in l + next..e + next) {
                    val fits = !marked[c] && like(c)
                    if (fits && !open) stack.addLast(c)
                    open = fits
                }
            }
        }
        return marked
    }

    /**
     * What the old background looks like near each place, on a small grid. With it the old colour can be taken out of
     * hair and edges, so that no blue rim stays around a face.
     */
    class Spill(pixels: IntArray, w: Int, h: Int, matte: Matte) {
        private val gw = min(GRID, w)
        private val gh = max(1, min(GRID * h / w, h))
        private val colors = Array(3) { FloatArray(gw * gh) }

        init {
            val weight = FloatArray(gw * gh)
            for (y in 0 until h step max(1, h / (gh * 4))) for (x in 0 until w step max(1, w / (gw * 4))) {
                val clear = 1f - matte.at((x + 0.5f) / w, (y + 0.5f) / h) / 255f
                if (clear < 0.96f) continue
                val g = min(y * gh / h, gh - 1) * gw + min(x * gw / w, gw - 1)
                val p = pixels[y * w + x]
                weight[g] += 1f
                for (c in 0..2) colors[c][g] += (p ushr (16 - 8 * c) and 0xFF).toFloat()
            }
            // Places without any background get the colour of the background that is nearest.
            var round = 0
            while (round++ < 7) {
                val r = 1 shl (round - 1)
                val near = blur(weight, gw, gh, r)
                val sums = Array(3) { blur(colors[it], gw, gh, r) }
                for (g in weight.indices) if (weight[g] < 0.5f && near[g] > 0f) {
                    for (c in 0..2) colors[c][g] = sums[c][g] / near[g]
                    weight[g] = 1f
                } else if (round == 1 && weight[g] > 0f) {
                    for (c in 0..2) colors[c][g] /= weight[g]
                    weight[g] = 1f
                }
                if (weight.all { it > 0f }) break
            }
        }

        fun color(channel: Int, u: Float, v: Float): Float = colors[channel][min((v * gh).toInt().coerceAtLeast(0), gh - 1) * gw + min((u * gw).toInt().coerceAtLeast(0), gw - 1)]
    }

    /**
     * Works on one [row] of the full picture: what does not stay becomes [paper], or clear when that is null.
     */
    fun compose(row: IntArray, y: Int, w: Int, h: Int, matte: Matte, spill: Spill?, paper: Int?) {
        val v = (y + 0.5f) / h
        for (x in 0 until w) {
            val u = (x + 0.5f) / w
            val alpha = matte.at(u, v) / 255f
            val p = row[x]
            if (alpha >= 0.996f) {
                row[x] = p or (0xFF shl 24)
                continue
            }
            if (alpha <= 0.004f) {
                row[x] = paper ?: 0
                continue
            }
            var out = 0
            for (c in 0..2) {
                val shift = 16 - 8 * c
                var own = (p ushr shift and 0xFF).toFloat()
                if (spill != null) own = ((own - (1 - alpha) * spill.color(c, u, v)) / max(alpha, 0.2f)).coerceIn(0f, 255f)
                if (paper != null) own = own * alpha + (paper ushr shift and 0xFF) * (1 - alpha)
                out = out or (own.roundToInt().coerceIn(0, 255) shl shift)
            }
            row[x] = out or ((if (paper != null) 255 else (alpha * 255).roundToInt()) shl 24)
        }
    }

    private const val LOW = 0.10f
    private const val HIGH = 0.90f
    private const val GRID = 48
}
