package app.printnest.core.camera

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.view.View
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberZoom
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.render.TextEyes
import kotlin.math.pow
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** Colours that are easier to read than those of the paper. The numbers are a colour matrix. */
private enum class Glass(val matrix: FloatArray?) {
    PLAIN(null),
    STRONG(contrast(2.1f, -0.42f)),
    DARK_ON_LIGHT(grey(3.2f, -1.1f, floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f, 0f))),
    LIGHT_ON_DARK(grey(3.2f, -1.1f, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f))),
    YELLOW_ON_BLACK(grey(3.2f, -1.1f, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 0.92f, 0f))),
    BLACK_ON_YELLOW(grey(3.2f, -1.1f, floatArrayOf(1f, 0.92f, 0.2f), floatArrayOf(0f, 0f, 0f))),
}

private fun contrast(by: Float, shift: Float) = floatArrayOf(by, 0f, 0f, 0f, shift * 255, 0f, by, 0f, 0f, shift * 255, 0f, 0f, by, 0f, shift * 255, 0f, 0f, 0f, 1f, 0f)

/** Turns the brightness into a run from the colour of [ink] to that of [paper], with [by] times the contrast. */
private fun grey(by: Float, shift: Float, paper: FloatArray, ink: FloatArray): FloatArray {
    val out = FloatArray(20)
    for (c in 0..2) {
        val span = paper[c] - ink[c]
        out[c * 5] = 0.3f * by * span
        out[c * 5 + 1] = 0.59f * by * span
        out[c * 5 + 2] = 0.11f * by * span
        out[c * 5 + 4] = (ink[c] + shift * span) * 255
    }
    out[18] = 1f
    return out
}

/** A magnifying glass for small print. The picture can be held, coloured, and read out of the paper as text. */
@Composable
fun MagnifierScreen(onBack: () -> Unit) {
    PermissionGate(
        listOf(Manifest.permission.CAMERA), stringResource(R.string.camera_magnifying_glass), stringResource(R.string.camera_camera_shows_small_print_large),
        frame = { page -> Scaffold(topBar = { TopBar(stringResource(R.string.camera_magnifying_glass), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding -> Box(Modifier.padding(padding)) { page() } } },
    ) { Lens(onBack) }
}

@Composable
private fun Lens(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var near by rememberSaveable { mutableFloatStateOf(0.35f) }
    var glass by rememberSaveable { mutableStateOf(Glass.PLAIN) }
    var light by rememberSaveable { mutableStateOf(false) }
    var held by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf(Trouble.NONE) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val view = remember { cameraView(context, fill = true) }
    DisposableEffect(owner) {
        val link = CameraLink(context, owner, view, emptyList(), onOpen = { camera = it }) { trouble = it }
        link.open()
        onDispose { link.close() }
    }
    // The lens of the phone comes as close as it can. What is still missing is made larger on the screen.
    val most = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
    val whole = MOST.pow(near)
    val optical = whole.coerceAtMost(most.coerceAtMost(LENS))
    LaunchedEffect(camera, optical) { camera?.cameraControl?.setZoomRatio(optical) }
    LaunchedEffect(camera, light) { camera?.cameraControl?.enableTorch(light) }
    LaunchedEffect(glass) { view.setLayerType(View.LAYER_TYPE_HARDWARE, glass.matrix?.let { m -> Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(m)) } }) }
    val hold: () -> Unit = { held = if (held != null) null else view.bitmap }
    val read: () -> Unit = {
        val picture = held ?: view.bitmap
        held = picture
        if (picture != null && !reading) {
            reading = true
            scope.launch {
                text = Mishaps.guard { TextEyes.read(picture, picture.width.toFloat()).text }
                reading = false
            }
        }
    }
    val sight: @Composable (Modifier) -> Unit = { m ->
        Box(m.clipToBounds(), contentAlignment = Alignment.Center) {
            val still = held
            AndroidView(
                { view },
                Modifier.fillMaxSize().graphicsLayer { val more = (whole / optical).coerceAtLeast(1f); scaleX = more; scaleY = more }.pointerInput(Unit) { detectTransformGestures { _, _, zoom, _ -> near = (near + kotlin.math.ln(zoom) / kotlin.math.ln(MOST)).coerceIn(0f, 1f) } }
                    .pointerInput(camera) { detectTapGestures { at -> camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(at.x, at.y)).build()) } },
            )
            if (still != null) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    ZoomBox(rememberZoom(12f), Modifier.fillMaxSize()) {
                        Image(still.asImageBitmap(), stringResource(R.string.camera_held_picture), Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = glass.matrix?.let { ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(it)) })
                    }
                }
            }
            if (reading) CircularProgressIndicator(color = Color.White)
            if (trouble != Trouble.NONE) Note(if (trouble == Trouble.USED) stringResource(R.string.camera_another_app_using_camera) else stringResource(R.string.camera_camera_does_not_answer_another), Modifier.padding(16.dp), warning = true)
        }
    }
    val tools: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Ui.drawable.ic_remove)
            Slider(near, { near = it }, Modifier.weight(1f).padding(horizontal = 8.dp), enabled = held == null)
            Glyph(Ui.drawable.ic_zoom_in)
        }
        ToolRow {
            Glass.entries.forEach { g ->
                Pill(when (g) { Glass.PLAIN -> stringResource(R.string.camera_as); Glass.STRONG -> stringResource(R.string.camera_stronger); Glass.DARK_ON_LIGHT -> stringResource(R.string.camera_black_white); Glass.LIGHT_ON_DARK -> stringResource(R.string.camera_white_black); Glass.YELLOW_ON_BLACK -> stringResource(R.string.camera_yellow_black); Glass.BLACK_ON_YELLOW -> stringResource(R.string.camera_black_yellow) }, glass == g) { glass = g }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(if (held == null) stringResource(R.string.camera_hold) else stringResource(R.string.camera_go), hold, Modifier.weight(1f), icon = if (held == null) Ui.drawable.ic_pause else Ui.drawable.ic_visibility)
            BigButton(stringResource(R.string.camera_read_text), read, Modifier.weight(1f), enabled = !reading, icon = Ui.drawable.ic_text_snippet, tonal = true)
        }
    }
    val bar: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.camera_close)) }
            Text(stringResource(R.string.camera_magnifying_glass), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton({ light = !light }, enabled = camera?.cameraInfo?.hasFlashUnit() == true) { Glyph(if (light) Ui.drawable.ic_flash_on else Ui.drawable.ic_flashlight_on, label = stringResource(R.string.camera_light)) }
        }
    }
    EdgeColour(Color(0xFF10151F))
    Surface(Modifier.fillMaxSize(), color = Color(0xFF10151F), contentColor = Color.White) {
        if (isSideways()) {
            Row(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                sight(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.width(300.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { bar(); tools() }
            }
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                bar()
                sight(Modifier.weight(1f).fillMaxWidth())
                tools()
            }
        }
    }
    text?.let { TextFound(it, context) { text = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextFound(text: String, context: Context, onDismiss: () -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.camera_what_written_there), style = MaterialTheme.typography.headlineSmall)
        if (text.isBlank()) Note(stringResource(R.string.camera_no_letters_were_found_come)) else {
            SelectionContainer { Text(text, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), fontSize = 24.sp, lineHeight = 34.sp) }
            val label = stringResource(R.string.camera_text)
            BigButton(stringResource(R.string.camera_copy), { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text)); onDismiss() }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_content_copy)
        }
    }
}

/** The largest zoom, and how much of it the camera itself does. Beyond that its picture gets no better. */
private const val MOST = 16f
private const val LENS = 8f
