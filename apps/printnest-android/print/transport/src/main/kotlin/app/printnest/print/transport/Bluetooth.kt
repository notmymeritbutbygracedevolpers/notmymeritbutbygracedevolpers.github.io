package app.printnest.print.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.printnest.core.model.ByteLink
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

object BluetoothAccess {
    /** Permissions to ask for before scanning or connecting. */
    val permissions: List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun canConnect(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(context, Manifest.permission.BLUETOOTH_CONNECT)

    fun canScan(context: Context): Boolean = permissions.all { granted(context, it) }

    fun adapter(context: Context): BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun requireAdapter(context: Context): BluetoothAdapter {
        if (!canConnect(context)) throw PrintException(PrintError.PermissionMissing("nearby devices"))
        val adapter = adapter(context) ?: throw PrintException(PrintError.BluetoothOff)
        if (!adapter.isEnabled) throw PrintException(PrintError.BluetoothOff)
        return adapter
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

/** Sends in small pieces with short rests, because receipt printers have very little memory and no way to say stop. */
internal class PacedOutputStream(private val out: OutputStream, private val chunk: Int = 512, private val restMs: Long = 9) : OutputStream() {
    private var total = 0L
    private val started = System.currentTimeMillis()

    override fun write(b: Int) = write(byteArrayOf(b.toByte()))

    override fun write(b: ByteArray, off: Int, len: Int) {
        var at = off
        var left = len
        while (left > 0) {
            val n = minOf(left, chunk)
            out.write(b, at, n)
            out.flush()
            Thread.sleep(restMs)
            at += n
            left -= n
            total += n
        }
    }

    override fun flush() = out.flush()

    /** Closing at once would throw away what the printer has not taken from the buffer yet. */
    fun drain() {
        flush()
        val expected = total * 1000 / SAFE_BYTES_PER_SECOND
        val spent = System.currentTimeMillis() - started
        Thread.sleep((expected - spent).coerceIn(MIN_DRAIN_MS, MAX_DRAIN_MS))
    }

    private companion object {
        const val SAFE_BYTES_PER_SECOND = 24_000
        const val MIN_DRAIN_MS = 400L
        const val MAX_DRAIN_MS = 8_000L
    }
}

/** Classic Bluetooth serial port. [BluetoothAccess.requireAdapter] checks the permission before any call here. */
@SuppressLint("MissingPermission")
class BluetoothLinkFactory(private val context: Context, private val address: String) : LinkFactory {
    override fun open(): ByteLink {
        val adapter = BluetoothAccess.requireAdapter(context)
        if (!BluetoothAdapter.checkBluetoothAddress(address)) throw IOException("The saved Bluetooth address is not valid")
        if (BluetoothAccess.canScan(context) && adapter.isDiscovering) adapter.cancelDiscovery()
        val device = adapter.getRemoteDevice(address)
        val socket = connect(device)
        return object : ByteLink {
            private val paced = PacedOutputStream(socket.outputStream)
            override val input: InputStream = socket.inputStream
            override val output: OutputStream = paced
            override fun finish() = paced.drain()
            override fun close() = socket.close()
        }
    }

    private fun connect(device: BluetoothDevice): BluetoothSocket {
        val secure = device.createRfcommSocketToServiceRecord(SPP)
        try {
            secure.connect()
            return secure
        } catch (first: IOException) {
            secure.close()
            // Many low-cost printers only accept the unauthenticated form.
            val open = device.createInsecureRfcommSocketToServiceRecord(SPP)
            try {
                open.connect()
                return open
            } catch (second: IOException) {
                open.close()
                second.addSuppressed(first)
                throw PrintException(PrintError.PrinterUnreachable(device.name ?: address), second)
            }
        }
    }

    companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

/** Bluetooth LE printers have no common standard, so this writes to the first suitable characteristic it finds. */
@SuppressLint("MissingPermission")
class BleLinkFactory(private val context: Context, private val address: String) : LinkFactory {
    override fun open(): ByteLink {
        val adapter = BluetoothAccess.requireAdapter(context)
        val events = ArrayBlockingQueue<Event>(EVENTS)
        val gatt = adapter.getRemoteDevice(address).connectGatt(context, false, Callback(events), BluetoothDevice.TRANSPORT_LE)
            ?: throw PrintException(PrintError.PrinterUnreachable(address))
        try {
            await(events, Step.CONNECTED)
            if (gatt.requestMtu(MTU)) poll(events, Step.MTU)
            if (!gatt.discoverServices()) throw IOException("The printer did not list its services")
            await(events, Step.SERVICES)
            val target = writable(gatt) ?: throw IOException("This Bluetooth LE device does not accept print data")
            return Link(gatt, target, events)
        } catch (e: IOException) {
            gatt.close()
            throw e
        }
    }

    private enum class Step { CONNECTED, MTU, SERVICES, WRITTEN, LOST }
    private class Event(val step: Step, val value: Int = 0)

    private class Callback(private val events: ArrayBlockingQueue<Event>) : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            events.offer(Event(if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) Step.CONNECTED else Step.LOST))
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            events.offer(Event(Step.MTU, mtu))
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            events.offer(Event(Step.SERVICES))
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            events.offer(Event(if (status == BluetoothGatt.GATT_SUCCESS) Step.WRITTEN else Step.LOST))
        }
    }

    private class Link(private val gatt: BluetoothGatt, private val target: BluetoothGattCharacteristic, private val events: ArrayBlockingQueue<Event>) : ByteLink {
        override val input: InputStream = object : InputStream() {
            override fun read(): Int = -1
        }
        override val output: OutputStream = object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()))
            override fun write(b: ByteArray, off: Int, len: Int) {
                var at = off
                while (at < off + len) {
                    val n = minOf(PAYLOAD, off + len - at)
                    send(b.copyOfRange(at, at + n))
                    at += n
                }
            }
        }

        private fun send(data: ByteArray) {
            val accepted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(target, data, target.writeType) == android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                legacyWrite(data)
            }
            if (!accepted) throw IOException("The printer did not accept the data")
            await(events, Step.WRITTEN)
        }

        @Suppress("DEPRECATION")
        private fun legacyWrite(data: ByteArray): Boolean {
            target.value = data
            return gatt.writeCharacteristic(target)
        }

        override fun close() {
            gatt.disconnect()
            gatt.close()
        }
    }

    private companion object {
        const val EVENTS = 64
        const val MTU = 247
        const val PAYLOAD = 180
        const val WAIT_S = 12L

        /** Service ids that receipt printer makers commonly use. */
        val PREFERRED = listOf("000018f0", "0000ff00", "0000ffe0", "49535343", "e7810a71", "0000ae30")

        fun poll(events: ArrayBlockingQueue<Event>, step: Step): Event? {
            val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_S)
            while (true) {
                val event = events.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS) ?: return null
                if (event.step == step) return event
                if (event.step == Step.LOST) throw PrintException(PrintError.ConnectionLost)
            }
        }

        fun await(events: ArrayBlockingQueue<Event>, step: Step): Event = poll(events, step) ?: throw PrintException(PrintError.Timeout)

        fun writable(gatt: BluetoothGatt): BluetoothGattCharacteristic? {
            val services = gatt.services.sortedBy { s -> PREFERRED.indexOfFirst { s.uuid.toString().startsWith(it) }.let { if (it < 0) PREFERRED.size else it } }
            for (service in services) {
                for (c in service.characteristics) {
                    val plain = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0
                    val quick = c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
                    if (!plain && !quick) continue
                    c.writeType = if (plain) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    return c
                }
            }
            return null
        }
    }
}
