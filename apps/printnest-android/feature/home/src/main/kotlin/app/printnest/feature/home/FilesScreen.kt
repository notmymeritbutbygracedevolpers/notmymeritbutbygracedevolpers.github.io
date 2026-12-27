package app.printnest.feature.home

import android.content.ActivityNotFoundException
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.data.RecentEntity
import app.printnest.core.parts.start
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.openAppSettings
import app.printnest.render.FileKind
import app.printnest.render.FoundFile
import app.printnest.render.OpenFiles
import app.printnest.render.WatchedFolder
import app.printnest.render.WatchedFolders
import app.printnest.core.ui.R as Ui

private enum class Show { ALL, PDF, PHOTOS, DOCUMENTS }

private fun Show.fits(kind: FileKind): Boolean = when (this) {
    Show.ALL -> true
    Show.PDF -> kind == FileKind.PDF
    Show.PHOTOS -> kind == FileKind.IMAGE
    Show.DOCUMENTS -> kind != FileKind.PDF && kind != FileKind.IMAGE
}

private fun Show.fits(kind: String): Boolean = when (this) {
    Show.ALL -> true
    Show.PDF -> kind == "PDF"
    Show.PHOTOS -> kind == "PHOTO" || kind == "CREATED"
    Show.DOCUMENTS -> kind != "PDF" && kind != "PHOTO"
}

/** Every file that can be reached quickly: Android's own lists, the newest files of connected folders, and what was opened before. With [pdfs] it starts with those alone. */
@Composable
fun FilesScreen(pdfs: Boolean, onBack: () -> Unit, onDocument: (String) -> Unit, onPhotos: () -> Unit, viewModel: HomeViewModel = hiltViewModel()) {
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val near by viewModel.near.collectAsStateWithLifecycle()
    val import by viewModel.opener.state.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(if (pdfs) Show.PDF else Show.ALL) }
    var chosen by remember { mutableStateOf<Set<Uri>>(emptySet()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val files = rememberLauncherForActivityResult(OpenFiles()) { viewModel.open(it) }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { viewModel.open(it) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    GoOn(import, viewModel.opener, onDocument, onPhotos)

    val found = near.found.filter { show.fits(it.kind) && it.name.contains(search.trim(), ignoreCase = true) }
    val opened = recent.filter { show.fits(it.kind) && it.title.contains(search.trim(), ignoreCase = true) }
    Scaffold(
        topBar = { TopBar(stringResource(R.string.home_files), onBack) },
        bottomBar = {
            if (chosen.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ chosen = emptySet() }) { Text(stringResource(R.string.home_clear)) }
                        BigButton(if (chosen.size == 1) stringResource(R.string.home_open_1_file) else stringResource(R.string.home_open_files_together, chosen.size), { viewModel.open(near.found.map { it.uri }.filter { it in chosen }); chosen = emptySet() }, Modifier.weight(1f))
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Panel(padding = 10.dp) { Shortcuts({ types, downloads -> files.launch(OpenFiles.Request(types, downloads)) }) { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } } }
            item {
                OutlinedTextField(
                    search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.home_search_recent_files)) }, singleLine = true, shape = MaterialTheme.shapes.large, leadingIcon = { Glyph(Ui.drawable.ic_search) },
                    trailingIcon = if (search.isEmpty()) null else ({ IconButton({ search = "" }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.home_clear)) } }),
                )
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Show.entries.forEach { s -> Pill(when (s) { Show.ALL -> stringResource(R.string.home_everything); Show.PDF -> stringResource(R.string.home_pdf); Show.PHOTOS -> stringResource(R.string.home_photos); Show.DOCUMENTS -> stringResource(R.string.home_documents) }, s == show) { show = s } }
                }
            }
            item { AllFiles(near.all, viewModel) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(if (near.all) stringResource(R.string.home_newest_phone) else stringResource(R.string.home_newest_folders), Modifier.weight(1f))
                    TextButton({ adding = true }) { Text(stringResource(R.string.home_add_folder)) }
                }
            }
            if (near.searching) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            when {
                near.folders.isEmpty() && !near.all -> item { Note(stringResource(R.string.home_connect_folder_where_files_arrive), action = stringResource(R.string.home_add_folder)) { adding = true } }
                found.isEmpty() && !near.searching -> item { Text(stringResource(R.string.home_nothing_here_printed), Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else -> items(found, key = { "f" + it.uri }) { f -> FoundRow(f, f.uri in chosen, { chosen = if (f.uri in chosen) chosen - f.uri else chosen + f.uri }) { viewModel.open(listOf(f.uri)) } }
            }
            if (near.folders.isNotEmpty()) item { Folders(near.folders, viewModel::disconnect) }
            if (opened.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.home_opened_before)) }
                items(opened, key = { "r" + it.documentId }) { r -> OpenedRow(r, viewModel, { onDocument(r.documentId) }) { viewModel.forget(r.documentId) } }
            }
        }
    }
    if (adding) AddFolder({ adding = false }) { viewModel.connect(it) }
    ImportDialogs(import, viewModel.opener, viewModel::unlock)
}

@Composable
private fun Shortcuts(onFiles: (List<String>, Boolean) -> Unit, onPhotos: () -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    ToolButton(Ui.drawable.ic_download, stringResource(R.string.home_downloads), { onFiles(OpenFiles.ALL, true) })
    ToolButton(Ui.drawable.ic_picture_as_pdf, stringResource(R.string.home_pdf_files), { onFiles(OpenFiles.PDF, true) })
    ToolButton(Ui.drawable.ic_photo_library, stringResource(R.string.home_photos), onPhotos)
    ToolButton(Ui.drawable.ic_article, stringResource(R.string.home_word_excel), { onFiles(OpenFiles.OFFICE, true) })
    ToolButton(Ui.drawable.ic_folder_open, stringResource(R.string.home_all_files), { onFiles(OpenFiles.ALL, false) })
}

@Composable
private fun FoundRow(f: FoundFile, chosen: Boolean, onChoose: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    val details = remember(f) { listOf(age(f.modified), Formatter.formatShortFileSize(context, f.size), f.folder).filter { it.isNotBlank() }.joinToString(" \u00b7 ") }
    val name = stringResource(R.string.home_choose, f.name)
    Panel(onClick = onOpen, padding = 8.dp) {
        Line(f.name, subtitle = details, leading = { Thumb(lookOf(f.kind), pictureOf(f), Modifier.size(52.dp)) }, trailing = { Checkbox(chosen, { onChoose() }, Modifier.semantics { contentDescription = name }) })
    }
}

private fun age(time: Long): String = if (time <= 0) "" else DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()

@Composable
private fun OpenedRow(r: RecentEntity, viewModel: HomeViewModel, onOpen: () -> Unit, onForget: () -> Unit) {
    val pages = if (r.pages == 1) stringResource(R.string.home_1_page) else stringResource(R.string.home_pages, r.pages)
    val details = remember(r) { age(r.openedAt) }
    Panel(onClick = onOpen, padding = 8.dp) {
        Line(
            r.title, subtitle = "$pages \u00b7 $details", leading = { Thumb(lookOf(r.kind), viewModel.pictureOf(r), Modifier.size(52.dp)) },
            trailing = { IconButton(onForget) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.home_remove_from_list, r.title)) } },
        )
    }
}

@Composable
private fun Folders(folders: List<WatchedFolder>, onRemove: (WatchedFolder) -> Unit) = Panel(padding = 10.dp) {
    folders.forEach { f -> Line(f.name, subtitle = stringResource(R.string.home_connected_folder), leading = { Glyph(Ui.drawable.ic_folder) }, trailing = { IconButton({ onRemove(f) }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.home_disconnect, f.name)) } }) }
}

@Composable
private fun AddFolder(onDismiss: () -> Unit, onFolder: (Uri) -> Unit) {
    var missing by remember { mutableStateOf(false) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(onFolder)
        onDismiss()
    }
    fun ask(start: Uri) {
        try {
            tree.launch(start)
        } catch (_: ActivityNotFoundException) {
            missing = true
        }
    }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.home_add_folder)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.home_android_opens_next_press_use))
                Line(stringResource(R.string.home_whatsapp_documents), subtitle = stringResource(R.string.home_pdfs_files_people_send), leading = { Glyph(Ui.drawable.ic_chat) }, onClick = { ask(WatchedFolders.WHATSAPP) })
                Line(stringResource(R.string.home_another_folder), subtitle = stringResource(R.string.home_example_documents_or_scans), leading = { Glyph(Ui.drawable.ic_folder_special) }, onClick = { ask(WatchedFolders.DOCUMENTS) })
                if (missing) Note(stringResource(R.string.home_phone_has_no_app_choosing), warning = true)
            }
        },
        confirmButton = {}, dismissButton = { Button(onDismiss) { Text(stringResource(R.string.home_cancel)) } },
    )
}

private const val MAX_PHOTOS = 60

/** The switch for all files. It belongs to Android, so turning it opens the right page of the settings. */
@Composable
internal fun AllFiles(on: Boolean, viewModel: HomeViewModel) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.answeredFiles() }
    val open: () -> Unit = {
        val page = viewModel.fileSettings()
        if (page == null) ask.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE) else {
            viewModel.answeredFiles()
            context.start(page)
        }
    }
    Panel(padding = 12.dp) { SwitchLine(stringResource(R.string.home_show_all_files_phone), on, { if (on && viewModel.fileSettings() == null) context.openAppSettings() else open() }, subtitle = if (on) stringResource(R.string.home_files_stay_phone_switch_off) else stringResource(R.string.home_choice_app_works_without_too)) }
}
