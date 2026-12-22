package app.printnest.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintJob
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.ui.Art
import app.printnest.core.ui.Badge
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.Tag
import app.printnest.core.ui.halftone
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

/** Where Home can send the user. */
class HomeLinks(
    val document: (String) -> Unit, val addPrinter: () -> Unit, val printer: (String) -> Unit, val scan: () -> Unit, val web: () -> Unit,
    val tools: () -> Unit, val create: (String) -> Unit, val queue: () -> Unit, val settings: () -> Unit,
)

private class Tile(val icon: Int, val title: String, val subtitle: String, val onClick: () -> Unit)
private class Maker(val id: String, val icon: Int, val title: String)

@Composable
fun HomeScreen(links: HomeLinks, padding: PaddingValues, viewModel: HomeViewModel = hiltViewModel()) {
    val printer by viewModel.printer.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val import by viewModel.import.collectAsStateWithLifecycle()
    var writing by rememberSaveable { mutableStateOf(false) }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { viewModel.open(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.open(it) }

    LaunchedEffect(import.ready) {
        import.ready?.let {
            viewModel.dismiss()
            links.document(it)
        }
    }

    val tiles = listOf(
        Tile(Ui.drawable.ic_photo_library, stringResource(R.string.home_photos), stringResource(R.string.home_one_or_many_any_size)) { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        Tile(Ui.drawable.ic_folder_open, stringResource(R.string.home_files), stringResource(R.string.home_pdf_word_excel_slides)) { files.launch(OPENABLE) },
        Tile(Ui.drawable.ic_document_scanner, stringResource(R.string.home_scan), stringResource(R.string.home_paper_clean_pdf)) { links.scan() },
        Tile(Ui.drawable.ic_language, stringResource(R.string.home_web_page), stringResource(R.string.home_print_any_site)) { links.web() },
        Tile(Ui.drawable.ic_picture_as_pdf, stringResource(R.string.home_pdf_tools), stringResource(R.string.home_join_split_stamp)) { links.tools() },
        Tile(Ui.drawable.ic_edit_note, stringResource(R.string.home_write_note), stringResource(R.string.home_type_print)) { writing = true },
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        wide("top") { Header(links.settings) }
        wide("hero") { Hero(loaded, printer, status, links) }
        if (active.isNotEmpty()) wide("active") { ActiveJob(active, links.queue) }
        wide("print-title") { SectionTitle(stringResource(R.string.home_what_do_want_print)) }
        items(tiles.withIndex().toList(), key = { it.value.title }) { (index, tile) -> TileCard(tile, index) }
        wide("make-title") { SectionTitle(stringResource(R.string.home_make_something)) }
        wide("make") { Makers(links.create) }
        if (recent.isNotEmpty()) {
            wide("recent-title") { SectionTitle(stringResource(R.string.home_recent)) }
            items(recent, key = { "r" + it.documentId }, span = { GridItemSpan(maxLineSpan) }) { r -> RecentRow(r, { links.document(r.documentId) }, { viewModel.forget(r.documentId) }) }
        }
    }

    if (writing) NoteDialog({ writing = false }) { text, size -> writing = false; viewModel.note(text, size) }
    ImportDialogs(import, viewModel)
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("PrintNest", Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        IconButton(onClick = onSettings) { Glyph(Ui.drawable.ic_settings, label = stringResource(R.string.home_settings)) }
    }
}

@Composable
private fun Hero(loaded: Boolean, printer: Printer?, status: PrinterStatus?, links: HomeLinks) {
    val extras = LocalExtras.current
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(extras.hero)
            .halftone(lerp(extras.hero, Inks.Cyan, 0.55f)).halftone(lerp(extras.hero, Inks.Magenta, 0.7f), fromRight = false, strength = 0.55f),
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val title = when {
                        !loaded -> stringResource(R.string.home_hello)
                        printer == null -> stringResource(R.string.home_let_s_find_printer)
                        else -> printer.displayName
                    }
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = extras.onHero, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (printer != null) StatusTag(status) else if (loaded) Text(stringResource(R.string.home_wi_fi_bluetooth_usb_or), color = extras.onHero.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                }
                Illustration(if (loaded && printer == null) Art.SEARCHING else Art.PRINTING, Modifier.widthIn(max = 230.dp).weight(1f, fill = false).semantics { })
            }
            Spacer(Modifier.height(14.dp))
            val yellow = ButtonDefaults.buttonColors(containerColor = Inks.Yellow, contentColor = Inks.Key)
            if (printer == null) {
                Button(links.addPrinter, Modifier.heightIn(min = 52.dp), enabled = loaded, colors = yellow) { Text(stringResource(R.string.home_add_printer), style = MaterialTheme.typography.titleMedium) }
            } else {
                Button({ links.printer(printer.id) }, Modifier.heightIn(min = 52.dp), colors = yellow) { Text(stringResource(R.string.home_printer_details), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun StatusTag(status: PrinterStatus?) {
    val extras = LocalExtras.current
    val (text, dot) = when {
        status == null -> stringResource(R.string.home_checking) to Color.White
        status.alerts.any { it.blocking } -> status.label to Inks.Yellow
        status.state == PrinterState.READY -> status.label to Inks.Green
        status.state == PrinterState.OFFLINE -> status.label to Inks.Magenta
        else -> status.label to Inks.Cyan
    }
    Row(Modifier.clip(MaterialTheme.shapes.large).background(extras.heroSoft).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(text, color = extras.onHero, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TileCard(tile: Tile, index: Int) {
    val (container, content) = LocalExtras.current.tiles.let { it[index % it.size] }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(container).halftone(lerp(container, content, 0.13f), spacing = androidx.compose.ui.unit.Dp(11f))
            .clickable(role = Role.Button, onClick = tile.onClick).padding(16.dp).heightIn(min = 104.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Badge(tile.icon, content, container, size = 46.dp)
        Spacer(Modifier.height(12.dp))
        Column {
            Text(tile.title, style = MaterialTheme.typography.titleLarge, color = content)
            Text(tile.subtitle, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.86f))
        }
    }
}

@Composable
private fun Makers(onCreate: (String) -> Unit) {
    val makers = listOf(
        Maker("passport", Ui.drawable.ic_id_card, stringResource(R.string.home_passport_photos)), Maker("idcard", Ui.drawable.ic_badge, stringResource(R.string.home_id_card_copy)), Maker("collage", Ui.drawable.ic_dashboard, stringResource(R.string.home_collage)),
        Maker("cards", Ui.drawable.ic_contacts, stringResource(R.string.home_business_cards)), Maker("calendar", Ui.drawable.ic_calendar_month, stringResource(R.string.home_calendar)), Maker("labels", Ui.drawable.ic_qr_code_2, stringResource(R.string.home_labels_codes)),
        Maker("postcard", Ui.drawable.ic_mail, stringResource(R.string.home_postcard)), Maker("paper", Ui.drawable.ic_menu_book, stringResource(R.string.home_lined_paper)), Maker("banner", Ui.drawable.ic_campaign, stringResource(R.string.home_banner)), Maker("contacts", Ui.drawable.ic_call, stringResource(R.string.home_contact_list)),
    )
    val tiles = LocalExtras.current.tiles
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(makers, key = { it.id }) { m ->
            val (container, content) = tiles[(makers.indexOf(m) + 3) % tiles.size]
            Column(
                Modifier.width(112.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).clickable(role = Role.Button) { onCreate(m.id) }.padding(12.dp).heightIn(min = 110.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Badge(m.icon, container, content, size = 52.dp)
                Text(m.title, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ActiveJob(jobs: List<PrintJob>, onClick: () -> Unit) {
    val job = jobs.first()
    Panel(onClick = onClick, container = MaterialTheme.colorScheme.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (job.errorTitle.isNotBlank()) job.errorTitle else stringResource(R.string.home_text, job.state.label, job.printerName), style = MaterialTheme.typography.bodyMedium)
            }
            if (jobs.size > 1) Tag(stringResource(R.string.home_more, jobs.size - 1), MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
        }
        if (job.sheetsTotal > 0) LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun RecentRow(r: RecentEntity, onOpen: () -> Unit, onForget: () -> Unit) {
    val tiles = LocalExtras.current.tiles
    val (icon, tone) = when (r.kind) {
        "PHOTO" -> Ui.drawable.ic_image to tiles[0]
        "SCAN" -> Ui.drawable.ic_document_scanner to tiles[2]
        "WEB" -> Ui.drawable.ic_language to tiles[3]
        "CREATED" -> Ui.drawable.ic_format_paint to tiles[4]
        "OFFICE" -> Ui.drawable.ic_article to tiles[5]
        else -> Ui.drawable.ic_description to tiles[1]
    }
    Panel(onClick = onOpen, padding = 10.dp) {
        Line(
            r.title, subtitle = if (r.pages == 1) stringResource(R.string.home_1_page) else stringResource(R.string.home_pages, r.pages), leading = { Badge(icon, tone.first, tone.second, size = 44.dp) },
            trailing = { IconButton(onForget) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.home_remove_from_list, r.title)) } },
        )
    }
}

@Composable
private fun NoteDialog(onDismiss: () -> Unit, onDone: (String, Float) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableFloatStateOf(14f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_write_note)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp), placeholder = { Text(stringResource(R.string.home_any_language_works)) }, shape = MaterialTheme.shapes.medium)
                Text(stringResource(R.string.home_letter_size_points, size.roundToInt()))
                Slider(size, { size = it }, valueRange = 8f..48f)
            }
        },
        confirmButton = { Button({ onDone(text, size) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.home_preview)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.home_cancel)) } },
    )
}

@Composable
private fun ImportDialogs(state: ImportState, viewModel: HomeViewModel) {
    val context = LocalContext.current
    when {
        state.busy -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.home_getting_pages_ready)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.home_everything_happens_phone_large_files))
                }
            },
            confirmButton = { TextButton(viewModel::dismiss) { Text(stringResource(R.string.home_cancel)) } },
        )
        state.locked != null -> PasswordDialog(state.locked.title, state.wrongPassword, viewModel::unlock, viewModel::dismiss)
        state.handOff != null -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            title = { Text(stringResource(R.string.home_open_file_its_own_app)) },
            text = {
                Text(
                    if (state.noAppFound) {
                        stringResource(R.string.home_no_app_phone_open_install, state.handOff.name)
                    } else {
                        stringResource(R.string.home_uses_older_office_format_open, state.handOff.name)
                    },
                )
            },
            confirmButton = { if (!state.noAppFound) Button({ viewModel.openElsewhere(context) }) { Text(stringResource(R.string.home_open_file)) } },
            dismissButton = { TextButton(viewModel::dismiss) { Text(stringResource(R.string.home_close)) } },
        )
        state.error != null -> AlertDialog(
            onDismissRequest = viewModel::dismiss,
            icon = { Glyph(Ui.drawable.ic_error) },
            title = { Text(state.error.title) },
            text = { Text("${state.error.message}\n\n${state.error.nextStep}") },
            confirmButton = { Button(viewModel::dismiss) { Text(stringResource(R.string.home_ok)) } },
        )
    }
}

@Composable
private fun PasswordDialog(title: String, wrong: Boolean, onUnlock: (String) -> Unit, onDismiss: () -> Unit) {
    // Kept in memory only, never saved.
    var password by androidx.compose.runtime.remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Glyph(Ui.drawable.ic_lock) },
        title = { Text(stringResource(R.string.home_pdf_locked)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.home_enter_password_used_phone_only, title))
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.home_password)) }, singleLine = true, isError = wrong, shape = MaterialTheme.shapes.medium,
                    supportingText = if (wrong) ({ Text(stringResource(R.string.home_password_did_not_work_check)) }) else null,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = { Button({ onUnlock(password) }, enabled = password.isNotEmpty()) { Text(stringResource(R.string.home_unlock)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.home_cancel)) } },
    )
}

private const val MAX_PHOTOS = 60
private val OPENABLE = arrayOf(
    "application/pdf", "image/*", "text/*", "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint", "application/rtf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/json", "application/xml", "application/octet-stream",
)
