package app.printnest.core.model

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class SizePt(val width: Float, val height: Float)

data class RectPt(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** x' = a*x + c*y + tx, y' = b*x + d*y + ty. Origin is top left, y points down. */
data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
    fun mapX(x: Float, y: Float): Float = a * x + c * y + tx
    fun mapY(x: Float, y: Float): Float = b * x + d * y + ty

    /** Applies this transform first and [next] second. */
    fun then(next: Affine): Affine = Affine(
        a = next.a * a + next.c * b,
        b = next.b * a + next.d * b,
        c = next.a * c + next.c * d,
        d = next.b * c + next.d * d,
        tx = next.a * tx + next.c * ty + next.tx,
        ty = next.b * tx + next.d * ty + next.ty,
    )

    companion object {
        fun scale(s: Float): Affine = Affine(s, 0f, 0f, s, 0f, 0f)
        fun scale(x: Float, y: Float): Affine = Affine(x, 0f, 0f, y, 0f, 0f)
        fun translate(x: Float, y: Float): Affine = Affine(1f, 0f, 0f, 1f, x, y)

        /** Clockwise, because y points down. */
        fun rotate(degrees: Float): Affine {
            val a = Math.toRadians(degrees.toDouble())
            val c = kotlin.math.cos(a).toFloat()
            val s = kotlin.math.sin(a).toFloat()
            return Affine(c, s, -s, c, 0f, 0f)
        }
    }
}

/** One source page drawn on a sheet: [transform] maps source points to sheet points, limited to [clip]. */
data class Placement(val pageIndex: Int, val transform: Affine, val clip: RectPt)

/** One printed side. [size] is the logical size, so a landscape side is wider than it is tall. */
data class SheetSide(
    val size: SizePt,
    val placements: List<Placement>,
    val cellBorders: List<RectPt> = emptyList(),
) {
    val isLandscape: Boolean get() = size.width > size.height
    val isBlank: Boolean get() = placements.isEmpty()

    companion object {
        fun blankLike(other: SheetSide): SheetSide = SheetSide(other.size, emptyList())
    }
}

/**
 * Places source pages on sheets. Preview, raster output and PDF output all use this one result,
 * so what is shown is what is printed.
 */
object LayoutEngine {

    fun layout(sourcePages: List<SizePt>, settings: PrintSettings): List<SheetSide> {
        val pages = selectPages(sourcePages.size, settings)
        if (pages.isEmpty()) return emptyList()
        return when {
            settings.paper.isRoll -> pages.map { rollSide(it, sourcePages[it], settings) }
            settings.posterGrid > 1 -> pages.flatMap { poster(it, sourcePages[it], settings) }
            settings.booklet -> booklet(pages, sourcePages, settings)
            else -> pages.chunked(settings.pagesPerSheet.coerceAtLeast(1)).map { nUpSide(it, sourcePages, settings) }
        }
    }

    /** Page selection in print order, zero-based. Invalid ranges give an empty list. */
    fun selectPages(pageCount: Int, settings: PrintSettings): List<Int> {
        val parsed = PageRange.parse(settings.pageRange, pageCount)
        if (parsed !is PageRangeResult.Valid) return emptyList()
        val filtered = when (settings.pageFilter) {
            PageFilter.ALL -> parsed.pages
            PageFilter.ODD -> parsed.pages.filter { it % 2 == 0 }
            PageFilter.EVEN -> parsed.pages.filter { it % 2 == 1 }
        }
        return if (settings.reverseOrder) filtered.reversed() else filtered
    }

    fun gridFor(pagesPerSheet: Int, landscape: Boolean): Pair<Int, Int> = when (pagesPerSheet) {
        2 -> if (landscape) 2 to 1 else 1 to 2
        4 -> 2 to 2
        6 -> if (landscape) 3 to 2 else 2 to 3
        9 -> 3 to 3
        16 -> 4 to 4
        else -> 1 to 1
    }

    private fun nUpSide(pages: List<Int>, sizes: List<SizePt>, settings: PrintSettings): SheetSide {
        val landscape = resolveLandscape(pages.map { sizes[it] }, settings)
        val sheet = sheetSize(settings, landscape)
        val area = printableArea(sheet, settings)
        val (cols, rows) = gridFor(settings.pagesPerSheet, landscape)
        val gap = if (settings.pagesPerSheet > 1) CELL_GAP_PT else 0f
        val cellW = (area.width - gap * (cols - 1)) / cols
        val cellH = (area.height - gap * (rows - 1)) / rows
        val placements = ArrayList<Placement>(pages.size)
        val borders = ArrayList<RectPt>()
        pages.forEachIndexed { i, page ->
            val left = area.left + (i % cols) * (cellW + gap)
            val top = area.top + (i / cols) * (cellH + gap)
            val cell = RectPt(left, top, left + cellW, top + cellH)
            placements += place(page, sizes[page], cell, settings)
            if (settings.pageBorders) borders += cell
        }
        return SheetSide(sheet, placements, borders)
    }

    /** With AUTO, picks the orientation that prints the pages larger. Portrait wins a tie. */
    private fun resolveLandscape(pages: List<SizePt>, settings: PrintSettings): Boolean =
        when (settings.orientation) {
            Orientation.PORTRAIT -> false
            Orientation.LANDSCAPE -> true
            Orientation.AUTO -> {
                fun score(landscape: Boolean): Float {
                    val area = printableArea(sheetSize(settings, landscape), settings)
                    val (cols, rows) = gridFor(settings.pagesPerSheet, landscape)
                    val w = area.width / cols
                    val h = area.height / rows
                    return pages.minOf { min(w / it.width, h / it.height) }
                }
                score(true) > score(false) * 1.001f
            }
        }

    private fun sheetSize(settings: PrintSettings, landscape: Boolean): SizePt {
        val w = settings.paper.widthPt
        val h = settings.paper.heightPt
        val short = min(w, h)
        val long = max(w, h)
        return if (landscape) SizePt(long, short) else SizePt(short, long)
    }

    private fun printableArea(sheet: SizePt, settings: PrintSettings): RectPt {
        val m = if (settings.borderless) Margins.NONE else settings.margins
        val left = m.leftMm * POINTS_PER_MM
        val top = m.topMm * POINTS_PER_MM
        val right = sheet.width - m.rightMm * POINTS_PER_MM
        val bottom = sheet.height - m.bottomMm * POINTS_PER_MM
        // Margins that leave nothing to print on fall back to the whole sheet.
        if (right - left < MIN_AREA_PT || bottom - top < MIN_AREA_PT) return RectPt(0f, 0f, sheet.width, sheet.height)
        return RectPt(left, top, right, bottom)
    }

    private fun place(page: Int, size: SizePt, cell: RectPt, settings: PrintSettings): Placement {
        val fit = min(cell.width / size.width, cell.height / size.height)
        val fill = max(cell.width / size.width, cell.height / size.height)
        val scale = when (settings.scaling) {
            Scaling.FIT -> fit
            Scaling.FILL -> fill
            Scaling.ACTUAL -> 1f
            Scaling.CUSTOM -> settings.customScalePercent.coerceIn(MIN_SCALE, MAX_SCALE) / 100f
        }
        val x = cell.left + (cell.width - size.width * scale) / 2f
        val y = cell.top + (cell.height - size.height * scale) / 2f
        return Placement(page, Affine(scale, 0f, 0f, scale, x, y), cell)
    }

    private fun rollSide(page: Int, size: SizePt, settings: PrintSettings): SheetSide {
        val width = settings.paper.widthPt
        val scale = width / size.width
        val height = size.height * scale
        return SheetSide(
            SizePt(width, height),
            listOf(Placement(page, Affine.scale(scale), RectPt(0f, 0f, width, height))),
        )
    }

    /** One page across grid x grid sheets, with an overlap strip for gluing. */
    private fun poster(page: Int, size: SizePt, settings: PrintSettings): List<SheetSide> {
        val grid = settings.posterGrid.coerceIn(2, MAX_POSTER_GRID)
        val landscape = when (settings.orientation) {
            Orientation.PORTRAIT -> false
            Orientation.LANDSCAPE -> true
            Orientation.AUTO -> size.width > size.height
        }
        val sheet = sheetSize(settings, landscape)
        val area = printableArea(sheet, settings)
        val stepX = area.width - POSTER_OVERLAP_PT
        val stepY = area.height - POSTER_OVERLAP_PT
        val totalW = stepX * grid + POSTER_OVERLAP_PT
        val totalH = stepY * grid + POSTER_OVERLAP_PT
        val scale = min(totalW / size.width, totalH / size.height)
        val offsetX = (totalW - size.width * scale) / 2f
        val offsetY = (totalH - size.height * scale) / 2f
        val sides = ArrayList<SheetSide>(grid * grid)
        for (row in 0 until grid) {
            for (col in 0 until grid) {
                val tx = area.left + offsetX - col * stepX
                val ty = area.top + offsetY - row * stepY
                sides += SheetSide(
                    sheet,
                    listOf(Placement(page, Affine(scale, 0f, 0f, scale, tx, ty), area)),
                    if (settings.pageBorders) listOf(area) else emptyList(),
                )
            }
        }
        return sides
    }

    /**
     * Saddle-stitch booklet: two pages per side, ordered so the folded stack reads in sequence.
     * Print it double-sided on the short edge.
     */
    private fun booklet(pages: List<Int>, sizes: List<SizePt>, settings: PrintSettings): List<SheetSide> {
        val total = ceil(pages.size / 4.0).toInt() * 4
        val padded = List(total) { pages.getOrNull(it) }
        val sheet = sheetSize(settings, landscape = true)
        val area = printableArea(sheet, settings)
        val half = area.width / 2f
        val leftCell = RectPt(area.left, area.top, area.left + half, area.bottom)
        val rightCell = RectPt(area.left + half, area.top, area.right, area.bottom)
        return bookletOrder(total).map { (left, right) ->
            val placements = buildList {
                padded[left]?.let { add(place(it, sizes[it], leftCell, settings.copy(scaling = Scaling.FIT))) }
                padded[right]?.let { add(place(it, sizes[it], rightCell, settings.copy(scaling = Scaling.FIT))) }
            }
            SheetSide(sheet, placements, if (settings.pageBorders) listOf(leftCell, rightCell) else emptyList())
        }
    }

    /** Left and right page positions for each side. [total] must be a multiple of four. */
    fun bookletOrder(total: Int): List<Pair<Int, Int>> = buildList {
        var low = 0
        var high = total - 1
        while (low < high) {
            add(high to low)
            add(low + 1 to high - 1)
            low += 2
            high -= 2
        }
    }

    /**
     * Expands sides for copies. Null means a blank back side, which keeps the next copy
     * from starting on the back of the previous one.
     */
    fun expandCopies(sideCount: Int, copies: Int, collate: Boolean, duplex: Duplex): List<Int?> {
        if (sideCount == 0) return emptyList()
        val twoSided = duplex != Duplex.NONE
        val base: List<Int?> = (0 until sideCount).toList().let { if (twoSided && sideCount % 2 == 1 && copies > 1) it + null else it }
        if (copies <= 1) return base
        if (collate) return List(copies) { base }.flatten()
        val unit = if (twoSided) 2 else 1
        return base.chunked(unit).flatMap { sheet -> List(copies) { sheet }.flatten() }
    }

    private const val CELL_GAP_PT = 6f
    private const val MIN_AREA_PT = 20f
    private const val MIN_SCALE = 10
    private const val MAX_SCALE = 400
    private const val POSTER_OVERLAP_PT = 28f
    const val MAX_POSTER_GRID = 4
}
