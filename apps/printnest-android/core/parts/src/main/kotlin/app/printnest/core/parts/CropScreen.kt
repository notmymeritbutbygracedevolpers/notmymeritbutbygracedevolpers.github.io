package app.printnest.core.parts

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.isSideways
import app.printnest.render.Quad
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** A shape that a cut keeps. [ratio] is width divided by height, 0 for a free cut. */
data class CropShape(val label: String, val ratio: Float)

private enum class Hold { NONE, MOVE, CORNER, SIDE }

/**
 * Cuts a picture. With [slanted] each corner moves on its own, for paper that was photographed at an angle. [start] and the
 * result are parts of the picture as it was handed in. [turned] and the number that [onDone] hears tell how often it is
 * turned to the right afterwards. It is shown the way it will look. With [locked] the cut keeps that shape from the beginning.
 */
@Composable
fun CropScreen(
    picture: Bitmap, start: Quad, shapes: List<CropShape>, onDone: (Quad, Int) -> Unit, onDismiss: () -> Unit, slanted: Boolean = false, canSlant: Boolean = true, turned: Int = 0, canTurn: Boolean = true,
    locked: CropShape? = null, onFind: (suspend () -> Quad?)? = null,
) {
    var turns by remember { mutableIntStateOf(turned.mod(4)) }
    var quad by remember { mutableStateOf(start.turned(turned)) }
    var free by remember { mutableStateOf(slanted) }
    var shape by remember { mutableStateOf(locked) }
    var nothing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val image = remember(picture, turns) { (if (turns == 0) picture else Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height, Matrix().apply { postRotate(turns * 90f) }, true)).asImageBitmap() }
    val aspect = image.width / image.height.toFloat()
    fun lock(s: CropShape) {
        shape = s
        free = false
        quad = if (s.ratio == 0f) quad.box() else shaped(quad, s.ratio / aspect)
    }
    fun turn() {
        turns = (turns + 1) % 4
        // A cut with a fixed shape keeps it: a passport photo is upright on a picture that lies on its side as well.
        val kept = shape?.ratio?.takeIf { it > 0 && !free }
        quad = quad.turned().let { q -> if (kept == null) q else shaped(q, kept * aspect) }
    }
    val title = if (free) stringResource(R.string.parts_pull_dots_corners_paper) else stringResource(R.string.parts_pull_edges_or_corners)
    val picturePlace: @Composable (Modifier) -> Unit = { m ->
        Box(m.padding(16.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 0.8f)) {
                Image(image, null, Modifier.fillMaxSize())
                Frame(quad, image, free, shape?.ratio?.takeIf { it > 0 && !free }?.div(aspect)) { quad = it }
            }
        }
    }
    val warning: @Composable () -> Unit = { if (nothing) Note(stringResource(R.string.parts_no_clear_edges_here_set), warning = true) }
    val ways: @Composable () -> Unit = {
        onFind?.let { find -> Pill(stringResource(R.string.parts_find_edges), false, icon = Ui.drawable.ic_document_scanner) { scope.launch { val found = Mishaps.guard { find() }; nothing = found == null; found?.let { quad = it.turned(turns); free = true; shape = null } } } }
        Pill(stringResource(R.string.parts_whole_picture), quad == Quad.FULL, icon = Ui.drawable.ic_zoom_out_map) { quad = Quad.FULL; shape = null }
        if (canTurn) Pill(stringResource(R.string.parts_turn), false, icon = Ui.drawable.ic_rotate_right) { turn() }
        if (canSlant) Pill(stringResource(R.string.parts_each_corner), free, icon = Ui.drawable.ic_crop) { free = !free; if (free) shape = null else quad = quad.box() }
        shapes.forEach { s -> Pill(s.label, !free && shape == s) { lock(s) } }
    }
    val cancel: @Composable (Modifier) -> Unit = { m -> BigButton(stringResource(R.string.parts_cancel), onDismiss, m, tonal = true) }
    val done: @Composable (Modifier) -> Unit = { m -> BigButton(stringResource(R.string.parts_done), { onDone(quad.turned(-turns), turns) }, m, icon = Ui.drawable.ic_check) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF10151F), contentColor = Color.White) {
            if (isSideways()) {
                Row(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    picturePlace(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        warning()
                        ToolRow(Modifier.weight(1f).verticalScroll(rememberScrollState())) { ways() }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cancel(Modifier.weight(1f))
                            done(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleMedium)
                    warning()
                    picturePlace(Modifier.weight(1f).fillMaxWidth())
                    ToolRow { ways() }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        cancel(Modifier.weight(1f))
                        done(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** The smallest upright rectangle around the four corners. */
private fun Quad.box(): Quad = upright(xs.min(), ys.min(), xs.max(), ys.max())
private fun upright(l: Float, t: Float, r: Float, b: Float) = Quad(listOf(l, r, r, l), listOf(t, t, b, b))

/** A cut of another shape around the same middle, as large as the old one as far as the picture reaches. [ratio] is measured in parts of the picture. */
private fun shaped(from: Quad, ratio: Float): Quad {
    val b = from.box()
    val w = minOf(sqrt((b.xs[1] - b.xs[0]) * (b.ys[2] - b.ys[0]) * ratio), ratio, 1f)
    val h = min(w / ratio, 1f)
    val x = ((b.xs[0] + b.xs[1] - w) / 2).coerceIn(0f, 1 - w)
    val y = ((b.ys[0] + b.ys[2] - h) / 2).coerceIn(0f, 1 - h)
    return upright(x, y, x + w, y + h)
}

@Composable
private fun Frame(quad: Quad, image: ImageBitmap, free: Boolean, ratio: Float?, onChange: (Quad) -> Unit) {
    val now by rememberUpdatedState(quad)
    val change by rememberUpdatedState(onChange)
    val loose by rememberUpdatedState(free)
    val locked by rememberUpdatedState(ratio)
    var hold by remember { mutableStateOf(Hold.NONE) }
    var index by remember { mutableIntStateOf(0) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    val label = stringResource(R.string.parts_edges_cut)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { at ->
                    val near = 44.dp.toPx()
                    val corner = (0..3).minBy { hypot(now.xs[it] * size.width - at.x, now.ys[it] * size.height - at.y) }
                    val far = hypot(now.xs[corner] * size.width - at.x, now.ys[corner] * size.height - at.y)
                    val side = (0..3).minBy { middle(now, it, size).let { m -> hypot(m.x - at.x, m.y - at.y) } }
                    val sideFar = middle(now, side, size).let { hypot(it.x - at.x, it.y - at.y) }
                    hold = if (far < near || loose) Hold.CORNER else if (sideFar < near && locked == null) Hold.SIDE else Hold.MOVE
                    index = if (hold == Hold.CORNER) corner else side
                    finger = Offset(now.xs[corner] * size.width, now.ys[corner] * size.height)
                },
                onDragEnd = { hold = Hold.NONE }, onDragCancel = { hold = Hold.NONE },
            ) { event, drag ->
                event.consume()
                val dx = drag.x / size.width
                val dy = drag.y / size.height
                val next = when (hold) {
                    Hold.CORNER -> if (loose) now.moved(index, now.xs[index] + dx, now.ys[index] + dy) else resized(now, index, dx, dy, locked)
                    Hold.SIDE -> pushed(now, index, dx, dy)
                    Hold.MOVE -> moved(now, dx, dy)
                    Hold.NONE -> now
                }
                finger = Offset(next.xs[index] * size.width, next.ys[index] * size.height)
                change(next)
            }
        },
        label,
    ) {
        val p = (0..3).map { Offset(quad.xs[it] * size.width, quad.ys[it] * size.height) }
        val outline = Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addPath(outline) }, Color.Black.copy(alpha = 0.55f))
        if (!free) for (i in 1..2) {
            val f = i / 3f
            drawLine(Color.White.copy(alpha = 0.5f), lerp(p[0], p[1], f), lerp(p[3], p[2], f), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.5f), lerp(p[0], p[3], f), lerp(p[1], p[2], f), 1.dp.toPx())
        }
        drawPath(outline, Inks.Cyan, style = Stroke(2.5.dp.toPx()))
        p.forEachIndexed { i, c ->
            drawCircle(Color.White, 13.dp.toPx(), c)
            drawCircle(if (hold == Hold.CORNER && i == index) Inks.Magenta else Inks.Cyan, 9.dp.toPx(), c)
        }
        if (!free && ratio == null) for (i in 0..3) {
            val m = middle(quad, i, IntSize(size.width.roundToInt(), size.height.roundToInt()))
            val flat = i % 2 == 0
            val long = Size(if (flat) 34.dp.toPx() else 8.dp.toPx(), if (flat) 8.dp.toPx() else 34.dp.toPx())
            drawRoundRect(Color.White, Offset(m.x - long.width / 2, m.y - long.height / 2), long, androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        }
        if (hold == Hold.CORNER) loupe(image, finger)
    }
}

/** A round window above the finger shows the spot below it twice as large. */
private fun DrawScope.loupe(image: ImageBitmap, at: Offset) {
    val r = 54.dp.toPx()
    val c = Offset(if (at.x < size.width / 2) size.width - r - 8.dp.toPx() else r + 8.dp.toPx(), r + 8.dp.toPx())
    val span = (r / size.width * image.width).coerceAtLeast(8f)
    val x = at.x / size.width * image.width
    val y = at.y / size.height * image.height
    val round = Path().apply { addOval(Rect(c, r)) }
    clipPath(round) {
        drawRect(Color.Black, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r))
        drawImage(
            image, IntOffset((x - span / 2).roundToInt(), (y - span / 2).roundToInt()), IntSize(span.roundToInt(), span.roundToInt()),
            IntOffset((c.x - r).roundToInt(), (c.y - r).roundToInt()), IntSize((2 * r).roundToInt(), (2 * r).roundToInt()),
        )
    }
    drawCircle(Color.White, r, c, style = Stroke(3.dp.toPx()))
    drawLine(Inks.Magenta, Offset(c.x - 14.dp.toPx(), c.y), Offset(c.x + 14.dp.toPx(), c.y), 1.5.dp.toPx())
    drawLine(Inks.Magenta, Offset(c.x, c.y - 14.dp.toPx()), Offset(c.x, c.y + 14.dp.toPx()), 1.5.dp.toPx())
}

private fun lerp(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)

/** The middle of a side: 0 is the top one, then clockwise. */
private fun middle(q: Quad, side: Int, size: IntSize): Offset {
    val next = (side + 1) % 4
    return Offset((q.xs[side] + q.xs[next]) / 2 * size.width, (q.ys[side] + q.ys[next]) / 2 * size.height)
}

private fun moved(q: Quad, dx: Float, dy: Float): Quad {
    val x = dx.coerceAtMost(1 - q.xs.max()).coerceAtLeast(-q.xs.min())
    val y = dy.coerceAtMost(1 - q.ys.max()).coerceAtLeast(-q.ys.min())
    return Quad(q.xs.map { it + x }, q.ys.map { it + y })
}

private fun pushed(q: Quad, side: Int, dx: Float, dy: Float): Quad {
    var (l, t) = q.xs[0] to q.ys[0]
    var (r, b) = q.xs[2] to q.ys[2]
    when (side) {
        0 -> t = before(t + dy, b)
        1 -> r = after(r + dx, l)
        2 -> b = after(b + dy, t)
        else -> l = before(l + dx, r)
    }
    return upright(l, t, r, b)
}

/** Pulls one corner while the opposite one stays. [ratio] keeps the shape. */
private fun resized(q: Quad, corner: Int, dx: Float, dy: Float, ratio: Float?): Quad {
    val other = (corner + 2) % 4
    val fx = q.xs[other]
    val fy = q.ys[other]
    val toRight = q.xs[corner] >= fx
    val toBottom = q.ys[corner] >= fy
    var x = (q.xs[corner] + dx).let { if (toRight) after(it, fx) else before(it, fx) }
    var y = (q.ys[corner] + dy).let { if (toBottom) after(it, fy) else before(it, fy) }
    if (ratio != null) {
        val roomW = if (toRight) 1 - fx else fx
        val roomH = if (toBottom) 1 - fy else fy
        val w = maxOf(abs(x - fx), abs(y - fy) * ratio).coerceAtMost(min(roomW, roomH * ratio))
        x = if (toRight) fx + w else fx - w
        y = if (toBottom) fy + w / ratio else fy - w / ratio
    }
    return upright(minOf(x, fx), minOf(y, fy), maxOf(x, fx), maxOf(y, fy))
}

// A cut can be thinner than a finger likes, for example a card on a very long picture. The edge of the picture counts more than the least size then.
private fun before(place: Float, other: Float) = place.coerceAtMost(other - LEAST).coerceAtLeast(0f)
private fun after(place: Float, other: Float) = place.coerceAtLeast(other + LEAST).coerceAtMost(1f)

private const val LEAST = 0.03f
