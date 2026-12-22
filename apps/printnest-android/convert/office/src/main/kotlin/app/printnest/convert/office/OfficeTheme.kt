package app.printnest.convert.office

import org.w3c.dom.Element
import kotlin.math.roundToInt

/** The colour scheme and fonts of a document theme. */
internal class OfficeTheme(root: Element?) {
    private val colours: Map<String, String> = root?.path("themeElements", "clrScheme")?.children().orEmpty().mapNotNull { slot ->
        val c = slot.children().firstOrNull() ?: return@mapNotNull null
        hexColour(c.attr("lastClr") ?: c.attr("val"))?.let { slot.local to it }
    }.toMap()
    val headingFont: String? = root?.path("themeElements", "fontScheme", "majorFont", "latin")?.attr("typeface")
    val bodyFont: String? = root?.path("themeElements", "fontScheme", "minorFont", "latin")?.attr("typeface")

    fun colour(name: String): String? = colours[name]

    /** Spreadsheet colours use an index in which the light and dark pairs are swapped. */
    fun spreadsheetColour(index: Int, tint: Double): String? {
        val order = listOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
        val base = colours[order.getOrNull(index) ?: return null] ?: return null
        return when {
            tint > 0 -> mix(base, "#ffffff", tint)
            tint < 0 -> mix(base, "#000000", -tint)
            else -> base
        }
    }

    companion object {
        fun mix(from: String, to: String, amount: Double): String {
            val a = parts(from)
            val b = parts(to)
            return "#" + a.indices.joinToString("") { i -> (a[i] + (b[i] - a[i]) * amount.coerceIn(0.0, 1.0)).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0') }
        }

        fun parts(hex: String): List<Int> = listOf(1, 3, 5).map { hex.substring(it, it + 2).toInt(16) }

        /** Applies the lumMod, lumOff, tint and shade children of a colour element. */
        fun modify(base: String, e: Element): String {
            var out = base
            for (m in e.children()) {
                val v = (m.attr("val")?.toDoubleOrNull() ?: continue) / 100_000.0
                out = when (m.local) {
                    "lumMod" -> scaleLightness(out, v, 0.0)
                    "lumOff" -> scaleLightness(out, 1.0, v)
                    "tint" -> mix(out, "#ffffff", 1 - v)
                    "shade" -> mix(out, "#000000", 1 - v)
                    else -> out
                }
            }
            return out
        }

        private fun scaleLightness(hex: String, factor: Double, offset: Double): String {
            val (r, g, b) = parts(hex).map { it / 255.0 }
            val hi = maxOf(r, g, b)
            val lo = minOf(r, g, b)
            val l = (hi + lo) / 2
            val delta = hi - lo
            val s = if (delta == 0.0) 0.0 else delta / (1 - Math.abs(2 * l - 1))
            val h = when {
                delta == 0.0 -> 0.0
                hi == r -> ((g - b) / delta).mod(6.0)
                hi == g -> (b - r) / delta + 2
                else -> (r - g) / delta + 4
            }
            val nl = (l * factor + offset).coerceIn(0.0, 1.0)
            val c = (1 - Math.abs(2 * nl - 1)) * s
            val x = c * (1 - Math.abs(h.mod(2.0) - 1))
            val m = nl - c / 2
            val (nr, ng, nb) = when (h.toInt()) {
                0 -> Triple(c, x, 0.0)
                1 -> Triple(x, c, 0.0)
                2 -> Triple(0.0, c, x)
                3 -> Triple(0.0, x, c)
                4 -> Triple(x, 0.0, c)
                else -> Triple(c, 0.0, x)
            }
            return "#" + listOf(nr, ng, nb).joinToString("") { ((it + m) * 255).roundToInt().coerceIn(0, 255).toString(16).padStart(2, '0') }
        }
    }
}
