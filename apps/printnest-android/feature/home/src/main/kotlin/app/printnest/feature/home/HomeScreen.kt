package app.printnest.feature.home

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.Tag
import app.printnest.core.ui.TileGrid
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.halftone
import app.printnest.print.service.CableState
import app.printnest.render.FoundFile
import app.printnest.render.OpenFiles
import app.printnest.core.ui.R as Ui

/** Where Home can send the user. */
class HomeLinks(
    val document: (String) -> Unit, val addPrinter: () -> Unit, val printer: (String) -> Unit, val scan: () -> Unit, val web: () -> Unit,
    val tools: () -> Unit, val create: (String) -> Unit, val photos: () -> Unit, val files: () -> Unit, val usb: () -> Unit, val queue: () -> Unit, val settings: () -> Unit,
)

private class Maker(val id: String, val icon: Int, val title: String)

@Composable
fun HomeScreen(links: HomeLinks, padding: PaddingValues, viewModel: HomeViewModel = hiltViewModel()) {
    val printer by viewModel.printer.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val cable by viewModel.cableState.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val near by viewModel.near.collectAsStateWithLifecycle()
    val import by viewModel.opener.state.collectAsStateWithLifecycle()
    var writing by rememberSaveable { mutableStateOf(false) }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { viewModel.open(it) }
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.open(it) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    GoOn(import, viewModel.opener, links.document, links.photos)

    val tiles = listOf(
        TileSpec(Ui.drawable.ic_picture_as_pdf, stringResource(R.string.home_pdf), stringResource(R.string.home_newest_downloads_first)) { files.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) },
        TileSpec(Ui.drawable.ic_photo_library, stringResource(R.string.home_photos), stringResource(R.string.home_one_or_many_page)) { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        TileSpec(Ui.drawable.ic_folder_open, stringResource(R.string.home_files), stringResource(R.string.home_word_excel_slides_text), links.files),
        TileSpec(Ui.drawable.ic_document_scanner, stringResource(R.string.home_scan), stringResource(R.string.home_paper_clean_pdf)) { links.scan() },
        TileSpec(Ui.drawable.ic_language, stringResource(R.string.home_web_page), stringResource(R.string.home_print_any_site)) { links.web() },
        TileSpec(Ui.drawable.ic_merge, stringResource(R.string.home_pdf_tools), stringResource(R.string.home_join_split_stamp)) { links.tools() },
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        wide("top") { Header(links.settings) }
        wide("hero") { Hero(loaded, printer, status, cable, links, viewModel::allowCable) }
        if (active.isNotEmpty()) wide("active") { ActiveJob(active, links.queue) }
        // What was used or has arrived last comes first, because that is what most people print.
        if (recent.isNotEmpty() || near.found.isNotEmpty()) {
            wide("recent-title") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.home_recent_files), Modifier.weight(1f))
                    TextButton(links.files) { Text(stringResource(R.string.home_see_all)) }
                }
            }
            wide("recent") { RecentStrip(recent, near.found, viewModel, links.document) }
        }
        wide("print-title") { SectionTitle(stringResource(R.string.home_what_do_want_print)) }
        wide("tiles") { TileGrid(tiles) }
        wide("make-title") { SectionTitle(stringResource(R.string.home_make_something)) }
        wide("make") { Makers(links) { writing = true } }
    }

    if (writing) NoteDialog({ writing = false }) { text, size -> writing = false; viewModel.note(text, size) }
    ImportDialogs(import, viewModel.opener, viewModel::unlock)
}

/** Leaves for the preview or the photo page as soon as a file is ready. */
@Composable
internal fun GoOn(state: ImportState, opener: FileOpener, onDocument: (String) -> Unit, onPhotos: () -> Unit) {
    LaunchedEffect(state.ready, state.photos) {
        val ready = state.ready
        if (ready != null) {
            opener.dismiss()
            onDocument(ready)
        } else if (state.photos) {
            opener.dismiss()
            onPhotos()
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Header(onSettings: () -> Unit) {
    TabHeader("PrintNest") { IconButton(onClick = onSettings) { Glyph(Ui.drawable.ic_settings, label = stringResource(R.string.home_settings)) } }
}

/** The printer that is used now. A printer on the cable comes first, and says at once what it needs. */
@Composable
private fun Hero(loaded: Boolean, printer: Printer?, status: PrinterStatus?, cable: CableState, links: HomeLinks, onAllow: () -> Unit) {
    val extras = LocalExtras.current
    val plugged = cable !is CableState.Empty
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(extras.hero)
            .halftone(lerp(extras.hero, Inks.Cyan, 0.55f)).halftone(lerp(extras.hero, Inks.Magenta, 0.7f), fromRight = false, strength = 0.55f),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val title = when (cable) {
                        is CableState.NeedsPermission -> cable.name
                        is CableState.Connecting -> cable.name
                        is CableState.NotUnderstood -> cable.name
                        else -> if (!loaded) stringResource(R.string.home_hello) else printer?.displayName ?: stringResource(R.string.home_let_s_find_printer)
                    }
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = extras.onHero, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val soft = extras.onHero.copy(alpha = 0.86f)
                    when (cable) {
                        is CableState.NeedsPermission -> Text(stringResource(R.string.home_printer_usb_cable_allow_once), color = soft, style = MaterialTheme.typography.bodyMedium)
                        is CableState.Connecting -> Text(stringResource(R.string.home_getting_printer_ready), color = soft, style = MaterialTheme.typography.bodyMedium)
                        is CableState.NotUnderstood -> Text(stringResource(R.string.home_usb_cable_but_printnest_does), color = soft, style = MaterialTheme.typography.bodyMedium)
                        else -> if (printer != null) StatusTag(status, cable is CableState.Ready) else if (loaded) Text(stringResource(R.string.home_usb_cable_wi_fi_bluetooth), color = soft, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Illustration(if (loaded && printer == null && !plugged) Art.SEARCHING else Art.PRINTING, Modifier.widthIn(max = 230.dp).weight(0.62f, fill = false).semantics { })
            }
            HeroButtons(loaded, printer, cable, links, onAllow)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroButtons(loaded: Boolean, printer: Printer?, cable: CableState, links: HomeLinks, onAllow: () -> Unit) {
    val yellow = ButtonDefaults.buttonColors(containerColor = Inks.Yellow, contentColor = Inks.Key)
    val quiet = ButtonDefaults.outlinedButtonColors(contentColor = LocalExtras.current.onHero)
    val tall = Modifier.heightIn(min = 52.dp)
    val style = MaterialTheme.typography.titleMedium
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            cable is CableState.NeedsPermission -> Button(onAllow, tall, colors = yellow) { Text(stringResource(R.string.home_allow_connect), style = style) }
            cable is CableState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = Inks.Yellow)
            cable is CableState.NotUnderstood -> Button(links.addPrinter, tall, colors = yellow) { Text(stringResource(R.string.home_set_up), style = style) }
            printer == null -> {
                Button(links.addPrinter, tall, enabled = loaded, colors = yellow) { Text(stringResource(R.string.home_add_printer), style = style) }
                OutlinedButton(links.usb, tall, colors = quiet) { Text(stringResource(R.string.home_usb_cable), style = style) }
            }
            else -> {
                Button({ links.printer(printer.id) }, tall, colors = yellow) { Text(stringResource(R.string.home_details), style = style) }
                if (cable is CableState.Empty) OutlinedButton(links.usb, tall, colors = quiet) { Text(stringResource(R.string.home_usb_cable), style = style) }
            }
        }
    }
}

@Composable
private fun StatusTag(status: PrinterStatus?, onCable: Boolean) {
    val extras = LocalExtras.current
    val (text, dot) = when {
        status == null -> stringResource(R.string.home_checking) to Color.White
        status.alerts.any { it.blocking } -> status.label to Inks.Yellow
        onCable && status.state == PrinterState.READY -> stringResource(R.string.home_ready_usb_cable) to Inks.Green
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
private fun Makers(links: HomeLinks, onNote: () -> Unit) {
    val makers = listOf(
        Maker(PHOTO_PAGE, Ui.drawable.ic_auto_awesome_mosaic, stringResource(R.string.home_photo_page)), Maker("passport", Ui.drawable.ic_id_card, stringResource(R.string.home_passport_photos)), Maker("idcard", Ui.drawable.ic_badge, stringResource(R.string.home_id_card_copy)), Maker(NOTE, Ui.drawable.ic_edit_note, stringResource(R.string.home_write_note)),
        Maker("cards", Ui.drawable.ic_contacts, stringResource(R.string.home_business_cards)), Maker("calendar", Ui.drawable.ic_calendar_month, stringResource(R.string.home_calendar)), Maker("labels", Ui.drawable.ic_qr_code_2, stringResource(R.string.home_labels_codes)),
        Maker("postcard", Ui.drawable.ic_mail, stringResource(R.string.home_postcard)), Maker("paper", Ui.drawable.ic_menu_book, stringResource(R.string.home_lined_paper)), Maker("banner", Ui.drawable.ic_campaign, stringResource(R.string.home_banner)), Maker("contacts", Ui.drawable.ic_call, stringResource(R.string.home_contact_list)),
    )
    val tiles = LocalExtras.current.tiles
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(makers, key = { it.id }) { m ->
            val (container, content) = tiles[(makers.indexOf(m) + 3) % tiles.size]
            Column(
                Modifier.width(112.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Button) { if (m.id == PHOTO_PAGE) links.photos() else if (m.id == NOTE) onNote() else links.create(m.id) }.padding(12.dp).heightIn(min = 110.dp),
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

/** The newest things first, whether they were opened before or have just arrived in a connected folder. */
@Composable
private fun RecentStrip(recent: List<RecentEntity>, found: List<FoundFile>, viewModel: HomeViewModel, onOpen: (String) -> Unit) {
    val cards = (recent.map { it.openedAt to it } + found.map { it.modified to it }).sortedByDescending { it.first }.take(MAX_CARDS).map { it.second }
    fun keyOf(card: Any): String = if (card is RecentEntity) card.documentId else (card as FoundFile).uri.toString()
    // The list keeps its place when something is added at the front. A file that has just arrived would then wait out of sight.
    val row = rememberLazyListState()
    LaunchedEffect(cards.firstOrNull()?.let(::keyOf)) { row.requestScrollToItem(0) }
    LazyRow(state = row, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(cards, key = ::keyOf) { card ->
            when (card) {
                is RecentEntity -> FileCard(card.title, lookOf(card.kind), viewModel.pictureOf(card)) { onOpen(card.documentId) }
                is FoundFile -> FileCard(card.name, lookOf(card.kind), pictureOf(card)) { viewModel.open(listOf(card.uri)) }
            }
        }
    }
}

@Composable
private fun FileCard(title: String, icon: Int, picture: Bitmap?, onClick: () -> Unit) = Column(
    Modifier.width(112.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).clickable(role = Role.Button, onClick = onClick).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Thumb(icon, picture, Modifier.fillMaxWidth().height(96.dp))
    Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
}

private const val MAX_PHOTOS = 60
private const val MAX_CARDS = 14
private const val PHOTO_PAGE = "photo-page"
private const val NOTE = "note"
