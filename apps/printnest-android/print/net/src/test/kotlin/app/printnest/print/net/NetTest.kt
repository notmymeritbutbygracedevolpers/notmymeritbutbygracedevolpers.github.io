package app.printnest.print.net

import app.printnest.core.model.ConnectionType
import app.printnest.core.model.LanguageGuess
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrinterAlert
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.PrinterState
import app.printnest.print.ipp.IppAttribute
import app.printnest.print.ipp.IppEncoder
import app.printnest.print.ipp.IppGroup
import app.printnest.print.ipp.IppMessage
import app.printnest.print.ipp.IppTag
import app.printnest.print.ipp.IppValue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/** One text line without its line end. */
private fun InputStream.readUntilNewline(): String = buildString {
    while (true) {
        val c = read()
        if (c < 0 || c == 10) break
        if (c != 13) append(c.toChar())
    }
}

private val LOCAL: InetAddress = InetAddress.getByName("127.0.0.1")

/** A tiny server that hands every connection to [serve]. */
private class Server(private val serve: (Socket) -> Unit) : Closeable {
    private val socket = ServerSocket(0, 50, LOCAL)
    val port: Int = socket.localPort
    val failures = CopyOnWriteArrayList<Throwable>()

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    thread(isDaemon = true) { client.use(::handle) }
                } catch (_: IOException) {
                    return@thread
                }
            }
        }
    }

    private fun handle(client: Socket) {
        try {
            serve(client)
        } catch (e: IOException) {
            failures += e
        }
    }

    override fun close() = socket.close()
}

private class SnmpAgent(private val values: Map<String, ByteArray>) : Closeable {
    private val socket = DatagramSocket(0, LOCAL)
    val port: Int = socket.localPort

    init {
        thread(isDaemon = true) {
            val buffer = ByteArray(2000)
            while (!socket.isClosed) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val answer = answer(buffer.copyOf(packet.length))
                    socket.send(DatagramPacket(answer, answer.size, packet.socketAddress))
                } catch (_: IOException) {
                    return@thread
                }
            }
        }
    }

    /** Requests are small, so every length is one byte and the fields sit at known places. */
    private fun answer(request: ByteArray): ByteArray {
        val community = 5
        val pdu = community + 2 + request[community + 1]
        val next = request[pdu].toInt() and 0xFF == SnmpClient.GET_NEXT
        val idLength = request[pdu + 3].toInt()
        val id = request.copyOfRange(pdu + 2, pdu + 4 + idLength)
        val oidAt = request.size - 2 - request.indices.first { at -> at > pdu && request[at].toInt() == 6 && at + 2 + request[at + 1] == request.size - 2 }.let { request.size - 2 - it - 2 }
        val oid = request.copyOfRange(oidAt, request.size - 2)
        val keys = values.keys.sortedWith { a, b -> compare(a, b) }
        val asked = keys.firstOrNull { SnmpClient.encodeOid(it).contentEquals(oid) }
        val name = if (!next) asked else keys.firstOrNull { it.startsWith(prefixes.getValue(oid.toList())) && (asked == null || compare(it, asked) > 0) }
        val error = if (name == null) 2 else 0
        val binding = SnmpClient.tlv(0x30, SnmpClient.tlv(6, name?.let { SnmpClient.encodeOid(it) } ?: oid) + (values[name] ?: byteArrayOf(5, 0)))
        val body = SnmpClient.tlv(SnmpClient.RESPONSE, id + byteArrayOf(2, 1, error.toByte(), 2, 1, 0) + SnmpClient.tlv(0x30, binding))
        return SnmpClient.tlv(0x30, byteArrayOf(2, 1, 0) + SnmpClient.tlv(4, "public".toByteArray()) + body)
    }

    private val prefixes = values.keys.flatMap { k ->
        val parent = k.substringBeforeLast('.')
        listOf(k to parent, parent to parent)
    }.associate { (from, to) -> SnmpClient.encodeOid(from).toList() to "$to." }.withDefault { "none" }

    private fun compare(a: String, b: String): Int {
        val x = a.split('.').map { it.toInt() }
        val y = b.split('.').map { it.toInt() }
        for (i in 0 until minOf(x.size, y.size)) if (x[i] != y[i]) return x[i] - y[i]
        return x.size - y.size
    }

    override fun close() = socket.close()
}

class NetTest {
    private val open = ArrayList<Closeable>()
    private fun <T : Closeable> T.kept(): T = also { open += it }

    @After
    fun tearDown() = open.forEach { it.close() }

    @Test
    fun lpdSendsControlAndDataFiles() {
        val received = ByteArrayOutputStream()
        val lines = CopyOnWriteArrayList<String>()
        val server = Server { s ->
            val input = s.getInputStream()
            fun line() = input.readUntilNewline()
            fun ack() = s.getOutputStream().write(0)
            repeat(3) { step ->
                val l = line()
                lines += l
                ack()
                if (step > 0) {
                    val size = l.drop(1).substringBefore(' ').toInt()
                    val body = input.readNBytes(size)
                    check(input.read() == 0)
                    if (step == 2) received.write(body) else lines += String(body)
                    ack()
                }
            }
        }.kept()
        val data = File.createTempFile("lpd", ".bin").apply { writeBytes(ByteArray(70_000) { (it * 7).toByte() }); deleteOnExit() }
        LpdClient(TcpLinkFactory("127.0.0.1", server.port), "raw").print("Test \u0BA4 job", data)
        assertEquals("\u0002raw", lines[0])
        assertTrue(lines[2].contains("JTest  job\n") && lines[2].contains("ldfA001printnest\n"))
        assertArrayEquals(data.readBytes(), received.toByteArray())
    }

    @Test
    fun lpdRefusalIsReported() {
        val server = Server { s -> s.getInputStream().read(ByteArray(10)); s.getOutputStream().write(1) }.kept()
        try {
            LpdClient(TcpLinkFactory("127.0.0.1", server.port), "nope").print("x", File.createTempFile("lpd", ".bin"))
            fail()
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("nope"))
        }
    }

    @Test
    fun snmpIdentifiesAPrinter() {
        fun text(s: String) = SnmpClient.tlv(4, s.toByteArray())
        fun number(n: Int) = SnmpClient.tlv(2, byteArrayOf((n shr 8).toByte(), n.toByte()))
        val agent = SnmpAgent(
            mapOf(
                SnmpClient.DEVICE_ID to text("MFG:Brother;CMD:PJL,PCL,PCLXL;MDL:HL-L2350DW;"), SnmpClient.PRINTER_STATUS to number(3),
                SnmpClient.ERROR_STATE to SnmpClient.tlv(4, byteArrayOf(0x48)),
                "${SnmpClient.SUPPLY_NAMES}.1" to text("Black Toner"), "${SnmpClient.SUPPLY_NAMES}.2" to text("Drum"),
                "${SnmpClient.SUPPLY_MAX}.1" to number(1000), "${SnmpClient.SUPPLY_MAX}.2" to number(12000),
                "${SnmpClient.SUPPLY_LEVEL}.1" to number(250), "${SnmpClient.SUPPLY_LEVEL}.2" to SnmpClient.tlv(2, byteArrayOf(-2)),
            ),
        ).kept()
        val found = NetworkIdentifier.identify(SnmpClient("127.0.0.1", agent.port))!!
        assertEquals("Brother HL-L2350DW", found.makeAndModel)
        assertEquals(LanguageGuess.Known(PageLanguage.PCL), found.language)
        assertEquals(false, found.color)
        assertEquals(listOf(25, null), found.supplies.map { it.percent })
        assertEquals(PrinterState.READY, found.status.state)
        assertEquals(listOf(PrinterAlert.PAPER_OUT, PrinterAlert.DOOR_OPEN), found.status.alerts)
    }

    @Test
    fun snmpSilenceAndDamageAreSafe() {
        val quiet = DatagramSocket(0, LOCAL).kept()
        assertNull(NetworkIdentifier.identify(SnmpClient("127.0.0.1", quiet.localPort, timeoutMs = 50)))
        val good = SnmpClient.encodeRequest(SnmpClient.GET, 77, SnmpClient.SYS_DESCRIPTION, "public")
        for (cut in 0..good.size) {
            try {
                SnmpClient.decodeResponse(good.copyOf(cut))
                fail("a request is not a response")
            } catch (expected: IOException) {
                assertTrue(expected.message!!.contains("damaged"))
            }
        }
    }

    @Test
    fun cancellingClosesOpenLinks() {
        val server = Server { it.getInputStream().read() }.kept()
        val registry = LinkRegistry()
        val link = registry.track(TcpLinkFactory("127.0.0.1", server.port)).open()
        thread { Thread.sleep(100); registry.close() }
        try {
            check(link.input.read() < 0)
        } catch (expected: IOException) {
            assertTrue(true)
        }
        try {
            registry.track(TcpLinkFactory("127.0.0.1", server.port)).open()
            fail()
        } catch (expected: IOException) {
            assertTrue(expected.message!!.contains("cancelled"))
        }
    }

    private fun ippServer(vararg formats: String) = Server { s ->
        val input = s.getInputStream()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
        while (true) {
            val size = input.readUntilNewline().toInt(16)
            input.readNBytes(size + 2)
            if (size == 0) break
        }
        val ok = head.startsWith("POST /ipp/print ")
        val body = if (!ok) ByteArray(0) else IppEncoder.encode(
            IppMessage(0, 1, listOf(IppGroup(IppTag.PRINTER, listOf(
                IppAttribute("printer-make-and-model", IppValue.TextValue("Virtual One", IppTag.TEXT)),
                IppAttribute("document-format-supported", formats.map { IppValue.TextValue(it, IppTag.MIME_TYPE) }),
            )))),
        )
        s.getOutputStream().write("HTTP/1.1 ${if (ok) "200 OK" else "404 No"}\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body)
    }.kept()

    @Test
    fun scanFindsAnIppPrinter() = runBlocking {
        val server = ippServer("application/pdf")
        val closed = ServerSocket(0).use { it.localPort }
        val scan = NetworkScan(ports = NetworkScan.Ports(ipp = server.port, raw = closed, lpd = closed))
        val events = scan.scan(listOf("127.0.0.1")).toList()
        val found = events.filterIsInstance<ScanEvent.Found>().single().printer
        assertEquals("Virtual One", found.name)
        assertEquals("ipp/print", found.best.path)
        assertEquals(ScanEvent.Progress(1, 1), events.last())
    }

    @Test
    fun neighboursStayOnTheNetwork() {
        val list = NetworkScan.neighbours("192.168.1.20")
        assertEquals(253, list.size)
        assertEquals(setOf("192.168.1.19", "192.168.1.21"), list.take(2).toSet())
        assertTrue(NetworkScan.neighbours("fe80::1").isEmpty())
    }

    @Test
    fun connectionCheckStopsAtTheFailingStep() = runBlocking {
        val good = ippServer("image/urf", "image/pwg-raster")
        fun ends(host: String, port: Int) = runBlocking {
            ConnectionCheck(PrinterEndpoint(ConnectionType.IPP, host, port, "ipp/print"), null).run().toList().filter { it.outcome != CheckOutcome.RUNNING }
        }
        val passed = ends("127.0.0.1", good.port)
        assertEquals(List(4) { CheckOutcome.PASS }, passed.map { it.outcome })
        assertTrue(passed.last().detail.contains("PWG Raster"))
        val closed = ServerSocket(0).use { it.localPort }
        assertEquals(listOf(CheckOutcome.PASS, CheckOutcome.FAIL, CheckOutcome.SKIPPED, CheckOutcome.SKIPPED), ends("127.0.0.1", closed).map { it.outcome })
        val odd = ippServer("application/x-private")
        assertEquals(CheckOutcome.FAIL, ends("127.0.0.1", odd.port).last().outcome)
    }

    private fun tlsServer(name: String): ServerSocket {
        val store = File.createTempFile(name, ".p12").apply { delete(); deleteOnExit() }
        val tool = File(System.getProperty("java.home"), "bin/keytool").path
        val made = ProcessBuilder(
            tool, "-genkeypair", "-alias", "p", "-keyalg", "RSA", "-dname", "CN=$name", "-storetype", "PKCS12",
            "-keystore", store.path, "-storepass", "changeit", "-validity", "30",
        ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor()
        check(made == 0)
        val keys = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, "changeit".toCharArray()) } }
        val manager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, "changeit".toCharArray()) }
        val context = SSLContext.getInstance("TLS").apply { init(manager.keyManagers, null, null) }
        val socket = context.serverSocketFactory.createServerSocket(0, 5, LOCAL)
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { it.getOutputStream().write(65) }
                } catch (_: IOException) {
                    // A refused certificate ends the handshake, which is what the test is about.
                }
            }
        }
        return socket.kept()
    }

    @Test
    fun firstCertificateIsSavedAndAnyOtherIsRefused() {
        val printer = tlsServer("printer")
        var saved: String? = null
        TlsLinkFactory("127.0.0.1", printer.localPort, null) { saved = it }.open().use { assertEquals(65, it.input.read()) }
        assertTrue(saved!!.matches(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")))
        TlsLinkFactory("127.0.0.1", printer.localPort, saved) { fail("already saved") }.open().use { assertEquals(65, it.input.read()) }
        val other = tlsServer("impostor")
        try {
            TlsLinkFactory("127.0.0.1", other.localPort, saved) { fail("must not be saved") }.open()
            fail("a different certificate was accepted")
        } catch (expected: CertificateChangedException) {
            assertEquals(saved, expected.expected)
        }
    }

    @Test
    fun failuresBecomePlainMessages() {
        val closed = ServerSocket(0).use { it.localPort }
        val refused = try { TcpLinkFactory("127.0.0.1", closed).open(); null } catch (e: IOException) { e }
        assertTrue(ErrorMapper.map(refused!!, "x") is PrintError.ConnectionRefused)
        val silent = Server { Thread.sleep(3_000) }.kept()
        val timeout = try { TcpLinkFactory("127.0.0.1", silent.port, readTimeoutMs = 80).open().use { it.input.read() }; null } catch (e: IOException) { e }
        assertEquals(PrintError.Timeout, ErrorMapper.map(timeout!!, "x"))
        assertTrue(ErrorMapper.map(java.net.UnknownHostException("a"), "x") is PrintError.PrinterUnreachable)
        assertEquals(PrintError.CertificateChanged, ErrorMapper.map(CertificateChangedException("a", "b"), "x"))
    }
}
