package app.printnest.core.parts

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Pill
import app.printnest.render.share.Signs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** Draw a signature once and use it again on every page. It stays on this phone. */
@Composable
fun SignDialog(signs: Signs, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val saved by produceState(emptyList<String>(), version) { value = signs.signatures() }
    val lines = remember { mutableStateListOf<List<Offset>>() }
    var room by remember { mutableStateOf(IntSize(1, 1)) }
    var ink by remember { mutableStateOf(Color(0xFF12308F)) }
    var deleting by remember { mutableStateOf(false) }
    if (deleting) AskFirst(stringResource(R.string.parts_delete_saved_signatures), "", stringResource(R.string.parts_delete), { deleting = false }) { scope.launch { saved.forEach { signs.delete(it) }; version++ } }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.parts_sign_finger), style = MaterialTheme.typography.titleLarge)
                if (saved.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        saved.forEach { name ->
                            signs.load(name)?.let { b ->
                                Box(Modifier.size(130.dp, 64.dp).clip(MaterialTheme.shapes.medium).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(name) }, contentAlignment = Alignment.Center) {
                                    Image(b.asImageBitmap(), stringResource(R.string.parts_saved_signature), Modifier.padding(6.dp), contentScale = ContentScale.Fit)
                                }
                            }
                        }
                    }
                }
                val pad = stringResource(R.string.parts_place_sign)
                Canvas(
                    Modifier.fillMaxWidth().aspectRatio(2.1f).clip(MaterialTheme.shapes.large).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large).pointerInput(Unit) {
                        detectDragGestures(onDragStart = { lines += listOf(it) }) { change, _ ->
                            change.consume()
                            if (lines.isNotEmpty()) lines[lines.size - 1] = lines.last() + change.position
                        }
                    },
                    pad,
                ) {
                    room = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    drawLine(Color(0xFFB8C0CC), Offset(size.width * 0.08f, size.height * 0.78f), Offset(size.width * 0.92f, size.height * 0.78f), 1.dp.toPx())
                    lines.forEach { drawPath(smooth(it), ink, style = Stroke(size.width / 150f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(stringResource(R.string.parts_blue_ink), ink != Color.Black) { ink = Color(0xFF12308F) }
                    Pill(stringResource(R.string.parts_black_ink), ink == Color.Black) { ink = Color.Black }
                    Pill(stringResource(R.string.parts_start_again), false, enabled = lines.isNotEmpty(), icon = Ui.drawable.ic_replay) { lines.clear() }
                    if (saved.isNotEmpty()) Pill(stringResource(R.string.parts_delete_saved_ones), false, icon = Ui.drawable.ic_delete) { deleting = true }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(stringResource(R.string.parts_cancel), onDismiss, Modifier.weight(1f), tonal = true)
                    BigButton(stringResource(R.string.parts_use), { scope.launch { Mishaps.guard { signs.addSignature(drawn(lines, room, ink.toArgb())) }?.let(onPick) } }, Modifier.weight(1f), enabled = lines.any { it.size > 2 })
                }
            }
        }
    }
}

private fun smooth(p: List<Offset>) = Path().apply {
    moveTo(p[0].x, p[0].y)
    for (i in 1 until p.size - 1) quadraticTo(p[i].x, p[i].y, (p[i].x + p[i + 1].x) / 2, (p[i].y + p[i + 1].y) / 2)
    lineTo(p.last().x + 0.1f, p.last().y)
}

/** The strokes as a picture with a clear background, cut to what was really drawn. */
private fun drawn(lines: List<List<Offset>>, room: IntSize, color: Int): Bitmap {
    val pen = room.width / 150f
    val all = lines.flatten()
    val box = RectF(all.minOf { it.x } - pen * 2, all.minOf { it.y } - pen * 2, all.maxOf { it.x } + pen * 2, all.maxOf { it.y } + pen * 2)
    val scale = (WIDE / box.width()).coerceIn(1f, 4f)
    val out = Bitmap.createBitmap((box.width() * scale).roundToInt().coerceAtLeast(8), (box.height() * scale).roundToInt().coerceAtLeast(8), Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = pen
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    android.graphics.Canvas(out).apply {
        scale(scale, scale)
        translate(-box.left, -box.top)
        lines.forEach { drawPath(smooth(it).asAndroidPath(), paint) }
    }
    return out
}

private const val WIDE = 1000f
