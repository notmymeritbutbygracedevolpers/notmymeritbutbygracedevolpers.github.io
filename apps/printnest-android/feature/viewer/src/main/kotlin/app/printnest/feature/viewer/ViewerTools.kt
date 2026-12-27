package app.printnest.feature.viewer

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.parts.CropScreen
import app.printnest.core.parts.MarkupBar
import app.printnest.core.parts.MarkupPage
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberMarkup
import app.printnest.core.parts.rememberZoom
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.TopBar
import app.printnest.render.FormField
import app.printnest.render.FormKind
import app.printnest.render.OpenFiles
import app.printnest.render.PagePlace
import app.printnest.render.Quad
import app.printnest.core.ui.R as Ui

/** Goes back to reading. When there is [work] that has not been saved yet, it asks first. */
@Composable
private fun leaving(viewModel: ViewerViewModel, work: Boolean, onKeep: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    val leave: () -> Unit = { if (work) asking = true else viewModel.setMode(ViewerMode.READ) }
    BackHandler(onBack = leave)
    if (asking) {
        AlertDialog(
            { asking = false }, title = { Text(stringResource(R.string.viewer_keep_changes)) }, text = { Text(stringResource(R.string.viewer_they_not_saved_yet)) },
            confirmButton = { Button({ asking = false; onKeep() }) { Text(stringResource(R.string.viewer_keep_them)) } }, dismissButton = { TextButton({ asking = false; viewModel.setMode(ViewerMode.READ) }) { Text(stringResource(R.string.viewer_throw_away)) } },
        )
    }
    return leave
}

/** Writing on the pages: text, pen, marker, ticks, signatures, pictures, and covering things up. */
@Composable
internal fun MarkPane(state: ViewerState, viewModel: ViewerViewModel) {
    val markup = rememberMarkup(state.document?.id, emptyList())
    var page by rememberSaveable { mutableIntStateOf(0) }
    val size = state.sizes.getOrNull(page) ?: return
    val zoom = rememberZoom()
    val image by produceState<Bitmap?>(null, page) { value = viewModel.page(page, 1500) }
    val leave = leaving(viewModel, markup.marks.isNotEmpty()) { viewModel.saveMarks(markup.marks) }
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.viewer_page_2, page + 1, state.sizes.size), leave) {
                IconButton({ page--; zoom.fit() }, enabled = page > 0) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.viewer_page_before)) }
                IconButton({ page++; zoom.fit() }, enabled = page < state.sizes.size - 1) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.viewer_next_page)) }
                IconButton({ viewModel.saveMarks(markup.marks) }, enabled = markup.marks.isNotEmpty() && !state.busy) { Glyph(Ui.drawable.ic_check, label = stringResource(R.string.viewer_done)) }
            }
        },
        bottomBar = { Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) { MarkupBar(markup, viewModel.signs, page, size, Modifier.navigationBarsPadding().padding(vertical = 10.dp)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { padding ->
        ZoomBox(zoom, Modifier.fillMaxSize().padding(padding), oneFinger = false) {
            MarkupPage(markup, page, size, viewModel.marks, Modifier.padding(12.dp).shadow(6.dp).background(Color.White)) { image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) } ?: CircularProgressIndicator() }
        }
    }
}

/** All pages at a glance: turn, move, copy, take out, add, or keep only some of them. */
@Composable
internal fun PagesPane(state: ViewerState, viewModel: ViewerViewModel) {
    var places by remember(state.document?.id) { mutableStateOf(state.sizes.indices.map { PagePlace(it) }) }
    var picked by remember { mutableStateOf(emptySet<Int>()) }
    var cropping by remember { mutableStateOf(false) }
    val changed = places != state.sizes.indices.map { PagePlace(it) }
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.insert(it, picked.maxOrNull()?.plus(1) ?: state.sizes.size) }
    fun edit(change: (List<PagePlace>) -> List<PagePlace>) { places = change(places); picked = emptySet() }
    val leave = leaving(viewModel, changed && places.isNotEmpty()) { viewModel.arrange(places) }
    Scaffold(
        topBar = {
            TopBar(if (picked.isEmpty()) stringResource(R.string.viewer_sort_pages) else stringResource(R.string.viewer_picked, picked.size), leave) {
                IconButton({ picked = if (picked.size == places.size) emptySet() else places.indices.toSet() }) { Glyph(Ui.drawable.ic_select_all, label = stringResource(R.string.viewer_pick_all)) }
                IconButton({ viewModel.arrange(places) }, enabled = changed && places.isNotEmpty() && !state.busy) { Glyph(Ui.drawable.ic_check, label = stringResource(R.string.viewer_done)) }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState()).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val any = picked.isNotEmpty()
                    ToolButton(Ui.drawable.ic_rotate_right, stringResource(R.string.viewer_turn), { places = places.mapIndexed { i, p -> if (i in picked) p.copy(turns = (p.turns + 1) % 4) else p } }, enabled = any)
                    ToolButton(Ui.drawable.ic_arrow_back, stringResource(R.string.viewer_earlier), { shift(places, picked, -1)?.let { (p, k) -> places = p; picked = k } }, enabled = any)
                    ToolButton(Ui.drawable.ic_arrow_forward, stringResource(R.string.viewer_later), { shift(places, picked, 1)?.let { (p, k) -> places = p; picked = k } }, enabled = any)
                    ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.viewer_copy), { edit { l -> l.flatMapIndexed { i, p -> if (i in picked) listOf(p, p) else listOf(p) } } }, enabled = any)
                    ToolButton(Ui.drawable.ic_delete, stringResource(R.string.viewer_take_out), { edit { l -> l.filterIndexed { i, _ -> i !in picked } } }, enabled = any && picked.size < places.size)
                    ToolButton(Ui.drawable.ic_library_add_check, stringResource(R.string.viewer_keep_only_these), { edit { l -> l.filterIndexed { i, _ -> i in picked } } }, enabled = any)
                    ToolButton(Ui.drawable.ic_add, stringResource(R.string.viewer_empty_page), { val at = picked.maxOrNull()?.plus(1) ?: places.size; edit { l -> l.subList(0, at) + PagePlace(-1) + l.subList(at, l.size) } })
                    ToolButton(Ui.drawable.ic_upload_file, stringResource(R.string.viewer_add_file), { files.launch(OpenFiles.Request(OpenFiles.ALL, downloads = true)) }, enabled = !changed)
                    ToolButton(Ui.drawable.ic_crop, stringResource(R.string.viewer_cut_edges), { cropping = true }, enabled = !changed)
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(places) { i, p ->
                val on = i in picked
                val shape = MaterialTheme.shapes.small
                val name = stringResource(R.string.viewer_page, i + 1)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.76f).clip(shape).background(Color.White).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape).clickable(role = Role.Checkbox) { picked = if (on) picked - i else picked + i }.semantics { contentDescription = name; selected = on }, contentAlignment = Alignment.Center) {
                        val image by produceState<Bitmap?>(null, p.index) { value = if (p.index >= 0) viewModel.page(p.index, 260) else null }
                        image?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(4.dp).rotate(p.turns * 90f)) }
                        if (on) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(26.dp).clip(CircleShape).background(Inks.Green), contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_check, size = 18.dp, tint = Color.White) }
                    }
                    Text(if (p.index < 0) stringResource(R.string.viewer_empty) else "${p.index + 1}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
    if (cropping) {
        val page = picked.minOrNull() ?: 0
        val image by produceState<Bitmap?>(null, page) { value = viewModel.page(page, 1200) }
        image?.let { b -> CropScreen(b, Quad.inset(0.04f), emptyList(), { q, _ -> cropping = false; viewModel.crop(q.xs.min(), q.ys.min(), 1 - q.xs.max(), 1 - q.ys.max(), picked.ifEmpty { null }) }, { cropping = false }, canSlant = false) }
    }
}

/** Moves the picked pages one place on. Null when they are at the end already. */
private fun shift(places: List<PagePlace>, picked: Set<Int>, by: Int): Pair<List<PagePlace>, Set<Int>>? {
    if (picked.any { it + by !in places.indices }) return null
    val out = places.toMutableList()
    for (i in if (by < 0) picked.sorted() else picked.sortedDescending()) out.add(i + by, out.removeAt(i))
    return out to picked.map { it + by }.toSet()
}

/** The fields of a form as a simple list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormSheet(fields: List<FormField>, onDismiss: () -> Unit, onDone: (Map<String, String>, Boolean) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    val values = remember { mutableStateMapOf<String, String>().apply { fields.forEach { put(it.name, it.value) } } }
    var fixed by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.viewer_fill_form), style = MaterialTheme.typography.headlineSmall)
        fields.forEach { f ->
            when (f.kind) {
                FormKind.TEXT -> OutlinedTextField(values[f.name].orEmpty(), { values[f.name] = it }, Modifier.fillMaxWidth(), label = { Text(f.label) }, shape = MaterialTheme.shapes.medium)
                FormKind.CHECK -> Row(Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Checkbox) { values[f.name] = if (values[f.name].isNullOrEmpty()) "on" else "" }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(!values[f.name].isNullOrEmpty(), null, Modifier.padding(12.dp))
                    Text(f.label, Modifier.weight(1f))
                }
                FormKind.CHOICE -> {
                    Text(f.label, style = MaterialTheme.typography.labelLarge)
                    if (f.options.size <= MOST_PILLS) Pills(f.options, values[f.name].orEmpty(), { values[f.name] = it }, { it }) else {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { f.options.forEach { o -> Pill(o, values[f.name] == o) { values[f.name] = o } } }
                    }
                }
            }
        }
        SwitchLine(stringResource(R.string.viewer_nobody_change_answers), fixed, { fixed = it }, subtitle = stringResource(R.string.viewer_they_become_part_page))
        BigButton(stringResource(R.string.viewer_done), { onDone(values.toMap(), fixed) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_check)
    }
}

private const val MOST_PILLS = 6
