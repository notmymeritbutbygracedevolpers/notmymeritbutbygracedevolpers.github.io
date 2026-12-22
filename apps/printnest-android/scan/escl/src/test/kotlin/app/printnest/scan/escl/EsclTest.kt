package app.printnest.scan.escl

import app.printnest.core.model.LinkFactory
import app.printnest.core.model.StreamLink
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class EsclTest {
    private val xml = """<?xml version="1.0"?><scan:ScannerCapabilities xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03" xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">
        <pwg:Version>2.63</pwg:Version><pwg:MakeAndModel>Example MFP</pwg:MakeAndModel>
        <scan:Platen><scan:PlatenInputCaps><scan:MaxWidth>2550</scan:MaxWidth><scan:MaxHeight>3508</scan:MaxHeight><scan:SettingProfiles><scan:SettingProfile>
        <scan:ColorModes><scan:ColorMode>RGB24</scan:ColorMode><scan:ColorMode>Grayscale8</scan:ColorMode></scan:ColorModes>
        <scan:SupportedResolutions><scan:DiscreteResolutions><scan:DiscreteResolution><scan:XResolution>300</scan:XResolution><scan:YResolution>300</scan:YResolution></scan:DiscreteResolution>
        <scan:DiscreteResolution><scan:XResolution>600</scan:XResolution><scan:YResolution>600</scan:YResolution></scan:DiscreteResolution></scan:DiscreteResolutions></scan:SupportedResolutions>
        </scan:SettingProfile></scan:SettingProfiles></scan:PlatenInputCaps></scan:Platen></scan:ScannerCapabilities>"""

    private class Scanner(vararg val answers: String) : LinkFactory {
        val sent = ArrayList<ByteArrayOutputStream>()
        override fun open() = StreamLink(ByteArrayInputStream(answers[sent.size].toByteArray(Charsets.ISO_8859_1)), ByteArrayOutputStream().also { sent += it })
    }

    @Test
    fun readsCapabilities() {
        val caps = EsclClient.parseCapabilities(xml.toByteArray())
        assertEquals("Example MFP", caps.makeAndModel)
        assertEquals(setOf(ScanSource.GLASS), caps.sources.keys)
        assertEquals(listOf(300, 600), caps.sources.getValue(ScanSource.GLASS).resolutions)
        assertEquals(listOf(ScanColor.COLOR, ScanColor.GREY), caps.sources.getValue(ScanSource.GLASS).colors)
    }

    @Test
    fun senselessSizesAreIgnored() {
        for (odd in listOf("0", "-5", "99999999999")) {
            val caps = EsclClient.parseCapabilities(xml.replace("2550", odd).toByteArray())
            val settings = EsclClient.settingsXml(caps, ScanRequest(ScanSource.GLASS, ScanColor.COLOR, 300, 210f, 297f))
            assertTrue(odd, settings.contains("<pwg:Width>2480</pwg:Width>"))
        }
    }

    @Test
    fun wholeScanConversation() {
        val scanner = Scanner(
            "HTTP/1.1 201 Created\r\nLocation: http://wrong-name.local/eSCL/ScanJobs/42\r\nContent-Length: 0\r\n\r\n",
            "HTTP/1.1 503 Busy\r\nContent-Length: 0\r\n\r\n",
            "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nJPEG",
            "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n",
        )
        val client = EsclClient(scanner, "scanner")
        val job = client.start(EsclClient.parseCapabilities(xml.toByteArray()), ScanRequest(ScanSource.GLASS, ScanColor.COLOR, 300, 210f, 500f))
        assertEquals("eSCL/ScanJobs/42", job)
        assertTrue("height is limited to the glass", scanner.sent[0].toString().contains("<pwg:Height>3508</pwg:Height>"))
        val page = ByteArrayOutputStream()
        assertEquals(EsclClient.PageResult.WAIT, client.nextPage(job, page))
        assertEquals(EsclClient.PageResult.PAGE, client.nextPage(job, page))
        assertArrayEquals("JPEG".toByteArray(), page.toByteArray())
        assertEquals(EsclClient.PageResult.DONE, client.nextPage(job, page))
        assertTrue(scanner.sent[2].toString().startsWith("GET /eSCL/ScanJobs/42/NextDocument HTTP/1.1"))
    }

    @Test
    fun badAnswersAreReported() {
        for (bad in listOf("", "<a", "<a/>", "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>")) {
            try {
                EsclClient.parseCapabilities(bad.toByteArray())
                fail(bad)
            } catch (expected: EsclException) {
                assertTrue(expected.message!!.isNotBlank())
            }
        }
    }
}
