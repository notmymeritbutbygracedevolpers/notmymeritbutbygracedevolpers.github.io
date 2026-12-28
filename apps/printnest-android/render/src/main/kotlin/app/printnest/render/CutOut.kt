package app.printnest.render

import android.graphics.Bitmap
import app.printnest.core.model.Matte
import app.printnest.core.model.Mattes
import app.printnest.core.model.shielded
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Takes the background out of photos. The finder of people is part of the app, so no photo ever leaves the phone. */
object CutOut {
    /** The picture in the size in which the mask is made and painted. */
    fun working(picture: Bitmap): Bitmap {
        val f = min(1f, SIDE / max(picture.width, picture.height))
        val small = Bitmap.createScaledBitmap(picture, (picture.width * f).roundToInt().coerceAtLeast(8), (picture.height * f).roundToInt().coerceAtLeast(8), true)
        return if (small.config == Bitmap.Config.ARGB_8888 && small !== picture) small else small.copy(Bitmap.Config.ARGB_8888, true)
    }

    fun pixels(picture: Bitmap): IntArray = IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }

    /** The people in a [working] picture, with exact edges. Null when nobody is in it. */
    suspend fun people(working: Bitmap): Matte? = withContext(Dispatchers.Default) {
        shielded({ IOException("The people in the photo could not be found", it) }) {
            val w = working.width
            val h = working.height
            val whole = look(working)
            // Somebody who is small in the photo is looked at once more from close by, which gives much finer edges.
            val box = bounds(whole, w, h) ?: return@shielded null
            val rough = if (box[2] * box[3] > w * h * LARGE) whole else {
                val part = Bitmap.createBitmap(working, box[0], box[1], box[2], box[3])
                val near = look(if (part.config == Bitmap.Config.ARGB_8888) part else part.copy(Bitmap.Config.ARGB_8888, false))
                FloatArray(w * h).also { out -> for (y in 0 until box[3]) near.copyInto(out, (y + box[1]) * w + box[0], y * box[2], (y + 1) * box[2]) }
            }
            Mattes.refine(pixels(working), w, h, rough)
        }
    }

    /** For each dot from 0 to 1 how sure it belongs to somebody. */
    private suspend fun look(picture: Bitmap): FloatArray {
        val finder = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        val mask = try {
            suspendCancellableCoroutine<SegmentationMask> { waiting ->
                finder.process(InputImage.fromBitmap(picture, 0)).addOnSuccessListener { if (waiting.isActive) waiting.resume(it) }
                    .addOnFailureListener { if (waiting.isActive) waiting.resumeWithException(IOException("The people in the photo could not be found", it)) }
            }
        } finally {
            finder.close()
        }
        val floats = mask.buffer.apply { rewind() }.asFloatBuffer()
        val seen = FloatArray(mask.width * mask.height).also { floats.get(it, 0, min(it.size, floats.remaining())) }
        val w = picture.width
        val h = picture.height
        if (mask.width == w && mask.height == h) return seen
        return FloatArray(w * h) { k -> seen[min(k / w * mask.height / h, mask.height - 1) * mask.width + min(k % w * mask.width / w, mask.width - 1)] }
    }

    /** The part of the picture with people in it and some room around them: left, top, width, height. */
    private fun bounds(mask: FloatArray, w: Int, h: Int): IntArray? {
        var l = w
        var t = h
        var r = -1
        var b = -1
        for (y in 0 until h) for (x in 0 until w) if (mask[y * w + x] > SURE) {
            l = min(l, x)
            r = max(r, x)
            t = min(t, y)
            b = max(b, y)
        }
        if (r - l < w / LEAST || b - t < h / LEAST) return null
        val room = max(r - l, b - t) / 8
        l = max(0, l - room)
        t = max(0, t - room)
        return intArrayOf(l, t, min(w, r + room) - l, min(h, b + room) - t)
    }

    /** The whole picture with [paper] behind what stays, or nothing at all when that is null. */
    fun compose(picture: Bitmap, matte: Matte, paper: Int?): Bitmap {
        val small = working(picture)
        val spill = Mattes.Spill(pixels(small), small.width, small.height, matte)
        small.recycle()
        val out = picture.copy(Bitmap.Config.ARGB_8888, true)
        out.setHasAlpha(paper == null)
        val row = IntArray(out.width)
        for (y in 0 until out.height) {
            picture.getPixels(row, 0, row.size, 0, y, row.size, 1)
            Mattes.compose(row, y, out.width, out.height, matte, spill, paper)
            out.setPixels(row, 0, row.size, 0, y, row.size, 1)
        }
        return out
    }

    /** The smallest part of a cut-out that has something in it, so that a clear rim does not count when it is placed. */
    fun trimmed(picture: Bitmap): Bitmap {
        val w = picture.width
        val h = picture.height
        val row = IntArray(w)
        var l = w
        var r = -1
        var t = -1
        var b = -1
        for (y in 0 until h) {
            picture.getPixels(row, 0, w, 0, y, w, 1)
            val first = row.indexOfFirst { it ushr 24 > SEEN }
            if (first < 0) continue
            if (t < 0) t = y
            b = y
            l = min(l, first)
            r = max(r, row.indexOfLast { it ushr 24 > SEEN })
        }
        return if (r <= l || b <= t || r - l + 1 == w && b - t + 1 == h) picture else Bitmap.createBitmap(picture, l, t, r - l + 1, b - t + 1)
    }

    private const val SIDE = 1280f
    private const val SURE = 0.5f
    private const val LARGE = 0.55f
    private const val LEAST = 12
    private const val SEEN = 12
}
