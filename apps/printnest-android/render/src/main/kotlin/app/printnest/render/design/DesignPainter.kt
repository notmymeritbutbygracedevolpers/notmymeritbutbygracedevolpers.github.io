package app.printnest.render.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import app.printnest.core.design.CodeShape
import app.printnest.core.design.Face
import app.printnest.core.design.Ink
import app.printnest.core.design.Op
import app.printnest.core.design.Reals
import app.printnest.core.design.Shape
import app.printnest.core.design.Side
import app.printnest.core.design.Stop
import app.printnest.core.design.Studio
import app.printnest.core.design.Turn
import app.printnest.core.model.PrintException
import app.printnest.render.ImageTools
import app.printnest.render.create.CodeKind
import app.printnest.render.create.Stationery
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/** The typefaces that come with the app. */
class Typefaces(context: Context) {
    private val assets = context.applicationContext.assets
    private val loaded = ConcurrentHashMap<Face, Typeface>()

    operator fun get(face: Face): Typeface = loaded.getOrPut(face) { Typeface.createFromAsset(assets, "fonts/${face.file}.ttf") }
    fun bytes(face: Face): ByteArray = assets.open("fonts/${face.file}.ttf").use { it.readBytes() }

    companion object {
        @Volatile private var shared: Typefaces? = null

        /** The same typefaces for the whole app, so that each of them is loaded only once. */
        fun of(context: Context): Typefaces = shared ?: synchronized(this) { shared ?: Typefaces(context).also { shared = it } }
    }
}

/** The pictures that come with the app: frames, flowers, candles, backgrounds. */
object RealPictures {
    /** They are soft enough to be drawn a little larger than they are, which saves three quarters of the memory. */
    private const val ENOUGH = 0.62f

    private fun path(name: String) = "real/${name.removePrefix(Reals.PREFIX)}.webp"

    fun bytes(context: Context, name: String): ByteArray = context.assets.open(path(name)).use { it.readBytes() }

    /** The picture with at least [pixels] dots, as far as it has so many. Null when it is not there. */
    fun decode(context: Context, name: String, pixels: Int): Bitmap? = try {
        val real = Reals.of(name)
        var sample = 1
        if (real != null) while (real.width.toLong() * real.height / (sample * sample * 4) >= pixels * ENOUGH) sample *= 2
        context.assets.open(path(name)).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    } catch (_: IOException) {
        // A design from a later version of the app can name a picture that this one does not have.
        null
    }
}

/** Answers the questions of a drawing with the letters and the photos of this phone. */
class PhoneStudio(private val typefaces: Typefaces, private val photo: (String) -> File) : Studio {
    private val shapes = ConcurrentHashMap<String, Float>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    override fun width(text: String, face: Face): Float = synchronized(paint) {
        paint.typeface = typefaces[face]
        paint.textSize = EM
        paint.measureText(text) / EM
    }

    override fun aspect(photo: String): Float? = if (Reals.isBuiltIn(photo)) Reals.of(photo)?.ratio else shapes[photo] ?: try {
        ImageTools.ratio(photo(photo)).also { shapes[photo] = it }
    } catch (_: IOException) {
        // The photo is gone, so its place is shown empty.
        null
    } catch (_: PrintException) {
        null
    }

    override fun code(text: String, shape: CodeShape): Array<BooleanArray>? = Stationery.pattern(text, if (shape == CodeShape.QR) CodeKind.QR else CodeKind.CODE_128)

    private companion object {
        const val EM = 100f
    }
}

/** Photos in the size that a drawing needs. The last ones stay in memory. */
class PhotoShelf(private val context: Context, private val file: (String) -> File, kilobytes: Int) {
    private val shelf = object : LruCache<String, Bitmap>(kilobytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** The photo with about as many pixels as [pixels], or null when it cannot be read. */
    fun take(name: String, pixels: Int): Bitmap? {
        val room = pixels.coerceIn(LEAST, ImageTools.PRINT_PIXELS)
        val key = "$name|${Integer.numberOfLeadingZeros(room)}"
        shelf[key]?.let { return it }
        if (Reals.isBuiltIn(name)) return RealPictures.decode(context, name, room)?.also { shelf.put(key, it) }
        return try {
            ImageTools.decode(file(name), room).also { shelf.put(key, it) }
        } catch (_: PrintException) {
            // A damaged photo leaves its place empty. The rest of the page is still worth having.
            null
        }
    }

    fun clear() = shelf.evictAll()

    private companion object {
        const val LEAST = 60_000
    }
}

/** Follows the steps of a drawing on an Android canvas: on the screen, in a picture or in a PDF. */
class DesignPainter(private val typefaces: Typefaces, private val photos: PhotoShelf) {
    /** Draws [ops], which are measured in millimetres. One millimetre becomes [scale] units, one unit [detail] pixels of a photo. */
    fun draw(canvas: Canvas, ops: List<Op>, scale: Float, detail: Float = 1f) {
        canvas.save()
        canvas.scale(scale, scale)
        ops.forEach { step(canvas, it, scale * detail) }
        canvas.restore()
    }

    private fun step(canvas: Canvas, op: Op, dots: Float) {
        when (op) {
            is Op.Fill -> canvas.drawPath(path(op.shape), paint(op.ink))
            is Op.Stroke -> canvas.drawPath(
                path(op.shape),
                paint(op.ink).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = op.width
                    if (op.round) {
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    if (op.dash.size >= 2) pathEffect = DashPathEffect(op.dash.toFloatArray(), 0f)
                },
            )
            is Op.Text -> text(canvas, op)
            is Op.Picture -> picture(canvas, op, dots)
            is Op.Group -> {
                val saved = if (op.opacity < 1f) canvas.saveLayerAlpha(null, (op.opacity * 255).roundToInt()) else canvas.save()
                canvas.concat(matrix(op.turn))
                op.clip?.let { canvas.clipPath(path(it)) }
                op.ops.forEach { step(canvas, it, dots) }
                canvas.restoreToCount(saved)
            }
        }
    }

    private fun text(canvas: Canvas, op: Op.Text) {
        val paint = paint(op.ink).apply {
            flags = flags or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG
            typeface = typefaces[op.face]
            // Very small sizes are drawn large and scaled down, because letters are not measured well below one unit.
            textSize = op.size * FINE
            letterSpacing = op.spacing
            textAlign = when (op.anchor) {
                Side.START -> Paint.Align.LEFT
                Side.MIDDLE -> Paint.Align.CENTER
                Side.END -> Paint.Align.RIGHT
            }
        }
        canvas.save()
        canvas.translate(op.x, op.y)
        canvas.scale(1 / FINE, 1 / FINE)
        paint.shader?.let { shader ->
            shader.setLocalMatrix(Matrix().apply { setTranslate(-op.x, -op.y); postScale(FINE, FINE) })
        }
        if (op.outlineWidth > 0) {
            val rim = Paint(paint).apply {
                shader = null
                color = op.outline
                style = Paint.Style.STROKE
                strokeWidth = op.outlineWidth * 2 * FINE
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawText(op.text, 0f, 0f, rim)
        }
        canvas.drawText(op.text, 0f, 0f, paint)
        canvas.restore()
    }

    private fun picture(canvas: Canvas, op: Op.Picture, dots: Float) {
        val pixels = (op.box.w * dots * op.box.h * dots * op.crop.zoom * op.crop.zoom * SPARE).coerceAtMost(ImageTools.PRINT_PIXELS.toFloat()).toInt()
        val bitmap = photos.take(op.photo, pixels) ?: return
        val at = op.place(bitmap.width / bitmap.height.toFloat())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (op.hue != 0) paint.colorFilter = ColorMatrixColorFilter(hue(op.hue))
        canvas.save()
        // A picture that is shown as a whole needs no cut, which would only roughen its edge.
        if (!op.stretch) canvas.clipPath(path(op.clip))
        canvas.drawBitmap(bitmap, null, RectF(at.x, at.y, at.right, at.bottom), paint)
        canvas.restore()
    }

    private fun paint(ink: Ink): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        when (ink) {
            is Ink.Plain -> color = ink.color
            is Ink.Linear -> shader = LinearGradient(ink.from.x, ink.from.y, ink.to.x, ink.to.y, colors(ink.stops), places(ink.stops), Shader.TileMode.CLAMP)
            is Ink.Radial -> shader = RadialGradient(ink.center.x, ink.center.y, max(ink.radius, 0.001f), colors(ink.stops), places(ink.stops), Shader.TileMode.CLAMP)
        }
    }

    private fun colors(stops: List<Stop>) = IntArray(stops.size) { stops[it].color }
    private fun places(stops: List<Stop>) = FloatArray(stops.size) { stops[it].at }

    companion object {
        private const val FINE = 32f
        private const val SPARE = 1.6f

        /** Turns all colours by [degrees] and leaves their brightness as it is, the same way as in an SVG file. */
        fun hue(degrees: Int): ColorMatrix {
            val c = kotlin.math.cos(Math.toRadians(degrees.toDouble())).toFloat()
            val s = kotlin.math.sin(Math.toRadians(degrees.toDouble())).toFloat()
            return ColorMatrix(
                floatArrayOf(
                    0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
                    0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
                    0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        }

        fun matrix(t: Turn) = Matrix().apply { setValues(floatArrayOf(t.a, t.c, t.e, t.b, t.d, t.f, 0f, 0f, 1f)) }

        fun path(shape: Shape): Path {
            val path = Path()
            for (s in shape.steps) when (s) {
                is Shape.Move -> path.moveTo(s.p.x, s.p.y)
                is Shape.Line -> path.lineTo(s.p.x, s.p.y)
                is Shape.Curve -> path.cubicTo(s.a.x, s.a.y, s.b.x, s.b.y, s.p.x, s.p.y)
                Shape.Close -> path.close()
            }
            return path
        }
    }
}
