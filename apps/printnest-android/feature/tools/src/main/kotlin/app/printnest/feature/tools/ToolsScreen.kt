package app.printnest.feature.tools

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.Parcel
import app.printnest.core.parts.SendSheet
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TileGrid
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.TopBar
import app.printnest.render.OpenFiles
import app.printnest.core.ui.R as Ui

private class Look(val icon: Int, val title: String, val words: String)

@Composable
private fun lookOf(tool: Tool): Look = when (tool) {
    Tool.SHRINK -> Look(Ui.drawable.ic_compress, stringResource(R.string.tools_make_smaller), stringResource(R.string.tools_any_size_kb_or_mb))
    Tool.SPLIT -> Look(Ui.drawable.ic_call_split, stringResource(R.string.tools_split), stringResource(R.string.tools_by_pages_or_by_size))
    Tool.JOIN -> Look(Ui.drawable.ic_merge, stringResource(R.string.tools_join_or_make_pdf), stringResource(R.string.tools_pdfs_photos_word_tiff_heic))
    Tool.CONVERT -> Look(Ui.drawable.ic_swap_horiz, stringResource(R.string.tools_convert_pdf), stringResource(R.string.tools_word_excel_powerpoint_pictures_text))
    Tool.WRITE -> Look(Ui.drawable.ic_signature, stringResource(R.string.tools_write_sign), stringResource(R.string.tools_text_marker_ticks_signature))
    Tool.PAGES -> Look(Ui.drawable.ic_grid_view, stringResource(R.string.tools_sort_pages), stringResource(R.string.tools_move_turn_cut_take_out))
    Tool.READ -> Look(Ui.drawable.ic_text_snippet, stringResource(R.string.tools_read_scan), stringResource(R.string.tools_makes_scanned_letters_searchable))
    Tool.LOCK -> Look(Ui.drawable.ic_lock, stringResource(R.string.tools_lock), stringResource(R.string.tools_only_password))
    Tool.UNLOCK -> Look(Ui.drawable.ic_lock_open, stringResource(R.string.tools_unlock), stringResource(R.string.tools_take_known_password_off))
    Tool.NUMBER -> Look(Ui.drawable.ic_numbers, stringResource(R.string.tools_page_numbers), stringResource(R.string.tools_1_10_at_bottom))
    Tool.STAMP -> Look(Ui.drawable.ic_water_drop, stringResource(R.string.tools_watermark), stringResource(R.string.tools_words_across_every_page))
    Tool.TURN -> Look(Ui.drawable.ic_rotate_right, stringResource(R.string.tools_turn_all_pages), stringResource(R.string.tools_sideways_scans))
}

/** Everything that can be done with a PDF, on this phone and without the internet. */
@Composable
fun ToolsScreen(onBack: () -> Unit, onReady: (String) -> Unit, onView: (String, String) -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tool = state.tool
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.open(it) }
    LaunchedEffect(state.view) { state.view?.let { (id, mode) -> viewModel.shown(); onView(id, mode) } }
    BackHandler(tool != null, viewModel::back)
    Scaffold(topBar = { TopBar(if (tool == null) stringResource(R.string.tools_pdf_tools) else lookOf(tool).title, if (tool == null) onBack else viewModel::back) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val made = state.made
            when {
                tool == null -> {
                    TileGrid(Tool.entries.map { t -> lookOf(t).let { TileSpec(it.icon, it.title, it.words) { viewModel.start(t) } } })
                    Note(stringResource(R.string.tools_all_happens_phone_no_file), icon = Ui.drawable.ic_lock)
                }
                made != null -> Result(made, viewModel, onReady)
                else -> Work(state, tool, viewModel) { files.launch(OpenFiles.Request(if (tool == Tool.JOIN) OpenFiles.ALL else OpenFiles.PDF, downloads = true)) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Work(state: ToolsState, tool: Tool, viewModel: ToolsViewModel, onPick: () -> Unit) {
    val context = LocalContext.current
    val document = state.document
    state.error?.let { Note("${it.message} ${it.nextStep}", warning = true) }
    when {
        state.busy -> {
            GuideArt(if (tool == Tool.READ) Guide.WRITE else Guide.PAGES, Modifier.fillMaxWidth().heightIn(max = 240.dp))
            Text(stringResource(R.string.tools_working), Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleLarge)
            if (state.progress > 0.01f) LinearProgressIndicator({ state.progress }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            BigButton(stringResource(R.string.tools_stop), viewModel::back, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_cancel, tonal = true)
        }
        state.locked != null -> Password(stringResource(R.string.tools_pdf_locked), stringResource(R.string.tools_open), viewModel::unlock)
        document == null -> {
            GuideArt(Guide.FILES, Modifier.fillMaxWidth().heightIn(max = 260.dp))
            Text(lookOf(tool).words, Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleMedium)
            BigButton(if (tool == Tool.JOIN) stringResource(R.string.tools_choose_files) else stringResource(R.string.tools_choose_pdf), onPick, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_folder_open)
            if (tool == Tool.JOIN) Text(stringResource(R.string.tools_hold_first_file_then_tap), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> {
            val tiles = LocalExtras.current.tiles
            Panel(padding = 12.dp) { Line(document.title, subtitle = (if (document.pageCount == 1) stringResource(R.string.tools_1_page) else stringResource(R.string.tools_pages, document.pageCount)) + " \u00b7 " + Formatter.formatShortFileSize(context, state.size), leading = { Badge(Ui.drawable.ic_picture_as_pdf, tiles[0].first, tiles[0].second) }) }
            Panel { Questions(tool, state, viewModel) }
        }
    }
}

@Composable
private fun ColumnScope.Questions(tool: Tool, state: ToolsState, viewModel: ToolsViewModel) {
    when (tool) {
        Tool.SHRINK -> ShrinkQuestions(state, viewModel)
        Tool.SPLIT -> SplitQuestions(state, viewModel)
        Tool.CONVERT -> ConvertQuestions(viewModel)
        Tool.READ -> {
            Text(stringResource(R.string.tools_printnest_reads_letters_scanned_pages), style = MaterialTheme.typography.bodyLarge)
            BigButton(stringResource(R.string.tools_read_pages), viewModel::read, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_text_snippet)
        }
        Tool.LOCK -> Password(stringResource(R.string.tools_new_password), stringResource(R.string.tools_lock_pdf), viewModel::lock)
        Tool.NUMBER -> BigButton(stringResource(R.string.tools_add_page_numbers), viewModel::number, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_numbers)
        Tool.STAMP -> {
            var text by rememberSaveable { mutableStateOf("COPY") }
            OutlinedTextField(text, { text = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_words)) }, singleLine = true, shape = MaterialTheme.shapes.large)
            BigButton(stringResource(R.string.tools_put_them_every_page), { viewModel.stamp(text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank(), icon = Ui.drawable.ic_water_drop)
        }
        Tool.TURN -> {
            BigButton(stringResource(R.string.tools_right), { viewModel.turn(90) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_rotate_right)
            BigButton(stringResource(R.string.tools_left), { viewModel.turn(270) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_rotate_left, tonal = true)
            BigButton(stringResource(R.string.tools_upside_down), { viewModel.turn(180) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_replay, tonal = true)
        }
        Tool.JOIN, Tool.UNLOCK, Tool.WRITE, Tool.PAGES -> Unit
    }
}

@Composable
private fun ColumnScope.ShrinkQuestions(state: ToolsState, viewModel: ToolsViewModel) {
    val context = LocalContext.current
    var goal by rememberSaveable { mutableStateOf(500_000L) }
    var typed by rememberSaveable { mutableStateOf("") }
    var mb by rememberSaveable { mutableStateOf(false) }
    var pictures by rememberSaveable { mutableStateOf(true) }
    val own = typed.replace(',', '.').toDoubleOrNull()?.let { (it * if (mb) 1_000_000 else 1_000).toLong() }?.takeIf { it >= 5_000 }
    val wanted = if (typed.isNotBlank()) own else goal
    Text(stringResource(R.string.tools_how_large_may), style = MaterialTheme.typography.titleLarge)
    Pills(listOf(0L, 100_000L, 200_000L, 500_000L, 1_000_000L, 2_000_000L, 5_000_000L), if (typed.isBlank()) goal else -1L, { goal = it; typed = "" }, { if (it == 0L) stringResource(R.string.tools_no_loss_at_all) else Formatter.formatShortFileSize(context, it) })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(typed, { v -> typed = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7) }, Modifier.weight(1f), label = { Text(stringResource(R.string.tools_own_size)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = MaterialTheme.shapes.large)
        Pills(listOf(false, true), mb, { mb = it }, { if (it) "MB" else "KB" })
    }
    if (typed.isNotBlank() || goal > 0) SwitchLine(stringResource(R.string.tools_pages_may_become_pictures), pictures, { pictures = it }, subtitle = stringResource(R.string.tools_only_when_size_cannot_reached))
    if (wanted != null && wanted >= state.size) Note(stringResource(R.string.tools_file_smaller_than_already))
    Text(stringResource(R.string.tools_first_everything_unneeded_thrown_out), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BigButton(stringResource(R.string.tools_make_smaller), { viewModel.shrink(wanted?.takeIf { it > 0 }, pictures) }, Modifier.fillMaxWidth(), enabled = typed.isBlank() || own != null, icon = Ui.drawable.ic_compress)
}

@Composable
private fun ColumnScope.SplitQuestions(state: ToolsState, viewModel: ToolsViewModel) {
    var way by rememberSaveable { mutableStateOf(SplitWay.EACH) }
    var every by rememberSaveable { mutableIntStateOf(2) }
    var ranges by rememberSaveable { mutableStateOf("1-${(state.document?.pageCount ?: 2) / 2}, ${(state.document?.pageCount ?: 2) / 2 + 1}-") }
    var size by rememberSaveable { mutableStateOf("2") }
    var mb by rememberSaveable { mutableStateOf(true) }
    val most = size.replace(',', '.').toDoubleOrNull()?.let { (it * if (mb) 1_000_000 else 1_000).toLong() } ?: 0L
    Pills(SplitWay.entries, way, { way = it }, { when (it) { SplitWay.EACH -> stringResource(R.string.tools_every_page_alone); SplitWay.EVERY -> stringResource(R.string.tools_some_pages_each); SplitWay.RANGES -> stringResource(R.string.tools_my_own_parts); SplitWay.SIZE -> stringResource(R.string.tools_by_size) } })
    when (way) {
        SplitWay.EACH -> state.document?.let { Text(if (it.pageCount == 1) stringResource(R.string.tools_there_only_1_page_so) else stringResource(R.string.tools_makes_files, it.pageCount), style = MaterialTheme.typography.bodyLarge) }
        SplitWay.EVERY -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tools_pages_each_file), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Stepper(every, { every = it }, 1..500, stringResource(R.string.tools_pages_each_file))
        }
        SplitWay.RANGES -> OutlinedTextField(ranges, { ranges = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_one_file_each_part_such)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        SplitWay.SIZE -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(size, { v -> size = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7) }, Modifier.weight(1f), label = { Text(stringResource(R.string.tools_at_most_each_file)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = MaterialTheme.shapes.large)
            Pills(listOf(false, true), mb, { mb = it }, { if (it) "MB" else "KB" })
        }
    }
    BigButton(stringResource(R.string.tools_split), { viewModel.split(way, every, ranges, most) }, Modifier.fillMaxWidth(), enabled = way != SplitWay.SIZE || most >= 5_000, icon = Ui.drawable.ic_call_split)
}

@Composable
private fun ColumnScope.ConvertQuestions(viewModel: ToolsViewModel) {
    var choice by remember { mutableStateOf(FileChoice.WORD) }
    var looks by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.tools_into_which_format), style = MaterialTheme.typography.titleLarge)
    Pills(listOf(FileChoice.WORD, FileChoice.EXCEL, FileChoice.SLIDES, FileChoice.JPG, FileChoice.PNG, FileChoice.TEXT, FileChoice.RTF), choice, { choice = it }, { it.label })
    if (choice == FileChoice.WORD || choice == FileChoice.SLIDES) {
        Pills(listOf(false, true), looks, { looks = it }, { if (it) stringResource(R.string.tools_looks_exactly_same) else stringResource(R.string.tools_text_changed) })
        Text(if (looks) stringResource(R.string.tools_each_page_becomes_picture_fills) else stringResource(R.string.tools_words_tables_edited_colours_lines), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    BigButton(stringResource(R.string.tools_convert), { viewModel.convert(choice, looks) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_swap_horiz)
}

@Composable
private fun ColumnScope.Password(title: String, action: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var seen by remember { mutableStateOf(false) }
    Text(title, style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_password)) }, singleLine = true, visualTransformation = if (seen) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = MaterialTheme.shapes.large,
    )
    Pill(stringResource(R.string.tools_show), seen, icon = Ui.drawable.ic_visibility) { seen = !seen }
    Text(stringResource(R.string.tools_used_phone_only_not_kept), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BigButton(action, { onDone(text) }, Modifier.fillMaxWidth(), enabled = text.isNotEmpty(), icon = Ui.drawable.ic_lock)
}

@Composable
private fun ColumnScope.Result(made: Made, viewModel: ToolsViewModel, onReady: (String) -> Unit) {
    val context = LocalContext.current
    var parcel by remember { mutableStateOf<Parcel?>(null) }
    val size = remember(made) { made.files.sumOf { it.length() } }
    GuideArt(Guide.READY, Modifier.size(260.dp, 163.dp).align(Alignment.CenterHorizontally))
    Panel {
        Text(made.title, style = MaterialTheme.typography.titleLarge)
        val now = Formatter.formatShortFileSize(context, size)
        Text(if (made.files.size > 1) stringResource(R.string.tools_files_together, made.files.size, now) else if (made.before > 0) stringResource(R.string.tools_from, Formatter.formatShortFileSize(context, made.before), now) else now, style = MaterialTheme.typography.headlineSmall)
        if (made.before > 0 && made.files.size == 1) {
            if (!made.reached) Note(if (made.everything) stringResource(R.string.tools_does_not_get_smaller_than) else stringResource(R.string.tools_does_not_get_smaller_than_2), warning = true)
            else if (made.asPictures && made.dpi < READABLE) Note(stringResource(R.string.tools_letters_hard_read_at_size), warning = true)
            Text(if (made.lossless) stringResource(R.string.tools_nothing_was_lost_every_letter) else if (made.asPictures) stringResource(R.string.tools_pages_pictures_now) else stringResource(R.string.tools_letters_as_sharp_as_before), style = MaterialTheme.typography.bodyMedium)
        }
        made.words?.let { n -> Text(if (n == 0) stringResource(R.string.tools_every_page_has_letters_already) else stringResource(R.string.tools_words_searched_copied_now, n), style = MaterialTheme.typography.bodyLarge) }
        made.files.take(MOST_SHOWN).takeIf { it.size > 1 }?.forEach { Line(it.name, subtitle = Formatter.formatShortFileSize(context, it.length())) }
    }
    made.document?.let { d -> BigButton(stringResource(R.string.tools_look_print), { viewModel.shown(); onReady(d.id) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print) }
    BigButton(stringResource(R.string.tools_save_or_send), { parcel = viewModel.parcel(made) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_download, tonal = made.document != null)
    parcel?.let { SendSheet(it, { parcel = null }) }
}

private const val MOST_SHOWN = 12

/** Below this many dots per inch small print turns grey. */
private const val READABLE = 110
