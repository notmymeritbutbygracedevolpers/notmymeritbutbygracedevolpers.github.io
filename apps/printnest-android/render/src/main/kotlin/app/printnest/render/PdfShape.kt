package app.printnest.render

import java.io.File
import java.io.RandomAccessFile

/**
 * How a PDF is put together, seen from the outside.
 *
 * A PDF is a row of objects, then a table that says where they are, and a pointer to that table. Files that were cut off
 * or patched have a wrong pointer or none. Android's renderer can fail on them, and on old versions of Android one failure
 * spoils it for all other files until the app is started again.
 */
internal enum class PdfShape {
    /** The end leads to the table, as it should. */
    TIDY,

    /** All objects are there. Only the table is damaged, or something was added behind it. */
    WHOLE,

    /** It ends behind an object, without a table. Whether more was to come can only be told by reading it. */
    OPEN,

    /** It stops in the middle of an object, as half a download does. */
    CUT;

    companion object {
        private const val TAIL = 2_048
        private const val HEAD = 1_024
        private const val LOOK = 40
        private const val BLOCK = 65_536
        private const val POINTER = "startxref"
        private const val OBJECT_END = "endobj"
        private val TARGET = Regex("""^\s*(xref|\d+\s+\d+\s+obj)""")
        private val TABLE = Regex("""^\s*(xref|trailer|startxref)""")
        private val OBJECT = Regex("""^\s*\d+\s+\d+(\s+obj|\s*$)""")

        fun of(file: File): PdfShape = RandomAccessFile(file, "r").use { f ->
            if (leadsToTable(f)) return@use TIDY
            val last = lastObjectEnd(f)
            if (last < 0) return@use CUT
            val rest = text(f, last + OBJECT_END.length, HEAD)
            when {
                // The table can be an object too.
                OBJECT.containsMatchIn(rest) -> if ("/XRef" in rest) WHOLE else CUT
                TABLE.containsMatchIn(rest) -> WHOLE
                else -> OPEN
            }
        }

        private fun leadsToTable(f: RandomAccessFile): Boolean {
            val end = text(f, f.length() - TAIL, TAIL)
            val pointer = end.lastIndexOf(POINTER)
            if (pointer < 0 || "%%EOF" !in end.substring(pointer)) return false
            val target = end.substring(pointer + POINTER.length).trimStart().takeWhile { it.isDigit() }.toLongOrNull() ?: return false
            // Some files begin with a few bytes that do not belong to the PDF, and count from behind them.
            val start = text(f, 0, HEAD).indexOf("%PDF-").coerceAtLeast(0)
            return setOf(target, target + start).any { it > 0 && TARGET.containsMatchIn(text(f, it, LOOK)) }
        }

        /** Where the last complete object ends, or -1. Looks from the back, because that is where it usually is. */
        private fun lastObjectEnd(f: RandomAccessFile): Long {
            var from = f.length()
            while (from > 0) {
                val start = (from - BLOCK).coerceAtLeast(0)
                val at = text(f, start, (from - start).toInt() + OBJECT_END.length).lastIndexOf(OBJECT_END)
                if (at >= 0) return start + at
                from = start
            }
            return -1
        }

        private fun text(f: RandomAccessFile, from: Long, length: Int): String {
            val start = from.coerceAtLeast(0)
            if (start >= f.length()) return ""
            val bytes = ByteArray(minOf(length.toLong(), f.length() - start).toInt())
            f.seek(start)
            f.readFully(bytes)
            return String(bytes, Charsets.ISO_8859_1)
        }
    }
}
