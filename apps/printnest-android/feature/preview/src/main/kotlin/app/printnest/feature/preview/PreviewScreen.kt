package app.printnest.feature.preview

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.model.POINTS_PER_MM
import app.printnest.core.model.SheetSide
import app.printnest.core.model.withoutEnding
import app.printnest.core.parts.Parcel
import app.printnest.core.parts.SendSheet
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberZoom
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.ErrorView
import app.printnest.core.ui.FullScreen
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isCramped
import app.printnest.core.ui.isSideways
import app.printnest.render.OpenFiles
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** Where the preview can send the user. */
class PreviewLinks(val back: () -> Unit, val addPrinter: () -> Unit, val sent: () -> Unit, val photos: () -> Unit, val cover: (String) -> Unit, val view: (String) -> Unit)

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PreviewScreen(links: PreviewLinks, viewModel: PreviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(viewModel::savePdf) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.print() }
    val more = rememberLauncherForActivityResult(OpenFiles()) { viewModel.add(it) }
    val fileName = state.document?.title?.withoutEnding().orEmpty().ifBlank { "document" } + ".pdf"
    val savedText = stringResource(R.string.preview_saved_as_pdf)
    val pager = rememberPagerState { state.sides.size }
    var full by rememberSaveable { mutableStateOf(false) }
    var first by rememberSaveable { mutableIntStateOf(0) }
    var parcel by remember { mutableStateOf<Parcel?>(null) }

    LaunchedEffect(state.sent) {
        if (state.sent) {
            viewModel.messageShown()
            links.sent()
        }
    }
    LaunchedEffect(state.savedPdf) {
        if (state.savedPdf) {
            viewModel.messageShown()
            snackbar.showSnackbar(savedText)
        }
    }
    val problem = state.error?.takeIf { state.document != null }
    LaunchedEffect(problem) {
        if (problem != null) {
            snackbar.showSnackbar("${problem.message} ${problem.nextStep}")
            viewModel.messageShown()
        }
    }

    fun printNow() {
        // The progress message is helpful but optional, so printing goes on whatever the answer is.
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.print()
        }
    }

    val share: () -> Unit = { scope.launch { parcel = Mishaps.guard { viewModel.parcel() } } }
    val saveAs: () -> Unit = { save.launch(fileName) }
    LaunchedEffect(state.loading, state.reading) { if (!state.loading && !state.reading && state.document != null && viewModel.sendFirst()) share() }
    val large: (Int) -> Unit = { page -> first = page; full = true }
    if (full && state.pageSizes.isNotEmpty()) {
        FullPreview(state, viewModel, first, ::printNow, { state.document?.let { links.view(it.id) } }) { full = false }
        return
    }
    val low = isSideways()
    Scaffold(
        topBar = {
            TopBar(state.document?.title ?: stringResource(R.string.preview_preview), links.back) {
                if (state.document != null) {
                    IconButton(share) { Glyph(Ui.drawable.ic_share, label = stringResource(R.string.preview_send_or_save)) }
                    IconButton({ large(0) }) { Glyph(Ui.drawable.ic_fullscreen, label = stringResource(R.string.preview_full_screen)) }
                    MoreMenu(saveAs, share, { state.document?.let { links.view(it.id) } }) { viewModel.systemPrint(context) }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (state.document != null && !low) PrintBar(state, links.addPrinter, saveAs, ::printNow, Modifier.navigationBarsPadding().padding(16.dp)) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val document = state.document
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
            document == null -> state.error?.let { ErrorView(it, Modifier.padding(padding), stringResource(R.string.preview_go_back), links.back) }
            else -> BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val policy: @Composable () -> Unit = { if (state.policy != null) PolicyPanel(state, viewModel, ::printNow) { links.cover(document.id) } }
                val settings: @Composable () -> Unit = {
                    if (document.notices.isNotEmpty()) Note(stringResource(R.string.preview_layout_may_differ_from_original) + " " + document.notices.joinToString(". ") { it.label } + ".", warning = true, icon = Ui.drawable.ic_info)
                    if (state.photoCount > 0) EditPhotos { viewModel.passPhotos(); links.photos() }
                    SettingsPanel(state, viewModel, links.addPrinter, saveAs) { viewModel.systemPrint(context) }
                    Spacer(Modifier.height(12.dp))
                }
                val add: () -> Unit = { more.launch(OpenFiles.Request(OpenFiles.ALL, downloads = true)) }
                val room = maxHeight
                if (low) {
                    // The page gets the whole height. Everything else stands beside it.
                    Row(Modifier.fillMaxSize()) {
                        Pages(state, viewModel, pager, Modifier.weight(1f).fillMaxHeight(), large, strip = false)
                        Column(Modifier.weight(1.1f).fillMaxHeight()) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DocumentChips(state, viewModel, add) { links.view(document.id) }
                                if (state.pageSizes.size > 1) Strip(state, viewModel, pager)
                                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    policy()
                                    settings()
                                }
                            }
                            if (!isCramped()) PrintBar(state, links.addPrinter, saveAs, ::printNow, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                        }
                    }
                } else if (maxWidth >= 720.dp) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1.15f).fillMaxHeight()) {
                            DocumentChips(state, viewModel, add) { links.view(document.id) }
                            Pages(state, viewModel, pager, Modifier.weight(1f).fillMaxWidth(), large)
                        }
                        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            policy()
                            settings()
                        }
                    }
                } else {
                    // One long page. The picture of the paper is large, and what a policy needs stands above it.
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DocumentChips(state, viewModel, add) { links.view(document.id) }
                        if (state.policy != null) Box(Modifier.padding(horizontal = 16.dp)) { policy() }
                        val extra = if (state.pageSizes.size > 1) (if (state.options.color.enabled) 206.dp else 150.dp) else 24.dp
                        Pages(state, viewModel, pager, Modifier.fillMaxWidth().height((room * 0.5f).coerceIn(240.dp, 460.dp) + extra), large)
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { settings() }
                    }
                }
            }
        }
    }
    parcel?.let { SendSheet(it, { parcel = null }) }
}

/** The documents of this job. Another one can be added, and each has settings of its own. */
@Composable
private fun DocumentChips(state: PreviewState, viewModel: PreviewViewModel, onAdd: () -> Unit, onView: () -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (state.documents.size > 1) state.documents.forEachIndexed { i, d ->
        InputChip(
            i == state.current, { viewModel.show(i) }, { Text(d.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp)) }, leadingIcon = { Glyph(Ui.drawable.ic_description, size = 18.dp) },
            trailingIcon = { Glyph(Ui.drawable.ic_close, Modifier.clip(CircleShape).clickable(role = Role.Button) { viewModel.remove(i) }, size = 18.dp, label = stringResource(R.string.preview_leave_out)) }, shape = CircleShape,
        )
    }
    AssistChip(onAdd, { Text(stringResource(R.string.preview_add_document)) }, leadingIcon = { Glyph(Ui.drawable.ic_add, size = 18.dp) }, shape = CircleShape)
    AssistChip(onView, { Text(stringResource(R.string.preview_read_copy_text_edit)) }, leadingIcon = { Glyph(Ui.drawable.ic_edit_document, size = 18.dp) }, shape = CircleShape)
}

@Composable
private fun EditPhotos(onClick: () -> Unit) = Panel(onClick = onClick, padding = 12.dp) {
    Line(
        stringResource(R.string.preview_edit_photos), subtitle = stringResource(R.string.preview_crop_turn_change_colours_or), leading = { Badge(Ui.drawable.ic_auto_awesome_mosaic, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) },
        trailing = { Glyph(Ui.drawable.ic_chevron_right) },
    )
}

@Composable
private fun MoreMenu(onSave: () -> Unit, onShare: () -> Unit, onView: () -> Unit, onSystem: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.preview_more)) }
    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
        DropdownMenuItem({ Text(stringResource(R.string.preview_save_as_pdf)) }, { open = false; onSave() }, leadingIcon = { Glyph(Ui.drawable.ic_save) })
        DropdownMenuItem({ Text(stringResource(R.string.preview_send_or_save)) }, { open = false; onShare() }, leadingIcon = { Glyph(Ui.drawable.ic_share) })
        DropdownMenuItem({ Text(stringResource(R.string.preview_read_copy_text_edit)) }, { open = false; onView() }, leadingIcon = { Glyph(Ui.drawable.ic_edit_document) })
        DropdownMenuItem({ Text(stringResource(R.string.preview_android_print_dialog)) }, { open = false; onSystem() }, leadingIcon = { Glyph(Ui.drawable.ic_open_in_new) })
    }
}

@Composable
private fun PrintBar(state: PreviewState, onAddPrinter: () -> Unit, onSave: () -> Unit, onPrint: () -> Unit, modifier: Modifier) {
    val sheets = state.sheetCount
    val count = if (sheets == 1) stringResource(R.string.preview_1_sheet) else stringResource(R.string.preview_sheets, sheets)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.printer == null && !state.busy) {
                // Two buttons need the whole width of a small phone.
                Text("$count \u00b7 " + stringResource(R.string.preview_no_printer_yet), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(stringResource(R.string.preview_save_pdf), onSave, Modifier.weight(1f), tonal = true)
                    BigButton(stringResource(R.string.preview_add_printer), onAddPrinter, Modifier.weight(1f))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(count, style = MaterialTheme.typography.titleMedium)
                        Text(state.printer?.displayName.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (state.busy || state.reading) CircularProgressIndicator() else BigButton(stringResource(R.string.preview_print), onPrint, icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
                }
            }
        }
    }
}

@Composable
private fun Pages(state: PreviewState, viewModel: PreviewViewModel, pager: PagerState, modifier: Modifier, onFull: (Int) -> Unit, strip: Boolean = true) {
    Column(modifier) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 8.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp), key = { it }) { index ->
            val side = state.sides.getOrNull(index)
            if (side != null) {
                Box(Modifier.fillMaxSize().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    PageImage(state, viewModel, index, side, Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.preview_full_screen)) { onFull(side.placements.firstOrNull()?.pageIndex ?: 0) }, 900)
                }
            }
        }
        if (state.sides.isNotEmpty()) {
            Text(
                stringResource(R.string.preview_text, min(pager.currentPage + 1, state.sides.size), state.sides.size), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 2.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (strip && state.pageSizes.size > 1) Strip(state, viewModel, pager)
    }
}

/** The small pages with their ticks. A tap on one of them shows it in [pager]. */
@Composable
private fun Strip(state: PreviewState, viewModel: PreviewViewModel, pager: PagerState) {
    val scope = rememberCoroutineScope()
    val shown = state.sides.getOrNull(pager.currentPage)?.placements?.firstOrNull()?.pageIndex ?: 0
    PageTicker(state, viewModel, shown) { page -> scope.launch { state.sides.indexOfFirst { s -> s.placements.any { it.pageIndex == page } }.takeIf { it >= 0 }?.let { pager.animateScrollToPage(it) } } }
}

/** Every page of the document with a tick. Tapping the tick takes the page out or in again, which is faster than typing numbers. */
@Composable
private fun PageTicker(state: PreviewState, viewModel: PreviewViewModel, current: Int, onPick: (Int) -> Unit) {
    val list = rememberLazyListState()
    val ticked = state.ticked
    val count = state.pageSizes.size
    val grey = state.grey
    val canColor = state.options.color.enabled
    // The same row of pages answers two questions: which pages, and which of them in colour.
    var coloring by rememberSaveable { mutableStateOf(false) }
    val colors = coloring && canColor
    if (canColor) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.preview_which_pages), !colors, icon = Ui.drawable.ic_check) { coloring = false }
        Pill(stringResource(R.string.preview_colour_or_b_w), colors, icon = Ui.drawable.ic_contrast) { coloring = true }
    }
    LaunchedEffect(current) { list.animateScrollToItem((current - 2).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().height(86.dp), list, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        items(count) { page ->
            val size = state.pageSizes.getOrNull(page) ?: return@items
            val on = page in ticked
            val shape = RoundedCornerShape(8.dp)
            val image by produceState<Bitmap?>(null, page, state.current, page in grey, state.printer?.id) { value = viewModel.page(page, 150) }
            Box(
                Modifier.fillMaxHeight().aspectRatio((size.width / size.height).coerceIn(0.5f, 1.6f)).clip(shape).border(if (page == current) 3.dp else 1.dp, if (page == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                    .background(Color.White).clickable(role = Role.Button) { if (colors) viewModel.paint(listOf(page), page in state.mono || !state.hasColor) else if (on) onPick(page) else viewModel.tick(page) },
            ) {
                image?.let { Image(it.asImageBitmap(), stringResource(R.string.preview_page, page + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alpha = if (on) 1f else 0.28f) }
                Tick(on, Modifier.align(Alignment.TopStart), 26.dp) { viewModel.tick(page) }
                if (canColor && on) {
                    val now = page !in grey
                    val label = if (now) stringResource(R.string.preview_page_black_white, page + 1) else stringResource(R.string.preview_page_colour, page + 1)
                    Box(Modifier.align(Alignment.TopEnd).padding(3.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClickLabel = label) { viewModel.paint(listOf(page), page in state.mono || !state.hasColor) }.padding(2.dp)) { Drop(now, 20.dp) }
                }
                Text("${page + 1}", Modifier.align(Alignment.BottomEnd).clip(RoundedCornerShape(topStart = 6.dp)).background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.72f)).padding(horizontal = 5.dp), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    val all = (0 until count).toList()
    if (colors) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.preview_all_colour), state.hasColor && state.mono.isEmpty()) { viewModel.paint(all, color = true) }
            Pill(stringResource(R.string.preview_colour_only_where_there_some), false, enabled = !state.busy, icon = Ui.drawable.ic_wand_stars) { viewModel.colorWhereNeeded() }
            Pill(stringResource(R.string.preview_only_first_colour), state.hasColor && state.mono == all.drop(1).toSet()) { viewModel.paint(all, color = true); viewModel.paint(all.drop(1), color = false) }
            Pill(stringResource(R.string.preview_only_one_colour), state.hasColor && count > 1 && state.mono == (all - current).toSet()) { viewModel.paint(all, color = true); viewModel.paint(all - current, color = false) }
            Pill(stringResource(R.string.preview_other_way_round), false) { val was = state.mono; viewModel.paint(all, color = true); viewModel.paint(all - was, color = false) }
            Pill(stringResource(R.string.preview_all_black_white), !state.hasColor) { viewModel.paint(all, color = false) }
        }
        if (state.hasColor && (state.mono intersect ticked).any { it !in grey }) Text(stringResource(R.string.preview_sheet_colour_page_printed_colour), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.preview_all_pages), ticked.size == count) { viewModel.tickOnly((0 until count).toList()) }
        Pill(stringResource(R.string.preview_only_one), ticked == setOf(current)) { viewModel.tickOnly(listOf(current)) }
        Pill(stringResource(R.string.preview_first), ticked == setOf(0)) { viewModel.tickOnly(listOf(0)) }
        if (count > 2) Pill(stringResource(R.string.preview_first_two), ticked == setOf(0, 1)) { viewModel.tickOnly(listOf(0, 1)) }
        Pill(stringResource(R.string.preview_last), ticked == setOf(count - 1)) { viewModel.tickOnly(listOf(count - 1)) }
        if (count > 3) {
            Pill(stringResource(R.string.preview_1_3_5), ticked == (0 until count step 2).toSet()) { viewModel.tickOnly((0 until count step 2).toList()) }
            Pill(stringResource(R.string.preview_2_4_6), ticked == (1 until count step 2).toSet()) { viewModel.tickOnly((1 until count step 2).toList()) }
        }
        Pill(stringResource(R.string.preview_others), false, enabled = ticked.size < count) { viewModel.tickOnly((0 until count).filter { it !in ticked }) }
    }
}

@Composable
private fun Tick(on: Boolean, modifier: Modifier, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val label = if (on) stringResource(R.string.preview_leave_page_out) else stringResource(R.string.preview_print_page)
    Box(modifier.padding(3.dp).size(size).clip(CircleShape).background(if (on) app.printnest.core.ui.Inks.Green else Color.White).border(2.dp, if (on) Color.White else Color.Gray, CircleShape).clickable(role = Role.Checkbox, onClick = onClick), contentAlignment = Alignment.Center) {
        if (on) Glyph(Ui.drawable.ic_check, size = size * 0.7f, tint = Color.White, label = label) else Box(Modifier.semantics { contentDescription = label })
    }
}

@Composable
private fun PageImage(state: PreviewState, viewModel: PreviewViewModel, index: Int, side: SheetSide, modifier: Modifier, widthPx: Int, elevated: Boolean = true) {
    // Long receipts are drawn narrower so that they never need a huge bitmap.
    val tall = side.size.height / side.size.width
    val width = if (tall > 3) (widthPx * 3 / tall).roundToInt().coerceAtLeast(120) else widthPx
    val image by produceState<Bitmap?>(null, side, state.settings.color, state.settings.dither, state.settings.threshold, state.printer?.id, state.current, state.parts, state.mono, width) { value = viewModel.render(index, width) }
    val shape = RoundedCornerShape(if (elevated) 8.dp else 6.dp)
    Box((if (elevated) Modifier.shadow(8.dp, shape) else Modifier).aspectRatio(side.size.width / side.size.height, matchHeightConstraintsFirst = tall > 1).then(modifier).background(Color.White, shape), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown.asImageBitmap(), stringResource(R.string.preview_page, index + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (elevated && !state.settings.borderless && state.options.edgeMm > 0) Reach(state.options.edgeMm, side)
        } else if (elevated) {
            CircularProgressIndicator(Modifier.size(36.dp))
        }
    }
}

/** The dashed line shows how far the printer reaches. Nothing outside it is printed. */
@Composable
private fun Reach(edgeMm: Float, side: SheetSide) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    Canvas(Modifier.fillMaxSize()) {
        val inset = edgeMm * POINTS_PER_MM * size.width / side.size.width
        drawRect(color, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))))
    }
}

/** The pages on the whole screen. Swipe to turn a page, pinch or tap twice to look closer, and tick what is to be printed. */
@Composable
private fun FullPreview(state: PreviewState, viewModel: PreviewViewModel, first: Int, onPrint: () -> Unit, onEdit: () -> Unit, onClose: () -> Unit) {
    var zoomed by remember { mutableStateOf(false) }
    val count = state.pageSizes.size
    val pager = rememberPagerState(first.coerceIn(0, count - 1)) { count }
    val ticked = state.ticked
    FullScreen(true)
    EdgeColour(MaterialTheme.colorScheme.surfaceContainerHighest)
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Box {
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, userScrollEnabled = !zoomed, key = { it }) { index -> state.pageSizes.getOrNull(index)?.let { LargePage(state, viewModel, index, it, pager.currentPage == index) { z -> zoomed = z } } }
            val page = pager.currentPage
            Row(Modifier.align(Alignment.TopStart).systemBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val on = page in ticked
                Surface({ viewModel.tick(page) }, shape = CircleShape, color = if (on) app.printnest.core.ui.Inks.Green else MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Glyph(if (on) Ui.drawable.ic_check_circle_fill else Ui.drawable.ic_circle, tint = if (on) Color.White else MaterialTheme.colorScheme.onSurface)
                        Text(if (on) stringResource(R.string.preview_will_printed) else stringResource(R.string.preview_left_out), color = if (on) Color.White else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (state.options.color.enabled) {
                    val color = page !in state.grey
                    Surface({ viewModel.paint(listOf(page), page in state.mono || !state.hasColor) }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Drop(color)
                            Text(if (color) stringResource(R.string.preview_colour_2) else stringResource(R.string.preview_black_white_2), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Surface(onEdit, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) { Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_edit_document, label = stringResource(R.string.preview_read_copy_text_edit)) } }
            }
            Row(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                    Text(stringResource(R.string.preview_text, page + 1, count) + " \u00b7 " + stringResource(R.string.preview_ticked, ticked.size), Modifier.padding(horizontal = 18.dp, vertical = 14.dp), style = MaterialTheme.typography.labelLarge)
                }
                if (state.printer != null) BigButton(stringResource(R.string.preview_print), onPrint, icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
            }
            Surface(onClose, Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(12.dp).size(48.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                Box(contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_fullscreen_exit, label = stringResource(R.string.preview_leave_full_screen)) }
            }
        }
    }
}

@Composable
private fun LargePage(state: PreviewState, viewModel: PreviewViewModel, index: Int, size: app.printnest.core.model.SizePt, current: Boolean, onZoomed: (Boolean) -> Unit) {
    val zoom = rememberZoom(8f)
    // A page that is left goes back to its full size.
    LaunchedEffect(zoom.zoomed, current) { if (current) onZoomed(zoom.zoomed) else zoom.fit() }
    val near = with(LocalDensity.current) { 1000.dp.toPx() }.toInt().coerceAtMost(1600)
    val sharp = zoom.scale > 1.8f
    val image by produceState<Bitmap?>(null, index, sharp, state.settings.color, state.parts, state.mono) { viewModel.page(index, if (sharp) near * 2 else near)?.let { value = it } }
    ZoomBox(zoom, Modifier.fillMaxSize()) {
        Box(Modifier.padding(12.dp).aspectRatio(size.width / size.height).shadow(8.dp).background(Color.White), contentAlignment = Alignment.Center) {
            image?.let { Image(it.asImageBitmap(), stringResource(R.string.preview_page, index + 1), Modifier.fillMaxSize(), alpha = if (index in state.ticked) 1f else 0.45f) } ?: CircularProgressIndicator()
        }
    }
}
