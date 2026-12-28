package app.printnest.feature.design

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Design
import app.printnest.core.design.FormItem
import app.printnest.core.design.Frame
import app.printnest.core.design.Item
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.TextItem
import app.printnest.core.parts.Parcel
import app.printnest.core.parts.SendSheet
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberZoom
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.ErrorView
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isCramped
import app.printnest.core.ui.isSideways
import app.printnest.render.design.DesignStore
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.conflate
import app.printnest.core.ui.R as Ui

/** Everything on a design can be tapped, moved, turned and changed. */
@Composable
fun EditorScreen(onBack: () -> Unit, onPrint: (String) -> Unit, viewModel: EditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var parcel by remember { mutableStateOf<Parcel?>(null) }
    var fitting by remember { mutableStateOf(false) }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onPrint(it) } }
    LaunchedEffect(state.picked) { fitting = false }
    val design = state.design
    if (design == null) {
        Scaffold(topBar = { TopBar("", onBack) }) { p -> if (state.gone) ErrorView(app.printnest.core.model.PrintError.FileGone, Modifier.padding(p), stringResource(R.string.design_go_back), onBack) else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        return
    }
    val low = isSideways()
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
            Row(m.fillMaxWidth().padding(if (low) 10.dp else 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.design_save), { parcel = viewModel.parcel(all = true) }, Modifier.weight(1f), icon = Ui.drawable.ic_download, tonal = true)
                BigButton(stringResource(R.string.design_print), viewModel::print, Modifier.weight(1f), icon = Ui.drawable.ic_print_fill, enabled = !state.busy)
            }
        }
    }
    Scaffold(
        topBar = {
            TopBar(design.name, onBack) {
                IconButton(viewModel::undo, enabled = state.undos > 0) { Glyph(Ui.drawable.ic_undo, label = stringResource(R.string.design_undo)) }
                IconButton(viewModel::redo, enabled = state.redos > 0) { Glyph(Ui.drawable.ic_redo, label = stringResource(R.string.design_redo)) }
                IconButton({ parcel = viewModel.parcel(all = true) }) { Glyph(Ui.drawable.ic_download, label = stringResource(R.string.design_save_or_send)) }
            }
        },
        bottomBar = { if (!low) buttons(Modifier.navigationBarsPadding()) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()) {
            val tools: @Composable (Modifier) -> Unit = { m ->
                Surface(m, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (low && design.pages.size > 1) Strip(state, design, viewModel)
                        Tools(state, design, viewModel, fitting) { fitting = it }
                    }
                }
            }
            val room = maxHeight
            if (maxWidth >= 720.dp || low) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1.2f).fillMaxHeight()) {
                        Board(state, design, viewModel, fitting, { fitting = it }, Modifier.weight(1f).fillMaxWidth())
                        if (design.pages.size > 1 && !low) Strip(state, design, viewModel)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        tools(Modifier.weight(1f).fillMaxWidth())
                        if (low && !isCramped()) buttons(Modifier)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Board(state, design, viewModel, fitting, { fitting = it }, Modifier.weight(1f).fillMaxWidth())
                    if (design.pages.size > 1 && room > 460.dp) Strip(state, design, viewModel)
                    tools(Modifier.fillMaxWidth().heightIn(max = room * 0.46f))
                }
            }
            if (state.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    parcel?.let { SendSheet(it, { parcel = null }, onPrint = viewModel::print) }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.design_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@Composable
private fun Strip(state: EditorState, design: Design, viewModel: EditorViewModel) {
    val list = rememberLazyListState()
    LaunchedEffect(state.page) { list.animateScrollToItem((state.page - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().height(78.dp), list, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(design.pages) { i, p ->
            val picture by produceState<Bitmap?>(null, p, design.notes) { value = viewModel.picture(design, i, 130) }
            val on = i == state.page
            Box(Modifier.fillMaxHeight().aspectRatio(design.width / design.height).clip(MaterialTheme.shapes.extraSmall).background(Color.White).border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall).clickable(role = Role.Button) { viewModel.show(i) }) {
                picture?.let { Image(it.asImageBitmap(), stringResource(R.string.design_page, i + 1), Modifier.fillMaxSize()) }
            }
        }
    }
}

private enum class Grip { NONE, MOVE, SIZE, TURN, FIT, BOTH }

/**
 * The page in the middle. What is tapped gets a frame: pull it to move it, pull the pink dot to resize, the yellow one to
 * turn. Two fingers on it do both at once. A second tap on a photo lets it be moved inside its frame.
 */
@Composable
private fun Board(state: EditorState, design: Design, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit, modifier: Modifier) {
    val zoom = rememberZoom()
    val now by rememberUpdatedState(state)
    val sheet by rememberUpdatedState(design)
    val fit by rememberUpdatedState(fitting)
    val fitNow by rememberUpdatedState(onFit)
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var lines by remember { mutableStateOf(false to false) }
    LaunchedEffect(Unit) {
        // While something is pulled around, only the newest state is drawn. The ones in between are skipped.
        snapshotFlow { sheet to now.page }.conflate().collect { (d, page) -> viewModel.picture(d, page.coerceIn(d.pages.indices), WIDTH)?.let { picture = it } }
    }
    ZoomBox(zoom, modifier, oneFinger = state.picked == 0 && !fitting) {
        Box(
            Modifier.padding(16.dp).aspectRatio(design.width / design.height).shadow(8.dp).background(Color.White).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val scale = size.width / sheet.width
                    fun mm(o: Offset) = Offset(o.x / scale, o.y / scale)
                    val start = mm(down.position)
                    val slack = 16.dp.toPx() / scale
                    val item = now.item
                    var grip = when {
                        item == null -> Grip.NONE
                        fit -> Grip.FIT
                        near(corner(item.frame), start, slack) -> Grip.SIZE
                        near(handle(item.frame, slack), start, slack) -> Grip.TURN
                        item.frame.holds(start.x, start.y, slack / 3) -> Grip.MOVE
                        else -> Grip.NONE
                    }
                    var going = false
                    var last = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (grip == Grip.FIT && fingers > 1) {
                            val z = event.calculateZoom()
                            val pan = mm(event.calculatePan())
                            if (!going) { going = true; viewModel.remember() }
                            item?.frame?.let { f -> viewModel.crop { it.copy(zoom = (it.zoom * z).coerceIn(if (small(item)) 0.3f else 1f, 8f), dx = it.dx + pan.x / f.w, dy = it.dy + pan.y / f.h) } }
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (fingers > 1 && (grip == Grip.MOVE || grip == Grip.BOTH)) {
                            grip = Grip.BOTH
                            if (!going) { going = true; viewModel.remember() }
                            val z = event.calculateZoom()
                            val turn = event.calculateRotation()
                            val pan = mm(event.calculatePan())
                            viewModel.change { i -> i.at(i.frame.scaled(z).moved(pan.x, pan.y).let { f -> f.copy(angle = (f.angle + turn).mod(360f)) }) }
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (grip == Grip.BOTH) {
                            // One finger is lifted first. What it does then is not meant as a pull.
                            if (fingers == 0) break
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (fingers > 1) break
                        val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!finger.pressed) {
                            if (!going && !fit) {
                                val hit = sheet.pages.getOrNull(now.page)?.items?.lastOrNull { !it.fixed && it.opacity > 0f && reach(it).holds(start.x, start.y, 1.5f) }
                                if (hit is PhotoItem && hit.photo.isNotEmpty() && hit.id == now.picked) fitNow(true) else viewModel.pick(hit?.id ?: 0)
                            } else if (!going && item != null && !item.frame.holds(start.x, start.y)) {
                                fitNow(false)
                            }
                            finger.consume()
                            break
                        }
                        if (grip == Grip.NONE) continue
                        if (!going && (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            going = true
                            viewModel.remember()
                        }
                        if (going) {
                            val step = mm(finger.position - last)
                            val at = mm(finger.position)
                            when (grip) {
                                Grip.FIT -> item?.frame?.let { f -> viewModel.crop { it.copy(dx = it.dx + step.x / f.w, dy = it.dy + step.y / f.h) } }
                                Grip.MOVE -> item?.let { first ->
                                    val (frame, snap) = snapped(first.frame.moved(at.x - start.x, at.y - start.y), sheet)
                                    lines = snap
                                    viewModel.change { it.at(frame) }
                                }
                                Grip.SIZE -> item?.let { first -> viewModel.change { grown(it, first, at) } }
                                Grip.TURN -> viewModel.change { i ->
                                    val angle = Math.toDegrees(atan2((at.y - i.frame.cy).toDouble(), (at.x - i.frame.cx).toDouble())).toFloat() + 90
                                    val even = (angle / 45).roundToInt() * 45f
                                    i.at(i.frame.copy(angle = (if (abs(angle - even) < 4) even else angle).mod(360f)))
                                }
                                Grip.NONE, Grip.BOTH -> Unit
                            }
                            finger.consume()
                        }
                        last = finger.position
                    }
                    lines = false to false
                }
            },
        ) {
            picture?.let { Image(it.asImageBitmap(), stringResource(R.string.design_page, state.page + 1), Modifier.fillMaxSize()) } ?: CircularProgressIndicator(Modifier.align(Alignment.Center))
            Canvas(Modifier.fillMaxSize()) {
                val scale = size.width / design.width
                if (lines.first) drawLine(Inks.Magenta, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
                if (lines.second) drawLine(Inks.Magenta, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx())
                state.item?.let { item ->
                    val f = item.frame
                    val slack = 16.dp.toPx() / scale
                    rotate(f.angle, Offset(f.cx * scale, f.cy * scale)) { drawRect(if (fitting) Inks.Yellow else Inks.Cyan, Offset(f.x * scale, f.y * scale), Size(f.w * scale, f.h * scale), style = Stroke((if (fitting) 4 else 2).dp.toPx())) }
                    if (!fitting) {
                        val c = corner(f) * scale
                        val t = handle(f, slack) * scale
                        drawCircle(Color.White, 11.dp.toPx(), c)
                        drawCircle(Inks.Magenta, 8.dp.toPx(), c)
                        drawCircle(Color.White, 11.dp.toPx(), t)
                        drawCircle(Inks.Yellow, 8.dp.toPx(), t)
                    }
                }
            }
        }
    }
}

/** Where a part can be touched. A photo in a real frame can be taken by its frame as well. */
private fun reach(item: Item): Frame = (item as? PhotoItem)?.rim?.around(item.frame.box)?.let { Frame(it.x, it.y, it.w, it.h, item.frame.angle) } ?: item.frame

/** Only what was cut out of its background looks right when it is smaller than its frame. */
private fun small(item: Item?): Boolean = item is PhotoItem && DesignStore.isClear(item.photo)

private fun near(a: Offset, b: Offset, reach: Float) = hypot(a.x - b.x, a.y - b.y) < reach

private fun turned(f: Frame, x: Float, y: Float): Offset {
    val a = Math.toRadians(f.angle.toDouble())
    val dx = x - f.cx
    val dy = y - f.cy
    return Offset((f.cx + dx * cos(a) - dy * sin(a)).toFloat(), (f.cy + dx * sin(a) + dy * cos(a)).toFloat())
}

private fun corner(f: Frame): Offset = turned(f, f.x + f.w, f.y + f.h)
private fun handle(f: Frame, away: Float): Offset = turned(f, f.cx, f.y - away * 1.2f)

/** Pulls a part to the middle of the page when it is nearly there. Tells which of the two middle lines it has met. */
private fun snapped(f: Frame, d: Design): Pair<Frame, Pair<Boolean, Boolean>> {
    val reach = minOf(d.width, d.height) * 0.012f
    val x = abs(f.cx - d.width / 2) < reach
    val y = abs(f.cy - d.height / 2) < reach
    return f.copy(x = if (x) d.width / 2 - f.w / 2 else f.x, y = if (y) d.height / 2 - f.h / 2 else f.y) to (x to y)
}

/** Pulls the lower right corner to [at]. Photos and drawings keep their shape, texts may become wider or higher. */
private fun grown(item: Item, first: Item, at: Offset): Item {
    val f = first.frame
    val a = Math.toRadians(-f.angle.toDouble())
    val dx = at.x - f.x
    val dy = at.y - f.y
    val x = (dx * cos(a) - dy * sin(a)).toFloat()
    val y = (dx * sin(a) + dy * cos(a)).toFloat()
    val w = max(x, 3f)
    val h = max(y, 2f)
    if (item is TextItem || item is FormItem || item is PhotoItem && item.rim == null || first.frame.h == 0f) return item.at(f.copy(w = w, h = h))
    return item.at(f.copy(w = w, h = w * f.h / f.w))
}

private const val WIDTH = 1100
