package app.printnest.feature.design

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.camera.PictureSheet
import app.printnest.core.design.ArtItem
import app.printnest.core.design.CodeItem
import app.printnest.core.design.Design
import app.printnest.core.design.FormItem
import app.printnest.core.design.Item
import app.printnest.core.design.LegendItem
import app.printnest.core.design.MonthItem
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.PictureItem
import app.printnest.core.design.RealKind
import app.printnest.core.design.Reals
import app.printnest.core.design.TextItem
import app.printnest.core.parts.ArtPicture
import app.printnest.core.parts.ColorStrip
import app.printnest.core.parts.RealPicture
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.ToolRow
import kotlin.math.roundToInt
import app.printnest.core.design.Paint as Coat
import app.printnest.core.ui.R as Ui

/** The shelves of the tool bar while nothing is picked. */
internal enum class Shelf { FORM, ELEMENTS, TEXT, PHOTOS, PAPER, LAYERS, PAGES, DAYS }

/** All tools below the page. With nothing picked there are shelves with things to add, otherwise the tools for the picked part. */
@Composable
internal fun ColumnScope.Tools(state: EditorState, design: Design, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.FORM) }
    val item = state.item
    if (item == null) Shelves(shelf, { shelf = it }, state, design, viewModel) else ItemTools(item, state.looks, design, viewModel, fitting, onFit)
}

@Composable
private fun ColumnScope.Shelves(shelf: Shelf, onShelf: (Shelf) -> Unit, state: EditorState, design: Design, viewModel: EditorViewModel) {
    val page = design.pages.getOrNull(state.page) ?: return
    val calendar = design.pages.any { p -> p.items.any { it is MonthItem } }
    ToolRow(side = 8.dp, gap = 2.dp) {
        @Composable
        fun entry(s: Shelf, icon: Int, label: String) = ToolButton(icon, label, { onShelf(s) }, selected = shelf == s)
        entry(Shelf.FORM, Ui.drawable.ic_edit_note, stringResource(R.string.design_fill))
        if (calendar) entry(Shelf.DAYS, Ui.drawable.ic_event_note, stringResource(R.string.design_my_days))
        entry(Shelf.ELEMENTS, Ui.drawable.ic_category, stringResource(R.string.design_elements))
        entry(Shelf.TEXT, Ui.drawable.ic_text_fields, stringResource(R.string.design_text))
        entry(Shelf.PHOTOS, Ui.drawable.ic_photo_library, stringResource(R.string.design_photos))
        entry(Shelf.PAPER, Ui.drawable.ic_wallpaper, stringResource(R.string.design_background))
        entry(Shelf.LAYERS, Ui.drawable.ic_layers, stringResource(R.string.design_layers))
        entry(Shelf.PAGES, Ui.drawable.ic_auto_stories, stringResource(R.string.design_pages))
    }
    HorizontalDivider()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (shelf) {
            Shelf.FORM -> Form(state, design, viewModel)
            Shelf.ELEMENTS -> ElementShelf(viewModel)
            Shelf.TEXT -> TextShelf(viewModel)
            Shelf.PHOTOS -> PhotoShelf(design, viewModel)
            Shelf.PAPER -> PaperShelf(page.items.firstOrNull { it is PictureItem && it.cover && it.fixed } as? PictureItem, page.paper.colors, viewModel)
            Shelf.LAYERS -> Layers(page.items, viewModel)
            Shelf.PAGES -> Pages(state, design, viewModel)
            Shelf.DAYS -> Days(state, design, viewModel, onShelf)
        }
    }
}

/** The names and texts of the page as a form, which is the quickest way to fill in a card. */
@Composable
private fun Form(state: EditorState, design: Design, viewModel: EditorViewModel) {
    val page = design.pages.getOrNull(state.page) ?: return
    var asking by remember { mutableStateOf(false) }
    val places = design.pages.sumOf { p -> p.items.count { it is PhotoItem && it.photo.isEmpty() } }
    if (places > 0) BigButton(if (places == 1) stringResource(R.string.design_put_photo) else stringResource(R.string.design_fill_pictures), { asking = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo)
    page.items.filter { it.role.isNotEmpty() && (it is TextItem || it is PhotoItem) }.let { all -> if (design.inStep) all.distinctBy { it.role } else all }.forEach { item ->
        if (item is TextItem) {
            OutlinedTextField(
                item.text, { v -> viewModel.edit(item.copy(text = v)) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) viewModel.remember() }, label = { Text(item.role) }, shape = MaterialTheme.shapes.large,
                trailingIcon = { IconButton({ viewModel.pick(item.id, looks = true) }) { Glyph(Ui.drawable.ic_tune, label = stringResource(R.string.design_letters_colour)) } },
            )
        } else if (item is PhotoItem) {
            Line(
                item.role, subtitle = stringResource(R.string.design_mm_best_dots, item.frame.w.roundToInt(), item.frame.h.roundToInt(), dots(item.frame.w), dots(item.frame.h)),
                leading = { Glyph(if (item.photo.isEmpty()) Ui.drawable.ic_add_a_photo else Ui.drawable.ic_image) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { viewModel.pick(item.id) },
            )
        }
    }
    OutlinedTextField(design.name, viewModel::rename, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_name_design)) }, singleLine = true, shape = MaterialTheme.shapes.large)
    if (asking) PictureSheet(stringResource(R.string.design_pictures_empty_places), viewModel.supplies, { asking = false }) { asking = false; viewModel.setPhotos(it) }
}

/** The most wanted pictures at once, and the whole collection one tap away. */
@Composable
private fun ElementShelf(viewModel: EditorViewModel) {
    var open by remember { mutableStateOf<Drawer?>(null) }
    val own = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let(viewModel::addOwn) }
    ToolRow {
        Pill(stringResource(R.string.design_everything), false, icon = Ui.drawable.ic_search) { open = Drawer.ALL }
        Pill(stringResource(R.string.design_frames), false, icon = Ui.drawable.ic_filter_frames) { open = Drawer.FRAMES }
        Pill(stringResource(R.string.design_flowers), false, icon = Ui.drawable.ic_local_florist) { open = Drawer.FLOWERS }
        Pill(stringResource(R.string.design_candles_crosses), false, icon = Ui.drawable.ic_candle) { open = Drawer.THINGS }
        Pill(stringResource(R.string.design_drawings), false, icon = Ui.drawable.ic_draw) { open = Drawer.DRAWN }
        Pill(stringResource(R.string.design_shapes_lines_codes), false, icon = Ui.drawable.ic_category) { open = Drawer.FORMS }
    }
    ToolRow {
        (Reals.kind(RealKind.FRAME).take(6) + Reals.kind(RealKind.FLOWERS).take(6) + Reals.kind(RealKind.THING).take(5)).forEach { real ->
            val label = real.label
            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.medium).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).clickable(role = Role.Button) { viewModel.addReal(real) }.semantics { contentDescription = label }.padding(6.dp), contentAlignment = Alignment.Center) { RealPicture(real.name, Modifier.size(72.dp)) }
        }
    }
    Line(
        stringResource(R.string.design_my_own_frame_or_picture), subtitle = stringResource(R.string.design_png_nothing_around_example_one),
        leading = { Glyph(Ui.drawable.ic_upload) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { own.launch(arrayOf("image/png", "image/webp")) },
    )
    open?.let { ElementSheet(it, { open = null }, viewModel) }
}

@Composable
private fun PhotoShelf(design: Design, viewModel: EditorViewModel) {
    var asking by remember { mutableStateOf(false) }
    val places = design.pages.sumOf { p -> p.items.count { it is PhotoItem && it.photo.isEmpty() } }
    BigButton(if (places > 0) stringResource(R.string.design_fill_pictures) else stringResource(R.string.design_add_photos), { asking = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo)
    Text(if (places > 0) stringResource(R.string.design_places_still_empty_they_filled, places) else stringResource(R.string.design_each_photo_moved_turned_cut), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (asking) PictureSheet(stringResource(R.string.design_add_photos), viewModel.supplies, { asking = false }) { asking = false; viewModel.setPhotos(it) }
}

@Composable
private fun PaperShelf(now: PictureItem?, colors: List<Int>, viewModel: EditorViewModel) {
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(viewModel::paperPhoto) }
    ToolRow {
        Pill(stringResource(R.string.design_no_picture), now == null, icon = Ui.drawable.ic_close) { viewModel.paper(null as String?) }
        Pill(stringResource(R.string.design_my_photo), now != null && !Reals.isBuiltIn(now.picture), icon = Ui.drawable.ic_image) { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    ToolRow {
        Reals.kind(RealKind.PAPER).forEach { real ->
            val on = now?.picture == real.name
            val label = real.label
            Box(Modifier.size(72.dp, 96.dp).clip(MaterialTheme.shapes.small).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small).clickable(role = Role.Button) { viewModel.paper(real.name) }.semantics { contentDescription = label }) { RealPicture(real.name, Modifier.matchParentSize(), scale = ContentScale.Crop) }
        }
    }
    if (now != null) Dial(stringResource(R.string.design_how_strong), now.opacity * 100, 5f..100f, { viewModel.paperSee(it / 100) }, step = 5f)
    ColorStrip(colors.firstOrNull() ?: 0) { viewModel.paper(Coat(it)) }
    ToolRow { RUNS.forEach { run -> Swatch(Coat(run), colors == run) { viewModel.paper(Coat(run)) } } }
}

/** Everything on the page, the uppermost first. Here also those parts can be reached that a finger does not pick. */
@Composable
private fun Layers(items: List<Item>, viewModel: EditorViewModel) {
    items.asReversed().forEach { item ->
        val at = items.indexOfFirst { it.id == item.id }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small).clickable(role = Role.Button) { viewModel.pick(item.id) }, contentAlignment = Alignment.Center) {
                when (item) {
                    is PictureItem -> if (Reals.isBuiltIn(item.picture)) RealPicture(item.picture, Modifier.size(42.dp), item.hue) else Glyph(Ui.drawable.ic_image)
                    is ArtItem -> ArtPicture(item.art, Modifier.size(42.dp))
                    is PhotoItem -> item.rim?.picture?.takeIf { Reals.isBuiltIn(it) }?.let { RealPicture(it, Modifier.size(42.dp)) } ?: Glyph(Ui.drawable.ic_image)
                    is TextItem -> Glyph(Ui.drawable.ic_text_fields)
                    is FormItem -> Glyph(Ui.drawable.ic_category)
                    is CodeItem -> Glyph(Ui.drawable.ic_qr_code_2)
                    is MonthItem, is LegendItem -> Glyph(Ui.drawable.ic_calendar_month)
                }
            }
            Text(name(item), Modifier.weight(1f).clickable(role = Role.Button) { viewModel.pick(item.id) }.padding(horizontal = 12.dp, vertical = 14.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            IconButton({ viewModel.layer(item.id, at + 1) }, enabled = at < items.lastIndex) { Glyph(Ui.drawable.ic_keyboard_arrow_up, label = stringResource(R.string.design_up)) }
            IconButton({ viewModel.layer(item.id, at - 1) }, enabled = at > 0) { Glyph(Ui.drawable.ic_keyboard_arrow_down, label = stringResource(R.string.design_down)) }
            IconButton({ viewModel.alter(item.id) { it.faded(if (it.opacity > 0f) 0f else 1f) } }) { Glyph(if (item.opacity > 0f) Ui.drawable.ic_visibility else Ui.drawable.ic_visibility_off, label = if (item.opacity > 0f) stringResource(R.string.design_hide) else stringResource(R.string.design_show)) }
            IconButton({ viewModel.alter(item.id) { it.locked(!it.fixed) } }) { Glyph(if (item.fixed) Ui.drawable.ic_lock else Ui.drawable.ic_lock_open, label = if (item.fixed) stringResource(R.string.design_let_move) else stringResource(R.string.design_hold_place)) }
        }
    }
}

/** What a part is called in the list. */
@Composable
private fun name(item: Item): String = when (item) {
    is TextItem -> item.text.lineSequence().first().ifBlank { item.role.ifEmpty { stringResource(R.string.design_text) } }
    is PhotoItem -> item.role.ifEmpty { stringResource(R.string.design_photo) }
    is PictureItem -> Reals.of(item.picture)?.label ?: if (item.cover) stringResource(R.string.design_background) else stringResource(R.string.design_my_picture)
    is ArtItem -> item.art.label
    is FormItem -> stringResource(R.string.design_shape)
    is CodeItem -> item.code.label
    is MonthItem -> stringResource(R.string.design_dates)
    is LegendItem -> stringResource(R.string.design_list_days)
}

@Composable
private fun Pages(state: EditorState, design: Design, viewModel: EditorViewModel) = ToolRow(gap = 2.dp) {
    ToolButton(Ui.drawable.ic_note_add, stringResource(R.string.design_new_page), viewModel::addPage)
    ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.design_copy_page), viewModel::copyPage)
    ToolButton(Ui.drawable.ic_arrow_back, stringResource(R.string.design_earlier), { viewModel.movePage(-1) }, enabled = state.page > 0)
    ToolButton(Ui.drawable.ic_arrow_forward, stringResource(R.string.design_later), { viewModel.movePage(1) }, enabled = state.page < design.pages.lastIndex)
    ToolButton(Ui.drawable.ic_delete, stringResource(R.string.design_delete_page), viewModel::deletePage, enabled = design.pages.size > 1)
}

@Composable
private fun Days(state: EditorState, design: Design, viewModel: EditorViewModel, onShelf: (Shelf) -> Unit) {
    Text(stringResource(R.string.design_birthdays_renewals_codes_notes_calendar), style = MaterialTheme.typography.bodyMedium)
    DaySheet(design, design.pages.getOrNull(state.page)?.items?.firstNotNullOfOrNull { it as? MonthItem }, { onShelf(Shelf.FORM) }, viewModel::setNotes)
}

/** Runs of two or three colours for papers and letters. */
internal val RUNS: List<List<Int>> = listOf(
    listOf(0x5BA7DE, 0xBFE1F6, 0xFFFFFF), listOf(0xFFFBF0, 0xF6E7C5), listOf(0xFFF5F9, 0xFAD7E6), listOf(0xFFFFFF, 0xE7F3E4), listOf(0x0B1026, 0x1B2450, 0x3A2A4D), listOf(0x3B0A14, 0x7A0A20), listOf(0x081F4A, 0x1B4694), listOf(0x013220, 0x046A38), listOf(0x3B1C5A, 0xC2416B, 0xFF9A5A),
    listOf(0xFFF6D0, 0xEFC04F, 0xFFF3BF, 0xC98B1B), listOf(0xFFFFFF, 0xB9C0C9, 0xF4F6F8, 0x858E99), listOf(0xFFE8DE, 0xD99A86, 0xFFE3D8, 0xA8624E), listOf(0xB3122F, 0xE03A4E, 0x8A0A22), listOf(0x5A1A7A, 0xB23BB8, 0x4A1268), listOf(0x00C6FF, 0x0072FF), listOf(0xFF512F, 0xF09819, 0xFFD194),
).map { run -> run.map { it or (0xFF shl 24) } }
