package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CancellationException

class ShieldTest {
    private fun outcome(error: Throwable): Throwable {
        try {
            shielded({ IOException("tamed", it) }) { throw error }
        } catch (expected: Throwable) {
            return expected
        }
    }

    @Test
    fun uncheckedErrorsBecomeExpectedOnes() {
        for (odd in listOf(IllegalArgumentException("a"), IllegalStateException("b"), IndexOutOfBoundsException("c"), ClassCastException("d"), NullPointerException("e"), SecurityException("f"))) {
            val seen = outcome(odd)
            assertEquals("tamed", seen.message)
            assertSame(odd, seen.cause)
        }
    }

    @Test
    fun cancellingAndExpectedErrorsPassThrough() {
        val cancelled = CancellationException("stop")
        assertSame(cancelled, outcome(cancelled))
        val known = PrintException(PrintError.PasswordNeeded)
        assertSame(known, outcome(known))
        val broken = IOException("disk")
        assertSame(broken, outcome(broken))
        assertEquals(7, shielded({ IOException(it) }) { 7 })
    }

    @Test
    fun aFullPhoneIsRecognised() {
        assertTrue(IOException("write failed: ENOSPC (No space left on device)").isStorageFull)
        assertTrue(IOException("outer", IOException("No space left on device")).isStorageFull)
        assertFalse(IOException("Connection reset").isStorageFull)
        assertEquals(PrintError.StorageFull, IOException("ENOSPC").asFileError())
        assertEquals("a full phone is no damaged file", PrintError.StorageFull, IOException("The PDF is damaged", IOException("write failed: ENOSPC")).asPdfError("Bill.pdf"))
        assertTrue(IOException("The PDF is damaged").asPdfError("Bill.pdf") is PrintError.CorruptFile)
        assertEquals("Connection reset", (IOException("Connection reset").asFileError() as PrintError.Unexpected).detail)
        val loop = IOException("a").also { a -> a.initCause(IOException("b", a)) }
        if (loop.isStorageFull) fail("a circle of causes has to end")
    }

    @Test
    fun whateverHappensHasAnExplanation() {
        assertEquals(PrintError.PasswordNeeded, PrintException(PrintError.PasswordNeeded).asPrintError())
        assertEquals(PrintError.StorageFull, IOException("write failed: ENOSPC").asPrintError())
        assertEquals(PrintError.NotEnoughMemory, OutOfMemoryError().asPrintError())
        assertEquals("odd", (IllegalStateException("odd").asPrintError() as PrintError.Unexpected).detail)
        for (e in listOf(NullPointerException(), IOException(), StackOverflowError())) assertTrue(e.toString(), e.asPrintError().let { it.title.isNotBlank() && it.message.isNotBlank() && it.nextStep.isNotBlank() })
    }
}
