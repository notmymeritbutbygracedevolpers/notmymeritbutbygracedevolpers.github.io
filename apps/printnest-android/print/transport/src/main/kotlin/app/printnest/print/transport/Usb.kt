package app.printnest.print.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.Ieee1284DeviceId
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrinterAlert
import app.printnest.core.model.PrinterEndpoint
import app.printnest.scan.epson.CableWire
import app.printnest.scan.epson.ScanWire
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume

/** One thing on the USB port, as shown on the help page. */
data class UsbThing(val name: String, val ids: String, val isPrinter: Boolean, val allowed: Boolean)

/**
 * What the phone says about its USB port. [hostMode] is true when the phone feeds a device, false when it does not,
 * and null when this phone does not tell. It is false while the OTG switch of some brands is off.
 */
data class UsbPortState(val supported: Boolean, val hostMode: Boolean?, val things: List<UsbThing>)

/** Finds and opens USB printers (interface class 7). */
class UsbPrinters(private val context: Context) {
    private val manager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val identities = ConcurrentHashMap<String, Ieee1284DeviceId>()
    private val jobs = ConcurrentHashMap<String, AndroidUsbPort>()

    /** The switch in the app. While it is off, nothing on the cable is used, neither the printer nor its scanner. */
    val on = MutableStateFlow(true)

    fun list(): List<UsbDevice> {
        val devices = manager?.deviceList.orEmpty()
        // Another printer can get the same place on the port later, so what is known about the old one is dropped.
        identities.keys.retainAll(devices.keys)
        return devices.values.filter { printerInterfaces(it).isNotEmpty() }
    }

    /** Tells each time something is plugged in or pulled out. Needs no permission. */
    fun changes(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    fun find(endpoint: PrinterEndpoint): UsbDevice? =
        list().filter { it.vendorId == endpoint.usbVendorId && it.productId == endpoint.usbProductId }.let { found ->
            found.firstOrNull { endpoint.usbSerial.isNotBlank() && serial(it) == endpoint.usbSerial } ?: found.firstOrNull()
        }

    fun hasPermission(device: UsbDevice): Boolean = manager?.hasPermission(device) == true

    private fun serial(device: UsbDevice): String = if (hasPermission(device)) device.serialNumber.orEmpty() else ""

    /** The name on the cable. It is there before the permission is given. */
    fun name(device: UsbDevice): String {
        val maker = device.manufacturerName.orEmpty().trim()
        val product = device.productName.orEmpty().trim()
        return when {
            product.isEmpty() -> maker.ifEmpty { "USB printer" }
            product.startsWith(maker, ignoreCase = true) -> product
            else -> "$maker $product"
        }
    }

    /** Shows Android's own question and waits for the answer. */
    suspend fun requestPermission(device: UsbDevice): Boolean {
        val usb = manager ?: return false
        if (usb.hasPermission(device)) return true
        return suspendCancellableCoroutine { continuation ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    context.unregisterReceiver(this)
                    if (continuation.isActive) continuation.resume(usb.hasPermission(device))
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            continuation.invokeOnCancellation { context.unregisterReceiver(receiver) }
            // Android fills in the device, so this one intent has to be changeable. It is limited to this app.
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            usb.requestPermission(device, PendingIntent.getBroadcast(context, 0, Intent(ACTION).setPackage(context.packageName), flags))
        }
    }

    /** Reads the printer's identity, which includes the languages it understands. Null without permission or when it does not answer. */
    fun deviceId(device: UsbDevice): Ieee1284DeviceId? {
        identities[device.deviceName]?.let { return it }
        val target = printerInterfaces(device).firstOrNull() ?: return null
        val id = visit(device) { connection ->
            // Asking works without taking over the printer. A few devices only answer to their owner.
            askIdentity(connection, target) ?: if (!jobs.containsKey(device.deviceName) && connection.claimInterface(target, true)) askIdentity(connection, target).also { connection.releaseInterface(target) } else null
        }
        return id?.also { identities[device.deviceName] = it }
    }

    private fun askIdentity(connection: UsbDeviceConnection, target: UsbInterface): Ieee1284DeviceId? {
        val buffer = ByteArray(ID_SIZE)
        repeat(ID_TRIES) {
            val read = connection.controlTransfer(FROM_PRINTER, GET_DEVICE_ID, 0, (target.id shl 8) or target.alternateSetting, buffer, buffer.size, CONTROL_TIMEOUT_MS)
            if (read > ID_LEAST) return identity(buffer, read)
        }
        return null
    }

    /** What the printer reports about itself without printing: out of paper, or some error. Works during a job too. */
    fun alerts(device: UsbDevice): List<PrinterAlert> {
        val job = jobs[device.deviceName]
        val target = printerInterfaces(device).firstOrNull() ?: return emptyList()
        val bits = if (job != null) job.status() else visit(device) { c -> portStatus(c, target) }
        return if (bits == null) emptyList() else alertsOf(bits)
    }

    private fun <T> visit(device: UsbDevice, action: (UsbDeviceConnection) -> T?): T? {
        val usb = manager ?: return null
        if (!usb.hasPermission(device)) return null
        val connection = usb.openDevice(device) ?: return null
        return try {
            action(connection)
        } finally {
            connection.close()
        }
    }

    /**
     * The ways to reach a printer, best first. Printers with the driverless USB interface usually have the classic one
     * as well. [preferClassic] is for printers whose own language is known for sure.
     */
    fun endpoints(device: UsbDevice, preferClassic: Boolean): List<PrinterEndpoint> {
        val interfaces = printerInterfaces(device)
        val driverless = PrinterEndpoint(ConnectionType.USB_IPP, path = "ipp/print", usbVendorId = device.vendorId, usbProductId = device.productId, usbSerial = serial(device))
        val classic = driverless.copy(type = ConnectionType.USB, path = "")
        val hasClassic = interfaces.any { it.interfaceProtocol != PROTOCOL_IPP_USB }
        val hasDriverless = interfaces.any { it.interfaceProtocol == PROTOCOL_IPP_USB }
        return listOfNotNull(driverless.takeIf { hasDriverless && !(preferClassic && hasClassic) }, classic.takeIf { hasClassic })
    }

    fun links(endpoint: PrinterEndpoint): LinkFactory = LinkFactory {
        val usb = manager ?: throw PrintException(PrintError.UsbUnplugged)
        val device = find(endpoint) ?: throw PrintException(PrintError.UsbUnplugged)
        if (!usb.hasPermission(device)) throw PrintException(PrintError.UsbPermissionDenied)
        val driverless = endpoint.type == ConnectionType.USB_IPP
        val target = printerInterfaces(device).firstOrNull { (it.interfaceProtocol == PROTOCOL_IPP_USB) == driverless && bulk(it, UsbConstants.USB_DIR_OUT) != null }
            ?: throw PrintException(PrintError.UsbUnplugged)
        val connection = usb.openDevice(device) ?: throw PrintException(PrintError.UsbUnplugged)
        if (!connection.claimInterface(target, true)) {
            connection.close()
            throw PrintException(PrintError.UsbInUse)
        }
        // Printers with a single way of talking do not like to be told which one to use.
        if (printerInterfaces(device).count { it.id == target.id } > 1) connection.setInterface(target)
        val port = AndroidUsbPort(
            connection, target, checkNotNull(bulk(target, UsbConstants.USB_DIR_OUT)), bulk(target, UsbConstants.USB_DIR_IN), classic = !driverless,
            present = { usb.deviceList.containsKey(device.deviceName) }, onClosed = { jobs.remove(device.deviceName) },
        )
        jobs[device.deviceName] = port
        UsbLink(port)
    }

    /** The all-in-one on the cable whose scanner this app can talk to. */
    fun scanner(): UsbDevice? = if (!on.value) null else manager?.deviceList.orEmpty().values.firstOrNull { scannerInterface(it) != null }

    /** Opens the scanner half. It has a line of its own, so the printer half can go on with its work. */
    fun scanWire(device: UsbDevice): ScanWire {
        val usb = manager ?: throw PrintException(PrintError.UsbUnplugged)
        if (!usb.hasPermission(device)) throw PrintException(PrintError.UsbPermissionDenied)
        val target = scannerInterface(device) ?: throw PrintException(PrintError.UsbUnplugged)
        val connection = usb.openDevice(device) ?: throw PrintException(PrintError.UsbUnplugged)
        if (!connection.claimInterface(target, true)) {
            connection.close()
            throw PrintException(PrintError.UsbInUse)
        }
        val port = AndroidUsbPort(
            connection, target, checkNotNull(bulk(target, UsbConstants.USB_DIR_OUT)), bulk(target, UsbConstants.USB_DIR_IN), classic = false,
            present = { usb.deviceList.containsKey(device.deviceName) }, onClosed = {},
        )
        val scrap = ByteArray(UsbLink.BLOCK)
        return CableWire(UsbLink(port)) {
            var reads = 0
            while (reads < MOST_OLD_BLOCKS && port.receive(scrap, QUIET_MS) > 0) reads++
        }
    }

    fun state(): UsbPortState {
        val mode = ContextCompat.registerReceiver(context, null, IntentFilter(USB_STATE), ContextCompat.RECEIVER_NOT_EXPORTED)
        return UsbPortState(
            supported = manager != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
            hostMode = mode?.takeIf { it.hasExtra(HOST_CONNECTED) }?.getBooleanExtra(HOST_CONNECTED, false),
            things = manager?.deviceList?.values.orEmpty().filter { it.deviceClass != UsbConstants.USB_CLASS_HUB }.map {
                UsbThing(name(it), "%04x:%04x".format(it.vendorId, it.productId), printerInterfaces(it).isNotEmpty(), hasPermission(it))
            },
        )
    }

    companion object {
        private const val ACTION = "app.printnest.USB_PERMISSION"
        private const val USB_STATE = "android.hardware.usb.action.USB_STATE"
        private const val HOST_CONNECTED = "host_connected"
        private const val PROTOCOL_IPP_USB = 4
        private const val GET_DEVICE_ID = 0
        private const val GET_PORT_STATUS = 1
        private const val ID_SIZE = 1024
        private const val ID_TRIES = 3
        private const val ID_LEAST = 2
        private const val STATUS_PAPER_EMPTY = 0x20
        private const val STATUS_NOT_ERROR = 0x08
        private const val EPSON = 0x04B8
        private const val QUIET_MS = 150L
        private const val MOST_OLD_BLOCKS = 256
        internal const val FROM_PRINTER = 0xA1
        internal const val TO_PRINTER = 0x21
        internal const val CONTROL_TIMEOUT_MS = 1_000

        /** Two-way classic interfaces first, then one-way ones. The packet mode of old printers comes last. */
        private val PREFERRED = listOf(2, 1, PROTOCOL_IPP_USB)

        fun printerInterfaces(device: UsbDevice): List<UsbInterface> = (0 until device.interfaceCount).map { device.getInterface(it) }
            .filter { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }.sortedBy { i -> PREFERRED.indexOf(i.interfaceProtocol).let { if (it < 0) PREFERRED.size else it } }

        /** Epson scanners have an interface that belongs to no official class. The third one on the cable is for ink tools only. */
        fun scannerInterface(device: UsbDevice): UsbInterface? = if (device.vendorId != EPSON) null else (0 until device.interfaceCount).map { device.getInterface(it) }.firstOrNull {
            it.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC && it.interfaceSubclass == UsbConstants.USB_CLASS_VENDOR_SPEC && it.interfaceProtocol == UsbConstants.USB_CLASS_VENDOR_SPEC &&
                bulk(it, UsbConstants.USB_DIR_OUT) != null && bulk(it, UsbConstants.USB_DIR_IN) != null
        }

        private fun bulk(i: UsbInterface, direction: Int): UsbEndpoint? =
            (0 until i.endpointCount).map { i.getEndpoint(it) }.firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == direction }

        /** The answer starts with its own length. A few printers send the two bytes the wrong way round. */
        internal fun identity(buffer: ByteArray, read: Int): Ieee1284DeviceId {
            val high = buffer[0].toInt() and 0xFF
            val low = buffer[1].toInt() and 0xFF
            val length = (high shl 8 or low).takeIf { it in ID_LEAST + 1..read } ?: (low shl 8 or high).takeIf { it in ID_LEAST + 1..read } ?: read
            return Ieee1284DeviceId.parse(String(buffer, 2, length - 2, Charsets.ISO_8859_1).substringBefore('\u0000'))
        }

        internal fun portStatus(connection: UsbDeviceConnection, target: UsbInterface): Int? {
            val answer = ByteArray(1)
            val read = connection.controlTransfer(FROM_PRINTER, GET_PORT_STATUS, 0, target.id, answer, 1, CONTROL_TIMEOUT_MS)
            return if (read == 1) answer[0].toInt() and 0xFF else null
        }

        /** A plain zero comes from printers that do not fill in this answer. It says nothing, so it is no reason to alarm anybody. */
        internal fun alertsOf(status: Int): List<PrinterAlert> = when {
            status == 0 -> emptyList()
            status and STATUS_PAPER_EMPTY != 0 -> listOf(PrinterAlert.PAPER_OUT)
            status and STATUS_NOT_ERROR == 0 -> listOf(PrinterAlert.OTHER)
            else -> emptyList()
        }
    }
}

/** An open USB printer. Data goes out in requests that stay with the driver until the printer has taken them. */
private class AndroidUsbPort(
    private val connection: UsbDeviceConnection,
    private val target: UsbInterface,
    private val out: UsbEndpoint,
    private val back: UsbEndpoint?,
    private val classic: Boolean,
    private val present: () -> Boolean,
    private val onClosed: () -> Unit,
) : UsbPort {
    private class Slot(val request: UsbRequest, val buffer: ByteBuffer)

    private val lock = Any()

    /** Keeps the line open while the printer is asked something. The other lock is hardly ever free while a job waits for paper. */
    private val door = Any()
    private var gone = false
    private val all = ArrayList<Slot>()
    private val free = ArrayDeque<Slot>()
    private val busy = HashSet<Slot>()
    private var ear: Slot? = null
    private var silence = 0
    private var errors = 0
    private var closed = false

    override val attached: Boolean get() = present()

    override fun queue(block: ByteArray, length: Int) = synchronized(lock) {
        checkOpen()
        if (classic) listen()
        val slot = free.removeFirstOrNull() ?: slot(out)
        slot.buffer.clear()
        slot.buffer.put(block, 0, length)
        slot.buffer.flip()
        start(slot)
    }

    override fun finished(timeoutMs: Long): Int? = synchronized(lock) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        checkOpen()
        var slot = next(end)
        while (slot != null && slot === ear) {
            heard(slot)
            slot = next(end)
        }
        slot?.let {
            free += it
            it.buffer.position()
        }
    }

    override fun receive(buffer: ByteArray, timeoutMs: Long): Int = synchronized(lock) {
        checkOpen()
        val slot = ear ?: slot(back ?: throw IOException("This USB printer cannot answer")).also { ear = it }
        slot.buffer.clear()
        start(slot)
        if (next(SystemClock.uptimeMillis() + timeoutMs) == null) {
            // What has arrived so far is handed out. Without this step it would be lost.
            slot.request.cancel()
            next(SystemClock.uptimeMillis() + CANCEL_MS)
        }
        val read = slot.buffer.position()
        slot.buffer.flip()
        slot.buffer.get(buffer, 0, read)
        read
    }

    fun status(): Int? = synchronized(door) { if (gone) null else UsbPrinters.portStatus(connection, target) }

    /** Some printers stop taking data when nobody collects their messages. They are read during a job and dropped. */
    private fun listen() {
        val from = back ?: return
        if (ear != null) return
        ear = slot(from).also { start(it) }
    }

    private fun heard(slot: Slot) {
        // A printer without anything to say ends the request at once, again and again. Then it is left alone.
        if (slot.buffer.position() == 0) silence++ else silence = 0
        if (silence > MAX_SILENCE) return
        slot.buffer.clear()
        start(slot)
    }

    private fun slot(endpoint: UsbEndpoint): Slot {
        val request = UsbRequest()
        if (!request.initialize(connection, endpoint)) throw IOException("The USB port cannot be used")
        return Slot(request, ByteBuffer.allocateDirect(UsbLink.BLOCK)).also {
            request.clientData = it
            all += it
        }
    }

    private fun start(slot: Slot) {
        if (!slot.request.queue(slot.buffer)) throw PrintException(if (attached) PrintError.ConnectionLost else PrintError.UsbUnplugged)
        busy += slot
    }

    /** The next request that is done, whatever it was for. Null when the time is up. */
    private fun next(end: Long): Slot? {
        val left = (end - SystemClock.uptimeMillis()).coerceAtLeast(1)
        val request = try {
            connection.requestWait(left)
        } catch (_: TimeoutException) {
            return null
        }
        val slot = request?.clientData as? Slot
        if (slot == null) {
            if (++errors > MAX_ERRORS) throw PrintException(if (attached) PrintError.ConnectionLost else PrintError.UsbUnplugged)
            SystemClock.sleep(left.coerceAtMost(ERROR_PAUSE_MS))
            return null
        }
        errors = 0
        busy -= slot
        return slot
    }

    private fun checkOpen() {
        if (closed) throw IOException("The job was cancelled")
    }

    override fun close(clean: Boolean) {
        synchronized(lock) {
            if (closed) return
            closed = true
            // The last data has left the phone. The printer gets a moment before the line is dropped.
            if (clean && classic) SystemClock.sleep(GOODBYE_MS)
            busy.forEach { it.request.cancel() }
            val end = SystemClock.uptimeMillis() + CANCEL_MS
            while (busy.isNotEmpty() && SystemClock.uptimeMillis() < end && attached) collect(end)
            if (!clean && classic) connection.controlTransfer(UsbPrinters.TO_PRINTER, SOFT_RESET, 0, target.id, null, 0, UsbPrinters.CONTROL_TIMEOUT_MS)
            synchronized(door) {
                gone = true
                connection.releaseInterface(target)
                connection.close()
            }
            all.forEach { it.request.close() }
        }
        onClosed()
    }

    private fun collect(end: Long) {
        try {
            next(end)
        } catch (_: PrintException) {
            // The printer is gone or refuses to talk. The line is closed next in any case.
        }
    }

    private companion object {
        const val SOFT_RESET = 2
        const val CANCEL_MS = 1_000L
        const val GOODBYE_MS = 300L
        const val ERROR_PAUSE_MS = 50L
        const val MAX_ERRORS = 40
        const val MAX_SILENCE = 8
    }
}
