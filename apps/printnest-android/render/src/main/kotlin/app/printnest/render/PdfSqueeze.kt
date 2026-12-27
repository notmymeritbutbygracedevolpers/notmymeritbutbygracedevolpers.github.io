package app.printnest.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import com.tom_roush.pdfbox.contentstream.PDFStreamEngine
import com.tom_roush.pdfbox.contentstream.operator.DrawObject
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.state.Concatenate
import com.tom_roush.pdfbox.contentstream.operator.state.Restore
import com.tom_roush.pdfbox.contentstream.operator.state.Save
import com.tom_roush.pdfbox.contentstream.operator.state.SetGraphicsStateParameters
import com.tom_roush.pdfbox.contentstream.operator.state.SetMatrix
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSObject
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.IdentityHashMap
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How far a file had to be changed to become smaller. */
enum class SqueezeWay { SAME, TIDIED, PICTURES, PAGES }

/** The outcome. [dpi] and [quality] are those of the pictures inside when they were packed again. */
data class Squeezed(val before: Long, val after: Long, val way: SqueezeWay, val reached: Boolean, val dpi: Int = 0, val quality: Int = 0)

/**
 * Makes PDF files smaller. First everything is packed better without changing a single dot. Only when that is not enough
 * are the photos inside made smaller, step by step and no further than needed. Letters and lines always stay sharp,
 * unless the user allows whole pages to become pictures.
 */
object PdfSqueeze {
    private class Step(val dpi: Int, val quality: Int)

    /** From hardly visible to clearly visible. */
    private val STEPS = listOf(
        Step(400, 94), Step(300, 92), Step(300, 86), Step(250, 84), Step(220, 80), Step(200, 75), Step(180, 70), Step(160, 64), Step(144, 58), Step(130, 52), Step(115, 46), Step(100, 40), Step(90, 35), Step(80, 30), Step(72, 26), Step(60, 22),
    )
    private val PAGE_STEPS = listOf(Step(200, 70), Step(170, 60), Step(150, 52), Step(130, 45), Step(110, 38), Step(95, 32), Step(80, 26), Step(65, 22), Step(50, 18))

    /** Without a [goal] in bytes nothing is lost. [pages] allows whole pages to become pictures when nothing else helps. */
    fun run(source: File, out: File, goal: Long?, pages: Boolean, progress: (Float) -> Unit = {}): Squeezed = try {
        shielded({ IOException("The PDF is damaged", it) }) { squeeze(source, out, goal, pages, progress) }
    } catch (e: StackOverflowError) {
        throw PrintException(PrintError.CorruptFile(source.name), e)
    } catch (e: IOException) {
        throw PrintException(PrintError.CorruptFile(source.name), e)
    }

    private fun squeeze(source: File, out: File, goal: Long?, pages: Boolean, progress: (Float) -> Unit): Squeezed {
        val before = source.length()
        progress(0.02f)
        var step: Step? = null
        load(source).use { document ->
            tidy(document)
            document.save(out)
            progress(0.15f)
            val tidied = out.length()
            if (goal != null && min(tidied, before) > goal) step = pictures(document, pictures(document), tidied, goal, out, progress)
        }
        // A file that did not get smaller is given back as it was.
        val smaller = out.length() < before
        if (!smaller) source.copyTo(out, overwrite = true)
        val used = step
        val way = if (!smaller) SqueezeWay.SAME else if (used == null) SqueezeWay.TIDIED else SqueezeWay.PICTURES
        val result = Squeezed(before, out.length(), way, goal == null || out.length() <= goal, used?.dpi ?: 0, used?.quality ?: 0)
        if (goal == null || result.reached || !pages) return result
        val flat = File(out.path + ".pages")
        try {
            val chosen = pagesAsPictures(source, flat, goal, progress)
            if (flat.length() >= out.length()) return result
            flat.copyTo(out, overwrite = true)
            return Squeezed(before, out.length(), SqueezeWay.PAGES, out.length() <= goal, chosen.dpi, chosen.quality)
        } finally {
            flat.delete()
        }
    }

    private fun load(file: File): PDDocument = PDDocument.load(file, "", MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(file.parentFile)).apply { if (isEncrypted) isAllSecurityToBeRemoved = true }

    // ---- Without loss ----

    private fun streams(document: PDDocument): List<COSStream> = document.document.objects.mapNotNull { it.getObject() as? COSStream }

    private fun tidy(document: PDDocument) {
        for (page in document.pages) {
            page.cosObject.removeItem(COSName.getPDFName("PieceInfo"))
            page.cosObject.removeItem(COSName.getPDFName("Thumb"))
        }
        document.documentCatalog.cosObject.removeItem(COSName.getPDFName("PieceInfo"))
        for (stream in streams(document)) {
            stream.removeItem(COSName.getPDFName("PieceInfo"))
            if (stream.filters == null && stream.length > SMALL) {
                val data = stream.createRawInputStream().use { it.readBytes() }
                stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(data) }
            }
        }
        shareTwins(document)
    }

    /** The same photo or typeface is often stored again for every page. One copy is enough. */
    private fun shareTwins(document: PDDocument) {
        val first = HashMap<String, COSObject>()
        val twins = IdentityHashMap<COSObject, COSObject>()
        for (o in document.document.objects) {
            val stream = o.getObject() as? COSStream ?: continue
            if (stream.length < SMALL) continue
            val digest = MessageDigest.getInstance("SHA-256")
            stream.createRawInputStream().use { input ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            // Everything that belongs to the stream has to be the same, too. Parts elsewhere are compared by their number.
            val words = stream.entrySet().sortedBy { it.key.name }.joinToString("|") { (k, v) -> k.name + "=" + if (v is COSObject) "${v.objectNumber}R" else v.toString() }
            val key = digest.digest().joinToString("") { "%02x".format(it) } + words
            val known = first.putIfAbsent(key, o)
            if (known != null) twins[o] = known
        }
        if (twins.isEmpty()) return
        for (o in document.document.objects) redirect(o.getObject(), twins, 0)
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

    // ---- Photos ----

    /** A photo of the file. [shown] is the largest size at which it appears, in points. */
    private class Photo(val stream: COSStream, val image: PDImageXObject, var shown: Float) {
        val length: Long = stream.length
        val packed = HashMap<Step, ByteArray?>()
        val dpi: Float get() = if (shown <= 0) 0f else max(image.width, image.height) / shown * 72
    }

    /** Finds out where photos stand and how large they are shown. */
    private class Places(private val found: IdentityHashMap<COSStream, Photo>) : PDFStreamEngine() {
        init {
            listOf(Concatenate(), DrawObject(), SetGraphicsStateParameters(), Save(), Restore(), SetMatrix()).forEach(::addOperator)
        }

        override fun processOperator(operator: Operator, operands: List<COSBase>) {
            val name = operands.firstOrNull() as? COSName
            if (operator.name != "Do" || name == null) {
                super.processOperator(operator, operands)
                return
            }
            when (val x = resources.getXObject(name)) {
                is PDImageXObject -> {
                    val m = graphicsState.currentTransformationMatrix
                    val size = max(hypot(m.scaleX, m.shearY), hypot(m.shearX, m.scaleY))
                    val stream = x.cosObject as COSStream
                    val known = found[stream]
                    if (known == null) found[stream] = Photo(stream, x, size) else known.shown = max(known.shown, size)
                }
                is PDFormXObject -> showForm(x)
                else -> Unit
            }
        }
    }

    private fun pictures(document: PDDocument): List<Photo> {
        val found = IdentityHashMap<COSStream, Photo>()
        for (page in document.pages) {
            try {
                Places(found).processPage(page)
            } catch (_: IOException) {
                // One page with an odd drawing does not keep the others from getting smaller.
            }
        }
        return found.values.filter { it.length > LEAST && !it.image.isStencil && it.image.bitsPerComponent == 8 && it.image.width > 32 && it.image.height > 32 }
    }

    /** Chooses the gentlest step that is enough and writes the file. Null when there are no photos that could shrink. */
    private fun pictures(document: PDDocument, photos: List<Photo>, tidied: Long, goal: Long, out: File, progress: (Float) -> Unit): Step? {
        if (photos.isEmpty()) return null
        val rest = tidied - photos.sumOf { it.length }
        var tests = 0
        fun size(step: Step): Long {
            tests++
            return rest + photos.withIndex().sumOf { (i, p) ->
                progress(0.15f + 0.7f * min(1f, (tests - 1 + (i + 1f) / photos.size) / 5f))
                pack(p, step)?.size?.toLong() ?: p.length
            }
        }
        // Each step gives a smaller file than the one before, so the right one is found by halving.
        var low = 0
        var high = STEPS.size - 1
        while (low < high) {
            val middle = (low + high) / 2
            if (size(STEPS[middle]) <= goal * AIM) high = middle else low = middle + 1
        }
        // Between a step that is too large and one that is small enough there is room for a sharper picture.
        var chosen = STEPS[low]
        if (low > 0) {
            var over = STEPS[low - 1]
            repeat(FINER) {
                val middle = Step((over.dpi + chosen.dpi) / 2, (over.quality + chosen.quality) / 2)
                if (size(middle) <= goal * AIM) chosen = middle else over = middle
            }
        }
        while (true) {
            for (p in photos) pack(p, chosen)?.let { replace(p.stream, it, p.image, chosen) }
            document.save(out)
            if (out.length() <= goal || low == STEPS.size - 1) return chosen
            low++
            chosen = STEPS[low]
        }
    }

    /** The photo at a step, or null when it would not get smaller. */
    private fun pack(p: Photo, step: Step): ByteArray? = p.packed.getOrPut(step) {
        val scale = if (p.dpi > step.dpi) step.dpi / p.dpi else 1f
        val bitmap = decode(p.image, 1 / scale) ?: return@getOrPut null
        try {
            val small = if (scale < 0.98f) Bitmap.createScaledBitmap(bitmap, (p.image.width * scale).roundToInt().coerceAtLeast(8), (p.image.height * scale).roundToInt().coerceAtLeast(8), true) else bitmap
            val bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, step.quality, it) }.toByteArray()
            if (small !== bitmap) small.recycle()
            bytes.takeIf { it.size < p.length }
        } finally {
            bitmap.recycle()
        }
    }

    private fun replace(stream: COSStream, jpeg: ByteArray, image: PDImageXObject, step: Step) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, size)
        if (size.outWidth <= 0) throw IOException("A photo could not be packed at ${step.dpi} dpi, ${image.width} dots wide")
        stream.createRawOutputStream().use { it.write(jpeg) }
        stream.setItem(COSName.FILTER, COSName.DCT_DECODE)
        stream.setInt(COSName.WIDTH, size.outWidth)
        stream.setInt(COSName.HEIGHT, size.outHeight)
        stream.setInt(COSName.BITS_PER_COMPONENT, 8)
        stream.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
        stream.removeItem(COSName.DECODE_PARMS)
        stream.removeItem(COSName.DECODE)
    }

    /**
     * A fresh copy of the photo, which the caller throws away again. A photo that has [spare] times as many dots as needed is
     * read with fewer of them, which saves time and memory. Null for kinds of photos that are better left alone, such as those
     * for printing presses in four colours.
     */
    private fun decode(image: PDImageXObject, spare: Float): Bitmap? = try {
        val parts = image.colorSpace.numberOfComponents
        val stream = image.cosObject as COSStream
        when {
            parts != 1 && parts != 3 || stream.containsKey(COSName.DECODE) -> null
            stream.filters == COSName.DCT_DECODE -> jpeg(stream, spare)
            isPlain(stream) && image.colorSpace.name.let { it != "Indexed" && it != "Separation" && it != "Lab" } -> stream.createInputStream().use { rows(it, image.width, image.height, parts) }
            // The library keeps the picture of an object once it is decoded. A new object gives a picture of our own.
            else -> PDImageXObject(PDStream(stream), null).image
        }
    } catch (_: IOException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    }

    private fun jpeg(stream: COSStream, spare: Float): Bitmap? {
        val data = stream.createRawInputStream().use { it.readBytes() }
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit(spare.toInt().coerceIn(1, 16)) })
    }

    private fun isPlain(stream: COSStream): Boolean = when (val f = stream.filters) {
        null -> true
        is COSName -> f == COSName.FLATE_DECODE || f == COSName.LZW_DECODE
        else -> false
    }

    /** Reads row by row, so that even a page scanned at 600 dpi needs memory only once. */
    private fun rows(input: InputStream, width: Int, height: Int, parts: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setHasAlpha(false)
        val row = ByteArray(width * parts)
        val line = IntArray(width)
        for (y in 0 until height) {
            var at = 0
            while (at < row.size) {
                val n = input.read(row, at, row.size - at)
                if (n < 0) return bitmap
                at += n
            }
            for (x in 0 until width) {
                line[x] = if (parts == 1) (row[x].toInt() and 0xFF).let { 0xFF000000.toInt() or (it shl 16) or (it shl 8) or it }
                else 0xFF000000.toInt() or (row[3 * x].toInt() and 0xFF shl 16) or (row[3 * x + 1].toInt() and 0xFF shl 8) or (row[3 * x + 2].toInt() and 0xFF)
            }
            bitmap.setPixels(line, 0, width, 0, y, width, 1)
        }
        return bitmap
    }

    /** Packs the photos of a PDF that Android has made. Android stores them without any packing worth the name. */
    fun photos(source: File, out: File, quality: Int = 93) = shielded({ IOException("The pages could not be packed", it) }) {
        load(source).use { document ->
            val step = Step(Int.MAX_VALUE, quality)
            for (p in pictures(document)) pack(p, step)?.let { replace(p.stream, it, p.image, step) }
            document.save(out)
        }
    }

    // ---- Pages as pictures ----

    private fun pagesAsPictures(source: File, out: File, goal: Long, progress: (Float) -> Unit): Step {
        val sizes = PdfPages.open(source).use { it.sizes }
        // A few pages tell how large all of them will be.
        val samples = sizes.indices.filter { it % max(1, sizes.size / 5) == 0 }.take(6)
        val points = sizes.sumOf { (it.width * it.height).toDouble() }
        val samplePoints = samples.sumOf { (sizes[it].width * sizes[it].height).toDouble() }
        var chosen = PAGE_STEPS.last()
        PdfPages.open(source).use { pages ->
            for (step in PAGE_STEPS) {
                val bytes = samples.sumOf { picture(pages, it, step).size.toLong() } + samples.size * 700
                if (bytes * points / samplePoints <= goal * 0.94) { chosen = step; break }
            }
        }
        var at = PAGE_STEPS.indexOf(chosen)
        while (true) {
            val step = PAGE_STEPS[at]
            PdfPages.open(source).use { pages ->
                PDDocument(MemoryUsageSetting.setupMixed(HEAP, -1).setTempDir(out.parentFile)).use { document ->
                    for (i in sizes.indices) {
                        PdfOutput.addPicturePage(document, picture(pages, i, step), sizes[i])
                        progress(0.85f + 0.15f * (i + 1) / sizes.size)
                    }
                    document.save(out)
                }
            }
            if (out.length() <= goal || at == PAGE_STEPS.size - 1) return step
            at++
        }
    }

    private fun picture(pages: PdfPages, index: Int, step: Step): ByteArray {
        val size = pages.sizes[index]
        val bitmap = SheetRenderer.preview(pages, PdfOutput.wholePage(index, size), (size.width / 72 * step.dpi).roundToInt().coerceIn(64, 4_000), PreviewLook.Color)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, step.quality, it) }.toByteArray().also { bitmap.recycle() }
    }

    private const val HEAP = 48L * 1024 * 1024
    private const val SMALL = 200L
    private const val LEAST = 6_000L
    private const val BUFFER = 64 * 1024
    private const val DEPTH = 60
    private const val AIM = 0.985
    private const val FINER = 3
}
