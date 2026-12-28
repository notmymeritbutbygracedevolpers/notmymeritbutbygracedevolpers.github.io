package app.printnest.feature.design

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Face
import app.printnest.core.design.FormShape
import app.printnest.core.design.Memorials
import app.printnest.core.design.Ornament
import app.printnest.core.design.Real
import app.printnest.core.design.RealKind
import app.printnest.core.design.Reals
import app.printnest.core.design.TextLook
import app.printnest.core.design.TextStyles
import app.printnest.core.design.Tint
import app.printnest.core.parts.ArtPicture
import app.printnest.core.parts.LetterSample
import app.printnest.core.parts.RealPicture
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.R as Ui

/** The parts of the collection. */
internal enum class Drawer { ALL, FRAMES, FLOWERS, THINGS, DRAWN, FORMS }

/** The whole collection of pictures, drawings and shapes, with a search. One tap puts something on the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ElementSheet(first: Drawer, onDismiss: () -> Unit, viewModel: EditorViewModel) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    var drawer by remember { mutableStateOf(first) }
    var words by remember { mutableStateOf("") }
    val own = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> uri?.let { viewModel.addOwn(it); onDismiss() } }
    fun fits(label: String) = words.isBlank() || words.trim().split(' ').all { label.contains(it, ignoreCase = true) }
    fun reals(kind: RealKind) = Reals.kind(kind).filter { fits(it.label) || fits(kind.label) }
    val pick: (Real) -> Unit = { viewModel.addReal(it); onDismiss() }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(words, { words = it; if (it.isNotBlank()) drawer = Drawer.ALL }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.design_search_gold_roses_cross)) }, leadingIcon = { Glyph(Ui.drawable.ic_search) }, singleLine = true, shape = MaterialTheme.shapes.large)
        ToolRow {
            Drawer.entries.forEach { d ->
                Pill(when (d) { Drawer.ALL -> stringResource(R.string.design_everything); Drawer.FRAMES -> stringResource(R.string.design_frames); Drawer.FLOWERS -> stringResource(R.string.design_flowers); Drawer.THINGS -> stringResource(R.string.design_candles_crosses); Drawer.DRAWN -> stringResource(R.string.design_drawings); Drawer.FORMS -> stringResource(R.string.design_shapes_lines_codes) }, drawer == d) { drawer = d }
            }
        }
        LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.heightIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((d, kind) in listOf(Drawer.FRAMES to RealKind.FRAME, Drawer.FLOWERS to RealKind.FLOWERS, Drawer.THINGS to RealKind.THING)) {
                if (drawer != Drawer.ALL && drawer != d) continue
                val list = reals(kind)
                if (list.isEmpty()) continue
                item(key = "title ${kind.name}", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(kind.label) }
                items(list, key = { it.id }) { real -> Cell(real.label, { pick(real) }) { RealPicture(real.name, Modifier.fillMaxSize().padding(6.dp)) } }
            }
            if (drawer == Drawer.ALL || drawer == Drawer.FORMS) {
                item(key = "title forms", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.design_shapes_lines_codes)) }
                item(key = "box") { val l = stringResource(R.string.design_box); Cell(l, { viewModel.addForm(FormShape.BOX); onDismiss() }) { Glyph(Ui.drawable.ic_crop_square, size = 48.dp) } }
                item(key = "oval") { val l = stringResource(R.string.design_circle); Cell(l, { viewModel.addForm(FormShape.OVAL); onDismiss() }) { Glyph(Ui.drawable.ic_circle, size = 48.dp) } }
                item(key = "line") { val l = stringResource(R.string.design_line); Cell(l, { viewModel.addForm(FormShape.LINE); onDismiss() }) { Glyph(Ui.drawable.ic_remove, size = 48.dp) } }
                item(key = "code") { val l = stringResource(R.string.design_code); Cell(l, { viewModel.addCode(); onDismiss() }) { Glyph(Ui.drawable.ic_qr_code_2, size = 48.dp) } }
                item(key = "own") { val l = stringResource(R.string.design_my_picture); Cell(l, { own.launch(arrayOf("image/png", "image/webp")) }) { Glyph(Ui.drawable.ic_upload, size = 40.dp) } }
            }
            if (drawer == Drawer.ALL || drawer == Drawer.DRAWN) {
                val list = Ornament.entries.filter { fits(it.label) }
                if (list.isNotEmpty()) item(key = "title drawn", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.design_drawings)) }
                items(list, key = { it.name }) { art -> Cell(art.label, { viewModel.addArt(art); onDismiss() }) { ArtPicture(art, Modifier.size(64.dp)) } }
            }
        }
    }
}

@Composable
private fun Cell(label: String, onClick: () -> Unit, content: @Composable () -> Unit) = Column(Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { content() }
    Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Things to write, large and small, and ready styles as they will look. */
@Composable
internal fun TextShelf(viewModel: EditorViewModel) {
    ToolRow {
        BigButton(stringResource(R.string.design_add_title), { viewModel.addText(TextStyles.ALL.first { it.label == "Maroon" }, Memorials.TITLES.first(), 0.11f) }, icon = Ui.drawable.ic_format_size)
        BigButton(stringResource(R.string.design_add_text), { viewModel.addText() }, icon = Ui.drawable.ic_text_fields, tonal = true)
    }
    ToolRow {
        TextStyles.ALL.forEach { style ->
            val look = style.on(TextLook(Face.DYUTHI))
            val light = style.colors.all { Tint.light(it) > 0.72f } && style.outlineWidth == 0f
            val label = style.label
            Box(Modifier.size(150.dp, 64.dp).clip(MaterialTheme.shapes.small).background(if (light) Color(0xFF3A3F4B) else Color(0xFFF3F4F6)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small).semantics { contentDescription = label }.clickable(role = Role.Button) { viewModel.addText(style, label, 0.08f) }) {
                LetterSample(label, look, 150f / 64f, Modifier.matchParentSize())
            }
        }
    }
    ToolRow { Memorials.TITLES.forEach { t -> Pill(t, false) { viewModel.addText(TextStyles.ALL.first { it.label == "Gold with a rim" }, t, 0.1f) } } }
}
