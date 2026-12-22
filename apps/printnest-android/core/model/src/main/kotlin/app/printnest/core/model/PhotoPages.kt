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
            val x = dx.coerceIn(-left, 1 - right)
            val y = dy.coerceIn(-top, 1 - bottom)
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
        return CropBox(
            if (sideX < 0) (left + dx).coerceIn(0f, right - LEAST) else left, if (sideY < 0) (top + dy).coerceIn(0f, bottom - LEAST) else top,
            if (sideX > 0) (right + dx).coerceIn(left + LEAST, 1f) else right, if (sideY > 0) (bottom + dy).coerceIn(top + LEAST, 1f) else bottom,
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
        // Upright paper wins unless sideways paper is clearly better.
        return shapes.map { onSheet(ratios, setup, setup.sheet(it)) }.reduce { best, next -> if (score(next, ratios) > score(best, ratios) * 1.05f) next else best }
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
        return areas.sum() / a.pageCount * (areas.min() / areas.average().toFloat()).pow(0.35f)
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
            val boxes = if (setup.arrange == Arrange.GRID) grid(part, sizes[0], area, gap, setup.fillBoxes) else rows(part, area, gap, if (fewer) tallest else Float.MAX_VALUE)
            if (page == 0) tallest = boxes.maxOf { max(it.height, it.width) }
            boxes.forEach { places += Place(page, (it.left + it.right) / 2, (it.top + it.bottom) / 2, it.width, it.height) }
        }
        return PhotoArrangement(sheet, sizes.size, places, turned)
    }

    /**
     * Whole photos side by side. The photos of a row have the same height and fill the width together, so there is
     * nothing between them but the gap, and nothing is cut off. Columns are tried as well.
     */
    private fun rows(ratios: List<Float>, area: RectPt, gap: Float, longest: Float): List<RectPt> {
        var best: List<RectPt> = emptyList()
        var most = -1f
        for (order in orders(ratios)) for (upright in listOf(true, false)) {
            val shapes = order.map { if (upright) ratios[it] else 1 / ratios[it] }
            val width = if (upright) area.width else area.height
            val height = if (upright) area.height else area.width
            for (count in 1..ratios.size) {
                val boxes = stack(shapes, breaks(shapes, count), width, height, gap, longest)
                val areas = boxes.map { it.width * it.height }
                val value = areas.sum() * (areas.min() / areas.average().toFloat()).pow(0.35f)
                // The next best idea has to be clearly better, so photos keep their order and stand in rows where possible.
                if (value > most * 1.03f) {
                    most = value
                    val placed = if (upright) boxes else boxes.map { RectPt(it.top, it.left, it.bottom, it.right) }
                    best = ratios.indices.map { placed[order.indexOf(it)] }
                }
            }
        }
        return best.map { RectPt(it.left + area.left, it.top + area.top, it.right + area.left, it.bottom + area.top) }
    }

    /** The order of the user first, then wide photos together, and wide ones mixed with narrow ones. */
    private fun orders(ratios: List<Float>): List<List<Int>> {
        val sorted = ratios.indices.sortedBy { ratios[it] }
        val mixed = sorted.indices.map { i -> if (i % 2 == 0) sorted[i / 2] else sorted[sorted.size - 1 - i / 2] }
        return listOf(ratios.indices.toList(), sorted, mixed).distinct()
    }

    /** Cuts the photos into [count] lines whose widths are as even as possible, in their order. Returns where each line ends. */
    private fun breaks(shapes: List<Float>, count: Int): List<Int> {
        val n = shapes.size
        val sums = shapes.runningFold(0f) { a, b -> a + b }
        val target = sums[n] / count
        val cost = Array(count + 1) { FloatArray(n + 1) { Float.MAX_VALUE } }
        val from = Array(count + 1) { IntArray(n + 1) }
        cost[0][0] = 0f
        for (line in 1..count) for (end in line..n) for (start in line - 1 until end) {
            if (cost[line - 1][start] == Float.MAX_VALUE) continue
            val off = sums[end] - sums[start] - target
            val c = cost[line - 1][start] + off * off
            if (c < cost[line][end]) {
                cost[line][end] = c
                from[line][end] = start
            }
        }
        val ends = ArrayDeque<Int>()
        var end = n
        for (line in count downTo 1) {
            ends.addFirst(end)
            end = from[line][end]
        }
        return ends
    }

    private fun stack(shapes: List<Float>, ends: List<Int>, width: Float, height: Float, gap: Float, longest: Float): List<RectPt> {
        var first = 0
        val lines = ends.map { end -> (first until end).also { first = end } }
        val natural = lines.map { line ->
            val sum = line.sumOf { shapes[it].toDouble() }.toFloat()
            val limit = longest / max(1f, line.maxOf { shapes[it] })
            min(limit, (width - gap * (line.count() - 1)).coerceAtLeast(1f) / sum)
        }
        val room = (height - gap * (lines.size - 1)).coerceAtLeast(1f)
        val shrink = min(1f, room / natural.sum())
        var y = (height - natural.sum() * shrink - gap * (lines.size - 1)).coerceAtLeast(0f) / 2
        return lines.flatMapIndexed { i, line ->
            val h = natural[i] * shrink
            var x = (width - line.sumOf { (shapes[it] * h).toDouble() }.toFloat() - gap * (line.count() - 1)) / 2
            val top = y
            y += h + gap
            line.map { index ->
                val w = shapes[index] * h
                RectPt(x, top, x + w, top + h).also { x += w + gap }
            }
        }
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
