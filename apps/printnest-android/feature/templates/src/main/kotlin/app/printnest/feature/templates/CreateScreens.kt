package app.printnest.feature.templates

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import androidx.compose.ui.layout.ContentScale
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
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Line
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.Pills
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TabArrow
import app.printnest.core.ui.TileGrid
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isCramped
import app.printnest.core.ui.isSideways
import app.printnest.render.create.CardDesign
import app.printnest.render.create.CardDetails
import app.printnest.render.create.CodeKind
import app.printnest.render.create.LabelLayout
import app.printnest.render.create.LabelLook
import app.printnest.render.create.PostcardDesign
import app.printnest.render.create.RuledKind
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

@Composable
private fun nameOf(maker: Maker): String = when (maker) {
    Maker.CARDS -> stringResource(R.string.templates_business_cards)
    Maker.LABELS -> stringResource(R.string.templates_labels_codes)
    Maker.POSTCARD -> stringResource(R.string.templates_postcard)
    Maker.PAPER -> stringResource(R.string.templates_lined_paper)
    Maker.BANNER -> stringResource(R.string.templates_banner)
    Maker.CONTACTS -> stringResource(R.string.templates_contact_list)
}

private fun iconOf(maker: Maker): Int = when (maker) {
    Maker.CARDS -> Ui.drawable.ic_contacts
    Maker.LABELS -> Ui.drawable.ic_qr_code_2
    Maker.POSTCARD -> Ui.drawable.ic_photo_prints
    Maker.PAPER -> Ui.drawable.ic_menu_book
    Maker.BANNER -> Ui.drawable.ic_campaign
    Maker.CONTACTS -> Ui.drawable.ic_call
}

@Composable
private fun blurbOf(maker: Maker): String = when (maker) {
    Maker.CARDS -> stringResource(R.string.templates_four_designs_ten_per_page)
    Maker.LABELS -> stringResource(R.string.templates_text_qr_codes_barcodes)
    Maker.POSTCARD -> stringResource(R.string.templates_picture_words)
    Maker.PAPER -> stringResource(R.string.templates_lines_grids_planners_music)
    Maker.BANNER -> stringResource(R.string.templates_huge_letters_across_sheets)
    Maker.CONTACTS -> stringResource(R.string.templates_names_numbers_paper)
}

@Composable
fun CreateScreen(padding: PaddingValues, onPhotos: () -> Unit, onOpen: (String) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabArrow()
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(stringResource(R.string.templates_create), style = MaterialTheme.typography.headlineMedium)
                    Text(stringResource(R.string.templates_ready_made_pages_printed_at), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Illustration(Art.CREATE, Modifier.size(150.dp, 106.dp))
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val photos = TileSpec(Ui.drawable.ic_auto_awesome_mosaic, stringResource(R.string.templates_photo_page), stringResource(R.string.templates_many_photos_none_cropped), onPhotos)
            val templates = listOf(
                TileSpec(Ui.drawable.ic_id_card, stringResource(R.string.templates_passport_photos), stringResource(R.string.templates_crop_true_size_cut_lines)) { onOpen("passport") },
                TileSpec(Ui.drawable.ic_badge, stringResource(R.string.templates_card_copies), stringResource(R.string.templates_rc_aadhaar_pan_any_one)) { onOpen("idcard") },
                TileSpec(Ui.drawable.ic_calendar_month, stringResource(R.string.templates_calendar), stringResource(R.string.templates_whole_year_photos_days)) { onOpen("calendar") },
                TileSpec(Ui.drawable.ic_local_florist, stringResource(R.string.templates_funeral_cards), stringResource(R.string.templates_real_frames_flowers_any_size)) { onOpen("memorial") },
                TileSpec(Ui.drawable.ic_mail, stringResource(R.string.templates_addresses), stringResource(R.string.templates_from_envelopes_cards_a4)) { onOpen("post") },
                TileSpec(Ui.drawable.ic_grid_view, stringResource(R.string.templates_my_designs), stringResource(R.string.templates_everything_have_made)) { onOpen("mine") },
            )
            TileGrid(listOf(photos) + templates + Maker.entries.map { TileSpec(iconOf(it), nameOf(it), blurbOf(it)) { onOpen(it.id) } })
        }
    }
}

@Composable
fun MakerScreen(onBack: () -> Unit, onReady: (String) -> Unit, viewModel: MakerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = nameOf(state.maker)
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onReady(it) } }
    val image by produceState<Bitmap?>(null, state.copy(busy = false, ready = null, error = null)) { value = viewModel.preview(state) }
    val low = isSideways()
    val go: @Composable (Modifier) -> Unit = { m ->
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
            BigButton(stringResource(R.string.templates_continue_print), { viewModel.finish(title) }, m.fillMaxWidth().padding(if (low) 10.dp else 16.dp), enabled = state.complete && !state.busy, icon = Ui.drawable.ic_print_fill)
        }
    }
    val sheet: @Composable (Modifier) -> Unit = { m ->
        Box(m.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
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
    }
    val form: @Composable (Modifier) -> Unit = { m -> Column(m.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Form(state, viewModel) } }
    Scaffold(
        topBar = { TopBar(title, onBack) }, bottomBar = { if (!low) go(Modifier.navigationBarsPadding()) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (low) {
            Row(Modifier.fillMaxSize().padding(padding)) {
                sheet(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 16.dp))
                Column(Modifier.weight(1.1f).fillMaxHeight()) {
                    form(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    if (!isCramped()) go(Modifier)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                sheet(Modifier.fillMaxWidth().height(300.dp).padding(horizontal = 16.dp))
                form(Modifier.fillMaxWidth())
            }
        }
    }
    state.error?.let { e -> AlertDialog(viewModel::shown, confirmButton = { Button(viewModel::shown) { Text(stringResource(R.string.templates_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@Composable
private fun hintFor(maker: Maker): String = when (maker) {
    Maker.CARDS -> stringResource(R.string.templates_type_name_see_card)
    Maker.LABELS -> stringResource(R.string.templates_type_one_label_each_line)
    Maker.BANNER -> stringResource(R.string.templates_type_few_words)
    else -> ""
}

@Composable
private fun Form(s: MakerState, vm: MakerViewModel) {
    when (s.maker) {
        Maker.CARDS -> CardForm(s, vm)
        Maker.LABELS -> LabelForm(s, vm)
        Maker.POSTCARD -> {
            Picture(s, vm)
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

private val COLOURS = listOf(Color(0xFF00719E), Color(0xFFB9006A), Color(0xFFE06A00), Color(0xFF1B7F4F), Color(0xFF3F51B5), Color(0xFFC62828), Color(0xFF14213D), Color(0xFF000000))

@Composable
private fun Colours(s: MakerState, vm: MakerViewModel) = Colours(s) { argb -> vm.change { it.copy(color = argb) } }

@Composable
private fun Colours(s: MakerState, onChange: (Int) -> Unit) {
    Heading(stringResource(R.string.templates_colour))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        COLOURS.forEachIndexed { i, c ->
            val argb = android.graphics.Color.rgb((c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt())
            val chosen = s.color == argb
            val name = stringResource(R.string.templates_colour_2, i + 1)
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(c).then(if (chosen) Modifier.border(4.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .selectable(chosen, role = Role.RadioButton) { onChange(argb) }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) { if (chosen) Glyph(Ui.drawable.ic_check, tint = Color.White) }
        }
    }
}

@Composable
private fun Picture(s: MakerState, vm: MakerViewModel) {
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::choose) }
    val picture = s.picture
    Panel {
        if (picture != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Image(picture.asImageBitmap(), stringResource(R.string.templates_photo), Modifier.size(84.dp).aspectRatio(1f).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
            androidx.compose.material3.IconButton(vm::turn) { Glyph(Ui.drawable.ic_rotate_right, label = stringResource(R.string.templates_turn_photo)) }
            androidx.compose.material3.IconButton(vm::removePicture) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.templates_take_photo_out)) }
        }
        BigButton(if (picture == null) stringResource(R.string.templates_choose_photo) else stringResource(R.string.templates_change_photo), { one.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo, tonal = picture != null)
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
private fun LabelForm(s: MakerState, vm: MakerViewModel) {
    fun look(change: (LabelLook) -> LabelLook) = vm.change { it.copy(labels = change(it.labels)) }
    val own = s.layout.label.isEmpty()
    Panel {
        Field(stringResource(R.string.templates_one_label_each_line_as), s.message, lines = 5) { v -> vm.change { it.copy(message = v) } }
        if (s.code != CodeKind.NONE) Text(stringResource(R.string.templates_other_words_than_code_write), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.badEntry?.let { Note(if (s.code == CodeKind.EAN_13) stringResource(R.string.templates_not_valid_ean_13_number, it) else stringResource(R.string.templates_cannot_written_as_code, it), warning = true) }
        Heading(stringResource(R.string.templates_code))
        Pills(CodeKind.entries, s.code, { v -> vm.change { it.copy(code = v) } }, { it.label })
        if (s.code != CodeKind.NONE) SwitchLine(stringResource(R.string.templates_words_beside_code), s.labels.words, { v -> look { it.copy(words = v) } })
    }
    Panel {
        Heading(stringResource(R.string.templates_label_sheet))
        Pills(LabelLayout.ALL + if (own) s.layout else LabelLayout.own(2, 5), s.layout, { v -> vm.change { it.copy(layout = v) } }, { it.label.ifEmpty { stringResource(R.string.templates_my_own) } })
        if (own) {
            Count(stringResource(R.string.templates_labels_side_by_side), s.layout.columns, 1..8) { v -> vm.change { it.copy(layout = LabelLayout.own(v, it.layout.rows)) } }
            Count(stringResource(R.string.templates_labels_below_each_other), s.layout.rows, 1..20) { v -> vm.change { it.copy(layout = LabelLayout.own(it.layout.columns, v)) } }
            Text(stringResource(R.string.templates_each_label_mm, s.layout.widthMm.roundToInt(), s.layout.heightMm.roundToInt()), style = MaterialTheme.typography.bodyMedium)
        }
        SwitchLine(stringResource(R.string.templates_fill_whole_sheet), s.fillSheet, { v -> vm.change { it.copy(fillSheet = v) } }, subtitle = stringResource(R.string.templates_repeats_labels_until_sheet_full))
        Count(stringResource(R.string.templates_how_many_each), s.labels.each, 1..500) { v -> look { it.copy(each = v) } }
        Count(stringResource(R.string.templates_begin_at_label_number), s.labels.start, 1..(s.layout.columns * s.layout.rows)) { v -> look { it.copy(start = v) } }
        Text(stringResource(R.string.templates_sheet_partly_used_already), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Panel {
        Heading(stringResource(R.string.templates_size_words))
        Pills(listOf(0.75f, 1f, 1.4f, 1.9f), s.labels.letters, { v -> look { it.copy(letters = v) } }, { when (it) { 0.75f -> stringResource(R.string.templates_small); 1f -> stringResource(R.string.templates_normal); 1.4f -> stringResource(R.string.templates_large); else -> stringResource(R.string.templates_very_large) } })
        SwitchLine(stringResource(R.string.templates_frame_around_each_label), s.labels.border, { v -> look { it.copy(border = v) } })
        Colours(s.copy(color = s.labels.color)) { argb -> look { it.copy(color = argb) } }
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
