package app.printnest.feature.cover

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.parts.CoverStep
import app.printnest.core.parts.SendSheet
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberZoom
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverStyle
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.FullScreen
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isCramped
import app.printnest.core.ui.isSideways
import app.printnest.render.OpenFiles
import app.printnest.core.ui.R as Ui

private enum class Page { DETAILS, LOOK, SEAL, EARLIER }

/** The policy cover: fill it from a policy, check it, and print it on the envelope. */
@Composable
fun CoverScreen(onBack: () -> Unit, onPreview: (String) -> Unit, onAddPrinter: () -> Unit, viewModel: CoverViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val desk by viewModel.desk.collectAsStateWithLifecycle()
    val printer by viewModel.printer.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.DETAILS) }
    var full by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var placing by rememberSaveable { mutableStateOf(false) }
    var teaching by rememberSaveable { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.import(it) }
    val open: () -> Unit = { files.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onPreview(it) } }
    LaunchedEffect(state.printed) { if (state.printed) { placing = false; viewModel.shown() } }

    if (teaching && state.document.isNotEmpty()) {
        TeachScreen(viewModel) { teaching = false }
        return
    }
    if (full) {
        FullCover(state, viewModel) { full = false }
        return
    }
    val low = isSideways()
    val buttons: @Composable (Modifier) -> Unit = { m ->
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
            Row(m.fillMaxWidth().padding(if (low) 10.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val print = @Composable { m: Modifier, second: Boolean ->
                    if (printer == null) BigButton(stringResource(R.string.cover_add_printer), onAddPrinter, m, tonal = second) else BigButton(stringResource(R.string.cover_print_cover), { placing = true }, m, enabled = !state.busy, icon = Ui.drawable.ic_print_fill, tonal = second)
                }
                // Whoever only wanted to check the cover goes back, and it is printed after the papers.
                if (viewModel.checking) {
                    print(Modifier.weight(1.25f), true)
                    BigButton(stringResource(R.string.cover_done), onBack, Modifier.weight(1f), icon = Ui.drawable.ic_check)
                } else {
                    BigButton(stringResource(R.string.cover_preview), { viewModel.preview(listOf(state.cover)) }, Modifier.weight(1f), enabled = !state.busy, icon = Ui.drawable.ic_visibility, tonal = true)
                    print(Modifier.weight(1.25f), false)
                }
            }
        }
    }
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.cover_policy_cover), onBack) {
                IconButton(viewModel::undo, enabled = state.steps > 0) { Glyph(Ui.drawable.ic_undo, label = stringResource(R.string.cover_undo)) }
                IconButton({ sending = true }) { Glyph(Ui.drawable.ic_share, label = stringResource(R.string.cover_save_or_send)) }
                More(viewModel)
            }
        },
        bottomBar = { if (!low) buttons(Modifier.navigationBarsPadding()) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()) {
            val canvas: @Composable (Modifier) -> Unit = { m ->
                Box(m.padding(10.dp)) {
                    Box(Modifier.fillMaxSize().clickable(role = Role.Button) { full = true }, contentAlignment = Alignment.Center) { CoverCanvas(state.cover, viewModel.store.painter, background = state.background, part = state.part) }
                    FilledTonalIconButton({ full = true }, Modifier.align(Alignment.BottomEnd)) { Glyph(Ui.drawable.ic_fullscreen, label = stringResource(R.string.cover_open_large)) }
                }
            }
            val tabs: @Composable () -> Unit = {
                PrimaryScrollableTabRow(page.ordinal, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.background) {
                    Page.entries.forEach { p ->
                        Tab(page == p, { page = p }, text = { Text(when (p) { Page.DETAILS -> stringResource(R.string.cover_details); Page.LOOK -> stringResource(R.string.cover_places_colours); Page.SEAL -> stringResource(R.string.cover_seal); Page.EARLIER -> stringResource(R.string.cover_earlier_covers) }) })
                    }
                }
            }
            val content: @Composable (Modifier) -> Unit = { m ->
                Column(m.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (page) {
                        Page.DETAILS -> Details(state, desk, viewModel, { teaching = true }, open)
                        Page.LOOK -> Places(state, viewModel)
                        Page.SEAL -> Seals(state, desk, viewModel)
                        Page.EARLIER -> Earlier(desk, viewModel) { page = Page.DETAILS }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
            val room = maxHeight
            if (maxWidth >= 720.dp || low) {
                Row(Modifier.fillMaxSize()) {
                    canvas(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1.1f).fillMaxHeight()) {
                        tabs()
                        content(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        if (low && !isCramped()) buttons(Modifier)
                    }
                }
            } else if (page == Page.LOOK) {
                // Whoever moves and colours a text has to see it all the time, so only the controls below the cover scroll.
                Column(Modifier.fillMaxSize()) {
                    canvas(Modifier.fillMaxWidth().height((room * 0.4f).coerceIn(150.dp, 420.dp)))
                    tabs()
                    content(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                }
            } else {
                // One long page: the cover first, as large as half of the screen, then everything that can be changed on it.
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    canvas(Modifier.fillMaxWidth().height((room * 0.52f).coerceIn(250.dp, 520.dp)))
                    tabs()
                    content(Modifier.fillMaxWidth())
                }
            }
            if (state.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }
    if (sending) SendSheet(viewModel.parcel(), { sending = false })
    if (placing) PlaceSheet(printer?.displayName.orEmpty(), !state.busy, { placing = false }) { printer?.let(viewModel::print) }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.cover_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceSheet(printer: String, enabled: Boolean, onDismiss: () -> Unit, onPrint: () -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) { CoverStep(printer, onPrint, null, onDismiss, enabled = enabled) }
}

@Composable
private fun More(viewModel: CoverViewModel) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.cover_more)) }
    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
        DropdownMenuItem({ Text(stringResource(R.string.cover_new_cover)) }, { open = false; viewModel.startNew() }, leadingIcon = { Glyph(Ui.drawable.ic_add) })
        DropdownMenuItem({ Text(stringResource(R.string.cover_add_text)) }, { open = false; viewModel.addNote() }, leadingIcon = { Glyph(Ui.drawable.ic_text_fields) })
        DropdownMenuItem({ Text(stringResource(R.string.cover_put_everything_back_its_place)) }, { open = false; viewModel.resetPlaces() }, leadingIcon = { Glyph(Ui.drawable.ic_restart_alt) })
        DropdownMenuItem({ Text(stringResource(R.string.cover_use_these_places_every_cover)) }, { open = false; viewModel.keepPlaces() }, leadingIcon = { Glyph(Ui.drawable.ic_save) })
    }
}

/** The cover on the whole screen. Two fingers zoom, one finger moves a text. */
@Composable
private fun FullCover(state: CoverState, viewModel: CoverViewModel, onClose: () -> Unit) {
    val zoom = rememberZoom(6f)
    var moving by rememberSaveable { mutableStateOf(false) }
    val picture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(viewModel::setBackground) }
    FullScreen(true)
    EdgeColour(MaterialTheme.colorScheme.surfaceContainerHighest)
    BackHandler(onBack = onClose)
    val choices: @Composable () -> Unit = {
        Pill(stringResource(R.string.cover_close), false, icon = Ui.drawable.ic_fullscreen_exit, onClick = onClose)
        Pill(stringResource(R.string.cover_move_texts), moving, icon = Ui.drawable.ic_open_with) { moving = !moving }
        Pill(stringResource(R.string.cover_outlines), state.outlines, icon = Ui.drawable.ic_border_style) { viewModel.toggleOutlines() }
        Pill(stringResource(R.string.cover_undo), false, enabled = state.steps > 0, icon = Ui.drawable.ic_undo) { viewModel.undo() }
        Pill("${(zoom.scale * 100).toInt()} %", zoom.zoomed, icon = Ui.drawable.ic_zoom_out_map) { zoom.fit() }
        Pill(stringResource(R.string.cover_picture_cover_behind), state.background != null, icon = Ui.drawable.ic_image) { if (state.background == null) picture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else viewModel.setBackground(null) }
        if (state.background != null) Pill(stringResource(R.string.cover_print_picture_too), state.printBackground, icon = Ui.drawable.ic_print) { viewModel.setPrintBackground(!state.printBackground) }
    }
    val sheet: @Composable (Modifier) -> Unit = { m ->
        ZoomBox(zoom, m, oneFinger = !moving) {
            CoverCanvas(
                state.cover, viewModel.store.painter, Modifier.padding(14.dp), state.background, state.outlines, state.part, onChoose = viewModel::choose, onStart = viewModel::remember,
                onMove = if (moving) { i, dx, dy -> viewModel.restyle(i) { it.copy(left = (it.left + dx).coerceIn(-5f, 105f), top = (it.top + dy).coerceIn(-5f, 105f)) } } else null,
            )
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        if (isSideways()) {
            Row(Modifier.fillMaxSize().systemBarsPadding()) {
                sheet(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolRow { choices() }
                    TextTools(state, viewModel)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                ToolRow(Modifier.padding(vertical = 8.dp), side = 12.dp) { choices() }
                sheet(Modifier.weight(1f).fillMaxWidth())
                if (state.style != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextTools(state, viewModel)
                    }
                }
            }
        }
    }
}

/** How large the chosen text of the cover is, and how it stands. */
@Composable
private fun TextTools(state: CoverState, viewModel: CoverViewModel) {
    val style = state.style ?: return
    fun change(how: (CoverStyle) -> CoverStyle) {
        viewModel.remember()
        viewModel.restyle(state.part, how)
    }
    val name = CoverField.entries.getOrNull(state.part)?.label ?: stringResource(R.string.cover_free_text)
    Text(stringResource(R.string.cover_size_angle, name, style.size.toInt(), style.angle.toInt()), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    ToolRow {
        Pill(stringResource(R.string.cover_smaller), false, icon = Ui.drawable.ic_remove) { change { it.copy(size = (it.size - 1).coerceAtLeast(4f)) } }
        Pill(stringResource(R.string.cover_larger), false, icon = Ui.drawable.ic_add) { change { it.copy(size = (it.size + 1).coerceAtMost(200f)) } }
        Pill(stringResource(R.string.cover_turn), false, icon = Ui.drawable.ic_rotate_right) { change { it.copy(angle = (it.angle + 5f) % 360) } }
        Pill(stringResource(R.string.cover_bold), style.bold, icon = Ui.drawable.ic_format_bold) { change { it.copy(bold = !it.bold) } }
        Pill(stringResource(R.string.cover_frame), style.border, icon = Ui.drawable.ic_crop_square) { change { it.copy(border = !it.border) } }
    }
}

@Composable
internal fun ColumnScope.Gap() = Spacer(Modifier.height(4.dp))
