package app.printnest.feature.hub

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.camera.PictureSheet
import app.printnest.core.design.Guide
import app.printnest.core.hub.Client
import app.printnest.core.hub.Paper
import app.printnest.core.hub.PaperKind
import app.printnest.core.hub.Reminders
import app.printnest.core.hub.Stage
import app.printnest.core.hub.Task
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.LayoutSheet
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.rememberPermit
import app.printnest.hub.data.HubState
import app.printnest.hub.data.newId
import app.printnest.render.OpenFiles
import app.printnest.core.ui.Line as Entry
import app.printnest.core.ui.R as Ui

/** One folder: the person, the policies, the papers, and what is to be done. */
@Composable
fun ClientScreen(links: HubLinks, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    val state = hub
    val client = state?.client(viewModel.id)
    var editing by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var face by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf<PaperKind?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var laying by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Task?>(null) }
    val ticked = remember { mutableStateListOf<String>() }
    val pdfs = rememberLauncherForActivityResult(OpenFiles()) { if (it.isNotEmpty()) viewModel.addPolicies(it) { made -> links.go("policy/$made") } }
    GoOn(viewModel, work, links.document, links.design)
    Scaffold(
        topBar = {
            TopBar(client?.name.orEmpty(), links.back) {
                IconButton({ editing = true }) { Glyph(Ui.drawable.ic_edit, label = stringResource(R.string.hub_change_details)) }
                IconButton({ leaving = true }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.hub_delete_client)) }
            }
        },
        bottomBar = { if (ticked.isNotEmpty() && client != null && state != null) Ticked(state, client, ticked, viewModel) { laying = true } },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        if (state == null || client == null) {
            Box(Modifier.fillMaxSize().padding(inside), contentAlignment = Alignment.Center) { if (state == null) CircularProgressIndicator() else Text(stringResource(R.string.hub_client_was_deleted)) }
            return@Scaffold
        }
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.fillMaxSize().padding(inside), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (work.busy) wide("busy") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            wide("head") { Person(client, viewModel) { face = true } }
            policies(state, client, links) { pdfs.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) }
            papers(state, client, viewModel, ticked, links) { choosing = true }
            wide("jobs-title") { Head(stringResource(R.string.hub_do), stringResource(R.string.hub_add)) { job = Task(newId(), "", client = client.id) } }
            Reminders.open(state.tasks.filter { it.client == client.id }).forEach { t -> wide("job ${t.id}") { JobRow(t, state, viewModel) { job = t } } }
            if (client.note.isNotBlank()) wide("note") { Panel(padding = 14.dp) { Text(client.note) } }
        }
        if (editing) ClientSheet(client, viewModel, { editing = false })
        if (leaving) AskFirst(stringResource(R.string.hub_delete, client.name), stringResource(R.string.hub_photo_all_papers_folder_deleted), stringResource(R.string.hub_delete_2), { leaving = false }) { viewModel.removeClient(client); links.back() }
        if (face) FaceSheet(client, viewModel) { face = false }
        if (choosing) KindSheet({ choosing = false }) { choosing = false; kind = it }
        kind?.let { k -> PictureSheet(k.label, viewModel.supplies.filter { !it.searchable }, { kind = null }) { kind = null; viewModel.addPapers(client, k, it) } }
        if (laying) LayoutSheet(ticked.size, { laying = false }) { choice -> laying = false; viewModel.layout(client, state.papers.filter { it.id in ticked }, choice); ticked.clear() }
        job?.let { JobSheet(it, state, viewModel) { job = null } }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** The photo, the address, and the ways to reach the person. */
@Composable
private fun Person(client: Client, viewModel: HubViewModel, onFace: () -> Unit) = Panel(padding = 16.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.hub_change_photo), onClick = onFace)) {
            Face(client, client.name, viewModel.files, 104.dp)
            Box(Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_photo_camera, size = 20.dp, tint = MaterialTheme.colorScheme.onPrimary, label = stringResource(R.string.hub_change_photo)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(client.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val address = listOf(client.house, client.place, client.pin).filter { it.isNotBlank() }.joinToString(", ")
            if (address.isNotEmpty()) Text(address, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            client.birth?.let { Text(stringResource(R.string.hub_born_2, it.words()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    client.phones.forEach { number ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(number, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({ viewModel.call(number) }) { Glyph(Ui.drawable.ic_call, tint = MaterialTheme.colorScheme.primary, label = stringResource(R.string.hub_call, number)) }
            viewModel.whatsApps.firstOrNull()?.let { app -> IconButton({ viewModel.chat(app, number) }) { Glyph(Ui.drawable.ic_chat, tint = Inks.Green, label = stringResource(R.string.hub_whatsapp, number)) } }
        }
    }
    ToolRow { Pill(stringResource(R.string.hub_phone_s_contacts), false, icon = Ui.drawable.ic_contacts) { viewModel.openContact(client) } }
}

private fun LazyGridScope.policies(state: HubState, client: Client, links: HubLinks, onAdd: () -> Unit) {
    val all = state.contracts.filter { it.client == client.id }.sortedByDescending { it.end }
    wide("policies-title") { Head(stringResource(R.string.hub_policies), stringResource(R.string.hub_add_pdf), onAdd) }
    if (all.isEmpty()) wide("policies-none") { Text(stringResource(R.string.hub_no_policy_yet), Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    items(all, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { c ->
        Panel(onClick = { links.go("policy/${c.id}") }, padding = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (c.stage == Stage.DONE) Badge(Ui.drawable.ic_check, Inks.Green, Color.White) else DaysLeft(c)
                Column(Modifier.weight(1f)) {
                    Text(c.about, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(c.insurer, c.end?.let { stringResource(R.string.hub_until, it.words()) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00b7 "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (c.amount > 0) Amount(c.amount)
            }
        }
    }
}

private fun LazyGridScope.papers(state: HubState, client: Client, viewModel: HubViewModel, ticked: MutableList<String>, links: HubLinks, onAdd: () -> Unit) {
    val all = state.papers.filter { it.client == client.id }.sortedWith(compareBy({ it.kind.ordinal }, { it.changed }))
    val (sheets, papers) = all.partition { it.title.startsWith(HubViewModel.LAYOUT) }
    wide("papers-title") { Head(stringResource(R.string.hub_papers), stringResource(R.string.hub_add), onAdd) }
    if (papers.isEmpty()) wide("papers-none") {
        Panel(onClick = onAdd, padding = 12.dp) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { GuideArt(Guide.CAMERA, Modifier.size(104.dp, 65.dp), moving = false); Text(stringResource(R.string.hub_rc_book_aadhaar_pan_mediclaim), Modifier.weight(1f)) } }
    } else wide("papers-help") { Text(stringResource(R.string.hub_tap_paper_open_hold_tick), Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    items(papers, key = { it.id }) { p -> PaperTile(p, p.id in ticked, ticked.isNotEmpty(), viewModel, { if (p.id in ticked) ticked.remove(p.id) else ticked.add(p.id) }) { viewModel.printPapers(listOf(p)) } }
    if (sheets.isNotEmpty()) {
        wide("sheets-title") { SectionTitle(stringResource(R.string.hub_pages_made_from_them)) }
        items(sheets, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { p ->
            Panel(onClick = { links.design(p.title.removePrefix(HubViewModel.LAYOUT)) }, padding = 8.dp) {
                Entry(stringResource(R.string.hub_a4_page), subtitle = stringResource(R.string.hub_tap_change_save_or_print), leading = { Badge(Ui.drawable.ic_auto_awesome_mosaic, LocalExtras.current.tiles[2].first, LocalExtras.current.tiles[2].second, size = 42.dp) }, trailing = { IconButton({ viewModel.remove(p) }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.hub_take_off_list)) } })
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PaperTile(paper: Paper, ticked: Boolean, ticking: Boolean, viewModel: HubViewModel, onTick: () -> Unit, onOpen: () -> Unit) {
    val picture by produceState<Bitmap?>(null, paper.file) { value = viewModel.files.picture(paper.file, 260) }
    var menu by remember { mutableStateOf(false) }
    val label = paper.title.ifBlank { paper.kind.label }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.05f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(if (ticked) 4.dp else 1.dp, if (ticked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .combinedClickable(role = Role.Button, onLongClick = onTick, onClick = if (ticking) onTick else onOpen).semantics { contentDescription = label; selected = ticked },
            contentAlignment = Alignment.Center,
        ) {
            val shown = picture
            if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Glyph(if (paper.file.endsWith(".pdf")) Ui.drawable.ic_picture_as_pdf else if (paper.drive.isNotEmpty()) Ui.drawable.ic_cloud_done else Ui.drawable.ic_description, size = 40.dp)
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton({ menu = true }) { Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_more_vert, size = 18.dp, label = stringResource(R.string.hub_what_do, label)) } }
                DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                    DropdownMenuItem({ Text(stringResource(R.string.hub_print_or_send)) }, { menu = false; onOpen() }, leadingIcon = { Glyph(Ui.drawable.ic_print) })
                    DropdownMenuItem({ Text(if (ticked) stringResource(R.string.hub_take_tick_away) else stringResource(R.string.hub_tick)) }, { menu = false; onTick() }, leadingIcon = { Glyph(Ui.drawable.ic_check_circle) })
                    PaperKind.entries.filter { it.card && it != paper.kind }.take(if (paper.file.endsWith(".pdf")) 0 else 8).forEach { k -> DropdownMenuItem({ Text(stringResource(R.string.hub_text_2, k.label)) }, { menu = false; viewModel.save(paper.copy(kind = k)) }) }
                    DropdownMenuItem({ Text(stringResource(R.string.hub_delete_2)) }, { menu = false; viewModel.remove(paper) }, leadingIcon = { Glyph(Ui.drawable.ic_delete) })
                }
            }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** What can be done with the papers that are ticked. */
@Composable
private fun Ticked(state: HubState, client: Client, ticked: MutableList<String>, viewModel: HubViewModel, onLayout: () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
    val papers = state.papers.filter { it.id in ticked && it.client == client.id }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hub_ticked, papers.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton({ ticked.clear() }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.hub_take_all_ticks_away)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(stringResource(R.string.hub_put_one_page), onLayout, Modifier.weight(1f), enabled = papers.any { !it.file.endsWith(".pdf") }, icon = Ui.drawable.ic_auto_awesome_mosaic)
            BigButton(stringResource(R.string.hub_print), { viewModel.printPapers(papers); ticked.clear() }, Modifier.weight(1f), icon = Ui.drawable.ic_print, tonal = true)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindSheet(onDismiss: () -> Unit, onPick: (PaperKind) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.hub_what_do_add), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.hub_two_pictures_at_once_second), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PaperKind.entries.filter { it != PaperKind.POLICY }.forEach { k -> Entry(k.label, leading = { Glyph(if (k.card) Ui.drawable.ic_badge else if (k == PaperKind.PHOTO) Ui.drawable.ic_id_card else if (k == PaperKind.VEHICLE) Ui.drawable.ic_directions_car else Ui.drawable.ic_description) }, onClick = { onPick(k) }) }
    }
}

/** Where the photo of a client comes from: the contacts of the phone, the camera, or any other picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FaceSheet(client: Client, viewModel: HubViewModel, onDismiss: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val contacts = rememberPermit(listOf(android.Manifest.permission.READ_CONTACTS)) { if (it) { viewModel.photoFromContacts(client); onDismiss() } }
    if (picking) return PictureSheet(client.name, viewModel.supplies.filter { !it.searchable }, onDismiss, many = false, face = true) { viewModel.setPhoto(client, it); onDismiss() }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.hub_photo, client.name), style = MaterialTheme.typography.headlineSmall)
            Entry(stringResource(R.string.hub_from_contacts), subtitle = stringResource(R.string.hub_photo_google_or_whatsapp_has), leading = { Glyph(Ui.drawable.ic_contacts) }, onClick = { if (contacts.granted) { viewModel.photoFromContacts(client); onDismiss() } else contacts.ask() })
            Entry(stringResource(R.string.hub_camera_photos_or_passport_photo), leading = { Glyph(Ui.drawable.ic_photo_camera) }, onClick = { picking = true })
            if (client.photo.isNotEmpty()) Entry(stringResource(R.string.hub_without_photo), leading = { Glyph(Ui.drawable.ic_delete) }, onClick = { viewModel.save(client.copy(photo = "")); onDismiss() })
        }
    }
}
