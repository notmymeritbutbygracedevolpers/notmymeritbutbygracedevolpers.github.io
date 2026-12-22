package app.printnest.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.AppSettings
import app.printnest.core.data.RecentDao
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.ThemeColor
import app.printnest.core.data.ThemeMode
import app.printnest.core.ui.Art
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Line
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TopBar
import app.printnest.print.service.PrintJobManager
import app.printnest.render.DocumentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repository: SettingsRepository, private val documents: DocumentStore, private val recents: RecentDao, private val manager: PrintJobManager) : ViewModel() {
    val settings: StateFlow<AppSettings> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    private val _bytes = MutableStateFlow(0L)
    val bytes: StateFlow<Long> = _bytes.asStateFlow()

    init {
        measure()
    }

    private fun measure() {
        viewModelScope.launch { _bytes.value = withContext(Dispatchers.IO) { documents.sizeBytes() } }
    }

    fun setMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setMode(mode) }
    }

    fun setColor(color: ThemeColor) {
        viewModelScope.launch { repository.setColor(color) }
    }

    /** Removes stored copies, except those that a waiting job still needs. */
    fun clear() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { documents.clearAll(manager.neededDocuments()) }
            recents.clear()
            measure()
        }
    }
}

/** Opens Android's list of print services, where PrintNest can be switched on. */
fun Context.openPrintSettings() {
    try {
        startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // A few phones hide this page. The main settings always exist.
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, onPage: (String) -> Unit, version: String, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bytes by viewModel.bytes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Scaffold(topBar = { TopBar(stringResource(R.string.settings_settings), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(stringResource(R.string.settings_look))
            Panel {
                Text(stringResource(R.string.settings_light_or_dark), style = MaterialTheme.typography.titleMedium)
                Pills(ThemeMode.entries, settings.mode, viewModel::setMode, { it.label })
                Text(stringResource(R.string.settings_colours), style = MaterialTheme.typography.titleMedium)
                val colours = ThemeColor.entries.filter { it != ThemeColor.WALLPAPER || android.os.Build.VERSION.SDK_INT >= 31 }
                Pills(colours, settings.color, viewModel::setColor, { it.label })
            }
            SectionTitle(stringResource(R.string.settings_print_from_other_apps))
            Panel {
                Text(stringResource(R.string.settings_switch_printnest_once_printers_appear))
                Text(stringResource(R.string.settings_1_tap_button_below_2), style = MaterialTheme.typography.bodyMedium)
                BigButton(stringResource(R.string.settings_open_print_settings), context::openPrintSettings, icon = Ui.drawable.ic_print)
            }
            SectionTitle(stringResource(R.string.settings_storage))
            Panel {
                Text(stringResource(R.string.settings_copies_opened_files, android.text.format.Formatter.formatShortFileSize(context, bytes)))
                Text(stringResource(R.string.settings_they_private_app_so_recent), style = MaterialTheme.typography.bodyMedium)
                BigButton(stringResource(R.string.settings_clear_now), viewModel::clear, tonal = true, icon = Ui.drawable.ic_delete, enabled = bytes > 0)
            }
            SectionTitle(stringResource(R.string.settings_help_about))
            Panel(padding = 10.dp) {
                Line(stringResource(R.string.settings_user_guide), leading = { Glyph(Ui.drawable.ic_help) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { onPage("guide") })
                Line(stringResource(R.string.settings_privacy), leading = { Glyph(Ui.drawable.ic_policy) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { onPage("privacy") })
                Line(stringResource(R.string.settings_open_source_licences), leading = { Glyph(Ui.drawable.ic_code) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { onPage("licences") })
            }
            Text(stringResource(R.string.settings_printnest_free_without_ads_accounts, version), Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** [file] is the full text of a licence among the assets. */
private class Topic(val title: String, val text: String, val file: String? = null)

@Composable
fun TextPageScreen(page: String, onBack: () -> Unit) {
    val (title, art, topics) = when (page) {
        "privacy" -> Triple(stringResource(R.string.settings_privacy), Art.PERMISSION, privacy())
        "licences" -> Triple(stringResource(R.string.settings_open_source_licences), Art.CREATE, licences())
        else -> Triple(stringResource(R.string.settings_user_guide), Art.PRINTING, guide())
    }
    Scaffold(topBar = { TopBar(title, onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Illustration(art, Modifier.size(220.dp, 156.dp).align(Alignment.CenterHorizontally))
            topics.forEach { t ->
                Panel {
                    Text(t.title, style = MaterialTheme.typography.titleLarge)
                    Text(t.text, style = MaterialTheme.typography.bodyLarge)
                    if (t.file != null) FullText(t.file)
                }
            }
        }
    }
}

@Composable
private fun FullText(file: String) {
    val context = LocalContext.current
    var open by rememberSaveable(file) { mutableStateOf(false) }
    TextButton({ open = !open }) { Text(if (open) stringResource(R.string.settings_hide_full_text) else stringResource(R.string.settings_read_full_text)) }
    if (open) {
        val text by produceState("") { value = withContext(Dispatchers.IO) { context.assets.open("licences/$file").bufferedReader().use { it.readText() } } }
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun guide() = listOf(
    Topic(stringResource(R.string.settings_print_over_usb_cable), stringResource(R.string.settings_switch_otg_if_phone_has)),
    Topic(stringResource(R.string.settings_add_printer), stringResource(R.string.settings_usb_printers_add_themselves_wi)),
    Topic(stringResource(R.string.settings_print_photo_or_file), stringResource(R.string.settings_pdf_opens_downloads_newest_first)),
    Topic(stringResource(R.string.settings_files_from_whatsapp), stringResource(R.string.settings_open_files_tap_add_folder)),
    Topic(stringResource(R.string.settings_several_photos_one_page), stringResource(R.string.settings_choose_two_or_more_photos)),
    Topic(stringResource(R.string.settings_print_from_chrome_gmail_or), stringResource(R.string.settings_open_settings_printnest_tap_open)),
    Topic(stringResource(R.string.settings_two_sided_without_two_sided), stringResource(R.string.settings_under_more_options_choose_odd)),
    Topic(stringResource(R.string.settings_sent_or_printed), stringResource(R.string.settings_printed_means_printer_confirmed_sent)),
    Topic(stringResource(R.string.settings_my_printer_not_supported), stringResource(R.string.settings_some_low_cost_printers_only)),
    Topic(stringResource(R.string.settings_word_excel_powerpoint), stringResource(R.string.settings_docx_xlsx_pptx_open_directly)),
)

@Composable
private fun privacy() = listOf(
    Topic(stringResource(R.string.settings_files_stay), stringResource(R.string.settings_printnest_has_no_server_no)),
    Topic(stringResource(R.string.settings_what_uses_network), stringResource(R.string.settings_finding_using_printers_scanners_network)),
    Topic(stringResource(R.string.settings_permissions), stringResource(R.string.settings_nearby_devices_asked_when_look)),
    Topic(stringResource(R.string.settings_copies), stringResource(R.string.settings_opened_files_copied_private_storage)),
)

@Composable
private fun licences() = listOf(
    Topic("Apache License 2.0", "AndroidX and Jetpack Compose, Kotlin and kotlinx.coroutines, Dagger Hilt, PdfBox-Android (Tom Roush, Apache PDFBox), ZXing core, Material Symbols (Google).", "apache-2.0.txt"),
    Topic("SIL Open Font License 1.1", "Bricolage Grotesque, copyright 2022 The Bricolage Grotesque Project Authors.", "ofl-1.1.txt"),
    Topic("ML Kit Terms of Service", "The smart scanner is provided by Google Play services through the ML Kit document scanner library."),
    Topic("Bouncy Castle Licence", "Bouncy Castle, used by PdfBox-Android for locked PDF files. Copyright 2000-2021 The Legion of the Bouncy Castle Inc.", "bouncy-castle.txt"),
)
