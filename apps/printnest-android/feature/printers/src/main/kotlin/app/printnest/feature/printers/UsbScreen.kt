package app.printnest.feature.printers

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.Margins
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Scaling
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TopBar
import app.printnest.print.discovery.DiscoveryManager
import app.printnest.print.service.CableState
import app.printnest.print.service.DocumentActions
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.UsbCable
import app.printnest.print.transport.UsbPortState
import app.printnest.render.DocumentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@HiltViewModel
class UsbViewModel @Inject constructor(
    discovery: DiscoveryManager, private val cable: UsbCable, private val printers: PrinterRepository, private val actions: DocumentActions, private val documents: DocumentStore, private val manager: PrintJobManager,
) : ViewModel(Mishaps.scope()) {
    val state: StateFlow<CableState> = cable.state

    /** The port is looked at again and again, because the OTG switch of a phone does not tell anybody when it is turned. */
    private val looks: Flow<UsbPortState> = flow {
        while (true) {
            emit(discovery.usb.state())
            delay(LOOK_MS)
        }
    }
    val port: StateFlow<UsbPortState?> = looks.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), null)
    private val _testJob = MutableStateFlow<Long?>(null)
    val testJob: StateFlow<Long?> = _testJob.asStateFlow()
    private val _problem = MutableStateFlow<PrintError?>(null)
    val problem: StateFlow<PrintError?> = _problem.asStateFlow()

    fun refresh() = cable.refresh()
    fun switch(on: Boolean) {
        cable.switch(on)
    }

    fun allow() {
        cable.allow()
    }

    fun testPage(id: String) {
        _problem.value = null
        viewModelScope.launch {
            val printer = printers.byId(id) ?: return@launch
            val page = try {
                actions.testPage(printer)
            } catch (e: PrintException) {
                _problem.value = e.error
                return@launch
            }
            val paper = printer.capabilities.papers.firstOrNull { it.sameSizeAs(Papers.A4) } ?: printer.capabilities.papers.firstOrNull() ?: Papers.A4
            _testJob.value = manager.submit(page.title, printer, documents.pdf(page.id), page.pageCount, PrintSettings(paper = paper, margins = Margins.NONE, scaling = Scaling.FIT), printer.lastSettings ?: PrintSettings(paper = paper))
        }
    }

    private companion object {
        const val LOOK_MS = 1_500L
    }
}

/** Everything about printing over a cable: what the phone sees right now, and what to do when that is nothing. */
@Composable
fun UsbScreen(onBack: () -> Unit, onSetUp: () -> Unit, onJob: () -> Unit, viewModel: UsbViewModel = hiltViewModel()) {
    val cable by viewModel.state.collectAsStateWithLifecycle()
    val port by viewModel.port.collectAsStateWithLifecycle()
    val job by viewModel.testJob.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(job) { if (job != null) onJob() }
    Scaffold(topBar = { TopBar(stringResource(R.string.printers_print_over_usb_cable), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(padding = 12.dp) { SwitchLine(stringResource(R.string.printers_print_over_usb_cable_2), cable !is CableState.Off, viewModel::switch, subtitle = stringResource(R.string.printers_switch_off_when_cable_only)) }
            Now(cable, port, viewModel, onSetUp, onBack)
            problem?.let { Note("${it.message} ${it.nextStep}", warning = true, icon = Ui.drawable.ic_warning) }
            if (cable !is CableState.Ready) Steps(context)
            port?.let { Seen(it) }
        }
    }
}

@Composable
private fun Now(cable: CableState, port: UsbPortState?, viewModel: UsbViewModel, onSetUp: () -> Unit, onDone: () -> Unit) {
    val extras = LocalExtras.current
    Panel(container = extras.hero) {
        val (icon, title, text) = when {
            cable is CableState.Off -> Triple(Ui.drawable.ic_usb_off, stringResource(R.string.printers_cable_printing_off), stringResource(R.string.printers_switch_above_print_over_cable))
            port?.supported == false -> Triple(Ui.drawable.ic_error, stringResource(R.string.printers_phone_cannot_use_usb_printers), stringResource(R.string.printers_its_usb_port_only_charges))
            cable is CableState.Ready -> Triple(Ui.drawable.ic_check_circle_fill, stringResource(R.string.printers_ready, cable.name), stringResource(R.string.printers_every_print_goes_over_cable))
            cable is CableState.Connecting -> Triple(Ui.drawable.ic_cable, cable.name, stringResource(R.string.printers_getting_printer_ready))
            cable is CableState.NeedsPermission -> Triple(Ui.drawable.ic_usb, stringResource(R.string.printers_plugged, cable.name), stringResource(R.string.printers_android_asks_once_whether_printnest))
            cable is CableState.NotUnderstood -> Triple(Ui.drawable.ic_help, stringResource(R.string.printers_plugged, cable.name), cable.privateLanguage?.let { stringResource(R.string.printers_only_accepts_private_language_its, it) } ?: stringResource(R.string.printers_did_not_say_which_language))
            port != null && port.things.isNotEmpty() -> Triple(Ui.drawable.ic_warning, stringResource(R.string.printers_no_printer_cable), stringResource(R.string.printers_phone_sees_another_device_but))
            port?.hostMode == false -> Triple(Ui.drawable.ic_cable, stringResource(R.string.printers_nothing_cable_yet), stringResource(R.string.printers_phone_has_not_switched_its))
            port?.hostMode == true -> Triple(Ui.drawable.ic_cable, stringResource(R.string.printers_adapter_works_printer_missing), stringResource(R.string.printers_switch_printer_check_cable_sits))
            else -> Triple(Ui.drawable.ic_cable, stringResource(R.string.printers_nothing_cable_yet), stringResource(R.string.printers_plug_printer_shows_up_here))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Badge(icon, extras.heroSoft, extras.onHero)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = extras.onHero)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = extras.onHero.copy(alpha = 0.86f))
            }
        }
        when (cable) {
            is CableState.NeedsPermission -> BigButton(stringResource(R.string.printers_allow_connect), viewModel::allow, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_usb)
            is CableState.Connecting -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is CableState.NotUnderstood -> if (cable.privateLanguage == null) BigButton(stringResource(R.string.printers_set_up), onSetUp, Modifier.fillMaxWidth())
            is CableState.Ready -> {
                BigButton(stringResource(R.string.printers_print_test_page), { viewModel.testPage(cable.printerId) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print)
                BigButton(stringResource(R.string.printers_done), onDone, Modifier.fillMaxWidth(), tonal = true)
            }
            CableState.Empty, CableState.Off -> Unit
        }
    }
}

private enum class Brand { COLOR_OS, VIVO, XIAOMI, OTHER }

private fun brand(): Brand {
    val name = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
    return when {
        listOf("realme", "oppo", "oneplus").any { it in name } -> Brand.COLOR_OS
        listOf("vivo", "iqoo").any { it in name } -> Brand.VIVO
        listOf("xiaomi", "redmi", "poco").any { it in name } -> Brand.XIAOMI
        else -> Brand.OTHER
    }
}

@Composable
private fun Steps(context: Context) = Panel {
    Text(stringResource(R.string.printers_how_connect), style = MaterialTheme.typography.titleLarge)
    val otg = when (brand()) {
        Brand.COLOR_OS -> stringResource(R.string.printers_open_settings_search_otg_switch)
        Brand.VIVO -> stringResource(R.string.printers_open_settings_search_otg_switch_2)
        Brand.XIAOMI -> stringResource(R.string.printers_open_settings_search_otg_switch_3)
        Brand.OTHER -> stringResource(R.string.printers_most_phones_need_nothing_here)
    }
    Step(1, stringResource(R.string.printers_switch_otg), otg)
    BigButton(stringResource(R.string.printers_open_settings), { openSettings(context) }, Modifier.fillMaxWidth(), tonal = true, icon = Ui.drawable.ic_settings)
    Step(2, stringResource(R.string.printers_join_cables), stringResource(R.string.printers_otg_adapter_goes_into_phone))
    Step(3, stringResource(R.string.printers_switch_printer), stringResource(R.string.printers_wait_until_its_light_stops))
    Step(4, stringResource(R.string.printers_say_yes_android), stringResource(R.string.printers_when_asks_choose_printnest_tick))
    Note(stringResource(R.string.printers_does_another_printing_app_open))
}

@Composable
private fun Step(number: Int, title: String, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { Text(number.toString(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium) }
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun openSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    } catch (_: ActivityNotFoundException) {
        // Kiosk phones have no Settings app. The words above still say where to look.
    }
}

/** For questions and bug reports: exactly what Android reports about the port. */
@Composable
private fun Seen(port: UsbPortState) = Panel {
    Text(stringResource(R.string.printers_what_phone_sees), style = MaterialTheme.typography.titleMedium)
    if (port.things.isEmpty()) Text(stringResource(R.string.printers_no_usb_device), color = MaterialTheme.colorScheme.onSurfaceVariant)
    port.things.forEach { t ->
        Line(t.name, subtitle = if (t.isPrinter) stringResource(R.string.printers_printer, t.ids) else stringResource(R.string.printers_not_printer, t.ids), leading = { Glyph(if (t.isPrinter) Ui.drawable.ic_print else Ui.drawable.ic_usb) }, trailing = { if (t.isPrinter) Glyph(if (t.allowed) Ui.drawable.ic_check else Ui.drawable.ic_lock, label = if (t.allowed) stringResource(R.string.printers_allowed) else stringResource(R.string.printers_not_allowed_yet)) })
    }
    Note(stringResource(R.string.printers_list_renews_itself_nothing_sent))
}
