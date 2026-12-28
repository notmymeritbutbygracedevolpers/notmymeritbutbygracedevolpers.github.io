package app.printnest.core.model

/** A photo on a page. [source] is the number of the file, so one file can be on the page several times. [place] is only set when it was arranged by hand. */
data class PagePhoto(val id: Long, val source: Int, val edit: PhotoEdit = PhotoEdit(), val place: Place? = null)

/** Words on a page. They always have a place of their own. The size of the letters follows the size of the box. */
data class PageWords(val id: Long, val text: String, val color: Int, val bold: Boolean, val place: Place)

/** A photo that is ready to be drawn. */
class DrawnPhoto(val id: Long, val source: Int, val place: Place, val edit: PhotoEdit)

/** One page that is ready to be drawn. The screen and the printed page are made from the same one. */
class PhotoPage(val sheet: SizePt, val setup: PhotoSetup, val photos: List<DrawnPhoto>, val words: List<PageWords>)

enum class Align { LEFT, CENTER, RIGHT, TOP, MIDDLE, BOTTOM }

/**
 * All photo pages of one print job. It never changes: every step makes a new one, so undo only has to go back to the one before.
 * [shapes] holds width divided by height of each photo file.
 */
data class PhotoProject(
    val setup: PhotoSetup = PhotoSetup(),
    val photos: List<PagePhoto> = emptyList(),
    val words: List<PageWords> = emptyList(),
    val shapes: Map<Int, Float> = emptyMap(),
    /** Pages that were added by hand. */
    val handPages: Int = 1,
) {
    val byHand: Boolean get() = setup.arrange == Arrange.FREE
    val isEmpty: Boolean get() = photos.isEmpty() && words.isEmpty()

    private val automatic: PhotoArrangement by lazy { PhotoLayout.arrange(photos.map { ratio(it) }, setup) }

    val sheet: SizePt get() = if (byHand) setup.sheet(setup.landscape ?: false) else automatic.sheet
    val pageCount: Int
        get() {
            val last = (words.map { it.place.page } + if (byHand) photos.mapNotNull { it.place?.page } else emptyList()).maxOrNull() ?: 0
            return maxOf(last + 1, if (byHand) handPages else automatic.pageCount)
        }

    fun ratio(p: PagePhoto): Float = p.edit.ratio(shapes[p.source] ?: 1f)
    fun photo(id: Long): PagePhoto? = photos.firstOrNull { it.id == id }
    fun words(id: Long): PageWords? = words.firstOrNull { it.id == id }

    /** The photos the way they are drawn: with the place and the extra turn that the layout gives them. */
    val drawn: List<DrawnPhoto> by lazy {
        photos.mapIndexed { i, p ->
            if (byHand) {
                DrawnPhoto(p.id, p.source, p.place ?: firstPlace(p, 0), p.edit)
            } else {
                val place = automatic.places[i]
                val edit = if (i in automatic.turned) p.edit.turnedRight() else p.edit
                val frame = edit.frame(shapes[p.source] ?: 1f)
                DrawnPhoto(p.id, p.source, place, if (setup.fillBoxes) edit.copy(crop = edit.crop.shapedTo(place.width / place.height, frame)) else edit)
            }
        }
    }

    fun page(number: Int): PhotoPage = PhotoPage(sheet, setup, drawn.filter { it.place.page == number }, words.filter { it.place.page == number })

    fun placeOf(id: Long): Place? = drawn.firstOrNull { it.id == id }?.place ?: words(id)?.place

    /** What is under a finger at ([x], [y]) points. The topmost thing wins. */
    fun at(page: Int, x: Float, y: Float, slack: Float = 0f): Long? {
        words.lastOrNull { it.place.page == page && it.place.contains(x, y, slack) }?.let { return it.id }
        return (drawn.lastOrNull { it.place.page == page && it.place.contains(x, y) } ?: drawn.lastOrNull { it.place.page == page && it.place.contains(x, y, slack) })?.id
    }

    // ---- Changes ----

    private fun freeId(): Long = ((photos.map { it.id } + words.map { it.id }).maxOrNull() ?: 0) + 1

    /** Adds photo files. [files] holds their shapes. On a page that is arranged by hand they land on [page], a little apart. */
    fun adding(files: List<Pair<Int, Float>>, page: Int): PhotoProject {
        var next = copy(shapes = shapes + files)
        for ((source, _) in files) {
            val photo = PagePhoto(next.freeId(), source)
            next = next.copy(photos = next.photos + if (byHand) photo.copy(place = next.firstPlace(photo, page)) else photo)
        }
        return next
    }

    private fun firstPlace(p: PagePhoto, page: Int): Place {
        val step = photos.count { it.place?.page == page } % CASCADE * CASCADE_PT
        val area = sheet.width * sheet.height * FIRST_SHARE
        val ratio = ratio(p)
        val width = minOf(kotlin.math.sqrt(area * ratio), sheet.width * 0.8f)
        return Place(page, sheet.width / 2 + step, sheet.height / 2 + step, width, width / ratio)
    }

    /** Goes on by hand, starting from what is on the pages now. */
    fun byHand(): PhotoProject {
        if (byHand) return this
        return copy(
            setup = setup.copy(arrange = Arrange.FREE, landscape = sheet.width > sheet.height, fillBoxes = false),
            photos = photos.map { p -> drawn.first { it.id == p.id }.let { p.copy(edit = it.edit, place = it.place) } }, handPages = pageCount,
        )
    }

    /** A new page set-up. Photos that were arranged by hand move along when the paper changes. */
    fun with(next: PhotoSetup): PhotoProject {
        if (next.arrange != Arrange.FREE) {
            // By hand, the paper lies one way. An automatic layout may choose again.
            return copy(setup = if (byHand) next.copy(landscape = null) else next, photos = photos.map { it.copy(place = null) })
        }
        if (!byHand) return byHand().with(next)
        val from = sheet
        val to = next.sheet(next.landscape ?: false)
        if (from == to) return copy(setup = next)
        val scale = minOf(to.width / from.width, to.height / from.height)
        fun move(p: Place) = p.copy(x = to.width / 2 + (p.x - from.width / 2) * scale, y = to.height / 2 + (p.y - from.height / 2) * scale, width = p.width * scale, height = p.height * scale)
        return copy(setup = next, photos = photos.map { it.copy(place = it.place?.let(::move)) }, words = words.map { it.copy(place = move(it.place)) })
    }

    fun placing(id: Long, place: Place): PhotoProject {
        val inside = place.within(sheet)
        return copy(photos = photos.map { if (it.id == id) it.copy(place = inside) else it }, words = words.map { if (it.id == id) it.copy(place = inside) else it })
    }

    /** A new crop, turn or colour. A photo that was placed by hand keeps its middle and its size, and gets the new shape. */
    fun editing(id: Long, edit: PhotoEdit): PhotoProject = copy(
        photos = photos.map { p ->
            if (p.id != id) return@map p
            val changed = p.copy(edit = edit)
            val old = p.place ?: return@map changed
            val ratio = ratio(changed)
            val area = old.width * old.height
            val width = kotlin.math.sqrt(area * ratio)
            if (ratio(p) == ratio) changed else changed.copy(place = old.copy(width = width, height = width / ratio))
        },
    )

    /** Another picture of the same thing takes the place of a photo, for example the one without its background. */
    fun sourcing(id: Long, source: Int, shape: Float): PhotoProject = copy(photos = photos.map { if (it.id == id) it.copy(source = source) else it }, shapes = shapes + (source to shape))

    fun removing(id: Long): PhotoProject = copy(photos = photos.filter { it.id != id }, words = words.filter { it.id != id })

    fun copying(id: Long): PhotoProject {
        val shift = CASCADE_PT
        photo(id)?.let { p ->
            val twin = p.copy(id = freeId(), place = p.place?.let { it.copy(x = it.x + shift, y = it.y + shift).within(sheet) })
            return copy(photos = photos.flatMap { if (it.id == id) listOf(it, twin) else listOf(it) })
        }
        return words(id)?.let { w -> copy(words = words + w.copy(id = freeId(), place = w.place.copy(y = w.place.y + w.place.height * 1.2f).within(sheet))) } ?: this
    }

    /** Two photos change places. Used when a photo is dragged onto another one in an automatic layout. */
    fun swapping(a: Long, b: Long): PhotoProject {
        val i = photos.indexOfFirst { it.id == a }
        val j = photos.indexOfFirst { it.id == b }
        if (i < 0 || j < 0 || i == j) return this
        return copy(photos = photos.toMutableList().also { it[i] = photos[j]; it[j] = photos[i] })
    }

    fun toFront(id: Long): PhotoProject = copy(photos = photos.filter { it.id != id } + photos.filter { it.id == id })
    fun toBack(id: Long): PhotoProject = copy(photos = photos.filter { it.id == id } + photos.filter { it.id != id })

    /** Lines a photo up with the margins or the middle of the page. */
    fun aligning(id: Long, to: Align): PhotoProject {
        val place = placeOf(id) ?: return this
        val box = place.bounds
        val margin = setup.marginMm * POINTS_PER_MM
        val moved = when (to) {
            Align.LEFT -> place.copy(x = margin + box.width / 2)
            Align.CENTER -> place.copy(x = sheet.width / 2)
            Align.RIGHT -> place.copy(x = sheet.width - margin - box.width / 2)
            Align.TOP -> place.copy(y = margin + box.height / 2)
            Align.MIDDLE -> place.copy(y = sheet.height / 2)
            Align.BOTTOM -> place.copy(y = sheet.height - margin - box.height / 2)
        }
        return placing(id, moved)
    }

    /** Gives a photo an exact width in millimetres. The height follows from its shape. */
    fun widening(id: Long, widthMm: Float): PhotoProject {
        val place = placeOf(id) ?: return this
        return placing(id, place.scaled(widthMm * POINTS_PER_MM / place.width))
    }

    fun saying(text: String, color: Int, bold: Boolean, page: Int, shape: Float): PhotoProject {
        val width = minOf(sheet.width * 0.6f, WORDS_HEIGHT_PT * shape)
        return copy(words = words + PageWords(freeId(), text, color, bold, Place(page, sheet.width / 2, sheet.height * 0.12f, width, width / shape)))
    }

    /** Other words in the same place. The letters keep their size, so the box follows the new shape. */
    fun rewording(id: Long, text: String, color: Int, bold: Boolean, lineHeight: Float, shape: Float): PhotoProject = copy(
        words = words.map { w -> if (w.id == id) w.copy(text = text, color = color, bold = bold, place = w.place.copy(width = lineHeight * shape, height = lineHeight)) else w },
    )

    fun addingPage(): PhotoProject = byHand().let { it.copy(handPages = it.pageCount + 1) }

    private companion object {
        const val CASCADE = 6
        const val CASCADE_PT = 17f
        const val FIRST_SHARE = 0.16f
        const val WORDS_HEIGHT_PT = 40f
    }
}
