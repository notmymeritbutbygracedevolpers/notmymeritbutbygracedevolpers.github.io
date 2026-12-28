package app.printnest.core.design

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The moving pictures of the insurance hub, of notices and widgets. They are drawn on the same field as the others.

private val SHEET = Tint.of(0x188A4B)
private val GREY = Tint.of(0x8A97A5)
private val PALE = Tint.of(0xE4ECF3)
private val RED = Tint.of(0xE5383B)

private fun Stage.words(text: String, x: Float, y: Float, size: Float, color: Int, side: Side = Side.MIDDLE, see: Float = 1f) = group(Turn(), see) { write(text, x, y, size, color, side) }

/** A bell that swings around its upper end by [angle] degrees. */
private fun Stage.bell(x: Float, y: Float, s: Float, angle: Float, color: Int = yellow) = group(Turn.move(x, y) * Turn.rotate(angle) * Turn.scale(s)) {
    fill(Shape.circle(0f, 2f, 3.4f), Tint.darker(color, 0.25f))
    fill(Shape.of { move(-15f, 27f).curve(-11f, 24f, -11.5f, 17f, -10.5f, 13f).curve(-9f, 5.5f, -4f, 3.5f, 0f, 3.5f).curve(4f, 3.5f, 9f, 5.5f, 10.5f, 13f).curve(11.5f, 17f, 11f, 24f, 15f, 27f).close() }, Tint.lighter(color, 0.25f), Tint.darker(color, 0.12f), Spot(-14f, 0f), Spot(14f, 0f))
    box(-16.5f, 26f, 33f, 4.2f, 2.1f, Tint.darker(color, 0.18f))
    fill(Shape.arch(Box(-4.4f, 30f, 8.8f, 5.2f)).turned(Turn(d = -1f, f = 65.2f)), Tint.darker(color, 0.35f))
}

private fun Stage.swing(from: Float = 0f): Float = if (t < from) 0f else 17f * sin((t - from) * PI.toFloat() * 9) * (1 - (t - from) / (1 - from)).coerceAtLeast(0.25f)

/** One page of a wall calendar with the number of a day. */
private fun Stage.leaf(x: Float, y: Float, w: Float, h: Float, number: String, color: Int) {
    box(x + 2f, y + 3f, w, h, 8f, soft)
    box(x, y, w, h, 8f, paper)
    group(Turn(), clip = Shape.box(Box(x, y, w, h), 8f)) { box(x, y, w, h * 0.27f, 0f, color) }
    line(Shape.box(Box(x, y, w, h), 8f), 0x3314213D, 0.9f)
    for (i in 0..3) box(x + w * (0.17f + 0.22f * i) - 2f, y - 5f, 4f, 12f, 2f, GREY)
    words(number, x + w / 2, y + h * 0.8f, h * 0.5f, Tint.of(0x22314A))
}

/** A chat in which somebody makes an event: the clip is tapped, and the card with the bell appears. */
internal fun Stage.event() {
    phone(112f, 8f, 96f, Tint.of(0xEFE7DD))
    val card = part(0.42f, 0.62f)
    box(119f, 26f, 82f, 13f, 0f, Tint.of(0x128C7E))
    fill(Shape.circle(128f, 32.5f, 4.4f), PALE)
    box(136f, 30f, 34f, 5f, 2.5f, Tint.fade(Tint.WHITE, 0.9f))
    box(124f, 46f, 50f, 15f, 5f, paper)
    lines(129f, 50f, 38f, 2, 5f)
    if (card > 0f) group(Turn.move(160f, 104f) * Turn.scale(0.6f + 0.4f * card) * Turn.move(-160f, -104f), card) {
        box(126f, 70f, 70f, 62f, 7f, Tint.of(0xD9FDD3))
        leaf(132f, 80f, 25f, 26f, "29", RED)
        lines(163f, 82f, 28f, 3, 8f, Tint.of(0x7FA58A))
        box(132f, 114f, 58f, 12f, 6f, green)
    }
    box(120f, 166f, 66f, 15f, 7.5f, paper)
    fill(Shape.circle(195f, 173.5f, 7.5f), Tint.of(0x128C7E))
    group(Turn.move(173f, 173.5f) * Turn.rotate(35f)) { line(Shape.of { move(-2.2f, 3f).line(-2.2f, -3f).curve(-2.2f, -6f, 2.4f, -6f, 2.4f, -3f).line(2.4f, 4f) }, GREY, 1.6f) }
    if (t < 0.42f) finger(174f + 34f * (1 - part(0f, 0.3f)), 180f + 24f * (1 - part(0f, 0.3f)))
    bell(262f, 48f, 1.5f, if (t > 0.6f) swing(0.6f) else 0f)
    if (t > 0.62f) for (i in 0..1) for (side in listOf(-1f, 1f)) line(Shape.arcLine(262f, 68f, 33f + i * 9f, 33f + i * 9f, if (side > 0) -28f else 152f, 56f), Tint.fade(yellow, 0.9f - i * 0.4f), 3f)
}

/** The day comes nearer leaf by leaf, and the bell rings in time. */
internal fun Stage.remind() {
    shadow(132f, 184f, 170f)
    leaf(62f, 34f, 118f, 142f, "29", RED)
    val steps = listOf("26", "27", "28")
    for (i in steps.indices.reversed()) {
        val away = part(0.12f + i * 0.17f, 0.34f + i * 0.17f)
        if (away < 1f) group(Turn.move(-150f * away, 46f * away) * Turn.rotate(-26f * away, 121f, 34f), 1f - away * 0.8f) { leaf(62f, 34f, 118f, 142f, steps[i], cyan) }
    }
    bell(238f, 62f, 2.3f, if (t > 0.62f) swing(0.62f) else 0f)
    if (t > 0.66f) for (i in 0..1) for (side in listOf(-1f, 1f)) line(Shape.arcLine(238f, 96f, 50f + i * 12f, 50f + i * 12f, if (side > 0) -26f else 154f, 52f), Tint.fade(yellow, 0.9f - i * 0.4f), 4f)
}

/** A paper falls into the phone, and a notice says that it is ready. */
internal fun Stage.arrive() {
    phone(120f, 6f, 82f)
    val fall = part(0f, 0.36f)
    if (fall < 1f) {
        document(144f, -34f + 96f * fall, 34f, 46f, true)
        line(Shape.of { move(218f, 30f).line(218f, 62f).move(208f, 53f).line(218f, 63f).line(228f, 53f) }, cyan, 5f)
    } else {
        document(144f, 92f, 34f, 46f, true)
        line(Shape.of { move(218f, 30f).line(218f, 62f).move(208f, 53f).line(218f, 63f).line(228f, 53f) }, green, 5f)
    }
    val come = part(0.42f, 0.58f)
    if (come > 0f) {
        val y = 22f - 40f * (1 - come)
        group(Turn(), come) {
            box(82f, y + 3f, 158f, 52f, 13f, soft)
            box(80f, y, 160f, 52f, 13f, paper)
            line(Shape.box(Box(80f, y, 160f, 52f), 13f), 0x2214213D, 0.8f)
            box(90f, y + 10f, 32f, 32f, 9f, cyan)
            document(98f, y + 14f, 17f, 23f, false)
            box(130f, y + 12f, 76f, 7f, 3.5f, Tint.of(0x22314A))
            box(130f, y + 25f, 54f, 5f, 2.5f, GREY)
            box(130f, y + 35f, 34f, 9f, 4.5f, pink)
            box(168f, y + 35f, 34f, 9f, 4.5f, green)
        }
        tick(238f, y + 6f, 13f * part(0.62f, 0.74f))
    }
}

/** The drawer of a file cabinet. A folder with a face comes up. */
internal fun Stage.cabinet() {
    shadow(160f, 186f, 236f)
    box(48f, 62f, 224f, 122f, 9f, top)
    box(56f, 70f, 208f, 60f, 5f, deep)
    val colors = listOf(cyan, pink, yellow, green, Tint.of(0x7B5CD6))
    val skins = listOf(Tint.of(0xA9D8F2), Tint.of(0xF6C9D8), Tint.of(0xFBE8A6), Tint.of(0xC5EBD5), Tint.of(0xD9CEF6))
    val pick = part(0.2f, 0.55f)
    for (i in 0..4) {
        val up = if (i == 2) 40f * pick else 0f
        val x = 62f + i * 39f
        val y = 50f - up
        box(x, y, 42f, 84f + up, 4f, colors[i])
        box(x + 4f, y + 4f, 34f, 36f, 3f, skins[i])
        group(Turn(), clip = Shape.box(Box(x + 4f, y + 4f, 34f, 36f), 3f)) { person(x + 21f, y + 40f, 0.3f) }
        box(x + 5f, y + 45f, 32f, 5f, 2.5f, Tint.fade(Tint.WHITE, 0.9f))
        box(x + 5f, y + 53f, 22f, 4f, 2f, Tint.fade(Tint.WHITE, 0.6f))
    }
    box(48f, 102f, 224f, 82f, 9f, body)
    box(132f, 132f, 56f, 10f, 5f, Tint.of(0xC6D6E2))
    box(120f, 152f, 80f, 14f, 3f, paper)
    lines(128f, 157f, 62f, 1, 9f, GREY)
    tick(188f, 24f, 14f * part(0.6f, 0.75f))
}

/** A policy goes round, and the next year stands on it. */
internal fun Stage.renew() {
    shadow(160f, 186f, 170f)
    document(116f, 34f, 88f, 124f, false)
    box(126f, 44f, 34f, 14f, 3f, Tint.of(0x1E4FA3))
    val go = part(0.08f, 0.7f)
    val r = 88f
    for (k in 0..1) {
        val from = -150f + k * 180f + go * 180f
        line(Shape.arcLine(160f, 98f, r, r, from, 118f), if (go >= 1f) green else cyan, 9f)
        val end = (from + 118f) * PI.toFloat() / 180
        group(Turn.move(160f + r * cos(end), 98f + r * sin(end)) * Turn.rotate(from + 118f + 90f)) { fill(Shape.polygon(Spot(-4f, -14f), Spot(18f, 0f), Spot(-4f, 14f)), if (go >= 1f) green else cyan) }
    }
    box(122f, 126f, 76f, 24f, 12f, if (go >= 1f) green else RED)
    words(if (go >= 1f) "2028" else "2027", 160f, 144f, 17f, Tint.WHITE)
}

/** The register lies open. The pen writes a line, and the sum grows. */
internal fun Stage.ledger() {
    shadow(160f, 186f, 262f)
    box(30f, 30f, 260f, 148f, 7f, Tint.of(0x7A1F2B))
    box(37f, 25f, 121f, 146f, 3f, paper)
    box(162f, 25f, 121f, 146f, 3f, paper)
    fill(Shape.box(Box(150f, 25f, 8f, 146f)), 0x00000000, 0x2214213D, Spot(150f, 0f), Spot(158f, 0f))
    fill(Shape.box(Box(162f, 25f, 8f, 146f)), 0x2214213D, 0x00000000, Spot(162f, 0f), Spot(170f, 0f))
    val n = part(0.04f, 0.8f) * 6
    for (side in 0..1) {
        val x = 43f + side * 125f
        box(x, 32f, 108f, 12f, 2f, if (side == 0) Tint.of(0xDDEBFB) else Tint.of(0xDFF5E6))
        for (i in 0..7) line(Shape.line(x, 57f + i * 13f, x + 108f, 57f + i * 13f), 0x3314213D, 0.7f)
        for (c in listOf(18f, 66f, 88f)) line(Shape.line(x + c, 44f, x + c, 161f), 0x2214213D, 0.7f)
    }
    for (i in 0..7) {
        ink(43f, 52f + i * 13f, i)
        val done = (n - i).coerceIn(0f, 1f)
        if (done > 0f && i < 6) group(Turn(), clip = Shape.box(Box(168f, 46f, 108f * done, 116f))) { ink(168f, 52f + i * 13f, i + 3) }
    }
    val row = n.toInt().coerceAtMost(5)
    val at = Spot(168f + 104f * (n - row).coerceIn(0f, 1f), 54f + row * 13f)
    group(Turn.move(at.x, at.y) * Turn.rotate(32f)) {
        box(-4.5f, -58f, 9f, 48f, 2.5f, yellow)
        fill(Shape.polygon(Spot(-4.5f, -10f), Spot(4.5f, -10f), Spot(0f, 0f)), Tint.of(0xE0B58A))
        box(-4.5f, -62f, 9f, 7f, 2f, pink)
    }
    box(214f, 160f, 62f, 9f, 3f, green)
}

/** One line of the register: number, name, amount, and a letter for how it was paid. */
private fun Stage.ink(x: Float, y: Float, seed: Int) {
    val blue = Tint.of(0x2B4C9B)
    box(x + 5f, y - 2f, 8f, 4f, 2f, GREY)
    box(x + 22f, y - 2f, 26f + seed * 7 % 15, 4f, 2f, blue)
    box(x + 70f, y - 2f, 9f + seed * 5 % 6, 4f, 2f, blue)
    fill(Shape.circle(x + 98f, y, 3.6f), if (seed % 3 == 0) green else cyan)
}

/** The phone, the sheet in between and the computer always show the same. */
internal fun Stage.link() {
    shadow(160f, 184f, 280f)
    phone(26f, 52f, 60f)
    for (i in 0..2) { box(34f, 74f + i * 24f, 44f, 19f, 5f, listOf(cyan, pink, green)[i]); box(38f, 80f + i * 24f, 24f, 4f, 2f, Tint.fade(Tint.WHITE, 0.9f)) }
    box(212f, 72f, 92f, 64f, 6f, deep)
    box(217f, 77f, 82f, 54f, 3f, Tint.of(0xEAF4FB))
    for (i in 0..2) { box(221f + i * 26f, 82f, 22f, 16f, 3f, listOf(cyan, pink, green)[i]) }
    lines(221f, 105f, 72f, 3, 8f, GREY)
    fill(Shape.polygon(Spot(204f, 136f), Spot(312f, 136f), Spot(318f, 146f), Spot(198f, 146f)), top)
    val lift = 3f * sin(t * PI.toFloat() * 2)
    box(122f, 22f + lift, 60f, 72f, 6f, paper)
    line(Shape.box(Box(122f, 22f + lift, 60f, 72f), 6f), 0x3314213D, 1f)
    group(Turn(), clip = Shape.box(Box(122f, 22f + lift, 60f, 72f), 6f)) { box(122f, 22f + lift, 60f, 17f, 0f, SHEET) }
    for (r in 0..3) for (c in 0..2) box(128f + c * 17f, 46f + r * 11f + lift, 14f, 7f, 1.5f, if (r == ((t * 4).toInt()) % 4) Tint.of(0xBFE8CF) else PALE)
    for (side in listOf(0, 1)) for (i in 0..5) {
        val p = ((i / 6f + (if (side == 0) t else 1 - t)) % 1f)
        val x = if (side == 0) 90f + 32f * p else 184f + 32f * p
        val y = (if (side == 0) 92f - 26f * p else 66f + 22f * p) - 8f * sin(p * PI.toFloat())
        fill(Shape.circle(x, y, 2.7f), Tint.fade(if (i % 2 == 0) cyan else SHEET, 0.95f - abs(p - 0.5f)))
    }
    tick(152f, 122f, 13f * part(0.55f, 0.7f))
}

/** A page asks for a password. The key that the phone keeps opens it. */
internal fun Stage.keys() {
    shadow(150f, 186f, 230f)
    box(40f, 24f, 208f, 152f, 9f, deep)
    box(44f, 42f, 200f, 130f, 5f, Tint.of(0xF6FAFD))
    for (i in 0..2) fill(Shape.circle(52f + i * 10f, 33f, 3f), listOf(RED, yellow, green)[i])
    box(88f, 29f, 146f, 8f, 4f, Tint.of(0x51668A))
    fill(Shape.circle(144f, 66f, 13f), Tint.of(0xA9D8F2))
    group(Turn(), clip = Shape.circle(144f, 66f, 13f)) { person(144f, 80f, 0.24f) }
    val typed = part(0.3f, 0.55f)
    box(84f, 86f, 120f, 17f, 6f, paper)
    line(Shape.box(Box(84f, 86f, 120f, 17f), 6f), if (typed > 0f) green else 0x5514213D, 1.3f)
    box(84f, 109f, 120f, 17f, 6f, paper)
    line(Shape.box(Box(84f, 109f, 120f, 17f), 6f), if (typed > 0f) green else 0x5514213D, 1.3f)
    if (typed > 0f) box(92f, 92f, 70f * typed, 5f, 2.5f, Tint.of(0x22314A))
    for (i in 0 until (8 * typed).toInt()) fill(Shape.circle(95f + i * 9f, 117.5f, 2.6f), Tint.of(0x22314A))
    box(84f, 136f, 120f, 20f, 10f, if (t > 0.72f) green else cyan)
    box(124f, 144f, 40f, 5f, 2.5f, Tint.WHITE)
    val go = part(0.05f, 0.3f)
    group(Turn.move(286f - 58f * go, 58f + 36f * go) * Turn.rotate(-40f + 40f * go)) {
        line(Shape.circle(14f, 0f, 11f), Tint.darker(yellow, 0.1f), 7f)
        box(-34f, -3.6f, 38f, 7.2f, 2f, Tint.darker(yellow, 0.1f))
        box(-34f, 0f, 6f, 13f, 2f, Tint.darker(yellow, 0.1f))
        box(-22f, 0f, 6f, 10f, 2f, Tint.darker(yellow, 0.1f))
    }
    tick(248f, 168f, 15f * part(0.72f, 0.84f))
}

/** Small print under a lens that glides along the line. */
internal fun Stage.magnify() {
    box(52f, 26f, 216f, 148f, 5f, paper)
    line(Shape.box(Box(52f, 26f, 216f, 148f), 5f), 0x3314213D, 1f)
    fun Stage.print() { for (i in 0..8) for (w in 0..5) box(66f + w * 33f + i * 7 % 9, 40f + i * 14f, 20f + (i * 5 + w * 7) % 10, 5f, 1.6f, if ((i * 3 + w) % 7 == 0) pink else Tint.of(0x5B6B80)) }
    print()
    val x = 104f + 104f * part(0.08f, 0.9f)
    val y = 92f + 8f * sin(t * PI.toFloat() * 2)
    val r = 42f
    group(Turn.move(x, y) * Turn.rotate(42f)) { box(r + 2f, -8f, 52f, 16f, 7f, body) }
    fill(Shape.circle(x, y, r + 6f), top)
    fill(Shape.circle(x, y, r), Tint.of(0xF3FBFF))
    group(Turn(), clip = Shape.circle(x, y, r)) { group(Turn.move(x, y) * Turn.scale(2.1f) * Turn.move(-x, -y)) { print() } }
    line(Shape.arcLine(x, y, r - 8f, r - 8f, 195f, 60f), Tint.fade(Tint.WHITE, 0.85f), 5f)
}

/** The wall behind somebody goes away, and a clean colour comes in its place. */
internal fun Stage.cutOut() {
    val b = Box(92f, 16f, 136f, 170f)
    box(b.x - 5f, b.y - 5f, b.w + 10f, b.h + 10f, 5f, paper)
    line(Shape.box(Box(b.x - 5f, b.y - 5f, b.w + 10f, b.h + 10f), 5f), 0x3314213D, 1f)
    val go = part(0.12f, 0.7f)
    group(Turn(), clip = Shape.box(b)) {
        fill(Shape.box(b), Tint.of(0xBFA57C))
        for (r in 0..8) for (c in 0..3) box(b.x + c * 40f - r % 2 * 20f, b.y + r * 20f, 37f, 17f, 2f, Tint.of(0xA5865B))
        val edge = b.y + b.h * go
        for (r in 0..17) for (c in 0..13) if (b.y + r * 10f < edge) box(b.x + c * 10f, b.y + r * 10f, 10f, 10f, 0f, if ((r + c) % 2 == 0) Tint.WHITE else Tint.of(0xD5DEE6))
        val blue = part(0.72f, 0.88f)
        if (blue > 0f) fill(Shape.box(b), Tint.fade(Tint.of(0x4FA8E8), blue))
        person(160f, 186f, 1.36f)
        if (go in 0.01f..0.99f) box(b.x, edge - 2f, b.w, 4f, 0f, pink)
    }
    for ((i, p) in listOf(Spot(66f, 50f), Spot(256f, 74f), Spot(250f, 150f)).withIndex()) fill(Shape.star(p.x, p.y, 11f * go * (1f - i * 0.15f), 3.8f * go, 4), yellow)
}

/** A code on the desk is scanned with a phone, and the paper comes out of the printer. */
internal fun Stage.desk() {
    printer(((t - 0.45f) / 0.55f).coerceIn(0f, 1f), cover = false, colorful = true, x = 212f)
    box(24f, 72f, 62f, 74f, 6f, paper)
    line(Shape.box(Box(24f, 72f, 62f, 74f), 6f), 0x3314213D, 1f)
    val dots = listOf(0x1FC7F, 0x10441, 0x1745D, 0x17A5D, 0x17F5D, 0x104C1, 0x1FD7F, 0x01300, 0x16B4B, 0x0D6A2, 0x1FA35, 0x0116A, 0x1FD29)
    for (r in 0..12) for (c in 0..16) if (c < 13 && dots[r] shr (12 - c) and 1 == 1) box(31f + c * 3.7f, 79f + r * 3.7f, 3.8f, 3.8f, 0f, Tint.of(0x14213D))
    box(33f, 134f, 44f, 5f, 2.5f, pink)
    val near = part(0f, 0.25f)
    val away = part(0.4f, 0.5f)
    if (away < 1f) group(Turn.move(40f * (1 - near) + 60f * away, 30f * (1 - near) - 30f * away), 1f - away) {
        phone(58f, 88f, 44f, Tint.of(0x101827))
        line(Shape.of { move(68f, 112f).line(68f, 104f).line(76f, 104f).move(84f, 104f).line(92f, 104f).line(92f, 112f).move(92f, 124f).line(92f, 132f).line(84f, 132f).move(76f, 132f).line(68f, 132f).line(68f, 124f) }, if (near >= 1f) green else cyan, 2.6f)
    }
}

/** A list of jobs. One after the other is ticked off. */
internal fun Stage.jobs() {
    shadow(160f, 188f, 170f)
    box(82f, 22f, 156f, 160f, 10f, Tint.of(0xC58B4A))
    box(92f, 36f, 136f, 138f, 4f, paper)
    box(134f, 14f, 52f, 20f, 7f, GREY)
    fill(Shape.circle(160f, 18f, 5f), deep)
    for (i in 0..3) {
        val y = 58f + i * 29f
        val done = part(0.12f + i * 0.19f, 0.24f + i * 0.19f)
        line(Shape.box(Box(102f, y - 9f, 18f, 18f), 5f), if (done > 0f) green else GREY, 2.2f)
        if (done > 0f) line(Shape.of { move(105f, y).line(110f, y + 5f).line(110f + 9f * done, y + 5f - 13f * done) }, green, 3.6f)
        box(130f, y - 3.5f, 86f - i * 13f % 30, 7f, 3.5f, if (done >= 1f) Tint.of(0xD3DCE4) else Tint.of(0x4A5D78))
    }
}
