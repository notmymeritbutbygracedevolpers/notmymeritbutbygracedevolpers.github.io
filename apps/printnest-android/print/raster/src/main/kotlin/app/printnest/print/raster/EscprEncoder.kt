package app.printnest.print.raster

import app.printnest.core.model.EpsonPaperType
import app.printnest.core.model.PaperKind
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.Quality
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * The part of the paper that an Epson inkjet prints on, in dots of 1/360 inch. [canvasWidth] and [canvasHeight] are the
 * size to draw a page at. The printed area starts at [skipX], [skipY] of that picture.
 */
class EscprArea private constructor(
    val paperWidth: Int, val paperHeight: Int, val top: Int, val left: Int, val width: Int, val height: Int, val canvasWidth: Int, val canvasHeight: Int, val skipX: Int, val skipY: Int,
) {
    companion object {
        const val DPI = 360
        private const val MM_PER_INCH = 25.4f

        /** 3 mm. No inkjet of this family reaches further without borderless printing. */
        private const val EDGE = 42
        private const val ENVELOPE_SIDE = 70
        private const val ENVELOPE_ENDS = 325

        /** Borderless pages reach a little over the paper, so that no white line is left when it is not fed perfectly straight. */
        private const val OVER_TOP = 42
        private const val OVER_LEFT = 36
        private const val OVER_WIDTH = 72
        private const val OVER_HEIGHT = 112

        /** Epson counts 5 x 7 paper as 178 mm long. */
        private const val LONG_5X7 = 2522

        private fun dots(mm: Float) = (mm / MM_PER_INCH * DPI).roundToInt()

        fun of(paper: PaperSize, borderless: Boolean): EscprArea {
            val w = dots(paper.widthMm)
            val h = if (paper.sameSizeAs(Papers.PHOTO_5X7)) LONG_5X7 else dots(paper.heightMm)
            if (borderless) {
                val width = w + OVER_WIDTH
                val height = h + OVER_HEIGHT
                return EscprArea(w, h, -OVER_TOP, -OVER_LEFT, width, height, width, height, 0, 0)
            }
            val side = if (paper.kind == PaperKind.ENVELOPE) ENVELOPE_SIDE else EDGE
            val ends = if (paper.kind == PaperKind.ENVELOPE) ENVELOPE_ENDS else EDGE * 2
            return EscprArea(w, h, EDGE, side, w - side * 2, h - ends, w, h, side, EDGE)
        }
    }
}

/**
 * ESC/P-R, the raster language of Epson inkjets. The printer mixes its inks itself, so a page is plain RGB at 360 dpi.
 * The layout of the commands follows what Epson's own open-source driver sends. Numbers are big-endian, lengths little-endian.
 */
class EscprEncoder(
    private val out: OutputStream,
    private val area: EscprArea,
    private val type: EpsonPaperType,
    private val quality: Quality,
    private val color: Boolean,
    private val pages: Int,
    private val now: LocalDateTime = LocalDateTime.now(),
) {
    private var open = false
    private var pageOpen = false
    private var page = 0
    private val packed = ByteArray(area.width * 3 + area.width / MAX_LITERAL + 2)

    fun start() {
        // Takes the printer out of the packet mode that other drivers may have left it in.
        out.write(byteArrayOf(0, 0, 0, ESC, 1))
        ascii("@EJL 1284.4\n@EJL     \n")
        reset()
        mode("REMOTE1")
        remote("TI", bytes { write(0); short(now.year); listOf(now.monthValue, now.dayOfMonth, now.hour, now.minute, now.second).forEach { write(it) } })
        remote("JS", ByteArray(4))
        remote("JH", ByteArray(6) + "ESCPRLib".toByteArray(Charsets.US_ASCII))
        remote("HD", byteArrayOf(0, 3, 4))
        // Any paper source: the printer takes the one that holds paper.
        remote("PP", byteArrayOf(0, 1, -1))
        leaveRemote()
        mode("ESCPR")
        command('q', "setq", bytes { write(type.code); write(quality.ordinal); write(if (color) 0 else 1); repeat(6) { write(0) } })
        command(
            'j', "setj",
            bytes {
                int(area.paperWidth); int(area.paperHeight); short(area.top); short(area.left); int(area.width); int(area.height)
                // 360 dpi, and the print head may print in both directions.
                write(0); write(0)
            },
        )
        open = true
    }

    /** [raster] is a page of [EscprArea.canvasWidth] by [EscprArea.canvasHeight] pixels. */
    fun writePage(raster: PageRaster) {
        page++
        pageOpen = true
        command('p', "sttp", ByteArray(0))
        // How many pages are still to come: none, one, or more than one.
        command('p', "setn", byteArrayOf((pages - page).coerceIn(0, 2).toByte()))
        val line = ByteArray(area.width * 3)
        raster.forEachRow { row, source ->
            val y = row - area.skipY
            if (y in 0 until area.height) {
                pick(source, raster.channels, line)
                // White rows are left out. The printer moves the paper past them in one go.
                if (line.any { it != WHITE }) send(y, line)
            }
        }
        endPage()
    }

    private fun endPage() {
        command('p', "endp", ByteArray(1))
        pageOpen = false
    }

    /** Also ends a job in an orderly way in the middle of a page, so the printer lets go of the paper and is ready for the next job. */
    fun finish() {
        if (!open) return
        open = false
        if (pageOpen) endPage()
        command('j', "endj", ByteArray(0))
        reset()
        mode("REMOTE1")
        remote("JE", ByteArray(1))
        leaveRemote()
    }

    private fun pick(source: ByteArray, channels: Int, line: ByteArray) {
        if (channels == 3) {
            System.arraycopy(source, area.skipX * 3, line, 0, line.size)
            return
        }
        for (x in 0 until area.width) {
            val grey = source[area.skipX + x]
            line[x * 3] = grey
            line[x * 3 + 1] = grey
            line[x * 3 + 2] = grey
        }
    }

    private fun send(y: Int, line: ByteArray) {
        val length = pack(line)
        // Noise can grow when it is packed. It is sent as it is then.
        val packs = length <= line.size
        val size = if (packs) length else line.size
        head('d', "dsnd", size + ROW_HEAD)
        out.write(bytes { short(0); short(y); write(if (packs) 1 else 0); short(size) })
        out.write(if (packs) packed else line, 0, size)
    }

    /** Run-length coding over whole pixels. Returns the packed length. */
    private fun pack(line: ByteArray): Int {
        val pixels = line.size / 3
        var at = 0
        var end = 0
        while (at < pixels) {
            var run = 1
            while (run < MAX_REPEAT && at + run < pixels && same(line, at, at + run)) run++
            if (run > 1) {
                packed[end++] = (REPEAT_BASE - run).toByte()
                System.arraycopy(line, at * 3, packed, end, 3)
                end += 3
            } else {
                while (run < MAX_LITERAL && at + run + 1 < pixels && !same(line, at + run, at + run + 1)) run++
                packed[end++] = (run - 1).toByte()
                System.arraycopy(line, at * 3, packed, end, run * 3)
                end += run * 3
            }
            at += run
        }
        return end
    }

    private fun same(line: ByteArray, a: Int, b: Int): Boolean = line[a * 3] == line[b * 3] && line[a * 3 + 1] == line[b * 3 + 1] && line[a * 3 + 2] == line[b * 3 + 2]

    private fun head(group: Char, name: String, length: Int) {
        out.write(ESC.toInt())
        out.write(group.code)
        for (shift in 0..24 step 8) out.write(length ushr shift)
        ascii(name)
    }

    private fun command(group: Char, name: String, data: ByteArray) {
        head(group, name, data.size)
        out.write(data)
    }

    private fun reset() = out.write(byteArrayOf(ESC, '@'.code.toByte()))

    private fun mode(name: String) {
        out.write(byteArrayOf(ESC, '('.code.toByte(), 'R'.code.toByte(), (name.length + 1).toByte(), 0, 0))
        ascii(name)
    }

    private fun remote(name: String, data: ByteArray) {
        ascii(name)
        out.write(data.size)
        out.write(data.size ushr 8)
        out.write(data)
    }

    private fun leaveRemote() = out.write(byteArrayOf(ESC, 0, 0, 0))
    private fun ascii(text: String) = out.write(text.toByteArray(Charsets.US_ASCII))
    private fun bytes(fill: ByteArrayOutputStream.() -> Unit): ByteArray = ByteArrayOutputStream().apply(fill).toByteArray()

    private fun ByteArrayOutputStream.short(vararg values: Int) = values.forEach {
        write(it ushr 8)
        write(it)
    }

    private fun ByteArrayOutputStream.int(value: Int) = short(value ushr 16, value)

    private companion object {
        const val ESC: Byte = 0x1B
        const val WHITE: Byte = -1
        const val ROW_HEAD = 7
        const val MAX_REPEAT = 129
        const val MAX_LITERAL = 128
        const val REPEAT_BASE = 0x101
    }
}
