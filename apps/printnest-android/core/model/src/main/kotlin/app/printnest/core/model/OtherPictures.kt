package app.printnest.core.model

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** A picture as plain dots, one number for each: alpha, red, green, blue. */
class Dots(val width: Int, val height: Int, val pixels: IntArray)

/** Reads the picture formats that Android does not know: TIFF, as scanners and fax programs write it, and the finished picture inside Photoshop files. */
object OtherPictures {
    /** True when the first bytes belong to one of the formats that this reader knows. */
    fun knows(head: ByteArray): Boolean = isPsd(head) || isTiff(head)

    private fun isPsd(b: ByteArray) = b.size > 12 && b[0] == '8'.code.toByte() && b[1] == 'B'.code.toByte() && b[2] == 'P'.code.toByte() && b[3] == 'S'.code.toByte()
    private fun isTiff(b: ByteArray) = b.size > 8 && (b[0] == 'I'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 42.toByte() && b[3] == 0.toByte() || b[0] == 'M'.code.toByte() && b[1] == 'M'.code.toByte() && b[2] == 0.toByte() && b[3] == 42.toByte())

    /** Throws an [IOException] when the file is damaged or uses a kind of packing that is not supported. */
    fun read(data: ByteArray): Dots = try {
        if (isPsd(data)) Psd(data).read() else if (isTiff(data)) Tiff(data).read() else throw IOException("Unknown picture")
    } catch (e: IndexOutOfBoundsException) {
        throw IOException("The picture is cut off", e)
    }

    private const val MOST = 120_000_000L

    private fun room(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || width.toLong() * height > MOST) throw IOException("The picture is too large")
    }

    private fun rgb(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r shl 16) or (g shl 8) or b
    private fun cmyk(c: Int, m: Int, y: Int, k: Int) = rgb((255 - c) * (255 - k) / 255, (255 - m) * (255 - k) / 255, (255 - y) * (255 - k) / 255)

    private fun packBits(from: ByteArray, start: Int, end: Int, out: ByteArray, at: Int, size: Int): Int {
        var i = start
        var o = at
        val stop = at + size
        while (i < end && o < stop) {
            val n = from[i++].toInt()
            if (n >= 0) {
                val count = minOf(n + 1, stop - o)
                System.arraycopy(from, i, out, o, count)
                i += n + 1
                o += count
            } else if (n != -128) {
                val v = from[i++]
                repeat(minOf(1 - n, stop - o)) { out[o++] = v }
            }
        }
        return i
    }

    private class Psd(private val d: ByteArray) {
        private fun u16(i: Int) = (d[i].toInt() and 255 shl 8) or (d[i + 1].toInt() and 255)
        private fun i32(i: Int) = (u16(i) shl 16) or u16(i + 2)

        fun read(): Dots {
            val channels = u16(12)
            val height = i32(14)
            val width = i32(18)
            val depth = u16(22)
            val mode = u16(24)
            room(width, height)
            if (depth != 8 || mode !in listOf(GREY, RGB, CMYK)) throw IOException("This kind of Photoshop file is not supported")
            var at = 26
            repeat(3) { at += 4 + i32(at) }
            val packing = u16(at)
            at += 2
            val used = minOf(channels, if (mode == GREY) 1 else if (mode == RGB) 3 else 4)
            val size = width * height
            val planes = Array(used) { ByteArray(size) }
            if (packing == 0) planes.forEachIndexed { c, p -> System.arraycopy(d, at + c * size, p, 0, size) } else if (packing == 1) {
                var data = at + channels * height * 2
                for (c in 0 until channels) for (y in 0 until height) {
                    val length = u16(at + (c * height + y) * 2)
                    if (c < used) packBits(d, data, data + length, planes[c], y * width, width)
                    data += length
                }
            } else throw IOException("This kind of Photoshop file is not supported")
            fun v(c: Int, i: Int) = planes[c][i].toInt() and 255
            return Dots(width, height, IntArray(size) { i -> if (mode == GREY) v(0, i).let { rgb(it, it, it) } else if (mode == RGB) rgb(v(0, i), v(1, i), v(2, i)) else cmyk(255 - v(0, i), 255 - v(1, i), 255 - v(2, i), 255 - v(3, i)) })
        }

        private companion object {
            const val GREY = 1
            const val RGB = 3
            const val CMYK = 4
        }
    }

    private class Tiff(private val d: ByteArray) {
        private val little = d[0] == 'I'.code.toByte()
        private val tags = HashMap<Int, IntArray>()

        private fun u8(i: Int) = d[i].toInt() and 255
        private fun u16(i: Int) = if (little) u8(i) or (u8(i + 1) shl 8) else (u8(i) shl 8) or u8(i + 1)
        private fun i32(i: Int) = if (little) u16(i) or (u16(i + 2) shl 16) else (u16(i) shl 16) or u16(i + 2)

        private fun tag(id: Int, usual: Int = 0): Int = tags[id]?.firstOrNull() ?: usual

        fun read(): Dots {
            val start = i32(4)
            repeat(u16(start)) { n ->
                val e = start + 2 + n * 12
                val type = u16(e + 2)
                val count = i32(e + 4)
                val size = when (type) { 1, 2, 6, 7 -> 1; 3, 8 -> 2; 4, 9 -> 4; else -> 0 }
                if (size == 0 || count <= 0 || count > MOST_VALUES) return@repeat
                val from = if (size * count <= 4) e + 8 else i32(e + 8)
                tags[u16(e)] = IntArray(count) { i -> when (size) { 1 -> u8(from + i); 2 -> u16(from + i * 2); else -> i32(from + i * 4) } }
            }
            val width = tag(WIDTH)
            val height = tag(HEIGHT)
            room(width, height)
            val bits = tag(BITS, 1)
            val samples = tag(SAMPLES, 1)
            val kind = tag(KIND, 1)
            if (bits != 1 && bits != 8 || tag(PLANAR, 1) != 1 || bits == 1 && samples != 1 || TILE in tags) throw IOException("This kind of TIFF file is not supported")
            val row = if (bits == 1) (width + 7) / 8 else width * samples
            val rows = tag(ROWS, height).coerceIn(1, height)
            val offsets = tags[OFFSETS] ?: throw IOException("The TIFF file has no picture")
            val counts = tags[COUNTS] ?: IntArray(offsets.size) { d.size - offsets[it] }
            val all = ByteArray(row * height)
            offsets.forEachIndexed { s, from ->
                val first = s * rows
                if (first >= height) return@forEachIndexed
                val size = row * minOf(rows, height - first)
                unpack(from, minOf(counts[s], d.size - from), all, first * row, size)
            }
            if (tag(PREDICTOR, 1) == 2 && bits == 8) for (y in 0 until height) for (x in samples until row) all[y * row + x] = (all[y * row + x] + all[y * row + x - samples]).toByte()
            return Dots(width, height, IntArray(width * height) { i -> color(all, i / width, i % width, row, bits, samples, kind) })
        }

        private fun color(all: ByteArray, y: Int, x: Int, row: Int, bits: Int, samples: Int, kind: Int): Int {
            if (bits == 1) {
                val on = all[y * row + x / 8].toInt() shr (7 - x % 8) and 1
                return if ((on == 1) == (kind == 1)) rgb(255, 255, 255) else rgb(0, 0, 0)
            }
            val at = y * row + x * samples
            fun v(i: Int) = all[at + i].toInt() and 255
            return when {
                kind == 3 -> tags[COLORS]?.let { m -> val n = m.size / 3; rgb(m[v(0)] shr 8, m[v(0) + n] shr 8, m[v(0) + 2 * n] shr 8) } ?: rgb(v(0), v(0), v(0))
                kind == 5 && samples >= 4 -> cmyk(v(0), v(1), v(2), v(3))
                samples >= 3 -> rgb(v(0), v(1), v(2))
                else -> (if (kind == 0) 255 - v(0) else v(0)).let { rgb(it, it, it) }
            }
        }

        private fun unpack(from: Int, length: Int, out: ByteArray, at: Int, size: Int) {
            when (tag(PACKING, 1)) {
                1 -> System.arraycopy(d, from, out, at, minOf(size, length))
                32_773 -> packBits(d, from, from + length, out, at, size)
                5 -> lzw(from, length).let { System.arraycopy(it, 0, out, at, minOf(size, it.size)) }
                8, 32_946 -> {
                    val inflater = Inflater()
                    try {
                        inflater.setInput(d, from, length)
                        var done = 0
                        while (done < size && !inflater.finished()) {
                            val n = inflater.inflate(out, at + done, size - done)
                            if (n == 0 && inflater.needsInput()) break
                            done += n
                        }
                    } catch (e: DataFormatException) {
                        throw IOException("The TIFF file is damaged", e)
                    } finally {
                        inflater.end()
                    }
                }
                else -> throw IOException("This kind of TIFF file is not supported")
            }
        }

        private fun lzw(from: Int, length: Int): ByteArray {
            val out = ByteArrayOutputStream(length * 3)
            val table = arrayOfNulls<ByteArray>(4096)
            for (i in 0..255) table[i] = byteArrayOf(i.toByte())
            var next = 258
            var wide = 9
            var held = 0
            var bits = 0
            var before: ByteArray? = null
            for (i in from until from + length) {
                held = held shl 8 or u8(i)
                bits += 8
                if (bits < wide) continue
                val code = held shr (bits - wide) and ((1 shl wide) - 1)
                bits -= wide
                held = held and ((1 shl bits) - 1)
                if (code == 257) break
                if (code == 256) {
                    next = 258
                    wide = 9
                    before = null
                    continue
                }
                val old = before
                val word = table[code]?.takeIf { code < next || code < 256 } ?: old?.let { it + it[0] } ?: throw IOException("The TIFF file is damaged")
                out.write(word)
                if (old != null && next < 4096) table[next++] = old + word[0]
                // Writers of this format switch to longer codes one step early.
                wide = when { next >= 2047 -> 12; next >= 1023 -> 11; next >= 511 -> 10; else -> 9 }
                before = word
            }
            return out.toByteArray()
        }

        private companion object {
            const val WIDTH = 256
            const val HEIGHT = 257
            const val BITS = 258
            const val PACKING = 259
            const val KIND = 262
            const val OFFSETS = 273
            const val SAMPLES = 277
            const val ROWS = 278
            const val COUNTS = 279
            const val PLANAR = 284
            const val PREDICTOR = 317
            const val COLORS = 320
            const val TILE = 322
            const val MOST_VALUES = 4_000_000
        }
    }
}
