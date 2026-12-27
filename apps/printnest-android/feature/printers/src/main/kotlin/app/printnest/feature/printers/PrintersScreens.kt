package app.printnest.feature.printers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.model.CapabilitySource
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.EpsonModels
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.ui.Art
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.PermissionGate
import app.printnest.core.ui.Pills
import app.printnest.core.ui.StateView
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.Tag
import app.printnest.core.ui.TopBar
import app.printnest.print.net.CheckOutcome
import app.printnest.print.net.CheckResult
import app.printnest.print.transport.BluetoothAccess
import app.printnest.print.transport.WifiDirect
import app.printnest.core.ui.R as Ui

private fun iconFor(type: ConnectionType): Int = when (type) {
    ConnectionType.BLUETOOTH, ConnectionType.BLE -> Ui.drawable.ic_bluetooth
    ConnectionType.USB, ConnectionType.USB_IPP -> Ui.drawable.ic_usb
    ConnectionType.WIFI_DIRECT -> Ui.drawable.ic_wifi_tethering
    ConnectionType.RAW_9100, ConnectionType.LPD -> Ui.drawable.ic_lan
    else -> Ui.drawable.ic_wifi
}

@Composable
private fun StatusLabel(status: PrinterStatus?) {
    val scheme = MaterialTheme.colorScheme
    val extras = LocalExtras.current
    if (status == null) {
        Tag(stringResource(R.string.printers_checking), scheme.surfaceContainerHighest, scheme.onSurface)
        return
    }
    val attention = status.alerts.any { it.blocking } || status.state == PrinterState.STOPPED
    val (container, content) = when {
        attention -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        status.state == PrinterState.READY -> extras.success to extras.onSuccess
        status.state == PrinterState.OFFLINE -> scheme.errorContainer to scheme.onErrorContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    Tag(status.label, container, content)
}

@Composable
fun PrintersScreen(padding: PaddingValues, onAdd: () -> Unit, onOpen: (String) -> Unit, viewModel: PrintersViewModel = hiltViewModel()) {
    val printers by viewModel.printers.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val list = printers
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabHeader(stringResource(R.string.printers_printers)) { if (!list.isNullOrEmpty()) BigButton(stringResource(R.string.printers_add), onAdd, icon = Ui.drawable.ic_add) }
        }
        when {
            list == null -> item { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            list.isEmpty() -> item { StateView(Art.NO_PRINTERS, stringResource(R.string.printers_no_printers_yet), stringResource(R.string.printers_printnest_works_wi_fi_bluetooth), action = stringResource(R.string.printers_find_printers), onAction = onAdd) }
            else -> items(list, key = { it.id }) { p ->
                Panel(onClick = { onOpen(p.id) }) {
                    Line(
                        p.displayName, subtitle = p.details,
                        leading = { Badge(iconFor(p.endpoint.type), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) },
                        trailing = { IconButton({ viewModel.setDefault(p.id) }) { Glyph(if (p.isDefault) Ui.drawable.ic_star_fill else Ui.drawable.ic_star, label = if (p.isDefault) stringResource(R.string.printers_default_printer) else stringResource(R.string.printers_make_default, p.displayName), tint = if (p.isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) } },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusLabel(status[p.id])
                        if (p.location.isNotBlank()) Tag(p.location, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

/** The everyday name of a format. An empty name means that the entry says nothing useful. */
private fun formatName(mime: String): String = when (mime.lowercase()) {
    "application/octet-stream" -> ""
    "application/pdf" -> "PDF"
    "image/jpeg" -> "JPEG"
    "image/png" -> "PNG"
    "image/urf" -> "Apple Raster"
    "image/pwg-raster" -> "PWG Raster"
    "application/postscript" -> "PostScript"
    "application/pcl", "application/vnd.hp-pcl" -> "PCL"
    "application/vnd.hp-pclxl" -> "PCL XL"
    "text/plain" -> "Text"
    else -> mime
}

private enum class AddTab { NEARBY, BLUETOOTH, ADDRESS }

@Composable
fun AddPrinterScreen(onBack: () -> Unit, onAdded: (String) -> Unit, onUsb: () -> Unit, viewModel: AddPrinterViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val found by viewModel.found.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AddTab.NEARBY) }
    LaunchedEffect(state.added) {
        state.added?.let {
            viewModel.dismiss()
            onAdded(it)
        }
    }
    Scaffold(topBar = { TopBar(stringResource(R.string.printers_add_printer), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Pills(AddTab.entries, tab, { tab = it }, { when (it) { AddTab.NEARBY -> stringResource(R.string.printers_usb_wi_fi); AddTab.BLUETOOTH -> stringResource(R.string.printers_bluetooth); AddTab.ADDRESS -> stringResource(R.string.printers_by_address) } }) }
            when (tab) {
                AddTab.NEARBY -> nearby(found.filter { it.best.type !in RADIO }, state, viewModel, onUsb)
                AddTab.BLUETOOTH -> item {
                    PermissionGate((BluetoothAccess.permissions + WifiDirect.permissions).distinct(), stringResource(R.string.printers_find_printers_near), stringResource(R.string.printers_android_asks_nearby_devices_permission)) {
                        LaunchedEffect(Unit) { viewModel.searchBluetooth(true) }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val radio = found.filter { it.best.type in RADIO }
                            if (radio.isEmpty()) StateView(Art.SEARCHING, stringResource(R.string.printers_looking_bluetooth_printers), stringResource(R.string.printers_switch_printer_keep_close_if))
                            radio.forEach { Found(it, state.connecting != null) { viewModel.add(it) } }
                            Note(stringResource(R.string.printers_receipt_printer_not_listed_pair))
                        }
                    }
                }
                AddTab.ADDRESS -> item { ManualForm(state.connecting != null) { type, host, port, path -> viewModel.addManually(type, host, port, path) } }
            }
        }
    }
    state.connecting?.let { name ->
        AlertDialog({}, confirmButton = { TextButton(viewModel::stop) { Text(stringResource(R.string.printers_cancel)) } }, title = { Text(stringResource(R.string.printers_connecting)) }, text = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Text(stringResource(R.string.printers_asking_what_do_nothing_printed, name)) }
        })
    }
    state.error?.let { e ->
        AlertDialog(viewModel::dismiss, confirmButton = { Button(viewModel::dismiss) { Text(stringResource(R.string.printers_ok)) } }, icon = { Glyph(Ui.drawable.ic_error) }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") })
    }
    state.needsLanguage?.let { LanguageDialog(it, viewModel::chooseLanguage, viewModel::dismiss) }
}

private val RADIO = setOf(ConnectionType.BLUETOOTH, ConnectionType.BLE, ConnectionType.WIFI_DIRECT)

private fun androidx.compose.foundation.lazy.LazyListScope.nearby(found: List<DiscoveredPrinter>, state: AddState, viewModel: AddPrinterViewModel, onUsb: () -> Unit) {
    item {
        Panel(onClick = onUsb, padding = 12.dp) {
            Line(stringResource(R.string.printers_use_usb_cable), subtitle = stringResource(R.string.printers_fastest_way_works_without_wi), leading = { Badge(Ui.drawable.ic_cable, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) })
        }
    }
    if (found.isEmpty()) {
        item { StateView(Art.SEARCHING, stringResource(R.string.printers_looking_printers), stringResource(R.string.printers_check_printer_phone_uses_same)) }
    } else {
        // No keys: two entries with the same one would end the app, and networks tell strange things.
        items(found) { p -> Found(p, state.connecting != null) { viewModel.add(p) } }
    }
    item {
        Panel {
            Line(stringResource(R.string.printers_search_every_address), subtitle = stringResource(R.string.printers_use_when_router_hides_devices), leading = { Badge(Ui.drawable.ic_wifi_find, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) })
            val scan = state.scan
            when {
                scan != null -> {
                    LinearProgressIndicator({ scan.done / scan.total.coerceAtLeast(1).toFloat() }, Modifier.fillMaxWidth())
                    Text(stringResource(R.string.printers_addresses, scan.done, scan.total), style = MaterialTheme.typography.bodySmall)
                }
                state.noNetwork -> Note(stringResource(R.string.printers_phone_not_wi_fi_so), warning = true)
                else -> {
                    if (state.scanFinished) Text(stringResource(R.string.printers_search_finished), style = MaterialTheme.typography.bodyMedium)
                    BigButton(stringResource(R.string.printers_search_now), viewModel::deepScan, tonal = true)
                }
            }
        }
    }
}

@Composable
private fun Found(p: DiscoveredPrinter, busy: Boolean, onAdd: () -> Unit) {
    Panel(padding = 12.dp) {
        Line(
            p.name, subtitle = listOf(p.makeAndModel.takeIf { it != p.name }.orEmpty(), p.best.type.label).filter { it.isNotBlank() }.joinToString("\n"),
            leading = { Badge(iconFor(p.best.type), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) }, trailing = { Button(onAdd, enabled = !busy) { Text(stringResource(R.string.printers_add)) } },
        )
        p.hostBasedLanguage?.let { Note(stringResource(R.string.printers_printer_only_accepts_its_maker, it), warning = true) }
    }
}

@Composable
private fun ManualForm(busy: Boolean, onAdd: (ConnectionType, String, Int, String) -> Unit) {
    var type by rememberSaveable { mutableStateOf(ConnectionType.IPP) }
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("631") }
    var path by rememberSaveable { mutableStateOf("") }
    val number = port.toIntOrNull()?.takeIf { it in 1..65535 }
    Panel {
        Text(stringResource(R.string.printers_address_printer_s_network_page), style = MaterialTheme.typography.bodyMedium)
        Pills(
            listOf(ConnectionType.IPP, ConnectionType.IPPS, ConnectionType.RAW_9100, ConnectionType.LPD), type,
            {
                type = it
                port = when (it) { ConnectionType.RAW_9100 -> "9100"; ConnectionType.LPD -> "515"; else -> "631" }
            },
            { when (it) { ConnectionType.IPP -> stringResource(R.string.printers_ipp_best); ConnectionType.IPPS -> stringResource(R.string.printers_secure_ipp); ConnectionType.RAW_9100 -> stringResource(R.string.printers_port_9100); else -> "LPD" } },
        )
        val shape = MaterialTheme.shapes.medium
        OutlinedTextField(host, { host = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.printers_address_or_name)) }, singleLine = true, shape = shape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(port, { port = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.printers_port)) }, singleLine = true, isError = number == null, shape = shape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        if (type != ConnectionType.RAW_9100) {
            OutlinedTextField(path, { path = it }, Modifier.fillMaxWidth(), label = { Text(if (type == ConnectionType.LPD) stringResource(R.string.printers_queue_name_optional) else stringResource(R.string.printers_path_optional_usually_ipp_print)) }, singleLine = true, shape = shape, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        }
        BigButton(stringResource(R.string.printers_connect), { number?.let { onAdd(type, host, it, path) } }, Modifier.fillMaxWidth(), enabled = host.isNotBlank() && number != null && !busy)
    }
}

@Composable
private fun LanguageDialog(printer: Printer, onChoose: (PageLanguage?) -> Unit, onDismiss: () -> Unit) {
    var choice by remember { mutableStateOf<PageLanguage?>(null) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.printers_which_language_does_use)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.printers_did_not_say_what_understands, printer.displayName))
                Pills(PageLanguage.entries.filter { it != PageLanguage.PDF_DIRECT }, choice, { choice = it }, { it?.label.orEmpty() })
            }
        },
        confirmButton = { Button({ onChoose(choice) }, enabled = choice != null) { Text(stringResource(R.string.printers_add_printer_2)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.printers_cancel)) } },
    )
}

@Composable
fun PrinterDetailsScreen(onBack: () -> Unit, onRemoved: () -> Unit, onJob: () -> Unit, onScan: (String) -> Unit, onUsb: () -> Unit, viewModel: PrinterDetailsViewModel = hiltViewModel()) {
    val printer by viewModel.printer.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.removed) { if (state.removed) onRemoved() }
    LaunchedEffect(state.testJob) { if (state.testJob != null) { viewModel.messageShown(); onJob() } }
    LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar("${it.message} ${it.nextStep}"); viewModel.messageShown() } }
    val p = printer
    Scaffold(
        topBar = { TopBar(p?.displayName.orEmpty(), onBack) { IconButton(viewModel::refresh) { Glyph(Ui.drawable.ic_refresh, label = stringResource(R.string.printers_refresh)) } } },
        snackbarHost = { SnackbarHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (p == null) return@Scaffold
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Overview(p, state) }
            p.capabilities.hostBasedLanguage?.let { item { Note(stringResource(R.string.printers_printer_only_accepts_its_maker_2, it), warning = true) } }
            state.status?.supplies?.takeIf { it.isNotEmpty() }?.let { supplies -> item { Supplies(supplies) } }
            item {
                Panel {
                    BigButton(stringResource(R.string.printers_print_test_page), viewModel::testPage, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print)
                    if (!p.isDefault) BigButton(stringResource(R.string.printers_make_default_2), viewModel::setDefault, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_star, tonal = true)
                    p.scannerUrl?.let { url -> BigButton(stringResource(R.string.printers_scan_printer), { onScan(url) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_scanner, tonal = true) }
                    if (viewModel.canIdentify(p)) BigButton(stringResource(R.string.printers_flash_or_beep), viewModel::identify, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_notifications, tonal = true)
                }
            }
            if (p.capabilities.language == PageLanguage.ESCPR && EpsonModels.find(p.capabilities.makeAndModel) != null) {
                item { Note(stringResource(R.string.printers_printnest_has_built_driver_printer), icon = Ui.drawable.ic_check_circle) }
            } else if (!p.endpoint.isIpp) {
                item { DirectOptions(p, viewModel) }
            }
            if (p.endpoint.type == ConnectionType.USB || p.endpoint.type == ConnectionType.USB_IPP) item { Panel(onClick = onUsb, padding = 12.dp) { Line(stringResource(R.string.printers_help_usb_cable), leading = { Glyph(Ui.drawable.ic_cable) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }) } }
            if (p.endpoint.host.isNotBlank()) item { Checks(state.checks, viewModel::check) }
            item { Abilities(p) }
            item {
                Panel(padding = 10.dp) {
                    Line(stringResource(R.string.printers_rename), leading = { Glyph(Ui.drawable.ic_edit) }, onClick = { renaming = true })
                    Line(stringResource(R.string.printers_share_technical_details), subtitle = stringResource(R.string.printers_without_names_addresses_or_serial), leading = { Glyph(Ui.drawable.ic_bug_report) }, onClick = { viewModel.shareLog(context) })
                    if (p.pinnedCertificate != null) Line(stringResource(R.string.printers_trust_again), subtitle = stringResource(R.string.printers_only_after_printer_was_reset), leading = { Glyph(Ui.drawable.ic_lock) }, onClick = viewModel::trustAgain)
                    Line(stringResource(R.string.printers_remove_printer), leading = { Glyph(Ui.drawable.ic_delete, tint = MaterialTheme.colorScheme.error) }, onClick = { removing = true })
                }
            }
        }
    }
    if (renaming && p != null) RenameDialog(p.nickname.ifBlank { p.name }, { viewModel.rename(it); renaming = false }) { renaming = false }
    if (removing && p != null) {
        AlertDialog(
            { removing = false }, title = { Text(stringResource(R.string.printers_remove, p.displayName)) }, text = { Text(stringResource(R.string.printers_its_saved_settings_go_too)) },
            confirmButton = { Button({ removing = false; viewModel.remove() }) { Text(stringResource(R.string.printers_remove_2)) } }, dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.printers_keep)) } },
        )
    }
}

@Composable
private fun Overview(p: Printer, state: DetailState) {
    val extras = LocalExtras.current
    Panel(container = extras.hero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.displayName, style = MaterialTheme.typography.headlineSmall, color = extras.onHero)
                Text(p.details, color = extras.onHero.copy(alpha = 0.85f))
                Text(p.endpoint.displayAddress, color = extras.onHero.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                StatusLabel(state.status)
            }
            Illustration(if (state.status?.state == PrinterState.OFFLINE) Art.PROBLEM else Art.PRINTING, Modifier.size(130.dp, 92.dp), animated = state.status?.state != PrinterState.OFFLINE)
        }
        if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.status?.message?.takeIf { it.isNotBlank() }?.let { Text(it, color = extras.onHero, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Supplies(supplies: List<app.printnest.core.model.SupplyLevel>) {
    Panel {
        Text(stringResource(R.string.printers_ink_toner), style = MaterialTheme.typography.titleMedium)
        supplies.forEach { s ->
            val color = remember(s.colorHex) { s.colorHex?.let { parse(it) } } ?: MaterialTheme.colorScheme.primary
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(color))
                Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(s.percent?.let { "$it%" } ?: stringResource(R.string.printers_not_reported), style = MaterialTheme.typography.labelLarge)
            }
            s.percent?.let { LinearProgressIndicator({ it / 100f }, Modifier.fillMaxWidth().height(8.dp), color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest) }
        }
    }
}

private fun parse(hex: String): Color? = try {
    Color(hex.toColorInt())
} catch (_: IllegalArgumentException) {
    null
}

@Composable
private fun DirectOptions(p: Printer, viewModel: PrinterDetailsViewModel) {
    val c = p.capabilities
    Panel {
        Text(stringResource(R.string.printers_how_printer_works), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.printers_cannot_describe_itself_fully_so), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Pills(PageLanguage.entries, c.language, { it?.let(viewModel::setLanguage) }, { it?.label.orEmpty() })
        if (c.isThermal) {
            Text(stringResource(R.string.printers_print_width_dots), style = MaterialTheme.typography.titleSmall)
            Pills(listOf(384, 432, 512, 576, 832), c.headDots, viewModel::setHead, { when (it) { 384 -> stringResource(R.string.printers_384_58_mm); 576 -> stringResource(R.string.printers_576_80_mm); 832 -> stringResource(R.string.printers_832_4); else -> it.toString() } })
            SwitchLine(stringResource(R.string.printers_cut_paper_after_printing), c.cutsPaper, viewModel::setCutter)
        } else {
            SwitchLine(stringResource(R.string.printers_prints_colour), c.color, viewModel::setColour)
            SwitchLine(stringResource(R.string.printers_prints_both_sides), c.duplex, viewModel::setDuplex)
        }
    }
}

@Composable
private fun Checks(checks: List<CheckResult>, onRun: () -> Unit) {
    Panel {
        Text(stringResource(R.string.printers_connection_check), style = MaterialTheme.typography.titleMedium)
        AnimatedVisibility(checks.isNotEmpty()) {
            Column {
                checks.forEach { r ->
                    val (icon, tint) = when (r.outcome) {
                        CheckOutcome.PASS -> Ui.drawable.ic_check_circle_fill to LocalExtras.current.success
                        CheckOutcome.WARN -> Ui.drawable.ic_warning to MaterialTheme.colorScheme.tertiary
                        CheckOutcome.FAIL -> Ui.drawable.ic_cancel to MaterialTheme.colorScheme.error
                        else -> Ui.drawable.ic_more_vert to MaterialTheme.colorScheme.outline
                    }
                    Line(r.step.label, subtitle = r.detail, leading = { if (r.outcome == CheckOutcome.RUNNING) CircularProgressIndicator(Modifier.size(24.dp)) else Glyph(icon, tint = tint, label = r.outcome.name.lowercase()) })
                }
            }
        }
        BigButton(if (checks.isEmpty()) stringResource(R.string.printers_run_check) else stringResource(R.string.printers_run_again), onRun, tonal = true, icon = Ui.drawable.ic_network_check)
    }
}

@Composable
private fun Abilities(p: Printer) {
    val c = p.capabilities
    Panel {
        Text(stringResource(R.string.printers_what_do), style = MaterialTheme.typography.titleMedium)
        if (c.source == CapabilitySource.ASSUMED && c.language != PageLanguage.ESCPR) Text(stringResource(R.string.printers_assumed_values_printer_does_not), style = MaterialTheme.typography.bodySmall)
        val rows = listOf(
            stringResource(R.string.printers_colour) to if (c.color) stringResource(R.string.printers_yes) else stringResource(R.string.printers_no), stringResource(R.string.printers_two_sided) to if (c.duplex) stringResource(R.string.printers_yes) else stringResource(R.string.printers_no),
            stringResource(R.string.printers_resolution) to c.resolutionsDpi.joinToString { "$it dpi" }, stringResource(R.string.printers_paper) to c.papers.take(12).joinToString { it.label }, stringResource(R.string.printers_accepts) to c.formats.map(::formatName).filter { it.isNotEmpty() }.ifEmpty { listOfNotNull(c.language?.label) }.joinToString(),
        )
        rows.filter { it.second.isNotBlank() }.forEach { (name, value) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(name, Modifier.weight(0.36f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Text(value, Modifier.weight(0.64f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun RenameDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.printers_name_printer)) }, text = { OutlinedTextField(name, { name = it.take(60) }, singleLine = true, shape = MaterialTheme.shapes.medium) },
        confirmButton = { Button({ onSave(name) }) { Text(stringResource(R.string.printers_save)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.printers_cancel)) } },
    )
}
