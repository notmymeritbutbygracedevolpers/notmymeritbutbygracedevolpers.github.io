package app.printnest.print.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

sealed interface SnmpValue {
    data class Number(val value: Long) : SnmpValue
    data class Text(val bytes: List<Byte>) : SnmpValue {
        val string: String get() = String(bytes.toByteArray(), Charsets.UTF_8).trimEnd('\u0000').trim()
    }
    data class ObjectId(val value: String) : SnmpValue
    data object None : SnmpValue
}

/** Read-only SNMP v1, used to ask network printers what they are without printing anything. */
class SnmpClient(private val host: String, private val port: Int = 161, private val timeoutMs: Int = 1_200, private val community: String = "public") {

    /** Null when the printer does not answer or has no such value. */
    fun get(oid: String): SnmpValue? = request(GET, oid)?.second?.takeIf { it != SnmpValue.None }

    /** Values below [oid], in order. */
    fun walk(oid: String, limit: Int = 24): List<SnmpValue> {
        val out = ArrayList<SnmpValue>()
        var at = oid
        while (out.size < limit) {
            val (next, value) = request(GET_NEXT, at) ?: break
            if (!next.startsWith("$oid.") || next == at) break
            out += value
            at = next
        }
        return out
    }

    private fun request(type: Int, oid: String): Pair<String, SnmpValue>? {
        val id = ids.incrementAndGet()
        val packet = encodeRequest(type, id, oid, community)
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val address = InetAddress.getByName(host.trim('[', ']'))
            repeat(ATTEMPTS) {
                socket.send(DatagramPacket(packet, packet.size, address, port))
                val buffer = ByteArray(MAX_PACKET)
                val answer = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(answer)
                    val decoded = decodeResponse(buffer.copyOf(answer.length))
                    if (decoded.id == id) return if (decoded.error == 0) decoded.oid to decoded.value else null
                } catch (_: SocketTimeoutException) {
                    // SNMP runs over UDP, where a lost packet is normal. The loop asks once more.
                }
            }
        }
        return null
    }

    class Response(val id: Int, val error: Int, val oid: String, val value: SnmpValue)

    companion object {
        const val GET = 0xA0
        const val GET_NEXT = 0xA1
        const val RESPONSE = 0xA2
        private const val ATTEMPTS = 2
        private const val MAX_PACKET = 4096
        private val ids = AtomicInteger(1)

        const val SYS_DESCRIPTION = "1.3.6.1.2.1.1.1.0"
        const val DEVICE_DESCRIPTION = "1.3.6.1.2.1.25.3.2.1.3.1"
        const val DEVICE_ID = "1.3.6.1.4.1.2699.1.2.1.2.1.1.3.1"
        const val PRINTER_STATUS = "1.3.6.1.2.1.25.3.5.1.1.1"
        const val ERROR_STATE = "1.3.6.1.2.1.25.3.5.1.2.1"
        const val INTERPRETERS = "1.3.6.1.2.1.43.15.1.1.5.1"
        const val SUPPLY_NAMES = "1.3.6.1.2.1.43.11.1.1.6.1"
        const val SUPPLY_MAX = "1.3.6.1.2.1.43.11.1.1.8.1"
        const val SUPPLY_LEVEL = "1.3.6.1.2.1.43.11.1.1.9.1"

        fun encodeRequest(type: Int, id: Int, oid: String, community: String): ByteArray {
            val binding = tlv(0x30, tlv(0x06, encodeOid(oid)) + byteArrayOf(5, 0))
            val pdu = tlv(type, integer(id) + integer(0) + integer(0) + tlv(0x30, binding))
            return tlv(0x30, integer(0) + tlv(0x04, community.toByteArray(Charsets.US_ASCII)) + pdu)
        }

        private fun integer(value: Int): ByteArray {
            var bytes = byteArrayOf((value shr 24).toByte(), (value shr 16).toByte(), (value shr 8).toByte(), value.toByte())
            while (bytes.size > 1 && bytes[0].toInt() == 0 && bytes[1] >= 0) bytes = bytes.copyOfRange(1, bytes.size)
            return tlv(0x02, bytes)
        }

        internal fun tlv(tag: Int, value: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            when {
                value.size < 0x80 -> out.write(value.size)
                value.size < 0x100 -> { out.write(0x81); out.write(value.size) }
                else -> { out.write(0x82); out.write(value.size shr 8); out.write(value.size and 0xFF) }
            }
            out.write(value)
            return out.toByteArray()
        }

        internal fun encodeOid(oid: String): ByteArray {
            val parts = oid.split('.').map { it.toLong() }
            val out = ByteArrayOutputStream()
            out.write((parts[0] * 40 + parts[1]).toInt())
            for (part in parts.drop(2)) {
                var shift = 28
                while (shift > 0 && part shr shift == 0L) shift -= 7
                while (shift > 0) {
                    out.write(((part shr shift) and 0x7F).toInt() or 0x80)
                    shift -= 7
                }
                out.write((part and 0x7F).toInt())
            }
            return out.toByteArray()
        }

        fun decodeResponse(packet: ByteArray): Response {
            val message = Reader(packet).enter(0x30)
            message.next()
            message.next()
            val pdu = message.enter(RESPONSE)
            val id = pdu.number().toInt()
            val error = pdu.number().toInt()
            pdu.number()
            val binding = pdu.enter(0x30).enter(0x30)
            val oid = decodeOid(binding.next().second)
            val (tag, raw) = binding.next()
            return Response(id, error, oid, value(tag, raw))
        }

        private fun value(tag: Int, raw: ByteArray): SnmpValue = when (tag) {
            0x02, 0x41, 0x42, 0x43 -> SnmpValue.Number(number(raw))
            0x04 -> SnmpValue.Text(raw.toList())
            0x06 -> SnmpValue.ObjectId(decodeOid(raw))
            else -> SnmpValue.None
        }

        private fun number(raw: ByteArray): Long {
            var v = if (raw.isNotEmpty() && raw[0] < 0) -1L else 0L
            for (b in raw) v = (v shl 8) or (b.toLong() and 0xFF)
            return v
        }

        private fun decodeOid(raw: ByteArray): String {
            if (raw.isEmpty()) return ""
            val first = raw[0].toInt() and 0xFF
            val parts = arrayListOf((first / 40).toLong(), (first % 40).toLong())
            var v = 0L
            for (b in raw.drop(1)) {
                v = (v shl 7) or (b.toLong() and 0x7F)
                if (b >= 0) { parts += v; v = 0 }
            }
            return parts.joinToString(".")
        }

        private class Reader(private val data: ByteArray) {
            private var at = 0

            private fun byte(): Int {
                if (at >= data.size) throw IOException("The SNMP answer is damaged")
                return data[at++].toInt() and 0xFF
            }

            fun next(): Pair<Int, ByteArray> {
                val tag = byte()
                var length = byte()
                if (length >= 0x80) {
                    val count = length and 0x7F
                    if (count !in 1..2) throw IOException("The SNMP answer is damaged")
                    length = 0
                    repeat(count) { length = (length shl 8) or byte() }
                }
                if (at + length > data.size) throw IOException("The SNMP answer is damaged")
                return tag to data.copyOfRange(at, at + length).also { at += length }
            }

            fun enter(tag: Int): Reader {
                val (actual, value) = next()
                if (actual != tag) throw IOException("The SNMP answer is damaged")
                return Reader(value)
            }

            fun number(): Long = number(next().second)
        }
    }
}
