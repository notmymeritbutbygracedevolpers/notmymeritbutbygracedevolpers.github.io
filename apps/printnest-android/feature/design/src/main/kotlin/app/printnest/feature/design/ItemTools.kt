package app.printnest.feature.design

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.camera.PictureSheet
import app.printnest.core.design.ArtItem
import app.printnest.core.design.CodeItem
import app.printnest.core.design.CodeShape
import app.printnest.core.design.Design
import app.printnest.core.design.Face
import app.printnest.core.design.FormItem
import app.printnest.core.design.FormShape
import app.printnest.core.design.Item
import app.printnest.core.design.LegendItem
import app.printnest.core.design.Memorials
import app.printnest.core.design.MonthItem
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.PhotoShape
import app.printnest.core.design.PictureItem
import app.printnest.core.design.RealKind
import app.printnest.core.design.Reals
import app.printnest.core.design.Side
import app.printnest.core.design.TextEffect
import app.printnest.core.design.TextItem
import app.printnest.core.design.TextLook
import app.printnest.core.design.TextStyles
import app.printnest.core.design.Tint
import app.printnest.core.model.PageLook
import app.printnest.core.parts.ColorStrip
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.CropShape
import app.printnest.core.parts.CutOutScreen
import app.printnest.core.parts.LetterSample
import app.printnest.core.parts.LookStrip
import app.printnest.core.parts.RealPicture
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.ToolRow
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.Quad
import app.printnest.core.design.Paint as Coat
import app.printnest.core.ui.R as Ui

/** What can be changed about a picked part. Only one group is open at a time, so that the page stays in sight. */
private enum class Knob { WORDS, STYLE, FACE, SIZE, COLOR, AROUND, PHOTO, FRAME, LOOK, PLACE, SEE }

private fun knobs(item: Item): List<Knob> = when (item) {
    is TextItem -> listOf(Knob.WORDS, Knob.STYLE, Knob.FACE, Knob.SIZE, Knob.COLOR, Knob.AROUND, Knob.PLACE, Knob.SEE)
    is PhotoItem -> listOf(Knob.PHOTO, Knob.FRAME, Knob.LOOK, Knob.PLACE, Knob.SEE)
    is PictureItem, is ArtItem, is FormItem -> listOf(Knob.COLOR, Knob.PLACE, Knob.SEE)
    is CodeItem -> listOf(Knob.WORDS, Knob.COLOR, Knob.PLACE, Knob.SEE)
    is MonthItem -> listOf(Knob.SIZE, Knob.COLOR, Knob.PLACE, Knob.SEE)
    is LegendItem -> listOf(Knob.SIZE, Knob.COLOR, Knob.PLACE, Knob.SEE)
}

@Composable
internal fun ItemTools(item: Item, looks: Boolean, design: Design, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit) {
    val all = knobs(item)
    var knob by remember(item.id, looks) { mutableStateOf(if (looks && Knob.STYLE in all) Knob.STYLE else all.first()) }
    ToolRow(side = 8.dp, gap = 2.dp) {
        ToolButton(Ui.drawable.ic_check, stringResource(R.string.design_done), { viewModel.pick(0) })
        all.forEach { k ->
            val (icon, label) = when (k) {
                Knob.WORDS -> Ui.drawable.ic_edit to stringResource(R.string.design_words); Knob.STYLE -> Ui.drawable.ic_wand_stars to stringResource(R.string.design_style); Knob.FACE -> Ui.drawable.ic_font_download to stringResource(R.string.design_letters); Knob.SIZE -> Ui.drawable.ic_format_size to stringResource(R.string.design_size)
                Knob.COLOR -> Ui.drawable.ic_palette to stringResource(R.string.design_colour); Knob.AROUND -> Ui.drawable.ic_blur_on to stringResource(R.string.design_rim_shadow); Knob.PHOTO -> Ui.drawable.ic_image to stringResource(R.string.design_photo); Knob.FRAME -> Ui.drawable.ic_filter_frames to stringResource(R.string.design_frame)
                Knob.LOOK -> Ui.drawable.ic_contrast to stringResource(R.string.design_filters); Knob.PLACE -> Ui.drawable.ic_open_with to stringResource(R.string.design_place); Knob.SEE -> Ui.drawable.ic_opacity to stringResource(R.string.design_see_through)
            }
            ToolButton(icon, label, { knob = k }, selected = knob == k)
        }
        ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.design_copy), viewModel::twin)
        ToolButton(Ui.drawable.ic_flip_to_front, stringResource(R.string.design_front), { viewModel.layer(up = true) })
        ToolButton(Ui.drawable.ic_flip_to_back, stringResource(R.string.design_back), { viewModel.layer(up = false) })
        if (design.pages.size > 1 && item.role.isNotEmpty()) ToolButton(Ui.drawable.ic_library_add_check, stringResource(R.string.design_all_pages), { viewModel.spread(item) })
        ToolButton(Ui.drawable.ic_delete, stringResource(R.string.design_delete), viewModel::delete)
    }
    HorizontalDivider()
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (knob) {
            Knob.WORDS -> Words(item, viewModel)
            Knob.STYLE -> (item as? TextItem)?.let { Styles(it, viewModel) }
            Knob.FACE -> (item as? TextItem)?.let { Faces(it, viewModel) }
            Knob.SIZE -> Sizes(item, viewModel)
            Knob.COLOR -> ColorTools(item, viewModel)
            Knob.AROUND -> (item as? TextItem)?.let { Around(it, viewModel) }
            Knob.PHOTO -> (item as? PhotoItem)?.let { PhotoTools(it, viewModel, fitting, onFit) }
            Knob.FRAME -> (item as? PhotoItem)?.let { FrameTools(it, viewModel) }
            Knob.LOOK -> (item as? PhotoItem)?.let { LookTools(it, viewModel) }
            Knob.PLACE -> PlaceTools(item, design, viewModel)
            Knob.SEE -> SeeTools(item, viewModel)
        }
        if (design.hasCopies && item.role.isNotEmpty() && design.pages.sumOf { p -> p.items.count { it.role == item.role } } > 1) {
            SwitchLine(stringResource(R.string.design_change_all_copies_together), design.inStep, viewModel::inStep, subtitle = stringResource(R.string.design_switch_off_two_people_one))
        }
    }
}

// ---- Letters ----

@Composable
private fun Words(item: Item, viewModel: EditorViewModel) {
    if (item is CodeItem) {
        OutlinedTextField(item.text, { v -> viewModel.change { (it as CodeItem).copy(text = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_text_code)) }, shape = MaterialTheme.shapes.large)
        Pills(CodeShape.entries, item.code, viewModel::shapeCode, { it.label })
        return
    }
    if (item !is TextItem) return
    OutlinedTextField(item.text, { v -> viewModel.change { (it as TextItem).copy(text = v) } }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) viewModel.remember() }, label = { Text(item.role.ifEmpty { stringResource(R.string.design_text) }) }, shape = MaterialTheme.shapes.large)
    if (item.role == "Title") ToolRow { Memorials.TITLES.forEach { t -> Pill(t, item.text == t) { viewModel.remember(); viewModel.change { (it as TextItem).copy(text = t) } } } }
    SwitchLine(stringResource(R.string.design_capital_letters), item.look.capitals, { v -> viewModel.remember(); viewModel.look { it.copy(capitals = v) } })
}

/** Changes how the picked letters look. */
private fun EditorViewModel.look(change: (TextLook) -> TextLook) = change { val t = it as TextItem; t.copy(look = change(t.look)) }

/** Letters as they will look, on a paper on which light and dark ones can be read. */
@Composable
private fun Sample(text: String, look: TextLook, label: String, on: Boolean, onClick: () -> Unit) {
    val light = look.paint.colors.all { Tint.light(it) > 0.72f } && look.outlineWidth == 0f
    Box(
        Modifier.size(132.dp, 56.dp).clip(MaterialTheme.shapes.small).background(if (light) Color(0xFF3A3F4B) else Color(0xFFF3F4F6)).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
            .semantics { contentDescription = label; selected = on }.clickable(role = Role.Button, onClick = onClick),
    ) { LetterSample(text, look, 132f / 56f, Modifier.matchParentSize()) }
}

@Composable
private fun Styles(item: TextItem, viewModel: EditorViewModel) {
    val word = item.text.trim().lineSequence().firstOrNull().orEmpty().split(' ').firstOrNull { it.isNotEmpty() }?.take(9) ?: "Text"
    ToolRow { TextStyles.ALL.forEach { style -> Sample(word, style.on(item.look), style.label, style.isOn(item.look)) { viewModel.style(style) } } }
}

@Composable
private fun Faces(item: TextItem, viewModel: EditorViewModel) {
    val word = item.text.trim().lineSequence().firstOrNull().orEmpty().split(' ').firstOrNull { it.isNotEmpty() }?.take(9) ?: "Text"
    // Those that have the letters of this text by themselves come first.
    val malayalam = item.text.any { it in '\u0D00'..'\u0D7F' }
    ToolRow { Face.entries.sortedBy { it.malayalam != malayalam }.forEach { f -> Sample(word, TextLook(f), f.label, item.look.face == f) { viewModel.remember(); viewModel.look { it.copy(face = f) } } } }
    Text(item.look.face.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Sizes(item: Item, viewModel: EditorViewModel) {
    when (item) {
        is TextItem -> {
            Dial(stringResource(R.string.design_size_mm), item.look.size, 1f..(item.look.size * 2).coerceAtLeast(40f), { v -> viewModel.look { it.copy(size = v) } }, step = 0.5f)
            Dial(stringResource(R.string.design_between_lines), item.look.line * 100, 80f..240f, { v -> viewModel.look { it.copy(line = v / 100) } }, step = 5f)
            Dial(stringResource(R.string.design_between_letters), item.look.spacing * 100, -5f..60f, { v -> viewModel.look { it.copy(spacing = v / 100) } })
        }
        is MonthItem -> Dial(stringResource(R.string.design_size_numbers), item.look.size * 100, 20f..80f, { v -> viewModel.change { val m = it as MonthItem; m.copy(look = m.look.copy(size = v / 100)) } })
        is LegendItem -> Dial(stringResource(R.string.design_size_mm), item.look.size, 1f..20f, { v -> viewModel.change { val l = it as LegendItem; l.copy(look = l.look.copy(size = v)) } }, step = 0.5f)
        else -> Unit
    }
}

@Composable
private fun Around(item: TextItem, viewModel: EditorViewModel) {
    val look = item.look
    Dial(stringResource(R.string.design_rim_size), look.outlineWidth * 100, 0f..16f, { v -> viewModel.look { it.copy(outlineWidth = v / 100, outline = if (it.outline == 0) Tint.WHITE else it.outline) } })
    if (look.outlineWidth > 0f) ColorStrip(look.outline) { c -> viewModel.remember(); viewModel.look { it.copy(outline = c) } }
    Pills(TextEffect.entries, look.effect, { e -> viewModel.remember(); viewModel.look { it.copy(effect = e) } }, { it.label })
    if (look.effect != TextEffect.NONE) ColorStrip(look.effectColor, clear = true) { c -> viewModel.remember(); viewModel.look { it.copy(effectColor = c) } }
}

// ---- Colours ----

/** A run of colours as a round field. */
@Composable
internal fun Swatch(coat: Coat, on: Boolean, onClick: () -> Unit) {
    val name = stringResource(R.string.design_run_colours)
    val colors = coat.colors.map { Color(it) }
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (coat.direction == 0f) Brush.horizontalGradient(colors) else Brush.verticalGradient(colors)).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
            .semantics { contentDescription = name; selected = on }.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun ColorTools(item: Item, viewModel: EditorViewModel) {
    fun set(how: (Item) -> Item) {
        viewModel.remember()
        viewModel.change(how)
    }
    when (item) {
        is TextItem -> {
            ColorStrip(item.look.paint.colors.singleOrNull() ?: 0) { c -> set { val t = it as TextItem; t.copy(look = t.look.copy(paint = Coat(c))) } }
            ToolRow { RUNS.forEach { run -> Swatch(Coat(run), item.look.paint.colors == run) { set { val t = it as TextItem; t.copy(look = t.look.copy(paint = Coat(run, t.look.paint.direction))) } } } }
            if (item.look.paint.colors.size > 1) Pills(listOf(90f, 0f), item.look.paint.direction, { d -> set { val t = it as TextItem; t.copy(look = t.look.copy(paint = t.look.paint.copy(direction = d))) } }, { if (it == 90f) stringResource(R.string.design_from_top_bottom) else stringResource(R.string.design_from_left_right) })
        }
        is PictureItem -> {
            Dial(stringResource(R.string.design_turn_colours), item.hue.toFloat(), -180f..180f, { v -> viewModel.change { (it as PictureItem).copy(hue = v.toInt()) } }, step = 5f)
            if (Reals.isBuiltIn(item.picture)) ToolRow { listOf(0, -30, 30, 60, 100, 140, 180, -140, -100, -60).forEach { h -> Box(Modifier.size(64.dp).clip(MaterialTheme.shapes.small).border(if (item.hue == h) 4.dp else 1.dp, if (item.hue == h) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small).clickable(role = Role.Button) { set { (it as PictureItem).copy(hue = h) } }.padding(4.dp), contentAlignment = Alignment.Center) { RealPicture(item.picture, Modifier.size(56.dp), h) } } }
            Pill(stringResource(R.string.design_as_mirror), item.flip, icon = Ui.drawable.ic_flip) { set { p -> (p as PictureItem).let { it.copy(flip = !it.flip) } } }
        }
        is ArtItem -> {
            val now = item.colors.ifEmpty { item.art.colors }
            now.indices.forEach { i -> ColorStrip(now[i]) { c -> set { (it as ArtItem).copy(colors = now.mapIndexed { n, old -> if (n == i) c else old }) } } }
        }
        is FormItem -> {
            if (item.form != FormShape.LINE) {
                Text(stringResource(R.string.design_inside), style = MaterialTheme.typography.titleSmall)
                ColorStrip(item.paint?.colors?.firstOrNull() ?: 0, clear = true) { c -> set { (it as FormItem).copy(paint = if (c == 0) null else Coat(c)) } }
                ToolRow { RUNS.forEach { run -> Swatch(Coat(run), item.paint?.colors == run) { set { (it as FormItem).copy(paint = Coat(run)) } } } }
            }
            Text(stringResource(R.string.design_line), style = MaterialTheme.typography.titleSmall)
            ColorStrip(item.line) { c -> set { (it as FormItem).copy(line = c) } }
            Dial(stringResource(R.string.design_width_line_mm), item.lineWidth, 0f..10f, { v -> viewModel.change { (it as FormItem).copy(lineWidth = v) } }, step = 0.25f)
            if (item.form == FormShape.BOX) Dial(stringResource(R.string.design_round_corners_mm), item.radius, 0f..40f, { v -> viewModel.change { (it as FormItem).copy(radius = v) } })
            SwitchLine(stringResource(R.string.design_dashed), item.dashed, { v -> set { (it as FormItem).copy(dashed = v) } })
        }
        is CodeItem -> ColorStrip(item.color) { c -> set { (it as CodeItem).copy(color = c) } }
        is MonthItem -> ColorStrip(item.look.ink) { c -> set { val m = it as MonthItem; m.copy(look = m.look.copy(ink = c)) } }
        is LegendItem -> ColorStrip(item.look.paint.colors.first()) { c -> set { val l = it as LegendItem; l.copy(look = l.look.copy(paint = Coat(c))) } }
        is PhotoItem -> Unit
    }
}

// ---- Photos ----

@Composable
private fun PhotoTools(item: PhotoItem, viewModel: EditorViewModel, fitting: Boolean, onFit: (Boolean) -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var cutting by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val ratio = item.frame.w / item.frame.h
    BigButton(if (item.photo.isEmpty()) stringResource(R.string.design_put_photo) else stringResource(R.string.design_another_photo), { asking = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add_a_photo, tonal = item.photo.isNotEmpty())
    Text(stringResource(R.string.design_mm_best_dots, item.frame.w.toInt(), item.frame.h.toInt(), dots(item.frame.w), dots(item.frame.h)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (asking) PictureSheet(item.role.ifEmpty { stringResource(R.string.design_photo) }, viewModel.supplies, { asking = false }, shape = CropShape(stringResource(R.string.design_like_frame), ratio)) { asking = false; viewModel.setPhotos(it) }
    if (item.photo.isEmpty()) return
    ToolRow {
        Pill(stringResource(R.string.design_move_inside_frame), fitting, icon = Ui.drawable.ic_open_with) { onFit(!fitting) }
        Pill(stringResource(R.string.design_take_out_background), false, icon = Ui.drawable.ic_background_replace) { clearing = true }
        Pill(stringResource(R.string.design_cut_freely), false, icon = Ui.drawable.ic_crop) { cutting = true }
        Pill(stringResource(R.string.design_turn), false, icon = Ui.drawable.ic_rotate_right) { viewModel.replacePhoto({ ImageTools.apply(it, ImageEdit(quarterTurns = 1)) }, keepCrop = false) }
    }
    if (fitting) Dial(stringResource(R.string.design_how_near), item.crop.zoom * 100, 100f..400f, { v -> viewModel.change { val p = it as PhotoItem; p.copy(crop = p.crop.copy(zoom = v / 100)) } }, step = 5f)
    if (fitting) Text(stringResource(R.string.design_pull_photo_one_finger_pinch), style = MaterialTheme.typography.bodyMedium)
    if (clearing) {
        val picture by produceState<Bitmap?>(null, item.photo) { value = viewModel.photo() }
        picture?.let { CutOutScreen(it, { clearing = false }) { done, clear -> clearing = false; viewModel.cut(done, clear) } }
    }
    if (cutting) {
        val picture by produceState<Bitmap?>(null, item.photo) { value = viewModel.photo() }
        picture?.let { b ->
            val shapes = listOf(CropShape(stringResource(R.string.design_free), 0f), CropShape(stringResource(R.string.design_like_frame), ratio), CropShape(stringResource(R.string.design_card), 85.6f / 54f), CropShape("1:1", 1f), CropShape("A4", 210f / 297f))
            CropScreen(b, Quad.FULL, shapes, { q, turns ->
                cutting = false
                viewModel.replacePhoto({ whole ->
                    val upright = (0..3).all { i -> q.xs[i] == q.xs.min() || q.xs[i] == q.xs.max() } && (0..3).all { i -> q.ys[i] == q.ys.min() || q.ys[i] == q.ys.max() }
                    if (upright) cut(whole, q, turns) else ImageTools.apply(ImageTools.straighten(whole, q), ImageEdit(quarterTurns = turns))
                }, keepCrop = false)
            }, { cutting = false }, onFind = { ImageTools.findPage(b) })
        }
    }
}

@Composable
private fun FrameTools(item: PhotoItem, viewModel: EditorViewModel) {
    ToolRow {
        Pill(stringResource(R.string.design_no_frame), item.rim == null, icon = Ui.drawable.ic_close) { viewModel.rim(null) }
        Reals.kind(RealKind.FRAME).forEach { real ->
            val on = item.rim?.picture == real.name
            val label = real.label
            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.medium).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).semantics { contentDescription = label; selected = on }.clickable(role = Role.Button) { viewModel.rim(real.rim) }.padding(6.dp), contentAlignment = Alignment.Center) { RealPicture(real.name, Modifier.size(72.dp)) }
        }
    }
    if (item.rim != null) return
    ToolRow { PhotoShape.entries.forEach { s -> Pill(s.label, item.shape == s) { viewModel.remember(); viewModel.change { (it as PhotoItem).copy(shape = s, radius = if (s == PhotoShape.ROUND && item.radius == 0f) 4f else item.radius) } } } }
    if (item.shape == PhotoShape.ROUND) Dial(stringResource(R.string.design_round_corners_mm), item.radius, 0f..40f, { v -> viewModel.change { (it as PhotoItem).copy(radius = v) } })
    Dial(stringResource(R.string.design_border_mm), item.borderWidth, 0f..8f, { v -> viewModel.change { (it as PhotoItem).copy(borderWidth = v) } }, step = 0.25f)
    if (item.borderWidth > 0) ColorStrip(item.border.colors.first()) { c -> viewModel.remember(); viewModel.change { (it as PhotoItem).copy(border = Coat(c)) } }
}

@Composable
private fun LookTools(item: PhotoItem, viewModel: EditorViewModel) {
    if (item.photo.isEmpty()) {
        Text(stringResource(R.string.design_put_photo_first), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val small by produceState<Bitmap?>(null, item.photo) { value = viewModel.photo(400_000) }
    LookStrip(small, PageLook.ORIGINAL, { look -> if (look != PageLook.ORIGINAL) viewModel.treat(look) })
}

// ---- Place ----

@Composable
private fun PlaceTools(item: Item, design: Design, viewModel: EditorViewModel) {
    fun set(how: (Item) -> Item) {
        viewModel.remember()
        viewModel.change(how)
    }
    val f = item.frame
    if (item is TextItem) Pills(listOf(Side.START, Side.MIDDLE, Side.END), item.look.align, { v -> set { val t = it as TextItem; t.copy(look = t.look.copy(align = v)) } }, { when (it) { Side.START -> stringResource(R.string.design_text_left); Side.MIDDLE -> stringResource(R.string.design_text_middle); else -> stringResource(R.string.design_text_right) } })
    ToolRow(gap = 2.dp) {
        ToolButton(Ui.drawable.ic_format_align_left, stringResource(R.string.design_left), { set { it.at(it.frame.copy(x = 0f)) } })
        ToolButton(Ui.drawable.ic_align_horizontal_center, stringResource(R.string.design_middle), { set { it.at(it.frame.copy(x = (design.width - it.frame.w) / 2)) } })
        ToolButton(Ui.drawable.ic_format_align_right, stringResource(R.string.design_right), { set { it.at(it.frame.copy(x = design.width - it.frame.w)) } })
        ToolButton(Ui.drawable.ic_arrow_upward, stringResource(R.string.design_top), { set { it.at(it.frame.copy(y = 0f)) } })
        ToolButton(Ui.drawable.ic_align_vertical_center, stringResource(R.string.design_centre), { set { it.at(it.frame.copy(y = (design.height - it.frame.h) / 2)) } })
        ToolButton(Ui.drawable.ic_arrow_downward, stringResource(R.string.design_bottom), { set { it.at(it.frame.copy(y = design.height - it.frame.h)) } })
        ToolButton(Ui.drawable.ic_zoom_out_map, stringResource(R.string.design_whole_width), { set { val k = design.width / it.frame.w; it.at(it.frame.copy(x = 0f, w = design.width, h = if (it is TextItem) it.frame.h else it.frame.h * k)) } })
        ToolButton(Ui.drawable.ic_restart_alt, stringResource(R.string.design_straight), { set { it.at(it.frame.copy(angle = 0f)) } })
    }
    Dial(stringResource(R.string.design_from_left_mm), f.x, -f.w..design.width, { v -> viewModel.change { it.at(it.frame.copy(x = v)) } })
    Dial(stringResource(R.string.design_from_top_mm), f.y, -f.h..design.height, { v -> viewModel.change { it.at(it.frame.copy(y = v)) } })
    Dial(stringResource(R.string.design_width_mm), f.w, 1f..design.width * 1.5f, { v -> viewModel.change { val k = v / it.frame.w; it.at(it.frame.copy(w = v, h = if (it is TextItem) it.frame.h else it.frame.h * k)) } })
    Dial(stringResource(R.string.design_turned_degrees), if (f.angle > 180) f.angle - 360 else f.angle, -180f..180f, { v -> viewModel.change { it.at(it.frame.copy(angle = v.mod(360f))) } })
}

@Composable
private fun SeeTools(item: Item, viewModel: EditorViewModel) {
    Dial(stringResource(R.string.design_how_strong), item.opacity * 100, 0f..100f, { v -> viewModel.change { it.faded(v / 100) } }, step = 5f)
    SwitchLine(stringResource(R.string.design_hold_place), item.fixed, { v -> viewModel.remember(); viewModel.change { it.locked(v) } }, subtitle = stringResource(R.string.design_finger_does_not_pick_any))
}
