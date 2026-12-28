package app.printnest.core.camera

import android.Manifest
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.CropShape
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.isSideways
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.Quad
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

/**
 * Takes one picture for a certain place: a card, a paper, a face. Afterwards the edges are found and can be corrected.
 * [shape] is the shape that the picture should have, such as that of a card, and null for a free one. With [face] the camera
 * on the side of the screen can be chosen, and no edges are looked for.
 */
@Composable
fun SnapScreen(title: String, onDismiss: () -> Unit, shape: CropShape? = null, face: Boolean = false, onDone: (Bitmap) -> Unit) {
    var taken by remember { mutableStateOf<Bitmap?>(null) }
    var found by remember { mutableStateOf<Quad?>(null) }
    val scope = rememberCoroutineScope()
    val picture = taken
    if (picture == null) {
        Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    PermissionGate(listOf(Manifest.permission.CAMERA), stringResource(R.string.camera_camera), stringResource(R.string.camera_camera_used_only_while_page), frame = { page -> Surface(Modifier.fillMaxSize()) { page() } }) {
                        key(LocalConfiguration.current.orientation) {
                            Finder(title, face, onDismiss) { file ->
                                scope.launch {
                                    val made = Mishaps.guard {
                                        withContext(Dispatchers.Default) {
                                            try {
                                                val whole = ImageTools.decode(file, ImageTools.PRINT_PIXELS)
                                                whole to if (face) null else ImageTools.findPage(whole)
                                            } finally {
                                                file.delete()
                                            }
                                        }
                                    }
                                    found = made?.second
                                    taken = made?.first
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        val shapes = listOfNotNull(shape, CropShape(stringResource(R.string.camera_free), 0f), CropShape(stringResource(R.string.camera_card), CARD).takeIf { shape?.ratio != CARD }, CropShape("A4", 210f / 297f), CropShape("1:1", 1f))
        CropScreen(
            picture, found ?: Quad.FULL, shapes,
            { quad, turns ->
                scope.launch {
                    Mishaps.guard { withContext(Dispatchers.Default) { ImageTools.apply(if (quad == Quad.FULL) picture else ImageTools.straighten(picture, quad), ImageEdit(quarterTurns = turns)) } }?.let(onDone)
                }
            },
            { taken = null }, slanted = found != null, onFind = { withContext(Dispatchers.Default) { ImageTools.findPage(picture) } },
        )
    }
}

@Composable
private fun Finder(title: String, face: Boolean, onDismiss: () -> Unit, onPicture: (File) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var front by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf(Trouble.NONE) }
    var shooting by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val capture = remember(front) { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setResolutionSelector(cameraShape()).build() }
    val worker = remember { CameraThread() }
    val main = remember { ContextCompat.getMainExecutor(context) }
    val view = remember { cameraView(context) }
    DisposableEffect(owner, front) {
        val link = CameraLink(context, owner, view, listOf(capture), front, { camera = it }) { trouble = it }
        link.open()
        onDispose { link.close() }
    }
    DisposableEffect(Unit) { onDispose { worker.close() } }
    val ratio = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 4f / 3f else 3f / 4f
    val words = when {
        trouble == Trouble.USED -> stringResource(R.string.camera_another_app_using_camera)
        trouble == Trouble.BROKEN -> stringResource(R.string.camera_camera_does_not_answer_choose)
        shooting -> stringResource(R.string.camera_hold_still)
        else -> title
    }
    val word: @Composable (Modifier) -> Unit = { m -> Text(words, m, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
    val finder: @Composable (Modifier) -> Unit = { m -> Box(m, contentAlignment = Alignment.Center) { Box(Modifier.aspectRatio(ratio)) { AndroidView({ view }, Modifier.fillMaxSize()) }; if (shooting) CircularProgressIndicator(color = Color.White) } }
    val close: @Composable () -> Unit = { IconButton(onDismiss) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.camera_close_camera)) } }
    val lamp: @Composable () -> Unit = {
        IconButton({ light = !light; camera?.cameraControl?.enableTorch(light) }, enabled = camera?.cameraInfo?.hasFlashUnit() == true) { Glyph(if (light) Ui.drawable.ic_flash_on else Ui.drawable.ic_flash_off, label = stringResource(R.string.camera_light)) }
    }
    val other: @Composable () -> Unit = { if (face) IconButton({ front = !front; light = false }) { Glyph(Ui.drawable.ic_autorenew, label = stringResource(R.string.camera_other_camera)) } else Box(Modifier.size(48.dp)) }
    val shutter: @Composable () -> Unit = {
        val label = stringResource(R.string.camera_take_picture_2)
        val free = !shooting && trouble == Trouble.NONE && camera != null
        Box(
            Modifier.size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).clickable(free, role = Role.Button) {
                shooting = true
                shoot(capture, File(context.cacheDir, "snap-${System.nanoTime()}.jpg"), worker) { file, _ -> main.execute { shooting = false; file?.let(onPicture) } }
            }.semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(60.dp).clip(CircleShape).background(if (free) Color.White else Color.Gray)) }
    }
    if (isSideways()) {
        Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) { close(); lamp(); other() }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) { word(Modifier.fillMaxWidth().padding(4.dp)); finder(Modifier.weight(1f).fillMaxWidth()) }
            Column(Modifier.fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) { shutter() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) { close(); word(Modifier.weight(1f)); lamp() }
            finder(Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { other(); shutter(); Box(Modifier.size(48.dp)) }
        }
    }
}

private const val CARD = 85.6f / 54f
