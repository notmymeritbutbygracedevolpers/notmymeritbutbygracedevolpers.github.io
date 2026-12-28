package app.printnest.feature.scan

import android.content.res.Configuration
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.printnest.core.camera.CameraLink
import app.printnest.core.camera.CameraThread
import app.printnest.core.camera.Trouble
import app.printnest.core.camera.cameraShape
import app.printnest.core.camera.cameraView
import app.printnest.core.camera.shoot
import app.printnest.core.model.PrintError
import app.printnest.core.ui.Art
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.StateView
import app.printnest.core.ui.isSideways
import app.printnest.render.Quad
import app.printnest.render.QuadFinder
import java.io.File
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.max
import app.printnest.core.ui.R as Ui

private enum class Light(val icon: Int, val mode: Int) { AUTO(Ui.drawable.ic_flash_auto, ImageCapture.FLASH_MODE_AUTO), ON(Ui.drawable.ic_flash_on, ImageCapture.FLASH_MODE_ON), OFF(Ui.drawable.ic_flash_off, ImageCapture.FLASH_MODE_OFF) }

/** What the camera sees right now. [steady] runs from 0 to 1 while the page keeps still. */
private data class Sight(val quad: Quad? = null, val steady: Float = 0f)

/** Looks for the paper in the running picture and notices when the phone is held still. */
private class PageWatcher(private val main: Executor, private val onSight: (Sight) -> Unit) : ImageAnalysis.Analyzer {
    /** Takes the page, and says whether that was possible just now. */
    var onStill: () -> Boolean = { false }

    @Volatile private var last: Quad? = null

    @Volatile private var asking = false
    private var since = 0L
    private var lost = 0

    /** After a picture the same page is not taken again. The watcher waits until something else lies there. */
    @Volatile private var taken: Quad? = null

    /** The user has taken the page with the button, so it must not be taken by itself as well. */
    fun done() {
        taken = last
    }

    /** No picture was made after all, so the page is still waiting. */
    fun again() {
        taken = null
    }

    override fun analyze(image: ImageProxy) = image.use {
        val quad = find(it)
        val now = System.currentTimeMillis()
        val before = last
        if (quad == null) {
            // The edges are lost for a moment now and then. Only a longer gap counts.
            if (++lost > MAX_LOST) {
                last = null
                taken = null
                main.execute { onSight(Sight()) }
            }
            return@use
        }
        lost = 0
        if (before == null || distance(before, quad) > STILL) since = now
        last = quad
        val old = taken
        if (old != null && distance(old, quad) > OTHER) taken = null
        val steady = if (taken != null) 0f else ((now - since) / STEADY_MS.toFloat()).coerceIn(0f, 1f)
        main.execute { onSight(Sight(quad, steady)) }
        if (steady >= 1f && !asking) {
            asking = true
            main.execute {
                if (onStill()) taken = quad
                asking = false
            }
        }
    }

    private fun distance(a: Quad, b: Quad): Float = (0..3).maxOf { max(abs(a.xs[it] - b.xs[it]), abs(a.ys[it] - b.ys[it])) }

    /** Copies the brightness into a small picture that stands upright, whichever way the sensor is built in. */
    private fun find(image: ImageProxy): Quad? {
        val plane = image.planes.firstOrNull() ?: return null
        val bytes = plane.buffer
        val turn = image.imageInfo.rotationDegrees
        val w = image.width
        val h = image.height
        val step = max(w, h) / SIDE.toFloat()
        val upW = ((if (turn % 180 == 0) w else h) / step).toInt()
        val upH = ((if (turn % 180 == 0) h else w) / step).toInt()
        val grey = IntArray(upW * upH)
        for (y in 0 until upH) for (x in 0 until upW) {
            val a = (x * step).toInt()
            val b = (y * step).toInt()
            val (sx, sy) = when (turn) {
                90 -> b to h - 1 - a
                180 -> w - 1 - a to h - 1 - b
                270 -> w - 1 - b to a
                else -> a to b
            }
            val at = sy.coerceIn(0, h - 1) * plane.rowStride + sx.coerceIn(0, w - 1) * plane.pixelStride
            grey[y * upW + x] = if (at < bytes.limit()) bytes.get(at).toInt() and 0xFF else 0
        }
        return QuadFinder.find(grey, upW, upH)
    }

    private companion object {
        const val SIDE = 200
        const val STILL = 0.025f
        const val OTHER = 0.12f
        const val STEADY_MS = 1_100L
        const val MAX_LOST = 5
    }
}

/** What is known when a picture arrives late. The camera needs a moment for each one, and the user may have gone on already. */
private class Shot {
    /** The page with the camera is still open. */
    var here = true

    /** The user has pressed the button for the picture that is being taken. */
    var asked = false

    /** The user wants to see the pages as soon as that picture is there. */
    var last = false
}

/** The camera of the app. It shows the edges it has found, and takes the page by itself when the phone is held still. */
@Composable
internal fun CameraPane(state: ScanState, pages: Int, viewModel: ScanViewModel, onPick: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var sight by remember { mutableStateOf(Sight()) }
    var auto by rememberSaveable { mutableStateOf(true) }
    var light by rememberSaveable { mutableStateOf(Light.OFF) }
    var trouble by remember { mutableStateOf(Trouble.NONE) }
    var shooting by remember { mutableStateOf(false) }
    val shot = remember { Shot() }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setResolutionSelector(cameraShape()).build() }
    val worker = remember { CameraThread() }
    val main = remember { ContextCompat.getMainExecutor(context) }
    val replacing = state.replacing != null
    val watcher = remember { PageWatcher(main) { sight = it } }
    val finish: (File?, Boolean) -> Unit = { file, closed ->
        shooting = false
        if (!shot.here) {
            // The user has left meanwhile, so nobody waits for this picture any more.
            file?.delete()
        } else if (file != null) {
            viewModel.taken(file, stay = !shot.last)
        } else if (closed) {
            watcher.again()
        } else {
            viewModel.fail(PrintError.Unexpected("The camera did not give a picture."))
        }
        shot.last = false
    }
    val shoot: (Boolean) -> Unit = { asked ->
        if (!shooting) {
            shooting = true
            shot.asked = asked
            if (asked) watcher.done()
            shoot(capture, viewModel.shelf.newFile(), worker) { file, closed -> main.execute { finish(file, closed) } }
        }
    }
    val free = !state.busy && trouble == Trouble.NONE
    val freeNow by rememberUpdatedState(auto && free)
    val shootNow by rememberUpdatedState(shoot)
    LaunchedEffect(watcher) {
        watcher.onStill = {
            val now = freeNow && !shooting
            if (now) shootNow(false)
            now
        }
    }
    val view = remember { cameraView(context) }
    LaunchedEffect(light) { capture.flashMode = light.mode }
    DisposableEffect(owner) {
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setResolutionSelector(cameraShape()).build().apply { setAnalyzer(worker, watcher) }
        val link = CameraLink(context, owner, view, listOf(capture, analysis)) { trouble = it }
        link.open()
        onDispose {
            shot.here = false
            link.close()
            worker.close()
        }
    }
    val close: @Composable () -> Unit = { IconButton({ viewModel.go(if (pages == 0) ScanPlace.HUB else ScanPlace.PAGES) }) { Glyph(Ui.drawable.ic_close, tint = Color.White, label = stringResource(R.string.scan_close_camera)) } }
    val flash: @Composable () -> Unit = { IconButton({ light = Light.entries[(light.ordinal + 1) % Light.entries.size] }) { Glyph(light.icon, tint = Color.White, label = stringResource(R.string.scan_flash)) } }
    val word: @Composable (Modifier) -> Unit = { m -> Text(if (trouble == Trouble.USED) stringResource(R.string.scan_another_app_using_camera) else hint(sight, auto, shooting), m, color = Color.White, style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    val self: @Composable () -> Unit = { Chip(if (auto) stringResource(R.string.scan_auto) else stringResource(R.string.scan_by_hand), auto) { auto = !auto } }
    val choose: @Composable () -> Unit = { Round(Ui.drawable.ic_photo_library, stringResource(R.string.scan_choose_pictures), onPick) }
    val take: @Composable () -> Unit = { Shutter(!shooting && free) { shoot(true) } }
    val done: @Composable () -> Unit = {
        // A page that the user has just taken comes first, then all of them are shown.
        val onPages: () -> Unit = {
            if (shooting && shot.asked) {
                shot.last = true
            } else {
                viewModel.select(pages - 1)
                viewModel.go(ScanPlace.PAGES)
            }
        }
        if (pages > 0 && !replacing) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(role = Role.Button, onClick = onPages), contentAlignment = Alignment.Center) {
                Text("$pages", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge)
            }
        } else {
            Box(Modifier.size(56.dp))
        }
    }
    val ratio = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 4f / 3f else 3f / 4f
    val finder: @Composable (Modifier) -> Unit = { m ->
        Box(m, contentAlignment = Alignment.Center) {
            if (trouble == Trouble.BROKEN) {
                Surface(Modifier.padding(16.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.background) {
                    StateView(
                        Art.PROBLEM, stringResource(R.string.scan_camera_does_not_answer), stringResource(R.string.scan_another_app_may_using_close), Modifier.verticalScroll(rememberScrollState()),
                        action = stringResource(R.string.scan_choose_pictures), onAction = onPick,
                    )
                }
            } else {
                Box(Modifier.aspectRatio(ratio)) {
                    AndroidView({ view }, Modifier.fillMaxSize())
                    Edges(sight)
                }
            }
        }
    }
    EdgeColour(Color.Black)
    if (isSideways()) {
        Row(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxHeight(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                close()
                flash()
                choose()
            }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                word(Modifier.fillMaxWidth().padding(4.dp))
                finder(Modifier.weight(1f).fillMaxWidth())
                Modes(state.mode, viewModel::setMode)
            }
            Column(Modifier.fillMaxHeight(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                self()
                take()
                done()
            }
        }
    } else {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                close()
                word(Modifier.weight(1f))
                self()
                flash()
            }
            finder(Modifier.weight(1f).fillMaxWidth())
            Modes(state.mode, viewModel::setMode)
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                choose()
                take()
                done()
            }
        }
    }
}

@Composable
private fun hint(sight: Sight, auto: Boolean, shooting: Boolean): String = when {
    shooting -> stringResource(R.string.scan_hold_still)
    sight.quad == null -> stringResource(R.string.scan_point_at_page)
    !auto -> stringResource(R.string.scan_page_found)
    sight.steady > 0.05f -> stringResource(R.string.scan_hold_still)
    else -> stringResource(R.string.scan_next_page)
}

/** The dots on the corners of the page, and a line around it that fills up while the phone is held still. */
@Composable
private fun Edges(sight: Sight) {
    val quad = sight.quad ?: return
    val shown = (0..3).map { i -> Offset(animateFloatAsState(quad.xs[i], label = "x").value, animateFloatAsState(quad.ys[i], label = "y").value) }
    Canvas(Modifier.fillMaxSize()) {
        val p = shown.map { Offset(it.x * size.width, it.y * size.height) }
        val outline = Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(outline, Inks.Cyan.copy(alpha = 0.10f + 0.22f * sight.steady))
        drawPath(outline, Inks.Cyan, style = Stroke((2 + 3 * sight.steady).dp.toPx()))
        p.forEach {
            drawCircle(Color.White, 9.dp.toPx(), it)
            drawCircle(if (sight.steady > 0.05f) Inks.Green else Inks.Cyan, 6.5.dp.toPx(), it)
        }
    }
}

@Composable
private fun Modes(mode: ScanMode, onMode: (ScanMode) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
    ScanMode.entries.forEach { m ->
        Chip(when (m) { ScanMode.WHITEBOARD -> stringResource(R.string.scan_whiteboard); ScanMode.BOOK -> stringResource(R.string.scan_book); ScanMode.DOCUMENT -> stringResource(R.string.scan_document); ScanMode.ID_CARD -> stringResource(R.string.scan_id_card); ScanMode.BUSINESS_CARD -> stringResource(R.string.scan_business_card) }, m == mode) { onMode(m) }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.clip(CircleShape).background(if (on) Color.White else Color(0x33FFFFFF)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)) {
    Text(text, color = if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun Round(icon: Int, label: String, onClick: () -> Unit) = Box(Modifier.size(56.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Glyph(icon, tint = Color.White, label = label) }

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.scan_take_page)
    Box(Modifier.size(78.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(60.dp).clip(CircleShape).background(if (enabled) Color.White else Color.Gray))
    }
}
