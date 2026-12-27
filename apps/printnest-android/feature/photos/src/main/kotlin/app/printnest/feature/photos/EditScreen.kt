package app.printnest.feature.photos

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.printnest.core.model.CropBox
import app.printnest.core.model.DrawnPhoto
import app.printnest.core.model.PagePhoto
import app.printnest.core.model.PhotoEdit
import app.printnest.core.model.PhotoFilter
import app.printnest.core.model.PhotoLook
import app.printnest.core.model.PhotoPage
import app.printnest.core.model.PhotoSetup
import app.printnest.core.model.Place
import app.printnest.core.model.SizePt
import app.printnest.core.parts.leaving
import app.printnest.core.ui.Dial
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.FullScreen
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.isSideways
import app.printnest.render.create.PhotoPainter
import kotlin.math.min
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

private enum class Part { CROP, STRAIGHTEN, COLOURS, FILTERS }

/** A shape for the crop frame, width divided by height. 0 is free, -1 is the shape of the photo. */
private class Shape(val name: String, val ratio: Float)

/** One photo on the whole screen: crop, turn, straighten, colours and filters. Nothing is changed until Done is pressed. */
@Composable
internal fun EditScreen(photo: PagePhoto, file: Float, small: Bitmap?, large: suspend () -> Bitmap?, onDone: (PhotoEdit) -> Unit, onCancel: () -> Unit) {
    var edit by remember(photo.id) { mutableStateOf(photo.edit) }
    var part by rememberSaveable { mutableStateOf(Part.CROP) }
    var ratio by remember { mutableFloatStateOf(0f) }
    val sharp by produceState<Bitmap?>(null, photo.source) { value = large() }
    val bitmap = sharp ?: small
    var full by rememberSaveable { mutableStateOf(false) }
    FullScreen(full)
    EdgeColour(MaterialTheme.colorScheme.surfaceContainerHighest)
    val leave = leaving(edit != photo.edit, { onDone(edit) }, onCancel)
    BackHandler(full) { full = false }

    /** Keeps the frame in the chosen shape after the photo was turned or another shape was picked. */
    fun framed(e: PhotoEdit, shape: Float): PhotoEdit = if (shape == 0f) e else e.copy(crop = CropBox().shapedTo(if (shape < 0) e.frame(file) else shape, e.frame(file)))

    val picture: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.Center) {
            if (bitmap == null) {
                CircularProgressIndicator()
            } else if (part == Part.CROP || part == Part.STRAIGHTEN) {
                CropFrame(edit, file, bitmap, ratio) { edit = edit.copy(crop = it) }
            } else {
                Result(edit, file, bitmap)
            }
        }
    }
    val sections: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ToolButton(Ui.drawable.ic_crop, stringResource(R.string.photos_crop), { part = Part.CROP }, selected = part == Part.CROP)
            ToolButton(Ui.drawable.ic_straighten, stringResource(R.string.photos_straighten), { part = Part.STRAIGHTEN }, selected = part == Part.STRAIGHTEN)
            ToolButton(Ui.drawable.ic_contrast, stringResource(R.string.photos_colours), { part = Part.COLOURS }, selected = part == Part.COLOURS)
            ToolButton(Ui.drawable.ic_palette, stringResource(R.string.photos_filters), { part = Part.FILTERS }, selected = part == Part.FILTERS)
        }
    }
    val tools: @Composable (Modifier) -> Unit = { m ->
        Column(m.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (part) {
                Part.CROP -> CropTools(ratio, edit, { e -> edit = framed(e, ratio) }) { ratio = it; edit = framed(edit, it) }
                Part.STRAIGHTEN -> Dial(stringResource(R.string.photos_straighten_2, edit.tilt.roundToInt()), edit.tilt, -20f..20f, { edit = edit.copy(tilt = it) })
                Part.COLOURS -> ColourTools(edit.look) { edit = edit.copy(look = it) }
                Part.FILTERS -> FilterTools(edit, small) { edit = edit.copy(look = edit.look.copy(filter = it)) }
            }
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        if (full) {
            Box {
                picture(Modifier.fillMaxSize())
                Row(Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Round(Ui.drawable.ic_check, stringResource(R.string.photos_done), selected = true) { onDone(edit) }
                    Round(Ui.drawable.ic_fullscreen_exit, stringResource(R.string.photos_leave_full_screen)) { full = false }
                }
            }
            return@Surface
        }
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(leave) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.photos_cancel)) }
                Text(stringResource(R.string.photos_edit_photo), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                TextButton({ edit = PhotoEdit(); ratio = 0f }, enabled = edit != PhotoEdit()) { Text(stringResource(R.string.photos_reset)) }
                IconButton({ full = true }) { Glyph(Ui.drawable.ic_fullscreen, label = stringResource(R.string.photos_full_screen)) }
                Button({ onDone(edit) }) { Text(stringResource(R.string.photos_done)) }
            }
            if (isSideways()) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    picture(Modifier.weight(1f).fillMaxHeight())
                    Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(topStart = 28.dp), shadowElevation = 12.dp) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            sections()
                            tools(Modifier.weight(1f).padding(top = 8.dp))
                        }
                    }
                }
            } else {
                picture(Modifier.fillMaxWidth().weight(1f))
                Surface(color = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), shadowElevation = 12.dp) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        tools(Modifier.heightIn(max = 260.dp))
                        sections()
                    }
                }
            }
        }
    }
}

@Composable
private fun CropTools(ratio: Float, edit: PhotoEdit, onEdit: (PhotoEdit) -> Unit, onRatio: (Float) -> Unit) {
    val shapes = listOf(
        Shape(stringResource(R.string.photos_free), 0f), Shape(stringResource(R.string.photos_whole_photo), -1f), Shape(stringResource(R.string.photos_square), 1f), Shape("4 x 6", 2 / 3f), Shape("5 x 7", 5 / 7f), Shape("3 x 4", 3 / 4f), Shape("A4", 210 / 297f), Shape(stringResource(R.string.photos_passport), 35 / 45f), Shape("9 x 16", 9 / 16f),
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        shapes.forEach { s -> Pill(s.name, ratio == s.ratio || (s.ratio > 0 && ratio == 1 / s.ratio)) { onRatio(s.ratio) } }
    }
    ToolRow(gap = 4.dp) {
        ToolButton(Ui.drawable.ic_rotate_left, stringResource(R.string.photos_turn_left), { onEdit(edit.turnedRight().turnedRight().turnedRight()) })
        ToolButton(Ui.drawable.ic_rotate_right, stringResource(R.string.photos_turn_right), { onEdit(edit.turnedRight()) })
        ToolButton(Ui.drawable.ic_flip, stringResource(R.string.photos_mirror), { onEdit(edit.mirrored()) })
        ToolButton(Ui.drawable.ic_swap_horiz, stringResource(R.string.photos_swap_sides), { onRatio(1 / ratio) }, enabled = ratio > 0 && ratio != 1f)
    }
}

@Composable
private fun ColourTools(look: PhotoLook, onChange: (PhotoLook) -> Unit) {
    ColourDial(stringResource(R.string.photos_brightness), look.brightness) { onChange(look.copy(brightness = it)) }
    ColourDial(stringResource(R.string.photos_contrast), look.contrast) { onChange(look.copy(contrast = it)) }
    ColourDial(stringResource(R.string.photos_colour_strength), look.saturation) { onChange(look.copy(saturation = it)) }
    ColourDial(stringResource(R.string.photos_warmth), look.warmth) { onChange(look.copy(warmth = it)) }
}

@Composable
private fun ColourDial(title: String, value: Float, onChange: (Float) -> Unit) = Dial("$title: ${(value * 100).roundToInt()}", value * 100, -100f..100f, { onChange(it / 100) }, step = 5f)

@Composable
private fun FilterTools(edit: PhotoEdit, small: Bitmap?, onChoose: (PhotoFilter) -> Unit) = ToolRow(gap = 10.dp) {
    val shape = RoundedCornerShape(14.dp)
    PhotoFilter.entries.forEach { f ->
        val on = edit.look.filter == f
        Column(Modifier.selectable(on, role = Role.RadioButton) { onChoose(f) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val picture = remember(small, edit.crop, edit.turns, edit.flipped, f) { small?.let { PhotoPainter.thumb(it, edit.copy(look = PhotoLook(filter = f)), THUMB) } }
            Box(Modifier.size(84.dp).clip(shape).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)) {
                picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Text(f.label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun DrawScope.photo(edit: PhotoEdit, bitmap: Bitmap, box: Rect) = drawIntoCanvas { canvas ->
    val place = Place(0, box.center.x, box.center.y, box.width, box.height)
    PhotoPainter.draw(canvas.nativeCanvas, PhotoPage(SizePt(size.width, size.height), PhotoSetup(), listOf(DrawnPhoto(0, 0, place, edit)), emptyList())) { bitmap }
}

/** The largest box of the shape [ratio] in the middle of [size]. */
private fun boxIn(size: Size, ratio: Float, pad: Float): Rect {
    val w = min(size.width - 2 * pad, (size.height - 2 * pad) * ratio).coerceAtLeast(1f)
    val h = w / ratio
    return Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
}

@Composable
private fun Result(edit: PhotoEdit, file: Float, bitmap: Bitmap) {
    val name = stringResource(R.string.photos_photo_changes)
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = name }) { photo(edit, bitmap, boxIn(size, edit.ratio(file), 16.dp.toPx())) }
}

/** The whole photo with a frame. The corners, the sides and the inside of the frame can be dragged. */
@Composable
private fun CropFrame(edit: PhotoEdit, file: Float, bitmap: Bitmap, ratio: Float, onCrop: (CropBox) -> Unit) {
    var size by remember { mutableStateOf(Size.Zero) }
    val now by rememberUpdatedState(Triple(edit, ratio, onCrop))
    val name = stringResource(R.string.photos_crop_frame_drag_corners)
    val accent = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.fillMaxSize().onSizeChanged { size = it.toSize() }.semantics { contentDescription = name }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val box = boxIn(size, now.first.frame(file), PAD.dp.toPx())
                val from = now.first.crop
                val frame = from.on(box)
                val reach = REACH.dp.toPx()
                val x = side(down.position.x, frame.left, frame.right, reach)
                val y = side(down.position.y, frame.top, frame.bottom, reach)
                val inside = frame.inflate(reach).contains(down.position)
                var way = Offset.Zero
                if (inside) {
                    drag(down.id) { change ->
                        way += change.positionChange()
                        change.consume()
                        val shape = now.second.let { if (it < 0) now.first.frame(file) else it }
                        now.third(from.dragged(x, y, way.x / box.width, way.y / box.height, if (shape == 0f) null else shape / now.first.frame(file)))
                    }
                }
            }
        },
    ) {
        val box = boxIn(size, edit.frame(file), PAD.dp.toPx())
        photo(edit.copy(crop = CropBox()), bitmap, box)
        val frame = edit.crop.on(box)
        val shade = Color.Black.copy(alpha = 0.55f)
        drawRect(shade, box.topLeft, Size(box.width, frame.top - box.top))
        drawRect(shade, Offset(box.left, frame.bottom), Size(box.width, box.bottom - frame.bottom))
        drawRect(shade, Offset(box.left, frame.top), Size(frame.left - box.left, frame.height))
        drawRect(shade, Offset(frame.right, frame.top), Size(box.right - frame.right, frame.height))
        for (i in 1..2) {
            val white = Color.White.copy(alpha = 0.6f)
            drawLine(white, Offset(frame.left + frame.width * i / 3, frame.top), Offset(frame.left + frame.width * i / 3, frame.bottom), 1.dp.toPx())
            drawLine(white, Offset(frame.left, frame.top + frame.height * i / 3), Offset(frame.right, frame.top + frame.height * i / 3), 1.dp.toPx())
        }
        drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
        for (corner in listOf(frame.topLeft, frame.topRight, frame.bottomLeft, frame.bottomRight)) {
            drawCircle(Color.White, 11.dp.toPx(), corner)
            drawCircle(accent, 7.dp.toPx(), corner)
        }
    }
}

private fun CropBox.on(box: Rect) = Rect(box.left + left * box.width, box.top + top * box.height, box.left + right * box.width, box.top + bottom * box.height)

/** Which side a finger holds: -1 for the first one, 1 for the last one, 0 when it is between them. */
private fun side(at: Float, first: Float, last: Float, reach: Float): Int = when {
    at < first + minOf(reach, (last - first) / 3) -> -1
    at > last - minOf(reach, (last - first) / 3) -> 1
    else -> 0
}

private const val PAD = 26
private const val REACH = 30
private const val THUMB = 160
