package app.printnest.feature.scan

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.LayoutSheet
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.Badge
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.print.service.ScannerChoice
import app.printnest.print.service.ScannerWay
import app.printnest.core.ui.R as Ui

@Composable
fun ScanScreen(onBack: () -> Unit, onReady: (String) -> Unit, onUsb: () -> Unit, onDesign: (String) -> Unit, viewModel: ScanViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pile by viewModel.pile.collectAsStateWithLifecycle()
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PICTURES)) { viewModel.bring(it) }
    val pick: () -> Unit = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.opened(); onReady(it) } }
    LaunchedEffect(state.design) { state.design?.let { viewModel.opened(); onDesign(it) } }
    val pages = pile?.pages.orEmpty()

    when {
        state.place == ScanPlace.CAMERA -> {
            val leave: () -> Unit = { viewModel.go(if (pages.isEmpty()) ScanPlace.HUB else ScanPlace.PAGES) }
            BackHandler(onBack = leave)
            PermissionGate(
                listOf(Manifest.permission.CAMERA), stringResource(R.string.scan_camera), stringResource(R.string.scan_camera_used_only_while_page),
                frame = { page -> Scaffold(topBar = { TopBar(stringResource(R.string.scan_scan), leave) }, containerColor = MaterialTheme.colorScheme.background) { padding -> Box(Modifier.padding(padding)) { page() } } },
            ) {
                // The camera starts anew when the phone is turned, so that its pictures stand upright.
                key(LocalConfiguration.current.orientation, isSideways()) { CameraPane(state, pages.size, viewModel, pick) }
            }
        }
        state.place == ScanPlace.GLASS && state.glass != null -> {
            BackHandler { viewModel.leaveGlass() }
            state.glass?.let { GlassPane(it, viewModel) }
        }
        state.place == ScanPlace.PAGES && pages.isNotEmpty() -> {
            BackHandler { viewModel.go(ScanPlace.HUB) }
            pile?.let { PagesPane(it, state, viewModel) }
        }
        else -> Hub(pages.size, viewModel, onBack, onUsb, pick)
    }
    if (state.busy) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(56.dp)) }
    state.error?.let { e ->
        AlertDialog(viewModel::dismissError, confirmButton = { Button(viewModel::dismissError) { Text(stringResource(R.string.scan_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") })
    }
}

@Composable
private fun Hub(waiting: Int, viewModel: ScanViewModel, onBack: () -> Unit, onUsb: () -> Unit, onPick: () -> Unit) {
    val scanners by viewModel.known.collectAsStateWithLifecycle()
    val tiles = LocalExtras.current.tiles
    var laying by remember { mutableStateOf(false) }
    if (laying) LayoutSheet(0, { laying = false }) { laying = false; viewModel.layout(it, pages = false) }
    var going by remember { mutableStateOf(false) }
    if (going) AskFirst(stringResource(R.string.scan_throw_waiting_pages_away), stringResource(R.string.scan_new_scan_starts_empty_pile), stringResource(R.string.scan_start_new), { going = false }, viewModel::clear)
    Scaffold(topBar = { TopBar(stringResource(R.string.scan_scan), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (waiting > 0) {
                Panel(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(if (waiting == 1) stringResource(R.string.scan_1_page_waiting) else stringResource(R.string.scan_pages_waiting, waiting), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ viewModel.go(ScanPlace.PAGES) }) { Text(stringResource(R.string.scan_go)) }
                        TextButton({ going = true }) { Text(stringResource(R.string.scan_start_new)) }
                    }
                }
            }
            Big(Guide.CAMERA, stringResource(R.string.scan_scan_camera), stringResource(R.string.scan_finds_page_takes_by_itself)) { viewModel.go(ScanPlace.CAMERA) }
            SectionTitle(stringResource(R.string.scan_scan_printer))
            scanners.forEach { s -> ScannerRow(s) { viewModel.openScanner(s) } }
            if (scanners.isEmpty()) {
                Big(Guide.SCAN_GLASS, stringResource(R.string.scan_no_scanner_found_yet), stringResource(R.string.scan_connect_usb_cable_or_join), onUsb)
                Note(stringResource(R.string.scan_appears_here_by_itself_as))
            }
            SectionTitle(stringResource(R.string.scan_cards_papers))
            Panel(onClick = { laying = true }, padding = 12.dp) { Line(stringResource(R.string.scan_scan_into_layout), subtitle = stringResource(R.string.scan_rc_aadhaar_pan_mediclaim_choose), leading = { Badge(Ui.drawable.ic_id_card, tiles[1].first, tiles[1].second) }, trailing = { app.printnest.core.ui.Glyph(Ui.drawable.ic_chevron_right) }) }
            SectionTitle(stringResource(R.string.scan_other_pictures))
            Panel(onClick = onPick, padding = 12.dp) { Line(stringResource(R.string.scan_from_photos), subtitle = stringResource(R.string.scan_straighten_clean_pictures_already_have), leading = { Badge(Ui.drawable.ic_photo_library, tiles[2].first, tiles[2].second) }, trailing = { app.printnest.core.ui.Glyph(Ui.drawable.ic_chevron_right) }) }
        }
    }
}

@Composable
private fun Big(guide: Guide, title: String, subtitle: String, onClick: () -> Unit) = Panel(onClick = onClick, padding = 12.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GuideArt(guide, Modifier.size(136.dp, 85.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ScannerRow(s: ScannerChoice, onClick: () -> Unit) = Panel(onClick = onClick, padding = 12.dp, container = MaterialTheme.colorScheme.primaryContainer) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GuideArt(Guide.SCAN_GLASS, Modifier.size(136.dp, 85.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name.ifBlank { stringResource(R.string.scan_scanner) }, style = MaterialTheme.typography.titleLarge)
            Text(if (s.way == ScannerWay.CABLE) stringResource(R.string.scan_usb_cable_ready_scan) else stringResource(R.string.scan_wi_fi_network), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private const val MOST_PICTURES = 40
