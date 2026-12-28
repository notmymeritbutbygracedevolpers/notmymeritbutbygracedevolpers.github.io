package app.printnest.core.design

/**
 * A frame around a photo. [ratio] is the width of its picture divided by the height, [open] the opening in parts of the
 * picture. [rays] tells how far the opening reaches from its middle in directions that go once around, in thousandths of
 * half its width and height, so that every shape fits exactly.
 */
data class Rim(val picture: String, val ratio: Float, val open: Box, val rays: List<Int> = emptyList()) {
    /** Where the whole picture lies when the opening is at [place]. */
    fun around(place: Box): Box = (place.w / open.w).let { w -> (place.h / open.h).let { h -> Box(place.x - open.x * w, place.y - open.y * h, w, h) } }

    /** The width of the opening divided by its height, as it looks in the picture. */
    val openRatio: Float get() = open.w * ratio / open.h

    /** The opening at [place], [spare] larger, so that the photo reaches a little below the frame. */
    fun opening(place: Box, spare: Float = SPARE): Shape {
        if (rays.size < LEAST_RAYS) return Shape.box(Box(place.x - place.w * spare / 2, place.y - place.h * spare / 2, place.w * (1 + spare), place.h * (1 + spare)))
        val step = 360f / rays.size
        return Shape.polygon(*Array(rays.size) { i -> (rays[i] / 1000f + spare).let { r -> Spot(place.cx + place.w / 2 * r * cosine(i * step), place.cy + place.h / 2 * r * sine(i * step)) } })
    }

    companion object {
        const val LEAST_RAYS = 8
        private const val SPARE = 0.035f

        /**
         * Finds the opening of a frame in a picture. [solid] tells for a dot whether the frame covers it. Null when the
         * middle is covered, or when nothing is around it.
         */
        fun find(picture: String, width: Int, height: Int, rays: Int = 96, solid: (Int, Int) -> Boolean): Rim? {
            val mx = width / 2
            val my = height / 2
            if (width < 8 || height < 8 || solid(mx, my)) return null
            // From the middle to all sides until the frame begins.
            fun reach(from: Spot, degrees: Float): Spot? {
                val dx = cosine(degrees)
                val dy = sine(degrees)
                var d = 1f
                while (true) {
                    val x = (from.x + dx * d).toInt()
                    val y = (from.y + dy * d).toInt()
                    if (x !in 0 until width || y !in 0 until height) return null
                    if (solid(x, y)) return Spot(from.x + dx * d, from.y + dy * d)
                    d += 1f
                }
            }
            fun box(points: List<Spot>) = points.minOf { it.x }.let { l -> points.minOf { it.y }.let { t -> Box(l, t, points.maxOf { it.x } - l, points.maxOf { it.y } - t) } }
            val first = (0 until rays).map { reach(Spot(mx.toFloat(), my.toFloat()), it * 360f / rays) ?: return null }
            // Once more from the middle of the opening itself, which need not be the middle of the picture.
            val b = box(first).takeIf { it.w > 4 && it.h > 4 } ?: return null
            val all = (0 until rays * 2).map { reach(Spot(b.cx, b.cy), it * 180f / rays) ?: return null }
            val open = box(all).takeIf { it.w > 4 && it.h > 4 } ?: return null
            val list = (0 until rays).map { i ->
                // The directions count in an opening that is pressed into a square, so they are looked up there.
                val a = i * 360f / rays
                val p = reach(Spot(open.cx, open.cy), degrees(open.w / 2 * cosine(a), open.h / 2 * sine(a))) ?: return null
                (kotlin.math.hypot((p.x - open.cx) / (open.w / 2), (p.y - open.cy) / (open.h / 2)) * 1000).toInt().coerceIn(50, 1500)
            }
            return Rim(picture, width / height.toFloat(), Box(open.x / width, open.y / height, open.w / width, open.h / height), list)
        }

        private fun degrees(x: Float, y: Float): Float = (kotlin.math.atan2(y, x) * 180 / kotlin.math.PI).toFloat()
    }
}

enum class RealKind(val label: String) { FRAME("Frames"), FLOWERS("Flowers"), THING("Candles, crosses, more"), PAPER("Backgrounds") }

/** A picture that comes with the app. All of them were made for it in a virtual photo studio, in print quality. Around a flame there are [light] dots in which its light runs out. */
class Real(val id: String, val label: String, val kind: RealKind, val width: Int, val height: Int, open: Box? = null, rays: String = "", private val light: Int = 0) {
    val name: String get() = Reals.PREFIX + id
    val ratio: Float get() = width / height.toFloat()

    /** How much of the height the thing itself takes, without the light around it. */
    val body: Float get() = 1f - 2f * light / height

    /** Only for frames: how a photo goes into them. */
    val rim: Rim? = open?.let { Rim(Reals.PREFIX + id, width / height.toFloat(), it, rays.split(' ').mapNotNull(String::toIntOrNull)) }
}

object Reals {
    const val PREFIX = "real:"
    val ALL: List<Real> = RealList.make()
    private val byName = ALL.associateBy { it.name }

    fun isBuiltIn(name: String): Boolean = name.startsWith(PREFIX)
    fun of(name: String): Real? = byName[name] ?: byName[PREFIX + name]
    fun kind(kind: RealKind): List<Real> = ALL.filter { it.kind == kind }
}
