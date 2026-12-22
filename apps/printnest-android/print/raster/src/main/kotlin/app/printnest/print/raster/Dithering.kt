package app.printnest.print.raster

import app.printnest.core.model.Dither

/** Turns grey rows into 1-bit rows, 1 meaning black. Rows must arrive from top to bottom. */
class RowDitherer(private val width: Int, private val mode: Dither, private val threshold: Int = 128) {
    private var errors = IntArray(width + 2)
    private var nextErrors = IntArray(width + 2)
    private var y = 0
    val bytesPerRow: Int = (width + 7) / 8

    /** Reads [width] grey values from [grey] and fills [bits], most significant bit first. */
    fun process(grey: ByteArray, bits: ByteArray, offset: Int = 0) {
        bits.fill(0, offset, offset + bytesPerRow)
        when (mode) {
            Dither.THRESHOLD -> for (x in 0 until width) if (grey[x].toInt() and 0xFF < threshold) set(bits, offset, x)
            Dither.ORDERED -> {
                val line = BAYER[y and 7]
                for (x in 0 until width) if (grey[x].toInt() and 0xFF < line[x and 7] * 4 + 2) set(bits, offset, x)
            }
            Dither.FLOYD_STEINBERG -> diffuse(grey, bits, offset)
        }
        y++
    }

    private fun diffuse(grey: ByteArray, bits: ByteArray, offset: Int) {
        nextErrors.fill(0)
        for (x in 0 until width) {
            val wanted = (grey[x].toInt() and 0xFF) + (errors[x + 1] shr 4)
            val black = wanted < threshold
            if (black) set(bits, offset, x)
            val error = wanted - if (black) 0 else 255
            // Index x + 1 is this pixel, so both ends have a spare slot and need no checks.
            errors[x + 2] += error * 7
            nextErrors[x] += error * 3
            nextErrors[x + 1] += error * 5
            nextErrors[x + 2] += error
        }
        val swap = errors
        errors = nextErrors
        nextErrors = swap
    }

    private fun set(bits: ByteArray, offset: Int, x: Int) {
        val i = offset + (x shr 3)
        bits[i] = (bits[i].toInt() or (0x80 shr (x and 7))).toByte()
    }

    private companion object {
        val BAYER = arrayOf(
            intArrayOf(0, 32, 8, 40, 2, 34, 10, 42), intArrayOf(48, 16, 56, 24, 50, 18, 58, 26),
            intArrayOf(12, 44, 4, 36, 14, 46, 6, 38), intArrayOf(60, 28, 52, 20, 62, 30, 54, 22),
            intArrayOf(3, 35, 11, 43, 1, 33, 9, 41), intArrayOf(51, 19, 59, 27, 49, 17, 57, 25),
            intArrayOf(15, 47, 7, 39, 13, 45, 5, 37), intArrayOf(63, 31, 55, 23, 61, 29, 53, 21),
        )
    }
}

/** Grey rows from any raster: RGB is weighted the way the eye sees it. */
fun toGrey(row: ByteArray, channels: Int, width: Int, grey: ByteArray) {
    if (channels == 1) {
        System.arraycopy(row, 0, grey, 0, width)
        return
    }
    var i = 0
    for (x in 0 until width) {
        val r = row[i].toInt() and 0xFF
        val g = row[i + 1].toInt() and 0xFF
        val b = row[i + 2].toInt() and 0xFF
        grey[x] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
        i += channels
    }
}
