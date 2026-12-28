package app.printnest.feature.home

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.data.RecentEntity
import app.printnest.core.design.Guide
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.start
import app.printnest.core.ui.Badge
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.QuickGrid
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.Tag
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.halftone
import app.printnest.core.ui.rememberPermit
import app.printnest.print.service.CableState
import app.printnest.print.service.RunState
import app.printnest.render.FileKind
import app.printnest.render.FoundFile
import app.printnest.render.OpenFiles
import app.printnest.core.ui.R as Ui

/** Where Home can send the user. */
class HomeLinks(
    val document: (String) -> Unit, val addPrinter: () -> Unit, val printer: (String) -> Unit, val scan: () -> Unit, val web: () -> Unit,
    val tools: () -> Unit, val run: () -> Unit, val cover: () -> Unit, val create: (String) -> Unit, val photos: () -> Unit, val files: () -> Unit, val pdfs: () -> Unit, val usb: () -> Unit, val queue: () -> Unit, val settings: () -> Unit,
    val magnifier: () -> Unit, val campus: () -> Unit, val widgets: () -> Unit,
    /** Pages that have no place in the bar at the bottom. */
    val others: List<TileSpec> = emptyList(),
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
    val asking by viewModel.askForFiles.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val run by viewModel.run.collectAsStateWithLifecycle()
    var writing by rememberSaveable { mutableStateOf(false) }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { viewModel.open(it) }
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.open(it) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    GoOn(import, viewModel.opener, links.document, links.photos)

    val quick = listOf(
        TileSpec(Ui.drawable.ic_picture_as_pdf, stringResource(R.string.home_pdf), "") { if (near.all) links.pdfs() else files.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) },
        TileSpec(Ui.drawable.ic_photo_library, stringResource(R.string.home_photos), "") { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        TileSpec(Ui.drawable.ic_folder_open, stringResource(R.string.home_files), "", links.files),
        TileSpec(Ui.drawable.ic_document_scanner, stringResource(R.string.home_scan), "") { links.scan() },
        TileSpec(Ui.drawable.ic_policy, stringResource(R.string.home_policy_cover), "", links.cover),
        TileSpec(Ui.drawable.ic_auto_awesome_mosaic, stringResource(R.string.home_photo_page), "", links.photos),
        TileSpec(Ui.drawable.ic_merge, stringResource(R.string.home_pdf_tools), "") { links.tools() },
        TileSpec(Ui.drawable.ic_language, stringResource(R.string.home_web_page), "") { links.web() },
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(156.dp), modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        wide("top") { Header(links) }
        wide("hero") { Hero(loaded, printer, status, cable, links, viewModel) }
        if (problem != null) wide("problem") { ProblemCard(viewModel) }
        val going = run?.takeIf { !it.finished }
        if (going != null) wide("run") { RunCard(going, links) } else if (active.isNotEmpty()) wide("active") { ActiveJob(active, links.queue) }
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
        wide("quick") { QuickGrid(quick) }
        if (asking) wide("files") { AskForFiles(viewModel) }
        wide("make-title") { SectionTitle(stringResource(R.string.home_make_something)) }
        wide("make") { Makers(links) { writing = true } }
        wide("more-title") { SectionTitle(stringResource(R.string.home_more)) }
        wide("more") {
            QuickGrid(
                listOf(
                    TileSpec(Ui.drawable.ic_zoom_in, stringResource(R.string.home_magnifier), "", links.magnifier), TileSpec(Ui.drawable.ic_school, stringResource(R.string.home_campus_print), "", links.campus),
                    TileSpec(Ui.drawable.ic_widgets, stringResource(R.string.home_widgets), "", links.widgets), TileSpec(Ui.drawable.ic_photo_frame, stringResource(R.string.home_my_designs), "") { links.create("mine") },
                ) + links.others,
            )
        }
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
private fun Header(links: HomeLinks) {
    TabHeader("PrintNest") {
        IconButton(links.magnifier) { Glyph(Ui.drawable.ic_zoom_in, label = stringResource(R.string.home_magnifier)) }
        IconButton(links.settings) { Glyph(Ui.drawable.ic_settings, label = stringResource(R.string.home_settings)) }
    }
}

private enum class Lamp { GREEN, RED, WAITING }

/** The printer that is used now, with a lamp that can be read from across the room: green is ready, red is not. */
@Composable
private fun Hero(loaded: Boolean, printer: Printer?, status: PrinterStatus?, cable: CableState, links: HomeLinks, viewModel: HomeViewModel) {
    val extras = LocalExtras.current
    val byCable = printer?.endpoint?.type == ConnectionType.USB || printer?.endpoint?.type == ConnectionType.USB_IPP
    val lamp = when {
        cable is CableState.Connecting || !loaded -> Lamp.WAITING
        cable is CableState.NeedsPermission || cable is CableState.NotUnderstood || printer == null || byCable && cable is CableState.Off -> Lamp.RED
        status == null -> Lamp.WAITING
        status.alerts.any { it.blocking } || status.state == PrinterState.OFFLINE || status.state == PrinterState.STOPPED -> Lamp.RED
        else -> Lamp.GREEN
    }
    val name = when (cable) {
        is CableState.NeedsPermission -> cable.name
        is CableState.Connecting -> cable.name
        is CableState.NotUnderstood -> cable.name
        else -> printer?.displayName ?: if (loaded) stringResource(R.string.home_no_printer_yet) else ""
    }
    val words = when {
        !loaded -> ""
        cable is CableState.NeedsPermission -> stringResource(R.string.home_cable_allow_once)
        cable is CableState.Connecting -> stringResource(R.string.home_getting_printer_ready)
        cable is CableState.NotUnderstood -> stringResource(R.string.home_printnest_does_not_know_its)
        printer == null -> stringResource(R.string.home_connect_by_usb_cable_wi)
        byCable && cable is CableState.Off -> stringResource(R.string.home_cable_printing_switched_off_below)
        status == null -> stringResource(R.string.home_checking)
        status.alerts.any { it.blocking } -> status.label
        lamp == Lamp.RED && byCable -> stringResource(R.string.home_plug_cable_switch_printer_otg)
        lamp == Lamp.RED -> stringResource(R.string.home_switch_check_connection)
        byCable -> stringResource(R.string.home_usb_cable)
        else -> stringResource(R.string.home_network)
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(extras.hero).halftone(lerp(extras.hero, Inks.Cyan, 0.5f)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // A printer that is known opens from here. A button of its own would push the newest files out of sight.
        val known = printer?.takeIf { loaded && cable !is CableState.NeedsPermission && cable !is CableState.Connecting && cable !is CableState.NotUnderstood }
        Row(
            if (known == null) Modifier else Modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button) { links.printer(known.id) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BigLamp(lamp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Always one line, so that nothing below it jumps when the printer has answered.
                val large = MaterialTheme.typography.displaySmall
                BasicText(
                    when (lamp) { Lamp.GREEN -> stringResource(R.string.home_ready); Lamp.RED -> stringResource(R.string.home_not_ready); Lamp.WAITING -> stringResource(R.string.home_one_moment) }, style = large.copy(color = extras.onHero), maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = large.fontSize, stepSize = 1.sp),
                )
                if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.titleMedium, color = extras.onHero, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (words.isNotEmpty()) Text(words, style = MaterialTheme.typography.bodyMedium, color = extras.onHero.copy(alpha = 0.86f))
            }
            if (known != null) Glyph(Ui.drawable.ic_chevron_right, tint = extras.onHero, label = stringResource(R.string.home_printer_details))
        }
        if (known == null) HeroButtons(loaded, cable, links) { viewModel.allowCable() }
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(extras.heroSoft).padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val on = cable !is CableState.Off
            Glyph(if (on) Ui.drawable.ic_usb else Ui.drawable.ic_usb_off, tint = extras.onHero)
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = links.usb).padding(horizontal = 6.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.home_usb_cable_otg), style = MaterialTheme.typography.titleSmall, color = extras.onHero)
                Text(if (on) stringResource(R.string.home_tap_help) else stringResource(R.string.home_off), style = MaterialTheme.typography.bodySmall, color = extras.onHero.copy(alpha = 0.8f))
            }
            val label = stringResource(R.string.home_usb_cable_otg)
            Switch(on, viewModel::switchCable, Modifier.semantics { contentDescription = label }, colors = SwitchDefaults.colors(checkedTrackColor = Inks.Green, checkedThumbColor = Color.White))
        }
    }
}

@Composable
private fun BigLamp(lamp: Lamp) {
    val color = when (lamp) { Lamp.GREEN -> Inks.Green; Lamp.RED -> Color(0xFFE5383B); Lamp.WAITING -> Inks.Yellow }
    val glow = rememberInfiniteTransition(label = "lamp").animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "glow")
    Box(Modifier.size(96.dp).drawBehind { drawCircle(Brush.radialGradient(listOf(color.copy(alpha = glow.value), Color.Transparent))) }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(70.dp).clip(CircleShape).background(Brush.radialGradient(listOf(lerp(color, Color.White, 0.35f), color))).border(4.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(when (lamp) { Lamp.GREEN -> Ui.drawable.ic_check; Lamp.RED -> Ui.drawable.ic_close; Lamp.WAITING -> Ui.drawable.ic_timer }, size = 42.dp, tint = if (lamp == Lamp.WAITING) Inks.Key else Color.White)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroButtons(loaded: Boolean, cable: CableState, links: HomeLinks, onAllow: () -> Unit) {
    val yellow = ButtonDefaults.buttonColors(containerColor = Inks.Yellow, contentColor = Inks.Key)
    val tall = Modifier.heightIn(min = 48.dp)
    val style = MaterialTheme.typography.titleMedium
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            cable is CableState.NeedsPermission -> Button(onAllow, tall, colors = yellow) { Text(stringResource(R.string.home_allow_connect), style = style) }
            cable is CableState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = Inks.Yellow)
            cable is CableState.NotUnderstood -> Button(links.addPrinter, tall, colors = yellow) { Text(stringResource(R.string.home_set_up), style = style) }
            loaded -> Button(links.addPrinter, tall, colors = yellow) { Text(stringResource(R.string.home_add_printer), style = style) }
        }
    }
}

/** Asks once whether the newest files of the phone may be listed. The answer can be changed on the page with the files. */
@Composable
private fun AskForFiles(viewModel: HomeViewModel) {
    val context = LocalContext.current
    val permit = rememberPermit(listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)) { viewModel.answeredFiles() }
    Panel(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GuideArt(Guide.FILES, Modifier.size(136.dp, 85.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.home_show_new_pdfs_here_by), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.home_files_stay_safe_phone_nothing), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({
                val page = viewModel.fileSettings()
                if (page == null) permit.ask() else {
                    viewModel.answeredFiles()
                    context.start(page)
                }
            }) { Text(stringResource(R.string.home_yes_show_them)) }
            TextButton(viewModel::answeredFiles) { Text(stringResource(R.string.home_no_thanks)) }
        }
    }
}

/** A cover that waits, papers that are being printed, or what keeps them from it. */
@Composable
private fun RunCard(run: RunState, links: HomeLinks) {
    val cover = run.nextCover != null
    val trouble = run.failed ?: run.going?.takeIf { it.state == JobState.NEEDS_ATTENTION }
    val (container, ink) = when {
        trouble != null -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        cover -> Inks.Yellow to Inks.Key
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Panel(onClick = links.run, container = container, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GuideArt(if (cover) Guide.COVER else Guide.PRINT, Modifier.size(120.dp, 75.dp), moving = trouble == null)
            Column(Modifier.weight(1f)) {
                Text(if (trouble != null) trouble.errorTitle.ifBlank { stringResource(R.string.home_printer_needs) } else if (cover) stringResource(R.string.home_cover_next) else stringResource(R.string.home_printing), style = MaterialTheme.typography.titleLarge, color = ink)
                Text(run.run.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink)
            }
        }
    }
}

@Composable
private fun ProblemCard(viewModel: HomeViewModel) {
    val context = LocalContext.current
    Panel(padding = 14.dp) {
        Text(stringResource(R.string.home_printnest_closed_by_itself_last), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.home_short_technical_note_was_kept), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ viewModel.shareProblem()?.let(context::start) }) { Text(stringResource(R.string.home_send_note)) }
            TextButton(viewModel::forgetProblem) { Text(stringResource(R.string.home_delete)) }
        }
    }
}

@Composable
private fun Makers(links: HomeLinks, onNote: () -> Unit) {
    val makers = listOf(
        Maker("passport", Ui.drawable.ic_id_card, stringResource(R.string.home_passport_photos)), Maker("idcard", Ui.drawable.ic_badge, stringResource(R.string.home_card_copies)), Maker("memorial", Ui.drawable.ic_local_florist, stringResource(R.string.home_funeral_cards)),
        Maker("calendar", Ui.drawable.ic_calendar_month, stringResource(R.string.home_calendar)), Maker("post", Ui.drawable.ic_mail, stringResource(R.string.home_addresses)), Maker(NOTE, Ui.drawable.ic_edit_note, stringResource(R.string.home_write_note)), Maker("cards", Ui.drawable.ic_contacts, stringResource(R.string.home_business_cards)),
        Maker("labels", Ui.drawable.ic_qr_code_2, stringResource(R.string.home_labels_codes)), Maker("postcard", Ui.drawable.ic_photo_prints, stringResource(R.string.home_postcard)), Maker("paper", Ui.drawable.ic_menu_book, stringResource(R.string.home_lined_paper)), Maker("banner", Ui.drawable.ic_campaign, stringResource(R.string.home_banner)),
        Maker("contacts", Ui.drawable.ic_call, stringResource(R.string.home_contact_list)), Maker("mine", Ui.drawable.ic_grid_view, stringResource(R.string.home_my_designs)),
    )
    val tiles = LocalExtras.current.tiles
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(makers, key = { it.id }) { m ->
            val (container, content) = tiles[(makers.indexOf(m) + 3) % tiles.size]
            Column(
                Modifier.width(112.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Button) { if (m.id == NOTE) onNote() else links.create(m.id) }.padding(12.dp).heightIn(min = 110.dp),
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
    val job = jobs.firstOrNull() ?: return
    Panel(onClick = onClick, container = MaterialTheme.colorScheme.secondaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(job.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (job.errorTitle.isNotBlank()) job.errorTitle else stringResource(R.string.home_text, job.state.label, job.printerName), style = MaterialTheme.typography.bodyMedium)
            }
            if (jobs.size > 1) Tag(stringResource(R.string.home_more_2, jobs.size - 1), MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.onSecondary)
        }
        if (job.sheetsTotal > 0) LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
    }
}

/** The newest things first, whether they were opened before or have just arrived in a connected folder. */
@Composable
private fun RecentStrip(recent: List<RecentEntity>, found: List<FoundFile>, viewModel: HomeViewModel, onOpen: (String) -> Unit) {
    // Photos arrive by the dozen, and must not push the papers out of sight. What was opened since it came is there already.
    val (pictures, papers) = found.filter { f -> recent.none { it.title == f.name && it.openedAt >= f.modified } }.partition { it.kind == FileKind.IMAGE }
    val cards = (recent.map { it.openedAt to it } + (papers.take(MAX_CARDS) + pictures.take(MAX_PICTURES)).map { it.modified to it }).sortedByDescending { it.first }.take(MAX_CARDS).map { it.second }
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
    Thumb(icon, picture, Modifier.fillMaxWidth().height(84.dp))
    Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
}

private const val MAX_PHOTOS = 60
private const val MAX_CARDS = 20
private const val MAX_PICTURES = 5
private const val NOTE = "note"
