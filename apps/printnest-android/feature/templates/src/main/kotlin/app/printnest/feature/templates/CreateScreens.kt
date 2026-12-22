package app.printnest.feature.templates

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.model.Papers
import app.printnest.core.ui.Art
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.Pills
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.halftone
import app.printnest.render.create.CardDesign
import app.printnest.render.create.CardDetails
import app.printnest.render.create.CodeKind
import app.printnest.render.create.LabelLayout
import app.printnest.render.create.PassportSize
import app.printnest.render.create.PostcardDesign
import app.printnest.render.create.RuledKind
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

@Composable
private fun nameOf(maker: Maker): String = when (maker) {
    Maker.PASSPORT -> stringResource(R.string.templates_passport_photos)
    Maker.ID_CARD -> stringResource(R.string.templates_id_card_copy)
    Maker.COLLAGE -> stringResource(R.string.templates_collage)
    Maker.CARDS -> stringResource(R.string.templates_business_cards)
    Maker.CALENDAR -> stringResource(R.string.templates_calendar)
    Maker.LABELS -> stringResource(R.string.templates_labels_codes)
    Maker.POSTCARD -> stringResource(R.string.templates_postcard)
    Maker.PAPER -> stringResource(R.string.templates_lined_paper)
    Maker.BANNER -> stringResource(R.string.templates_banner)
    Maker.CONTACTS -> stringResource(R.string.templates_contact_list)
}

private fun iconOf(maker: Maker): Int = when (maker) {
    Maker.PASSPORT -> Ui.drawable.ic_id_card
    Maker.ID_CARD -> Ui.drawable.ic_badge
    Maker.COLLAGE -> Ui.drawable.ic_dashboard
    Maker.CARDS -> Ui.drawable.ic_contacts
    Maker.CALENDAR -> Ui.drawable.ic_calendar_month
    Maker.LABELS -> Ui.drawable.ic_qr_code_2
    Maker.POSTCARD -> Ui.drawable.ic_mail
    Maker.PAPER -> Ui.drawable.ic_menu_book
    Maker.BANNER -> Ui.drawable.ic_campaign
    Maker.CONTACTS -> Ui.drawable.ic_call
}

@Composable
private fun blurbOf(maker: Maker): String = when (maker) {
    Maker.PASSPORT -> stringResource(R.string.templates_exact_sizes_cut_lines)
    Maker.ID_CARD -> stringResource(R.string.templates_both_sides_one_page)
    Maker.COLLAGE -> stringResource(R.string.templates_1_9_photos_per_sheet)
    Maker.CARDS -> stringResource(R.string.templates_four_designs_ten_per_page)
    Maker.CALENDAR -> stringResource(R.string.templates_any_month_photo)
    Maker.LABELS -> stringResource(R.string.templates_text_qr_codes_barcodes)
    Maker.POSTCARD -> stringResource(R.string.templates_picture_words)
    Maker.PAPER -> stringResource(R.string.templates_lines_grids_planners_music)
    Maker.BANNER -> stringResource(R.string.templates_huge_letters_across_sheets)
    Maker.CONTACTS -> stringResource(R.string.templates_names_numbers_paper)
}

@Composable
fun CreateScreen(padding: PaddingValues, onOpen: (String) -> Unit) {
    val tiles = LocalExtras.current.tiles
    LazyVerticalGrid(
        GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(stringResource(R.string.templates_create), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.templates_ready_made_pages_printed_at), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Illustration(Art.CREATE, Modifier.size(150.dp, 106.dp))
            }
        }
        items(Maker.entries, key = { it.id }) { maker ->
            val (container, content) = tiles[maker.ordinal % tiles.size]
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(container).halftone(lerp(container, content, 0.13f), 11.dp).clickable(role = Role.Button) { onOpen(maker.id) }.padding(16.dp).heightIn(min = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Badge(iconOf(maker), content, container, size = 46.dp)
                Column {
                    Text(nameOf(maker), style = MaterialTheme.typography.titleLarge, color = content)
                    Text(blurbOf(maker), style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.86f))
                }
            }
        }
    }
}

@Composable
fun MakerScreen(onBack: () -> Unit, onReady: (String) -> Unit, viewModel: MakerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = nameOf(state.maker)
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onReady(it) } }
    val image by produceState<Bitmap?>(null, state.copy(busy = false, ready = null, error = null)) { value = viewModel.preview(state) }
    Scaffold(
        topBar = { TopBar(title, onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                BigButton(stringResource(R.string.templates_continue_print), { viewModel.finish(title) }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), enabled = state.complete && !state.busy, icon = Ui.drawable.ic_print_fill)
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(300.dp).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                val shown = image
                when {
                    state.busy -> CircularProgressIndicator()
                    shown != null -> Image(shown.asImageBitmap(), stringResource(R.string.templates_preview_first_page), Modifier.shadow(8.dp, MaterialTheme.shapes.extraSmall).background(Color.White), contentScale = ContentScale.Fit)
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Illustration(Art.CREATE, Modifier.size(230.dp, 163.dp))
                        Text(hintFor(state.maker), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Form(state, viewModel)
        }
    }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.templates_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@Composable
private fun hintFor(maker: Maker): String = when (maker) {
    Maker.PASSPORT -> stringResource(R.string.templates_choose_clear_photo_plain_background)
    Maker.ID_CARD -> stringResource(R.string.templates_choose_front_then_back)
    Maker.COLLAGE -> stringResource(R.string.templates_choose_photos_begin)
    Maker.CARDS -> stringResource(R.string.templates_type_name_see_card)
    Maker.LABELS -> stringResource(R.string.templates_type_one_label_each_line)
    Maker.BANNER -> stringResource(R.string.templates_type_few_words)
    else -> ""
}

@Composable
private fun Form(s: MakerState, vm: MakerViewModel) {
    when (s.maker) {
        Maker.PASSPORT -> {
            Pictures(s, vm, single = true)
            Panel {
                Heading(stringResource(R.string.templates_photo_size))
                Pills(PassportSize.ALL, s.passport, { v -> vm.change { it.copy(passport = v) } }, { it.label })
                Count(stringResource(R.string.templates_how_many), s.copies, 1..60) { v -> vm.change { it.copy(copies = v) } }
                SwitchLine(stringResource(R.string.templates_thin_black_border), s.border, { v -> vm.change { it.copy(border = v) } })
                PaperPills(s, vm, listOf(Papers.PHOTO_4X6, Papers.A4, Papers.LETTER, Papers.PHOTO_5X7))
            }
            Note(stringResource(R.string.templates_print_at_actual_size_rules))
        }
        Maker.ID_CARD -> {
            Pictures(s, vm, single = false)
            Panel {
                SwitchLine(stringResource(R.string.templates_make_1_5_times_larger), s.enlarge, { v -> vm.change { it.copy(enlarge = v) } }, subtitle = stringResource(R.string.templates_real_size_85_6_x))
                PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER, Papers.A5))
            }
        }
        Maker.COLLAGE -> {
            Pictures(s, vm, single = false)
            Panel {
                Heading(stringResource(R.string.templates_photos_each_sheet))
                Pills(listOf(1, 2, 4, 6, 9), s.perSheet, { v -> vm.change { it.copy(perSheet = v) } }, { it.toString() })
                Text(stringResource(R.string.templates_space_between_mm, s.gapMm.roundToInt()))
                Slider(s.gapMm, { v -> vm.change { it.copy(gapMm = v) } }, valueRange = 0f..15f)
                SwitchLine(stringResource(R.string.templates_fill_each_space), s.fill, { v -> vm.change { it.copy(fill = v) } }, subtitle = stringResource(R.string.templates_off_shows_whole_photo_white))
                SwitchLine(stringResource(R.string.templates_round_corners), s.rounded, { v -> vm.change { it.copy(rounded = v) } }, enabled = s.fill)
                PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER, Papers.PHOTO_4X6, Papers.PHOTO_5X7, Papers.A5))
            }
        }
        Maker.CARDS -> CardForm(s, vm)
        Maker.CALENDAR -> CalendarForm(s, vm)
        Maker.LABELS -> LabelForm(s, vm)
        Maker.POSTCARD -> {
            Pictures(s, vm, single = true)
            Panel {
                Heading(stringResource(R.string.templates_design))
                Pills(PostcardDesign.entries, s.postcard, { v -> vm.change { it.copy(postcard = v) } }, { it.label })
                Field(stringResource(R.string.templates_title), s.title) { v -> vm.change { it.copy(title = v) } }
                if (s.postcard == PostcardDesign.STRIP) Field(stringResource(R.string.templates_message), s.message, lines = 4) { v -> vm.change { it.copy(message = v) } }
                Colours(s, vm)
                PaperPills(s, vm, listOf(Papers.POSTCARD, Papers.PHOTO_4X6, Papers.A6, Papers.A5, Papers.A4))
            }
        }
        Maker.PAPER -> Panel {
            Heading(stringResource(R.string.templates_pattern))
            Pills(RuledKind.entries, s.ruled, { v -> vm.change { it.copy(ruled = v) } }, { it.label })
            Field(stringResource(R.string.templates_heading_optional), s.title) { v -> vm.change { it.copy(title = v) } }
            Colours(s, vm)
            PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER, Papers.A5, Papers.A3))
        }
        Maker.BANNER -> Panel {
            Field(stringResource(R.string.templates_words), s.title) { v -> vm.change { it.copy(title = v.take(80)) } }
            Colours(s, vm)
            PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER, Papers.A3))
            Text(stringResource(R.string.templates_cut_along_thin_line_each), style = MaterialTheme.typography.bodyMedium)
        }
        Maker.CONTACTS -> PermissionGate(listOf(Manifest.permission.READ_CONTACTS), stringResource(R.string.templates_print_contacts), stringResource(R.string.templates_printnest_reads_contacts_only_put)) {
            LaunchedEffect(Unit) { vm.loadContacts() }
            ContactForm(s, vm)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, shape = MaterialTheme.shapes.medium)

@Composable
private fun Count(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Stepper(value, onChange, range, label)
}

@Composable
private fun PaperPills(s: MakerState, vm: MakerViewModel, papers: List<app.printnest.core.model.PaperSize>) {
    Heading(stringResource(R.string.templates_paper))
    Pills(papers, s.paper, { v -> vm.change { it.copy(paper = v) } }, { it.label })
}

private val COLOURS = listOf(Color(0xFF00719E), Color(0xFFB9006A), Color(0xFFE06A00), Color(0xFF1B7F4F), Color(0xFF3F51B5), Color(0xFFC62828), Color(0xFF14213D))

@Composable
private fun Colours(s: MakerState, vm: MakerViewModel) {
    Heading(stringResource(R.string.templates_colour))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        COLOURS.forEachIndexed { i, c ->
            val argb = android.graphics.Color.rgb((c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt())
            val chosen = s.color == argb
            val name = stringResource(R.string.templates_colour_2, i + 1)
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c).then(if (chosen) Modifier.border(4.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .selectable(chosen, role = Role.RadioButton) { vm.change { it.copy(color = argb) } }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { if (chosen) Glyph(Ui.drawable.ic_check, tint = Color.White) }
        }
    }
}

@Composable
private fun Pictures(s: MakerState, vm: MakerViewModel, single: Boolean) {
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(36)) { vm.addPictures(it) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addPictures(listOf(it)) } }
    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val room = s.maker != Maker.ID_CARD || s.pictures.size < 2
    Panel {
        if (s.pictures.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                s.pictures.forEachIndexed { i, b ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(b.asImageBitmap(), stringResource(R.string.templates_picture, i + 1), Modifier.size(84.dp).aspectRatio(1f).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
                        Row {
                            androidx.compose.material3.IconButton({ vm.turn(i) }) { Glyph(Ui.drawable.ic_rotate_right, size = 20.dp, label = stringResource(R.string.templates_turn_picture, i + 1)) }
                            androidx.compose.material3.IconButton({ vm.removePicture(i) }) { Glyph(Ui.drawable.ic_close, size = 20.dp, label = stringResource(R.string.templates_remove_picture, i + 1)) }
                        }
                    }
                }
            }
        }
        val label = when { s.pictures.isEmpty() && s.maker == Maker.ID_CARD -> stringResource(R.string.templates_choose_front); s.maker == Maker.ID_CARD -> stringResource(R.string.templates_choose_back); single && s.pictures.isNotEmpty() -> stringResource(R.string.templates_change_photo); single -> stringResource(R.string.templates_choose_photo); else -> stringResource(R.string.templates_add_photos) }
        if (room) BigButton(label, { if (single || s.maker == Maker.ID_CARD) one.launch(request) else many.launch(request) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo, tonal = s.pictures.isNotEmpty())
    }
}

@Composable
private fun CardForm(s: MakerState, vm: MakerViewModel) {
    fun edit(change: (CardDetails) -> CardDetails) = vm.change { it.copy(card = change(it.card)) }
    Panel {
        Heading(stringResource(R.string.templates_design))
        Pills(CardDesign.entries, s.cardDesign, { v -> vm.change { it.copy(cardDesign = v) } }, { it.label })
        Colours(s, vm)
    }
    Panel {
        Field(stringResource(R.string.templates_name), s.card.name) { v -> edit { it.copy(name = v) } }
        Field(stringResource(R.string.templates_job_or_role), s.card.role) { v -> edit { it.copy(role = v) } }
        Field(stringResource(R.string.templates_organisation), s.card.organisation) { v -> edit { it.copy(organisation = v) } }
        Field(stringResource(R.string.templates_phone), s.card.phone) { v -> edit { it.copy(phone = v) } }
        Field(stringResource(R.string.templates_email), s.card.email) { v -> edit { it.copy(email = v) } }
        Field(stringResource(R.string.templates_website), s.card.website) { v -> edit { it.copy(website = v) } }
        Field(stringResource(R.string.templates_address), s.card.address, lines = 2) { v -> edit { it.copy(address = v) } }
        Count(stringResource(R.string.templates_how_many), s.copies, 1..99) { v -> vm.change { it.copy(copies = v) } }
        PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER))
    }
}

@Composable
private fun CalendarForm(s: MakerState, vm: MakerViewModel) {
    val locale = LocalConfiguration.current.locales[0]
    Pictures(s, vm, single = true)
    Panel {
        Heading(stringResource(R.string.templates_first_month))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton({ vm.change { it.copy(month = it.month.minusMonths(1)) } }) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.templates_month_before)) }
            Text("${s.month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)} ${s.month.year}", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            androidx.compose.material3.IconButton({ vm.change { it.copy(month = it.month.plusMonths(1)) } }) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.templates_next_month)) }
        }
        Pills(listOf(1, 3, 6, 12), s.monthCount, { v -> vm.change { it.copy(monthCount = v) } }, { if (it == 1) stringResource(R.string.templates_1_month) else stringResource(R.string.templates_months, it) })
        Heading(stringResource(R.string.templates_week_starts))
        Pills(listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.SATURDAY), s.weekStart, { v -> vm.change { it.copy(weekStart = v) } }, { it.getDisplayName(TextStyle.FULL, locale) })
        Colours(s, vm)
        PaperPills(s, vm, listOf(Papers.A4, Papers.LETTER, Papers.A3, Papers.A5))
    }
}

@Composable
private fun LabelForm(s: MakerState, vm: MakerViewModel) {
    Panel {
        Field(stringResource(R.string.templates_one_label_each_line), s.message, lines = 4) { v -> vm.change { it.copy(message = v) } }
        s.badEntry?.let { Note(if (s.code == CodeKind.EAN_13) stringResource(R.string.templates_not_valid_ean_13_number, it) else stringResource(R.string.templates_cannot_written_as_code, it), warning = true) }
        Heading(stringResource(R.string.templates_code))
        Pills(CodeKind.entries, s.code, { v -> vm.change { it.copy(code = v) } }, { it.label })
        Heading(stringResource(R.string.templates_label_sheet))
        Pills(LabelLayout.ALL, s.layout, { v -> vm.change { it.copy(layout = v) } }, { it.label })
        SwitchLine(stringResource(R.string.templates_fill_whole_sheet), s.fillSheet, { v -> vm.change { it.copy(fillSheet = v) } }, subtitle = stringResource(R.string.templates_repeats_labels_until_sheet_full))
    }
}

@Composable
private fun ContactForm(s: MakerState, vm: MakerViewModel) {
    val list = s.contacts
    if (list == null) {
        CircularProgressIndicator()
        return
    }
    if (list.isEmpty()) {
        Note(stringResource(R.string.templates_there_no_contacts_phone_number))
        return
    }
    Panel {
        Field(stringResource(R.string.templates_heading), s.title) { v -> vm.change { it.copy(title = v) } }
        Colours(s, vm)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.templates_chosen, list.count { it.chosen }, list.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            val all = list.all { it.chosen }
            TextButton({ vm.change { m -> m.copy(contacts = m.contacts?.map { it.copy(chosen = !all) }) } }) { Text(if (all) stringResource(R.string.templates_clear_all) else stringResource(R.string.templates_choose_all)) }
        }
        ContactRows(list.take(MAX_ROWS), vm)
        if (list.size > MAX_ROWS) Text(stringResource(R.string.templates_first_listed_here_all_chosen, MAX_ROWS), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ColumnScope.ContactRows(list: List<Contact>, vm: MakerViewModel) = list.forEach { c ->
    Line(
        c.row.name, subtitle = c.row.phones.joinToString(), trailing = { Checkbox(c.chosen, null) },
        onClick = { vm.change { m -> m.copy(contacts = m.contacts?.map { if (it.id == c.id) it.copy(chosen = !it.chosen) else it }) } },
    )
}

private const val MAX_ROWS = 300
