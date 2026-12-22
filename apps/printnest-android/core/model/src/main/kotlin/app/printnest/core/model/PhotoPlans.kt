package app.printnest.core.model

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** One way to divide a page: a single photo, or two parts next to each other or on top of each other. */
internal sealed interface Cut {
    class One(val photo: Int) : Cut
    class Two(val beside: Boolean, val first: Cut, val second: Cut) : Cut
}

/**
 * Puts whole photos on a page by dividing it again and again, until there is one part for each photo. For every way of
 * dividing there is exactly one size of the parts at which no photo is cropped and every space has the wanted width.
 */
internal object PhotoPlans {
    private const val EVERY_WAY = 5
    private const val MOST = 12
    private const val TRIES = 3_000
    private const val SHOWN = 8
    private const val LEAST_PT = 8f

    /** Plain lines and columns look tidy, so they win when another way is hardly better. */
    private const val TIDY = 1.04f
    private const val STILL_GOOD = 0.4f
    private const val ALIKE = 0.12f

    /** The height that a part needs is always [slope] times its width plus [base]. */
    private class Need(val slope: Double, val base: Double)
    private class Rated(val plan: Cut, val boxes: List<RectPt>, val value: Float) {
        val covered: Float get() = boxes.sumOf { (it.width * it.height).toDouble() }.toFloat()
        fun looksLike(other: Rated): Boolean = boxes.indices.all { abs(boxes[it].width / other.boxes[it].width - 1) < ALIKE }
    }

    /** Good plans for photos of these shapes, the best one first. The second one covers the most paper. All look clearly different. */
    fun of(ratios: List<Float>, area: RectPt, gap: Float): List<Cut> {
        val free = when (ratios.size) {
            in 3..EVERY_WAY -> every(ratios.indices.toList())
            in EVERY_WAY + 1..MOST -> some(ratios.size)
            else -> emptyList()
        }
        fun rate(plan: Cut, bonus: Float) = boxes(plan, ratios, area, gap)?.let { Rated(plan, it, worth(it) * bonus) }
        // Among equally good ones the first wins, because it keeps the order of the user.
        val rated = (lines(ratios).mapIndexedNotNull { i, plan -> rate(plan, TIDY - i * 0.0001f) } + free.mapNotNull { rate(it, 1f) }).sortedByDescending { it.value }
        val chosen = ArrayList<Rated>()
        for (r in listOfNotNull(rated.firstOrNull(), rated.maxByOrNull { it.covered }) + rated) {
            if (chosen.size == SHOWN) break
            if (r.value >= rated[0].value * STILL_GOOD && chosen.none { it.looksLike(r) }) chosen += r
        }
        return chosen.map { it.plan }
    }

    /** All photos together, with a deduction for one that is much smaller than the others. */
    fun worth(boxes: List<RectPt>): Float {
        val areas = boxes.map { it.width * it.height }
        return areas.sum() * (areas.min() / areas.average().toFloat()).pow(0.25f)
    }

    // ---- Ways to divide a page ----

    private fun row(photos: List<Int>, beside: Boolean): Cut = photos.map { Cut.One(it) as Cut }.reduce { a, b -> Cut.Two(beside, a, b) }

    /** Photos in lines that fill the width together, or in columns that fill the height. */
    private fun lines(ratios: List<Float>): List<Cut> = orders(ratios).flatMap { order ->
        listOf(true, false).flatMap { upright ->
            val shapes = order.map { if (upright) ratios[it] else 1 / ratios[it] }
            (1..ratios.size).map { count ->
                var first = 0
                breaks(shapes, count).map { end -> row(order.subList(first, end), beside = upright).also { first = end } }.reduce { a, b -> Cut.Two(!upright, a, b) }
            }
        }
    }

    /** The order of the user first, then wide photos together, and wide ones mixed with narrow ones. */
    private fun orders(ratios: List<Float>): List<List<Int>> {
        val sorted = ratios.indices.sortedBy { ratios[it] }
        val mixed = sorted.indices.map { i -> if (i % 2 == 0) sorted[i / 2] else sorted[sorted.size - 1 - i / 2] }
        return listOf(ratios.indices.toList(), sorted, mixed).distinct()
    }

    /** Cuts the photos into [count] lines whose widths are as even as possible, in their order. Returns where each line ends. */
    private fun breaks(shapes: List<Float>, count: Int): List<Int> {
        val n = shapes.size
        val sums = shapes.runningFold(0f) { a, b -> a + b }
        val target = sums[n] / count
        val cost = Array(count + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
        val from = Array(count + 1) { IntArray(n + 1) }
        cost[0][0] = 0f
        for (line in 1..count) for (end in line..n) for (start in line - 1 until end) {
            if (cost[line - 1][start] == Float.MAX_VALUE) continue
            val off = sums[end] - sums[start] - target
            val c = cost[line - 1][start] + off * off
            if (c < cost[line][end]) {
                cost[line][end] = c
                from[line][end] = start
            }
        }
        val ends = ArrayDeque<Int>()
        var end = n
        for (line in count downTo 1) {
            ends.addFirst(end)
            end = from[line][end]
        }
        return ends
    }

    /** Every way to divide a page among a few photos. */
    private fun every(photos: List<Int>): List<Cut> {
        if (photos.size == 1) return listOf(Cut.One(photos[0]))
        val rest = photos.drop(1)
        // The first photo is always in the first part. Changing places looks different, but does not make anything larger.
        return (0 until (1 shl rest.size) - 1).flatMap { bits ->
            val (with, without) = rest.withIndex().partition { (i, _) -> bits shr i and 1 == 1 }
            val seconds = every(without.map { it.value })
            every(listOf(photos[0]) + with.map { it.value }).flatMap { a -> seconds.flatMap { b -> listOf(Cut.Two(true, a, b), Cut.Two(false, a, b)) } }
        }
    }

    /** Many different ways for more photos. They are the same ones each time, so a page does not change by itself. */
    private fun some(count: Int): List<Cut> {
        val random = Random(count)
        fun divide(photos: List<Int>): Cut {
            if (photos.size == 1) return Cut.One(photos[0])
            val at = if (random.nextInt(5) < 2) random.nextInt(1, photos.size) else photos.size / 2
            return Cut.Two(random.nextBoolean(), divide(photos.take(at)), divide(photos.drop(at)))
        }
        return List(TRIES) { divide((0 until count).shuffled(random)) }
    }

    // ---- From a plan to places on the paper ----

    private fun need(plan: Cut, ratios: List<Float>, gap: Float): Need = when (plan) {
        is Cut.One -> Need(1.0 / ratios[plan.photo], 0.0)
        is Cut.Two -> {
            val a = need(plan.first, ratios, gap)
            val b = need(plan.second, ratios, gap)
            if (plan.beside) (1 / (1 / a.slope + 1 / b.slope)).let { Need(it, it * (a.base / a.slope + b.base / b.slope - gap)) } else Need(a.slope + b.slope, a.base + b.base + gap)
        }
    }

    /** Where each photo goes, as large as [area] allows and in the middle of it. Null when the spaces leave no room for the photos. */
    fun boxes(plan: Cut, ratios: List<Float>, area: RectPt, gap: Float): List<RectPt>? {
        val whole = need(plan, ratios, gap)
        val height = min(whole.slope * area.width + whole.base, area.height.toDouble())
        val width = (height - whole.base) / whole.slope
        val out = arrayOfNulls<RectPt>(ratios.size)
        fun place(part: Cut, x: Double, y: Double, w: Double, h: Double) {
            when (part) {
                is Cut.One -> out[part.photo] = RectPt(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat())
                is Cut.Two -> {
                    val first = need(part.first, ratios, gap)
                    if (part.beside) {
                        val own = (h - first.base) / first.slope
                        place(part.first, x, y, own, h)
                        place(part.second, x + own + gap, y, w - own - gap, h)
                    } else {
                        val own = first.slope * w + first.base
                        place(part.first, x, y, w, own)
                        place(part.second, x, y + own + gap, w, h - own - gap)
                    }
                }
            }
        }
        place(plan, area.left + (area.width - width) / 2, area.top + (area.height - height) / 2, width, height)
        return out.filterNotNull().takeIf { list -> list.all { it.width > LEAST_PT && it.height > LEAST_PT } }
    }
}
