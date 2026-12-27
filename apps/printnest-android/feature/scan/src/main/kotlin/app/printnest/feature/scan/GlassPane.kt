package app.printnest.feature.scan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.print.service.GlassDetails
import app.printnest.render.Quad
import kotlin.math.hypot
import app.printnest.core.ui.R as Ui

/** Scanning on the glass of a printer: look first, choose the part, and scan it as sharp as wanted. */
@Composable
internal fun GlassPane(g: GlassState, viewModel: ScanViewModel) {
    val details = g.details
    val low = isSideways()
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
            Row(m.fillMaxWidth().padding(if (low) 10.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    details == null -> BigButton(stringResource(R.string.scan_try_again), { viewModel.openScanner(g.scanner) }, Modifier.weight(1f), enabled = g.work != GlassWork.OPENING, icon = Ui.drawable.ic_refresh)
                    g.work == GlassWork.IDLE -> {
                        BigButton(stringResource(R.string.scan_look_first), viewModel::preview, Modifier.weight(1f), icon = Ui.drawable.ic_visibility, tonal = true)
                        BigButton(stringResource(R.string.scan_scan), viewModel::scanNow, Modifier.weight(1f), icon = Ui.drawable.ic_scanner)
                    }
                    else -> BigButton(stringResource(R.string.scan_stop), viewModel::stopScan, Modifier.weight(1f), icon = Ui.drawable.ic_cancel, tonal = true)
                }
            }
        }
    }
    Scaffold(
        topBar = { TopBar(g.details?.name ?: g.scanner.name.ifBlank { stringResource(R.string.scan_scanner) }, viewModel::leaveGlass) },
        bottomBar = { if (!low) buttons(Modifier.navigationBarsPadding()) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            if (maxWidth >= 720.dp || low) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(if (low) 10.dp else 16.dp), contentAlignment = Alignment.Center) { Glass(g, viewModel, Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Choices(g, details, viewModel) }
                        if (low) buttons(Modifier)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentAlignment = Alignment.Center) { Glass(g, viewModel, Modifier.heightIn(max = 460.dp)) }
                    Choices(g, details, viewModel)
                }
            }
        }
    }
}

@Composable
private fun Glass(g: GlassState, viewModel: ScanViewModel, modifier: Modifier) {
    val d = g.details
    val shown = if (g.work == GlassWork.SCAN) g.partial else if (g.work == GlassWork.PREVIEW) g.partial else g.preview
    if (d == null || shown == null) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GuideArt(Guide.SCAN_GLASS, Modifier.fillMaxWidth().heightIn(max = 240.dp))
            Text(
                when (g.work) {
                    GlassWork.OPENING -> stringResource(R.string.scan_waking_scanner)
                    GlassWork.PREVIEW -> stringResource(R.string.scan_taking_quick_look)
                    GlassWork.SCAN -> stringResource(R.string.scan_scanning_light_moves_along_page)
                    GlassWork.IDLE -> if (d == null) stringResource(R.string.scan_scanner_has_not_answered_switch) else stringResource(R.string.scan_put_page_face_down_glass)
                },
                style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (g.work != GlassWork.IDLE) Progress(g)
        }
        return
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f, fill = false).aspectRatio(if (g.work == GlassWork.SCAN) shown.width / shown.height.toFloat() else d.widthMm / d.heightMm, matchHeightConstraintsFirst = true).shadow(6.dp).background(Color.White)) {
            Image(shown.asImageBitmap(), stringResource(R.string.scan_what_lies_glass), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (g.work == GlassWork.IDLE) Frame(g.area) { q -> viewModel.setGlass { it.copy(area = q) } }
        }
        if (g.work == GlassWork.IDLE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill(stringResource(R.string.scan_whole_glass), g.area == Quad.FULL, icon = Ui.drawable.ic_zoom_out_map) { viewModel.setGlass { it.copy(area = Quad.FULL) } } } else Progress(g)
    }
}

@Composable
private fun Progress(g: GlassState) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    if (g.bytes > 0) Text(if (g.bytes < 1_000_000) stringResource(R.string.scan_kb_received, (g.bytes / 1000).toInt()) else stringResource(R.string.scan_mb_received, "%.1f".format(g.bytes / 1e6)), style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun Choices(g: GlassState, details: GlassDetails?, viewModel: ScanViewModel) {
    if (details == null) return
    val free = g.work == GlassWork.IDLE
    Panel {
        Text(stringResource(R.string.scan_sharpness), style = MaterialTheme.typography.titleMedium)
        Pills(details.resolutions.filter { it >= 100 }.ifEmpty { details.resolutions }, g.dpi, { v -> viewModel.setGlass { it.copy(dpi = v) } }, { dpi ->
            when {
                dpi >= 1200 -> stringResource(R.string.scan_finest, dpi)
                dpi >= 600 -> stringResource(R.string.scan_photos, dpi)
                dpi == 300 -> stringResource(R.string.scan_good, dpi)
                dpi in 150..200 -> stringResource(R.string.scan_fast, dpi)
                else -> "$dpi"
            }
        }, enabled = { free })
        if (details.color) Pills(listOf(true, false), g.color, { v -> viewModel.setGlass { it.copy(color = v) } }, { if (it) stringResource(R.string.scan_colour) else stringResource(R.string.scan_grey) }, enabled = { free })
        SwitchLine(stringResource(R.string.scan_white_paper_dark_letters), g.clean, { v -> viewModel.setGlass { it.copy(clean = v) } }, subtitle = stringResource(R.string.scan_text_photos_look_better_without), enabled = free)
        if (details.feeder) SwitchLine(stringResource(R.string.scan_use_paper_feeder), g.feeder, { v -> viewModel.setGlass { it.copy(feeder = v) } }, enabled = free)
    }
}

/** The part of the glass that will be scanned. Pull its corners, or draw a new one. */
@Composable
private fun Frame(area: Quad, onChange: (Quad) -> Unit) {
    val now by rememberUpdatedState(area)
    val change by rememberUpdatedState(onChange)
    var held by remember { mutableIntStateOf(-1) }
    var from by remember { mutableStateOf(Offset.Zero) }
    val label = stringResource(R.string.scan_part_glass_scan)
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { at ->
                    val near = (0..3).minBy { hypot(now.xs[it] * size.width - at.x, now.ys[it] * size.height - at.y) }
                    held = if (hypot(now.xs[near] * size.width - at.x, now.ys[near] * size.height - at.y) < 40.dp.toPx()) near else -1
                    // A corner is pulled against the opposite one. Anywhere else a new frame begins.
                    from = if (held >= 0) Offset(now.xs[(held + 2) % 4], now.ys[(held + 2) % 4]) else Offset(at.x / size.width, at.y / size.height)
                },
            ) { event, _ ->
                event.consume()
                val x = (event.position.x / size.width).coerceIn(0f, 1f)
                val y = (event.position.y / size.height).coerceIn(0f, 1f)
                val l = minOf(x, from.x)
                val r = maxOf(x, from.x)
                val t = minOf(y, from.y)
                val b = maxOf(y, from.y)
                if (r - l > LEAST && b - t > LEAST) change(Quad(listOf(l, r, r, l), listOf(t, t, b, b)))
            }
        },
        label,
    ) {
        val r = Rect(area.xs.min() * size.width, area.ys.min() * size.height, area.xs.max() * size.width, area.ys.max() * size.height)
        val dim = Color.Black.copy(alpha = 0.38f)
        drawRect(dim, Offset.Zero, Size(size.width, r.top))
        drawRect(dim, Offset(0f, r.bottom), Size(size.width, size.height - r.bottom))
        drawRect(dim, Offset(0f, r.top), Size(r.left, r.height))
        drawRect(dim, Offset(r.right, r.top), Size(size.width - r.right, r.height))
        drawRect(Inks.Cyan, r.topLeft, r.size, style = Stroke(2.5.dp.toPx()))
        listOf(r.topLeft, r.topRight, r.bottomRight, r.bottomLeft).forEach {
            drawCircle(Color.White, 11.dp.toPx(), it)
            drawCircle(Inks.Magenta, 7.5.dp.toPx(), it)
        }
    }
}

private const val LEAST = 0.03f
