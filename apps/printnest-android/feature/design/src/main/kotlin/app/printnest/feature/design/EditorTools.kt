package app.printnest.feature.design

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.printnest.core.design.ArtItem
import app.printnest.core.design.Calendars
import app.printnest.core.design.CodeItem
import app.printnest.core.design.CodeShape
import app.printnest.core.design.DayMark
import app.printnest.core.design.DayNote
import app.printnest.core.design.Design
import app.printnest.core.design.Face
import app.printnest.core.design.FormItem
import app.printnest.core.design.MonthItem
import app.printnest.core.design.Ornament
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.PhotoShape
import app.printnest.core.design.Side
import app.printnest.core.design.TextItem
import app.printnest.core.model.PageLook
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.CropShape
import app.printnest.core.parts.LookStrip
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.render.Quad
import java.text.DateFormatSymbols
import java.time.DayOfWeek
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToInt
import app.printnest.core.design.Paint as Coat
import app.printnest.core.ui.R as Ui

@Composable
internal fun ColumnScope.Tools(state: EditorState, design: Design, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit) {
    val item = state.item
    if (item == null) {
        Overview(state, design, viewModel)
        return
    }
    Common(state, design, viewModel)
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (item) {
            is TextItem -> TextTools(item, viewModel)
            is PhotoItem -> PhotoTools(item, viewModel, fitting, onFit)
            is ArtItem -> Colors(item.colors.firstOrNull() ?: 0) { c -> viewModel.remember(); viewModel.change { (it as ArtItem).copy(colors = listOf(c) + (item.colors.ifEmpty { item.art.colors }).drop(1)) } }
            is FormItem -> Colors(item.paint?.colors?.firstOrNull() ?: item.line) { c -> viewModel.remember(); viewModel.change { val f = it as FormItem; if (f.paint != null) f.copy(paint = Coat(c)) else f.copy(line = c) } }
            is CodeItem -> {
                OutlinedTextField(item.text, { v -> viewModel.change { (it as CodeItem).copy(text = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_text_code)) }, shape = MaterialTheme.shapes.large)
                Pills(CodeShape.entries, item.code, viewModel::shapeCode, { it.label })
                Colors(item.color) { c -> viewModel.remember(); viewModel.change { (it as CodeItem).copy(color = c) } }
            }
            is MonthItem -> {
                Dial(stringResource(R.string.design_size_numbers), item.look.size * 100, 20f..80f, { v -> viewModel.change { val m = it as MonthItem; m.copy(look = m.look.copy(size = v / 100)) } })
                Colors(item.look.ink) { c -> viewModel.remember(); viewModel.change { val m = it as MonthItem; m.copy(look = m.look.copy(ink = c)) } }
            }
            else -> Unit
        }
        if (design.hasCopies && item.role.isNotEmpty() && design.pages.sumOf { p -> p.items.count { it.role == item.role } } > 1) {
            SwitchLine(stringResource(R.string.design_change_all_copies_together), design.inStep, viewModel::inStep, subtitle = stringResource(R.string.design_switch_off_two_people_one))
        }
    }
}

@Composable
private fun Bar(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), content = content)

/** What can be done with every part. */
@Composable
private fun Common(state: EditorState, design: Design, viewModel: EditorViewModel) = Bar {
    ToolButton(Ui.drawable.ic_check, stringResource(R.string.design_done), { viewModel.pick(0) })
    ToolButton(Ui.drawable.ic_delete, stringResource(R.string.design_delete), viewModel::delete)
    ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.design_copy), viewModel::twin)
    ToolButton(Ui.drawable.ic_flip_to_front, stringResource(R.string.design_front), { viewModel.layer(up = true) })
    ToolButton(Ui.drawable.ic_flip_to_back, stringResource(R.string.design_back), { viewModel.layer(up = false) })
    ToolButton(Ui.drawable.ic_align_horizontal_center, stringResource(R.string.design_middle), { viewModel.remember(); viewModel.change { it.at(it.frame.copy(x = (design.width - it.frame.w) / 2)) } })
    ToolButton(Ui.drawable.ic_restart_alt, stringResource(R.string.design_straight), { viewModel.remember(); viewModel.change { it.at(it.frame.copy(angle = 0f)) } })
    if (design.pages.size > 1 && state.item?.role?.isNotEmpty() == true) ToolButton(Ui.drawable.ic_library_add_check, stringResource(R.string.design_all_pages), { state.item?.let(viewModel::spread) })
}

/** Nothing is picked: the names and texts of the page as a form, and what can be added. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.Overview(state: EditorState, design: Design, viewModel: EditorViewModel) {
    var art by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(false) }
    var paper by remember { mutableStateOf(false) }
    val page = design.pages.getOrNull(state.page) ?: return
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(viewModel::addPhoto) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { viewModel.setPhotos(it) }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val places = design.pages.sumOf { p -> p.items.count { it is PhotoItem && it.photo.isEmpty() } }
    val calendar = design.pages.any { p -> p.items.any { it is MonthItem } }
    Bar {
        if (calendar) ToolButton(Ui.drawable.ic_event_note, stringResource(R.string.design_my_days), { days = true })
        if (places > 0) ToolButton(Ui.drawable.ic_photo_library, stringResource(R.string.design_fill_photos), { many.launch(images) })
        ToolButton(Ui.drawable.ic_text_fields, stringResource(R.string.design_text), viewModel::addText)
        ToolButton(Ui.drawable.ic_add_a_photo, stringResource(R.string.design_photo), { photo.launch(images) })
        ToolButton(Ui.drawable.ic_local_florist, stringResource(R.string.design_drawing), { art = true })
        ToolButton(Ui.drawable.ic_qr_code_2, stringResource(R.string.design_code), viewModel::addCode)
        ToolButton(Ui.drawable.ic_palette, stringResource(R.string.design_background), { paper = !paper }, selected = paper)
        ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.design_copy_page), viewModel::copyPage)
        if (design.pages.size > 1) ToolButton(Ui.drawable.ic_delete, stringResource(R.string.design_delete_page), viewModel::deletePage)
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (paper) Colors(page.paper.colors.firstOrNull() ?: 0) { viewModel.paper(Coat(it)) }
        page.items.filter { it.role.isNotEmpty() && (it is TextItem || it is PhotoItem) }.let { all -> if (design.inStep) all.distinctBy { it.role } else all }.forEach { item ->
            if (item is TextItem) {
                OutlinedTextField(
                    item.text, { v -> viewModel.edit(item.copy(text = v)) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) viewModel.remember() }, label = { Text(item.role) }, shape = MaterialTheme.shapes.large,
                    trailingIcon = { IconButton({ viewModel.pick(item.id) }) { Glyph(Ui.drawable.ic_tune, label = stringResource(R.string.design_letters_colour)) } },
                )
            } else if (item is PhotoItem) {
                Line(
                    item.role, subtitle = stringResource(R.string.design_mm_best_dots, item.frame.w.roundToInt(), item.frame.h.roundToInt(), dots(item.frame.w), dots(item.frame.h)),
                    leading = { Glyph(if (item.photo.isEmpty()) Ui.drawable.ic_add_a_photo else Ui.drawable.ic_image) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { viewModel.pick(item.id) },
                )
            }
        }
        OutlinedTextField(design.name, viewModel::rename, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_name_design)) }, singleLine = true, shape = MaterialTheme.shapes.large)
    }
    if (art) ArtSheet({ art = false }) { viewModel.addArt(it); art = false }
    if (days) DaySheet(design, page.items.firstNotNullOfOrNull { it as? MonthItem }, { days = false }, viewModel::setNotes)
}

@Composable
private fun ColumnScope.TextTools(item: TextItem, viewModel: EditorViewModel) {
    fun look(change: (app.printnest.core.design.TextLook) -> app.printnest.core.design.TextLook) = viewModel.change { val t = it as TextItem; t.copy(look = change(t.look)) }
    OutlinedTextField(item.text, { v -> viewModel.change { (it as TextItem).copy(text = v) } }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) viewModel.remember() }, label = { Text(item.role.ifEmpty { stringResource(R.string.design_text) }) }, shape = MaterialTheme.shapes.large)
    Dial(stringResource(R.string.design_size_mm), item.look.size, 1f..(item.look.size * 2).coerceAtLeast(40f), { v -> look { it.copy(size = v) } }, step = 0.5f)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Face.entries.forEach { f -> Pill(f.label, item.look.face == f) { viewModel.remember(); look { it.copy(face = f) } } } }
    Colors(item.look.paint.colors.first()) { c -> viewModel.remember(); look { it.copy(paint = Coat(c)) } }
    Pills(listOf(Side.START, Side.MIDDLE, Side.END), item.look.align, { v -> viewModel.remember(); look { it.copy(align = v) } }, { when (it) { Side.START -> stringResource(R.string.design_left); Side.MIDDLE -> stringResource(R.string.design_middle); else -> stringResource(R.string.design_right) } })
    Dial(stringResource(R.string.design_between_lines), item.look.line * 100, 80f..240f, { v -> look { it.copy(line = v / 100) } }, step = 5f)
    SwitchLine(stringResource(R.string.design_capital_letters), item.look.capitals, { v -> viewModel.remember(); look { it.copy(capitals = v) } })
}

@Composable
private fun ColumnScope.PhotoTools(item: PhotoItem, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit) {
    var cutting by remember { mutableStateOf(false) }
    var looks by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)) { viewModel.setPhotos(it) }
    BigButton(if (item.photo.isEmpty()) stringResource(R.string.design_choose_photo) else stringResource(R.string.design_another_photo), { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo, tonal = item.photo.isNotEmpty())
    Text(stringResource(R.string.design_mm_best_dots, item.frame.w.roundToInt(), item.frame.h.roundToInt(), dots(item.frame.w), dots(item.frame.h)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (item.photo.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.design_fit_into_frame), fitting, icon = Ui.drawable.ic_open_with) { onFit(!fitting) }
        Pill(stringResource(R.string.design_cut_freely), false, icon = Ui.drawable.ic_crop) { cutting = true }
        Pill(stringResource(R.string.design_turn), false, icon = Ui.drawable.ic_rotate_right) { viewModel.replacePhoto({ app.printnest.render.ImageTools.apply(it, app.printnest.render.ImageEdit(quarterTurns = 1)) }, keepCrop = false) }
        Pill(stringResource(R.string.design_filters_plain_paper), looks, icon = Ui.drawable.ic_wand_stars) { looks = !looks }
    }
    if (fitting) Text(stringResource(R.string.design_pull_photo_one_finger_pinch), style = MaterialTheme.typography.bodyMedium)
    if (looks) {
        val small by produceState<Bitmap?>(null, item.photo) { value = viewModel.photo(400_000) }
        LookStrip(small, PageLook.ORIGINAL, { look -> if (look != PageLook.ORIGINAL) viewModel.treat(look) })
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PhotoShape.entries.forEach { s -> Pill(s.label, item.shape == s) { viewModel.remember(); viewModel.change { (it as PhotoItem).copy(shape = s, radius = if (s == PhotoShape.ROUND && item.radius == 0f) 4f else item.radius) } } } }
    Dial(stringResource(R.string.design_border_mm), item.borderWidth, 0f..8f, { v -> viewModel.change { (it as PhotoItem).copy(borderWidth = v) } }, step = 0.25f)
    if (item.borderWidth > 0) Colors(item.border.colors.first()) { c -> viewModel.remember(); viewModel.change { (it as PhotoItem).copy(border = Coat(c)) } }
    if (cutting) {
        val picture by produceState<Bitmap?>(null, item.photo) { value = viewModel.photo() }
        picture?.let { b ->
            val shapes = listOf(CropShape(stringResource(R.string.design_free), 0f), CropShape(stringResource(R.string.design_like_frame), item.frame.w / item.frame.h), CropShape(stringResource(R.string.design_card), 85.6f / 54f), CropShape("1:1", 1f), CropShape("A4", 210f / 297f))
            CropScreen(b, Quad.FULL, shapes, { q, turns ->
                cutting = false
                viewModel.replacePhoto({ whole ->
                    val upright = (0..3).all { i -> q.xs[i] == q.xs.min() || q.xs[i] == q.xs.max() } && (0..3).all { i -> q.ys[i] == q.ys.min() || q.ys[i] == q.ys.max() }
                    if (upright) cut(whole, q, turns) else app.printnest.render.ImageTools.apply(app.printnest.render.ImageTools.straighten(whole, q), app.printnest.render.ImageEdit(quarterTurns = turns))
                }, keepCrop = false)
            }, { cutting = false }, onFind = { app.printnest.render.ImageTools.findPage(b) })
        }
    }
}

@Composable
private fun Colors(now: Int, onPick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val name = stringResource(R.string.design_colour)
    COLORS.forEach { c ->
        val on = now == c.toArgb()
        Box(Modifier.size(36.dp).clip(CircleShape).background(c).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).semantics { contentDescription = name }.clickable(role = Role.Button) { onPick(c.toArgb()) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtSheet(onDismiss: () -> Unit, onPick: (Ornament) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.design_add_drawing), style = MaterialTheme.typography.headlineSmall)
        Ornament.entries.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { art ->
                    Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onPick(art) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtPicture(art, Modifier.size(64.dp))
                        Text(art.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** The user's own days: birthdays, renewals, codes. As many as wanted, also several on one day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaySheet(design: Design, open: MonthItem?, onDismiss: () -> Unit, onChange: (List<DayNote>) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    val names = remember { DateFormatSymbols.getInstance(Locale.ENGLISH).shortMonths.take(12) }
    val months = remember(design.pages) { design.pages.flatMap { p -> p.items.filterIsInstance<MonthItem>() } }
    val year = months.firstOrNull()?.year ?: 2027
    // It begins with the month that is on the screen.
    var month by remember { mutableIntStateOf(open?.month ?: 1) }
    var day by remember { mutableIntStateOf(1) }
    var text by remember { mutableStateOf("") }
    var color by remember { mutableIntStateOf(COLORS[5].toArgb()) }
    var mark by remember { mutableStateOf(DayMark.CIRCLE) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.design_my_days), style = MaterialTheme.typography.headlineSmall)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { names.forEachIndexed { i, n -> Pill(n, month == i + 1) { month = i + 1 } } }
        val shown = months.firstOrNull { it.month == month }
        val first = YearMonth.of(shown?.year ?: year, month)
        val chosen = day.coerceAtMost(first.lengthOfMonth())
        DayGrid(first, shown?.weekStart ?: 7, chosen, design.notes) { day = it }
        OutlinedTextField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_birthday_renewal_code_or_note)) }, shape = MaterialTheme.shapes.large)
        Colors(color) { color = it }
        Pills(DayMark.entries, mark, { mark = it }, { it.label })
        BigButton(stringResource(R.string.design_add_day), { onChange(design.notes + DayNote(month, chosen, text.trim(), color, 0, mark)); text = "" }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add)
        Pill(stringResource(R.string.design_holidays_never_move), false, icon = Ui.drawable.ic_calendar_month) { onChange((design.notes + Calendars.usualDays(year)).distinctBy { listOf(it.month, it.day, it.text) }) }
        design.notes.sortedWith(compareBy({ it.month }, { it.day })).forEach { n ->
            Line(
                n.text.ifBlank { "\u2022" }, subtitle = "${n.day} ${names[n.month - 1]}", leading = { Box(Modifier.size(22.dp).clip(CircleShape).background(Color(n.color))) },
                trailing = { IconButton({ onChange(design.notes - n) }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.design_delete)) } },
            )
        }
    }
}

/** The month as it is on the calendar. A tap picks the day, and days that have a note already show its colour. */
@Composable
private fun DayGrid(month: YearMonth, weekStart: Int, day: Int, notes: List<DayNote>, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(Modifier.fillMaxWidth()) {
        repeat(7) { i -> Text(DayOfWeek.of((weekStart - 1 + i) % 7 + 1).getDisplayName(java.time.format.TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
    }
    val before = (month.atDay(1).dayOfWeek.value - weekStart).mod(7)
    val cells = List(before) { 0 } + (1..month.lengthOfMonth())
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                val d = week.getOrNull(i) ?: 0
                val on = d == day
                Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.Center) {
                    if (d > 0) Column(
                        Modifier.size(40.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent).selectable(on, role = Role.Button) { onPick(d) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("$d", color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                        notes.firstOrNull { it.fits(month.year, month.monthValue, d) }?.let { Box(Modifier.size(6.dp).clip(CircleShape).background(Color(it.color))) }
                    }
                }
            }
        }
    }
}

private const val MOST_PHOTOS = 24
private val COLORS = listOf(
    Color.Black, Color.White, Color(0xFF475569), Color(0xFFD4A437), Color(0xFFFFD400), Color(0xFFD32F2F), Color(0xFFC2185B), Color(0xFF7C3AED), Color(0xFF1D4ED8), Color(0xFF00AEEF), Color(0xFF0F766E), Color(0xFF15803D), Color(0xFFEA580C), Color(0xFF7B3F00), Color(0xFFFFF4DC), Color(0xFFE8F0FE),
)
