package app.printnest.core.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Which original drawing a screen shows. */
enum class Art { PRINTING, NO_PRINTERS, NO_JOBS, SCAN, WEB, PROBLEM, PERMISSION, SEARCHING, CREATE, DONE }

/** False when the user has switched animations off in Android. */
@Composable
private fun motionAllowed(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
}

/** 0 to 1 and round again. Stands still when animations are off. */
@Composable
private fun loop(durationMs: Int, still: Float, moving: Boolean): androidx.compose.runtime.State<Float> {
    if (!moving || !motionAllowed()) return remember { mutableFloatStateOf(still) }
    val transition = rememberInfiniteTransition(label = "art")
    return transition.animateFloat(0f, 1f, infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart), label = "loop")
}

/** Rows of ink dots that shrink towards one side, like a printed halftone seen through a magnifier. */
fun Modifier.halftone(color: Color, spacing: Dp = 13.dp, fromRight: Boolean = true, strength: Float = 1f): Modifier = drawBehind {
    val step = spacing.toPx()
    val columns = (size.width / step).toInt() + 2
    val rows = (size.height / step).toInt() + 2
    for (row in 0..rows) for (col in 0..columns) {
        val x = col * step + if (row % 2 == 0) 0f else step / 2
        val y = row * step * 0.87f
        val along = (if (fromRight) x / size.width else 1 - x / size.width) - y / size.height * 0.35f
        val r = step * 0.46f * strength * (along - 0.32f).coerceIn(0f, 1f)
        if (r > 0.4f) drawCircle(color, r, Offset(x, y))
    }
}

@Composable
fun Illustration(art: Art, modifier: Modifier = Modifier, animated: Boolean = true) {
    val extras = LocalExtras.current
    val feed by if (animated && motionAllowed() && art in setOf(Art.PRINTING, Art.DONE)) {
        rememberInfiniteTransition(label = "feed").animateFloat(
            0f, 1f,
            infiniteRepeatable(
                keyframes {
                    durationMillis = 5200
                    0f at 0
                    1f at 3000 using CubicBezierEasing(0.3f, 0f, 0.2f, 1f)
                    1f at 5200
                },
            ),
            label = "paper",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val turn by loop(3600, 0.12f, animated && art in setOf(Art.SEARCHING, Art.SCAN))
    val ink = if (extras.dark) Color(0xFFE5EBF1) else Inks.Key
    val body = if (extras.dark) Color(0xFF33455F) else Color(0xFF24365E)
    Canvas(modifier.aspectRatio(DESIGN_W / DESIGN_H)) {
        val s = size.width / DESIGN_W
        scale(s, s, Offset.Zero) {
            when (art) {
                Art.PRINTING -> printer(body, ink, feed)
                Art.DONE -> { printer(body, ink, feed); tick(Offset(196f, 44f)) }
                Art.NO_PRINTERS -> { nest(ink); translate(70f, 22f) { scale(0.5f, 0.5f, Offset.Zero) { printer(body, ink, 0f, shadow = false) } } }
                Art.NO_JOBS -> jobs(ink)
                Art.SCAN -> scan(body, ink, turn)
                Art.WEB -> web(ink)
                Art.PROBLEM -> problem(body, ink)
                Art.PERMISSION -> permission(ink)
                Art.SEARCHING -> searching(body, ink, turn)
                Art.CREATE -> create(ink)
            }
        }
    }
}

private const val DESIGN_W = 240f
private const val DESIGN_H = 170f
private val Paper = Color(0xFFFFFFFF)
private val PaperLine = Color(0xFFC9D4E2)

private fun DrawScope.box(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))

private fun DrawScope.ground(cx: Float, y: Float, w: Float, color: Color) = drawOval(color.copy(alpha = 0.10f), Offset(cx - w / 2, y - 5f), Size(w, 10f))

/** The mark that printers use to line up their colours. */
private fun DrawScope.registration(center: Offset, r: Float, color: Color) {
    drawCircle(color, r, center, style = Stroke(1.6f))
    drawLine(color, center - Offset(r * 1.7f, 0f), center + Offset(r * 1.7f, 0f), 1.6f)
    drawLine(color, center - Offset(0f, r * 1.7f), center + Offset(0f, r * 1.7f), 1.6f)
}

private fun DrawScope.picture(x: Float, y: Float, w: Float, h: Float) {
    box(Color(0xFFBDEBFF), x, y, w, h, 4f)
    clipRect(x, y, x + w, y + h) {
        drawCircle(Inks.Yellow, h * 0.17f, Offset(x + w * 0.76f, y + h * 0.3f))
        val back = Path().apply { moveTo(x, y + h); lineTo(x + w * 0.32f, y + h * 0.42f); lineTo(x + w * 0.7f, y + h); close() }
        val front = Path().apply { moveTo(x + w * 0.3f, y + h); lineTo(x + w * 0.66f, y + h * 0.56f); lineTo(x + w * 1.05f, y + h); close() }
        drawPath(back, Inks.Cyan)
        drawPath(front, Inks.Magenta)
    }
}

/** [feed] moves the finished page out of the slot, from 0 to 1. */
private fun DrawScope.printer(body: Color, ink: Color, feed: Float, shadow: Boolean = true) {
    if (shadow) ground(120f, 160f, 190f, ink)
    box(Paper, 78f, 14f, 84f, 56f, 5f)
    drawLine(PaperLine, Offset(90f, 28f), Offset(150f, 28f), 3f, StrokeCap.Round)
    drawLine(PaperLine, Offset(90f, 38f), Offset(136f, 38f), 3f, StrokeCap.Round)
    box(lerp(body, Color.White, 0.18f), 44f, 52f, 152f, 28f, 14f)
    box(body, 32f, 62f, 176f, 66f, 18f)
    box(lerp(body, Color.Black, 0.35f), 58f, 100f, 124f, 11f, 5.5f)
    drawCircle(Inks.Cyan, 4f, Offset(52f, 78f))
    drawCircle(Inks.Magenta, 4f, Offset(64f, 78f))
    drawCircle(Inks.Yellow, 4f, Offset(76f, 78f))
    box(lerp(body, Color.White, 0.3f), 160f, 73f, 32f, 11f, 5.5f)
    drawCircle(Inks.Green, 3f, Offset(168f, 78.5f))
    val shown = 14f + 44f * feed
    clipRect(60f, 106f, 180f, 106f + shown) {
        translate(0f, -(58f - shown)) {
            box(Paper, 70f, 100f, 100f, 64f, 5f)
            picture(80f, 112f, 46f, 40f)
            for (i in 0..3) drawLine(PaperLine, Offset(136f, 117f + i * 10), Offset(if (i == 3) 150f else 160f, 117f + i * 10), 3.4f, StrokeCap.Round)
        }
    }
}

/** A bowl woven from three ink strokes. It is also the app's symbol. */
private fun DrawScope.nest(ink: Color) {
    ground(120f, 158f, 150f, ink)
    listOf(Inks.Cyan, Inks.Magenta, Inks.Yellow).forEachIndexed { i, color ->
        val o = i * 11f
        val path = Path().apply {
            moveTo(42f + o * 0.7f, 92f + o * 0.35f)
            cubicTo(52f + o, 162f - o * 0.9f, 188f - o, 162f - o * 0.9f, 198f - o * 0.7f, 92f + o * 0.35f)
        }
        drawPath(path, color, style = Stroke(10f, cap = StrokeCap.Round))
    }
    drawLine(ink, Offset(30f, 104f), Offset(56f, 96f), 5f, StrokeCap.Round)
    drawLine(ink, Offset(210f, 106f), Offset(184f, 96f), 5f, StrokeCap.Round)
}

private fun DrawScope.jobs(ink: Color) {
    ground(120f, 156f, 150f, ink)
    val sheets = listOf(Triple(-13f, Inks.Yellow, 0f), Triple(8f, Inks.Cyan, 0f), Triple(-2f, Paper, 0f))
    for ((angle, color, _) in sheets) rotate(angle, Offset(120f, 92f)) { box(color, 76f, 26f, 88f, 118f, 8f) }
    rotate(-2f, Offset(120f, 92f)) {
        box(Inks.Magenta, 88f, 40f, 40f, 8f, 4f)
        for (i in 0..4) drawLine(PaperLine, Offset(90f, 64f + i * 13), Offset(if (i % 2 == 0) 150f else 138f, 64f + i * 13), 4f, StrokeCap.Round)
    }
    drawCircle(ink, 22f, Offset(178f, 126f))
    drawCircle(Color.White, 17f, Offset(178f, 126f))
    drawLine(ink, Offset(178f, 126f), Offset(178f, 115f), 3.4f, StrokeCap.Round)
    drawLine(ink, Offset(178f, 126f), Offset(186f, 130f), 3.4f, StrokeCap.Round)
}

private fun DrawScope.scan(body: Color, ink: Color, turn: Float) {
    ground(120f, 158f, 160f, ink)
    rotate(-5f, Offset(120f, 90f)) {
        box(Paper, 66f, 26f, 92f, 122f, 7f)
        picture(78f, 38f, 68f, 42f)
        for (i in 0..3) drawLine(PaperLine, Offset(80f, 94f + i * 12), Offset(if (i == 3) 118f else 144f, 94f + i * 12), 4f, StrokeCap.Round)
    }
    box(body, 128f, 58f, 66f, 104f, 12f)
    box(Color(0xFFEAF6FF), 134f, 67f, 54f, 80f, 5f)
    box(Paper, 143f, 76f, 34f, 50f, 3f)
    picture(147f, 80f, 26f, 18f)
    val corner = Stroke(3.2f, cap = StrokeCap.Round)
    for ((x, y, dx, dy) in listOf(listOf(139f, 72f, 1f, 1f), listOf(183f, 72f, -1f, 1f), listOf(139f, 131f, 1f, -1f), listOf(183f, 131f, -1f, -1f))) {
        drawPath(Path().apply { moveTo(x + dx * 9, y); lineTo(x, y); lineTo(x, y + dy * 9) }, Inks.Magenta, style = corner)
    }
    val sweep = if (turn < 0.5f) turn * 2 else 2 - turn * 2
    drawLine(Inks.Cyan, Offset(139f, 74f + 55f * sweep), Offset(183f, 74f + 55f * sweep), 3f, StrokeCap.Round)
    drawCircle(lerp(body, Color.White, 0.5f), 4f, Offset(161f, 154.5f))
}

private fun DrawScope.web(ink: Color) {
    ground(120f, 158f, 170f, ink)
    box(ink, 34f, 20f, 172f, 116f, 14f)
    box(Color(0xFFF4F8FC), 40f, 44f, 160f, 86f, 8f)
    listOf(Inks.Magenta, Inks.Yellow, Inks.Cyan).forEachIndexed { i, c -> drawCircle(c, 4f, Offset(50f + i * 12, 32f)) }
    box(Color.White.copy(alpha = 0.25f), 92f, 26f, 100f, 12f, 6f)
    picture(50f, 54f, 62f, 44f)
    for (i in 0..3) drawLine(PaperLine, Offset(122f, 59f + i * 12), Offset(if (i == 3) 160f else 190f, 59f + i * 12), 4f, StrokeCap.Round)
    box(Paper, 88f, 108f, 64f, 46f, 5f)
    box(Inks.Cyan, 97f, 117f, 22f, 6f, 3f)
    drawLine(PaperLine, Offset(99f, 133f), Offset(142f, 133f), 4f, StrokeCap.Round)
    drawLine(PaperLine, Offset(99f, 143f), Offset(130f, 143f), 4f, StrokeCap.Round)
}

private fun DrawScope.problem(body: Color, ink: Color) {
    printer(body, ink, 0.25f)
    val sign = Path().apply { moveTo(188f, 14f); lineTo(224f, 74f); lineTo(152f, 74f); close() }
    drawPath(sign, Inks.Yellow, style = Stroke(12f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(sign, Inks.Yellow, style = Fill)
    drawLine(Inks.Key, Offset(188f, 32f), Offset(188f, 52f), 6f, StrokeCap.Round)
    drawCircle(Inks.Key, 3.6f, Offset(188f, 64f))
}

private fun DrawScope.permission(ink: Color) {
    ground(120f, 156f, 130f, ink)
    val shield = Path().apply {
        moveTo(120f, 16f)
        cubicTo(142f, 32f, 162f, 36f, 182f, 36f)
        cubicTo(184f, 92f, 164f, 130f, 120f, 150f)
        cubicTo(76f, 130f, 56f, 92f, 58f, 36f)
        cubicTo(78f, 36f, 98f, 32f, 120f, 16f)
        close()
    }
    drawPath(shield, Inks.Cyan)
    clipRect(120f, 0f, 240f, 170f) { drawPath(shield, lerp(Inks.Cyan, Inks.Key, 0.22f)) }
    box(Paper, 96f, 74f, 48f, 40f, 9f)
    drawArc(Paper, 180f, 180f, false, Offset(104f, 52f), Size(32f, 44f), style = Stroke(8f))
    drawCircle(Inks.Magenta, 6f, Offset(120f, 90f))
    drawLine(Inks.Magenta, Offset(120f, 92f), Offset(120f, 103f), 5f, StrokeCap.Round)
}

private fun DrawScope.searching(body: Color, ink: Color, turn: Float) {
    ground(120f, 158f, 150f, ink)
    listOf(Inks.Cyan, Inks.Magenta, Inks.Yellow).forEachIndexed { i, color ->
        val t = (turn + i / 3f) % 1f
        drawCircle(color.copy(alpha = (1 - t) * 0.75f), 24f + 62f * t, Offset(120f, 82f), style = Stroke(5f))
    }
    translate(68f, 44f) { scale(0.44f, 0.44f, Offset.Zero) { printer(body, ink, 1f, shadow = false) } }
}

private fun DrawScope.create(ink: Color) {
    ground(120f, 156f, 180f, ink)
    rotate(-9f, Offset(80f, 90f)) { box(Paper, 32f, 40f, 78f, 104f, 7f); picture(40f, 48f, 62f, 56f); box(Inks.Magenta, 40f, 114f, 40f, 7f, 3.5f); box(PaperLine, 40f, 127f, 54f, 5f, 2.5f) }
    rotate(6f, Offset(164f, 80f)) { box(Inks.Magenta, 116f, 32f, 92f, 56f, 7f); drawCircle(Inks.Yellow, 13f, Offset(138f, 52f)); box(Color.White, 158f, 46f, 38f, 6f, 3f); box(Color.White.copy(alpha = 0.7f), 158f, 58f, 28f, 5f, 2.5f) }
    rotate(-3f, Offset(164f, 118f)) {
        box(Paper, 122f, 92f, 84f, 60f, 7f)
        box(Inks.Cyan, 122f, 92f, 84f, 15f, 7f)
        for (r in 0..2) for (c in 0..5) box(if (r == 1 && c == 3) Inks.Yellow else PaperLine, 130f + c * 12f, 113f + r * 12f, 8f, 8f, 2f)
    }
    registration(Offset(222f, 26f), 6f, ink)
}

private fun DrawScope.tick(at: Offset) {
    drawCircle(Inks.Green, 24f, at)
    drawPath(Path().apply { moveTo(at.x - 10, at.y); lineTo(at.x - 2, at.y + 8); lineTo(at.x + 11, at.y - 8) }, Color.White, style = Stroke(5.5f, cap = StrokeCap.Round))
}
