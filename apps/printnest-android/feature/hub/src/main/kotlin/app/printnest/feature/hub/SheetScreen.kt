package app.printnest.feature.hub

import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.design.Guide
import app.printnest.core.hub.Reason
import app.printnest.core.hub.Sync
import app.printnest.core.model.PrintError
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.start
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.Turns
import app.printnest.core.ui.troubleOf
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.HubSettings
import app.printnest.hub.data.HubStore
import app.printnest.hub.data.HubSync
import app.printnest.hub.data.SyncResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.Line as Entry
import app.printnest.core.ui.R as Ui

data class SheetState(val busy: Boolean = false, val error: PrintError? = null, val copied: Boolean = false, val result: SyncResult? = null, val send: Intent? = null, val waiting: Int = 0, val key: String = "")

/** Links the phone with a Google Sheet of the user, and shows how the two are getting on. */
@HiltViewModel
class SheetViewModel @Inject constructor(@ApplicationContext private val context: Context, private val sync: HubSync, private val prefs: HubPrefs, private val store: HubStore) : ViewModel(Mishaps.scope()) {
    val settings: StateFlow<HubSettings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val syncing: StateFlow<Boolean> = sync.busy
    private val _state = MutableStateFlow(SheetState())
    val state: StateFlow<SheetState> = _state.asStateFlow()

    init {
        viewModelScope.launch { count() }
    }

    private suspend fun count() {
        store.open()
        _state.update { it.copy(waiting = store.waiting(MOST).size, key = sync.key()) }
    }

    private val turns = Turns(viewModelScope) { busy -> _state.update { it.copy(busy = busy) } }

    private fun doing(name: String, block: suspend () -> Unit) {
        _state.update { it.copy(error = null, result = null) }
        turns.add(name) {
            troubleOf(block)?.let { error -> _state.update { it.copy(error = error) } }
            count()
        }
    }

    fun copy() = doing("copy") {
        context.copy(sync.script())
        _state.update { it.copy(copied = true) }
    }

    /** The script as a file, for a mail to oneself or for Google Drive. */
    fun send() = doing("send") {
        val file = File(context.cacheDir, "shared/printnest-hub-script.txt").apply { parentFile?.mkdirs() }
        withContext(Dispatchers.IO) { file.writeText(sync.script()) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        _state.update { it.copy(copied = true, send = Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, "PrintNest Hub").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
    }

    fun sent() = _state.update { it.copy(send = null) }

    /** The phone keeps the address, tries it, and sends everything over at once. */
    fun link(address: String) = doing("link") {
        val hello = sync.link(address)
        val result = if (hello.worked) { sync.wake(); sync.run() } else hello
        _state.update { it.copy(result = result) }
    }

    fun useKey(key: String) = doing("key") { sync.setKey(key) }
    fun run() = doing("run") { sync.run().let { r -> _state.update { it.copy(result = r) } } }
    fun unlink() = doing("unlink") { sync.unlink() }

    fun change(edit: (HubSettings) -> HubSettings) {
        viewModelScope.launch { prefs.change(edit) }
    }

    private companion object {
        const val MOST = 5000
    }
}

@Composable
private fun reason(result: SyncResult): String = when {
    result.offline -> stringResource(R.string.hub_there_no_internet_connection_right)
    result.reason == Reason.WRONG_KEY -> stringResource(R.string.hub_script_sheet_belongs_another_phone)
    result.reason == Reason.BUSY -> stringResource(R.string.hub_sheet_busy_tried_again_by)
    result.reason == Reason.NOT_A_SHEET -> stringResource(R.string.hub_address_does_not_answer_like)
    else -> stringResource(R.string.hub_sheet_has_answered_error, result.detail.ifBlank { "?" })
}

@Composable
private fun Step(number: Int, title: String, text: String, content: @Composable () -> Unit = {}) = Panel(padding = 16.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { Text("$number", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}

@Composable
fun SheetScreen(onBack: () -> Unit, viewModel: SheetViewModel = hiltViewModel()) {
    val known by viewModel.settings.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val settings = known ?: return
    val context = LocalContext.current
    LaunchedEffect(state.send) { state.send?.let { viewModel.sent(); context.start(it) } }
    Scaffold(topBar = { TopBar(stringResource(R.string.hub_google_sheet_computer), onBack) }, containerColor = MaterialTheme.colorScheme.background) { inside ->
        Column(Modifier.fillMaxSize().padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.busy || syncing) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Note("${it.message} ${it.nextStep}", warning = true) }
            state.result?.let { r -> if (r.worked) Note(stringResource(R.string.hub_everything_same_both_sides_sent, r.sent, r.got, r.files), icon = Ui.drawable.ic_check_circle) else Note(reason(r), warning = true) }
            if (settings.sheet.isEmpty()) Linking(state, viewModel) else Linked(settings, state, viewModel)
        }
    }
}

@Composable
private fun Linking(state: SheetState, viewModel: SheetViewModel) {
    var address by rememberSaveable { mutableStateOf("") }
    var key by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    GuideArt(Guide.LINK, Modifier.fillMaxWidth().heightIn(max = 220.dp))
    Text(stringResource(R.string.hub_clients_policies_jobs_books_also), style = MaterialTheme.typography.bodyLarge)
    Step(1, stringResource(R.string.hub_get_script), stringResource(R.string.hub_send_computer_example_by_mail)) {
        BigButton(stringResource(R.string.hub_send_script), viewModel::send, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Ui.drawable.ic_send)
        BigButton(stringResource(R.string.hub_copy_script), viewModel::copy, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Ui.drawable.ic_content_copy, tonal = true)
        if (state.copied) Text(stringResource(R.string.hub_done_do_not_show_script), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    Step(2, stringResource(R.string.hub_paste_into_new_google_sheet), stringResource(R.string.hub_open_new_sheet_then_extensions)) {
        BigButton(stringResource(R.string.hub_new_google_sheet), { context.start(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://sheets.new"))) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_table_chart, tonal = true)
    }
    Step(3, stringResource(R.string.hub_deploy), stringResource(R.string.hub_deploy_then_new_deployment_then))
    Step(4, stringResource(R.string.hub_link_phone), stringResource(R.string.hub_paste_web_app_address_ends)) {
        WordField(stringResource(R.string.hub_web_app_address), address, { address = it.trim() }, Modifier.fillMaxWidth(), type = KeyboardType.Uri)
        BigButton(stringResource(R.string.hub_link), { viewModel.link(address) }, Modifier.fillMaxWidth(), enabled = !state.busy && Sync.isAddress(address), icon = Ui.drawable.ic_link)
        if (address.length > 12 && !Sync.isAddress(address)) Text(stringResource(R.string.hub_address_starts_https_script_google), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Panel(padding = 16.dp) {
        Entry(stringResource(R.string.hub_another_phone_linked_already), subtitle = stringResource(R.string.hub_then_only_address_key_phone), leading = { Glyph(Ui.drawable.ic_devices) }, onClick = { second = !second })
        if (second) {
            WordField(stringResource(R.string.hub_key_other_phone), key, { key = it.trim() }, Modifier.fillMaxWidth())
            BigButton(stringResource(R.string.hub_use_key), { viewModel.useKey(key) }, Modifier.fillMaxWidth(), enabled = !state.busy && key.length >= 24 && key.all(Char::isLetterOrDigit), icon = Ui.drawable.ic_key, tonal = true)
            if (state.key == key && key.isNotEmpty()) Text(stringResource(R.string.hub_key_set_now_link_phone), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Linked(settings: HubSettings, state: SheetState, viewModel: SheetViewModel) {
    val context = LocalContext.current
    var leaving by remember { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf(false) }
    Panel(padding = 16.dp, container = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph(if (settings.syncTrouble.isEmpty()) Ui.drawable.ic_cloud_done else Ui.drawable.ic_cloud_sync, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text(settings.sheetName.ifBlank { stringResource(R.string.hub_google_sheet) }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(if (settings.syncedAt == 0L) stringResource(R.string.hub_not_compared_yet) else stringResource(R.string.hub_compared, DateUtils.getRelativeTimeSpanString(settings.syncedAt).toString()))
                if (state.waiting > 0) Text(stringResource(R.string.hub_changes_waiting, state.waiting))
            }
        }
        BigButton(stringResource(R.string.hub_compare_now), viewModel::run, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Ui.drawable.ic_sync)
    }
    if (settings.syncTrouble.isNotEmpty() && state.result == null) Note(reason(SyncResult(reason = Reason.entries.firstOrNull { it.name == settings.syncTrouble } ?: Reason.OTHER)), warning = true)
    Panel(padding = 8.dp) {
        if (settings.sheetPage.isNotEmpty()) Entry(stringResource(R.string.hub_open_google_sheet), subtitle = stringResource(R.string.hub_clients_policies_jobs_books_each), leading = { Glyph(Ui.drawable.ic_table_chart) }, onClick = { context.start(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(settings.sheetPage))) })
        SwitchLine(stringResource(R.string.hub_papers_photos_into_google_drive), settings.drive, { on -> viewModel.change { it.copy(drive = on) } }, subtitle = stringResource(R.string.hub_one_folder_each_client_inside))
    }
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GuideArt(Guide.DESK, Modifier.size(120.dp, 75.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.hub_computer_2), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.hub_same_clients_renewals_jobs_books), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val link = "${settings.sheet}#key=${state.key}"
        BigButton(stringResource(R.string.hub_send_link_my_computer), { context.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), null)) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_send, tonal = true)
        Entry(if (shown) stringResource(R.string.hub_hide_key) else stringResource(R.string.hub_show_address_key), subtitle = stringResource(R.string.hub_whoever_has_both_read_change), leading = { Glyph(Ui.drawable.ic_key) }, onClick = { shown = !shown })
        if (shown) SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(settings.sheet, style = MaterialTheme.typography.bodySmall); Text(state.key, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold) } }
        if (shown) BigButton(stringResource(R.string.hub_copy_script_again), viewModel::copy, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Ui.drawable.ic_content_copy, tonal = true)
    }
    BigButton(stringResource(R.string.hub_take_link_away), { leaving = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_link_off, tonal = true)
    if (leaving) AskFirst(stringResource(R.string.hub_take_link_away_2), stringResource(R.string.hub_everything_stays_phone_sheet_but), stringResource(R.string.hub_take_away), { leaving = false }, viewModel::unlink)
}
