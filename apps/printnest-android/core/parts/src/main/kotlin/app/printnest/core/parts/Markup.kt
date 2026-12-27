package app.printnest.core.parts

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.model.SizePt
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.isSideways
import app.printnest.render.MarkKind
import app.printnest.render.PageMark
import app.printnest.render.PdfMarks
import app.printnest.render.share.Signs
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** The marks on some pages, the tool in the hand, and the steps that can be taken back. */
@Stable
class MarkupState(start: List<PageMark>) {
    var marks by mutableStateOf(start)
        private set

    /** Null moves and changes what is there already. */
    var tool by mutableStateOf<MarkKind?>(null)

    // The marker and what covers things up have colours of their own. A text that is written after covering something would be white on white otherwise.
    private var ink by mutableIntStateOf(Color.Black.toArgb())
    private var marker by mutableIntStateOf(Inks.Yellow.toArgb())
    private var eraser by mutableIntStateOf(Color.White.toArgb())
    val color: Int get() = chosen?.color ?: of(tool)
    var width by mutableFloatStateOf(2.5f)
    var selected by mutableStateOf<Long?>(null)

    /** The place to sign is open. It belongs to the page and not to the tools, so that it stays when the phone is turned. */
    internal var signing by mutableStateOf(false)
    private val past = ArrayDeque<List<PageMark>>()
    private val future = ArrayDeque<List<PageMark>>()
    var steps by mutableIntStateOf(0)
        private set
    val canUndo: Boolean get() = steps >= 0 && past.isNotEmpty()
    val canRedo: Boolean get() = steps >= 0 && future.isNotEmpty()
    val chosen: PageMark? get() = marks.firstOrNull { it.id == selected }
    private var last = (start.maxOfOrNull { it.id } ?: 0L) + 1

    fun id(): Long = last++

    private fun of(kind: MarkKind?) = when (kind) {
        MarkKind.COVER -> eraser
        MarkKind.HIGHLIGHT -> marker
        else -> ink
    }

    /** Gives a colour to the chosen mark, or to the tool in the hand. The next one of its kind has it too. */
    fun paint(value: Int) {
        val mark = chosen
        when (if (mark != null) mark.kind else tool) {
            MarkKind.COVER -> eraser = value
            MarkKind.HIGHLIGHT -> marker = value
            else -> ink = value
        }
        if (mark == null) return
        remember()
        change(mark.id) { it.copy(color = value) }
    }

    /** Call before a change that can be taken back. */
    fun remember() {
        past.addLast(marks)
        if (past.size > MOST_STEPS) past.removeFirst()
        future.clear()
        steps++
    }

    fun set(next: List<PageMark>) {
        marks = next
    }

    fun add(mark: PageMark) {
        remember()
        marks = marks + mark
    }

    fun change(id: Long, edit: (PageMark) -> PageMark) {
        marks = marks.map { if (it.id == id) edit(it) else it }
    }

    fun delete(id: Long) {
        remember()
        marks = marks.filter { it.id != id }
        selected = null
    }

    fun undo() = swap(past, future)
    fun redo() = swap(future, past)

    private fun swap(from: ArrayDeque<List<PageMark>>, to: ArrayDeque<List<PageMark>>) {
        val next = from.removeLastOrNull() ?: return
        to.addLast(marks)
        marks = next
        selected = null
        steps++
    }

    private companion object {
        const val MOST_STEPS = 60
    }
}

@Composable
fun rememberMarkup(key: Any?, start: List<PageMark>): MarkupState = remember(key) { MarkupState(start) }

/** A page with its tools below it, or beside it when the phone lies on its side. */
@Composable
fun Bench(top: @Composable () -> Unit, tools: @Composable (Modifier) -> Unit, page: @Composable (Modifier) -> Unit) {
    val sideways = isSideways()
    val color = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        topBar = top, bottomBar = { if (!sideways) Surface(color = color, shadowElevation = 12.dp) { tools(Modifier.navigationBarsPadding().padding(vertical = 10.dp)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { padding ->
        // The page keeps its place in this row, so that nothing that was begun on it is lost when the phone is turned.
        Row(Modifier.fillMaxSize().padding(padding)) {
            page(Modifier.weight(1f).fillMaxHeight())
            if (sideways) Surface(Modifier.width(300.dp).fillMaxHeight(), color = color) { tools(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) }
        }
    }
}

/** Puts a kept picture or signature into the middle of a page. [wide] is a part of its width. */
private fun MarkupState.put(signs: Signs, page: Int, size: SizePt, name: String, wide: Float) {
    val picture = signs.load(name) ?: return
    val h = wide * size.width / size.height * picture.height / picture.width
    val mark = PageMark(id(), page, MarkKind.PICTURE, listOf(0.5f - wide / 2, 0.5f - h / 2, 0.5f + wide / 2, 0.5f + h / 2), picture = name)
    add(mark)
    tool = null
    selected = mark.id
}

/** One page with its marks. [size] is its size in points, [background] draws the page itself. */
@Composable
fun MarkupPage(state: MarkupState, page: Int, size: SizePt, painter: PdfMarks, signs: Signs, modifier: Modifier = Modifier, background: @Composable () -> Unit) {
    var writing by remember { mutableStateOf<PageMark?>(null) }
    var fresh by remember { mutableStateOf<PageMark?>(null) }
    val touch = Modifier.pointerInput(page, size) { board(state, page, size, painter, { fresh = it }, { writing = it }) }
    Box(modifier.aspectRatio(size.width / size.height).then(touch)) {
        background()
        val label = stringResource(R.string.parts_marks_page)
        Canvas(Modifier.fillMaxSize(), label) {
            val scale = this.size.width / size.width
            val here = state.marks.filter { it.page == page } + listOfNotNull(fresh)
            drawIntoCanvas { painter.draw(it.nativeCanvas, here, size, scale) }
            state.chosen?.takeIf { it.page == page && state.tool == null }?.let { m ->
                val line = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f)))
                val pad = 5.dp.toPx()
                val wide = this.size.width
                val high = this.size.height
                rotate(m.angle, Offset((m.left + m.right) / 2 * wide, (m.top + m.bottom) / 2 * high)) {
                    drawRect(Inks.Cyan, Offset(m.left * wide - pad, m.top * high - pad), Size((m.right - m.left) * wide + 2 * pad, (m.bottom - m.top) * high + 2 * pad), style = line)
                    val handle = Offset(m.right * wide + pad, m.bottom * high + pad)
                    drawCircle(Color.White, 11.dp.toPx(), handle)
                    drawCircle(Inks.Magenta, 8.dp.toPx(), handle)
                }
            }
        }
    }
    if (state.signing) SignDialog(signs, { state.signing = false }) { name -> state.signing = false; state.put(signs, page, size, name, 0.32f) }
    writing?.let { mark ->
        TextDialog(mark, { writing = null }) { done ->
            writing = null
            val tall = done.fitted(size, painter)
            val known = state.marks.any { it.id == mark.id }
            when {
                done.text.isBlank() -> if (known) state.delete(mark.id)
                known -> { state.remember(); state.change(mark.id) { tall } }
                else -> { state.add(tall); state.tool = null; state.selected = tall.id }
            }
        }
    }
}

/** Follows one finger. Two fingers belong to the zoom, so a stroke that has begun is dropped then. */
private suspend fun PointerInputScope.board(state: MarkupState, page: Int, size: SizePt, painter: PdfMarks, onFresh: (PageMark?) -> Unit, onWrite: (PageMark) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    fun part(o: Offset) = Offset(o.x / this@board.size.width, o.y / this@board.size.height)
    val start = part(down.position)
    val tool = state.tool
    val points = arrayListOf(start.x, start.y)
    var going = false
    var before = down.position
    var sizing = false
    var stroke: PageMark? = null
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) {
            onFresh(null)
            break
        }
        val finger = event.changes.firstOrNull { it.id == down.id } ?: break
        val at = part(finger.position)
        if (!finger.pressed) {
            finger.consume()
            onFresh(null)
            if (going) stroke?.let { state.add(it) } else tap(state, page, size, start, onWrite)
            break
        }
        if (!going && (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) {
            going = true
            if (tool == null) {
                val m = state.chosen
                val reach = 26.dp.toPx()
                sizing = m != null && m.page == page && m.upright(start, size).let { hypot((m.right - it.x) * this@board.size.width, (m.bottom - it.y) * this@board.size.height) } < reach
                if (!sizing) hit(state, page, size, start)?.let { state.selected = it.id }
                if (state.chosen != null) state.remember()
            }
        }
        if (going) {
            finger.consume()
            if (tool == null) {
                val step = part(finger.position) - part(before)
                state.chosen?.let { m -> state.change(m.id) { if (sizing) resized(it, at, size, painter) else it.moved(step.x, step.y) } }
            } else if (tool != MarkKind.TEXT && tool != MarkKind.PICTURE) {
                if (tool == MarkKind.PEN) { points += at.x; points += at.y }
                stroke = PageMark(state.id(), page, tool, if (tool == MarkKind.PEN) points.toList() else listOf(start.x, start.y, at.x, at.y), state.color, if (tool == MarkKind.HIGHLIGHT) 1f else state.width)
                onFresh(stroke)
            }
        }
        before = finger.position
    }
}

private fun hit(state: MarkupState, page: Int, size: SizePt, at: Offset): PageMark? = state.marks.lastOrNull { m -> m.page == page && m.upright(at, size).let { it.x in m.left - NEAR..m.right + NEAR && it.y in m.top - NEAR..m.bottom + NEAR } }

/** Where a place lies when a turned mark is seen upright. */
private fun PageMark.upright(at: Offset, size: SizePt): Offset {
    if (angle == 0f) return at
    val cx = (left + right) / 2 * size.width
    val cy = (top + bottom) / 2 * size.height
    val dx = at.x * size.width - cx
    val dy = at.y * size.height - cy
    val a = Math.toRadians(-angle.toDouble())
    return Offset(((cx + dx * cos(a) - dy * sin(a)) / size.width).toFloat(), ((cy + dx * sin(a) + dy * cos(a)) / size.height).toFloat())
}

/** A text is as high as its lines. Upright ones keep their upper edge, turned ones their middle. */
private fun PageMark.fitted(size: SizePt, painter: PdfMarks): PageMark {
    if (kind != MarkKind.TEXT) return this
    val h = painter.textHeight(this, size)
    val y = if (angle == 0f) top else (top + bottom - h) / 2
    return copy(points = listOf(left, y, right, y + h))
}

private fun tap(state: MarkupState, page: Int, size: SizePt, at: Offset, onWrite: (PageMark) -> Unit) {
    when (val tool = state.tool) {
        null -> {
            val m = hit(state, page, size, at)
            // The second tap on a text opens it.
            if (m != null && m.id == state.selected && m.kind == MarkKind.TEXT) onWrite(m)
            state.selected = m?.id
        }
        MarkKind.TEXT -> {
            val left = at.x.coerceIn(0f, 0.85f)
            onWrite(PageMark(state.id(), page, tool, listOf(left, at.y, min(1f - 0.02f, left + 0.5f), at.y + 0.02f), state.color, 14f))
        }
        MarkKind.CHECK, MarkKind.CROSS -> {
            val w = 12f / size.width
            val h = 12f / size.height
            state.add(PageMark(state.id(), page, tool, listOf(at.x - w / 2, at.y - h / 2, at.x + w / 2, at.y + h / 2), state.color, max(state.width, 2f)))
        }
        else -> state.selected = hit(state, page, size, at)?.id?.also { state.tool = null }
    }
}

private fun resized(m: PageMark, at: Offset, size: SizePt, painter: PdfMarks): PageMark {
    if (m.angle != 0f) {
        // A turned mark grows around its middle. With a fixed corner it would run away from the finger.
        val x = (m.left + m.right) / 2
        val y = (m.top + m.bottom) / 2
        val half = abs(m.upright(at, size).x - x).coerceAtLeast(0.01f)
        val high = (m.bottom - m.top) / 2 * if (m.kind == MarkKind.TEXT) 1f else half * 2 / (m.right - m.left).coerceAtLeast(0.001f)
        return m.copy(points = listOf(x - half, y - high, x + half, y + high)).fitted(size, painter)
    }
    val w = (at.x - m.left).coerceAtLeast(0.02f)
    val h = (at.y - m.top).coerceAtLeast(0.01f)
    return when (m.kind) {
        MarkKind.TEXT -> m.copy(points = listOf(m.left, m.top, m.left + w, m.bottom)).fitted(size, painter)
        // Pictures and signatures keep their shape.
        MarkKind.PICTURE, MarkKind.CHECK, MarkKind.CROSS -> { val f = w / (m.right - m.left).coerceAtLeast(0.001f); m.copy(points = listOf(m.left, m.top, m.left + w, m.top + (m.bottom - m.top) * f)) }
        else -> {
            val fx = w / (m.right - m.left).coerceAtLeast(0.004f)
            val fy = h / (m.bottom - m.top).coerceAtLeast(0.004f)
            val l = m.left
            val t = m.top
            m.copy(points = m.points.mapIndexed { i, v -> if (i % 2 == 0) l + (v - l) * fx else t + (v - t) * fy })
        }
    }
}

private class ToolLook(val kind: MarkKind?, val icon: Int, val label: String)

/** The tools below the page. [signs] keeps signatures and pictures, [page] is the one that new ones land on. */
@Composable
fun MarkupBar(state: MarkupState, painter: PdfMarks, signs: Signs, page: Int, size: SizePt, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var pulling by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> uri?.let { scope.launch { Mishaps.guard { signs.addPicture(it) }?.let { name -> state.put(signs, page, size, name, 0.4f) } } } }
    val tools = listOf(
        ToolLook(null, Ui.drawable.ic_open_with, stringResource(R.string.parts_move)), ToolLook(MarkKind.TEXT, Ui.drawable.ic_text_fields, stringResource(R.string.parts_text)), ToolLook(MarkKind.PEN, Ui.drawable.ic_edit, stringResource(R.string.parts_pen)), ToolLook(MarkKind.HIGHLIGHT, Ui.drawable.ic_ink_highlighter, stringResource(R.string.parts_marker)),
        ToolLook(MarkKind.CHECK, Ui.drawable.ic_check, stringResource(R.string.parts_tick)), ToolLook(MarkKind.CROSS, Ui.drawable.ic_close, stringResource(R.string.parts_cross)), ToolLook(MarkKind.COVER, Ui.drawable.ic_ink_eraser, stringResource(R.string.parts_cover_up)), ToolLook(MarkKind.BOX, Ui.drawable.ic_crop_square, stringResource(R.string.parts_box)),
        ToolLook(MarkKind.OVAL, Ui.drawable.ic_circle, stringResource(R.string.parts_circle)), ToolLook(MarkKind.LINE, Ui.drawable.ic_remove, stringResource(R.string.parts_line)), ToolLook(MarkKind.ARROW, Ui.drawable.ic_arrow_forward, stringResource(R.string.parts_arrow)),
        ToolLook(MarkKind.UNDERLINE, Ui.drawable.ic_format_underlined, stringResource(R.string.parts_underline)), ToolLook(MarkKind.STRIKE, Ui.drawable.ic_strikethrough_s, stringResource(R.string.parts_cross_out)),
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val chosen = state.chosen
        val thickness = stringResource(R.string.parts_size)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            COLORS.forEach { c ->
                val on = state.color == c.toArgb()
                val name = stringResource(R.string.parts_colour_2)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(c).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).semantics { contentDescription = name }
                        .clickable(role = Role.Button) { state.paint(c.toArgb()) },
                )
            }
            val thick = chosen?.takeIf { it.kind in THICK }
            Slider(
                thick?.size ?: state.width, { v ->
                    if (thick?.kind != MarkKind.TEXT) state.width = v
                    if (thick != null) {
                        // The whole pull is one step that can be taken back.
                        if (!pulling) state.remember()
                        pulling = true
                        state.change(thick.id) { it.copy(size = v).fitted(size, painter) }
                    }
                },
                Modifier.size(130.dp, 40.dp).semantics { contentDescription = thickness }, valueRange = if (thick?.kind == MarkKind.TEXT) 6f..72f else 0.5f..14f, onValueChangeFinished = { pulling = false },
            )
        }
        if (state.tool == MarkKind.COVER) Text(stringResource(R.string.parts_what_cover_gone_good_page), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyMedium)
        if (chosen != null && state.tool == null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.parts_delete), false, icon = Ui.drawable.ic_delete) { state.delete(chosen.id) }
                Pill(stringResource(R.string.parts_copy), false, icon = Ui.drawable.ic_content_copy) { val twin = chosen.copy(id = state.id()).moved(0.03f, 0.02f); state.add(twin); state.selected = twin.id }
                if (chosen.kind == MarkKind.PICTURE || chosen.kind == MarkKind.TEXT) {
                    Pill(stringResource(R.string.parts_turn_left), false, icon = Ui.drawable.ic_rotate_left) { state.remember(); state.change(chosen.id) { it.copy(angle = it.angle - 5f) } }
                    Pill(stringResource(R.string.parts_turn_right), false, icon = Ui.drawable.ic_rotate_right) { state.remember(); state.change(chosen.id) { it.copy(angle = it.angle + 5f) } }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            ToolButton(Ui.drawable.ic_undo, stringResource(R.string.parts_undo), state::undo, enabled = state.canUndo)
            ToolButton(Ui.drawable.ic_redo, stringResource(R.string.parts_redo), state::redo, enabled = state.canRedo)
            ToolButton(Ui.drawable.ic_signature, stringResource(R.string.parts_sign), { state.signing = true })
            tools.forEach { t -> ToolButton(t.icon, t.label, { state.tool = t.kind; state.selected = null }, selected = state.tool == t.kind) }
            ToolButton(Ui.drawable.ic_image, stringResource(R.string.parts_picture), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        }
    }
}

@Composable
private fun TextDialog(mark: PageMark, onDismiss: () -> Unit, onDone: (PageMark) -> Unit) {
    var text by remember { mutableStateOf(mark.text) }
    var size by remember { mutableFloatStateOf(mark.size) }
    var bold by remember { mutableStateOf(mark.bold) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.parts_text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 2, shape = MaterialTheme.shapes.medium)
                Text(stringResource(R.string.parts_size_2, size.toInt()), style = MaterialTheme.typography.labelLarge)
                Slider(size, { size = it }, valueRange = 6f..72f)
                Pill(stringResource(R.string.parts_bold), bold) { bold = !bold }
            }
        },
        confirmButton = { Button({ onDone(mark.copy(text = text, size = size, bold = bold)) }) { Text(stringResource(R.string.parts_done)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.parts_cancel)) } },
    )
}

private const val NEAR = 0.012f

/** Marks that are drawn with a pen, and texts. The slider changes how thick or how large they are. */
private val THICK = MarkKind.entries.toSet() - setOf(MarkKind.PICTURE, MarkKind.COVER, MarkKind.HIGHLIGHT)
private val COLORS = listOf(Color.Black, Color(0xFF1D4ED8), Color(0xFFD32F2F), Color(0xFF15803D), Inks.Yellow, Inks.Magenta, Inks.Cyan, Color.White)

/** The way back from work on a page. When there is [work] that has not been kept yet, it asks first. */
@Composable
fun leaving(work: Boolean, onKeep: () -> Unit, onLeave: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    val leave: () -> Unit = { if (work) asking = true else onLeave() }
    BackHandler(onBack = leave)
    if (asking) {
        AlertDialog(
            { asking = false }, title = { Text(stringResource(R.string.parts_keep_changes)) }, text = { Text(stringResource(R.string.parts_they_not_saved_yet)) },
            confirmButton = { Button({ asking = false; onKeep() }) { Text(stringResource(R.string.parts_keep_them)) } }, dismissButton = { TextButton({ asking = false; onLeave() }) { Text(stringResource(R.string.parts_throw_away)) } },
        )
    }
    return leave
}
