package app.printnest.print.discovery

import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.PageLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TxtRecordsTest {
    private val txt = mapOf(
        "rp" to "ipp/print", "ty" to "Example Jet 500", "pdl" to "application/pdf,image/urf,application/vnd.hp-PCL", "Color" to "T", "Duplex" to "F",
        "UUID" to "abc-1", "note" to "Library",
    )

    @Test
    fun readsAnIppRecord() {
        val p = TxtRecords.toPrinter("_ipp._tcp.", "Example [AA]", "192.168.1.7", 631, txt)!!
        assertEquals("Example [AA]", p.name)
        assertEquals("ipp/print", p.best.path)
        assertEquals(true, p.color)
        assertEquals(false, p.duplex)
        assertEquals("Library", p.location)
        assertEquals(PageLanguage.PCL, p.language)
    }

    @Test
    fun joinsPrinterAndScannerRecords() {
        val printer = TxtRecords.toPrinter("_ipps._tcp", "Example", "192.168.1.7", 443, txt)!!
        val scanner = TxtRecords.toPrinter("_uscan._tcp", "Example", "192.168.1.7", 80, mapOf("rs" to "eSCL", "UUID" to "abc-1"))!!
        val merged = DiscoveredPrinter.merge(listOf(printer, scanner)).single()
        assertEquals("http://192.168.1.7:80/eSCL", merged.scannerUrl)
        assertEquals(ConnectionType.IPPS, merged.best.type)
    }

    @Test
    fun switchedOffServicesAreIgnored() {
        assertNull(TxtRecords.toPrinter("_printer._tcp", "X", "h", 0, emptyMap()))
        assertNull(TxtRecords.toPrinter("_http._tcp", "X", "h", 80, emptyMap()))
    }
}
