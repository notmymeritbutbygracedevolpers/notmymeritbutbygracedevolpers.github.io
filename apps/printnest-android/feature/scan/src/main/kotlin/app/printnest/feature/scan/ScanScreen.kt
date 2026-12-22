package app.printnest.feature.scan

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.ui.Art
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.activity
import app.printnest.render.Quad
import app.printnest.render.ScanFilter
import app.printnest.render.TextOverlay
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlin.math.hypot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** How opening Google's scanner is going. It lives in Google Play services, so it can be slow, missing or broken. */
private enum class Smart { IDLE, OPENING, SLOW, CLOSED, MISSING }

/** A scanner that ends sooner than this was not closed by a person. */
private const val TOO_SHORT_MS = 2_500L
private const val PATIENCE_MS = 12_000L

@Composable
fun ScanScreen(onBack: () -> Unit, onReady: (String) -> Unit, viewModel: ScanViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scanners by viewModel.scanners.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var smartState by rememberSaveable { mutableStateOf(Smart.IDLE) }
    var openedAt by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(smartState) {
        if (smartState == Smart.OPENING) {
            delay(PATIENCE_MS)
            smartState = Smart.SLOW
        }
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty().map { it.imageUri }
        if (pages.isEmpty() && SystemClock.elapsedRealtime() - openedAt < TOO_SHORT_MS) smartState = Smart.CLOSED
        viewModel.import(pages, findEdges = false)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { viewModel.cameraDone(it) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { viewModel.import(it, findEdges = true) }

    val smart: () -> Unit = {
        val activity = context.activity()
        if (activity != null && smartState != Smart.OPENING) {
            smartState = Smart.OPENING
            val options = GmsDocumentScannerOptions.Builder().setGalleryImportAllowed(true).setPageLimit(50).setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener {
                    smartState = Smart.IDLE
                    openedAt = SystemClock.elapsedRealtime()
                    scanner.launch(IntentSenderRequest.Builder(it).build())
                }
                .addOnFailureListener { smartState = Smart.MISSING }
        }
    }
    val photo: () -> Unit = { camera.launch(viewModel.cameraTarget()) }
    val pick: () -> Unit = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(state.ready) { state.ready?.let { viewModel.opened(); onReady(it) } }

    Scaffold(
        topBar = { TopBar(if (state.pages.isEmpty()) stringResource(R.string.scan_scan) else stringResource(R.string.scan_text, state.current + 1, state.pages.size), onBack) },
        bottomBar = {
            if (state.pages.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BigButton(stringResource(R.string.scan_add_page), if (smartState == Smart.MISSING || smartState == Smart.CLOSED) photo else smart, Modifier.weight(1f), icon = Ui.drawable.ic_add, tonal = true)
                        BigButton(stringResource(R.string.scan_print_or_save), viewModel::finish, Modifier.weight(1f), enabled = !state.busy)
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val network = state.network
        when {
            network != null -> NetworkScanner(network, viewModel, padding)
            state.pages.isEmpty() -> Start(padding, smartState, scanners, smart, photo, pick, viewModel::openScanner)
            else -> Editor(state, viewModel, padding)
        }
        if (state.busy) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
    state.error?.let { e ->
        AlertDialog(viewModel::dismissError, confirmButton = { Button(viewModel::dismissError) { Text(stringResource(R.string.scan_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") })
    }
}

@Composable
private fun Start(padding: PaddingValues, smart: Smart, scanners: List<ScannerChoice>, onSmart: () -> Unit, onPhoto: () -> Unit, onPick: () -> Unit, onScanner: (ScannerChoice) -> Unit) {
    val tiles = LocalExtras.current.tiles
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Illustration(Art.SCAN, Modifier.size(280.dp, 198.dp))
        Text(stringResource(R.string.scan_paper_clean_pages_out), style = MaterialTheme.typography.headlineSmall)
        when (smart) {
            Smart.IDLE -> Unit
            Smart.OPENING -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text(stringResource(R.string.scan_opening_scanner_first_time_take))
            }
            Smart.SLOW -> Note(stringResource(R.string.scan_google_play_services_still_getting))
            Smart.CLOSED -> Note(stringResource(R.string.scan_smart_scanner_closed_by_itself))
            Smart.MISSING -> Note(stringResource(R.string.scan_smart_scanner_needs_google_play))
        }
        Panel(onClick = onSmart, padding = 12.dp) { Line(stringResource(R.string.scan_smart_scanner), subtitle = stringResource(R.string.scan_finds_edges_removes_shadows_while), leading = { Badge(Ui.drawable.ic_document_scanner, tiles[0].first, tiles[0].second) }) }
        Panel(onClick = onPhoto, padding = 12.dp) { Line(stringResource(R.string.scan_take_photo), subtitle = stringResource(R.string.scan_camera_app), leading = { Badge(Ui.drawable.ic_photo_camera, tiles[1].first, tiles[1].second) }) }
        Panel(onClick = onPick, padding = 12.dp) { Line(stringResource(R.string.scan_use_pictures), subtitle = stringResource(R.string.scan_straighten_photos_already_have), leading = { Badge(Ui.drawable.ic_photo_library, tiles[2].first, tiles[2].second) }) }
        scanners.forEach { s -> Panel(onClick = { onScanner(s) }, padding = 12.dp) { Line(s.name, subtitle = stringResource(R.string.scan_scan_glass_or_feeder_printer), leading = { Badge(Ui.drawable.ic_scanner, tiles[3].first, tiles[3].second) }) } }
    }
}

@Composable
private fun NetworkScanner(n: NetworkScanState, viewModel: ScanViewModel, padding: PaddingValues) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Illustration(Art.PRINTING, Modifier.size(240.dp, 170.dp), animated = n.scanning)
        Text(n.scanner.name.ifBlank { stringResource(R.string.scan_network_scanner) }, style = MaterialTheme.typography.headlineSmall)
        val caps = n.capabilities
        if (caps == null) {
            CircularProgressIndicator()
            Text(stringResource(R.string.scan_asking_scanner_what_do))
        } else {
            val limits = caps.sources.getValue(n.source)
            Panel {
                Text(stringResource(R.string.scan_paper), style = MaterialTheme.typography.titleMedium)
                Pills(caps.sources.keys.toList(), n.source, { v -> viewModel.changeNetwork { it.copy(source = v) } }, { it.label })
                Text(stringResource(R.string.scan_colour), style = MaterialTheme.typography.titleMedium)
                Pills(limits.colors, n.color, { v -> viewModel.changeNetwork { it.copy(color = v) } }, { it.label })
                Text(stringResource(R.string.scan_sharpness), style = MaterialTheme.typography.titleMedium)
                Pills(limits.resolutions, n.dpi, { v -> viewModel.changeNetwork { it.copy(dpi = v) } }, { "$it dpi" })
            }
            if (n.scanning) CircularProgressIndicator() else BigButton(stringResource(R.string.scan_scan_now), viewModel::scanNow, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_scanner)
        }
        TextButton(viewModel::closeScanner) { Text(stringResource(R.string.scan_back_other_ways_scan)) }
    }
}

@Composable
private fun Editor(state: ScanState, viewModel: ScanViewModel, padding: PaddingValues) {
    val page = state.page ?: return
    var corners by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val image by produceState<Bitmap?>(null, page) { value = viewModel.result(page) }
    Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            image?.let { Image(it.asImageBitmap(), stringResource(R.string.scan_page, state.current + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator()
        }
        if (state.pages.size > 1) Strip(state, viewModel)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScanFilter.entries.forEach { f -> Pill(f.label, page.filter == f) { viewModel.edit { it.copy(filter = f) } } }
            if (state.pages.size > 1) Pill(stringResource(R.string.scan_use_all_pages), false) { viewModel.filterAll(page.filter) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.scan_corners), false, icon = Ui.drawable.ic_crop) { corners = true }
            Pill(stringResource(R.string.scan_turn), false, icon = Ui.drawable.ic_rotate_right) { viewModel.edit { it.copy(quarterTurns = (it.quarterTurns + 1) % 4) } }
            Pill(stringResource(R.string.scan_text_2), false, icon = Ui.drawable.ic_text_fields) { writing = true }
            Pill(stringResource(R.string.scan_earlier), false, enabled = state.current > 0, icon = Ui.drawable.ic_arrow_back) { viewModel.move(-1) }
            Pill(stringResource(R.string.scan_later), false, enabled = state.current < state.pages.size - 1, icon = Ui.drawable.ic_arrow_forward) { viewModel.move(1) }
            Pill(stringResource(R.string.scan_delete), false, icon = Ui.drawable.ic_delete) { viewModel.delete() }
        }
    }
    if (corners) CornerDialog(page, viewModel, { q -> viewModel.edit { it.copy(quad = q) }; corners = false }) { corners = false }
    if (writing) TextDialog(page.overlays, { list -> viewModel.edit { it.copy(overlays = list) }; writing = false }) { writing = false }
}

@Composable
private fun Strip(state: ScanState, viewModel: ScanViewModel) {
    LazyRow(Modifier.fillMaxWidth().height(84.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(state.pages, key = { _, p -> p.id }) { index, page ->
            val image by produceState<Bitmap?>(null, page) { value = viewModel.result(page) }
            val shape = MaterialTheme.shapes.small
            Box(
                Modifier.fillMaxHeight().aspectRatio(0.75f).clip(shape).border(if (index == state.current) 3.dp else 1.dp, if (index == state.current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                    .clickable(role = Role.Button) { viewModel.select(index) },
            ) { image?.let { Image(it.asImageBitmap(), stringResource(R.string.scan_page, index + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        }
    }
}

/** Drag the four corners onto the corners of the paper. */
@Composable
private fun CornerDialog(page: ScanPage, viewModel: ScanViewModel, onDone: (Quad) -> Unit, onDismiss: () -> Unit) {
    var quad by remember { mutableStateOf(page.quad) }
    var nothing by remember { mutableStateOf(false) }
    val image by produceState<Bitmap?>(null, page.file) { value = viewModel.original(page) }
    val scope = rememberCoroutineScope()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.scan_drag_dots_corners_paper), style = MaterialTheme.typography.titleLarge)
                if (nothing) Note(stringResource(R.string.scan_no_clear_edges_picture_please), warning = true)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    image?.let { bitmap ->
                        Box(Modifier.aspectRatio(bitmap.width / bitmap.height.toFloat(), matchHeightConstraintsFirst = bitmap.height > bitmap.width)) {
                            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
                            Handles(quad) { quad = it }
                        }
                    } ?: CircularProgressIndicator()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(stringResource(R.string.scan_find_edges), false) { scope.launch { val found = viewModel.findEdges(page); nothing = found == null; found?.let { quad = it } } }
                    Pill(stringResource(R.string.scan_whole_picture), quad == Quad.FULL) { quad = Quad.FULL }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(stringResource(R.string.scan_cancel), onDismiss, Modifier.weight(1f), tonal = true)
                    BigButton(stringResource(R.string.scan_done), { onDone(quad) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Handles(quad: Quad, onChange: (Quad) -> Unit) {
    val now by rememberUpdatedState(quad)
    var held by remember { mutableIntStateOf(-1) }
    val label = stringResource(R.string.scan_corners_page)
    Canvas(
        Modifier.fillMaxSize().then(Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { at -> held = (0..3).minBy { hypot(now.xs[it] * size.width - at.x, now.ys[it] * size.height - at.y) } },
                onDragEnd = { held = -1 }, onDragCancel = { held = -1 },
            ) { change, drag ->
                change.consume()
                if (held >= 0) onChange(now.moved(held, now.xs[held] + drag.x / size.width, now.ys[held] + drag.y / size.height))
            }
        }), label,
    ) {
        val points = (0..3).map { Offset(quad.xs[it] * size.width, quad.ys[it] * size.height) }
        val outline = Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(outline, Inks.Cyan.copy(alpha = 0.18f))
        drawPath(outline, Inks.Cyan, style = Stroke(3.dp.toPx()))
        points.forEachIndexed { i, p ->
            drawCircle(Color.White, if (i == held) 20.dp.toPx() else 14.dp.toPx(), p)
            drawCircle(Inks.Magenta, if (i == held) 16.dp.toPx() else 10.dp.toPx(), p)
        }
    }
}

private enum class Spot { TOP, MIDDLE, BOTTOM }

@Composable
private fun TextDialog(current: List<TextOverlay>, onDone: (List<TextOverlay>) -> Unit, onDismiss: () -> Unit) {
    val first = current.firstOrNull()
    var text by rememberSaveable { mutableStateOf(first?.text.orEmpty()) }
    var size by rememberSaveable { mutableFloatStateOf(first?.size ?: 0.045f) }
    var spot by rememberSaveable { mutableStateOf(when { first == null || first.y > 0.7f -> Spot.BOTTOM; first.y > 0.3f -> Spot.MIDDLE; else -> Spot.TOP }) }
    val colors = listOf(Color.Black, Inks.Magenta, Inks.Cyan, Color(0xFFD32F2F))
    var color by remember { mutableIntStateOf(first?.color ?: colors[0].toArgb()) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.scan_text_page)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.scan_text_2)) }, shape = MaterialTheme.shapes.medium)
                Pills(Spot.entries, spot, { spot = it }, { when (it) { Spot.TOP -> stringResource(R.string.scan_top); Spot.MIDDLE -> stringResource(R.string.scan_middle); Spot.BOTTOM -> stringResource(R.string.scan_bottom) } })
                Pills(colors.map { it.toArgb() }, color, { color = it }, { when (it) { colors[0].toArgb() -> stringResource(R.string.scan_black); colors[1].toArgb() -> stringResource(R.string.scan_magenta); colors[2].toArgb() -> stringResource(R.string.scan_cyan); else -> stringResource(R.string.scan_red) } })
                Text(stringResource(R.string.scan_size))
                Slider(size, { size = it }, valueRange = 0.02f..0.14f)
            }
        },
        confirmButton = {
            Button({
                val y = when (spot) { Spot.TOP -> 0.03f; Spot.MIDDLE -> 0.45f; Spot.BOTTOM -> 0.9f - size }
                onDone(if (text.isBlank()) emptyList() else listOf(TextOverlay(text, 0.05f, y, size, color)))
            }) { Text(stringResource(R.string.scan_done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.scan_cancel)) } },
    )
}
