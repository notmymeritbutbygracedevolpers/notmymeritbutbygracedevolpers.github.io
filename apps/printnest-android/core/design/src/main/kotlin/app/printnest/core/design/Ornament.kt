package app.printnest.core.design

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Drawings of the app. Each one is made of curves, so it stays sharp at every size and takes any colours. */
enum class Ornament(val label: String, val ratio: Float, private val usual: List<Long>, private val make: Brush.() -> Unit) {
    WREATH("Flower wreath", 0.82f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { wreath(1f) }),
    WREATH_LOW("Flowers below", 0.82f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { wreath(0.5f) }),
    RING("Gold ring", 0.82f, listOf(0xD4A437), { ring() }),
    CORNER_TL("Flowers, top left", 1f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { corner(false, false) }),
    CORNER_TR("Flowers, top right", 1f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { corner(true, false) }),
    CORNER_BL("Flowers, bottom left", 1f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { corner(false, true) }),
    CORNER_BR("Flowers, bottom right", 1f, listOf(0xC2183F, 0xFFFFFF, 0x2E7D32), { corner(true, true) }),
    GARLAND("Garland", 3.6f, listOf(0xF2A900, 0xE05A00, 0x2E7D32), { garland() }),
    ROSE("Rose", 1f, listOf(0xC2183F, 0x2E7D32), { rose(b.cx, b.cy, min(b.w, b.h) / 2, c(0)) }),
    LILY("Lily", 1f, listOf(0xFFFFFF, 0xF2C230, 0x3E8E41), { lily() }),
    CROSS("Cross", 0.66f, listOf(0xC79A2B), { cross() }),
    CROSS_LIGHT("Cross in the light", 1f, listOf(0xC79A2B, 0xFFE9A8), { rays(b.cx, b.y + b.h * 0.36f, max(b.w, b.h) * 0.62f, c(1), 28); Brush(Box(b.cx - b.w * 0.2f, b.y + b.h * 0.08f, b.w * 0.4f, b.h * 0.62f), colors, ops).cross() }),
    CANDLE("Candle", 0.42f, listOf(0xFFF4DC, 0xFFB300), { candle(b) }),
    CANDLES("Three candles", 1.05f, listOf(0xFFF4DC, 0xFFB300), { candle(Box(b.x, b.y + b.h * 0.22f, b.w * 0.33f, b.h * 0.78f)); candle(Box(b.x + b.w * 0.67f, b.y + b.h * 0.22f, b.w * 0.33f, b.h * 0.78f)); candle(Box(b.x + b.w * 0.31f, b.y, b.w * 0.38f, b.h)) }),
    LAMP("Oil lamp", 0.52f, listOf(0xC79A2B, 0xFF9800), { lamp() }),
    LOTUS("Lotus", 1.5f, listOf(0xE573A5, 0xFFFFFF, 0x2E7D32), { lotus() }),
    CRESCENT("Crescent", 1f, listOf(0xC79A2B), { crescent() }),
    DOVE("Dove", 1.25f, listOf(0xFFFFFF, 0x7FA66A), { dove() }),
    BIRDS("Birds", 2f, listOf(0x37474F), { birds() }),
    LAUREL("Leaves", 1.1f, listOf(0x7A8F3C), { laurel() }),
    FLOURISH("Flourish", 6f, listOf(0xC79A2B), { flourish() }),
    CLOUDS("Clouds", 2.6f, listOf(0xFFFFFF, 0xBFDDF2), { clouds() }),
    RAYS("Light", 1f, listOf(0xFFFFFF), { rays(b.cx, b.y, hypot(b.w, b.h), c(0), 22) }),
    GLOW("Glow", 1f, listOf(0xFFE9A8), { glow(b.cx, b.cy, max(b.w, b.h) / 2, c(0), 0.9f) }),
    WAVE_LOW("Waves below", 3.2f, listOf(0x7B1FA2, 0xC2185B, 0xF2A900), { waves(false) }),
    WAVE_TOP("Waves above", 3.2f, listOf(0x7B1FA2, 0xC2185B, 0xF2A900), { waves(true) }),
    RIBBON("Ribbon", 5f, listOf(0xB71C1C), { ribbon() }),
    MANDALA("Rangoli", 1f, listOf(0xC79A2B), { mandala() }),
    PALMS("Palms", 1.4f, listOf(0x0B2E33), { palms() }),
    HILLS("Hills", 2f, listOf(0x1F6F63, 0x2F9C86, 0x7CC6A6, 0xF9D77E), { hills() }),
    TILES("Shapes", 1f, listOf(0xF25C3B, 0xF9B233, 0x1E6F9F, 0x0E2A47, 0xF4EDE1), { tiles(4) }),
    TILES_WIDE("Shapes in a row", 5f, listOf(0xF25C3B, 0xF9B233, 0x1E6F9F, 0x0E2A47, 0xF4EDE1), { tiles(1) }),
    ARCS("Arcs", 1f, listOf(0xE4572E, 0xF3A712, 0xA8C686, 0x669BBC, 0x29335C), { arcs() }),
    LEAVES("Leaf shadow", 1f, listOf(0x2E7D32, 0x81C784), { foliage() }),
    CONFETTI("Confetti", 1.6f, listOf(0xE91E63, 0xFFC107, 0x03A9F4, 0x8BC34A), { confetti() }),
    WATER("Watercolour", 1.4f, listOf(0x9AD0EC, 0xF7C5CC, 0xFDE2A7), { water() }),
    ;

    val colors: List<Int> get() = usual.map { Tint.of(it) }

    fun draw(box: Box, colors: List<Int> = emptyList()): List<Op> {
        val out = ArrayList<Op>()
        val all = this.colors.mapIndexed { i, c -> colors.getOrNull(i)?.takeIf { it != 0 } ?: c }
        Brush(box, all, out).make()
        return out
    }
}

/** Draws inside the box [b]. The colours are those of the ornament. */
class Brush(val b: Box, val colors: List<Int>, val ops: MutableList<Op>) {
    private var seed = 20_270_101L

    /** The same numbers every time, so that a drawing looks the same on the screen and on paper. */
    private fun chance(): Float {
        seed = (seed * 1_103_515_245 + 12_345) and 0x7FFFFFFF
        return (seed shr 8 and 0xFFFF) / 65_536f
    }

    private fun chance(from: Float, to: Float) = from + chance() * (to - from)
    fun c(i: Int): Int = colors[i % colors.size]

    private fun fill(s: Shape, color: Int) { ops += Op.Fill(s, Ink.Plain(color)) }
    private fun fill(s: Shape, ink: Ink) { ops += Op.Fill(s, ink) }
    private fun line(s: Shape, color: Int, width: Float) { ops += Op.Stroke(s, Ink.Plain(color), width) }
    private fun fade(from: Spot, to: Spot, a: Int, b: Int) = Ink.Linear(from, to, listOf(Stop(0f, a), Stop(1f, b)))

    // ---- Flowers ----

    /** One petal that grows from (x, y) in the direction [turn]. */
    private fun petal(x: Float, y: Float, length: Float, width: Float, turn: Float, tip: Float = 0.35f): Shape = Shape.of {
        move(0f, 0f).curve(-width * 0.55f, -length * 0.25f, -width * 0.62f, -length * 0.92f, -width * tip * 0.5f, -length)
        bend(0f, -length * (1.04f + tip * 0.05f), width * tip * 0.5f, -length)
        curve(width * 0.62f, -length * 0.92f, width * 0.55f, -length * 0.25f, 0f, 0f).close()
    }.turned(Turn.move(x, y) * Turn.rotate(turn))

    fun rose(x: Float, y: Float, r: Float, color: Int) {
        val turn = chance(0f, 60f)
        val rings = listOf(Triple(6, 1f, 0.95f), Triple(5, 0.78f, 0.8f), Triple(5, 0.58f, 0.62f), Triple(4, 0.4f, 0.46f))
        for ((ring, spec) in rings.withIndex()) {
            val (count, length, width) = spec
            val shade = Tint.darker(color, ring * 0.07f)
            for (i in 0 until count) {
                val at = turn + ring * 31f + i * 360f / count
                val s = petal(x, y, r * length, r * width, at, 0.62f)
                fill(s, Ink.Radial(Spot(x, y), r * length, listOf(Stop(0f, Tint.darker(shade, 0.5f)), Stop(0.55f, shade), Stop(1f, Tint.lighter(shade, 0.24f)))))
                line(s, Tint.fade(Tint.darker(color, 0.5f), 0.28f), r * 0.018f)
            }
        }
        fill(Shape.circle(x, y, r * 0.17f), Tint.darker(color, 0.42f))
        for (i in 0..2) line(Shape.arcLine(x, y, r * (0.07f + i * 0.075f), r * (0.06f + i * 0.07f), turn + i * 110f, 210f), Tint.fade(Tint.lighter(color, 0.45f), 0.75f), r * 0.035f)
    }

    private fun daisy(x: Float, y: Float, r: Float, color: Int, petals: Int = 7) {
        val turn = chance(0f, 50f)
        for (i in 0 until petals) {
            val s = petal(x, y, r, r * 0.72f, turn + i * 360f / petals, 0.5f)
            fill(s, Ink.Radial(Spot(x, y), r, listOf(Stop(0f, Tint.mix(color, 0xFFB9C98A.toInt(), 0.5f)), Stop(0.5f, color), Stop(1f, Tint.darker(color, 0.06f)))))
            line(s, 0x40607060, r * 0.022f)
        }
        fill(Shape.circle(x, y, r * 0.2f), Ink.Radial(Spot(x, y), r * 0.2f, listOf(Stop(0f, 0xFFFFE27A.toInt()), Stop(1f, 0xFFE0A100.toInt()))))
    }

    private fun leaf(x: Float, y: Float, length: Float, turn: Float, color: Int) {
        val t = Turn.move(x, y) * Turn.rotate(turn)
        val w = length * 0.36f
        val s = Shape.of { move(0f, 0f).curve(-w, -length * 0.3f, -w * 0.8f, -length * 0.78f, 0f, -length).curve(w * 0.8f, -length * 0.78f, w, -length * 0.3f, 0f, 0f).close() }.turned(t)
        fill(s, fade(t.apply(Spot(-w / 2, 0f)), t.apply(Spot(w / 2, -length)), Tint.darker(color, 0.28f), Tint.lighter(color, 0.24f)))
        line(Shape.line(0f, 0f, 0f, -length * 0.86f).turned(t), Tint.fade(Tint.lighter(color, 0.5f), 0.6f), length * 0.022f)
    }

    /** Flowers around an oval. [share] 1 is a full wreath, less leaves the top open. */
    fun wreath(share: Float) {
        val unit = min(b.w, b.h)
        val r = unit * 0.095f
        val rx = b.w / 2 - r * 1.25f
        val ry = b.h / 2 - r * 1.25f
        val sweep = 360f * share
        val places = (PI.toFloat() * (rx + ry) * share / (r * 1.45f)).toInt()
        fun at(t: Float) = Spot(b.cx + rx * cosine(t), b.cy + ry * sine(t))
        val from = 90f - sweep / 2
        for (i in 0..places * 2) {
            val t = from + sweep * i / (places * 2)
            val p = at(t)
            val out = Math.toDegrees(atan2((p.y - b.cy).toDouble(), (p.x - b.cx).toDouble())).toFloat() + 90
            leaf(p.x, p.y, r * chance(1.2f, 1.75f), out + chance(-62f, 62f), Tint.mix(c(2), Tint.darker(c(2), 0.3f), chance()))
            if (i % 3 == 0) leaf(p.x, p.y, r * 1.1f, out + 180 + chance(-40f, 40f), Tint.darker(c(2), 0.12f))
        }
        val order = (0..places).sortedBy { it % 2 }
        for (i in order) {
            val t = from + sweep * i / places
            if (share == 1f && i == places) continue
            val p = at(t)
            // The largest flowers sit at the lowest place.
            val low = (1 + sine(t)) / 2
            val size = r * (0.62f + 0.5f * low) * if (share < 1f) (0.6f + 0.4f * (1 - kotlin.math.abs(t - 90) / (sweep / 2))) else 1f
            if (i % 2 == 0) rose(p.x, p.y, size * 1.12f, c(0)) else daisy(p.x, p.y, size * 0.92f, c(1))
        }
    }

    fun corner(right: Boolean, low: Boolean) {
        val mirror = Turn(if (right) -1f else 1f, 0f, 0f, if (low) -1f else 1f, if (right) 2 * b.cx else 0f, if (low) 2 * b.cy else 0f)
        val mine = ArrayList<Op>()
        val inner = Brush(b, colors, mine)
        inner.bunch()
        ops += Op.Group(mirror, 1f, mine)
    }

    private fun bunch() {
        val u = min(b.w, b.h)
        for (i in 0..15) {
            val t = i / 15f
            val along = chance(0.25f, 0.95f)
            val p = if (i % 2 == 0) Spot(b.x + u * along, b.y + u * 0.1f * (1 - along) + u * 0.05f) else Spot(b.x + u * 0.1f * (1 - along) + u * 0.05f, b.y + u * along)
            leaf(p.x, p.y, u * chance(0.13f, 0.22f), if (i % 2 == 0) chance(70f, 160f) else chance(110f, 200f), Tint.mix(c(2), Tint.lighter(c(2), 0.35f), t))
        }
        val flowers = listOf(Triple(0.17f, 0.17f, 0.17f), Triple(0.42f, 0.13f, 0.125f), Triple(0.13f, 0.42f, 0.125f), Triple(0.62f, 0.085f, 0.085f), Triple(0.085f, 0.62f, 0.085f), Triple(0.33f, 0.32f, 0.095f), Triple(0.78f, 0.055f, 0.055f), Triple(0.055f, 0.78f, 0.055f))
        for ((i, f) in flowers.withIndex().reversed()) if (i % 3 == 0 || i == 1) rose(b.x + u * f.first, b.y + u * f.second, u * f.third, c(0)) else daisy(b.x + u * f.first, b.y + u * f.second, u * f.third, c(1))
    }

    fun garland() {
        val r = b.h * 0.14f
        val swags = 3
        val w = b.w / swags
        for (s in 0 until swags) {
            val steps = (w / (r * 1.05f)).toInt().coerceAtLeast(6)
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val x = b.x + s * w + t * w
                val y = b.y + r * 1.2f + sin(t * PI.toFloat()) * (b.h - r * 3.2f)
                leaf(x, y, r * 1.5f, chance(90f, 270f), c(2))
                blossom(x, y, r * chance(0.85f, 1.08f), if ((i + s) % 2 == 0) c(0) else c(1))
            }
        }
        for (s in 0..swags) {
            val x = (b.x + s * w).coerceIn(b.x + r * 1.3f, b.right - r * 1.3f)
            for (i in 0..5) blossom(x + chance(-0.2f, 0.2f) * r, b.y + r * (1.2f + i * 0.95f), r * (1.2f - i * 0.1f), if (i % 2 == 0) c(1) else c(0))
        }
    }

    /** A marigold: many small petals in a ball. */
    private fun blossom(x: Float, y: Float, r: Float, color: Int) {
        for (ring in 0..2) for (i in 0 until 11 - ring * 2) {
            val s = petal(x, y, r * (1f - ring * 0.27f), r * 0.5f, i * 360f / (11 - ring * 2) + ring * 17f, 0.7f)
            fill(s, Tint.mix(Tint.darker(color, 0.22f), Tint.lighter(color, 0.16f), ring / 2f))
            line(s, Tint.fade(Tint.darker(color, 0.45f), 0.35f), r * 0.03f)
        }
    }

    fun lily() {
        val r = min(b.w, b.h) / 2
        for (i in 0..5) {
            val turn = i * 60f + if (i % 2 == 0) 0f else 4f
            val s = petal(b.cx, b.cy, r, r * 0.62f, turn, 0.08f)
            fill(s, Ink.Radial(Spot(b.cx, b.cy), r, listOf(Stop(0f, Tint.mix(c(2), c(0), 0.35f)), Stop(0.35f, c(0)), Stop(1f, Tint.darker(c(0), 0.08f)))))
            line(s, 0x50708070, r * 0.012f)
            line(Shape.line(0f, -r * 0.15f, 0f, -r * 0.8f).turned(Turn.move(b.cx, b.cy) * Turn.rotate(turn)), Tint.fade(c(2), 0.4f), r * 0.014f)
        }
        for (i in 0..5) {
            val p = polar(b.cx, b.cy, r * 0.42f, i * 60f + 22f)
            line(Shape.line(b.cx, b.cy, p.x, p.y), Tint.lighter(c(2), 0.4f), r * 0.016f)
            fill(Shape.circle(p.x, p.y, r * 0.05f), c(1))
        }
    }

    fun lotus() {
        val r = b.h * 0.9f
        val y = b.bottom - b.h * 0.12f
        for (side in listOf(-1f, 1f)) for (i in 0..1) leaf(b.cx, y + b.h * 0.05f, b.w * (0.5f - i * 0.12f), side * (96f - i * 14f), c(2))
        for (layer in 0..2) {
            val n = 7 - layer * 2
            for (i in listOf(0, n - 1, 1, n - 2, 2, n - 3, 3).filter { it in 0 until n }.distinct()) {
                val turn = (i - (n - 1) / 2f) * (28f - layer * 3f)
                val s = petal(b.cx, y, r * (0.98f - layer * 0.12f) * (1 - kotlin.math.abs(turn) / 420f), r * 0.42f, turn, 0.06f)
                fill(s, Ink.Radial(Spot(b.cx, y), r, listOf(Stop(0f, Tint.mix(c(1), c(0), 0.12f)), Stop(1f, Tint.lighter(c(0), layer * 0.1f)))))
                line(s, Tint.fade(Tint.darker(c(0), 0.4f), 0.45f), r * 0.01f)
            }
        }
    }

    // ---- Signs of faith and light ----

    private fun gold(color: Int, box: Box) = Ink.Linear(
        Spot(box.x, box.y), Spot(box.right, box.bottom),
        listOf(Stop(0f, Tint.darker(color, 0.25f)), Stop(0.22f, Tint.lighter(color, 0.55f)), Stop(0.45f, color), Stop(0.62f, Tint.darker(color, 0.3f)), Stop(0.82f, Tint.lighter(color, 0.45f)), Stop(1f, Tint.darker(color, 0.2f))),
    )

    fun ring() {
        val w = min(b.w, b.h) * 0.045f
        val box = b.inset(w / 2)
        ops += Op.Stroke(Shape.oval(box), gold(c(0), b), w)
        ops += Op.Stroke(Shape.oval(b.inset(w * 0.1f)), Ink.Plain(Tint.darker(c(0), 0.45f)), w * 0.1f)
        ops += Op.Stroke(Shape.oval(b.inset(w * 0.95f)), Ink.Plain(Tint.darker(c(0), 0.45f)), w * 0.1f)
        ops += Op.Stroke(Shape.oval(b.inset(w * 0.42f)), Ink.Plain(Tint.fade(Tint.lighter(c(0), 0.75f), 0.8f)), w * 0.14f)
    }

    fun cross() {
        val w = min(b.w, b.h * 0.66f)
        val t = w * 0.2f
        val x = b.cx
        val top = b.y
        val arm = b.y + b.h * 0.27f
        fun body(grow: Float) = Shape.of {
            val h = t / 2 + grow
            move(x - h, top - grow).line(x + h, top - grow).line(x + h, arm - h).line(x + w / 2 + grow, arm - h).line(x + w / 2 + grow, arm + h).line(x + h, arm + h)
            line(x + h, b.bottom + grow).line(x - h, b.bottom + grow).line(x - h, arm + h).line(x - w / 2 - grow, arm + h).line(x - w / 2 - grow, arm - h).line(x - h, arm - h).close()
        }
        fill(body(0f), gold(c(0), b))
        line(body(-t * 0.04f), Tint.darker(c(0), 0.42f), t * 0.07f)
        line(body(-t * 0.24f), Tint.fade(Tint.lighter(c(0), 0.7f), 0.85f), t * 0.06f)
    }

    fun rays(x: Float, y: Float, r: Float, color: Int, count: Int) {
        for (i in 0 until count) {
            val from = i * 360f / count + chance(-2f, 2f)
            val a = polar(x, y, r, from)
            val z = polar(x, y, r, from + 360f / count * chance(0.25f, 0.6f))
            fill(Shape.polygon(Spot(x, y), a, z), Ink.Radial(Spot(x, y), r, listOf(Stop(0f, Tint.fade(color, 0.75f)), Stop(1f, Tint.fade(color, 0f)))))
        }
        glow(x, y, r * 0.42f, color, 0.85f)
    }

    fun glow(x: Float, y: Float, r: Float, color: Int, strength: Float) =
        fill(Shape.circle(x, y, r), Ink.Radial(Spot(x, y), r, listOf(Stop(0f, Tint.fade(color, strength)), Stop(0.45f, Tint.fade(color, strength * 0.42f)), Stop(1f, Tint.fade(color, 0f)))))

    private fun flame(x: Float, foot: Float, h: Float) {
        glow(x, foot - h * 0.5f, h * 1.5f, c(1), 0.55f)
        val outer = Shape.of { move(x, foot).curve(x - h * 0.42f, foot - h * 0.12f, x - h * 0.24f, foot - h * 0.6f, x, foot - h).curve(x + h * 0.2f, foot - h * 0.62f, x + h * 0.42f, foot - h * 0.12f, x, foot).close() }
        fill(outer, Ink.Linear(Spot(x, foot), Spot(x, foot - h), listOf(Stop(0f, 0xFFFF7A00.toInt()), Stop(0.5f, 0xFFFFC21A.toInt()), Stop(1f, 0xFFFFF0B0.toInt()))))
        fill(Shape.oval(Box(x - h * 0.1f, foot - h * 0.42f, h * 0.2f, h * 0.36f)), 0xFFFFFBE6.toInt())
    }

    fun candle(box: Box) {
        val w = box.w * 0.46f
        val flame = min(box.h * 0.3f, box.w * 0.8f)
        val top = box.y + flame * 1.08f
        val body = Box(box.cx - w / 2, top, w, box.bottom - top)
        fill(Shape.of { move(body.x, body.y).line(body.right, body.y).line(body.right, body.bottom).bend(body.cx, body.bottom + w * 0.12f, body.x, body.bottom).close() }, Ink.Linear(Spot(body.x, 0f), Spot(body.right, 0f), listOf(Stop(0f, Tint.darker(c(0), 0.2f)), Stop(0.3f, Tint.lighter(c(0), 0.6f)), Stop(0.65f, c(0)), Stop(1f, Tint.darker(c(0), 0.3f)))))
        fill(Shape.oval(Box(body.x, top - w * 0.11f, w, w * 0.22f)), Tint.lighter(c(0), 0.5f))
        fill(
            Shape.of { move(body.right, top).line(body.right, top + w * 0.7f).bend(body.right - w * 0.1f, top + w * 0.95f, body.right - w * 0.18f, top + w * 0.6f).bend(body.right - w * 0.24f, top + w * 0.2f, body.right - w * 0.4f, top + w * 0.1f).close() },
            Tint.lighter(c(0), 0.35f),
        )
        line(Shape.line(box.cx, top, box.cx, top - flame * 0.14f), 0xFF4A3B2A.toInt(), w * 0.05f)
        flame(box.cx, top - flame * 0.08f, flame)
    }

    /** The brass lamp that stands in Kerala's houses. */
    fun lamp() {
        val x = b.cx
        val flames = b.h * 0.13f
        val dish = b.y + b.h * 0.27f
        fun disc(y: Float, r: Float, h: Float) = fill(Shape.of { move(x - r, y).bend(x - r, y + h, x - r * 0.45f, y + h).line(x + r * 0.45f, y + h).bend(x + r, y + h, x + r, y).bend(x, y + h * 0.4f, x - r, y).close() }, gold(c(0), Box(x - r, y, 2 * r, h)))
        val r = b.w / 2
        fill(Shape.of { move(x - r * 0.1f, dish).line(x - r * 0.06f, b.y + b.h * 0.12f).bend(x, b.y - b.h * 0.02f, x + r * 0.06f, b.y + b.h * 0.12f).line(x + r * 0.1f, dish).close() }, gold(c(0), Box(x - r * 0.2f, b.y, r * 0.4f, b.h * 0.3f)))
        fill(Shape.box(Box(x - r * 0.085f, dish, r * 0.17f, b.h * 0.6f)), gold(c(0), Box(x - r * 0.1f, dish, r * 0.2f, b.h * 0.6f)))
        for (i in 0..5) {
            val y = dish + b.h * (0.1f + i * 0.08f)
            val s = r * if (i % 2 == 0) 0.21f else 0.15f
            fill(Shape.oval(Box(x - s, y - s * 0.55f, 2 * s, s * 1.1f)), gold(c(0), Box(x - s, y - s * 0.55f, 2 * s, s * 1.1f)))
        }
        fill(Shape.of { move(x - r * 0.16f, b.bottom - b.h * 0.2f).bend(x - r * 0.3f, b.bottom - b.h * 0.08f, x - r * 0.86f, b.bottom - b.h * 0.045f).line(x - r * 0.86f, b.bottom).line(x + r * 0.86f, b.bottom).line(x + r * 0.86f, b.bottom - b.h * 0.045f).bend(x + r * 0.3f, b.bottom - b.h * 0.08f, x + r * 0.16f, b.bottom - b.h * 0.2f).close() }, gold(c(0), Box(x - r, b.bottom - b.h * 0.2f, 2 * r, b.h * 0.2f)))
        disc(dish, r, b.h * 0.1f)
        for (i in listOf(-2, 2, -1, 1, 0)) flame(x + i * r * 0.42f, dish + b.h * 0.012f, flames * if (i == 0) 1.12f else 0.9f)
    }

    fun crescent() {
        val r = min(b.w, b.h) / 2
        val x = b.cx - r * 0.08f
        val inner = r * 0.82f
        val from = polar(x, b.cy, r * 0.94f, -52f)
        val turn = Math.toDegrees(kotlin.math.asin((r * 0.94f * sine(52f) / inner).coerceIn(-1f, 1f).toDouble())).toFloat()
        val shift = from.x - inner * cosine(turn)
        val moon = Shape.of { move(from.x, from.y).arc(x, b.cy, r * 0.94f, r * 0.94f, -52f, -256f).arc(shift, b.cy, inner, inner, turn, 360f - 2 * turn).close() }
        fill(moon, gold(c(0), b))
        fill(Shape.star(b.cx + r * 0.42f, b.cy, r * 0.34f, r * 0.14f, 5, -18f), gold(c(0), b))
    }

    private fun scaled(w: Float, h: Float): Turn {
        val s = min(b.w / w, b.h / h)
        return Turn(s, 0f, 0f, s, b.cx - w * s / 2, b.cy - h * s / 2)
    }

    fun dove() {
        val t = scaled(100f, 80f)
        val shade = fade(t.apply(Spot(40f, 5f)), t.apply(Spot(55f, 62f)), c(0), Tint.darker(c(0), 0.16f))
        fun part(s: Shape) {
            fill(s.turned(t), shade)
            line(s.turned(t), Tint.fade(0xFF5B6B7A.toInt(), 0.55f), t.a * 0.7f)
        }
        part(Shape.of { move(47f, 40f).curve(60f, 24f, 74f, 12f, 96f, 6f).curve(92f, 18f, 84f, 30f, 66f, 42f).close() })
        part(Shape.of { move(3f, 66f).curve(14f, 60f, 22f, 55f, 30f, 47f).curve(37f, 38f, 48f, 34f, 60f, 36f).curve(66f, 29f, 77f, 28f, 82f, 35f).line(90f, 39f).line(82f, 41f).curve(80f, 54f, 66f, 62f, 50f, 62f).curve(38f, 62f, 28f, 64f, 20f, 70f).line(14f, 66f).line(8f, 73f).close() })
        part(Shape.of { move(34f, 44f).curve(24f, 30f, 20f, 16f, 24f, 1f).curve(36f, 6f, 50f, 18f, 60f, 38f).curve(54f, 50f, 42f, 52f, 34f, 44f).close() })
        for (i in 0..2) line(Shape.of { move(31f + i * 5f, 14f + i * 5f).curve(34f + i * 5f, 24f + i * 4f, 40f + i * 4f, 32f + i * 2f, 47f + i * 3f, 38f + i) }.turned(t), Tint.fade(0xFF5B6B7A.toInt(), 0.35f), t.a * 0.6f)
        fill(Shape.circle(77f, 35.5f, 1.2f).turned(t), 0xFF37474F.toInt())
        line(Shape.of { move(89f, 40f).curve(94f, 44f, 96f, 49f, 97f, 55f) }.turned(t), c(1), t.a * 0.9f)
        for ((x, y, a) in listOf(Triple(92f, 43f, 60f), Triple(94.5f, 47f, 150f), Triple(95.5f, 49f, 40f), Triple(97f, 55f, 170f))) t.apply(Spot(x, y)).let { leaf(it.x, it.y, t.a * 8f, a, c(1)) }
    }

    fun birds() {
        for ((x, y, s) in listOf(Triple(0.2f, 0.62f, 0.2f), Triple(0.46f, 0.34f, 0.26f), Triple(0.72f, 0.56f, 0.17f), Triple(0.86f, 0.24f, 0.13f), Triple(0.33f, 0.86f, 0.11f))) {
            val u = b.w * s
            val px = b.x + b.w * x
            val py = b.y + b.h * y
            fill(Shape.of { move(px - u / 2, py - u * 0.12f).curve(px - u * 0.32f, py - u * 0.3f, px - u * 0.1f, py - u * 0.2f, px, py).curve(px + u * 0.1f, py - u * 0.2f, px + u * 0.32f, py - u * 0.3f, px + u / 2, py - u * 0.12f).curve(px + u * 0.28f, py - u * 0.2f, px + u * 0.1f, py - u * 0.08f, px, py + u * 0.07f).curve(px - u * 0.1f, py - u * 0.08f, px - u * 0.28f, py - u * 0.2f, px - u / 2, py - u * 0.12f).close() }, c(0))
        }
    }

    fun laurel() {
        for (side in listOf(-1f, 1f)) {
            val r = min(b.w / 2, b.h * 0.52f) * 0.86f
            line(Shape.arcLine(b.cx, b.cy, r, r, 90f, side * -140f), c(0), r * 0.025f)
            for (i in 0..9) {
                val t = 90f - side * (12f + i * 13.5f)
                val p = polar(b.cx, b.cy, r, t)
                val along = t + if (side > 0) 0f else 180f
                leaf(p.x, p.y, r * (0.34f - i * 0.012f), along + side * -34f + if (side > 0) 0f else 0f, c(0))
                leaf(p.x, p.y, r * (0.3f - i * 0.012f), along + side * 34f, Tint.lighter(c(0), 0.12f))
            }
        }
    }

    fun flourish() {
        val h = b.h
        val y = b.cy
        val ink = gold(c(0), b)
        for (side in listOf(-1f, 1f)) {
            fun x(v: Float) = b.cx + side * v * b.w / 2
            ops += Op.Stroke(Shape.of { move(x(0.08f), y).curve(x(0.2f), y - h * 0.62f, x(0.34f), y - h * 0.5f, x(0.34f), y - h * 0.05f).curve(x(0.34f), y + h * 0.32f, x(0.22f), y + h * 0.3f, x(0.23f), y).curve(x(0.24f), y - h * 0.16f, x(0.29f), y - h * 0.12f, x(0.285f), y) }, ink, h * 0.055f)
            ops += Op.Stroke(Shape.of { move(x(0.3f), y + h * 0.2f).curve(x(0.45f), y + h * 0.42f, x(0.6f), y - h * 0.3f, x(1f), y) }, ink, h * 0.05f)
            fill(Shape.oval(Box(x(0.34f) - h * 0.05f, y - h * 0.46f, h * 0.1f, h * 0.18f)), ink)
        }
        fill(Shape.polygon(Spot(b.cx, y - h * 0.24f), Spot(b.cx + h * 0.17f, y), Spot(b.cx, y + h * 0.24f), Spot(b.cx - h * 0.17f, y)), ink)
    }

    // ---- Sky, water and land ----

    fun clouds() {
        for (layer in 0..2) {
            val n = 9
            for (i in 0..n) {
                val r = b.h * chance(0.2f, 0.34f) * (1 - layer * 0.12f)
                val x = b.x + b.w * i / n + chance(-0.3f, 0.3f) * r
                val y = b.bottom - b.h * (0.42f - layer * 0.19f) + chance(-0.25f, 0.25f) * r
                fill(Shape.circle(x, y, r), Ink.Radial(Spot(x - r * 0.2f, y - r * 0.35f), r * 1.15f, listOf(Stop(0f, Tint.fade(c(0), 0.98f)), Stop(0.6f, Tint.fade(c(0), 0.8f)), Stop(1f, Tint.fade(Tint.mix(c(0), c(1), 0.6f), 0f)))))
            }
        }
        fill(Shape.box(Box(b.x, b.bottom - b.h * 0.1f, b.w, b.h * 0.1f)), Tint.fade(c(0), 0.85f))
    }

    fun waves(top: Boolean) {
        val n = colors.size
        for (i in 0 until n) {
            val up = b.h * (1f - i * 0.8f / n)
            fun y(v: Float) = if (top) b.y + v else b.bottom - v
            val shape = Shape.of {
                move(b.x, y(0f)).line(b.x, y(up * (0.62f + 0.2f * (i % 2))))
                curve(b.x + b.w * 0.28f, y(up * (1.12f - 0.4f * (i % 2))), b.x + b.w * 0.55f, y(up * (0.18f + 0.5f * (i % 2))), b.right, y(up * (0.86f - 0.3f * (i % 2))))
                line(b.right, y(0f)).close()
            }
            fill(shape, fade(Spot(b.x, 0f), Spot(b.right, 0f), Tint.darker(c(n - 1 - i), 0.08f), Tint.lighter(c(n - 1 - i), 0.12f)))
        }
    }

    fun ribbon() {
        val h = b.h * 0.72f
        val fold = b.w * 0.08f
        val dark = Tint.darker(c(0), 0.35f)
        for (side in listOf(-1f, 1f)) {
            val e = b.cx + side * b.w / 2
            val i = e - side * fold * 1.7f
            fill(Shape.polygon(Spot(i, b.y + b.h * 0.26f), Spot(e, b.y + b.h * 0.26f), Spot(e - side * fold * 0.5f, b.y + b.h * 0.63f), Spot(e, b.bottom), Spot(i, b.bottom)), Tint.darker(c(0), 0.18f))
            fill(Shape.polygon(Spot(i, b.y + h), Spot(i - side * fold * 0.7f, b.y + h), Spot(i, b.bottom)), dark)
        }
        val main = Box(b.x + fold, b.y, b.w - 2 * fold, h)
        fill(Shape.box(main), fade(Spot(0f, main.y), Spot(0f, main.bottom), Tint.lighter(c(0), 0.12f), Tint.darker(c(0), 0.08f)))
        line(Shape.box(main.inset(main.w * 0.008f, main.h * 0.09f)), Tint.fade(Tint.WHITE, 0.55f), main.h * 0.018f)
    }

    fun mandala() {
        val r = min(b.w, b.h) / 2
        val w = r * 0.012f
        for ((n, near, far, wide) in listOf(Quad4(24, 0.78f, 1f, 0.2f), Quad4(16, 0.52f, 0.8f, 0.24f), Quad4(12, 0.28f, 0.56f, 0.24f), Quad4(8, 0f, 0.3f, 0.2f))) {
            for (i in 0 until n) {
                val t = Turn.move(b.cx, b.cy) * Turn.rotate(i * 360f / n)
                val s = Shape.of { move(0f, -r * near).curve(-r * wide / 1.6f, -r * (near + (far - near) * 0.35f), -r * wide / 2, -r * (near + (far - near) * 0.75f), 0f, -r * far).curve(r * wide / 2, -r * (near + (far - near) * 0.75f), r * wide / 1.6f, -r * (near + (far - near) * 0.35f), 0f, -r * near).close() }
                line(s.turned(t), c(0), w)
                fill(Shape.circle(0f, -r * (near + (far - near) * 0.62f), w * 1.6f).turned(t), c(0))
            }
            line(Shape.circle(b.cx, b.cy, r * far * 0.985f), c(0), w * 0.8f)
        }
    }

    private data class Quad4(val n: Int, val near: Float, val far: Float, val wide: Float)

    private fun palm(x: Float, foot: Float, h: Float, lean: Float) {
        val top = Spot(x + lean, foot - h)
        fill(Shape.of { move(x - h * 0.03f, foot).curve(x - h * 0.02f + lean * 0.1f, foot - h * 0.4f, top.x - h * 0.05f - lean * 0.1f, foot - h * 0.7f, top.x - h * 0.008f, top.y).line(top.x + h * 0.012f, top.y).curve(top.x - h * 0.02f, foot - h * 0.7f, x + h * 0.02f + lean * 0.1f, foot - h * 0.4f, x + h * 0.03f, foot).close() }, c(0))
        for (i in 0..8) {
            val dir = -200f + i * 27.5f
            val len = h * 0.42f * (0.86f + 0.14f * cosine(dir * 2))
            val end = Spot(top.x + len * cosine(dir), top.y + len * sine(dir) * 0.62f + len * 0.34f)
            val mid = Spot(top.x + len * 0.55f * cosine(dir), top.y + len * 0.62f * sine(dir) - len * 0.13f)
            line(Shape.of { move(top.x, top.y).bend(mid.x, mid.y, end.x, end.y) }, c(0), h * 0.012f)
            for (k in 1..13) {
                val t = k / 13f
                val p = Spot((1 - t) * (1 - t) * top.x + 2 * t * (1 - t) * mid.x + t * t * end.x, (1 - t) * (1 - t) * top.y + 2 * t * (1 - t) * mid.y + t * t * end.y)
                val drop = h * 0.13f * sin(PI.toFloat() * (0.15f + 0.8f * t))
                fill(Shape.of { move(p.x, p.y).line(p.x + h * 0.012f, p.y).line(p.x + cosine(dir) * drop * 0.45f, p.y + drop).close() }, c(0))
            }
        }
    }

    fun palms() {
        palm(b.x + b.w * 0.3f, b.bottom, b.h * 0.8f, b.w * 0.1f)
        palm(b.x + b.w * 0.62f, b.bottom, b.h * 0.58f, -b.w * 0.05f)
        palm(b.x + b.w * 0.8f, b.bottom, b.h * 0.68f, b.w * 0.04f)
        fill(Shape.of { move(b.x, b.bottom).curve(b.x + b.w * 0.3f, b.bottom - b.h * 0.06f, b.x + b.w * 0.7f, b.bottom - b.h * 0.05f, b.right, b.bottom).close() }, c(0))
    }

    fun hills() {
        fill(Shape.circle(b.x + b.w * 0.72f, b.y + b.h * 0.3f, b.h * 0.15f), c(3))
        for (i in 2 downTo 0) {
            val y = b.y + b.h * (0.36f + (2 - i) * 0.2f)
            fill(
                Shape.of { move(b.x, b.bottom).line(b.x, y + b.h * 0.12f).curve(b.x + b.w * (0.16f + i * 0.05f), y - b.h * 0.18f, b.x + b.w * (0.32f + i * 0.04f), y - b.h * 0.1f, b.x + b.w * 0.5f, y + b.h * 0.08f).curve(b.x + b.w * 0.66f, y + b.h * 0.2f, b.x + b.w * (0.8f - i * 0.05f), y - b.h * 0.2f, b.right, y).line(b.right, b.bottom).close() },
                fade(Spot(0f, y - b.h * 0.1f), Spot(0f, b.bottom), Tint.lighter(c(i), 0.1f), Tint.darker(c(i), 0.15f)),
            )
        }
    }

    // ---- Modern patterns ----

    fun tiles(rows: Int) {
        val s = b.h / rows
        val columns = max(1, Math.round(b.w / s))
        val w = b.w / columns
        for (r in 0 until rows) for (k in 0 until columns) {
            val x = b.x + k * w
            val y = b.y + r * s
            val back = c((r * 3 + k * 2) % colors.size)
            val front = c((r * 3 + k * 2 + 1 + (chance() * (colors.size - 1)).toInt()) % colors.size).let { if (it == back) c((r * 3 + k * 2 + 1) % colors.size) else it }
            fill(Shape.box(Box(x, y, w * 1.004f, s * 1.004f)), back)
            when ((chance() * 7).toInt()) {
                0 -> fill(Shape.slice(x, y, min(w, s), 0f, 90f), front)
                1 -> fill(Shape.slice(x + w, y + s, min(w, s), 180f, 90f), front)
                2 -> fill(Shape.slice(x + w / 2, y + s, min(w, s) / 2, 180f, 180f), front)
                3 -> fill(Shape.circle(x + w / 2, y + s / 2, min(w, s) * 0.32f), front)
                4 -> fill(Shape.polygon(Spot(x, y + s), Spot(x + w, y), Spot(x + w, y + s)), front)
                5 -> for (i in 0..2) fill(Shape.box(Box(x, y + s * (0.08f + i * 0.32f), w, s * 0.16f)), front)
                else -> { fill(Shape.slice(x, y + s, min(w, s), 270f, 90f), front); fill(Shape.slice(x, y + s, min(w, s) * 0.5f, 270f, 90f), back) }
            }
        }
    }

    fun arcs() {
        val r = min(b.w, b.h)
        for ((n, place) in listOf(Spot(b.x, b.bottom), Spot(b.right, b.y)).withIndex()) {
            val from = if (n == 0) 270f else 90f
            for (i in colors.indices) fill(Shape.slice(place.x, place.y, r * (0.92f - n * 0.3f) * (1 - i / colors.size.toFloat()), from, 90f), c(if (n == 0) i else colors.size - 1 - i))
        }
    }

    fun foliage() {
        val u = min(b.w, b.h)
        for (stem in 0..2) {
            val x = b.right - u * (0.05f + stem * 0.16f)
            val lean = -u * (0.25f + stem * 0.12f)
            for (i in 0..7) {
                val t = i / 8f
                val px = x + lean * t * t
                val py = b.bottom - b.h * t * (0.95f - stem * 0.18f)
                val color = Tint.fade(Tint.mix(c(0), c(1), stem / 2.5f), 0.85f)
                leaf(px, py, u * (0.27f - t * 0.12f), -72f - t * 18f, color)
                leaf(px, py, u * (0.25f - t * 0.12f), 34f - t * 30f, color)
            }
        }
    }

    fun confetti() {
        for (i in 0 until 60) {
            val x = b.x + b.w * chance()
            val y = b.y + b.h * chance() * chance()
            val s = min(b.w, b.h) * chance(0.012f, 0.032f)
            val t = Turn.move(x, y) * Turn.rotate(chance(0f, 180f))
            fill((if (i % 3 == 0) Shape.circle(0f, 0f, s * 0.7f) else Shape.box(Box(-s, -s * 0.4f, 2 * s, s * 0.8f), s * 0.2f)).turned(t), c(i))
        }
    }

    /** Soft stains that run into each other, like wet paint on paper. */
    fun water() {
        for (i in 0 until 16) {
            val r = min(b.w, b.h) * chance(0.22f, 0.5f)
            val x = b.x + b.w * chance()
            val y = b.y + b.h * chance()
            fill(Shape.circle(x, y, r), Ink.Radial(Spot(x, y), r, listOf(Stop(0f, Tint.fade(c(i), 0.42f)), Stop(0.7f, Tint.fade(c(i), 0.24f)), Stop(1f, Tint.fade(c(i), 0f)))))
        }
    }
}
