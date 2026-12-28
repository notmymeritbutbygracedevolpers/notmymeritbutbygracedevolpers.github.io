package app.printnest.core.design

import kotlin.math.PI
import kotlin.math.sin

/** Little moving pictures that show what to do. Each one is drawn on a field of 320 x 200 for a moment between 0 and 1. */
enum class Guide(private val make: Stage.() -> Unit) {
    PRINT({ printer(sheet = t, cover = false) }),
    PRINT_COLOR({ printer(sheet = t, cover = false, colorful = true) }),
    COVER({ placeCover() }),
    CABLE({ cable() }),
    SCAN_GLASS({ glass() }),
    CAMERA({ camera() }),
    CROP({ crop() }),
    CLEAN({ clean() }),
    PHOTO_SHEET({ photoSheet() }),
    CUT({ cut() }),
    LEAVE({ leave() }),
    PRIVATE({ secret() }),
    FILES({ files() }),
    SEND({ send() }),
    READY({ printer(sheet = 1f, cover = false); tick(252f, 52f, 26f) }),
    POLICY({ policy() }),
    PAGES({ pages() }),
    WRITE({ write() }),
    EVENT({ event() }),
    REMIND({ remind() }),
    ARRIVE({ arrive() }),
    CABINET({ cabinet() }),
    RENEW({ renew() }),
    LEDGER({ ledger() }),
    LINK({ link() }),
    KEYS({ keys() }),
    MAGNIFY({ magnify() }),
    CUT_OUT({ cutOut() }),
    DESK({ desk() }),
    JOBS({ jobs() }),
    ;

    fun draw(moment: Float, dark: Boolean = false): List<Op> {
        val ops = ArrayList<Op>()
        Stage(moment.coerceIn(0f, 1f), dark, ops).make()
        return ops
    }

    companion object {
        const val WIDTH = 320f
        const val HEIGHT = 200f
    }
}

internal class Stage(val t: Float, dark: Boolean, private val ops: MutableList<Op>) {
    val body = if (dark) Tint.of(0x3A4A63) else Tint.of(0x223250)
    val top = if (dark) Tint.of(0x51668A) else Tint.of(0x34496F)
    val deep = if (dark) Tint.of(0x222C3D) else Tint.of(0x141E33)
    val soft = if (dark) 0x33FFFFFF else 0x1F14213D
    val cyan = Tint.of(0x00AEEF)
    val pink = Tint.of(0xEC008C)
    val yellow = Tint.of(0xFFD400)
    val green = Tint.of(0x22B573)
    val paper = Tint.WHITE

    fun fill(s: Shape, c: Int) { ops += Op.Fill(s, Ink.Plain(c)) }
    fun fill(s: Shape, a: Int, b: Int, from: Spot, to: Spot) { ops += Op.Fill(s, Ink.Linear(from, to, listOf(Stop(0f, a), Stop(1f, b)))) }
    fun line(s: Shape, c: Int, w: Float) { ops += Op.Stroke(s, Ink.Plain(c), w) }
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int) = fill(Shape.box(Box(x, y, w, h), r), c)
    fun ease(v: Float): Float = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    fun part(from: Float, to: Float) = ease((t - from) / (to - from))
    fun shadow(x: Float, y: Float, w: Float) = fill(Shape.oval(Box(x - w / 2, y - 5f, w, 10f)), soft)
    fun group(turn: Turn, see: Float = 1f, clip: Shape? = null, draw: Stage.() -> Unit) {
        val inner = ArrayList<Op>()
        Stage(t, false, inner).draw()
        ops += Op.Group(turn, see, inner, clip)
    }

    fun write(text: String, x: Float, y: Float, size: Float, color: Int, side: Side) { ops += Op.Text(text, x, y, Face.INTER_BOLD, size, Ink.Plain(color), side) }

    fun lines(x: Float, y: Float, w: Float, count: Int, step: Float, c: Int = 0xFFC3CEDA.toInt()) = repeat(count) { box(x, y + it * step, if (it % 3 == 2) w * 0.62f else w, step * 0.34f, step * 0.17f, c) }

    fun document(x: Float, y: Float, w: Float, h: Float, colorful: Boolean) {
        box(x, y, w, h, 2.5f, paper)
        line(Shape.box(Box(x, y, w, h), 2.5f), 0x3314213D, 0.8f)
        if (colorful) {
            box(x + w * 0.12f, y + h * 0.1f, w * 0.76f, h * 0.22f, 2f, cyan)
            fill(Shape.circle(x + w * 0.3f, y + h * 0.21f, h * 0.06f), yellow)
            box(x + w * 0.5f, y + h * 0.17f, w * 0.3f, h * 0.08f, 2f, pink)
        } else box(x + w * 0.12f, y + h * 0.12f, w * 0.5f, h * 0.07f, 1.5f, 0xFF3B4A5E.toInt())
        lines(x + w * 0.12f, y + h * 0.42f, w * 0.76f, 5, h * 0.1f)
    }

    /** The printer from the front, with its paper support behind, the lid on top and the ink tanks at the side. */
    fun printer(sheet: Float, cover: Boolean, colorful: Boolean = false, x: Float = 160f, foot: Float = 176f) {
        shadow(x, foot + 2f, 216f)
        fill(Shape.polygon(Spot(x - 62f, foot - 152f), Spot(x + 62f, foot - 152f), Spot(x + 70f, foot - 84f), Spot(x - 70f, foot - 84f)), top)
        val down = part(0f, 0.32f)
        if (!cover && sheet < 0.45f) document(x - 46f, foot - 168f + down * 72f, 92f, 88f, colorful)
        box(x - 100f, foot - 92f, 200f, 24f, 9f, top)
        box(x - 100f, foot - 78f, 200f, 78f, 11f, body)
        box(x - 100f, foot - 82f, 200f, 9f, 4f, deep)
        box(x + 66f, foot - 62f, 26f, 46f, 5f, deep)
        for ((i, c) in listOf(Tint.of(0x10151E), cyan, pink, yellow).withIndex()) box(x + 69f + i * 5.4f, foot - 40f + i * 2.4f, 4.2f, 20f - i * 2.4f, 1.6f, c)
        fill(Shape.circle(x - 84f, foot - 60f, 4f), if (sheet >= 1f) green else Tint.mix(green, Tint.WHITE, (sin(t * PI.toFloat() * 6) + 1) / 3))
        box(x - 74f, foot - 63f, 20f, 6f, 3f, top)
        box(x - 62f, foot - 44f, 124f, 9f, 4f, deep)
        val out = part(0.36f, 0.9f)
        if (!cover && out > 0f) {
            val h = 62f * out
            fill(Shape.polygon(Spot(x - 50f, foot - 40f), Spot(x + 50f, foot - 40f), Spot(x + 56f, foot - 40f + h), Spot(x - 56f, foot - 40f + h)), paper)
            line(Shape.polygon(Spot(x - 50f, foot - 40f), Spot(x + 50f, foot - 40f), Spot(x + 56f, foot - 40f + h), Spot(x - 56f, foot - 40f + h)), 0x3314213D, 0.8f)
            if (h > 14f) lines(x - 40f, foot - 40f + h - 10f - (h / 12f).toInt() * 9f + 6f, 80f, (h / 12f).toInt(), 9f, if (colorful) Tint.mix(cyan, Tint.WHITE, 0.35f) else 0xFFC3CEDA.toInt())
        }
        if (cover) fill(Shape.polygon(Spot(x - 62f, foot - 36f), Spot(x + 62f, foot - 36f), Spot(x + 70f, foot + 6f), Spot(x - 70f, foot + 6f)), Tint.fade(top, 0.9f))
    }

    /** The cover with its long flap. The end for the amount is marked and points down, into the printer. */
    private fun envelope(x: Float, y: Float, w: Float, h: Float) {
        val c = Tint.of(0xFFF6DD)
        box(x, y, w, h, 3f, c)
        line(Shape.box(Box(x, y, w, h), 3f), Tint.of(0xC9A45C), 1f)
        line(Shape.line(x + w * 0.44f, y + 2f, x + w * 0.44f, y + h - 2f), Tint.of(0xDDBF85), 0.9f)
        box(x + w * 0.62f, y + h * 0.3f, 4f, h * 0.34f, 2f, Tint.of(0x006666))
        for (i in 0..3) box(x + w * (0.12f + i * 0.07f), y + h * 0.12f, 3f, h * (0.42f - i * 0.04f), 1.5f, Tint.of(0x006666))
        fill(Shape.circle(x + w * 0.76f, y + h * 0.86f, 8.5f), Tint.of(0x006666))
        ops += Op.Text("\u20B9", x + w * 0.76f, y + h * 0.86f + 4.3f, Face.INTER_BOLD, 12f, Ink.Plain(Tint.WHITE), Side.MIDDLE)
    }

    fun placeCover() {
        val foot = 182f
        shadow(160f, foot + 2f, 216f)
        fill(Shape.polygon(Spot(98f, foot - 152f), Spot(222f, foot - 152f), Spot(230f, foot - 84f), Spot(90f, foot - 84f)), top)
        val fall = part(0.08f, 0.6f)
        envelope(112f, -6f + fall * 34f, 96f, 104f)
        if (t < 0.62f) for (i in 0..1) {
            val y = 26f + i * 13f + part(0f, 0.5f) * 12f
            line(Shape.of { move(243f, y).line(252f, y + 9f).line(261f, y) }, pink, 4f)
        }
        val keep = ArrayList<Op>()
        Stage(1f, false, keep).printerFront(160f, foot)
        ops += keep
        if (t > 0.66f) tick(262f, 44f, 20f * part(0.66f, 0.8f))
    }

    /** Only the parts of the printer that hide the lower end of a sheet. */
    fun printerFront(x: Float, foot: Float) {
        box(x - 100f, foot - 92f, 200f, 24f, 9f, top)
        box(x - 100f, foot - 78f, 200f, 78f, 11f, body)
        box(x - 100f, foot - 82f, 200f, 9f, 4f, deep)
        box(x + 66f, foot - 62f, 26f, 46f, 5f, deep)
        for ((i, c) in listOf(Tint.of(0x10151E), cyan, pink, yellow).withIndex()) box(x + 69f + i * 5.4f, foot - 40f + i * 2.4f, 4.2f, 20f - i * 2.4f, 1.6f, c)
        fill(Shape.circle(x - 84f, foot - 60f, 4f), green)
        box(x - 74f, foot - 63f, 20f, 6f, 3f, top)
        box(x - 62f, foot - 44f, 124f, 9f, 4f, deep)
    }

    fun phone(x: Float, y: Float, w: Float, screen: Int = Tint.of(0xEAF4FB)) {
        val h = w * 1.95f
        box(x, y, w, h, w * 0.15f, deep)
        box(x + w * 0.06f, y + w * 0.06f, w * 0.88f, h - w * 0.12f, w * 0.1f, screen)
        fill(Shape.circle(x + w / 2, y + w * 0.13f, w * 0.03f), deep)
    }

    fun tick(x: Float, y: Float, r: Float) {
        if (r <= 0f) return
        fill(Shape.circle(x, y, r), green)
        line(Shape.of { move(x - r * 0.42f, y + r * 0.02f).line(x - r * 0.1f, y + r * 0.34f).line(x + r * 0.44f, y - r * 0.3f) }, Tint.WHITE, r * 0.2f)
    }

    fun cable() {
        phone(34f, 44f, 60f)
        val go = part(0.05f, 0.5f)
        printer(1f, cover = true, x = 222f, foot = 172f)
        val end = Spot(64f + 74f * go, 161f + 8f * sin(go * PI.toFloat()))
        line(Shape.of { move(64f, 161f).curve(64f, 190f, 100f, 192f, end.x, end.y + 18f * (1 - go)).curve(130f, 176f, 128f, 150f, 122f + 2f * go, 140f) }, if (go < 1f) Tint.of(0x8A97A5) else green, 4.5f)
        box(57f, 155f, 14f, 11f, 3f, Tint.of(0x8A97A5))
        box(114f, 132f, 14f, 12f, 3f, Tint.of(0x8A97A5))
        if (go >= 1f) { fill(Shape.circle(64f, 100f, 19f), green); tick(64f, 100f, 19f) } else {
            for (i in 0..2) box(48f, 78f + i * 14f, 32f, 7f, 3.5f, Tint.of(0xC6D6E2))
        }
    }

    fun glass() {
        val x = 160f
        val foot = 178f
        shadow(x, foot + 2f, 216f)
        val open = part(0f, 0.2f) - part(0.32f, 0.5f)
        box(x - 100f, foot - 70f, 200f, 70f, 11f, body)
        box(x - 100f, foot - 82f, 200f, 16f, 6f, top)
        fill(Shape.polygon(Spot(x - 82f, foot - 82f), Spot(x + 82f, foot - 82f), Spot(x + 74f, foot - 100f), Spot(x - 74f, foot - 100f)), Tint.of(0xBFE6F5))
        if (t > 0.12f) fill(Shape.polygon(Spot(x - 46f, foot - 84f), Spot(x + 34f, foot - 84f), Spot(x + 30f, foot - 98f), Spot(x - 42f, foot - 98f)), paper)
        val beam = part(0.55f, 0.95f)
        if (t > 0.52f) {
            val bx = x - 76f + 152f * beam
            fill(Shape.polygon(Spot(bx - 7f, foot - 82f), Spot(bx + 7f, foot - 82f), Spot(bx + 6f, foot - 100f), Spot(bx - 6f, foot - 100f)), Tint.of(0x7DF9FF))
        }
        val lift = 78f * open
        fill(Shape.polygon(Spot(x - 100f, foot - 100f), Spot(x + 100f, foot - 100f), Spot(x + 96f, foot - 114f - lift), Spot(x - 96f, foot - 114f - lift)), if (open > 0.05f) Tint.of(0xE8EEF4) else top, if (open > 0.05f) Tint.of(0xC9D5E0) else body, Spot(0f, foot - 114f - lift), Spot(0f, foot - 100f))
        box(x - 97f, foot - 119f - lift, 194f, 8f, 4f, top)
        fill(Shape.circle(x - 84f, foot - 50f, 4f), if (t > 0.52f) green else yellow)
        for (i in 0..2) box(x - 70f + i * 14f, foot - 54f, 9f, 8f, 3f, top)
    }

    fun camera() {
        document(120f, 58f, 92f, 122f, true)
        val near = part(0f, 0.35f)
        val corner = 14f
        val m = 14f * (1 - near)
        for ((cx, cy, dx, dy) in listOf(listOf(120f - m, 58f - m, 1f, 1f), listOf(212f + m, 58f - m, -1f, 1f), listOf(120f - m, 180f + m, 1f, -1f), listOf(212f + m, 180f + m, -1f, -1f))) {
            line(Shape.of { move(cx + dx * corner, cy).line(cx, cy).line(cx, cy + dy * corner) }, if (near >= 1f) green else cyan, 4.5f)
        }
        group(Turn.move(0f, -6f)) { phone(228f, 30f, 58f, Tint.of(0x101827)); document(238f, 52f, 38f, 52f, true) }
        val flash = part(0.5f, 0.56f) - part(0.56f, 0.7f)
        if (flash > 0f) box(112f, 50f, 108f, 138f, 6f, Tint.fade(Tint.WHITE, flash * 0.9f))
        fill(Shape.circle(257f, 121f, 9f), Tint.WHITE)
        fill(Shape.circle(257f, 121f, 6.5f), pink)
    }

    fun crop() {
        val b = Box(76f, 22f, 168f, 156f)
        fill(Shape.box(b, 8f), Tint.of(0x8CC9EE), Tint.of(0xDFF1FB), Spot(0f, b.y), Spot(0f, b.bottom))
        group(Turn(), clip = Shape.box(b, 8f)) { person(160f, 178f, 1.18f) }
        val c = part(0.1f, 0.65f)
        val w = 156f - 58f * c
        val h = 144f - 18f * c
        val f = Box(160f - w / 2, 100f - h / 2 - 4f * c, w, h)
        val shade = Tint.fade(deep, 0.5f)
        for (s in listOf(Box(b.x, b.y, b.w, f.y - b.y), Box(b.x, f.bottom, b.w, b.bottom - f.bottom), Box(b.x, f.y, f.x - b.x, f.h), Box(f.right, f.y, b.right - f.right, f.h))) box(s.x, s.y, s.w, s.h, 0f, shade)
        line(Shape.box(f), Tint.WHITE, 2f)
        for (i in 1..2) { line(Shape.line(f.x + f.w * i / 3, f.y, f.x + f.w * i / 3, f.bottom), 0x99FFFFFF.toInt(), 0.8f); line(Shape.line(f.x, f.y + f.h * i / 3, f.right, f.y + f.h * i / 3), 0x99FFFFFF.toInt(), 0.8f) }
        for (p in listOf(Spot(f.x, f.y), Spot(f.right, f.y), Spot(f.x, f.bottom), Spot(f.right, f.bottom))) { fill(Shape.circle(p.x, p.y, 7f), Tint.WHITE); fill(Shape.circle(p.x, p.y, 4.6f), pink) }
        finger(f.right + 3f, f.bottom + 4f)
    }

    /** A person made of simple shapes. */
    fun person(x: Float, foot: Float, s: Float) {
        fill(Shape.of { move(x - 46f * s, foot).curve(x - 44f * s, foot - 40f * s, x - 20f * s, foot - 46f * s, x, foot - 46f * s).curve(x + 20f * s, foot - 46f * s, x + 44f * s, foot - 40f * s, x + 46f * s, foot).close() }, Tint.of(0x2F6FB0))
        box(x - 9f * s, foot - 58f * s, 18f * s, 18f * s, 5f, Tint.of(0xB97F5C))
        fill(Shape.oval(Box(x - 21f * s, foot - 104f * s, 42f * s, 52f * s)), Tint.of(0xC98F6B))
        fill(Shape.of { move(x - 22f * s, foot - 78f * s).curve(x - 27f * s, foot - 112f * s, x - 10f * s, foot - 114f * s, x, foot - 113f * s).curve(x + 14f * s, foot - 114f * s, x + 27f * s, foot - 108f * s, x + 22f * s, foot - 78f * s).curve(x + 18f * s, foot - 94f * s, x + 6f * s, foot - 97f * s, x - 4f * s, foot - 95f * s).curve(x - 14f * s, foot - 94f * s, x - 20f * s, foot - 90f * s, x - 22f * s, foot - 78f * s).close() }, Tint.of(0x2A1D17))
        for (e in listOf(-8f, 8f)) fill(Shape.circle(x + e * s, foot - 78f * s, 2.1f * s), Tint.of(0x2A1D17))
        line(Shape.arcLine(x, foot - 69f * s, 6.5f * s, 5f * s, 20f, 140f), Tint.of(0x8E4B3A), 1.8f * s)
    }

    fun finger(x: Float, y: Float) {
        fill(Shape.circle(x, y, 13f), 0x33EC008C)
        val s = Shape.of { move(x - 5f, y).curve(x - 5f, y - 7f, x + 5f, y - 7f, x + 5f, y).line(x + 5f, y + 15f).curve(x + 14f, y + 14f, x + 21f, y + 18f, x + 21f, y + 26f).line(x + 18f, y + 44f).line(x - 4f, y + 44f).curve(x - 8f, y + 36f, x - 14f, y + 30f, x - 14f, y + 24f).curve(x - 11f, y + 20f, x - 7f, y + 23f, x - 5f, y + 26f).close() }
        fill(s, Tint.of(0xE0A47F))
        line(s, Tint.of(0x9C6644), 1.4f)
    }

    fun clean() {
        val done = part(0.15f, 0.85f)
        val b = Box(72f, 34f, 176f, 122f)
        fill(Shape.box(b, 9f), Tint.of(0xB59A72), Tint.of(0x8C7250), Spot(b.x, b.y), Spot(b.right, b.bottom))
        fun Stage.content(c: Int, photo: Int) {
            box(b.x + 14f, b.y + 16f, 40f, 50f, 4f, photo)
            fill(Shape.circle(b.x + 34f, b.y + 34f, 8f), Tint.lighter(photo, 0.4f))
            fill(Shape.arch(Box(b.x + 20f, b.y + 46f, 28f, 20f)), Tint.lighter(photo, 0.4f))
            lines(b.x + 66f, b.y + 18f, 92f, 5, 14f, c)
            lines(b.x + 14f, b.y + 88f, 144f, 2, 14f, c)
        }
        content(Tint.of(0x4A3A24), Tint.of(0x5B4B38))
        val edge = b.x + b.w * done
        group(Turn(), clip = Shape.box(Box(b.x, b.y, b.w * done, b.h), 0f)) { box(b.x, b.y, b.w, b.h, 9f, Tint.WHITE); line(Shape.box(b, 9f), 0x5514213D, 1f); content(Tint.BLACK, Tint.of(0x555555)) }
        if (done in 0.01f..0.99f) { box(edge - 2f, b.y - 10f, 4f, b.h + 20f, 2f, pink); fill(Shape.circle(edge, b.bottom + 12f, 8f), pink) }
        for ((i, p) in listOf(Spot(54f, 40f), Spot(268f, 60f), Spot(262f, 150f)).withIndex()) fill(Shape.star(p.x, p.y, 10f * done * (1f - i * 0.15f), 3.4f * done, 4), yellow)
    }

    fun photoSheet() {
        box(96f, 14f, 128f, 172f, 4f, paper)
        line(Shape.box(Box(96f, 14f, 128f, 172f), 4f), 0x3314213D, 1f)
        val n = (part(0.05f, 0.85f) * 12).toInt()
        for (i in 0 until n) {
            val x = 104f + i % 3 * 38f
            val y = 21f + i / 3 * 40.5f
            box(x, y, 35f, 38f, 1.5f, Tint.of(0xA9D8F2))
            group(Turn(), clip = Shape.box(Box(x, y, 35f, 38f))) { person(x + 17.5f, y + 38f, 0.31f) }
        }
        for (i in 1..2) ops += Op.Stroke(Shape.line(103f + i * 38f - 0.6f, 16f, 103f + i * 38f - 0.6f, 184f), Ink.Plain(0x5514213D), 0.6f, listOf(3f, 2.4f))
    }

    fun cut() {
        photoSheet()
        val y = 180f - part(0f, 0.9f) * 150f
        val open = 14f + 9f * sin(t * PI.toFloat() * 14)
        for (side in listOf(-1f, 1f)) group(Turn.move(140.5f, y) * Turn.rotate(side * open)) {
            box(-2.2f, -30f, 4.4f, 34f, 2f, Tint.of(0x9FB0C0))
            line(Shape.circle(side * 5f, 14f, 7f), pink, 4f)
        }
    }

    fun leave() {
        printer(t, cover = false, colorful = true, x = 116f)
        val go = part(0.2f, 0.75f)
        val x = 226f + 12f * go
        group(Turn.move(x - 226f, 0f)) {
            phone(226f, 52f, 54f)
            box(232f, 66f, 42f, 20f, 5f, cyan)
            lines(236f, 93f, 32f, 3, 10f, Tint.of(0xC6D6E2))
        }
        line(Shape.of { move(206f, 40f).curve(220f, 22f, 246f, 22f, 260f, 38f).line(248f, 38f).move(260f, 38f).line(260f, 26f) }, green, 4f)
    }

    fun secret() {
        phone(124f, 14f, 76f)
        val b = Box(140f, 92f, 44f, 36f)
        val close = part(0.1f, 0.45f)
        line(Shape.of { move(148f, 94f).line(148f, 82f - 10f * (1 - close)).curve(148f, 66f - 10f * (1 - close), 176f, 66f - 10f * (1 - close), 176f, 82f - 10f * (1 - close)).line(176f, if (close < 1f) 84f - 10f * (1 - close) else 94f) }, Tint.of(0x8A97A5), 6f)
        box(b.x, b.y, b.w, b.h, 8f, if (close >= 1f) green else yellow)
        fill(Shape.circle(162f, 107f, 5f), deep)
        box(160f, 108f, 4f, 11f, 2f, deep)
        for ((i, p) in listOf(Spot(70f, 60f), Spot(62f, 126f), Spot(254f, 60f), Spot(262f, 126f)).withIndex()) {
            line(Shape.line(p.x - 9f, p.y - 9f, p.x + 9f, p.y + 9f), Tint.fade(pink, 0.35f + 0.5f * part(0.4f + i * 0.08f, 0.6f + i * 0.08f)), 4f)
            line(Shape.line(p.x + 9f, p.y - 9f, p.x - 9f, p.y + 9f), Tint.fade(pink, 0.35f + 0.5f * part(0.4f + i * 0.08f, 0.6f + i * 0.08f)), 4f)
        }
    }

    fun files() {
        fill(Shape.of { move(70f, 52f).line(128f, 52f).line(142f, 68f).line(250f, 68f).line(250f, 172f).line(70f, 172f).close() }, Tint.of(0xF0A91B))
        for ((i, c) in listOf(Tint.of(0xE5484D), cyan, green).withIndex()) {
            val up = part(0.05f + i * 0.16f, 0.4f + i * 0.16f)
            val x = 88f + i * 50f
            val y = 92f - 62f * up
            box(x, y, 44f, 58f, 4f, paper)
            line(Shape.box(Box(x, y, 44f, 58f), 4f), 0x3314213D, 0.8f)
            box(x, y + 8f, 30f, 14f, 3f, c)
            lines(x + 7f, y + 30f, 30f, 3, 8f)
        }
        fill(Shape.of { move(62f, 92f).line(258f, 92f).line(248f, 176f).line(72f, 176f).close() }, Tint.of(0xFFC63D))
    }

    fun send() {
        phone(40f, 22f, 66f)
        document(54f, 48f, 38f, 52f, true)
        phone(214f, 22f, 66f)
        val go = part(0.1f, 0.75f)
        val x = 60f + 168f * go
        val y = 84f - 42f * sin(go * PI.toFloat())
        if (go < 1f) document(x, y, 32f, 42f, true)
        if (go >= 1f) {
            fill(Shape.box(Box(224f, 60f, 46f, 60f), 8f), Tint.of(0xD6F5DF))
            document(230f, 66f, 34f, 42f, true)
            line(Shape.of { move(250f, 113f).line(253f, 116f).line(258f, 110f) }, cyan, 1.8f)
            line(Shape.of { move(255f, 113f).line(258f, 116f).line(263f, 110f) }, cyan, 1.8f)
        }
        for (i in 0..4) fill(Shape.circle(122f + i * 19f, 128f - 10f * sin(i / 4f * PI.toFloat()), 2.6f), Tint.fade(green, 0.35f + 0.5f * ((t * 5 - i).coerceIn(0f, 1f))))
    }

    fun policy() {
        val go = part(0.25f, 0.7f)
        document(34f, 30f, 88f, 122f, false)
        box(44f, 40f, 32f, 14f, 3f, Tint.of(0x1E4FA3))
        for ((i, y) in listOf(82f, 94f, 106f).withIndex()) box(44f, y, 60f - i * 9f, 6f, 3f, listOf(cyan, pink, green)[i])
        line(Shape.of { move(134f, 92f).line(134f + 34f * go, 92f) }, Tint.of(0x8A97A5), 4f)
        if (go >= 1f) line(Shape.of { move(160f, 83f).line(169f, 92f).line(160f, 101f) }, Tint.of(0x8A97A5), 4f)
        val c = Box(188f, 26f, 96f, 136f)
        box(c.x, c.y, c.w, c.h, 3f, Tint.of(0xFFF6DD))
        line(Shape.box(c, 3f), Tint.of(0xC9A45C), 1f)
        val g = Tint.of(0x006666)
        for (i in 0..2) { val s = part(0.5f + i * 0.1f, 0.68f + i * 0.1f); if (s > 0) box(c.x + 28f + i * 9f, c.y + 74f, 5f, 48f * s, 2.5f, listOf(cyan, pink, green)[i]) }
        if (t > 0.8f) { box(c.x + 60f, c.y + 34f, 5f, 40f, 2.5f, g); group(Turn.move(c.x + 70f, c.y + 14f) * Turn.rotate(45f)) { box(-16f, -3f, 32f, 5f, 2.5f, g) } }
        shadow(160f, 184f, 230f)
    }

    fun pages() {
        for (i in 0..3) {
            val x = 30f + i * 68f
            document(x, 46f, 56f, 78f, i == 0)
            val on = i != 2 || t < 0.5f
            val r = 11f
            fill(Shape.circle(x + 50f, 50f, r), if (on) green else Tint.WHITE)
            if (on) line(Shape.of { move(x + 45f, 50f).line(x + 49f, 54f).line(x + 56f, 46f) }, Tint.WHITE, 2.8f) else line(Shape.circle(x + 50f, 50f, r), Tint.of(0x8A97A5), 2f)
            if (!on) box(x, 46f, 56f, 78f, 2.5f, 0x88FFFFFF.toInt())
        }
        val f = part(0.2f, 0.45f)
        finger(216f + 60f * (1 - f), 56f + 60f * (1 - f))
    }

    fun write() {
        box(66f, 34f, 188f, 118f, 5f, paper)
        line(Shape.box(Box(66f, 34f, 188f, 118f), 5f), 0x5514213D, 1f)
        box(216f, 44f, 26f, 32f, 3f, Tint.of(0xF6C9D8))
        lines(78f, 46f, 52f, 3, 9f)
        val n = part(0.05f, 0.85f)
        val rows = listOf(74f, 92f, 60f)
        var left = n * rows.sum()
        for ((i, r) in rows.withIndex()) {
            val w = left.coerceIn(0f, r)
            if (w > 0) box(128f, 94f + i * 16f, w, 6f, 3f, Tint.of(0x1D4ED8))
            left -= r
            if (left <= 0f || i == rows.size - 1) {
                group(Turn.move(128f + w, 98f + i * 16f) * Turn.rotate(35f)) { box(-4f, -46f, 8f, 38f, 2f, yellow); fill(Shape.polygon(Spot(-4f, -8f), Spot(4f, -8f), Spot(0f, 0f)), Tint.of(0xE0B58A)) }
                break
            }
        }
    }
}
