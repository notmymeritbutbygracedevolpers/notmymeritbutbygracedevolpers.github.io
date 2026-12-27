package app.printnest.render

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.IdentityHashMap
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlin.math.abs

/**
 * Packs everything inside a PDF better, without changing a single dot or letter. Programs that make policies and bills
 * often store the same logo again and again, write a page in hundreds of loose pieces, or pack pictures badly.
 */
internal class PdfTidy(private val document: PDDocument) {
    private val streams: List<COSStream> get() = document.document.objects.mapNotNull { it.getObject() as? COSStream }.filter { kind(it, COSName.TYPE) !in INNER }

    /** [patience] is how many bytes may be packed anew. Large scans need about a second for each 10 MB. */
    fun run(patience: Long, progress: (Float) -> Unit = {}) {
        dropNotes()
        joinPieces()
        // Twins go first, so that nothing is packed twice.
        var rounds = 0
        while (rounds < ROUNDS && shareTwins()) rounds++
        val all = streams
        var left = patience
        all.forEachIndexed { i, stream ->
            if (left > 0) left -= pack(stream)
            progress((i + 1f) / all.size)
        }
        shareTwins()
    }

    private fun kind(d: COSDictionary, key: COSName): COSName? = d.getDictionaryObject(key) as? COSName

    /** Drawing programs leave notes for themselves, and small pictures of the pages that no viewer shows any more. */
    private fun dropNotes() {
        for (page in document.pages) {
            page.cosObject.removeItem(NOTES)
            page.cosObject.removeItem(THUMB)
        }
        document.documentCatalog.cosObject.removeItem(NOTES)
        streams.forEach { it.removeItem(NOTES) }
    }

    // ---- Pieces ----

    /** One long text packs far better than hundreds of short ones. Pieces that several pages use together stay as they are. */
    private fun joinPieces() {
        val uses = IdentityHashMap<COSStream, Int>()
        val pages = document.pages.map { page -> page to pieces(page.cosObject.getDictionaryObject(COSName.CONTENTS)) }
        pages.forEach { (_, pieces) -> pieces.forEach { uses[it] = (uses[it] ?: 0) + 1 } }
        for ((page, pieces) in pages) {
            if (pieces.size < 2 || pieces.any { (uses[it] ?: 0) > 1 && it.length > SHARED }) continue
            val all = try {
                page.contents.use { it.readBytes() }
            } catch (_: IOException) {
                // A damaged piece. Viewers show what is left of the page, so it is not touched.
                continue
            }
            page.setContents(PDStream(document, all.inputStream(), COSName.FLATE_DECODE))
        }
    }

    private fun pieces(contents: COSBase?): List<COSStream> = (contents as? COSArray)?.let { a -> (0 until a.size()).mapNotNull { a.getObject(it) as? COSStream } }.orEmpty()

    // ---- Packing ----

    /** Tells how many bytes were looked at. */
    private fun pack(stream: COSStream): Long {
        if (stream.length < TINY) return 0
        val filter = stream.filters
        return try {
            when {
                picture(stream) -> repackPicture(stream)
                filter == null -> swap(stream, stream.createRawInputStream(), true)
                filter == COSName.FLATE_DECODE -> swap(stream, InflaterInputStream(stream.createRawInputStream()), false)
                isLoose(filter) -> swap(stream, stream.createInputStream(), true)
                else -> 0
            }
        } catch (_: IOException) {
            // It cannot be read completely. Then it stays exactly as it is.
            0
        }
    }

    /** Old ways of packing that waste room, and letters instead of bytes. */
    private fun isLoose(filter: COSBase): Boolean = when (filter) {
        is COSName -> filter in LOOSE || filter == COSName.FLATE_DECODE
        is COSArray -> filter.size() > 0 && (0 until filter.size()).all { (filter.getObject(it) as? COSName)?.let(::isLoose) == true }
        else -> false
    }

    private fun swap(stream: COSStream, plain: InputStream, fresh: Boolean): Long {
        val out = ByteArrayOutputStream()
        val size = plain.use { from -> deflated(out) { from.copyTo(it, BUFFER) } }
        if (out.size() + COST < stream.length) {
            stream.createRawOutputStream().use { out.writeTo(it) }
            if (fresh) {
                stream.setItem(COSName.FILTER, COSName.FLATE_DECODE)
                stream.removeItem(COSName.DECODE_PARMS)
            }
        }
        return size
    }

    private inline fun <T> deflated(out: OutputStream, write: (OutputStream) -> T): T {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            return DeflaterOutputStream(out, deflater, BUFFER).use(write)
        } finally {
            deflater.end()
        }
    }

    // ---- Pictures ----

    private fun picture(stream: COSStream): Boolean = kind(stream, COSName.SUBTYPE) == COSName.IMAGE && stream.getInt(COSName.BITS_PER_COMPONENT) == 8 && parts(stream) > 0 && stream.filters.let { it == null || isLoose(it) }

    /** How many bytes a dot has. Pictures with a list of colours have no neighbours worth comparing, so they count as 0. */
    private fun parts(stream: COSStream): Int = when (val space = stream.getDictionaryObject(COSName.COLORSPACE)) {
        COSName.DEVICERGB -> 3
        COSName.DEVICEGRAY -> 1
        COSName.DEVICECMYK -> 4
        is COSArray -> when ((space.getObject(0) as? COSName)?.name) {
            "CalRGB" -> 3
            "CalGray" -> 1
            "ICCBased" -> (space.getObject(1) as? COSStream)?.getInt(COSName.N, 0)?.takeIf { it == 1 || it == 3 || it == 4 } ?: 0
            else -> 0
        }
        else -> 0
    }

    /** Stores each row as the difference to the dots beside and above it, the way PNG files do. The dots stay the same. */
    private fun repackPicture(stream: COSStream): Long {
        val parts = parts(stream)
        val wide = stream.getInt(COSName.WIDTH) * parts
        val high = stream.getInt(COSName.HEIGHT)
        if (wide <= 0 || high <= 0) return 0
        val out = ByteArrayOutputStream()
        val whole = stream.createInputStream().use { from -> deflated(out) { Rows(wide, parts).write(from, high, it) } }
        if (whole && out.size() + COST + COST < stream.length) {
            stream.createRawOutputStream().use { out.writeTo(it) }
            stream.setItem(COSName.FILTER, COSName.FLATE_DECODE)
            stream.setItem(
                COSName.DECODE_PARMS,
                COSDictionary().apply {
                    setInt(COSName.PREDICTOR, PNG)
                    setInt(COSName.COLORS, parts)
                    setInt(COSName.BITS_PER_COMPONENT, 8)
                    setInt(COSName.COLUMNS, wide / parts)
                },
            )
        }
        return wide.toLong() * high
    }

    private class Rows(private val wide: Int, private val parts: Int) {
        private var above = ByteArray(wide)
        private var row = ByteArray(wide)
        private val tries = Array(KINDS) { ByteArray(wide) }

        /** False when there is less data than the size of the picture asks for. */
        fun write(from: InputStream, high: Int, to: OutputStream): Boolean {
            repeat(high) {
                var at = 0
                while (at < wide) {
                    val n = from.read(row, at, wide - at)
                    if (n < 0) return false
                    at += n
                }
                val best = best()
                to.write(best)
                to.write(tries[best])
                above = row.also { row = above }
            }
            return true
        }

        /** The kind of difference that leaves the smallest numbers. They pack best. */
        private fun best(): Int {
            val sums = LongArray(KINDS)
            for (i in 0 until wide) {
                val x = row[i].toInt() and 0xFF
                val a = if (i >= parts) row[i - parts].toInt() and 0xFF else 0
                val b = above[i].toInt() and 0xFF
                val c = if (i >= parts) above[i - parts].toInt() and 0xFF else 0
                put(0, i, x, sums)
                put(1, i, x - a, sums)
                put(2, i, x - b, sums)
                put(3, i, x - (a + b) / 2, sums)
                put(4, i, x - paeth(a, b, c), sums)
            }
            return sums.indices.minBy { sums[it] }
        }

        private fun put(kind: Int, i: Int, value: Int, sums: LongArray) {
            val b = value.toByte()
            tries[kind][i] = b
            sums[kind] += abs(b.toInt())
        }

        private fun paeth(a: Int, b: Int, c: Int): Int {
            val p = a + b - c
            val pa = abs(p - a)
            val pb = abs(p - b)
            val pc = abs(p - c)
            return if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
        }
    }

    // ---- Twins ----

    /** Keeps one of everything that is there several times. True when something was found, because then their owners can be twins as well. */
    private fun shareTwins(): Boolean {
        val form = document.documentCatalog.cosObject.containsKey(COSName.ACRO_FORM)
        val first = HashMap<String, COSObject>()
        val twins = IdentityHashMap<COSObject, COSObject>()
        for (o in document.document.objects) {
            val stream = o.getObject() as? COSStream ?: continue
            // Two fields of a form can look the same today, but not after one of them is filled in.
            if (stream.length < SHARED || form && kind(stream, COSName.SUBTYPE) == COSName.FORM) continue
            val known = first.putIfAbsent(sign(stream), o)
            if (known != null) twins[o] = known
        }
        if (twins.isEmpty()) return false
        for (o in document.document.objects) redirect(o.getObject(), twins, 0)
        redirect(document.document.trailer, twins, 0)
        return true
    }

    /** Everything that belongs to the stream has to be the same. Parts elsewhere are compared by their number. */
    private fun sign(stream: COSStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        stream.createRawInputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } + stream.entrySet().sortedBy { it.key.name }.joinToString("|") { (k, v) -> k.name + "=" + if (v is COSObject) "${v.objectNumber}R" else v.toString() }
    }

    private fun redirect(base: COSBase?, twins: IdentityHashMap<COSObject, COSObject>, depth: Int) {
        if (depth > DEPTH) return
        when (base) {
            is COSDictionary -> for (key in base.keySet().toList()) {
                val item = base.getItem(key)
                val other = twins[item]
                if (other != null) base.setItem(key, other) else if (item !is COSObject) redirect(item, twins, depth + 1)
            }
            is COSArray -> for (i in 0 until base.size()) {
                val item = base.get(i)
                val other = twins[item]
                if (other != null) base.set(i, other) else if (item !is COSObject) redirect(item, twins, depth + 1)
            }
            else -> Unit
        }
    }

    private companion object {
        val NOTES: COSName = COSName.getPDFName("PieceInfo")
        val THUMB: COSName = COSName.getPDFName("Thumb")
        val INNER = setOf(COSName.getPDFName("ObjStm"), COSName.getPDFName("XRef"))
        val LOOSE = setOf(COSName.LZW_DECODE, COSName.ASCII85_DECODE, COSName.ASCII_HEX_DECODE, COSName.RUN_LENGTH_DECODE)
        const val TINY = 100L
        const val SHARED = 200L
        const val COST = 40
        const val BUFFER = 64 * 1024
        const val DEPTH = 60
        const val ROUNDS = 4
        const val KINDS = 5
        const val PNG = 15
    }
}
