package app.printnest.feature.scan

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.printnest.core.model.PageLook
import app.printnest.core.model.Tuning
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.CropShape
import app.printnest.core.parts.LookStrip
import app.printnest.core.parts.MarkupBar
import app.printnest.core.parts.MarkupPage
import app.printnest.core.parts.SendSheet
import app.printnest.core.parts.TuningDials
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.leaving
import app.printnest.core.parts.rememberMarkup
import app.printnest.core.parts.rememberZoom
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.TopBar
import app.printnest.render.ImageTools
import app.printnest.render.Quad
import app.printnest.render.scan.ScanPage
import app.printnest.render.scan.ScanPaper
import app.printnest.render.scan.ScanPile
import app.printnest.render.scan.ScanShelf
import app.printnest.core.ui.R as Ui

private enum class Tool { NONE, LOOK, TUNE, CROP, MARK, DONE }

/** The pages that were scanned: look closely, repair, sort, and then print, save or send. */
@Composable
internal fun PagesPane(pile: ScanPile, state: ScanState, viewModel: ScanViewModel) {
    var tool by remember { mutableStateOf(Tool.NONE) }
    var sending by remember { mutableStateOf(false) }
    val pages = pile.pages
    val pager = rememberPagerState(state.current.coerceIn(pages.indices)) { pages.size }
    val page = pages[pager.currentPage.coerceIn(pages.indices)]
    LaunchedEffect(pager.currentPage) { viewModel.select(pager.currentPage) }
    LaunchedEffect(state.current, pages.size) { if (state.current in pages.indices && state.current != pager.currentPage) pager.scrollToPage(state.current) }
    if (tool == Tool.MARK) {
        MarkPage(page, viewModel) { tool = Tool.NONE }
        return
    }
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.scan_page, pager.currentPage + 1, pages.size), { viewModel.go(ScanPlace.HUB) }) {
                IconButton({ sending = true }) { Glyph(Ui.drawable.ic_share, label = stringResource(R.string.scan_save_or_send)) }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tool) {
                        Tool.LOOK -> Looks(page, pages.size, viewModel)
                        Tool.TUNE -> TuningDials(page.tuning, { t -> viewModel.edit(page.id) { it.copy(tuning = t) } }, Modifier.padding(horizontal = 16.dp))
                        else -> Unit
                    }
                    Tools(page, pages, pager.currentPage, tool, viewModel) { tool = if (tool == it) Tool.NONE else it }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BigButton(stringResource(R.string.scan_add_page), { if (state.glass != null) viewModel.go(ScanPlace.GLASS) else viewModel.go(ScanPlace.CAMERA) }, Modifier.weight(1f), icon = Ui.drawable.ic_add, tonal = true)
                        BigButton(stringResource(R.string.scan_done), { tool = Tool.DONE }, Modifier.weight(1f), icon = Ui.drawable.ic_check, enabled = !state.busy)
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            var zoomed by remember { mutableStateOf(false) }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { pages.getOrNull(it)?.id ?: it }, userScrollEnabled = !zoomed) { i -> pages.getOrNull(i)?.let { BigPage(it, i, viewModel, i == pager.currentPage) { z -> zoomed = z } } }
            if (pages.size > 1) Strip(pages, pager.currentPage, viewModel)
        }
    }
    if (tool == Tool.CROP) Crop(page, viewModel) { tool = Tool.NONE }
    if (tool == Tool.DONE) DoneSheet(pile, viewModel, { tool = Tool.NONE }) { tool = Tool.NONE; sending = true }
    if (sending) SendSheet(viewModel.parcel(pile), { sending = false }, onPrint = viewModel::print)
}

@Composable
private fun BigPage(page: ScanPage, index: Int, viewModel: ScanViewModel, current: Boolean, onZoomed: (Boolean) -> Unit) {
    val zoom = rememberZoom(12f)
    LaunchedEffect(zoom.zoomed, current) { if (current) onZoomed(zoom.zoomed) else zoom.fit() }
    // Close up, the page is drawn again with every dot that the phone can hold.
    val sharp = zoom.scale > 1.7f
    val image by produceState<Bitmap?>(null, page, sharp) { viewModel.picture(page, if (sharp) ImageTools.PRINT_PIXELS else ImageTools.SCREEN_PIXELS)?.let { value = it } }
    ZoomBox(zoom, Modifier.fillMaxSize()) {
        image?.let { Image(it.asImageBitmap(), stringResource(R.string.scan_page_2, index + 1), Modifier.padding(16.dp).aspectRatio(it.width / it.height.toFloat()).shadow(8.dp), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator()
    }
}

@Composable
private fun Looks(page: ScanPage, count: Int, viewModel: ScanViewModel) {
    val plain by produceState<Bitmap?>(null, page.file, page.quad, page.turns) { value = viewModel.picture(page.copy(look = PageLook.ORIGINAL, tuning = Tuning(), marks = emptyList()), 300_000) }
    LookStrip(plain, page.look, { look -> viewModel.edit(page.id) { it.copy(look = look) } })
    if (count > 1) Row(Modifier.padding(horizontal = 16.dp)) { Pill(stringResource(R.string.scan_use_all_pages), false, icon = Ui.drawable.ic_library_add_check) { viewModel.editAll { it.copy(look = page.look, tuning = page.tuning) } } }
}

@Composable
private fun Tools(page: ScanPage, pages: List<ScanPage>, index: Int, tool: Tool, viewModel: ScanViewModel, onTool: (Tool) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    ToolButton(Ui.drawable.ic_crop, stringResource(R.string.scan_crop), { onTool(Tool.CROP) })
    ToolButton(Ui.drawable.ic_rotate_right, stringResource(R.string.scan_turn), { viewModel.reshape(page.id) { it.copy(turns = (it.turns + 1) % 4) } })
    ToolButton(Ui.drawable.ic_wand_stars, stringResource(R.string.scan_filters), { onTool(Tool.LOOK) }, selected = tool == Tool.LOOK)
    ToolButton(Ui.drawable.ic_tune, stringResource(R.string.scan_adjust), { onTool(Tool.TUNE) }, selected = tool == Tool.TUNE)
    ToolButton(Ui.drawable.ic_draw, stringResource(R.string.scan_write_sign_erase), { onTool(Tool.MARK) })
    ToolButton(Ui.drawable.ic_replay, stringResource(R.string.scan_take_again), { viewModel.again(page) })
    ToolButton(Ui.drawable.ic_arrow_back, stringResource(R.string.scan_earlier), { viewModel.move(index, index - 1) }, enabled = index > 0)
    ToolButton(Ui.drawable.ic_arrow_forward, stringResource(R.string.scan_later), { viewModel.move(index, index + 1) }, enabled = index < pages.size - 1)
    var going by remember(page.id) { mutableStateOf(false) }
    ToolButton(Ui.drawable.ic_delete, stringResource(R.string.scan_delete), { going = true })
    if (going) AskFirst(stringResource(R.string.scan_delete_page), "", stringResource(R.string.scan_delete), { going = false }) { viewModel.delete(page.id) }
}

@Composable
private fun Strip(pages: List<ScanPage>, current: Int, viewModel: ScanViewModel) = LazyRow(Modifier.fillMaxWidth().height(84.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
        val image by produceState<Bitmap?>(null, p) { viewModel.picture(p, 60_000)?.let { value = it } }
        val shape = MaterialTheme.shapes.small
        Box(Modifier.fillMaxHeight().aspectRatio(0.72f).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(if (i == current) 3.dp else 1.dp, if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape).clickable(role = Role.Button) { viewModel.select(i) }) {
            image?.let { Image(it.asImageBitmap(), stringResource(R.string.scan_page_2, i + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
    }
}

@Composable
private fun Crop(page: ScanPage, viewModel: ScanViewModel, onClose: () -> Unit) {
    val picture by produceState<Bitmap?>(null, page.file) { value = viewModel.original(page) }
    val shapes = listOf(CropShape(stringResource(R.string.scan_free), 0f), CropShape("A4", 210f / 297f), CropShape(stringResource(R.string.scan_card), 85.6f / 54f), CropShape("1:1", 1f), CropShape("3:4", 0.75f), CropShape("4:3", 4f / 3f))
    picture?.let { b ->
        val slanted = page.quad != Quad.FULL
        CropScreen(b, page.quad, shapes, { quad, turns -> viewModel.reshape(page.id) { it.copy(quad = quad, turns = turns) }; onClose() }, onClose, slanted = slanted, turned = page.turns, onFind = { viewModel.findEdges(page) })
    }
}

/** Writing, signing, marking and covering up on one page. */
@Composable
private fun MarkPage(page: ScanPage, viewModel: ScanViewModel, onClose: () -> Unit) {
    val markup = rememberMarkup(page.id, page.marks)
    val zoom = rememberZoom()
    val picture by produceState<Bitmap?>(null, page.id) { value = viewModel.picture(page.copy(marks = emptyList()), ImageTools.SCREEN_PIXELS * 2) }
    val shelf = viewModel.shelf
    val keep = { viewModel.edit(page.id) { it.copy(marks = markup.marks) }; onClose() }
    val leave = leaving(markup.marks != page.marks, keep, onClose)
    Scaffold(
        topBar = { TopBar(stringResource(R.string.scan_write_sign_erase), leave) { IconButton(keep) { Glyph(Ui.drawable.ic_check, label = stringResource(R.string.scan_done)) } } },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                picture?.let { MarkupBar(markup, viewModel.shelf.marks, viewModel.shelf.signs, 0, ScanShelf.markPage(it), Modifier.navigationBarsPadding().padding(vertical = 10.dp)) }
            }
        },
    ) { padding ->
        ZoomBox(zoom, Modifier.fillMaxSize().padding(padding), oneFinger = false) {
            picture?.let { b -> MarkupPage(markup, 0, ScanShelf.markPage(b), shelf.marks, Modifier.padding(16.dp).shadow(6.dp)) { Image(b.asImageBitmap(), null, Modifier.fillMaxSize()) } } ?: CircularProgressIndicator()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoneSheet(pile: ScanPile, viewModel: ScanViewModel, onDismiss: () -> Unit, onSend: () -> Unit) {
    var name by remember { mutableStateOf(pile.name) }
    ModalBottomSheet({ viewModel.setPile { it.copy(name = name.trim()) }; onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.scan_scan_ready), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.scan_name)) }, placeholder = { Text(stringResource(R.string.scan_scan_date_time)) }, singleLine = true, shape = MaterialTheme.shapes.large)
            Text(stringResource(R.string.scan_paper), style = MaterialTheme.typography.titleMedium)
            Pills(ScanPaper.entries, pile.paper, { v -> viewModel.setPile { it.copy(paper = v) } }, { it.label })
            if (pile.pages.count { it.card } > 1) SwitchLine(stringResource(R.string.scan_front_back_one_page), pile.cardsTogether, { v -> viewModel.setPile { it.copy(cardsTogether = v) } }, subtitle = stringResource(R.string.scan_both_sides_their_real_size))
            BigButton(stringResource(R.string.scan_print), { viewModel.setPile { it.copy(name = name.trim()) }; onDismiss(); viewModel.print() }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print)
            BigButton(stringResource(R.string.scan_save_or_send), { viewModel.setPile { it.copy(name = name.trim()) }; onSend() }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_share, tonal = true)
            Box(Modifier.size(1.dp))
        }
    }
}
