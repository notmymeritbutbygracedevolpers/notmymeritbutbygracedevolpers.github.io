package app.printnest.feature.photos

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.camera.PictureSheet
import app.printnest.core.model.Align
import app.printnest.core.model.Arrange
import app.printnest.core.model.POINTS_PER_MM
import app.printnest.core.model.PagePhoto
import app.printnest.core.model.PageWords
import app.printnest.core.model.PhotoLayout
import app.printnest.core.model.PhotoSetup
import app.printnest.core.model.Place
import app.printnest.core.parts.CutOutScreen
import app.printnest.core.parts.LayoutSheet
import app.printnest.core.ui.Art
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.EdgeColour
import app.printnest.core.ui.FullScreen
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.StateView
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

private enum class Section { LAYOUT, SPACES, PAPER, STYLE, ADD }

@Composable
fun PhotosScreen(onBack: () -> Unit, onReady: (String) -> Unit, onDesign: (String) -> Unit, viewModel: PhotosViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bitmaps by viewModel.bitmaps.collectAsStateWithLifecycle()
    val view = remember { PageView() }
    LaunchedEffect(LocalConfiguration.current.orientation) { view.fit() }
    var full by rememberSaveable { mutableStateOf(false) }
    var lines by rememberSaveable { mutableStateOf(true) }
    var section by rememberSaveable { mutableStateOf(Section.LAYOUT) }
    var words by remember { mutableStateOf<PageWords?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.photos_photo_page)
    var asking by rememberSaveable { mutableStateOf(false) }
    var laying by rememberSaveable { mutableStateOf(false) }
    val pick = { asking = true }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onReady(it) } }
    LaunchedEffect(state.design) { state.design?.let { viewModel.shown(); onDesign(it) } }
    if (asking) PictureSheet(stringResource(R.string.photos_add_photos), viewModel.supplies, { asking = false }) { asking = false; viewModel.bring(it) }
    if (laying) LayoutSheet(state.project.photos.size, { laying = false }) { laying = false; viewModel.layout(it) }

    val editing = state.editing?.let { state.project.photo(it) }
    if (editing != null) {
        EditScreen(editing, state.project.shapes[editing.source] ?: 1f, bitmaps[editing.source], { viewModel.large(editing.source) }, { viewModel.edited(editing.id, it) }, { viewModel.open(null) })
        return
    }
    // Nothing is on the page yet. The tools would only be in the way of the one button that matters.
    var blank by rememberSaveable { mutableStateOf(false) }
    val fresh = state.project.isEmpty && !state.loading && !blank
    FullScreen(full && !fresh)
    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave: () -> Unit = {
        if (state.project.isEmpty) onBack() else {
            leaving = true
        }
    }
    BackHandler {
        when {
            full -> full = false
            state.selected != null -> viewModel.select(null)
            else -> leave()
        }
    }

    val editWords: (Long) -> Unit = { id ->
        words = state.project.words(id)
        writing = true
    }
    val tools: @Composable (Modifier) -> Unit = { m -> ThingTools(state, viewModel, m, onWords = editWords) }
    val canvas: @Composable (Modifier) -> Unit = { m ->
        val actions = PageActions(viewModel::select, viewModel::open, viewModel::place, { a, b -> viewModel.change { it.swapping(a, b) } }) { step ->
            view.fit()
            viewModel.goTo(state.page + step)
        }
        val count = state.project.drawn.count { it.place.page == state.page }
        val text = if (count == 1) stringResource(R.string.photos_page_1_photo, state.page + 1, state.pages) else stringResource(R.string.photos_page_photos, state.page + 1, state.pages, count)
        Box(m.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            PageCanvas(state.project, state.page, bitmaps, state.selected, state.edgeMm, lines, view, actions, text, Modifier.fillMaxSize())
            if (state.loading) CircularProgressIndicator()
            Column(Modifier.align(Alignment.TopEnd).then(if (full) Modifier.systemBarsPadding() else Modifier).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Round(if (full) Ui.drawable.ic_fullscreen_exit else Ui.drawable.ic_fullscreen, if (full) stringResource(R.string.photos_leave_full_screen) else stringResource(R.string.photos_full_screen)) { full = !full; view.fit() }
                Round(Ui.drawable.ic_border_style, if (lines) stringResource(R.string.photos_hide_boundaries) else stringResource(R.string.photos_show_boundaries), selected = lines) { lines = !lines }
                if (view.zoom > 1f) Round(Ui.drawable.ic_zoom_out_map, stringResource(R.string.photos_show_whole_page)) { view.fit() }
                if (full) {
                    Round(Ui.drawable.ic_undo, stringResource(R.string.photos_undo), enabled = state.canUndo, onClick = viewModel::undo)
                    Round(Ui.drawable.ic_redo, stringResource(R.string.photos_redo), enabled = state.canRedo, onClick = viewModel::redo)
                }
            }
            if (state.pages > 1 && (state.selected == null || !full)) PageSwitch(state, Modifier.align(Alignment.BottomCenter).then(if (full) Modifier.systemBarsPadding() else Modifier).padding(8.dp)) { view.fit(); viewModel.goTo(it) }
            if (full && state.selected != null) {
                // On a low screen the tools would cover half of the page. An upright page leaves room at its side there.
                val place = if (isSideways()) Modifier.align(Alignment.CenterStart).systemBarsPadding().padding(8.dp).width(184.dp) else Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(8.dp)
                Surface(place, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 10.dp) { tools(Modifier.padding(6.dp)) }
            }
        }
    }

    if (full && !fresh) {
        EdgeColour(MaterialTheme.colorScheme.surfaceContainerHighest)
        canvas(Modifier.fillMaxSize())
    } else {
        val low = isSideways()
        val go: @Composable (Modifier) -> Unit = { m ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                BigButton(stringResource(R.string.photos_continue_print), { viewModel.finish(title) }, m.fillMaxWidth().padding(12.dp), enabled = !state.project.isEmpty && state.making == null && !state.loading, icon = Ui.drawable.ic_print_fill)
            }
        }
        Scaffold(
            topBar = {
                TopBar(title, leave) {
                    IconButton(viewModel::undo, enabled = state.canUndo) { Glyph(Ui.drawable.ic_undo, label = stringResource(R.string.photos_undo)) }
                    IconButton(viewModel::redo, enabled = state.canRedo) { Glyph(Ui.drawable.ic_redo, label = stringResource(R.string.photos_redo)) }
                }
            },
            bottomBar = { if (!fresh && !low) go(Modifier.navigationBarsPadding()) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            if (fresh) Fresh(Modifier.fillMaxSize().padding(padding), pick, { laying = true }) { blank = true } else BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val panel: @Composable (Modifier) -> Unit = { m ->
                    Column(m.background(MaterialTheme.colorScheme.background)) {
                        if (state.selected != null) {
                            tools((if (low) Modifier.weight(1f) else Modifier).padding(horizontal = 8.dp, vertical = 4.dp))
                        } else {
                            Sections(section) { section = it }
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (section) {
                                    Section.LAYOUT -> LayoutSection(state, viewModel) { laying = true }
                                    Section.SPACES -> SpacesSection(state, viewModel)
                                    Section.PAPER -> PaperSection(state, viewModel)
                                    Section.STYLE -> StyleSection(state, viewModel)
                                    Section.ADD -> AddSection(state, viewModel, bitmaps, pick) { words = null; writing = true }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        if (low) go(Modifier)
                    }
                }
                if (maxWidth >= 720.dp || low) {
                    Row(Modifier.fillMaxSize()) {
                        canvas(Modifier.weight(1.3f).fillMaxHeight())
                        panel(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    // The tools for one photo need little room, so the page gets more while a photo is chosen.
                    val share = if (state.selected != null) 0.72f else 0.56f
                    Column(Modifier.fillMaxSize()) {
                        canvas(Modifier.fillMaxWidth().weight(share))
                        panel(Modifier.fillMaxWidth().weight(1 - share))
                    }
                }
            }
        }
    }
    if (leaving) {
        AlertDialog(
            { leaving = false }, title = { Text(stringResource(R.string.photos_leave_page)) }, text = { Text(stringResource(R.string.photos_arrangement_photos_not_kept_photos)) },
            confirmButton = { Button({ leaving = false }) { Text(stringResource(R.string.photos_keep_working)) } }, dismissButton = { TextButton({ leaving = false; onBack() }) { Text(stringResource(R.string.photos_leave)) } },
        )
    }
    if (writing) WordsDialog(words, { writing = false }) { text, color, bold -> writing = false; viewModel.say(words?.id, text, color, bold) }
    state.making?.let { page ->
        AlertDialog({}, confirmButton = {}, title = { Text(stringResource(R.string.photos_making_pages)) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.photos_page_full_quality_printer, page))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        })
    }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.photos_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@Composable
private fun Fresh(modifier: Modifier, onPick: () -> Unit, onLayout: () -> Unit, onBlank: () -> Unit) = Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
    StateView(
        Art.CREATE, stringResource(R.string.photos_put_photos_page), stringResource(R.string.photos_they_stand_next_each_other),
        action = stringResource(R.string.photos_choose_photos), onAction = onPick, second = stringResource(R.string.photos_start_empty_page), onSecond = onBlank,
    )
    Panel(Modifier.padding(horizontal = 24.dp), onClick = onLayout, padding = 12.dp, container = MaterialTheme.colorScheme.secondaryContainer) {
        Line(stringResource(R.string.photos_cards_papers_one_page), subtitle = stringResource(R.string.photos_rc_aadhaar_pan_mediclaim_ready), leading = { Glyph(Ui.drawable.ic_id_card) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) })
    }
}

@Composable
internal fun Round(icon: Int, label: String, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    val back = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer
    Surface(onClick, Modifier.size(48.dp), enabled = enabled, shape = CircleShape, color = back, shadowElevation = 4.dp) {
        Box(contentAlignment = Alignment.Center) { Glyph(icon, label = label, tint = (if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.4f)) }
    }
}

@Composable
private fun PageSwitch(state: PhotosState, modifier: Modifier, onPage: (Int) -> Unit) = Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onPage(state.page - 1) }, enabled = state.page > 0) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.photos_page_before)) }
        Text(stringResource(R.string.photos_page, state.page + 1, state.pages), style = MaterialTheme.typography.labelLarge)
        IconButton({ onPage(state.page + 1) }, enabled = state.page < state.pages - 1) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.photos_next_page)) }
    }
}

@Composable
private fun Sections(chosen: Section, onChoose: (Section) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    ToolButton(Ui.drawable.ic_auto_awesome_mosaic, stringResource(R.string.photos_layout), { onChoose(Section.LAYOUT) }, selected = chosen == Section.LAYOUT)
    ToolButton(Ui.drawable.ic_straighten, stringResource(R.string.photos_spaces), { onChoose(Section.SPACES) }, selected = chosen == Section.SPACES)
    ToolButton(Ui.drawable.ic_description, stringResource(R.string.photos_paper), { onChoose(Section.PAPER) }, selected = chosen == Section.PAPER)
    ToolButton(Ui.drawable.ic_palette, stringResource(R.string.photos_style), { onChoose(Section.STYLE) }, selected = chosen == Section.STYLE)
    ToolButton(Ui.drawable.ic_add_a_photo, stringResource(R.string.photos_add), { onChoose(Section.ADD) }, selected = chosen == Section.ADD)
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleSmall)

@Composable
private fun LayoutSection(state: PhotosState, vm: PhotosViewModel, onLayout: () -> Unit) {
    val s = state.project.setup
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(Ui.drawable.ic_auto_awesome_mosaic, stringResource(R.string.photos_side_by_side), stringResource(R.string.photos_whole_photos_nothing_cut), s.arrange == Arrange.ROWS) { vm.change { it.with(s.copy(arrange = Arrange.ROWS, variant = 0)) } }
        Choice(Ui.drawable.ic_open_with, stringResource(R.string.photos_by_hand), stringResource(R.string.photos_drag_size_turn), s.arrange == Arrange.FREE) { vm.change { it.byHand() } }
        Choice(Ui.drawable.ic_grid_view, stringResource(R.string.photos_equal_boxes), stringResource(R.string.photos_tidy_grid), s.arrange == Arrange.GRID) { vm.change { it.with(s.copy(arrange = Arrange.GRID)) } }
        Choice(Ui.drawable.ic_aspect_ratio, stringResource(R.string.photos_exact_size), stringResource(R.string.photos_10_x_15_cm_passport), s.arrange == Arrange.SIZE) { vm.change { it.with(s.copy(arrange = Arrange.SIZE)) } }
        Choice(Ui.drawable.ic_id_card, stringResource(R.string.photos_cards_papers), stringResource(R.string.photos_rc_aadhaar_pan_layers), false, onLayout)
    }
    when (s.arrange) {
        Arrange.ROWS, Arrange.GRID -> {
            if (s.arrange == Arrange.ROWS && state.project.photos.size > 1) {
                BigButton(stringResource(R.string.photos_another_arrangement), { vm.change { it.with(it.setup.copy(variant = it.setup.variant + 1)) } }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_replay, tonal = true)
            }
            Heading(stringResource(R.string.photos_photos_each_page))
            val auto = stringResource(R.string.photos_automatic, PhotoLayout.usualCount(s.paper))
            Pills(COUNTS, s.perPage, { n -> vm.change { it.with(s.copy(perPage = n)) } }, { if (it == 0) auto else it.toString() })
            if (s.arrange == Arrange.GRID) FillSwitch(s, vm, stringResource(R.string.photos_fill_each_box))
            SwitchLine(stringResource(R.string.photos_turn_photos_get_larger_way), s.turnToFit, { v -> vm.change { it.with(s.copy(turnToFit = v)) } })
            Text(stringResource(R.string.photos_drag_photo_onto_another_one), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Arrange.SIZE -> SizeChoice(s, vm)
        Arrange.FREE -> {
            Note(stringResource(R.string.photos_drag_photo_move_pull_corner))
            BigButton(stringResource(R.string.photos_add_empty_page), vm::addPage, icon = Ui.drawable.ic_add, tonal = true)
        }
    }
}

@Composable
private fun FillSwitch(s: PhotoSetup, vm: PhotosViewModel, title: String) =
    SwitchLine(title, s.fillBoxes, { v -> vm.change { it.with(s.copy(fillBoxes = v)) } }, subtitle = stringResource(R.string.photos_cuts_off_edges_do_not))

@Composable
private fun Choice(icon: Int, title: String, subtitle: String, chosen: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.width(148.dp).clip(MaterialTheme.shapes.large).background(if (chosen) scheme.primaryContainer else scheme.surfaceContainer)
            .border(2.dp, if (chosen) scheme.primary else Color.Transparent, MaterialTheme.shapes.large).selectable(chosen, role = Role.RadioButton, onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Glyph(icon, tint = if (chosen) scheme.primary else scheme.onSurface)
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

private class PhotoSize(val name: String, val w: Float, val h: Float)

@Composable
private fun SizeChoice(s: PhotoSetup, vm: PhotosViewModel) {
    val sizes = listOf(
        PhotoSize(stringResource(R.string.photos_10_x_15_cm_4), 101.6f, 152.4f), PhotoSize(stringResource(R.string.photos_9_x_13_cm_3), 89f, 127f), PhotoSize(stringResource(R.string.photos_13_x_18_cm_5), 127f, 177.8f), PhotoSize(stringResource(R.string.photos_6_x_9_cm), 60f, 90f),
        PhotoSize(stringResource(R.string.photos_passport_35_x_45_mm), 35f, 45f), PhotoSize(stringResource(R.string.photos_stamp_20_x_25_mm), 20f, 25f), PhotoSize(stringResource(R.string.photos_square_5_x_5_cm), 50f, 50f),
    )
    var own by rememberSaveable { mutableStateOf(false) }
    Heading(stringResource(R.string.photos_size_each_photo))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sizes.forEach { z -> Pill(z.name, !own && s.sizeMm.first == z.w && s.sizeMm.second == z.h) { own = false; vm.change { it.with(s.copy(sizeMm = z.w to z.h)) } } }
        Pill(stringResource(R.string.photos_my_own_size), own) { own = true }
    }
    if (own) {
        Dial(stringResource(R.string.photos_width_mm, s.sizeMm.first.roundToInt()), s.sizeMm.first, 10f..300f, { v -> vm.change("w") { it.with(it.setup.copy(sizeMm = v to it.setup.sizeMm.second)) } })
        Dial(stringResource(R.string.photos_height_mm, s.sizeMm.second.roundToInt()), s.sizeMm.second, 10f..400f, { v -> vm.change("h") { it.with(it.setup.copy(sizeMm = it.setup.sizeMm.first to v)) } })
    }
    FillSwitch(s, vm, stringResource(R.string.photos_fill_exact_size))
    Text(stringResource(R.string.photos_get_photo_several_times_tap), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SpacesSection(state: PhotosState, vm: PhotosViewModel) {
    val s = state.project.setup
    Dial(stringResource(R.string.photos_space_between_photos_mm, s.gapMm.roundToInt()), s.gapMm, 0f..30f, { v -> vm.change("gap") { it.with(it.setup.copy(gapMm = v)) } })
    Dial(stringResource(R.string.photos_page_margin_mm, s.marginMm.roundToInt()), s.marginMm, 0f..40f, { v -> vm.change("margin") { it.with(it.setup.copy(marginMm = v)) } })
    if (state.edgeMm > s.marginMm) {
        Note(stringResource(R.string.photos_leaves_mm_white_at_every, state.printerName, state.edgeMm.roundToInt()), warning = true)
    }
    if (state.project.byHand) Text(stringResource(R.string.photos_photos_placed_by_hand_stay), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PaperSection(state: PhotosState, vm: PhotosViewModel) {
    val s = state.project.setup
    Pills(state.papers.take(MAX_PAPERS), state.papers.firstOrNull { it.sameSizeAs(s.paper) } ?: s.paper, { p -> vm.change { it.with(it.setup.copy(paper = p)) } }, { it.label })
    Heading(stringResource(R.string.photos_which_way_round))
    Pills(
        if (state.project.byHand) listOf(false, true) else listOf(null, false, true), s.landscape, { v -> vm.change { it.with(it.setup.copy(landscape = v)) } },
        { when (it) { null -> stringResource(R.string.photos_automatic_2); false -> stringResource(R.string.photos_upright); true -> stringResource(R.string.photos_sideways) } },
    )
}

private val INKS = listOf(Color.White, Color(0xFF14213D), Color.Black, Color(0xFFC62828), Color(0xFFB9006A), Color(0xFFE06A00), Color(0xFFFFD400), Color(0xFF1B7F4F), Color(0xFF00719E), Color(0xFF3F51B5))
private val PAPERS = listOf(Color.White, Color(0xFFFFF7E6), Color(0xFFFFE3EC), Color(0xFFE3F2FD), Color(0xFFE6F4EA), Color(0xFFEDE7F6), Color(0xFFFFF59D), Color(0xFF14213D), Color.Black)

@Composable
private fun Colours(colours: List<Color>, chosen: Int, onChoose: (Int) -> Unit) = ToolRow(gap = 10.dp) {
    colours.forEachIndexed { i, c ->
        val on = c.toArgb() == chosen
        val name = stringResource(R.string.photos_colour, i + 1)
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(c).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .selectable(on, role = Role.RadioButton) { onChoose(c.toArgb()) }.semantics { contentDescription = name },
        )
    }
}

@Composable
private fun StyleSection(state: PhotosState, vm: PhotosViewModel) {
    val s = state.project.setup
    Dial(stringResource(R.string.photos_round_corners_mm, s.cornerMm.roundToInt()), s.cornerMm, 0f..20f, { v -> vm.change("corner") { it.with(it.setup.copy(cornerMm = v)) } })
    Dial(stringResource(R.string.photos_frame_mm, s.borderMm.roundToInt()), s.borderMm, 0f..10f, { v -> vm.change("border") { it.with(it.setup.copy(borderMm = v)) } })
    if (s.borderMm > 0) {
        Heading(stringResource(R.string.photos_frame_colour))
        Colours(INKS, s.borderColor) { c -> vm.change { it.with(it.setup.copy(borderColor = c)) } }
    }
    Heading(stringResource(R.string.photos_page_colour))
    Colours(PAPERS, s.background) { c -> vm.change { it.with(it.setup.copy(background = c)) } }
    SwitchLine(stringResource(R.string.photos_cut_lines), s.cutLines, { v -> vm.change { it.with(it.setup.copy(cutLines = v)) } }, subtitle = stringResource(R.string.photos_fine_dashed_lines_around_each))
}

@Composable
private fun AddSection(state: PhotosState, vm: PhotosViewModel, bitmaps: Map<Int, Bitmap>, onPick: () -> Unit, onWords: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigButton(stringResource(R.string.photos_photos), onPick, Modifier.weight(1f), icon = Ui.drawable.ic_add_a_photo)
        BigButton(stringResource(R.string.photos_text), onWords, Modifier.weight(1f), icon = Ui.drawable.ic_text_fields, tonal = true)
    }
    if (state.project.photos.isNotEmpty()) Heading(stringResource(R.string.photos_pages))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.project.photos.forEachIndexed { i, p ->
            val shape = RoundedCornerShape(12.dp)
            val name = stringResource(R.string.photos_photo, i + 1)
            Box(Modifier.size(76.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(role = Role.Button) { vm.select(p.id) }.semantics { contentDescription = name }) {
                bitmaps[p.source]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

/** Tools for the photo or the words that are chosen. */
@Composable
private fun ThingTools(state: PhotosState, vm: PhotosViewModel, modifier: Modifier, onWords: (Long) -> Unit) {
    val id = state.selected ?: return
    val photo = state.project.photo(id)
    val place = state.project.placeOf(id) ?: return
    var exact by rememberSaveable(id) { mutableStateOf(false) }
    val loose = state.project.byHand || photo == null
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ToolRow(gap = 0.dp) {
            if (photo != null) PhotoTools(photo, vm) else ToolButton(Ui.drawable.ic_edit, stringResource(R.string.photos_change_text), { onWords(id) })
            ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.photos_copy), { vm.change { it.copying(id) } })
            ToolButton(Ui.drawable.ic_delete, stringResource(R.string.photos_delete), { vm.change { it.removing(id) } })
            if (loose) ToolButton(Ui.drawable.ic_straighten, stringResource(R.string.photos_size), { exact = !exact }, selected = exact) else ToolButton(Ui.drawable.ic_open_with, stringResource(R.string.photos_by_hand), { vm.change { it.byHand() } })
            ToolButton(Ui.drawable.ic_check, stringResource(R.string.photos_done), { vm.select(null) })
        }
        if (loose) {
            if (exact) ExactSize(id, place, vm) else LooseTools(id, photo != null, vm)
        }
    }
}

@Composable
private fun PhotoTools(p: PagePhoto, vm: PhotosViewModel) {
    var clearing by remember(p.id) { mutableStateOf(false) }
    if (clearing) {
        val picture by produceState<Bitmap?>(null, p.source) { value = vm.whole(p.source); if (value == null) clearing = false }
        picture?.let { CutOutScreen(it, { clearing = false }) { done, clear -> clearing = false; vm.cut(p.id, done, clear) } }
    }
    ToolButton(Ui.drawable.ic_background_replace, stringResource(R.string.photos_background), { clearing = true })
    ToolButton(Ui.drawable.ic_crop, stringResource(R.string.photos_crop_colour), { vm.open(p.id) })
    ToolButton(Ui.drawable.ic_rotate_right, stringResource(R.string.photos_turn), { vm.change { it.editing(p.id, p.edit.turnedRight()) } })
    ToolButton(Ui.drawable.ic_flip, stringResource(R.string.photos_mirror), { vm.change { it.editing(p.id, p.edit.mirrored()) } })
}

@Composable
private fun LooseTools(id: Long, photo: Boolean, vm: PhotosViewModel) = ToolRow(gap = 0.dp) {
    if (photo) {
        ToolButton(Ui.drawable.ic_flip_to_front, stringResource(R.string.photos_front), { vm.change { it.toFront(id) } })
        ToolButton(Ui.drawable.ic_flip_to_back, stringResource(R.string.photos_back), { vm.change { it.toBack(id) } })
    }
    ToolButton(Ui.drawable.ic_align_horizontal_center, stringResource(R.string.photos_centre_across), { vm.change { it.aligning(id, Align.CENTER) } })
    ToolButton(Ui.drawable.ic_align_vertical_center, stringResource(R.string.photos_centre_down), { vm.change { it.aligning(id, Align.MIDDLE) } })
    ToolButton(Ui.drawable.ic_arrow_back, stringResource(R.string.photos_left), { vm.change { it.aligning(id, Align.LEFT) } })
    ToolButton(Ui.drawable.ic_arrow_forward, stringResource(R.string.photos_right), { vm.change { it.aligning(id, Align.RIGHT) } })
    ToolButton(Ui.drawable.ic_arrow_upward, stringResource(R.string.photos_top), { vm.change { it.aligning(id, Align.TOP) } })
    ToolButton(Ui.drawable.ic_arrow_downward, stringResource(R.string.photos_bottom), { vm.change { it.aligning(id, Align.BOTTOM) } })
    ToolButton(Ui.drawable.ic_replay, stringResource(R.string.photos_straight), { vm.change { p -> p.placeOf(id)?.let { p.placing(id, it.copy(angle = 0f)) } ?: p } })
}

@Composable
private fun ExactSize(id: Long, place: Place, vm: PhotosViewModel) = Column(Modifier.padding(horizontal = 8.dp)) {
    val width = place.width / POINTS_PER_MM
    val height = place.height / POINTS_PER_MM
    Dial(stringResource(R.string.photos_width_mm_height_mm, width.roundToInt(), height.roundToInt()), width, 5f..420f, { v -> vm.change("size$id") { it.widening(id, v) } })
    val angle = ((place.angle % 360) + 360) % 360
    Dial(stringResource(R.string.photos_turned_by, angle.roundToInt()), angle, 0f..359f, { v -> vm.change("angle$id") { p -> p.placeOf(id)?.let { p.placing(id, it.copy(angle = v)) } ?: p } })
}

@Composable
private fun WordsDialog(old: PageWords?, onDismiss: () -> Unit, onDone: (String, Int, Boolean) -> Unit) {
    var text by rememberSaveable(old?.id) { mutableStateOf(old?.text.orEmpty()) }
    var color by rememberSaveable(old?.id) { mutableIntStateOf(old?.color ?: INKS[1].toArgb()) }
    var bold by rememberSaveable(old?.id) { mutableStateOf(old?.bold ?: true) }
    AlertDialog(
        onDismiss, title = { Text(if (old == null) stringResource(R.string.photos_add_text) else stringResource(R.string.photos_change_text)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.photos_any_language_works)) }, minLines = 2, shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text))
                Colours(INKS, color) { color = it }
                SwitchLine(stringResource(R.string.photos_bold_letters), bold, { bold = it })
            }
        },
        confirmButton = { Button({ onDone(text, color, bold) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.photos_ok)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.photos_cancel)) } },
    )
}

private const val MAX_PAPERS = 24
private val COUNTS = listOf(0, 1, 2, 3, 4, 5, 6, 8, 9, 12, 16, 20, 30)
