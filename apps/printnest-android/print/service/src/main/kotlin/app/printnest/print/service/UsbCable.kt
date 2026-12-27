package app.printnest.print.service

import android.hardware.usb.UsbDevice
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.SettingsRepository
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Printer
import app.printnest.core.model.shielded
import app.printnest.print.discovery.DiscoveryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What is on the USB cable right now, as far as printing is concerned. */
sealed interface CableState {
    data object Empty : CableState

    /** The user has switched cable printing off in the app. */
    data object Off : CableState

    /** A printer is there. Android has not been asked yet, or the answer was no. */
    data class NeedsPermission(val name: String) : CableState
    data class Connecting(val name: String) : CableState

    /** Saved, and ready to print. */
    data class Ready(val printerId: String, val name: String) : CableState

    /** It is there, but it does not say which language it takes, or takes one that only its maker knows. */
    data class NotUnderstood(val name: String, val privateLanguage: String?) : CableState
}

/**
 * Follows the USB port for as long as the app runs. A printer that is plugged in is recognised, saved and ready
 * without a tap, and it is known again the next time.
 */
@Singleton
class UsbCable @Inject constructor(private val discovery: DiscoveryManager, private val gateway: PrinterGateway, private val printers: PrinterRepository, private val prefs: SettingsRepository) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _state = MutableStateFlow<CableState>(CableState.Empty)
    val state: StateFlow<CableState> = _state.asStateFlow()

    /** Called once when the app starts. */
    fun follow() = scope.launch {
        val switch = prefs.settings.map { it.cable }.distinctUntilChanged().map { }
        merge(discovery.usb.changes(), nudges, switch).onStart { emit(Unit) }.collectLatest {
            try {
                shielded({ PrintException(PrintError.UsbUnplugged, it) }) { look() }
            } catch (_: PrintException) {
                // It was pulled out while it was being looked at. The port tells when something is there again.
                _state.value = CableState.Empty
            }
        }
    }

    /** Looks at the port again, for example when the app comes back to the front. */
    fun refresh() {
        nudges.tryEmit(Unit)
    }

    /** Shows Android's question for the printer on the cable. */
    fun allow() = scope.launch {
        try {
            shielded({ PrintException(PrintError.UsbPermissionDenied, it) }) { discovery.usb.list().firstOrNull()?.let { discovery.usb.requestPermission(it) } }
        } catch (_: PrintException) {
            // Pulled out before Android could ask. What is there now is shown next.
        }
        refresh()
    }

    /** The switch in the app. While it is off, a printer on the cable is left alone. */
    fun switch(on: Boolean) = scope.launch { prefs.setCable(on) }

    private suspend fun look() {
        discovery.usb.on.value = prefs.settings.first().cable
        if (!discovery.usb.on.value) {
            _state.value = CableState.Off
            return
        }
        val device = discovery.usb.list().firstOrNull()
        if (device == null) {
            _state.value = CableState.Empty
            return
        }
        val name = discovery.usb.name(device)
        if (!discovery.usb.hasPermission(device)) {
            _state.value = CableState.NeedsPermission(name)
            return
        }
        val before = _state.value
        val known = saved(device)
        if (known != null && known.isUsable) {
            _state.value = CableState.Ready(known.id, known.displayName)
            return
        }
        if (before is CableState.Empty || before is CableState.Off || before is CableState.NeedsPermission) _state.value = CableState.Connecting(name)
        _state.value = connect(device, name)
    }

    private suspend fun saved(device: UsbDevice): Printer? {
        val keys = discovery.usb.endpoints(device, preferClassic = false).map { it.key }
        return printers.list().firstOrNull { it.endpoint.key in keys }
    }

    private val Printer.isUsable: Boolean get() = endpoint.isIpp || (capabilities.language != null && capabilities.hostBasedLanguage == null)

    private suspend fun connect(device: UsbDevice, name: String): CableState {
        val found = identify(device)
        for (endpoint in found.endpoints) {
            try {
                val probed = gateway.probe(endpoint, hint = found)
                val printer = Printer("", found.name, endpoint = endpoint, capabilities = probed.capabilities)
                if (printer.isUsable) return printers.add(printer).let { CableState.Ready(it.id, it.displayName) }
            } catch (_: PrintException) {
                // This way of talking does not work. The next one gets its turn.
            }
        }
        return CableState.NotUnderstood(found.name.ifBlank { name }, found.hostBasedLanguage)
    }

    /** A printer that has just been switched on needs a moment before it answers. */
    private suspend fun identify(device: UsbDevice): DiscoveredPrinter {
        repeat(TRIES) {
            val found = discovery.cable.describe(device)
            if (found.language != null || found.hostBasedLanguage != null) return found
            delay(PAUSE_MS)
        }
        return discovery.cable.describe(device)
    }

    private companion object {
        const val TRIES = 4
        const val PAUSE_MS = 700L
    }
}

/** The printer that is used when nobody picks one: the one on the cable as long as it is plugged in, otherwise the default. */
@Singleton
class ActivePrinter @Inject constructor(printers: PrinterRepository, cable: UsbCable) {
    val printer: Flow<Printer?> = combine(printers.printers, cable.state) { list, state ->
        list.firstOrNull { state is CableState.Ready && it.id == state.printerId } ?: list.firstOrNull { it.isDefault } ?: list.firstOrNull()
    }
}
