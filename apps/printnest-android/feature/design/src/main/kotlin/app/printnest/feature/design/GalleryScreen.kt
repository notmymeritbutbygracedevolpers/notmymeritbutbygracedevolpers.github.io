package app.printnest.feature.design

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.camera.Brought
import app.printnest.core.camera.PictureSheet
import app.printnest.core.design.CalendarStyle
import app.printnest.core.design.CardSheets
import app.printnest.core.design.Design
import app.printnest.core.design.Guide
import app.printnest.core.design.Memorials
import app.printnest.core.design.MonthWords
import app.printnest.core.design.Passports
import app.printnest.core.design.PostStyle
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.design.Tributes
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.CropShape
import app.printnest.core.parts.CutOutScreen
import app.printnest.core.parts.PeopleSheet
import app.printnest.core.parts.Step
import app.printnest.core.parts.Steps
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.Quad
import java.text.DateFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

/** Templates of one kind, with the few questions that have to be answered first. */
@Composable
fun GalleryScreen(onBack: () -> Unit, onOpen: (String) -> Unit, viewModel: GalleryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onOpen(it) } }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val title = when (state.kind) { Kind.MEMORIAL -> stringResource(R.string.design_funeral_cards); Kind.CALENDAR -> stringResource(R.string.design_calendar); Kind.POST -> stringResource(R.string.design_addresses); Kind.CARDS -> stringResource(R.string.design_copies_cards_papers); Kind.PASSPORT -> stringResource(R.string.design_passport_photos); Kind.MINE -> stringResource(R.string.design_my_designs) }
    Scaffold(topBar = { TopBar(title, onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.kind) {
                Kind.MEMORIAL -> memorials(state, viewModel)
                Kind.CALENDAR -> calendars(state, viewModel)
                Kind.POST -> post(state, viewModel)
                Kind.CARDS -> cards(viewModel)
                Kind.PASSPORT -> passport(state, viewModel)
                Kind.MINE -> Unit
            }
            mine(state, viewModel, onOpen)
        }
        if (state.busy) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.design_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** The paper that a design is made for. */
@Composable
private fun PaperChoice(sheets: List<Sheet>, state: GalleryState, viewModel: GalleryViewModel, turn: Boolean = true) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { sheets.forEach { s -> Pill(s.label, s == state.sheet) { viewModel.change { it.copy(sheet = s) } } } }
    if (turn) Pills(listOf(false, true), state.turned, { v -> viewModel.change { it.copy(turned = v) } }, { if (it) stringResource(R.string.design_sideways) else stringResource(R.string.design_upright) })
}

@Composable
private fun Sample(key: String, label: String, sheet: Sheet, viewModel: GalleryViewModel, make: () -> Design, onClick: () -> Unit) {
    val picture by produceState<Bitmap?>(null, key) { value = viewModel.sample(key, make) }
    Tile(picture, label, sheet.width / sheet.height, onClick)
}

@Composable
private fun Tile(picture: Bitmap?, label: String, ratio: Float, onClick: () -> Unit, extra: (@Composable () -> Unit)? = null) = Column(Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.fillMaxWidth().aspectRatio(ratio.coerceIn(0.4f, 2.6f)).shadow(3.dp, MaterialTheme.shapes.small).clip(MaterialTheme.shapes.small).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)) {
        picture?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
    }
    Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    extra?.invoke()
}

private fun LazyGridScope.memorials(state: GalleryState, viewModel: GalleryViewModel) {
    wide("paper") { Panel { PaperChoice(Sheets.CARDS, state, viewModel) } }
    wide("real-title") { SectionTitle(stringResource(R.string.design_real_frames_flowers)) }
    items(Tributes.ALL, key = { it.id }) { t -> Sample("${t.id}|${state.paper}", t.label, state.paper, viewModel, { t.on(state.paper) }) { viewModel.create(t.on(state.paper).copy(name = t.label)) } }
    wide("drawn-title") { SectionTitle(stringResource(R.string.design_drawn_cards)) }
    items(Memorials.ALL, key = { it.id }) { t -> Sample("${t.id}|${state.paper}", t.label, state.paper, viewModel, { t.on(state.paper) }) { viewModel.create(t.on(state.paper).copy(name = t.label)) } }
}

private fun LazyGridScope.calendars(state: GalleryState, viewModel: GalleryViewModel) {
    wide("plan") { Panel { CalendarQuestions(state, viewModel) } }
    items(CalendarStyle.entries, key = { it.name }) { style ->
        Sample("${style.name}|${state.paper}|${state.plan}|${state.holidays}", style.label, state.paper, viewModel, { viewModel.calendar(style) }) { viewModel.create(viewModel.calendar(style)) }
    }
}

@Composable
private fun ColumnScope.CalendarQuestions(state: GalleryState, viewModel: GalleryViewModel) {
    val plan = state.plan
    val names = remember { DateFormatSymbols.getInstance(Locale.ENGLISH).shortMonths.take(12) }
    fun set(p: app.printnest.core.design.CalendarPlan) = viewModel.change { it.copy(plan = p) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.design_year), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Stepper(plan.year, { set(plan.copy(year = it)) }, 1900..2199, stringResource(R.string.design_year))
    }
    Text(stringResource(R.string.design_how_many_months), style = MaterialTheme.typography.titleMedium)
    Pills(listOf(12, 6, 3, 1, 24), plan.months, { set(plan.copy(months = it, perPage = minOf(plan.perPage, it))) }, { when (it) { 12 -> stringResource(R.string.design_whole_year); 24 -> stringResource(R.string.design_two_years); 1 -> stringResource(R.string.design_1_month); else -> stringResource(R.string.design_months, it) } })
    Text(stringResource(R.string.design_first_month), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { names.forEachIndexed { i, n -> Pill(n, plan.firstMonth == i + 1) { set(plan.copy(firstMonth = i + 1)) } } }
    Text(stringResource(R.string.design_months_each_page), style = MaterialTheme.typography.titleMedium)
    Pills(listOf(1, 2, 3, 4, 6, 12), plan.perPage, { set(plan.copy(perPage = it)) }, { it.toString() }, enabled = { it <= plan.months })
    Text(stringResource(R.string.design_paper), style = MaterialTheme.typography.titleMedium)
    PaperChoice(Sheets.CALENDARS, state, viewModel)
    Pills(MonthWords.entries, plan.words, { set(plan.copy(words = it)) }, { it.label })
    Pills(listOf(7, 1), plan.weekStart, { set(plan.copy(weekStart = it)) }, { if (it == 7) stringResource(R.string.design_week_starts_sunday) else stringResource(R.string.design_week_starts_monday) })
    SwitchLine(stringResource(R.string.design_holidays_never_move), state.holidays, { v -> viewModel.change { it.copy(holidays = v) } }, subtitle = stringResource(R.string.design_republic_day_christmas_others_add))
}

private fun LazyGridScope.post(state: GalleryState, viewModel: GalleryViewModel) {
    wide("post") { Panel { PostQuestions(state, viewModel) } }
    if (state.columns == 0) items(PostStyle.entries, key = { it.name }) { style ->
        // Before anything is typed, example words show what each style looks like. They are only in this small picture.
        val from = state.from.ifBlank { stringResource(R.string.design_name_house_street_town_pin) }
        val to = state.everybody.firstOrNull() ?: stringResource(R.string.design_name_house_street_town_pin_2)
        val make = { app.printnest.core.design.Post.make(from, listOf(to), style, state.paper) }
        Sample("post|${style.name}|${state.paper}|$from|$to", style.label, state.paper, viewModel, make) { viewModel.change { it.copy(postStyle = style) }; viewModel.create(viewModel.post().copy(name = "Address")) }
    } else wide("labels") { BigButton(stringResource(R.string.design_make_labels), { viewModel.create(viewModel.post()) }, Modifier.fillMaxWidth(), enabled = state.everybody.isNotEmpty(), icon = Ui.drawable.ic_check) }
}

@Composable
private fun ColumnScope.PostQuestions(state: GalleryState, viewModel: GalleryViewModel) {
    var people by remember { mutableStateOf(false) }
    fun type(text: String) = viewModel.change { it.copy(draft = text) }
    OutlinedTextField(state.from, { v -> viewModel.change { it.copy(from = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_from_address_kept_next_time)) }, minLines = 2, shape = MaterialTheme.shapes.large)
    state.to.forEachIndexed { i, t ->
        Line(t.lines().first(), subtitle = t.lines().drop(1).joinToString(", "), leading = { Glyph(Ui.drawable.ic_mail) }, trailing = { IconButton({ viewModel.change { s -> s.copy(to = s.to.filterIndexed { n, _ -> n != i }) } }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.design_remove)) } })
    }
    OutlinedTextField(
        state.draft, ::type, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_name_address)) }, minLines = 3, shape = MaterialTheme.shapes.large,
        trailingIcon = { IconButton({ people = true }) { Glyph(Ui.drawable.ic_contacts, label = stringResource(R.string.design_pick_from_contacts)) } },
    )
    BigButton(stringResource(R.string.design_add_address), { viewModel.change { it.copy(to = it.everybody, draft = "") } }, Modifier.fillMaxWidth(), enabled = state.draft.isNotBlank(), icon = Ui.drawable.ic_add, tonal = true)
    Text(stringResource(R.string.design_paper), style = MaterialTheme.typography.titleMedium)
    Pills(listOf(0, 2, 3), state.columns, { v -> viewModel.change { it.copy(columns = v) } }, { if (it == 0) stringResource(R.string.design_one_address_each_paper) else stringResource(R.string.design_labels_side_by_side_a4, it) })
    if (state.columns == 0) PaperChoice(Sheets.POST, state, viewModel)
    if (people) PeopleSheet(stringResource(R.string.design_whom_do_write), null, { people = false }) { p -> type(listOf(state.draft, p.name, tr0(p.number)).filter { it.isNotBlank() }.joinToString("\n")); people = false }
}

private fun tr0(number: String): String = if (number.isBlank()) "" else "Ph: $number"

private fun LazyGridScope.cards(viewModel: GalleryViewModel) {
    wide("steps") { Steps(listOf(Step(Guide.CAMERA, stringResource(R.string.design_pick_layout_then_take_or)), Step(Guide.CROP, stringResource(R.string.design_cut_each_one_edge_card)), Step(Guide.CLEAN, stringResource(R.string.design_make_paper_white_letters_dark)), Step(Guide.PRINT, stringResource(R.string.design_print_or_save_as_pdf)))) }
    items(CardSheets.ALL, key = { it.id }) { t -> Sample(t.id, t.label, Sheets.A4, viewModel, { t.on(Sheets.A4) }) { viewModel.create(t.on(Sheets.A4).copy(name = t.label)) } }
}

private fun LazyGridScope.passport(state: GalleryState, viewModel: GalleryViewModel) {
    wide("guide") { Steps(listOf(Step(Guide.CAMERA, stringResource(R.string.design_look_straight_into_camera_good)), Step(Guide.CROP, stringResource(R.string.design_head_middle_some_room_above)), Step(Guide.CLEAN, stringResource(R.string.design_choose_colour_behind_head)), Step(Guide.PHOTO_SHEET, stringResource(R.string.design_choose_how_many)), Step(Guide.CUT, stringResource(R.string.design_print_cut_along_lines)))) }
    wide("size") { Panel { PassportQuestions(state, viewModel) } }
}

@Composable
private fun ColumnScope.PassportQuestions(state: GalleryState, viewModel: GalleryViewModel) {
    var asking by remember { mutableStateOf(false) }
    var brought by remember { mutableStateOf<Brought?>(null) }
    var upright by remember { mutableStateOf<Bitmap?>(null) }
    val most = Passports.room(state.pass, state.sheet)
    Text(stringResource(R.string.design_size_photo), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Passports.SIZES.forEach { s -> Pill("${s.label} ${s.hint}", s == state.pass) { viewModel.change { it.copy(pass = s) } } } }
    Text(stringResource(R.string.design_paper), style = MaterialTheme.typography.titleMedium)
    PaperChoice(listOf(Sheets.CARD_4X6, Sheets.A4, Sheets.PHOTO_5X7, Sheets.A5), state, viewModel, turn = false)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.design_how_many_fit_one_paper, most), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Stepper(state.number, { v -> viewModel.change { it.copy(count = v) } }, 1..200, stringResource(R.string.design_how_many))
    }
    Pill(stringResource(R.string.design_fill_paper), state.count == 0, icon = Ui.drawable.ic_grid_view) { viewModel.change { it.copy(count = 0) } }
    SwitchLine(stringResource(R.string.design_thin_line_around_each_photo), state.border, { v -> viewModel.change { it.copy(border = v) } })
    OutlinedTextField(state.caption, { v -> viewModel.change { it.copy(caption = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_name_date_below_if_exam)) }, singleLine = true, shape = MaterialTheme.shapes.large)
    BigButton(stringResource(R.string.design_choose_photo), { asking = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo)
    if (asking) PictureSheet(stringResource(R.string.design_photo_sheet), viewModel.supplies, { asking = false }, many = false, face = true) { asking = false; brought = it }
    brought?.let { from ->
        val picture by produceState<Bitmap?>(null, from) {
            value = viewModel.picture(from)
            // What could not be read is told by the app. The question simply closes, and another photo can be chosen.
            if (value == null) brought = null
        }
        picture?.let { b ->
            val ratio = state.pass.width / state.pass.height
            val shapes = listOf(CropShape(state.pass.hint, ratio), CropShape(stringResource(R.string.design_free), 0f))
            CropScreen(b, centred(b, ratio), shapes, { q, turns -> brought = null; upright = cut(b, q, turns) }, { brought = null }, canSlant = false, locked = shapes[0])
        }
    }
    upright?.let { photo ->
        // The wall behind the head can become white, blue or any other colour.
        CutOutScreen(photo, { upright = null }, Color.White.toArgb(), { upright = null; viewModel.createPassport(photo) }) { done, _ -> upright = null; viewModel.createPassport(done) }
    }
}

/** The largest cut of the right shape in the middle of the photo. */
private fun centred(b: Bitmap, ratio: Float): Quad {
    val aspect = b.width / b.height.toFloat()
    val w = if (aspect > ratio) ratio / aspect else 1f
    val h = if (aspect > ratio) 1f else aspect / ratio
    val x = (1 - w) / 2
    val y = (1 - h) / 2
    return Quad(listOf(x, x + w, x + w, x), listOf(y, y, y + h, y + h))
}

internal fun cut(b: Bitmap, q: Quad, turns: Int): Bitmap {
    val part = ImageTools.apply(b.copy(Bitmap.Config.ARGB_8888, false), ImageEdit(0, q.xs.min(), q.ys.min(), q.xs.max(), q.ys.max()))
    return ImageTools.apply(part, ImageEdit(quarterTurns = turns))
}

private fun LazyGridScope.mine(state: GalleryState, viewModel: GalleryViewModel, onOpen: (String) -> Unit) {
    val prefix = when (state.kind) { Kind.CALENDAR -> "calendar"; Kind.PASSPORT -> "passport"; Kind.CARDS -> "card-"; else -> "" }
    val known = (Memorials.ALL + Tributes.ALL).map { it.id }.toSet()
    val shown = state.saved.filter { s ->
        when (state.kind) {
            Kind.MINE -> true
            Kind.MEMORIAL -> s.template in known
            Kind.POST -> s.template == "labels" || s.template.startsWith("post") || s.template.startsWith("address")
            Kind.CARDS -> s.template.startsWith(prefix) || s.template == "papers"
            else -> s.template.startsWith(prefix)
        }
    }
    if (shown.isNotEmpty()) wide("mine-title") { SectionTitle(stringResource(R.string.design_made_before)) }
    if (shown.isEmpty() && state.kind == Kind.MINE) wide("nothing") { Text(stringResource(R.string.design_everything_make_kept_here), style = MaterialTheme.typography.bodyLarge) }
    items(shown, key = { "mine" + it.id }) { s ->
        val picture by produceState<Bitmap?>(null, s.id, s.modified) { value = viewModel.picture(s) }
        var going by remember { mutableStateOf(false) }
        if (going) AskFirst(stringResource(R.string.design_delete_design), s.name, stringResource(R.string.design_delete), { going = false }) { viewModel.delete(s.id) }
        Tile(picture, s.name, picture?.let { it.width / it.height.toFloat() } ?: 0.7f, { onOpen(s.id) }) {
            Row {
                IconButton({ viewModel.copy(s.id) }) { Glyph(Ui.drawable.ic_content_copy, label = stringResource(R.string.design_copy)) }
                IconButton({ going = true }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.design_delete)) }
            }
        }
    }
}

/** Millimetres and the dots that a picture needs to look sharp there. */
internal fun dots(mm: Float): Int = (mm / 25.4f * 300).roundToInt()
