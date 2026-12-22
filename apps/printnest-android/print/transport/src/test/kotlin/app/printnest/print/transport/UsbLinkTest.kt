package app.printnest.print.transport

import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.random.Random

/** Behaves like a printer behind Android's USB driver: it takes blocks in order, and it can pause, answer and disappear. */
private class PretendPrinter(private val pauseEvery: Int = 0, private val unplugAfter: Int = Int.MAX_VALUE, private val swallow: Int = -1, answer: ByteArray = ByteArray(0)) : UsbPort {
    val paper = ByteArrayOutputStream()
    var most = 0
    var cleanEnd: Boolean? = null
    @Volatile var outOfPaper = false
    @Volatile override var attached = true
    private val queued = ArrayDeque<ByteArray>()
    private val answers = answer.toList().chunked(5).map { it.toByteArray() }.toCollection(ArrayDeque())
    private var asked = 0
    private var blocks = 0

    override fun queue(block: ByteArray, length: Int) {
        check(length in 1..UsbLink.BLOCK)
        queued.addLast(block.copyOf(length))
        most = maxOf(most, queued.size)
    }

    override fun finished(timeoutMs: Long): Int? {
        asked++
        if (outOfPaper) { Thread.sleep(2); return null }
        if (pauseEvery > 0 && asked % pauseEvery == 0) return null
        if (blocks >= unplugAfter) { attached = false; return null }
        val next = queued.removeFirst()
        blocks++
        val taken = if (blocks == swallow) next.size / 2 else next.size
        paper.write(next, 0, taken)
        return taken
    }

    override fun receive(buffer: ByteArray, timeoutMs: Long): Int = answers.removeFirstOrNull()?.let { it.copyInto(buffer); it.size } ?: 0
    override fun close(clean: Boolean) { cleanEnd = clean }
}

class UsbLinkTest {
    private val job = Random(1).nextBytes(500_001)

    @Test fun everyByteArrivesOnceAndInOrder() {
        for (pause in listOf(0, 2, 3)) {
            val printer = PretendPrinter(pauseEvery = pause)
            UsbLink(printer).use { link ->
                var at = 0
                val random = Random(pause)
                while (at < job.size) {
                    val n = minOf(random.nextInt(1, 40_000), job.size - at)
                    link.output.write(job, at, n)
                    at += n
                }
                link.finish()
            }
            assertArrayEquals("pauses must not lose or repeat data", job, printer.paper.toByteArray())
            assertEquals("the printer always has the next block at hand", UsbLink.IN_FLIGHT, printer.most)
            assertEquals(true, printer.cleanEnd)
        }
    }

    /** The first version gave a block up after ten seconds and sent it again, which ruined the page. */
    @Test fun waitsForAsLongAsThePrinterNeeds() {
        val printer = PretendPrinter().apply { outOfPaper = true }
        val done = AtomicReference<String>("waiting")
        val worker = thread {
            UsbLink(printer).use { it.output.write(job); it.finish() }
            done.set("done")
        }
        Thread.sleep(300)
        assertEquals("waiting", done.get())
        printer.outOfPaper = false
        worker.join(5_000)
        assertEquals("done", done.get())
        assertArrayEquals(job, printer.paper.toByteArray())
    }

    @Test fun saysWhenTheCableIsPulledOut() {
        val printer = PretendPrinter(unplugAfter = 4)
        val link = UsbLink(printer)
        val e = assertThrows(PrintException::class.java) { link.output.write(job); link.finish() }
        assertEquals(PrintError.UsbUnplugged, e.error)
        link.close()
        assertEquals(false, printer.cleanEnd)
    }

    @Test fun halfABlockIsAnError() {
        val link = UsbLink(PretendPrinter(swallow = 3))
        val e = assertThrows(PrintException::class.java) { link.output.write(job); link.finish() }
        assertEquals(PrintError.ConnectionLost, e.error)
    }

    @Test fun cancellingEndsAWaitAtOnce() {
        val printer = PretendPrinter().apply { outOfPaper = true }
        val link = UsbLink(printer)
        val error = AtomicReference<Throwable>()
        val worker = thread { error.set(runCatching { link.output.write(job); link.finish() }.exceptionOrNull()) }
        Thread.sleep(100)
        link.close()
        worker.join(3_000)
        assertFalse(worker.isAlive)
        assertTrue(error.get() is IOException)
        assertEquals("a job that was cut off has to be cleared at the printer", false, printer.cleanEnd)
    }

    @Test fun readsAnswers() {
        val answer = "HTTP/1.1 200 OK\r\n\r\n".toByteArray()
        UsbLink(PretendPrinter(answer = answer)).use { link ->
            val got = ByteArray(answer.size)
            var at = 0
            while (at < got.size) at += link.input.read(got, at, got.size - at)
            assertArrayEquals(answer, got)
        }
    }
}
