package app.printnest.scan.epson

import app.printnest.core.model.PrintException
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream

/** What the scanner says about itself. Lengths are in hundredths of an inch. */
data class ScannerDetails(val model: String, val width: Int, val height: Int, val resolutions: List<Int>, val color: Boolean, val feeder: Boolean) {
    val widthMm: Float get() = width * MM_PER_UNIT
    val heightMm: Float get() = height * MM_PER_UNIT

    /** The sharpest setting that is not finer than [wanted], or the coarsest one there is. */
    fun nearest(wanted: Int): Int = resolutions.filter { it <= wanted }.maxOrNull() ?: resolutions.min()

    private companion object {
        const val MM_PER_UNIT = 0.254f
    }
}

/** [DOCUMENT] makes paper white and letters black, [NATURAL] keeps every shade as the scanner sees it. */
enum class ScanTone { NATURAL, DOCUMENT }

/** The part of the glass to scan, from its top left corner. */
data class ScanArea(val leftMm: Float, val topMm: Float, val widthMm: Float, val heightMm: Float)

data class EpsonScanJob(val dpi: Int, val color: Boolean, val area: ScanArea, val tone: ScanTone = ScanTone.NATURAL, val quality: Int = 95)

/**
 * Scans with an Epson all-in-one in its own language. This is the way for models such as the L3150, which know no
 * driverless scanning. [pause] waits while the scanner is busy or warming up.
 */
class EpsonScanner(private val wire: ScanWire, private val pause: (Long) -> Unit = Thread::sleep) : Closeable {
    private var reserved = false
    private var sending = false

    /** Reserves the scanner and asks what it can do. */
    fun open(): ScannerDetails {
        wire.freshen()
        reserve()
        val told = ask("INFO")
        val able = ask("CAPA")
        val area = told.firstOrNull { it.name == "FB " && it.starts("AREA") }?.numbers(4)?.takeIf { it.size >= 2 && it.min() >= SMALLEST_GLASS }
        val formats = able.filter { it.name == "FMT" }.joinToString("") { it.text }
        if (formats.isNotEmpty() && "JPG" !in formats) throw EpsonScanException(EpsonScanException.Kind.OLD)
        val colors = able.filter { it.name == "COL" }.joinToString("") { it.text }
        return ScannerDetails(
            told.firstOrNull { it.name == "PRD" }?.words().orEmpty(), area?.get(0) ?: A4_WIDTH, area?.get(1) ?: A4_HEIGHT,
            resolutions(able), colors.isEmpty() || "C024" in colors, told.any { it.name == "ADF" },
        )
    }

    private fun reserve() {
        repeat(TRIES) { attempt ->
            wire.send(ENTER, 1)
            when (wire.receive(1)[0]) {
                NetworkWire.ACK -> {
                    reserved = true
                    return
                }
                REFUSAL -> pause(BUSY_MS)
                // The scanner is still in the conversation of an earlier visit, so that one is ended first.
                else -> if (attempt < 2) endOldVisit() else throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
            }
        }
        throw EpsonScanException(EpsonScanException.Kind.BUSY)
    }

    private fun endOldVisit() {
        wire.freshen()
        wire.send(Esci2.command("FIN ", 0), Esci2.BLOCK)
        wire.receive(1)
        wire.freshen()
    }

    private fun resolutions(able: List<Fact>): List<Int> {
        val out = sortedSetOf<Int>()
        for (fact in able.filter { it.name == "RSM" }) {
            val numbers = if (fact.text.length > 4) fact.numbers(4) else emptyList()
            when {
                fact.starts("RANG") && numbers.size >= 2 -> out += USUAL.filter { it in numbers[0]..numbers[1] }
                fact.starts("LIST") -> out += numbers.filter { it > 0 }
            }
        }
        return out.ifEmpty { listOf(100, 150, 200, 300, 600) }.toList()
    }

    /** Sends a command and collects the facts of its answer. A busy scanner is asked again after a moment. */
    private fun ask(word: String, body: ByteArray = ByteArray(0)): List<Fact> {
        repeat(TRIES) {
            val block = exchange(word, body)
            val facts = Esci2.facts(block, Esci2.HEAD).toMutableList()
            val more = Esci2.more(word, block)
            if (more > 0) facts += Esci2.facts(wire.fetch(more))
            if (facts.none { it.name == "nrd" && it.starts("BUSY") }) return facts
            pause(BUSY_MS)
        }
        throw EpsonScanException(EpsonScanException.Kind.BUSY)
    }

    private fun exchange(word: String, body: ByteArray): ByteArray {
        if (body.isEmpty()) {
            wire.send(Esci2.command(word, 0), Esci2.BLOCK)
        } else {
            wire.send(Esci2.command(word, body.size), 0)
            wire.receive(0)
            wire.send(body, Esci2.BLOCK)
        }
        return wire.receive(Esci2.BLOCK)
    }

    /**
     * Scans one picture from the glass and writes it to [sink] as JPEG. [onData] hears how much has arrived so far.
     * Returns the size in pixels, as the scanner counted it. [stopped] is asked between the parts.
     */
    fun scan(details: ScannerDetails, job: EpsonScanJob, sink: OutputStream, onData: (Long) -> Unit = {}, stopped: () -> Boolean = { false }): ScannedSize {
        val area = pixels(details, job)
        if (ask("PARA", parameters(job, area)).any { it.name == "par" && it.starts("FAIL") }) throw EpsonScanException(EpsonScanException.Kind.REFUSED)
        ask("TRDT")
        sending = true
        var total = 0L
        var size: ScannedSize? = null
        var waits = 0
        while (size == null) {
            if (stopped()) {
                quit()
                throw EpsonScanException(EpsonScanException.Kind.CANCELLED)
            }
            val block = exchange("IMG ", ByteArray(0))
            val facts = Esci2.facts(block, Esci2.HEAD)
            val more = Esci2.more("IMG ", block)
            if (more > 0) {
                val part = wire.fetch(more)
                sink.write(part)
                total += part.size
                waits = 0
                onData(total)
            }
            check(facts)
            size = facts.firstOrNull { it.name == "pen" }?.numbers(0)?.takeIf { it.size >= 2 }?.let { ScannedSize(it[0], it[1]) }
            if (more == 0 && size == null) {
                if (++waits > MAX_WAITS) throw EpsonScanException(EpsonScanException.Kind.FAILED, " (it never finished the page)")
                pause(WAIT_MS)
            }
        }
        sending = false
        if (total == 0L) throw EpsonScanException(EpsonScanException.Kind.FAILED, " (it sent an empty page)")
        return size
    }

    private fun check(facts: List<Fact>) {
        for (fact in facts) {
            if (fact.name == "atn" && fact.starts("CAN")) throw ended(EpsonScanException.Kind.CANCELLED)
            if (fact.name != "err") continue
            val cause = fact.text.drop(4).trim()
            throw ended(
                when {
                    cause.startsWith("PJ") -> EpsonScanException.Kind.JAMMED
                    cause.startsWith("PE") -> EpsonScanException.Kind.NO_PAPER
                    cause.startsWith("OPN") -> EpsonScanException.Kind.COVER_OPEN
                    else -> EpsonScanException.Kind.FAILED
                },
            )
        }
    }

    private fun ended(kind: EpsonScanException.Kind): EpsonScanException {
        sending = false
        return EpsonScanException(kind)
    }

    private fun parameters(job: EpsonScanJob, area: IntArray): ByteArray {
        val color = if (job.color) "C024" else "M008"
        val dpi = if (job.dpi > 999) "i%07d".format(job.dpi) else "d%03d".format(job.dpi)
        val words = "#FB #COL$color#FMTJPG #JPGd%03d#GMMUG18#RSM$dpi#RSS$dpi#BSZi%07d#ACQi%07di%07di%07di%07d".format(job.quality.coerceIn(1, 100), PART, area[0], area[1], area[2], area[3])
        val curve = curve(job.tone)
        val tables = if (job.color) listOf("RED ", "GRN ", "BLU ") else listOf("MONO")
        return tables.fold(words.toByteArray(Charsets.ISO_8859_1)) { sum, name -> sum + "#GMT${name}h100".toByteArray(Charsets.ISO_8859_1) + curve }
    }

    override fun close() {
        try {
            if (sending) quit()
            if (reserved) exchange("FIN ", ByteArray(0))
        } catch (_: IOException) {
            // The scanner is off. There is nobody left to say goodbye to.
        } catch (_: PrintException) {
            // The cable is out.
        } finally {
            wire.close()
        }
    }

    private fun quit() {
        sending = false
        exchange("CAN ", ByteArray(0))
    }

    companion object {
        private val ENTER = byteArrayOf(0x1C, 'X'.code.toByte())
        private const val REFUSAL: Byte = 0x15
        private const val A4_WIDTH = 850
        private const val A4_HEIGHT = 1170

        /** One inch. An answer below this is damaged. */
        private const val SMALLEST_GLASS = 100
        private val USUAL = listOf(75, 100, 150, 200, 300, 400, 600, 800, 1200)
        private const val PART = 1_048_576
        private const val TRIES = 12
        private const val BUSY_MS = 1_000L
        private const val WAIT_MS = 200L
        private const val MAX_WAITS = 600
        private const val DARKEST = 26
        private const val BRIGHTEST = 238

        /** Left, top, width and height in pixels. The width is a multiple of eight, as these scanners demand. */
        internal fun pixels(details: ScannerDetails, job: EpsonScanJob): IntArray {
            fun px(mm: Float) = (mm / 25.4f * job.dpi).toInt()
            val fullW = details.width * job.dpi / 100
            val fullH = details.height * job.dpi / 100
            val left = px(job.area.leftMm).coerceIn(0, fullW - 8)
            val top = px(job.area.topMm).coerceIn(0, fullH - 8)
            val width = px(job.area.widthMm).coerceIn(8, fullW - left) / 8 * 8
            return intArrayOf(left, top, width, px(job.area.heightMm).coerceIn(8, fullH - top))
        }

        private fun curve(tone: ScanTone) = ByteArray(256) { i ->
            if (tone == ScanTone.NATURAL) i.toByte() else ((i - DARKEST) * 255 / (BRIGHTEST - DARKEST)).coerceIn(0, 255).toByte()
        }
    }
}

data class ScannedSize(val width: Int, val height: Int)
