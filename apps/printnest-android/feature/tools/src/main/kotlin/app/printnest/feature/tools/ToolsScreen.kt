package app.printnest.feature.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PageRange
import app.printnest.core.model.PageRangeResult
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pills
import app.printnest.core.ui.TopBar
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PreparedDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

enum class Tool { JOIN, PICK, TURN, STAMP, NUMBER, SHRINK, UNLOCK }

data class ToolsState(
    val tool: Tool? = null, val busy: Boolean = false, val document: PreparedDocument? = null, val locked: ImportResult.Locked? = null, val error: PrintError? = null, val ready: String? = null,
)

@HiltViewModel
class ToolsViewModel @Inject constructor(private val importer: DocumentImporter, private val documents: DocumentStore, private val recents: RecentDao) : ViewModel() {
    private val _state = MutableStateFlow(ToolsState())
    val state: StateFlow<ToolsState> = _state.asStateFlow()

    fun start(tool: Tool) = _state.update { ToolsState(tool) }
    fun back() = _state.update { ToolsState() }
    fun shown() = _state.update { it.copy(ready = null) }

    fun open(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val tool = _state.value.tool ?: return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = importer.import(uris)) {
                // Joining is already done by the importer, which puts several files into one document.
                is ImportResult.Ready -> if (tool == Tool.JOIN || tool == Tool.UNLOCK) finished(result.document) else _state.update { it.copy(busy = false, document = result.document) }
                is ImportResult.Locked -> _state.update { it.copy(busy = false, locked = result) }
                is ImportResult.HandOff -> _state.update { it.copy(busy = false, error = PrintError.UnsupportedFile(result.name)) }
                is ImportResult.Failed -> _state.update { it.copy(busy = false, error = result.error) }
            }
        }
    }

    fun unlock(password: String) {
        val locked = _state.value.locked ?: return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = importer.unlock(locked, password)) {
                is ImportResult.Ready -> if (_state.value.tool == Tool.UNLOCK) finished(result.document) else _state.update { it.copy(busy = false, locked = null, document = result.document) }
                is ImportResult.Failed -> _state.update { it.copy(busy = false, error = result.error) }
                else -> _state.update { it.copy(busy = false) }
            }
        }
    }

    fun pick(range: String) = work("pages") { d, source, out ->
        val pages = (PageRange.parse(range, d.pageCount) as? PageRangeResult.Valid)?.pages ?: throw PrintException(PrintError.InvalidPageRange(range))
        PdfOutput.extract(source, pages, 0, out)
    }

    fun turn(degrees: Int) = work("turned") { d, source, out -> PdfOutput.extract(source, (0 until d.pageCount).toList(), degrees, out) }
    fun stamp(text: String) = work("stamped") { _, source, out -> PdfOutput.watermark(source, text, out) }
    fun number() = work("numbered") { _, source, out -> PdfOutput.pageNumbers(source, out) }
    fun shrink(dpi: Int) = work("small") { _, source, out -> PdfOutput.compress(source, dpi, out) }

    private fun work(suffix: String, action: (PreparedDocument, File, File) -> Unit) {
        val document = _state.value.document ?: return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val base = document.title.substringBeforeLast('.')
                finished(documents.create("$base ($suffix)", DocumentKind.PDF) { out -> action(document, documents.pdf(document.id), out) })
            } catch (e: PrintException) {
                // The private copy has a name of its own. The message uses the one that the user knows.
                _state.update { it.copy(busy = false, error = if (e.error is PrintError.CorruptFile) PrintError.CorruptFile(document.title) else e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(busy = false, error = e.asFileError()) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    private suspend fun finished(document: PreparedDocument) {
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        _state.value = ToolsState(ready = document.id)
    }
}

@Composable
private fun nameOf(tool: Tool): Pair<String, String> = when (tool) {
    Tool.JOIN -> stringResource(R.string.tools_join_files) to stringResource(R.string.tools_pdfs_photos_documents_into_one)
    Tool.PICK -> stringResource(R.string.tools_keep_some_pages) to stringResource(R.string.tools_split_out_or_reorder_pages)
    Tool.TURN -> stringResource(R.string.tools_turn_pages) to stringResource(R.string.tools_fix_sideways_scans)
    Tool.STAMP -> stringResource(R.string.tools_watermark) to stringResource(R.string.tools_words_across_every_page)
    Tool.NUMBER -> stringResource(R.string.tools_page_numbers) to stringResource(R.string.tools_1_10_at_bottom)
    Tool.SHRINK -> stringResource(R.string.tools_make_smaller) to stringResource(R.string.tools_email_upload_limits)
    Tool.UNLOCK -> stringResource(R.string.tools_remove_password) to stringResource(R.string.tools_when_know_password)
}

private fun iconOf(tool: Tool): Int = when (tool) {
    Tool.JOIN -> Ui.drawable.ic_merge
    Tool.PICK -> Ui.drawable.ic_call_split
    Tool.TURN -> Ui.drawable.ic_rotate_right
    Tool.STAMP -> Ui.drawable.ic_water_drop
    Tool.NUMBER -> Ui.drawable.ic_numbers
    Tool.SHRINK -> Ui.drawable.ic_compress
    Tool.UNLOCK -> Ui.drawable.ic_lock
}

@Composable
fun ToolsScreen(onBack: () -> Unit, onReady: (String) -> Unit, viewModel: ToolsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onReady(it) } }
    val tool = state.tool
    androidx.activity.compose.BackHandler(tool != null) { viewModel.back() }
    Scaffold(topBar = { TopBar(if (tool == null) stringResource(R.string.tools_pdf_tools) else nameOf(tool).first, if (tool == null) onBack else viewModel::back) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tool == null) {
                val tiles = LocalExtras.current.tiles
                Tool.entries.forEach { t ->
                    val (name, blurb) = nameOf(t)
                    val (container, content) = tiles[t.ordinal % tiles.size]
                    Panel(onClick = { viewModel.start(t) }, padding = 12.dp) { Line(name, subtitle = blurb, leading = { Badge(iconOf(t), container, content) }) }
                }
                Note(stringResource(R.string.tools_original_files_never_changed_every))
            } else {
                Work(tool, state, viewModel)
            }
        }
    }
}

@Composable
private fun Work(tool: Tool, state: ToolsState, viewModel: ToolsViewModel) {
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.open(it) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> viewModel.open(listOfNotNull(uri)) }
    state.error?.let { Note("${it.title}. ${it.message} ${it.nextStep}", warning = true, icon = Ui.drawable.ic_warning) }
    if (state.busy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { CircularProgressIndicator(); Text(stringResource(R.string.tools_working)) }
        return
    }
    val document = state.document
    when {
        state.locked != null -> Password(state.locked.title, viewModel::unlock)
        document == null -> {
            Text(nameOf(tool).second, style = MaterialTheme.typography.bodyLarge)
            if (tool == Tool.JOIN) Text(stringResource(R.string.tools_choose_files_order_want_them), style = MaterialTheme.typography.bodyMedium)
            BigButton(if (tool == Tool.JOIN) stringResource(R.string.tools_choose_files) else stringResource(R.string.tools_choose_file), { if (tool == Tool.JOIN) files.launch(arrayOf("*/*")) else one.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_folder_open)
        }
        else -> Panel {
            Line(document.title, subtitle = if (document.pageCount == 1) stringResource(R.string.tools_1_page) else stringResource(R.string.tools_pages, document.pageCount))
            Options(tool, document, viewModel)
        }
    }
}

@Composable
private fun Password(title: String, onUnlock: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    Panel {
        Text(stringResource(R.string.tools_locked_enter_its_password, title))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_password)) }, singleLine = true, shape = MaterialTheme.shapes.medium, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        BigButton(stringResource(R.string.tools_unlock), { onUnlock(password) }, Modifier.fillMaxWidth(), enabled = password.isNotEmpty())
    }
}

@Composable
private fun Options(tool: Tool, d: PreparedDocument, viewModel: ToolsViewModel) {
    when (tool) {
        Tool.PICK -> {
            var range by rememberSaveable { mutableStateOf("") }
            val valid = range.isNotBlank() && PageRange.parse(range, d.pageCount) is PageRangeResult.Valid
            OutlinedTextField(range, { range = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_pages_keep_order)) }, placeholder = { Text(stringResource(R.string.tools_example_3_1_2)) }, singleLine = true, isError = range.isNotBlank() && !valid, shape = MaterialTheme.shapes.medium)
            BigButton(stringResource(R.string.tools_make_new_pdf), { viewModel.pick(range) }, Modifier.fillMaxWidth(), enabled = valid)
        }
        Tool.TURN -> {
            var degrees by rememberSaveable { mutableIntStateOf(90) }
            Pills(listOf(90, 180, 270), degrees, { degrees = it }, { when (it) { 90 -> stringResource(R.string.tools_right); 180 -> stringResource(R.string.tools_upside_down); else -> stringResource(R.string.tools_left) } })
            BigButton(stringResource(R.string.tools_turn_all_pages), { viewModel.turn(degrees) }, Modifier.fillMaxWidth())
        }
        Tool.STAMP -> {
            var text by rememberSaveable { mutableStateOf("") }
            OutlinedTextField(text, { text = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tools_words)) }, singleLine = true, shape = MaterialTheme.shapes.medium)
            Row { listOf(stringResource(R.string.tools_draft), stringResource(R.string.tools_copy), stringResource(R.string.tools_confidential)).forEach { w -> TextButton({ text = w }) { Text(w) } } }
            BigButton(stringResource(R.string.tools_add_watermark), { viewModel.stamp(text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank())
        }
        Tool.NUMBER -> BigButton(stringResource(R.string.tools_add_page_numbers), viewModel::number, Modifier.fillMaxWidth())
        Tool.SHRINK -> {
            var dpi by rememberSaveable { mutableIntStateOf(130) }
            Pills(listOf(90, 130, 180), dpi, { dpi = it }, { when (it) { 90 -> stringResource(R.string.tools_smallest); 130 -> stringResource(R.string.tools_balanced); else -> stringResource(R.string.tools_sharper) } })
            Text(stringResource(R.string.tools_pages_become_pictures_so_text), style = MaterialTheme.typography.bodySmall)
            BigButton(stringResource(R.string.tools_make_smaller), { viewModel.shrink(dpi) }, Modifier.fillMaxWidth())
        }
        Tool.JOIN, Tool.UNLOCK -> Unit
    }
}
