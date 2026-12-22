package app.printnest.print.transport

import app.printnest.core.model.PrinterAlert
import org.junit.Assert.assertEquals
import org.junit.Test

class UsbStatusTest {
    @Test
    fun theAnswerOfThePrinterIsUnderstood() {
        assertEquals("ready", emptyList<PrinterAlert>(), UsbPrinters.alertsOf(0x18))
        assertEquals("no paper", listOf(PrinterAlert.PAPER_OUT), UsbPrinters.alertsOf(0x30))
        assertEquals("some error", listOf(PrinterAlert.OTHER), UsbPrinters.alertsOf(0x10))
        assertEquals("a printer that does not fill it in", emptyList<PrinterAlert>(), UsbPrinters.alertsOf(0))
    }

    @Test
    fun theIdentityIsReadWithBothWaysOfCounting() {
        val text = "MFG:EPSON;CMD:ESCPL2,BDC,D4,D4PX,ESCPR7;MDL:L3150 Series;CLS:PRINTER;"
        val length = text.length + 2
        for (head in listOf(byteArrayOf((length shr 8).toByte(), length.toByte()), byteArrayOf(length.toByte(), (length shr 8).toByte()))) {
            val answer = head + text.toByteArray() + ByteArray(50)
            assertEquals("EPSON L3150 Series", UsbPrinters.identity(answer, answer.size).makeAndModel)
        }
    }
}
