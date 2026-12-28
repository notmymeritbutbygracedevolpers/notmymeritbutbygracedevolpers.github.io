package app.printnest.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.AppSettings
import app.printnest.core.data.RecentDao
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.ThemeColor
import app.printnest.core.data.ThemeMode
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.start
import app.printnest.core.ui.Art
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Line
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.openAppSettings
import app.printnest.core.ui.rememberPermit
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.news.ArrivalWatch
import app.printnest.print.service.news.Notices
import app.printnest.render.DocumentStore
import app.printnest.render.PhoneFiles
import app.printnest.render.scan.ScanShelf
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository, private val documents: DocumentStore, private val recents: RecentDao, private val manager: PrintJobManager, private val phone: PhoneFiles, private val shelf: ScanShelf,
    private val watch: ArrivalWatch, private val notices: Notices,
) : ViewModel(Mishaps.scope()) {
    val settings: StateFlow<AppSettings> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    private val _bytes = MutableStateFlow(0L)
    val bytes: StateFlow<Long> = _bytes.asStateFlow()
    val learned: StateFlow<Boolean> = repository.printHabits.map { it.isNotEmpty() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val scans: StateFlow<Int> = shelf.pile.map { it?.pages?.size ?: 0 }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val _allFiles = MutableStateFlow(phone.allowed)
    val allFiles: StateFlow<Boolean> = _allFiles.asStateFlow()

    /** Whether the app tells when a policy has arrived. That needs the right to see the files and the right to show notices. */
    val arrivals: StateFlow<Boolean> = repository.arrivals.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _notices = MutableStateFlow(notices.allowed)
    val noticesAllowed: StateFlow<Boolean> = _notices.asStateFlow()

    fun setArrivals(on: Boolean) {
        viewModelScope.launch {
            repository.setArrivals(on)
            watch.wake()
        }
    }

    init {
        measure()
        viewModelScope.launch { shelf.open() }
    }

    /** The user may have changed the switch on Android's own page. */
    fun refresh() {
        _allFiles.value = phone.allowed
        _notices.value = notices.allowed
        viewModelScope.launch { watch.wake() }
    }

    /** Android's page with the switch, or null where a simple question is enough. */
    fun fileSettings(): Intent? = phone.settings()

    fun answeredFiles() {
        refresh()
        viewModelScope.launch { repository.setFilesAsked() }
    }

    fun forgetHabits() {
        viewModelScope.launch { repository.forgetHabits() }
    }

    fun clearScans() {
        viewModelScope.launch { shelf.clear() }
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
fun SettingsScreen(onBack: () -> Unit, onPage: (String) -> Unit, onWidgets: () -> Unit, version: String, viewModel: SettingsViewModel = hiltViewModel()) {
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
            YourData(viewModel)
            SectionTitle(stringResource(R.string.settings_home_screen))
            Panel(padding = 10.dp) { Line(stringResource(R.string.settings_widgets), subtitle = stringResource(R.string.settings_buttons_printer_newest_papers_home), leading = { Glyph(Ui.drawable.ic_widgets) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = onWidgets) }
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

/** What the app keeps and what it may see, with a switch or a button for each. */
@Composable
private fun YourData(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val files by viewModel.allFiles.collectAsStateWithLifecycle()
    val learned by viewModel.learned.collectAsStateWithLifecycle()
    val scans by viewModel.scans.collectAsStateWithLifecycle()
    val permit = rememberPermit(listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)) { viewModel.answeredFiles() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    SectionTitle(stringResource(R.string.settings_data))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GuideArt(Guide.PRIVATE, Modifier.size(136.dp, 85.dp))
            Text(stringResource(R.string.settings_data_safe_everything_stays_phone), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
        SwitchLine(
            stringResource(R.string.settings_show_all_files_phone), files,
            {
                val page = viewModel.fileSettings()
                if (page != null) {
                    viewModel.answeredFiles()
                    context.start(page)
                } else if (files) context.openAppSettings() else permit.ask()
            },
            subtitle = stringResource(R.string.settings_decide_new_pdfs_then_listed),
        )
        val wanted by viewModel.arrivals.collectAsStateWithLifecycle()
        val allowed by viewModel.noticesAllowed.collectAsStateWithLifecycle()
        val notify = rememberPermit(if (android.os.Build.VERSION.SDK_INT >= 33) listOf(android.Manifest.permission.POST_NOTIFICATIONS) else emptyList()) { viewModel.refresh(); if (it) viewModel.setArrivals(true) }
        SwitchLine(
            stringResource(R.string.settings_tell_me_when_policy_arrives), wanted && allowed && files,
            { on -> if (!on) viewModel.setArrivals(false) else if (!notify.granted) notify.ask() else if (!allowed) context.openAppSettings() else viewModel.setArrivals(true) },
            subtitle = if (files) stringResource(R.string.settings_downloaded_policy_read_notice_says) else stringResource(R.string.settings_first_switch_files_phone_above), enabled = files,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_printnest_remembers_how_print_each), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(viewModel::forgetHabits, enabled = learned) { Text(stringResource(R.string.settings_forget)) }
        }
        if (scans > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (scans == 1) stringResource(R.string.settings_1_scanned_page_waiting) else stringResource(R.string.settings_scanned_pages_waiting, scans), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            var going by remember { mutableStateOf(false) }
            if (going) AskFirst(stringResource(R.string.settings_throw_waiting_pages_away), "", stringResource(R.string.settings_delete), { going = false }, viewModel::clearScans)
            TextButton({ going = true }) { Text(stringResource(R.string.settings_delete)) }
        }
    }
}

/** [file] is the full text of a licence among the assets. [art] shows what the words say. */
private class Topic(val title: String, val text: String, val file: String? = null, val art: Guide? = null)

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
                    if (t.art != null) GuideArt(t.art, Modifier.widthIn(max = 300.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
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
    Topic(stringResource(R.string.settings_print_over_usb_cable), stringResource(R.string.settings_printer_cable_into_phone_otg), art = Guide.CABLE),
    Topic(stringResource(R.string.settings_green_or_red), stringResource(R.string.settings_big_lamp_first_page_green), art = Guide.READY),
    Topic(stringResource(R.string.settings_print_photo_or_file), stringResource(R.string.settings_pick_pdf_photo_or_file), art = Guide.PRINT_COLOR),
    Topic(stringResource(R.string.settings_colour_black_white_one_go), stringResource(R.string.settings_tap_also_black_white_choose), art = Guide.PAGES),
    Topic(stringResource(R.string.settings_go_work), stringResource(R.string.settings_printing_goes_by_itself_leave), art = Guide.LEAVE),
    Topic(stringResource(R.string.settings_some_pages_colour_others_not), stringResource(R.string.settings_above_small_pages_tap_colour), art = Guide.PRINT_COLOR),
    Topic(stringResource(R.string.settings_policy_its_cover), stringResource(R.string.settings_open_policy_pdf_name_address), art = Guide.POLICY),
    Topic(stringResource(R.string.settings_put_cover), stringResource(R.string.settings_when_papers_out_printnest_asks), art = Guide.COVER),
    Topic(stringResource(R.string.settings_insurer_has_changed_its_papers), stringResource(R.string.settings_cover_page_tap_something_wrong), art = Guide.MAGNIFY),
    Topic(stringResource(R.string.settings_send_policy_whatsapp), stringResource(R.string.settings_choose_customer_two_numbers_say), art = Guide.EVENT),
    Topic(stringResource(R.string.settings_downloaded_policies), stringResource(R.string.settings_switch_settings_when_policy_arrives), art = Guide.ARRIVE),
    Topic(stringResource(R.string.settings_scan_camera), stringResource(R.string.settings_hold_phone_above_page_edges), art = Guide.CAMERA),
    Topic(stringResource(R.string.settings_scan_printer), stringResource(R.string.settings_put_paper_face_down_glass), art = Guide.SCAN_GLASS),
    Topic(stringResource(R.string.settings_plain_white_paper), stringResource(R.string.settings_filters_take_shadows_colours_out), art = Guide.CLEAN),
    Topic(stringResource(R.string.settings_crop), stringResource(R.string.settings_pull_dots_tap_find_edges), art = Guide.CROP),
    Topic(stringResource(R.string.settings_rc_aadhaar_pan_one_page), stringResource(R.string.settings_card_copies_photo_page_or), art = Guide.PHOTO_SHEET),
    Topic(stringResource(R.string.settings_take_background_away), stringResource(R.string.settings_tap_background_photo_person_cut), art = Guide.CUT_OUT),
    Topic(stringResource(R.string.settings_magnifier), stringResource(R.string.settings_tap_lens_first_page_hold), art = Guide.MAGNIFY),
    Topic(stringResource(R.string.settings_memorial_cards), stringResource(R.string.settings_open_funeral_cards_choose_design), art = Guide.CUT_OUT),
    Topic(stringResource(R.string.settings_passport_photos), stringResource(R.string.settings_choose_size_how_many_print), art = Guide.PHOTO_SHEET),
    Topic(stringResource(R.string.settings_write_sign), stringResource(R.string.settings_pdf_tools_or_preview_menu), art = Guide.WRITE),
    Topic(stringResource(R.string.settings_save_send), stringResource(R.string.settings_every_page_saved_as_pdf), art = Guide.SEND),
    Topic(stringResource(R.string.settings_new_files_by_themselves), stringResource(R.string.settings_if_like_printnest_lists_newest), art = Guide.FILES),
    Topic(stringResource(R.string.settings_add_printer), stringResource(R.string.settings_usb_printers_add_themselves_wi)),
    Topic(stringResource(R.string.settings_widgets), stringResource(R.string.settings_settings_tap_widgets_put_them), art = Guide.JOBS),
    Topic(stringResource(R.string.settings_campus_print), stringResource(R.string.settings_sign_once_password_print_desk), art = Guide.DESK),
    Topic(stringResource(R.string.settings_several_photos_one_page), stringResource(R.string.settings_choose_two_or_more_photos)),
    Topic(stringResource(R.string.settings_print_from_chrome_gmail_or), stringResource(R.string.settings_open_settings_printnest_tap_open)),
    Topic(stringResource(R.string.settings_make_pdf_smaller), stringResource(R.string.settings_type_size_need_first_everything)),
    Topic(stringResource(R.string.settings_two_sided_without_two_sided), stringResource(R.string.settings_under_more_options_choose_odd)),
    Topic(stringResource(R.string.settings_sent_or_printed), stringResource(R.string.settings_printed_means_printer_confirmed_sent)),
    Topic(stringResource(R.string.settings_my_printer_not_supported), stringResource(R.string.settings_some_low_cost_printers_only)),
    Topic(stringResource(R.string.settings_word_excel_powerpoint), stringResource(R.string.settings_docx_xlsx_pptx_rtf_open)),
)

@Composable
private fun privacy() = listOf(
    Topic(stringResource(R.string.settings_files_stay), stringResource(R.string.settings_printnest_has_no_server_no), art = Guide.PRIVATE),
    Topic(stringResource(R.string.settings_what_uses_network), stringResource(R.string.settings_finding_using_printers_scanners_web)),
    Topic(stringResource(R.string.settings_permissions), stringResource(R.string.settings_camera_only_while_scan_take)),
    Topic(stringResource(R.string.settings_all_files_phone), stringResource(R.string.settings_choice_off_at_first_when)),
    Topic(stringResource(R.string.settings_what_kept), stringResource(R.string.settings_copies_opened_files_30_days)),
    Topic(stringResource(R.string.settings_when_something_breaks), stringResource(R.string.settings_if_app_ever_closes_by)),
)

@Composable
private fun licences() = listOf(
    Topic("Apache License 2.0", "AndroidX with Jetpack Compose and CameraX, Kotlin and kotlinx.coroutines, Dagger Hilt, PdfBox-Android (Tom Roush, Apache PDFBox), ZXing core, Material Symbols (Google).", "apache-2.0.txt"),
    Topic("SIL Open Font License 1.1", "Bricolage Grotesque, copyright 2022 The Bricolage Grotesque Project Authors. For covers and designs: Inter, Anek Malayalam, Baloo Chettan 2, Chilanka, Gayathri, Manjari, Noto Serif Malayalam, Dyuthi, Karumbi, Keraleeyam, Rachana, Uroob, Cinzel, Great Vibes, Montserrat, Oswald, and smaller versions of Dancing Script and Playfair Display. Each is copyright its project authors, who are named in the text.", "ofl-1.1.txt"),
    Topic("ML Kit Terms of Service", "The letters on scans are read by the text recognition of ML Kit, and people are cut out of photos with its selfie segmentation, both copyright Google. They are part of the app and work on the phone alone."),
    Topic("Bouncy Castle Licence", "Bouncy Castle, used by PdfBox-Android for locked PDF files. Copyright 2000-2021 The Legion of the Bouncy Castle Inc.", "bouncy-castle.txt"),
)
