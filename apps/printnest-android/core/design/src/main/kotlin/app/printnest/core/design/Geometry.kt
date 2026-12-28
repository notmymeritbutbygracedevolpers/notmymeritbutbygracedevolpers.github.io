package app.printnest.core.design

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class Spot(val x: Float, val y: Float) {
    operator fun plus(o: Spot) = Spot(x + o.x, y + o.y)
    operator fun minus(o: Spot) = Spot(x - o.x, y - o.y)
    operator fun times(f: Float) = Spot(x * f, y * f)
}

data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    val cx: Float get() = x + w / 2
    val cy: Float get() = y + h / 2
    fun inset(by: Float) = Box(x + by, y + by, w - 2 * by, h - 2 * by)
    fun inset(dx: Float, dy: Float) = Box(x + dx, y + dy, w - 2 * dx, h - 2 * dy)
}

/** Moves, turns and scales. The point (x, y) goes to (a*x + c*y + e, b*x + d*y + f). */
data class Turn(val a: Float = 1f, val b: Float = 0f, val c: Float = 0f, val d: Float = 1f, val e: Float = 0f, val f: Float = 0f) {
    fun apply(p: Spot) = Spot(a * p.x + c * p.y + e, b * p.x + d * p.y + f)

    /** First [other], then this. */
    operator fun times(other: Turn) = Turn(
        a * other.a + c * other.b, b * other.a + d * other.b, a * other.c + c * other.d, b * other.c + d * other.d, a * other.e + c * other.f + e, b * other.e + d * other.f + f,
    )

    companion object {
        fun move(x: Float, y: Float) = Turn(e = x, f = y)
        fun scale(x: Float, y: Float = x) = Turn(a = x, d = y)
        fun rotate(degrees: Float, cx: Float = 0f, cy: Float = 0f): Turn {
            val t = degrees * PI.toFloat() / 180
            val s = sin(t)
            val c = cos(t)
            return Turn(c, s, -s, c, cx - c * cx + s * cy, cy - s * cx - c * cy)
        }
    }
}

/** An outline of straight and curved pieces. */
class Shape private constructor(val steps: List<Step>) {
    sealed interface Step
    data class Move(val p: Spot) : Step
    data class Line(val p: Spot) : Step
    data class Curve(val a: Spot, val b: Spot, val p: Spot) : Step
    data object Close : Step

    fun turned(t: Turn) = Shape(
        steps.map { s ->
            when (s) {
                is Move -> Move(t.apply(s.p))
                is Line -> Line(t.apply(s.p))
                is Curve -> Curve(t.apply(s.a), t.apply(s.b), t.apply(s.p))
                Close -> Close
            }
        },
    )

    operator fun plus(other: Shape) = Shape(steps + other.steps)
    override fun equals(other: Any?): Boolean = other is Shape && other.steps == steps
    override fun hashCode(): Int = steps.hashCode()

    class Pen {
        private val steps = ArrayList<Step>()
        private var last = Spot(0f, 0f)

        fun move(x: Float, y: Float) = apply { last = Spot(x, y); steps += Move(last) }
        fun line(x: Float, y: Float) = apply { last = Spot(x, y); steps += Line(last) }
        fun curve(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float) = apply { last = Spot(x, y); steps += Curve(Spot(ax, ay), Spot(bx, by), last) }

        /** A curve with a single handle. */
        fun bend(ax: Float, ay: Float, x: Float, y: Float) = curve(last.x + (ax - last.x) * 2 / 3, last.y + (ay - last.y) * 2 / 3, x + (ax - x) * 2 / 3, y + (ay - y) * 2 / 3, x, y)
        fun close() = apply { steps += Close }

        /** Goes on along an oval, from the angle [from] over [sweep] degrees. The pen has to stand at the first point already. */
        fun arc(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, sweep: Float) = apply {
            val pieces = (kotlin.math.abs(sweep) / 60).toInt() + 1
            val step = sweep / pieces
            val k = 4f / 3f * kotlin.math.tan(step * PI.toFloat() / 180 / 4)
            for (i in 0 until pieces) {
                val a = from + i * step
                val b = a + step
                curve(
                    cx + rx * (cosine(a) - k * sine(a)), cy + ry * (sine(a) + k * cosine(a)), cx + rx * (cosine(b) + k * sine(b)), cy + ry * (sine(b) - k * cosine(b)),
                    cx + rx * cosine(b), cy + ry * sine(b),
                )
            }
        }
        fun shape() = Shape(steps.toList())
    }

    companion object {
        private const val ROUND = 0.5523f
        val EMPTY = Shape(emptyList())

        fun of(draw: Pen.() -> Unit): Shape = Pen().apply(draw).shape()

        fun box(b: Box, radius: Float = 0f): Shape {
            val r = radius.coerceIn(0f, minOf(b.w, b.h) / 2)
            if (r == 0f) return of { move(b.x, b.y).line(b.right, b.y).line(b.right, b.bottom).line(b.x, b.bottom).close() }
            val k = r * (1 - ROUND)
            return of {
                move(b.x + r, b.y).line(b.right - r, b.y).curve(b.right - k, b.y, b.right, b.y + k, b.right, b.y + r)
                line(b.right, b.bottom - r).curve(b.right, b.bottom - k, b.right - k, b.bottom, b.right - r, b.bottom)
                line(b.x + r, b.bottom).curve(b.x + k, b.bottom, b.x, b.bottom - k, b.x, b.bottom - r)
                line(b.x, b.y + r).curve(b.x, b.y + k, b.x + k, b.y, b.x + r, b.y).close()
            }
        }

        fun oval(b: Box): Shape {
            val kx = b.w / 2 * ROUND
            val ky = b.h / 2 * ROUND
            return of {
                move(b.cx, b.y).curve(b.cx + kx, b.y, b.right, b.cy - ky, b.right, b.cy).curve(b.right, b.cy + ky, b.cx + kx, b.bottom, b.cx, b.bottom)
                curve(b.cx - kx, b.bottom, b.x, b.cy + ky, b.x, b.cy).curve(b.x, b.cy - ky, b.cx - kx, b.y, b.cx, b.y).close()
            }
        }

        fun circle(cx: Float, cy: Float, r: Float) = oval(Box(cx - r, cy - r, 2 * r, 2 * r))

        fun polygon(vararg points: Spot): Shape = of {
            points.forEachIndexed { i, p -> if (i == 0) move(p.x, p.y) else line(p.x, p.y) }
            close()
        }

        fun star(cx: Float, cy: Float, outer: Float, inner: Float, points: Int, turn: Float = -90f): Shape = polygon(
            *Array(points * 2) { i -> polar(cx, cy, if (i % 2 == 0) outer else inner, turn + i * 180f / points) },
        )

        /** A slice of a circle from [from] degrees over [sweep] degrees. Zero points to the right, the angle grows clockwise. */
        fun slice(cx: Float, cy: Float, r: Float, from: Float, sweep: Float): Shape = of {
            move(cx, cy)
            polar(cx, cy, r, from).let { line(it.x, it.y) }
            arc(cx, cy, r, r, from, sweep)
            close()
        }

        fun arcLine(cx: Float, cy: Float, rx: Float, ry: Float, from: Float, sweep: Float): Shape = of {
            move(cx + rx * cosine(from), cy + ry * sine(from))
            arc(cx, cy, rx, ry, from, sweep)
        }

        fun line(x1: Float, y1: Float, x2: Float, y2: Float): Shape = of { move(x1, y1).line(x2, y2) }

        /** A photo frame with a round top, like the window of a church. */
        fun arch(b: Box): Shape {
            val r = b.w / 2
            val k = r * ROUND
            val top = (b.y + r).coerceAtMost(b.bottom)
            return of { move(b.x, b.bottom).line(b.x, top).curve(b.x, top - k, b.cx - k, b.y, b.cx, b.y).curve(b.cx + k, b.y, b.right, top - k, b.right, top).line(b.right, b.bottom).close() }
        }

        fun heart(b: Box): Shape = of {
            move(b.cx, b.bottom)
            curve(b.x - b.w * 0.08f, b.y + b.h * 0.55f, b.x + b.w * 0.02f, b.y - b.h * 0.05f, b.x + b.w * 0.28f, b.y)
            curve(b.x + b.w * 0.41f, b.y, b.cx, b.y + b.h * 0.12f, b.cx, b.y + b.h * 0.24f)
            curve(b.cx, b.y + b.h * 0.12f, b.x + b.w * 0.59f, b.y, b.x + b.w * 0.72f, b.y)
            curve(b.right - b.w * 0.02f, b.y - b.h * 0.05f, b.right + b.w * 0.08f, b.y + b.h * 0.55f, b.cx, b.bottom)
            close()
        }

        fun hexagon(b: Box): Shape = polygon(Spot(b.x + b.w * 0.25f, b.y), Spot(b.x + b.w * 0.75f, b.y), Spot(b.right, b.cy), Spot(b.x + b.w * 0.75f, b.bottom), Spot(b.x + b.w * 0.25f, b.bottom), Spot(b.x, b.cy))
    }
}

internal fun cosine(degrees: Float) = cos(degrees * PI.toFloat() / 180)
internal fun sine(degrees: Float) = sin(degrees * PI.toFloat() / 180)
internal fun polar(cx: Float, cy: Float, r: Float, degrees: Float) = Spot(cx + r * cosine(degrees), cy + r * sine(degrees))
internal fun distance(a: Spot, b: Spot) = hypot(a.x - b.x, a.y - b.y)

/** Colours as whole numbers, alpha first, the way Android keeps them. */
object Tint {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val BLACK = 0xFF000000.toInt()
    const val CLEAR = 0

    fun of(hex: Long): Int = (hex or 0xFF000000L).toInt()
    fun alpha(c: Int): Float = (c ushr 24) / 255f
    fun fade(c: Int, alpha: Float): Int = (c and 0xFFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24)

    fun mix(a: Int, b: Int, t: Float): Int {
        fun part(shift: Int): Int = ((a ushr shift and 0xFF) + ((b ushr shift and 0xFF) - (a ushr shift and 0xFF)) * t).toInt().coerceIn(0, 255) shl shift
        return part(24) or part(16) or part(8) or part(0)
    }

    fun lighter(c: Int, t: Float) = mix(c, (c and 0xFF000000.toInt()) or 0xFFFFFF, t)
    fun darker(c: Int, t: Float) = mix(c, c and 0xFF000000.toInt(), t)
    fun light(c: Int): Float = ((c ushr 16 and 0xFF) * 0.299f + (c ushr 8 and 0xFF) * 0.587f + (c and 0xFF) * 0.114f) / 255

    /** Black or white, whatever can be read better on [c]. */
    fun on(c: Int): Int = if (light(c) > 0.6f) 0xFF1B1B1F.toInt() else WHITE
}

data class Stop(val at: Float, val color: Int)

/** What a surface is painted with. Places of a gradient are on the page, like the shape itself. */
sealed interface Ink {
    data class Plain(val color: Int) : Ink
    data class Linear(val from: Spot, val to: Spot, val stops: List<Stop>) : Ink
    data class Radial(val center: Spot, val radius: Float, val stops: List<Stop>) : Ink
}

/** One step of a drawing. The same steps go to the screen, to the printer and into an SVG file. */
sealed interface Op {
    data class Fill(val shape: Shape, val ink: Ink) : Op
    data class Stroke(val shape: Shape, val ink: Ink, val width: Float, val dash: List<Float> = emptyList(), val round: Boolean = true) : Op

    /** A line of text whose foot is at [y]. [spacing] is added after each letter, in parts of the size. */
    data class Text(val text: String, val x: Float, val y: Float, val face: Face, val size: Float, val ink: Ink, val anchor: Side = Side.START, val spacing: Float = 0f, val outline: Int = 0, val outlineWidth: Float = 0f) : Op

    /** [stretch] gives the picture exactly the size of [box]. Otherwise it fills the box in its own proportions. [hue] turns its colours by so many degrees. */
    data class Picture(val photo: String, val box: Box, val crop: Crop, val clip: Shape, val look: String = "", val stretch: Boolean = false, val hue: Int = 0) : Op {
        fun place(aspect: Float): Box = if (stretch) box else crop.place(box, aspect)
    }
    data class Group(val turn: Turn, val opacity: Float, val ops: List<Op>, val clip: Shape? = null) : Op
}

enum class Side { START, MIDDLE, END }

/** The part of a photo that is shown. The photo fills its frame, [zoom] makes it larger, [dx] and [dy] move it by parts of the frame. */
data class Crop(val zoom: Float = 1f, val dx: Float = 0f, val dy: Float = 0f) {
    /** Where the whole photo with the given [aspect] lies so that it covers [box]. */
    fun place(box: Box, aspect: Float): Box {
        val scale = maxOf(box.w / aspect, box.h) * zoom.coerceIn(0.2f, 8f)
        val w = scale * aspect
        // The photo may be moved only as far as it covers the frame. One that is smaller may go to the edge of the frame.
        // Rounding can make a photo that just fits a hair too small.
        val spareX = kotlin.math.abs(w - box.w) / 2
        val spareY = kotlin.math.abs(scale - box.h) / 2
        return Box(box.cx - w / 2 + (dx * box.w).coerceIn(-spareX, spareX), box.cy - scale / 2 + (dy * box.h).coerceIn(-spareY, spareY), w, scale)
    }
}
