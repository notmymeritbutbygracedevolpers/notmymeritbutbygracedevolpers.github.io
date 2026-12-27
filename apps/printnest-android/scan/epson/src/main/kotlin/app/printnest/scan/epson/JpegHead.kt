package app.printnest.scan.epson

import java.io.File
import java.io.RandomAccessFile

/** Looks into the first bytes of a JPEG picture. */
object JpegHead {
    /** Where the height is written, or null when this is no JPEG. */
    private fun frame(data: ByteArray): Int? {
        fun u8(i: Int) = data[i].toInt() and 0xFF
        if (data.size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return null
        var at = 2
        while (at + 9 < data.size) {
            if (u8(at) != 0xFF) return null
            val kind = u8(at + 1)
            when {
                kind == 0xFF -> { at++; continue }
                kind in 0xC0..0xCF && kind != 0xC4 && kind != 0xC8 && kind != 0xCC -> return at + 5
                kind == 0xDA -> return null
            }
            at += 2 + (u8(at + 2) shl 8 or u8(at + 3))
        }
        return null
    }

    /** Width and height of the picture. */
    fun size(data: ByteArray): ScannedSize? = frame(data)?.let { ScannedSize(short(data, it + 2), short(data, it)) }

    private fun short(d: ByteArray, i: Int) = (d[i].toInt() and 0xFF shl 8) or (d[i + 1].toInt() and 0xFF)

    /**
     * A scanner starts to send before it knows how long the page is, so the height in the header can be missing or too
     * large. [height] is what it counted in the end. Returns true when the header had to be corrected.
     */
    fun correct(data: ByteArray, height: Int): Boolean {
        val at = frame(data) ?: return false
        val told = short(data, at)
        if (height !in 1..0xFFFF || told == height || told in 1 until height) return false
        data[at] = (height shr 8).toByte()
        data[at + 1] = height.toByte()
        return true
    }

    /** The same for a picture on the disk, where only the first bytes are looked at. */
    fun correct(file: File, height: Int): Boolean = RandomAccessFile(file, "rw").use { f ->
        val head = ByteArray(minOf(f.length(), HEAD).toInt()).also { f.readFully(it) }
        if (!correct(head, height)) return false
        f.seek(0)
        f.write(head)
        true
    }

    private const val HEAD = 65_536L
}
