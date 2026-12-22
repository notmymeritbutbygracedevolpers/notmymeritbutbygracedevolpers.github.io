package app.printnest.print.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.printnest.core.model.ByteLink
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.Ieee1284DeviceId
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrinterEndpoint
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Finds and opens USB printers (interface class 7). */
class UsbPrinters(private val context: Context) {
    private val manager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val known = ConcurrentHashMap<String, Ieee1284DeviceId>()

    fun list(): List<UsbDevice> = manager?.deviceList?.values.orEmpty().filter { printerInterfaces(it).isNotEmpty() }

    fun find(endpoint: PrinterEndpoint): UsbDevice? =
        list().filter { it.vendorId == endpoint.usbVendorId && it.productId == endpoint.usbProductId }.let { found ->
            found.firstOrNull { endpoint.usbSerial.isNotBlank() && serial(it) == endpoint.usbSerial } ?: found.firstOrNull()
        }

    fun hasPermission(device: UsbDevice): Boolean = manager?.hasPermission(device) == true

    fun serial(device: UsbDevice): String = if (hasPermission(device)) device.serialNumber.orEmpty() else ""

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

    /** Reads the printer's identity. Null when the device has no permission or does not answer. */
    fun deviceId(device: UsbDevice): Ieee1284DeviceId? {
        // Reading it takes over the USB interface for a moment, so it is done once and never during a job.
        known[device.deviceName]?.let { return it }
        return readDeviceId(device)?.also { known[device.deviceName] = it }
    }

    private fun readDeviceId(device: UsbDevice): Ieee1284DeviceId? {
        val usb = manager ?: return null
        if (!usb.hasPermission(device)) return null
        val target = printerInterfaces(device).firstOrNull() ?: return null
        val connection = usb.openDevice(device) ?: return null
        try {
            if (!connection.claimInterface(target, true)) return null
            val buffer = ByteArray(ID_SIZE)
            val index = (target.id shl 8) or target.alternateSetting
            val read = connection.controlTransfer(REQUEST_TYPE_CLASS_IN, GET_DEVICE_ID, 0, index, buffer, buffer.size, CONTROL_TIMEOUT_MS)
            connection.releaseInterface(target)
            if (read <= 2) return null
            val length = ((buffer[0].toInt() and 0xFF) shl 8 or (buffer[1].toInt() and 0xFF)).coerceIn(2, read)
            return Ieee1284DeviceId.parse(String(buffer, 2, length - 2, Charsets.ISO_8859_1))
        } finally {
            connection.close()
        }
    }

    fun endpoint(device: UsbDevice): PrinterEndpoint {
        val ipp = printerInterfaces(device).any { it.interfaceProtocol == PROTOCOL_IPP_USB }
        return PrinterEndpoint(
            if (ipp) ConnectionType.USB_IPP else ConnectionType.USB, path = if (ipp) "ipp/print" else "",
            usbVendorId = device.vendorId, usbProductId = device.productId, usbSerial = serial(device),
        )
    }

    fun links(endpoint: PrinterEndpoint): LinkFactory = LinkFactory {
        val usb = manager ?: throw PrintException(PrintError.UsbUnplugged)
        val device = find(endpoint) ?: throw PrintException(PrintError.UsbUnplugged)
        if (!usb.hasPermission(device)) throw PrintException(PrintError.UsbPermissionDenied)
        val ipp = endpoint.type == ConnectionType.USB_IPP
        val target = printerInterfaces(device).firstOrNull { (it.interfaceProtocol == PROTOCOL_IPP_USB) == ipp && bulkOut(it) != null }
            ?: throw PrintException(PrintError.UsbUnplugged)
        val connection = usb.openDevice(device) ?: throw PrintException(PrintError.UsbUnplugged)
        if (!connection.claimInterface(target, true)) {
            connection.close()
            throw IOException("Another app is using the USB printer")
        }
        connection.setInterface(target)
        UsbLink(connection, target, checkNotNull(bulkOut(target)), bulkIn(target))
    }

    companion object {
        private const val ACTION = "app.printnest.USB_PERMISSION"
        private const val PROTOCOL_IPP_USB = 4
        private const val REQUEST_TYPE_CLASS_IN = 0xA1
        private const val GET_DEVICE_ID = 0
        private const val ID_SIZE = 1024
        private const val CONTROL_TIMEOUT_MS = 2_000

        fun printerInterfaces(device: UsbDevice): List<UsbInterface> =
            (0 until device.interfaceCount).map { device.getInterface(it) }.filter { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }

        private fun bulkOut(i: UsbInterface): UsbEndpoint? = bulk(i, UsbConstants.USB_DIR_OUT)
        private fun bulkIn(i: UsbInterface): UsbEndpoint? = bulk(i, UsbConstants.USB_DIR_IN)
        private fun bulk(i: UsbInterface, direction: Int): UsbEndpoint? =
            (0 until i.endpointCount).map { i.getEndpoint(it) }.firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == direction }
    }
}

private class UsbLink(
    private val connection: UsbDeviceConnection,
    private val target: UsbInterface,
    private val out: UsbEndpoint,
    private val back: UsbEndpoint?,
) : ByteLink {
    @Volatile private var closed = false

    override val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()))
        override fun write(b: ByteArray, off: Int, len: Int) {
            var at = off
            var stalls = 0
            while (at < off + len) {
                if (closed) throw IOException("The job was cancelled")
                val sent = connection.bulkTransfer(out, b, at, minOf(PACKET, off + len - at), WRITE_TIMEOUT_MS)
                if (sent < 0) {
                    // A printer that is out of paper or busy stops taking data for a while.
                    if (++stalls > MAX_STALLS) throw PrintException(PrintError.ConnectionLost)
                } else {
                    stalls = 0
                    at += sent
                }
            }
        }
    }

    override val input: InputStream = object : InputStream() {
        private val buffer = ByteArray(PACKET)
        private var at = 0
        private var end = 0

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (at == end) fill()
            val n = minOf(len, end - at)
            System.arraycopy(buffer, at, b, off, n)
            at += n
            return n
        }

        private fun fill() {
            val source = back ?: throw IOException("This USB printer cannot answer")
            val limit = System.currentTimeMillis() + READ_TIMEOUT_MS
            while (true) {
                if (closed) throw IOException("The job was cancelled")
                val read = connection.bulkTransfer(source, buffer, buffer.size, POLL_MS)
                if (read > 0) {
                    at = 0
                    end = read
                    return
                }
                if (System.currentTimeMillis() > limit) throw SocketTimeoutException("The USB printer did not answer")
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        connection.releaseInterface(target)
        connection.close()
    }

    private companion object {
        const val PACKET = 16 * 1024
        const val WRITE_TIMEOUT_MS = 10_000
        const val MAX_STALLS = 30
        const val READ_TIMEOUT_MS = 45_000L
        const val POLL_MS = 1_000
    }
}
