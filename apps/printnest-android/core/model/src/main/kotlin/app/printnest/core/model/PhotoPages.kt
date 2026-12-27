package app.printnest.core.model

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The part of a photo that is shown. The sides run from 0 to 1 across the photo as it is turned. */
data class CropBox(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isWhole: Boolean get() = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    /** The largest box of the shape [ratio] inside this one, in the middle. [frame] is the shape of the whole photo. Both are width divided by height. */
    fun shapedTo(ratio: Float, frame: Float): CropBox {
        val now = width * frame / height
        return if (now > ratio) {
            val w = width * ratio / now
            copy(left = left + (width - w) / 2, right = right - (width - w) / 2)
        } else {
            val h = height * now / ratio
            copy(top = top + (height - h) / 2, bottom = bottom - (height - h) / 2)
        }
    }

    /**
     * Drags the frame with a finger. [sideX] and [sideY] say what is held: -1 is the left or upper side, 1 the right or
     * lower one, and with both at 0 the whole frame moves. [locked] keeps the shape: the width of the frame divided by
     * its height, both as parts of the photo. The side that is not held stays where it is.
     */
    fun dragged(sideX: Int, sideY: Int, dx: Float, dy: Float, locked: Float? = null): CropBox {
        if (sideX == 0 && sideY == 0) {
            val x = dx.coerceAtMost(1 - right).coerceAtLeast(-left)
            val y = dy.coerceAtMost(1 - bottom).coerceAtLeast(-top)
            return CropBox(left + x, top + y, right + x, bottom + y)
        }
        if (locked != null) {
            if (sideX == 0 || sideY == 0) return this
            val roomX = if (sideX > 0) 1 - left else right
            val roomY = if (sideY > 0) 1 - top else bottom
            val wish = maxOf(width + dx * sideX, (height + dy * sideY) * locked)
            val w = wish.coerceAtLeast(LEAST * max(1f, locked)).coerceAtMost(min(roomX, roomY * locked))
            val h = w / locked
            val l = if (sideX > 0) left else right - w
            val t = if (sideY > 0) top else bottom - h
            return CropBox(l, t, l + w, t + h)
        }
        // A square on a very long photo is thinner than the least that a finger may leave. The edge of the photo counts more then.
        return CropBox(
            if (sideX < 0) (left + dx).coerceAtMost(right - LEAST).coerceAtLeast(0f) else left, if (sideY < 0) (top + dy).coerceAtMost(bottom - LEAST).coerceAtLeast(0f) else top,
            if (sideX > 0) (right + dx).coerceAtLeast(left + LEAST).coerceAtMost(1f) else right, if (sideY > 0) (bottom + dy).coerceAtLeast(top + LEAST).coerceAtMost(1f) else bottom,
        )
    }

    /** The same part after the photo is turned a quarter to the right. */
    fun turned(): CropBox = CropBox(1 - bottom, left, 1 - top, right)
    fun mirrored(): CropBox = CropBox(1 - right, top, 1 - left, bottom)

    private companion object {
        const val LEAST = 0.06f
    }
}

enum class PhotoFilter(val label: String) { NONE("Original"), VIVID("Vivid"), WARM("Warm"), COOL("Cool"), GREY("Grey"), SEPIA("Sepia"), FADED("Faded"), INK("Strong grey") }

/** Colour changes. Every value runs from -1 to 1. At 0 the photo stays as it is. */
data class PhotoLook(val brightness: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val warmth: Float = 0f, val filter: PhotoFilter = PhotoFilter.NONE)

/** What the user did to one photo. The file itself is never changed. [tilt] is in degrees, for a photo that hangs crooked. */
data class PhotoEdit(val turns: Int = 0, val flipped: Boolean = false, val tilt: Float = 0f, val crop: CropBox = CropBox(), val look: PhotoLook = PhotoLook()) {
    /** Width divided by height of what is shown, for a photo file of the shape [file]. */
    fun ratio(file: Float): Float = crop.width / crop.height * frame(file)

    /** The shape of the whole photo the way it is turned. */
    fun frame(file: Float): Float = if (turns % 2 == 0) file else 1 / file

    fun turnedRight(): PhotoEdit = copy(turns = (turns + 1) % 4, crop = crop.turned())

    /** Mirrors what is seen. The file is mirrored first and turned after that, so the turns run the other way round. */
    fun mirrored(): PhotoEdit = copy(flipped = !flipped, turns = (4 - turns) % 4, tilt = -tilt, crop = crop.mirrored())

    /** Maps the pixels of a photo file to a box of [w] by [h] around the origin: mirrored, turned, straightened and cropped as the user wants it. */
    fun transform(pixelsW: Int, pixelsH: Int, w: Float, h: Float): Affine {
        val frameW = (if (turns % 2 == 0) pixelsW else pixelsH).toFloat()
        val frameH = (if (turns % 2 == 0) pixelsH else pixelsW).toFloat()
        val a = Math.toRadians(abs(tilt).toDouble())
        // A tilted photo is enlarged just enough to leave no empty corners.
        val cover = (cos(a) + sin(a) * max(frameW / frameH, frameH / frameW)).toFloat()
        return Affine.translate(-pixelsW / 2f, -pixelsH / 2f)
            .then(Affine.scale(if (flipped) -1f else 1f, 1f))
            .then(Affine.rotate(turns * 90f + tilt))
            .then(Affine.scale(cover))
            .then(Affine.translate(-((crop.left + crop.right) / 2 - 0.5f) * frameW, -((crop.top + crop.bottom) / 2 - 0.5f) * frameH))
            .then(Affine.scale(w / (crop.width * frameW), h / (crop.height * frameH)))
    }
}

/** A box on the paper in points. [angle] is in degrees, clockwise, around the middle. */
data class Place(val page: Int, val x: Float, val y: Float, val width: Float, val height: Float, val angle: Float = 0f) {
    val left: Float get() = x - width / 2
    val top: Float get() = y - height / 2
    val right: Float get() = x + width / 2
    val bottom: Float get() = y + height / 2

    /** The upright box around the turned one. */
    val bounds: RectPt
        get() {
            val c = abs(cosine)
            val s = abs(sine)
            val w = width * c + height * s
            val h = width * s + height * c
            return RectPt(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
        }

    private val cosine: Float get() = cos(Math.toRadians(angle.toDouble())).toFloat()
    private val sine: Float get() = sin(Math.toRadians(angle.toDouble())).toFloat()

    /** A point on the paper, seen from the middle of this box and along its own sides. */
    fun toLocal(px: Float, py: Float): Pair<Float, Float> {
        val dx = px - x
        val dy = py - y
        return dx * cosine + dy * sine to dy * cosine - dx * sine
    }

    fun toPaper(lx: Float, ly: Float): Pair<Float, Float> = x + lx * cosine - ly * sine to y + lx * sine + ly * cosine

    /** [slack] makes small boxes easier to hit with a finger. */
    fun contains(px: Float, py: Float, slack: Float = 0f): Boolean {
        val (lx, ly) = toLocal(px, py)
        return abs(lx) <= width / 2 + slack && abs(ly) <= height / 2 + slack
    }

    /**
     * Drags a corner to ([px], [py]) while the opposite corner stays where it is. [cornerX] and [cornerY] are 1 or -1.
     * The shape is kept, so nothing is cropped or squeezed.
     */
    fun resized(cornerX: Int, cornerY: Int, px: Float, py: Float, least: Float = LEAST): Place {
        val (fixedX, fixedY) = toPaper(-cornerX * width / 2, -cornerY * height / 2)
        val (lx, ly) = copy(x = fixedX, y = fixedY).toLocal(px, py)
        // The finger is projected on the diagonal, which feels steady in every direction.
        val scale = ((lx * cornerX * width + ly * cornerY * height) / (width * width + height * height)).coerceAtLeast(least / min(width, height))
        val w = width * scale
        val h = height * scale
        val anchor = copy(x = fixedX, y = fixedY)
        val (mx, my) = anchor.toPaper(cornerX * w / 2, cornerY * h / 2)
        return copy(x = mx, y = my, width = w, height = h)
    }

    fun scaled(factor: Float, least: Float = LEAST): Place {
        val f = factor.coerceAtLeast(least / min(width, height))
        return copy(width = width * f, height = height * f)
    }

    /** The middle always stays on the paper, so a photo can hang over the edge but never gets lost. */
    fun within(sheet: SizePt): Place = copy(x = x.coerceIn(0f, sheet.width), y = y.coerceIn(0f, sheet.height))

    companion object {
        const val LEAST = 14f
    }
}

enum class Arrange { ROWS, GRID, SIZE, FREE }

/** Page set-up of a photo page. */
data class PhotoSetup(
    val paper: PaperSize = Papers.A4,
    /** Null lets the photos decide. */
    val landscape: Boolean? = null,
    val marginMm: Float = 5f,
    val gapMm: Float = 3f,
    val arrange: Arrange = Arrange.ROWS,
    /** 0 picks a number that suits the paper. */
    val perPage: Int = 0,
    /** Which of the possible arrangements is used for [Arrange.ROWS]. 0 is the best one. */
    val variant: Int = 0,
    /** Equal boxes: fill them by cutting off the edges of the photos. Off shows whole photos. */
    val fillBoxes: Boolean = false,
    /** Turn photos by a quarter where that makes them larger. */
    val turnToFit: Boolean = false,
    /** Exact size of each photo in millimetres, for [Arrange.SIZE]. */
    val sizeMm: Pair<Float, Float> = 101.6f to 152.4f,
    val cutLines: Boolean = false,
    val cornerMm: Float = 0f,
    val borderMm: Float = 0f,
    val borderColor: Int = WHITE,
    val background: Int = WHITE,
) {
    fun sheet(landscape: Boolean): SizePt {
        val short = min(paper.widthPt, paper.heightPt)
        val long = max(paper.widthPt, paper.heightPt)
        return if (landscape) SizePt(long, short) else SizePt(short, long)
    }

    companion object {
        const val WHITE = -1
        const val MAX_PAGES = 60
    }
}

/** Where the photos go. [turned] says which photos the layout turned by a quarter to make them larger. */
class PhotoArrangement(val sheet: SizePt, val pageCount: Int, val places: List<Place>, val turned: Set<Int> = emptySet())

/** Arranges photos on pages. The only thing it needs to know about a photo is its shape, width divided by height. */
object PhotoLayout {

    fun arrange(ratios: List<Float>, setup: PhotoSetup): PhotoArrangement {
        val shapes = setup.landscape?.let { listOf(it) } ?: listOf(false, true)
        // Upright paper wins unless sideways paper is clearly better. The paper stays as it is when the user asks for other arrangements.
        val best = shapes.map { onSheet(ratios, setup.copy(variant = 0), setup.sheet(it)) }.reduce { best, next -> if (score(next, ratios) > score(best, ratios) * 1.05f) next else best }
        return if (setup.variant == 0) best else onSheet(ratios, setup, best.sheet)
    }

    private fun onSheet(ratios: List<Float>, setup: PhotoSetup, sheet: SizePt): PhotoArrangement = when {
        ratios.isEmpty() -> PhotoArrangement(sheet, 1, emptyList())
        setup.arrange == Arrange.SIZE -> exactSizes(ratios, setup, sheet)
        else -> {
            val variants = if (setup.turnToFit) listOf(emptySet(), ratios.indices.filter { ratios[it] < 1 }.toSet(), ratios.indices.filter { ratios[it] > 1 }.toSet()).distinct() else listOf(emptySet())
            variants.map { turned -> paged(ratios.mapIndexed { i, r -> if (i in turned) 1 / r else r }, setup, sheet, turned) }.reduce { best, next -> if (score(next, ratios) > score(best, ratios) * 1.02f) next else best }
        }
    }

    /** How large the photos come out. Many pages count against a layout, and so do cut-off edges and one tiny photo among large ones. */
    private fun score(a: PhotoArrangement, ratios: List<Float>): Float {
        if (a.places.isEmpty()) return 0f
        val areas = a.places.mapIndexed { i, p ->
            val fit = p.width / p.height / if (i in a.turned) 1 / ratios[i] else ratios[i]
            p.width * p.height * min(fit, 1 / fit)
        }
        return areas.sum() / a.pageCount * (areas.min() / areas.average().toFloat()).pow(0.25f)
    }

    /** About 100 square centimetres for each photo: six on A4, two on a 4 x 6 card. */
    fun usualCount(paper: PaperSize): Int = (paper.widthMm * paper.heightMm / PHOTO_AREA_MM2).roundToInt().coerceIn(1, 12)

    /** Splits [count] photos into pages of the same size, so the last page does not end up with a single photo. */
    fun split(count: Int, setup: PhotoSetup): List<Int> {
        if (setup.perPage > 0) return List(ceil(count / setup.perPage.toFloat()).toInt()) { min(setup.perPage, count - it * setup.perPage) }
        val pages = ceil(count / usualCount(setup.paper).toFloat()).toInt()
        return List(pages) { count / pages + if (it < count % pages) 1 else 0 }
    }

    private fun paged(ratios: List<Float>, setup: PhotoSetup, sheet: SizePt, turned: Set<Int>): PhotoArrangement {
        val margin = setup.marginMm * POINTS_PER_MM
        val gap = setup.gapMm * POINTS_PER_MM
        val area = RectPt(margin, margin, sheet.width - margin, sheet.height - margin)
        val sizes = split(ratios.size, setup)
        val places = ArrayList<Place>(ratios.size)
        var tallest = Float.MAX_VALUE
        sizes.forEachIndexed { page, count ->
            val part = ratios.subList(places.size, places.size + count)
            // A last page with fewer photos keeps to the size of the pages before it.
            val fewer = page > 0 && count < sizes[0]
            val boxes = if (setup.arrange == Arrange.GRID) grid(part, sizes[0], area, gap, setup.fillBoxes) else sideBySide(part, area, gap, sheet, setup.variant, if (fewer) tallest else Float.MAX_VALUE)
            if (page == 0) tallest = boxes.maxOf { max(it.height, it.width) }
            boxes.forEach { places += Place(page, (it.left + it.right) / 2, (it.top + it.bottom) / 2, it.width, it.height) }
        }
        return PhotoArrangement(sheet, sizes.size, places, turned)
    }

    /**
     * Whole photos next to each other, in one of the arrangements that suit their shapes. [longest] keeps the photos of a
     * last page from getting larger than those before it.
     */
    private fun sideBySide(ratios: List<Float>, area: RectPt, gap: Float, sheet: SizePt, variant: Int, longest: Float): List<RectPt> {
        val plans = plans(ratios, sheet)
        fun boxes(room: RectPt) = plans.getOrNull(variant % plans.size.coerceAtLeast(1))?.let { PhotoPlans.boxes(it, ratios, room, gap) } ?: grid(ratios, ratios.size, room, gap, fill = false)
        val full = boxes(area)
        val shrink = longest / full.maxOf { max(it.width, it.height) }
        if (shrink >= 1f) return full
        val x = area.width * (1 - shrink) / 2
        val y = area.height * (1 - shrink) / 2
        return boxes(RectPt(area.left + x, area.top + y, area.right - x, area.bottom - y))
    }

    /** The usual margin and space decide about the arrangements, so photos keep their places while the user changes the real ones. */
    private fun plans(ratios: List<Float>, sheet: SizePt): List<Cut> = synchronized(known) {
        known.getOrPut(ratios to sheet) {
            val usual = PhotoSetup()
            val margin = usual.marginMm * POINTS_PER_MM
            PhotoPlans.of(ratios, RectPt(margin, margin, sheet.width - margin, sheet.height - margin), usual.gapMm * POINTS_PER_MM)
        }
    }

    private val known = object : LinkedHashMap<Pair<List<Float>, SizePt>, List<Cut>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<List<Float>, SizePt>, List<Cut>>): Boolean = size > 60
    }

    /** Equal boxes. A photo fills its box or stands whole in the middle of it. */
    private fun grid(ratios: List<Float>, perPage: Int, area: RectPt, gap: Float, fill: Boolean): List<RectPt> {
        val typical = ratios.sorted()[ratios.size / 2]
        val columns = (1..perPage).maxBy { c ->
            val (w, h) = box(area, c, perPage, gap)
            if (w <= 0 || h <= 0) -1f else min(w, h * typical) * min(h, w / typical)
        }
        val (w, h) = box(area, columns, perPage, gap)
        return ratios.mapIndexed { i, ratio ->
            val x = area.left + i % columns * (w + gap)
            val y = area.top + i / columns * (h + gap)
            if (fill) RectPt(x, y, x + w, y + h) else whole(ratio, RectPt(x, y, x + w, y + h))
        }
    }

    private fun box(area: RectPt, columns: Int, count: Int, gap: Float): Pair<Float, Float> {
        val lines = ceil(count / columns.toFloat()).toInt()
        return (area.width - gap * (columns - 1)) / columns to (area.height - gap * (lines - 1)) / lines
    }

    private fun whole(ratio: Float, box: RectPt): RectPt {
        val w = min(box.width, box.height * ratio)
        val h = w / ratio
        val x = box.left + (box.width - w) / 2
        val y = box.top + (box.height - h) / 2
        return RectPt(x, y, x + w, y + h)
    }

    /** Every photo in a box of one exact size, as many as the page takes. Boxes and photos are turned so that they match. */
    private fun exactSizes(ratios: List<Float>, setup: PhotoSetup, sheet: SizePt): PhotoArrangement {
        val margin = setup.marginMm * POINTS_PER_MM
        val gap = setup.gapMm * POINTS_PER_MM
        val area = RectPt(margin, margin, sheet.width - margin, sheet.height - margin)
        val short = min(setup.sizeMm.first, setup.sizeMm.second) * POINTS_PER_MM
        val long = max(setup.sizeMm.first, setup.sizeMm.second) * POINTS_PER_MM
        fun fits(w: Float, h: Float) = ((area.width + gap + 0.5f) / (w + gap)).toInt() to ((area.height + gap + 0.5f) / (h + gap)).toInt()
        val upright = fits(short, long)
        val sideways = fits(long, short)
        val turn = sideways.first * sideways.second > upright.first * upright.second
        // A size that is larger than the page is made as large as the page allows.
        val (columns, lines) = (if (turn) sideways else upright).let { it.first.coerceAtLeast(1) to it.second.coerceAtLeast(1) }
        val w = min(if (turn) long else short, area.width)
        val h = min(if (turn) short else long, area.height)
        val perPage = columns * lines
        val left = area.left + (area.width - columns * w - (columns - 1) * gap) / 2
        val top = area.top + (area.height - lines * h - (lines - 1) * gap) / 2
        val turned = HashSet<Int>()
        val places = ratios.mapIndexed { i, ratio ->
            val slot = i % perPage
            val x = left + slot % columns * (w + gap)
            val y = top + slot / columns * (h + gap)
            val against = (ratio > 1) != (w > h) && ratio != 1f && w != h
            if (against) turned += i
            val box = RectPt(x, y, x + w, y + h)
            val shown = if (setup.fillBoxes) box else whole(if (against) 1 / ratio else ratio, box)
            Place(i / perPage, (shown.left + shown.right) / 2, (shown.top + shown.bottom) / 2, shown.width, shown.height)
        }
        return PhotoArrangement(sheet, ceil(ratios.size / perPage.toFloat()).toInt(), places, turned)
    }

    private const val PHOTO_AREA_MM2 = 10_000f
}

/** A line that shows why a photo snapped into place. */
data class Guide(val vertical: Boolean, val at: Float)

/** Helps a photo that is moved by hand to line up with the page and with its neighbours. */
object Snap {

    /** Moves [place] by at most [reach] points. [gap] is the space that is kept to a neighbour. */
    fun move(place: Place, others: List<Place>, sheet: SizePt, margin: Float, gap: Float, reach: Float): Pair<Place, List<Guide>> {
        val box = place.bounds
        val near = others.filter { it.page == place.page }.map { it.bounds }
        val xs = listOf(margin, sheet.width / 2, sheet.width - margin) + near.flatMap { listOf(it.left, it.right, (it.left + it.right) / 2) }
        val ys = listOf(margin, sheet.height / 2, sheet.height - margin) + near.flatMap { listOf(it.top, it.bottom, (it.top + it.bottom) / 2) }
        val besideX = near.filter { it.top < box.bottom && box.top < it.bottom }
        val besideY = near.filter { it.left < box.right && box.left < it.right }
        val (dx, gx) = nearest(box.left, box.right, xs, besideX.map { it.right + gap }, besideX.map { it.left - gap }, reach)
        val (dy, gy) = nearest(box.top, box.bottom, ys, besideY.map { it.bottom + gap }, besideY.map { it.top - gap }, reach)
        return place.copy(x = place.x + dx, y = place.y + dy) to listOfNotNull(gx?.let { Guide(true, it) }, gy?.let { Guide(false, it) })
    }

    private fun nearest(start: Float, end: Float, lines: List<Float>, starts: List<Float>, ends: List<Float>, reach: Float): Pair<Float, Float?> {
        val moves = lines.flatMap { listOf(it - start to it, it - end to it, it - (start + end) / 2 to it) } + starts.map { it - start to it } + ends.map { it - end to it }
        val best = moves.minByOrNull { abs(it.first) } ?: return 0f to null
        return if (abs(best.first) <= reach) best.first to best.second else 0f to null
    }

    /** Straightens an angle that is nearly upright, sideways or diagonal. */
    fun angle(degrees: Float, reach: Float = 4f): Float {
        val a = ((degrees % 360) + 360) % 360
        val step = (a / 45).roundToInt() * 45f
        return if (abs(a - step) <= reach) step % 360 else a
    }
}
