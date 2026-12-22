package app.printnest.print.discovery

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.LanguageDetector
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrinterEndpoint
import app.printnest.print.net.NetworkScan
import app.printnest.print.net.ScanEvent
import app.printnest.print.transport.BluetoothAccess
import app.printnest.print.transport.UsbPrinters
import app.printnest.print.transport.WifiDirect
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** One way of finding printers. The flow repeats the full list each time it changes. */
interface PrinterDiscoverer {
    fun printers(): Flow<List<DiscoveredPrinter>>
}

/** Reads the TXT record of a printer or scanner found with mDNS. */
object TxtRecords {
    fun toPrinter(type: String, name: String, host: String, port: Int, txt: Map<String, String>): DiscoveredPrinter? {
        val keys = txt.mapKeys { it.key.lowercase() }
        val service = type.trim('.')
        val resource = keys["rp"].orEmpty().trim('/')
        val pdl = keys["pdl"].orEmpty().split(',').filter { it.isNotBlank() }
        val model = keys["ty"].orEmpty().ifBlank { keys["product"].orEmpty().trim('(', ')') }
        val scanner = if (service.startsWith("_uscan")) {
            val scheme = if (service.startsWith("_uscans")) "https" else "http"
            "$scheme://${if (host.contains(':')) "[$host]" else host}:$port/${keys["rs"].orEmpty().trim('/').ifBlank { "eSCL" }}"
        } else {
            null
        }
        val endpoint = when {
            service.startsWith("_ipps") -> PrinterEndpoint(ConnectionType.IPPS, host, port, resource.ifBlank { "ipp/print" })
            service.startsWith("_ipp") -> PrinterEndpoint(ConnectionType.IPP, host, port, resource.ifBlank { "ipp/print" })
            service.startsWith("_pdl-datastream") -> PrinterEndpoint(ConnectionType.RAW_9100, host, port)
            service.startsWith("_printer") -> PrinterEndpoint(ConnectionType.LPD, host, port, resource.ifBlank { "lp" })
            scanner != null -> null
            else -> return null
        }
        // Some printers announce LPD with port 0, which means the service is switched off.
        if (endpoint != null && port <= 0) return null
        val commands = keys["usb_cmd"].orEmpty().split(',').filter { it.isNotBlank() }
        val guess = LanguageDetector.identify(commands, model.ifBlank { name })
        return DiscoveredPrinter(
            name = name.ifBlank { model }.ifBlank { host },
            makeAndModel = model,
            endpoints = listOfNotNull(endpoint),
            location = keys["note"].orEmpty(),
            uuid = keys["uuid"].orEmpty().removePrefix("urn:uuid:"),
            color = keys["color"]?.let { it.equals("T", ignoreCase = true) },
            duplex = keys["duplex"]?.let { it.equals("T", ignoreCase = true) },
            language = (guess as? LanguageGuess.Known)?.language ?: LanguageDetector.fromMimeTypes(pdl),
            hostBasedLanguage = (guess as? LanguageGuess.HostBased)?.name?.takeIf { LanguageDetector.fromMimeTypes(pdl) == null },
            scannerUrl = scanner,
        )
    }
}

/** mDNS discovery with Android's own service. Records are resolved one at a time, because older versions allow only that. */
class MdnsDiscoverer(private val context: Context) : PrinterDiscoverer {
    override fun printers(): Flow<List<DiscoveredPrinter>> = callbackFlow {
        val nsd = context.getSystemService(NsdManager::class.java)
        if (nsd == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val lock = context.applicationContext.getSystemService(WifiManager::class.java)?.createMulticastLock("printnest")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        val found = LinkedHashMap<String, DiscoveredPrinter>()
        val waiting = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listeners = TYPES.map { type -> type to listener(waiting) { key -> synchronized(found) { found.remove(key) }; trySend(snapshot(found)) } }
        for ((type, listener) in listeners) nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        launch {
            for (service in waiting) {
                val resolved = withTimeoutOrNull(RESOLVE_TIMEOUT_MS) { resolve(nsd, service) } ?: continue
                val host = address(resolved)?.hostAddress?.substringBefore('%') ?: continue
                val txt = resolved.attributes.orEmpty().mapValues { (_, v) -> v?.toString(Charsets.UTF_8).orEmpty() }
                val printer = TxtRecords.toPrinter(service.serviceType, service.serviceName, host, resolved.port, txt) ?: continue
                synchronized(found) { found[key(service)] = printer }
                trySend(snapshot(found))
            }
        }
        awaitClose {
            waiting.close()
            for ((_, listener) in listeners) stop(nsd, listener)
            lock?.release()
        }
    }.onStart { emit(emptyList()) }.flowOn(Dispatchers.IO)

    private fun stop(nsd: NsdManager, listener: NsdManager.DiscoveryListener) {
        try {
            nsd.stopServiceDiscovery(listener)
        } catch (_: IllegalArgumentException) {
            // This type never started, for example because Wi-Fi is off. There is nothing to stop.
        }
    }

    private fun snapshot(found: Map<String, DiscoveredPrinter>): List<DiscoveredPrinter> = synchronized(found) { found.values.toList() }
    private fun key(s: NsdServiceInfo) = "${s.serviceType.trim('.')}|${s.serviceName}"

    private fun listener(waiting: Channel<NsdServiceInfo>, onLost: (String) -> Unit) = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) {
            waiting.trySend(info)
        }

        override fun onServiceLost(info: NsdServiceInfo) = onLost(key(info))
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, code: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): NsdServiceInfo? = suspendCancellableCoroutine { c ->
        nsd.resolveService(info, object : NsdManager.ResolveListener {
            override fun onServiceResolved(resolved: NsdServiceInfo) {
                if (c.isActive) c.resume(resolved)
            }

            override fun onResolveFailed(failed: NsdServiceInfo, code: Int) {
                if (c.isActive) c.resume(null)
            }
        })
    }

    /** IPv4 is preferred, because many printers answer badly on link-local IPv6 addresses. */
    @Suppress("DEPRECATION")
    private fun address(info: NsdServiceInfo): InetAddress? {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return info.hostAddresses.firstOrNull { it is Inet4Address } ?: info.hostAddresses.firstOrNull()
        }
        return info.host
    }

    companion object {
        val TYPES = listOf("_ipp._tcp", "_ipps._tcp", "_pdl-datastream._tcp", "_printer._tcp", "_uscan._tcp", "_uscans._tcp")
        private const val RESOLVE_TIMEOUT_MS = 6_000L
    }
}

class UsbDiscoverer(private val usb: UsbPrinters) : PrinterDiscoverer {
    override fun printers(): Flow<List<DiscoveredPrinter>> = usb.changes().onStart { emit(Unit) }.map { usb.list().map(::describe) }.flowOn(Dispatchers.IO)

    /** Everything that a printer on the cable tells about itself. Without permission that is only its name. */
    fun describe(device: UsbDevice): DiscoveredPrinter {
        val id = usb.deviceId(device)
        val name = id?.makeAndModel?.ifBlank { null } ?: usb.name(device)
        val guess = LanguageDetector.identify(id?.commandSets.orEmpty(), name)
        val language = (guess as? LanguageGuess.Known)?.language ?: LanguageDetector.guessThermalFromName(name).takeIf { guess == LanguageGuess.Unknown }
        return DiscoveredPrinter(
            name, name, usb.endpoints(device, preferClassic = language == PageLanguage.ESCPR), color = LanguageDetector.colour(id?.commandSets.orEmpty(), name),
            language = language, hostBasedLanguage = (guess as? LanguageGuess.HostBased)?.name,
        )
    }
}

/** Paired devices at once, and new ones while the scan runs. Only started after the permission is given. */
@SuppressLint("MissingPermission")
class BluetoothDiscoverer(private val context: Context) : PrinterDiscoverer {
    override fun printers(): Flow<List<DiscoveredPrinter>> {
        val adapter = BluetoothAccess.adapter(context)
        if (adapter == null || !BluetoothAccess.canScan(context) || !adapter.isEnabled) return flowOf(emptyList())
        return callbackFlow {
            val found = LinkedHashMap<String, DiscoveredPrinter>()
            adapter.bondedDevices.orEmpty().forEach { d -> describe(d)?.let { found[d.address] = it } }
            trySend(found.values.toList())
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val device = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
                    describe(device)?.let { found[device.address] = it }
                    trySend(found.values.toList())
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_NAME_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            adapter.startDiscovery()
            awaitClose {
                context.unregisterReceiver(receiver)
                adapter.cancelDiscovery()
            }
        }
    }

    /** Printers and unnamed-class devices that look like receipt printers. Phones, headsets and watches are left out. */
    private fun describe(d: BluetoothDevice): DiscoveredPrinter? {
        val name = d.name ?: return null
        val language = LanguageDetector.guessThermalFromName(name)
        val type = d.bluetoothClass
        val isPrinter = type?.majorDeviceClass == BluetoothClass.Device.Major.IMAGING && type.deviceClass and PRINTER_BIT != 0
        val notPrinter = type?.majorDeviceClass in OTHER_CLASSES
        if (!isPrinter && (language == null || notPrinter)) return null
        val kind = if (d.type == BluetoothDevice.DEVICE_TYPE_LE) ConnectionType.BLE else ConnectionType.BLUETOOTH
        return DiscoveredPrinter(name, name, listOf(PrinterEndpoint(kind, address = d.address)), language = language)
    }

    private companion object {
        const val PRINTER_BIT = 0x80
        val OTHER_CLASSES = setOf(BluetoothClass.Device.Major.PHONE, BluetoothClass.Device.Major.AUDIO_VIDEO, BluetoothClass.Device.Major.WEARABLE, BluetoothClass.Device.Major.COMPUTER, BluetoothClass.Device.Major.HEALTH)
    }
}

/** Wi-Fi Direct printers. They become normal network printers once a group is joined. */
class WifiDirectDiscoverer(private val direct: WifiDirect) : PrinterDiscoverer {
    override fun printers(): Flow<List<DiscoveredPrinter>> {
        if (!direct.isAvailable || !direct.hasPermission()) return flowOf(emptyList())
        return direct.peers().map { peers ->
            peers.filter { it.isPrinter }.map { DiscoveredPrinter(it.name, it.name, listOf(PrinterEndpoint(ConnectionType.WIFI_DIRECT, address = it.address))) }
        }.onStart { emit(emptyList()) }
    }
}

@Singleton
class DiscoveryManager @Inject constructor(@ApplicationContext private val context: Context) {
    val usb = UsbPrinters(context)
    val cable = UsbDiscoverer(usb)
    val wifiDirect = WifiDirect(context)

    /** Everything found on all connections, with repeats for one printer joined together. */
    fun printers(bluetooth: Boolean): Flow<List<DiscoveredPrinter>> {
        val none: Flow<List<DiscoveredPrinter>> = flowOf(emptyList())
        return combine(
            MdnsDiscoverer(context).printers().alone(),
            cable.printers().alone(),
            if (bluetooth) BluetoothDiscoverer(context).printers().alone() else none,
            if (bluetooth) WifiDirectDiscoverer(wifiDirect).printers().alone() else none,
        ) { network, cable, radio, direct -> DiscoveredPrinter.merge(network + cable + radio + direct).filter { it.endpoints.isNotEmpty() } }
    }

    /** A search that breaks off, for example because Android has just taken a permission back, does not stop the others. */
    private fun Flow<List<DiscoveredPrinter>>.alone(): Flow<List<DiscoveredPrinter>> = catch {
        Log.w(TAG, "One of the searches has ended", it)
        emit(emptyList())
    }

    /** Asks every address on the current network. Empty when there is no local network. */
    fun deepScan(): Flow<ScanEvent>? {
        val ip = localAddress() ?: return null
        return NetworkScan().scan(NetworkScan.neighbours(ip)).catch { Log.w(TAG, "The network search has ended", it) }
    }

    fun localAddress(): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = manager.activeNetwork ?: return null
        val capabilities = manager.getNetworkCapabilities(network) ?: return null
        val local = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (!local) return null
        return manager.getLinkProperties(network)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }

    private companion object {
        const val TAG = "PrintNest"
    }
}
