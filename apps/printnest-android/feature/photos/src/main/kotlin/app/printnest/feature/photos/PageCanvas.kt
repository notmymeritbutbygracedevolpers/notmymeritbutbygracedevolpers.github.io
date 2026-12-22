package app.printnest.feature.photos

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import app.printnest.core.model.DrawnPhoto
import app.printnest.core.model.Guide
import app.printnest.core.model.POINTS_PER_MM
import app.printnest.core.model.PhotoPage
import app.printnest.core.model.PhotoProject
import app.printnest.core.model.PhotoSetup
import app.printnest.core.model.Place
import app.printnest.core.model.SizePt
import app.printnest.core.model.Snap
import app.printnest.core.ui.Inks
import app.printnest.render.create.PhotoPainter
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** What a finger can do on the page. */
internal class PageActions(
    val select: (Long?) -> Unit, val open: (Long) -> Unit, val place: (Long, Place) -> Unit, val swap: (Long, Long) -> Unit, val turnPage: (Int) -> Unit,
)

/** Zoom, position and everything that only lives while a finger is on the page. */
@Stable
internal class PageView {
    var size by mutableStateOf(Size.Zero)
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)

    /** A photo that is being moved by hand, and where it is now. */
    var moving by mutableStateOf<Pair<Long, Place>?>(null)
    var guides by mutableStateOf<List<Guide>>(emptyList())

    /** A photo of an automatic layout that hangs on the finger. */
    var carried by mutableStateOf<Pair<Long, Offset>?>(null)

    fun fit() {
        zoom = 1f
        pan = Offset.Zero
    }

    /** Pixels for each point of the paper. */
    fun scale(sheet: SizePt): Float = (min((size.width - 2 * PADDING) / sheet.width, (size.height - 2 * PADDING) / sheet.height) * zoom).coerceAtLeast(0.01f)
    fun corner(sheet: SizePt): Offset = scale(sheet).let { Offset((size.width - sheet.width * it) / 2, (size.height - sheet.height * it) / 2) + pan }
    fun toPaper(sheet: SizePt, p: Offset): Offset = (p - corner(sheet)) / scale(sheet)
    fun toScreen(sheet: SizePt, x: Float, y: Float): Offset = Offset(x, y) * scale(sheet) + corner(sheet)

    /** Zooms around [center], so what is under the fingers stays there. */
    fun zoomBy(factor: Float, center: Offset, shift: Offset) {
        val next = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val middle = Offset(size.width / 2, size.height / 2)
        pan = if (next == 1f) Offset.Zero else (pan + middle - center) * (next / zoom) + center - middle + shift
        zoom = next
    }

    companion object {
        const val PADDING = 44f
        const val MAX_ZOOM = 8f
    }
}

private sealed interface Hold {
    class Thing(val id: Long, val from: Place) : Hold
    class Corner(val id: Long, val from: Place, val x: Int, val y: Int) : Hold
    class Turn(val id: Long, val from: Place) : Hold
}

/**
 * One photo page. By hand: drag to move, corners to resize, the round handle or two fingers to turn. In an automatic
 * layout a photo that is dropped on another one changes places with it. Two fingers on the paper zoom in.
 */
@Composable
internal fun PageCanvas(
    project: PhotoProject, page: Int, bitmaps: Map<Int, Bitmap>, selected: Long?, edgeMm: Float, lines: Boolean, view: PageView, actions: PageActions, description: String, modifier: Modifier = Modifier,
) {
    val now by rememberUpdatedState(Triple(project, page, selected))
    val act by rememberUpdatedState(actions)
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    var lastTap by remember { mutableStateOf<Pair<Long?, Long>>(null to 0L) }
    Canvas(
        modifier.onSizeChanged { view.size = it.toSize() }.semantics { contentDescription = description }.pointerInput(Unit) {
            pageGestures(view, { now }, { act }) { id ->
                val time = System.currentTimeMillis()
                val twice = lastTap.first == id && time - lastTap.second < DOUBLE_TAP_MS
                lastTap = if (twice) null to 0L else id to time
                when {
                    twice && id != null && now.first.photo(id) != null -> act.open(id)
                    twice && id == null -> if (view.zoom > 1f) view.fit() else view.zoomBy(2.5f, Offset(view.size.width / 2, view.size.height / 2), Offset.Zero)
                    else -> act.select(id)
                }
            }
        },
    ) {
        val moving = view.moving
        val shown = if (moving != null) project.placing(moving.first, moving.second) else project
        val sheet = shown.sheet
        val scale = view.scale(sheet)
        val corner = view.corner(sheet)
        val paper = Rect(corner, Size(sheet.width * scale, sheet.height * scale))
        drawRect(Color.Black.copy(alpha = 0.16f), corner + Offset(3f, 5f), paper.size)
        drawRect(Color.White, corner, paper.size)
        val content = shown.page(page)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.translate(corner.x, corner.y)
            native.scale(scale, scale)
            native.clipRect(0f, 0f, sheet.width, sheet.height)
            PhotoPainter.draw(native, content) { bitmaps[it.source] }
            native.restore()
        }
        if (lines) boundaries(content, view, edgeMm, project.setup.marginMm, colors.primary)
        for (g in view.guides) {
            val at = view.toScreen(sheet, g.at, g.at)
            if (g.vertical) drawLine(Inks.Magenta, Offset(at.x, paper.top), Offset(at.x, paper.bottom), 1.5.dp.toPx()) else drawLine(Inks.Magenta, Offset(paper.left, at.y), Offset(paper.right, at.y), 1.5.dp.toPx())
        }
        view.carried?.let { (id, finger) -> carried(shown, id, finger, view, bitmaps, page) }
        val place = selected?.let { shown.placeOf(it) }?.takeIf { it.page == page }
        if (selected != null && place != null && view.carried == null) {
            frame(place, sheet, view, colors.primary, handles = shown.byHand || shown.words(selected) != null)
            val label = "${(place.width / POINTS_PER_MM).roundToInt()} \u00d7 ${(place.height / POINTS_PER_MM).roundToInt()} mm"
            val text = measurer.measure(label, TextStyle(color = colors.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            val low = view.toScreen(sheet, place.x, place.bounds.bottom)
            val at = Offset((low.x - text.size.width / 2f).coerceIn(4f, (size.width - text.size.width - 4f).coerceAtLeast(4f)), (low.y + 14.dp.toPx()).coerceAtMost(size.height - text.size.height - 8f))
            val pad = 8.dp.toPx()
            drawRoundRect(colors.primary, at - Offset(pad, pad / 2), Size(text.size.width + 2 * pad, text.size.height + pad), CornerRadius(pad * 1.5f))
            drawText(text, topLeft = at)
        }
    }
}

/** The page margin, the part that the printer cannot reach, and the outline of every photo. */
private fun DrawScope.boundaries(page: PhotoPage, view: PageView, edgeMm: Float, marginMm: Float, color: Color) {
    val sheet = page.sheet
    fun box(mm: Float): Rect {
        val inset = mm * POINTS_PER_MM
        return Rect(view.toScreen(sheet, inset, inset), view.toScreen(sheet, sheet.width - inset, sheet.height - inset))
    }
    val paper = box(0f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
    if (edgeMm > 0) {
        val reach = box(edgeMm)
        val ring = Path().apply { addRect(paper); addRect(reach); fillType = PathFillType.EvenOdd }
        drawPath(ring, Inks.Orange.copy(alpha = 0.22f))
    }
    if (marginMm > 0) box(marginMm).let { drawRect(color.copy(alpha = 0.75f), it.topLeft, it.size, style = Stroke(1.2.dp.toPx(), pathEffect = dash)) }
    drawRect(Color.Black.copy(alpha = 0.35f), paper.topLeft, paper.size, style = Stroke(1.dp.toPx()))
    for (p in page.photos) drawPath(outline(p.place, sheet, view), color.copy(alpha = 0.6f), style = Stroke(1.dp.toPx()))
}

private fun outline(place: Place, sheet: SizePt, view: PageView): Path = Path().apply {
    CORNERS.forEachIndexed { i, (x, y) ->
        val (px, py) = place.toPaper(x * place.width / 2, y * place.height / 2)
        val at = view.toScreen(sheet, px, py)
        if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
    }
    close()
}

private fun handleOfTurn(place: Place, sheet: SizePt, view: PageView, reach: Float): Offset = place.toPaper(0f, -place.height / 2 - reach / view.scale(sheet)).let { view.toScreen(sheet, it.first, it.second) }
private fun handleOfCorner(place: Place, sheet: SizePt, view: PageView, x: Int, y: Int): Offset = place.toPaper(x * place.width / 2, y * place.height / 2).let { view.toScreen(sheet, it.first, it.second) }

private fun DrawScope.frame(place: Place, sheet: SizePt, view: PageView, color: Color, handles: Boolean) {
    drawPath(outline(place, sheet, view), color, style = Stroke(3.dp.toPx()))
    if (!handles) return
    val top = place.toPaper(0f, -place.height / 2).let { view.toScreen(sheet, it.first, it.second) }
    val turn = handleOfTurn(place, sheet, view, TURN_REACH.dp.toPx())
    drawLine(color, top, turn, 2.dp.toPx())
    for (at in CORNERS.map { (x, y) -> handleOfCorner(place, sheet, view, x, y) } + turn) {
        drawCircle(Color.White, 10.dp.toPx(), at)
        drawCircle(color, if (at == turn) 7.dp.toPx() else 6.dp.toPx(), at)
    }
}

private fun DrawScope.carried(project: PhotoProject, id: Long, finger: Offset, view: PageView, bitmaps: Map<Int, Bitmap>, page: Int) {
    val photo = project.drawn.firstOrNull { it.id == id } ?: return
    val sheet = project.sheet
    val on = view.toPaper(sheet, finger)
    project.at(page, on.x, on.y)?.takeIf { it != id }?.let { target -> project.placeOf(target)?.let { drawPath(outline(it, sheet, view), Inks.Magenta, style = Stroke(5.dp.toPx())) } }
    val at = photo.place.copy(x = on.x, y = on.y, width = photo.place.width * CARRIED, height = photo.place.height * CARRIED)
    val lifted = PhotoPage(sheet, project.setup.copy(background = PhotoSetup.WHITE), listOf(DrawnPhoto(photo.id, photo.source, at, photo.edit)), emptyList())
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val corner = view.corner(sheet)
        native.save()
        native.translate(corner.x, corner.y)
        native.scale(view.scale(sheet), view.scale(sheet))
        PhotoPainter.draw(native, lifted) { bitmaps[it.source] }
        native.restore()
    }
    drawPath(outline(at, sheet, view), Color.White, style = Stroke(3.dp.toPx()))
}

private suspend fun PointerInputScope.pageGestures(view: PageView, now: () -> Triple<PhotoProject, Int, Long?>, act: () -> PageActions, onTap: (Long?) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val (project, page, selected) = now()
    val sheet = project.sheet
    val scale = view.scale(sheet)
    val start = down.position
    val grip = GRIP.dp.toPx()
    val hold = holdAt(project, page, selected, view, start, grip, TURN_REACH.dp.toPx())
    // Two fingers work on the selected photo when one of them is on it, otherwise on the paper.
    val chosen = (hold as? Hold.Thing)?.takeIf { it.id == selected && project.isLoose(it.id) }
    var place: Place? = null
    var moved = false
    var fingers = 1
    var swipe = Offset.Zero
    do {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.size > 1) {
            fingers = 2
            moved = true
            view.carried = null
            if (chosen != null) {
                val from = place ?: chosen.from
                val shift = event.calculatePan() / scale
                val turned = from.scaled(event.calculateZoom()).copy(angle = from.angle + event.calculateRotation())
                place = turned.copy(x = turned.x + shift.x, y = turned.y + shift.y)
                view.moving = chosen.id to place.copy(angle = Snap.angle(place.angle))
            } else {
                view.zoomBy(event.calculateZoom(), event.calculateCentroid(useCurrent = false).takeIf { it != Offset.Unspecified } ?: start, event.calculatePan())
            }
            event.changes.forEach { it.consume() }
        } else if (pressed.size == 1 && fingers == 1) {
            val finger = pressed[0].position
            val way = finger - start
            if (!moved && way.getDistance() > viewConfiguration.touchSlop) moved = true
            if (moved) {
                swipe = way
                place = drag(hold, project, view, finger, way / scale, pressed[0].position - pressed[0].previousPosition) ?: place
                pressed[0].consume()
            }
        }
    } while (event.changes.any { it.pressed })

    val carried = view.carried
    val live = view.moving
    view.guides = emptyList()
    view.carried = null
    when {
        !moved -> onTap(project.at(page, view.toPaper(sheet, start).x, view.toPaper(sheet, start).y, SLACK_PT))
        live != null -> {
            act().place(live.first, live.second)
            view.moving = null
        }
        carried != null -> {
            val on = view.toPaper(sheet, carried.second)
            project.at(page, on.x, on.y)?.let { target -> act().swap(carried.first, target) }
        }
        hold == null && fingers == 1 && view.zoom == 1f && abs(swipe.x) > SWIPE.dp.toPx() && abs(swipe.x) > 2 * abs(swipe.y) -> act().turnPage(if (swipe.x < 0) 1 else -1)
    }
}

/** Photos in an automatic layout are held in place. Words are always loose. */
private fun PhotoProject.isLoose(id: Long): Boolean = byHand || words(id) != null

private fun holdAt(project: PhotoProject, page: Int, selected: Long?, view: PageView, at: Offset, grip: Float, reach: Float): Hold? {
    val sheet = project.sheet
    val place = selected?.takeIf { project.isLoose(it) }?.let { project.placeOf(it) }?.takeIf { it.page == page }
    if (selected != null && place != null) {
        if ((handleOfTurn(place, sheet, view, reach) - at).getDistance() < grip) return Hold.Turn(selected, place)
        CORNERS.map { (x, y) -> Triple(x, y, (handleOfCorner(place, sheet, view, x, y) - at).getDistance()) }.minBy { it.third }.takeIf { it.third < grip }?.let { return Hold.Corner(selected, place, it.first, it.second) }
    }
    val on = view.toPaper(sheet, at)
    if (selected != null && place != null && place.contains(on.x, on.y)) return Hold.Thing(selected, place)
    val id = project.at(page, on.x, on.y, SLACK_PT) ?: return null
    return project.placeOf(id)?.let { Hold.Thing(id, it) }
}

/** One step of a drag with one finger. Returns the new place of a photo that is moved by hand. */
private fun drag(hold: Hold?, project: PhotoProject, view: PageView, finger: Offset, way: Offset, step: Offset): Place? {
    val sheet = project.sheet
    val on = view.toPaper(sheet, finger)
    return when (hold) {
        null -> {
            if (view.zoom > 1f) view.pan += step
            null
        }
        is Hold.Thing -> if (project.isLoose(hold.id)) {
            val wish = hold.from.copy(x = hold.from.x + way.x, y = hold.from.y + way.y)
            val others = project.drawn.filter { it.id != hold.id }.map { it.place }
            val (place, guides) = Snap.move(wish, others, sheet, project.setup.marginMm * POINTS_PER_MM, project.setup.gapMm * POINTS_PER_MM, SNAP_PX / view.scale(sheet))
            view.guides = guides
            view.moving = hold.id to place
            place
        } else {
            view.carried = hold.id to finger
            null
        }
        is Hold.Corner -> hold.from.resized(hold.x, hold.y, on.x, on.y).also { view.moving = hold.id to it }
        is Hold.Turn -> {
            val angle = Math.toDegrees(atan2((on.y - hold.from.y).toDouble(), (on.x - hold.from.x).toDouble())).toFloat() + 90f
            if (hypot(on.x - hold.from.x, on.y - hold.from.y) < 1f) null else hold.from.copy(angle = Snap.angle(angle)).also { view.moving = hold.id to it }
        }
    }
}

private val CORNERS = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)
private const val GRIP = 26
private const val TURN_REACH = 34
private const val SWIPE = 56
private const val SLACK_PT = 6f
private const val SNAP_PX = 16f
private const val CARRIED = 0.8f
private const val DOUBLE_TAP_MS = 350L
