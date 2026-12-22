package app.printnest.core.model

enum class Orientation { AUTO, PORTRAIT, LANDSCAPE }

enum class ColorMode { COLOR, MONO }

enum class Duplex { NONE, LONG_EDGE, SHORT_EDGE }

enum class Quality(val ippValue: Int) { DRAFT(3), NORMAL(4), HIGH(5) }

/** How a source page is sized inside its cell on the sheet. */
enum class Scaling { FIT, FILL, ACTUAL, CUSTOM }

enum class PageFilter { ALL, ODD, EVEN }

enum class Dither { THRESHOLD, FLOYD_STEINBERG, ORDERED }

data class Margins(val leftMm: Float, val topMm: Float, val rightMm: Float, val bottomMm: Float) {
    fun atLeast(mm: Float): Margins = Margins(maxOf(leftMm, mm), maxOf(topMm, mm), maxOf(rightMm, mm), maxOf(bottomMm, mm))

    companion object {
        fun all(mm: Float): Margins = Margins(mm, mm, mm, mm)
        val NONE: Margins = all(0f)
        val DEFAULT: Margins = all(6.4f)
    }
}

data class PrintSettings(
    val paper: PaperSize = Papers.A4,
    val copies: Int = 1,
    val collate: Boolean = true,
    /** Blank means every page. Otherwise text such as `1-3,5`. */
    val pageRange: String = "",
    val pageFilter: PageFilter = PageFilter.ALL,
    val reverseOrder: Boolean = false,
    val orientation: Orientation = Orientation.AUTO,
    val color: ColorMode = ColorMode.COLOR,
    val duplex: Duplex = Duplex.NONE,
    val borderless: Boolean = false,
    val margins: Margins = Margins.DEFAULT,
    val quality: Quality = Quality.NORMAL,
    val tray: String? = null,
    val mediaType: String? = null,
    val pagesPerSheet: Int = 1,
    val scaling: Scaling = Scaling.FIT,
    val customScalePercent: Int = 100,
    /** 1 is off. 2 prints one page across 2 x 2 sheets, 3 across 3 x 3. */
    val posterGrid: Int = 1,
    val booklet: Boolean = false,
    val pageBorders: Boolean = false,
    val dither: Dither = Dither.FLOYD_STEINBERG,
    val threshold: Int = 140,
) {
    /** True when the original document can be sent untouched and the printer does the rest. */
    fun keepsOriginalLayout(): Boolean =
        pagesPerSheet == 1 && !booklet && posterGrid == 1 && scaling == Scaling.FIT && !pageBorders &&
            !reverseOrder && pageFilter == PageFilter.ALL && orientation == Orientation.AUTO

    /**
     * Settings for a page that was made for one paper size, such as a photo page or a sheet of labels. It goes on
     * that paper as it is: one millimetre stays one millimetre. On other paper it is made to fit.
     */
    fun asMade(page: SizePt, papers: List<PaperSize>): PrintSettings {
        val upright = PaperSize("", "", minOf(page.width, page.height) / POINTS_PER_MM, maxOf(page.width, page.height) / POINTS_PER_MM, "")
        val same = papers.firstOrNull { it.sameSizeAs(upright) } ?: Papers.all.firstOrNull { it.sameSizeAs(upright) && papers.isEmpty() }
        val plain = copy(pagesPerSheet = 1, booklet = false, posterGrid = 1, pageBorders = false, orientation = Orientation.AUTO, borderless = false)
        return if (same == null) plain.copy(scaling = Scaling.FIT) else plain.copy(paper = same, scaling = Scaling.ACTUAL, margins = Margins.NONE)
    }

    /** What is worth keeping from a job with such a page for the next ordinary document: everything but the page setup. */
    fun withoutPageSetup(before: PrintSettings?): PrintSettings {
        val usual = before ?: PrintSettings()
        return usual.copy(color = color, quality = quality)
    }

    companion object {
        val PAGES_PER_SHEET: List<Int> = listOf(1, 2, 4, 6, 9, 16)
        const val MAX_COPIES = 99
    }
}
