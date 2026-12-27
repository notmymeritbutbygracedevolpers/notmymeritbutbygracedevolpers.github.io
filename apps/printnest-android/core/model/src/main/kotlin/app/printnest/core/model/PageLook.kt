package app.printnest.core.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What is done to the picture of a page. */
enum class PageLook(val label: String) {
    ORIGINAL("Original"),
    AUTO("Auto colour"),
    PLAIN("Plain copy"),
    PLAIN_COLOR("Plain with colour"),
    LIGHT_TEXT("Light text"),
    WHITEBOARD("Whiteboard"),
    GREY("Grey"),
    BLACK_WHITE("Black & white"),
}

/** Fine adjustments, each from -1 to 1, where 0 changes nothing. */
data class Tuning(val brightness: Float = 0f, val contrast: Float = 0f, val warmth: Float = 0f, val color: Float = 0f) {
    val isNeutral: Boolean get() = brightness == 0f && contrast == 0f && warmth == 0f && color == 0f
}

/**
 * The colour of the empty paper all over a picture. It is taken from the brightest spots nearby, so shadows, folds and
 * yellow lamps are part of it, and dividing by it takes them out.
 */
class PaperLight private constructor(private val cells: Array<FloatArray>, private val cols: Int, private val rows: Int, private val block: Int) {
    /** Fills [out] with the red, green and blue of the paper along row [y]. Three values for each pixel. */
    fun row(y: Int, width: Int, out: FloatArray) {
        val fy = ((y + 0.5f) / block - 0.5f).coerceIn(0f, rows - 1f)
        val y0 = fy.toInt()
        val y1 = min(y0 + 1, rows - 1)
        val ty = fy - y0
        for (x in 0 until width) {
            val fx = ((x + 0.5f) / block - 0.5f).coerceIn(0f, cols - 1f)
            val x0 = fx.toInt()
            val x1 = min(x0 + 1, cols - 1)
            val tx = fx - x0
            for (c in 0..2) {
                val a = cells[c]
                val top = a[y0 * cols + x0] + (a[y0 * cols + x1] - a[y0 * cols + x0]) * tx
                val bottom = a[y1 * cols + x0] + (a[y1 * cols + x1] - a[y1 * cols + x0]) * tx
                out[x * 3 + c] = top + (bottom - top) * ty
            }
        }
    }

    companion object {
        private const val BLOCKS = 48
        private const val LEVELS = 64
        private const val PART = 0.12f
        private const val DARKEST = 42f

        /** [row] copies one row of the picture into the array. */
        fun of(width: Int, height: Int, row: (Int, IntArray) -> Unit): PaperLight {
            val block = (max(width, height) / BLOCKS).coerceAtLeast(8)
            val cols = (width + block - 1) / block
            val rows = (height + block - 1) / block
            val step = (block / 14).coerceAtLeast(1)
            val line = IntArray(width)
            val counts = Array(3) { IntArray(cols * rows * LEVELS) }
            for (y in 0 until height step step) {
                row(y, line)
                val at = y / block * cols
                for (x in 0 until width step step) {
                    val cell = (at + x / block) * LEVELS
                    val p = line[x]
                    counts[0][cell + (p shr 18 and 63)]++
                    counts[1][cell + (p shr 10 and 63)]++
                    counts[2][cell + (p shr 2 and 63)]++
                }
            }
            val cells = Array(3) { c -> FloatArray(cols * rows) { i -> bright(counts[c], i * LEVELS) } }
            // Inside a photo or a seal there is no paper to be seen, so it is taken from around it.
            val lit = FloatArray(cols * rows) { i -> (cells[0][i] * 2 + cells[1][i] * 5 + cells[2][i]) / 8 }
            val usual = lit.sortedArray()[lit.size * 3 / 4]
            for (c in cells) fill(c, lit, usual * 0.5f, cols, rows)
            for (c in cells) repeat(2) { smooth(c, cols, rows) }
            for (c in cells) for (i in c.indices) c[i] = max(c[i], DARKEST)
            return PaperLight(cells, cols, rows, block)
        }

        /** The value that only a small part of the block is brighter than. A single glint does not count. */
        private fun bright(counts: IntArray, from: Int): Float {
            var all = 0
            for (i in 0 until LEVELS) all += counts[from + i]
            var left = (all * PART).roundToInt().coerceAtLeast(1)
            for (i in LEVELS - 1 downTo 0) {
                left -= counts[from + i]
                if (left <= 0) return i * 4 + 3f
            }
            return 0f
        }

        private fun fill(values: FloatArray, lit: FloatArray, least: Float, cols: Int, rows: Int) {
            val known = BooleanArray(values.size) { lit[it] >= least }
            if (known.none { it }) return
            repeat(cols + rows) {
                if (known.all { it }) return
                val before = known.copyOf()
                for (y in 0 until rows) for (x in 0 until cols) {
                    val i = y * cols + x
                    if (before[i]) continue
                    var sum = 0f
                    var n = 0
                    for (dy in -1..1) for (dx in -1..1) {
                        val j = (y + dy) * cols + x + dx
                        if (y + dy in 0 until rows && x + dx in 0 until cols && before[j]) {
                            sum += values[j]
                            n++
                        }
                    }
                    if (n > 0) {
                        values[i] = sum / n
                        known[i] = true
                    }
                }
            }
        }

        private fun smooth(a: FloatArray, cols: Int, rows: Int) {
            val from = a.copyOf()
            for (y in 0 until rows) for (x in 0 until cols) {
                var sum = 0f
                var n = 0
                for (yy in max(0, y - 1)..min(rows - 1, y + 1)) for (xx in max(0, x - 1)..min(cols - 1, x + 1)) {
                    sum += from[yy * cols + xx]
                    n++
                }
                a[y * cols + x] = sum / n
            }
        }
    }
}

/** Changes the pixels of a page row by row, so that even a large scan needs no second copy in memory. */
class PagePaint(private val look: PageLook, private val tuning: Tuning, private val light: PaperLight?, private val width: Int) {
    private val paper = FloatArray(width * 3)
    private val gain = 1f + tuning.contrast * if (tuning.contrast > 0) 1.6f else 0.8f
    private val lift = tuning.brightness * 0.35f
    private val tint = tuning.warmth * 0.12f
    private val vivid = 1f + tuning.color

    /** Changes row [y] of the picture in place. */
    fun row(y: Int, pixels: IntArray) {
        if (light != null) light.row(y, width, paper)
        for (x in 0 until width) {
            val p = pixels[x]
            var r = (p shr 16 and 255).toFloat()
            var g = (p shr 8 and 255).toFloat()
            var b = (p and 255).toFloat()
            if (light != null) {
                r /= paper[x * 3]
                g /= paper[x * 3 + 1]
                b /= paper[x * 3 + 2]
            } else {
                r /= 255f
                g /= 255f
                b /= 255f
            }
            val l = r * 0.3f + g * 0.59f + b * 0.11f
            when (look) {
                PageLook.ORIGINAL -> Unit
                PageLook.GREY -> { r = l; g = l; b = l }
                PageLook.AUTO -> { r = curve(r, 0.10f, 0.93f); g = curve(g, 0.10f, 0.93f); b = curve(b, 0.10f, 0.93f) }
                PageLook.WHITEBOARD -> {
                    val s = saturate(r, g, b, l, 1.5f)
                    r = curve(s[0], 0.25f, 0.88f); g = curve(s[1], 0.25f, 0.88f); b = curve(s[2], 0.25f, 0.88f)
                }
                PageLook.PLAIN_COLOR -> {
                    val s = saturate(r, g, b, l, 1.25f)
                    r = curve(s[0], 0.22f, 0.84f); g = curve(s[1], 0.22f, 0.84f); b = curve(s[2], 0.22f, 0.84f)
                }
                PageLook.PLAIN, PageLook.LIGHT_TEXT, PageLook.BLACK_WHITE -> {
                    // Blue and red ink are as dark as black ink in their weakest colour, so they come out as strong as print.
                    val ink = l * 0.45f + min(r, min(g, b)) * 0.55f
                    val v = when (look) {
                        PageLook.PLAIN -> curve(ink, 0.34f, 0.80f)
                        PageLook.LIGHT_TEXT -> curve(ink, 0.56f, 0.93f)
                        else -> if (ink < 0.70f) 0f else 1f
                    }
                    r = v; g = v; b = v
                }
            }
            if (!tuning.isNeutral) {
                if (vivid != 1f) {
                    val m = r * 0.3f + g * 0.59f + b * 0.11f
                    r = m + (r - m) * vivid; g = m + (g - m) * vivid; b = m + (b - m) * vivid
                }
                r = (r - 0.5f) * gain + 0.5f + lift + tint
                g = (g - 0.5f) * gain + 0.5f + lift
                b = (b - 0.5f) * gain + 0.5f + lift - tint
            }
            pixels[x] = (0xFF shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
        }
    }

    private val held = FloatArray(3)

    private fun saturate(r: Float, g: Float, b: Float, l: Float, by: Float): FloatArray {
        held[0] = l + (r - l) * by
        held[1] = l + (g - l) * by
        held[2] = l + (b - l) * by
        return held
    }

    /** Everything below [low] is black, everything above [high] is white, with a soft step in between. */
    private fun curve(v: Float, low: Float, high: Float): Float {
        val t = ((v - low) / (high - low)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t) * 0.5f + t * 0.5f
    }

    private fun byte(v: Float): Int = (v * 255 + 0.5f).toInt().coerceIn(0, 255)

    companion object {
        fun needsLight(look: PageLook): Boolean = look != PageLook.ORIGINAL && look != PageLook.GREY
    }
}
