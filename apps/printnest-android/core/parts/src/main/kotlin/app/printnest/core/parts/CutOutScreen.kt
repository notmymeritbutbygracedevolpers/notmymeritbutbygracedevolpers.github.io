package app.printnest.core.parts

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.printnest.core.model.Matte
import app.printnest.core.model.Mattes
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.isSideways
import app.printnest.render.CutOut
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

/** What a finger does on the picture. */
private enum class Hand { TAKE, KEEP, WAND }

/** The picture while its background is taken out. Everything is painted into [shown], and only the changed rows are done again. */
private class CutBench(val small: Bitmap) {
    val pixels = CutOut.pixels(small)
    val shown: Bitmap = small.copy(Bitmap.Config.ARGB_8888, true).apply { setHasAlpha(true) }
    var matte = Matte(small.width, small.height)
    private var spill: Mattes.Spill? = null
    val past = ArrayDeque<Matte>()

    /** The colours of the old background are looked for again when the mask has changed as a whole. */
    fun learn() {
        spill = Mattes.Spill(pixels, small.width, small.height, matte)
    }

    fun paint(paper: Int?, from: Int = 0, to: Int = small.height) {
        // The brush paints while the whole picture may still be under way, so each has a row of its own.
        val row = IntArray(small.width)
        for (y in from.coerceAtLeast(0) until to.coerceAtMost(small.height)) {
            pixels.copyInto(row, 0, y * small.width, (y + 1) * small.width)
            Mattes.compose(row, y, small.width, small.height, matte, spill, paper)
            shown.setPixels(row, 0, row.size, 0, y, row.size, 1)
        }
    }

    fun remember() {
        past.addLast(matte.copy())
        if (past.size > MOST_STEPS) past.removeFirst()
    }

    private companion object {
        const val MOST_STEPS = 12
    }
}

/**
 * Takes the background out of a photo and puts a colour behind it, or nothing. People are found by the app. The brush and
 * the wand correct what it did not see, and help with seals, signatures and things. [onDone] gets the picture, and whether
 * it is see-through. [onSkip] goes on with the picture as it was.
 */
@Composable
fun CutOutScreen(picture: Bitmap, onDismiss: () -> Unit, paper: Int? = null, onSkip: (() -> Unit)? = null, onDone: (Bitmap, Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val bench = remember(picture) { CutBench(CutOut.working(picture)) }
    var behind by remember { mutableStateOf(paper) }
    var hand by remember { mutableStateOf(Hand.TAKE) }
    var brush by remember { mutableFloatStateOf(6f) }
    var edge by remember { mutableFloatStateOf(0f) }
    var straight by remember { mutableStateOf<Matte?>(null) }
    var busy by remember { mutableStateOf(true) }
    var nobody by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    fun again(all: Boolean = true) = scope.launch {
        withContext(Dispatchers.Default) {
            if (all) bench.learn()
            bench.paint(behind)
        }
        version++
    }
    LaunchedEffect(bench) {
        val found = Mishaps.guard { CutOut.people(bench.small) }
        nobody = found == null
        if (nobody) hand = Hand.WAND
        // Without anybody in it the whole picture stays at first, and the wand takes the background away.
        bench.matte = found ?: Matte(bench.small.width, bench.small.height).apply { fill(BooleanArray(bench.small.width * bench.small.height) { true }, keep = true) }
        straight = bench.matte.copy()
        again()
        busy = false
    }
    val place: @Composable (Modifier) -> Unit = { m ->
        Box(m, contentAlignment = Alignment.Center) {
            Canvasful(bench, version, behind, hand, brush, onTouched = { version++ }, onEnd = { straight = bench.matte.copy(); edge = 0f; again() })
            if (busy) CircularProgressIndicator(color = Inks.Yellow)
        }
    }
    val tools: @Composable () -> Unit = {
        if (nobody) Note(stringResource(R.string.parts_nobody_was_found_here_tap))
        ToolRow {
            Pill(stringResource(R.string.parts_wipe_away), hand == Hand.TAKE, icon = Ui.drawable.ic_ink_eraser) { hand = Hand.TAKE }
            Pill(stringResource(R.string.parts_bring_back), hand == Hand.KEEP, icon = Ui.drawable.ic_draw) { hand = Hand.KEEP }
            Pill(stringResource(R.string.parts_tap_colour), hand == Hand.WAND, icon = Ui.drawable.ic_wand_stars) { hand = Hand.WAND }
        }
        if (hand == Hand.WAND) Dial(stringResource(R.string.parts_how_similar_colours_may), brush * 2, 2f..60f, { brush = it / 2 }, step = 2f) else Dial(stringResource(R.string.parts_size_brush), brush, 1f..30f, { brush = it })
        Dial(
            stringResource(R.string.parts_edge_inwards_or_outwards), edge, -6f..6f,
            { v ->
                edge = v
                straight?.let { bench.matte = it.moved(v) }
                again()
            },
        )
        Papers(behind) { behind = it; again(all = false) }
    }
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(if (onSkip == null) stringResource(R.string.parts_cancel) else stringResource(R.string.parts_leave_as), onSkip ?: onDismiss, Modifier.weight(1f), tonal = true)
            BigButton(
                stringResource(R.string.parts_done),
                {
                    busy = true
                    scope.launch {
                        val result = Mishaps.guard { withContext(Dispatchers.Default) { CutOut.compose(picture, bench.matte, behind) } }
                        busy = false
                        result?.let { onDone(it, behind == null) }
                    }
                },
                Modifier.weight(1f), enabled = !busy, icon = Ui.drawable.ic_check,
            )
        }
    }
    val head: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onSkip != null) IconButton(onDismiss) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.parts_close)) }
            Text(stringResource(R.string.parts_background), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
            IconButton(
                {
                    bench.past.removeLastOrNull()?.let { bench.matte = it }
                    straight = bench.matte.copy()
                    edge = 0f
                    again()
                },
                enabled = version >= 0 && bench.past.isNotEmpty(),
            ) { Glyph(Ui.drawable.ic_undo, label = stringResource(R.string.parts_undo)) }
        }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF10151F), contentColor = Color.White) {
            if (isSideways()) {
                Row(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    place(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(300.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        head()
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { tools() }
                        buttons()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    head()
                    place(Modifier.weight(1f).fillMaxWidth())
                    tools()
                    buttons()
                }
            }
        }
    }
}

/** The picture itself. One finger paints, two fingers come closer. */
@Composable
private fun Canvasful(bench: CutBench, version: Int, paper: Int?, hand: Hand, brush: Float, onTouched: () -> Unit, onEnd: () -> Unit) {
    val zoom = rememberZoom()
    val tool by rememberUpdatedState(hand)
    val wide by rememberUpdatedState(brush)
    val color by rememberUpdatedState(paper)
    val touched by rememberUpdatedState(onTouched)
    val end by rememberUpdatedState(onEnd)
    var finger by remember { mutableStateOf<Offset?>(null) }
    val w = bench.small.width
    val h = bench.small.height
    val label = stringResource(R.string.parts_photo_without_its_background)
    ZoomBox(zoom, Modifier.fillMaxSize(), oneFinger = false) {
        Canvas(
            Modifier.aspectRatio(w / h.toFloat(), matchHeightConstraintsFirst = w < h * 0.8f).pointerInput(bench) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun dot(o: Offset) = Offset(o.x / size.width * w, o.y / size.height * h)
                    val radius = wide / 100 * w / zoom.scale.coerceAtLeast(1f)
                    var last = dot(down.position)
                    var painted = false
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val at = dot(change.position)
                        if (tool != Hand.WAND && (change.position - down.position).getDistance() > viewConfiguration.touchSlop / 2) {
                            if (!painted) bench.remember()
                            painted = true
                            bench.matte.stroke(last.x, last.y, at.x, at.y, radius, tool == Hand.KEEP)
                            bench.paint(color, (minOf(last.y, at.y) - radius).toInt() - 2, (maxOf(last.y, at.y) + radius).toInt() + 3)
                            last = at
                            finger = change.position
                            change.consume()
                            touched()
                        }
                        if (!change.pressed) {
                            if (!painted && tool == Hand.WAND && at.x in 0f..<w.toFloat() && at.y in 0f..<h.toFloat()) {
                                bench.remember()
                                bench.matte.fill(Mattes.wand(bench.pixels, w, h, at.x.toInt(), at.y.toInt(), (wide * 2).roundToInt()), keep = false)
                                painted = true
                                change.consume()
                            }
                            break
                        }
                    }
                    finger = null
                    if (painted) end()
                }
            },
            label,
        ) {
            if (paper == null) squares()
            // Reading the number draws the picture again after its dots have changed.
            if (version >= 0) drawImage(bench.shown.asImageBitmap(), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            finger?.let { drawCircle(if (hand == Hand.KEEP) Inks.Green else Inks.Magenta, brush / 100 * size.width / zoom.scale.coerceAtLeast(1f), it, style = Stroke(2.dp.toPx() / zoom.scale)) }
        }
    }
}

/** Grey squares show where nothing is. */
private fun DrawScope.squares() {
    drawRect(Color.White)
    val s = 10.dp.toPx()
    var y = 0
    while (y * s < size.height) {
        var x = y % 2
        while (x * s < size.width) {
            drawRect(Color(0xFFD5DAE0), Offset(x * s, y * s), Size(minOf(s, size.width - x * s), minOf(s, size.height - y * s)))
            x += 2
        }
        y++
    }
}

/** The colours that photo studios put behind passport photos, and a few more. */
@Composable
private fun Papers(now: Int?, onPick: (Int?) -> Unit) = ToolRow(gap = 10.dp) {
    var mixing by remember { mutableStateOf(false) }
    if (mixing) ColorDialog(now ?: Color.White.toArgb(), { mixing = false }) { mixing = false; onPick(it) }
    Pill(stringResource(R.string.parts_nothing), now == null, icon = Ui.drawable.ic_grid_view) { onPick(null) }
    Pill(stringResource(R.string.parts_own_colour), now != null && PAPERS.none { it.second.toArgb() == now }, icon = Ui.drawable.ic_palette) { mixing = true }
    PAPERS.forEach { (name, c) ->
        val on = now == c.toArgb()
        val label = when (name) { 0 -> stringResource(R.string.parts_white); 1 -> stringResource(R.string.parts_light_blue); 2 -> stringResource(R.string.parts_sky_blue); 3 -> stringResource(R.string.parts_blue); 4 -> stringResource(R.string.parts_red); 5 -> stringResource(R.string.parts_grey); 6 -> stringResource(R.string.parts_cream); 7 -> stringResource(R.string.parts_green); 8 -> stringResource(R.string.parts_pink); else -> stringResource(R.string.parts_black) }
        Box(Modifier.size(44.dp).clip(CircleShape).background(c).border(if (on) 4.dp else 1.dp, if (on) Inks.Yellow else Color.White.copy(alpha = 0.6f), CircleShape).semantics { contentDescription = label; selected = on }.clickable(role = Role.Button) { onPick(c.toArgb()) })
    }
}

private val PAPERS = listOf(
    0 to Color.White, 1 to Color(0xFFD6E9F8), 2 to Color(0xFF8CC4EE), 3 to Color(0xFF1E5AA8), 4 to Color(0xFFC62828), 5 to Color(0xFFE3E6EA), 6 to Color(0xFFFFF6E0), 7 to Color(0xFF2E7D4F), 8 to Color(0xFFF8D7E3), 9 to Color(0xFF16181D),
)
