package app.printnest.print.raster

import java.io.OutputStream

/**
 * The run-length scheme shared by PWG Raster and Apple Raster. Each group of equal rows is written once:
 * a repeat count, then runs of equal pixels (0..127 means 1..128 times) and literal runs (257 - n).
 */
internal class RasterRowWriter(private val out: OutputStream, private val rowBytes: Int, private val pixelBytes: Int) {
    private val previous = ByteArray(rowBytes)
    private val packed = ByteArray(rowBytes * 2 + 2)
    private var repeats = 0

    fun writeRow(row: ByteArray) {
        if (repeats in 1 until MAX_REPEAT && previous.contentEquals(row)) {
            repeats++
            return
        }
        flush()
        System.arraycopy(row, 0, previous, 0, rowBytes)
        repeats = 1
    }

    fun flush() {
        if (repeats == 0) return
        out.write(repeats - 1)
        out.write(packed, 0, packRow(previous))
        repeats = 0
    }

    private fun packRow(row: ByteArray): Int {
        var used = 0
        var i = 0
        while (i < rowBytes) {
            var run = 1
            while (run < MAX_RUN && i + (run + 1) * pixelBytes <= rowBytes && samePixel(row, i, i + run * pixelBytes)) run++
            if (run > 1 || i + pixelBytes >= rowBytes) {
                packed[used++] = (run - 1).toByte()
                used = copy(row, i, pixelBytes, used)
                i += run * pixelBytes
            } else {
                var literal = 1
                while (literal < MAX_RUN && i + (literal + 1) * pixelBytes < rowBytes &&
                    !samePixel(row, i + literal * pixelBytes, i + (literal + 1) * pixelBytes)
                ) {
                    literal++
                }
                if (literal == 1) {
                    packed[used++] = 0
                } else {
                    packed[used++] = (257 - literal).toByte()
                }
                used = copy(row, i, literal * pixelBytes, used)
                i += literal * pixelBytes
            }
        }
        return used
    }

    private fun copy(row: ByteArray, from: Int, length: Int, used: Int): Int {
        System.arraycopy(row, from, packed, used, length)
        return used + length
    }

    private fun samePixel(row: ByteArray, a: Int, b: Int): Boolean {
        for (c in 0 until pixelBytes) if (row[a + c] != row[b + c]) return false
        return true
    }

    private companion object {
        const val MAX_REPEAT = 256
        const val MAX_RUN = 128
    }
}

/** PackBits as used by TIFF, PCL and PostScript RunLengthDecode (without the end marker). */
object PackBits {
    fun encode(source: ByteArray, length: Int = source.size): ByteArray {
        val out = ByteArray(length + length / 128 + 2)
        var used = 0
        var i = 0
        while (i < length) {
            var run = 1
            while (run < MAX && i + run < length && source[i + run] == source[i]) run++
            if (run >= MIN_RUN) {
                out[used++] = (257 - run).toByte()
                out[used++] = source[i]
                i += run
            } else {
                val start = i
                while (i < length && i - start < MAX) {
                    if (i + 2 < length && source[i] == source[i + 1] && source[i] == source[i + 2]) break
                    i++
                }
                val count = i - start
                out[used++] = (count - 1).toByte()
                System.arraycopy(source, start, out, used, count)
                used += count
            }
        }
        return out.copyOf(used)
    }

    private const val MAX = 128
    private const val MIN_RUN = 3
}
