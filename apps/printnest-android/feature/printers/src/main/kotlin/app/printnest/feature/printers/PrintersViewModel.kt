package app.printnest.feature.printers

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DirectCapabilities
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterCapabilities
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.PrinterState
import app.printnest.core.model.PrinterStatus
import app.printnest.core.model.shielded
import app.printnest.core.ui.Mishaps
import app.printnest.print.discovery.DiscoveryManager
import app.printnest.print.net.CheckResult
import app.printnest.print.net.CheckStep
import app.printnest.print.net.ConnectionCheck
import app.printnest.print.net.ErrorMapper
import app.printnest.print.net.NetworkScan
import app.printnest.print.net.ScanEvent
import app.printnest.print.service.DocumentActions
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.PrinterGateway
import app.printnest.print.service.UsbCable
import app.printnest.render.DocumentStore
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

@HiltViewModel
class PrintersViewModel @Inject constructor(private val repository: PrinterRepository, private val gateway: PrinterGateway) : ViewModel(Mishaps.scope()) {
    /** Null while loading. */
    val printers: StateFlow<List<Printer>?> = repository.printers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _status = MutableStateFlow<Map<String, PrinterStatus>>(emptyMap())
    val status: StateFlow<Map<String, PrinterStatus>> = _status.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            for (printer in repository.list()) launch { gateway.status(printer).let { s -> _status.update { it + (printer.id to s) } } }
        }
    }

    fun setDefault(id: String) {
        viewModelScope.launch { repository.setDefault(id) }
    }
}

data class AddState(
    val connecting: String? = null,
    val error: PrintError? = null,
    val scan: ScanEvent.Progress? = null,
    val scanFinished: Boolean = false,
    val noNetwork: Boolean = false,
    /** A found printer whose language is not known. The user picks one before it is saved. */
    val needsLanguage: Printer? = null,
    val added: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddPrinterViewModel @Inject constructor(private val discovery: DiscoveryManager, private val gateway: PrinterGateway, private val repository: PrinterRepository, private val cable: UsbCable) : ViewModel(Mishaps.scope()) {
    private val bluetooth = MutableStateFlow(false)
    private val scanned = MutableStateFlow<List<DiscoveredPrinter>>(emptyList())
    val found: StateFlow<List<DiscoveredPrinter>> = combine(bluetooth.flatMapLatest { discovery.printers(it) }, scanned) { a, b -> DiscoveredPrinter.merge(a + b) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(3_000), emptyList())
    private val _state = MutableStateFlow(AddState())
    val state: StateFlow<AddState> = _state.asStateFlow()
    private var scanning: Job? = null
    private var asking: Job? = null

    /** The printer takes too long, or it was the wrong one. */
    fun stop() {
        asking?.cancel()
        _state.update { it.copy(connecting = null) }
    }

    /** Restarts the radio search, for example after a permission was given. */
    fun searchBluetooth(on: Boolean) {
        bluetooth.value = on
    }

    fun deepScan() {
        val events = discovery.deepScan()
        if (events == null) {
            _state.update { it.copy(noNetwork = true) }
            return
        }
        scanning?.cancel()
        _state.update { it.copy(scan = ScanEvent.Progress(0, 1), scanFinished = false, noNetwork = false) }
        scanning = viewModelScope.launch {
            events.collect { event ->
                when (event) {
                    is ScanEvent.Found -> scanned.update { it + event.printer }
                    is ScanEvent.Progress -> _state.update { it.copy(scan = event) }
                }
            }
            _state.update { it.copy(scan = null, scanFinished = true) }
        }
    }

    fun add(printer: DiscoveredPrinter) = connect(printer.name) {
        // The best connection is tried first. The others are there in case it does not answer.
        var last: PrintException? = null
        val order = listOf(printer.best) + printer.endpoints.filter { it != printer.best }
        for (endpoint in order) {
            try {
                val probed = gateway.probe(endpoint, hint = printer)
                return@connect Printer("", printer.name, endpoint = endpoint, capabilities = probed.capabilities, pinnedCertificate = probed.certificate, location = printer.location, scannerUrl = printer.scannerUrl)
            } catch (e: PrintException) {
                if (last == null) last = e
            }
        }
        throw last ?: PrintException(PrintError.PrinterUnreachable(printer.name))
    }

    fun addManually(type: ConnectionType, host: String, port: Int, path: String) = connect(host) {
        val clean = host.trim().removePrefix("http://").removePrefix("https://").removePrefix("ipp://").removePrefix("ipps://").trim('/')
        val endpoint = if (type == ConnectionType.IPP && path.isBlank()) {
            runInterruptible(Dispatchers.IO) { NetworkScan.findIpp(clean, port) }?.first ?: PrinterEndpoint(type, clean, port, "ipp/print")
        } else {
            PrinterEndpoint(type, clean, port, path.trim().trim('/').ifBlank { if (type == ConnectionType.LPD) "lp" else if (type == ConnectionType.IPPS) "ipp/print" else "" })
        }
        val probed = gateway.probe(endpoint)
        Printer("", probed.capabilities.makeAndModel.ifBlank { clean }, endpoint = endpoint, capabilities = probed.capabilities, pinnedCertificate = probed.certificate)
    }

    private fun connect(name: String, build: suspend () -> Printer) {
        if (_state.value.connecting != null) return
        _state.update { it.copy(connecting = name, error = null) }
        asking = viewModelScope.launch {
            try {
                val printer = shielded({ PrintException(PrintError.PrinterUnreachable(name), it) }) { build() }
                val caps = printer.capabilities
                if (!printer.endpoint.isIpp && printer.endpoint.type != ConnectionType.WIFI_DIRECT && caps.language == null && caps.hostBasedLanguage == null) {
                    _state.update { it.copy(connecting = null, needsLanguage = printer) }
                } else {
                    save(printer)
                }
            } catch (e: PrintException) {
                _state.update { it.copy(connecting = null, error = e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(connecting = null, error = ErrorMapper.map(e, name)) }
            }
        }
    }

    private suspend fun save(printer: Printer) {
        val id = repository.add(printer).id
        cable.refresh()
        _state.update { it.copy(connecting = null, needsLanguage = null, added = id) }
    }

    fun chooseLanguage(language: PageLanguage?) {
        val printer = _state.value.needsLanguage ?: return
        viewModelScope.launch {
            val caps = DirectCapabilities.of(language, printer.capabilities.makeAndModel, printer.capabilities.color)
            save(printer.copy(capabilities = caps))
        }
    }

    fun dismiss() = _state.update { it.copy(error = null, needsLanguage = null, noNetwork = false, added = null) }
}

data class DetailState(
    val status: PrinterStatus? = null,
    val refreshing: Boolean = false,
    val error: PrintError? = null,
    val checks: List<CheckResult> = emptyList(),
    val testJob: Long? = null,
    val removed: Boolean = false,
)

@HiltViewModel
class PrinterDetailsViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val repository: PrinterRepository,
    private val gateway: PrinterGateway,
    private val actions: DocumentActions,
    private val documents: DocumentStore,
    private val manager: PrintJobManager,
) : ViewModel(Mishaps.scope()) {
    private val id: String = checkNotNull(saved["id"])
    val printer: StateFlow<Printer?> = repository.printers.combine(MutableStateFlow(Unit)) { list, _ -> list.firstOrNull { it.id == id } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _state = MutableStateFlow(DetailState())
    val state: StateFlow<DetailState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() = run {
        _state.update { it.copy(refreshing = true) }
        val p = repository.byId(id)
        if (p != null) {
            val status = gateway.status(p)
            _state.update { it.copy(status = status) }
            if (status.state != PrinterState.OFFLINE) gateway.refresh(p)
        }
        _state.update { it.copy(refreshing = false) }
    }

    fun check() = run {
        val p = repository.byId(id) ?: return@run
        _state.update { it.copy(checks = CheckStep.entries.map { s -> CheckResult(s, app.printnest.print.net.CheckOutcome.SKIPPED, "") }) }
        ConnectionCheck(p.endpoint, p.pinnedCertificate).run().collect { r -> _state.update { s -> s.copy(checks = s.checks.map { if (it.step == r.step) r else it }) } }
    }

    private var testing = false

    /** A quick second tap does not print a second page. */
    fun testPage() {
        if (testing) return
        testing = true
        run {
            try {
                val p = repository.byId(id) ?: return@run
                val page = actions.testPage(p)
                val paper = p.capabilities.papers.firstOrNull { it.id == "a4" } ?: p.capabilities.papers.firstOrNull() ?: PrintSettings().paper
                val job = manager.submit(page.title, p, documents.pdf(page.id), page.pageCount, PrintSettings(paper = paper, margins = app.printnest.core.model.Margins.NONE), p.lastSettings ?: PrintSettings(paper = paper))
                _state.update { it.copy(testJob = job) }
            } finally {
                testing = false
            }
        }
    }

    fun identify() = run { repository.byId(id)?.let { gateway.identify(it) } }
    fun setDefault() = run { repository.setDefault(id) }
    fun rename(name: String) = run { repository.byId(id)?.let { repository.update(it.copy(nickname = name.trim())) } }

    /** Forgets the saved certificate, so the next connection saves the new one. */
    fun trustAgain() = run {
        repository.setCertificate(id, null)
        repository.byId(id)?.let { gateway.refresh(it) }
    }

    fun setLanguage(language: PageLanguage) = edit { DirectCapabilities.of(language, it.makeAndModel, it.color).copy(headDots = it.headDots.takeIf { d -> d > 0 } ?: 384, cutsPaper = it.cutsPaper) }
    fun setHead(dots: Int) = edit { it.copy(headDots = dots) }
    fun setCutter(on: Boolean) = edit { it.copy(cutsPaper = on) }
    fun setColour(on: Boolean) = edit { it.copy(color = on) }
    fun setDuplex(on: Boolean) = edit { it.copy(duplex = on) }
    private fun edit(change: (PrinterCapabilities) -> PrinterCapabilities) = run { repository.byId(id)?.let { repository.setCapabilities(id, change(it.capabilities)) } }

    fun remove() = run {
        repository.remove(id)
        _state.update { it.copy(removed = true) }
    }

    fun canIdentify(p: Printer): Boolean = gateway.canIdentify(p)

    /** Technical details without names, addresses or serial numbers. */
    fun shareLog(context: Context) = run {
        val p = repository.byId(id) ?: return@run
        val c = p.capabilities
        val text = buildString {
            appendLine("PrintNest diagnostics")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Model: ${c.makeAndModel}")
            appendLine("Connection: ${p.endpoint.type}, port ${p.endpoint.port}, path /${p.endpoint.path}")
            appendLine("Details: ${c.source}, language ${c.language}, private language ${c.hostBasedLanguage}")
            appendLine("Formats: ${c.formats.joinToString()}")
            appendLine("Papers: ${c.papers.joinToString { it.pwgName }}")
            appendLine("Colour ${c.color}, duplex ${c.duplex}, dpi ${c.resolutionsDpi}, pwg dpi ${c.pwgResolutions}, sheet back ${c.pwgSheetBack}")
            appendLine("URF: ${c.urf.joinToString()}")
            appendLine("Status: ${_state.value.status?.state} ${_state.value.status?.alerts}")
            _state.value.checks.forEach { appendLine("Check ${it.step}: ${it.outcome}") }
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, null))
    }

    fun messageShown() = _state.update { it.copy(error = null, testJob = null) }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                shielded({ PrintException(PrintError.Unexpected(it.message.orEmpty()), it) }) { block() }
            } catch (e: PrintException) {
                _state.update { it.copy(refreshing = false, error = e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(refreshing = false, error = PrintError.Unexpected(e.message.orEmpty())) }
            }
        }
    }
}
