package app.printnest.core.design

/** Where something lies on the page, in millimetres, turned around its middle. */
data class Frame(val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float = 0f) {
    val box: Box get() = Box(x, y, w, h)
    val cx: Float get() = x + w / 2
    val cy: Float get() = y + h / 2

    fun moved(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)

    /** Grows or shrinks around the middle. */
    fun scaled(by: Float): Frame = copy(x = cx - w * by / 2, y = cy - h * by / 2, w = w * by, h = h * by)

    /** True when the point lies inside, with [slack] millimetres to spare for a finger. */
    fun holds(px: Float, py: Float, slack: Float = 0f): Boolean {
        val p = Turn.rotate(-angle, cx, cy).apply(Spot(px, py))
        return p.x >= x - slack && p.x <= x + w + slack && p.y >= y - slack && p.y <= y + h + slack
    }
}

/** A colour, or a run from one colour to the next. The direction 0 goes from left to right, 90 from top to bottom. */
data class Paint(val colors: List<Int>, val direction: Float = 90f, val round: Boolean = false) {
    constructor(color: Int) : this(listOf(color))

    fun ink(b: Box): Ink {
        if (colors.size < 2) return Ink.Plain(colors.firstOrNull() ?: Tint.CLEAR)
        val stops = colors.mapIndexed { i, c -> Stop(i / (colors.size - 1f), c) }
        if (round) return Ink.Radial(Spot(b.cx, b.cy), maxOf(b.w, b.h) / 2 * 1.2f, stops)
        val half = (kotlin.math.abs(cosine(direction)) * b.w + kotlin.math.abs(sine(direction)) * b.h) / 2
        return Ink.Linear(polar(b.cx, b.cy, -half, direction), polar(b.cx, b.cy, half, direction), stops)
    }
}

/** What lies around letters. All of it is made of lines, so that it stays sharp on paper. */
enum class TextEffect(val label: String) { NONE("Plain"), SHADOW("Soft shadow"), GLOW("Glow"), LIFT("Raised"), DOUBLE("Double line") }

data class TextLook(
    val face: Face = Face.INTER, val size: Float = 5f, val paint: Paint = Paint(Tint.BLACK), val align: Side = Side.MIDDLE, val vertical: Side = Side.MIDDLE,
    val line: Float = 1.25f, val spacing: Float = 0f, val wrap: Boolean = true, val outline: Int = 0, val outlineWidth: Float = 0f, val shade: Int = 0, val capitals: Boolean = false,
    val effect: TextEffect = TextEffect.NONE, val effectColor: Int = 0,
)

enum class PhotoShape(val label: String) { BOX("Square"), ROUND("Round corners"), OVAL("Oval"), ARCH("Arch"), HEART("Heart"), HEXAGON("Hexagon") }

enum class FormShape { BOX, OVAL, LINE }

sealed interface Item {
    val id: Int
    val frame: Frame

    /** What the user calls this part, for example "Name". Parts without a role do not show up in the form. */
    val role: String
    val opacity: Float

    /** Parts of the background cannot be picked with a finger. */
    val fixed: Boolean

    fun at(frame: Frame): Item
    fun numbered(id: Int): Item
    fun faded(opacity: Float): Item
    fun locked(on: Boolean): Item
}

data class TextItem(override val id: Int, override val frame: Frame, val text: String, val look: TextLook, override val role: String = "", override val opacity: Float = 1f, override val fixed: Boolean = false) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

data class PhotoItem(
    override val id: Int, override val frame: Frame, val photo: String = "", val crop: Crop = Crop(), val shape: PhotoShape = PhotoShape.BOX, val radius: Float = 0f, val border: Paint = Paint(Tint.WHITE), val borderWidth: Float = 0f,
    override val role: String = "Photo", override val opacity: Float = 1f, override val fixed: Boolean = false, val look: String = "", val cutLine: Boolean = false,
    /** A picture of a real frame around the photo. The photo then has the shape of its opening. */
    val rim: Rim? = null,
) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

data class FormItem(
    override val id: Int, override val frame: Frame, val form: FormShape = FormShape.BOX, val paint: Paint? = null, val line: Int = 0, val lineWidth: Float = 0f, val radius: Float = 0f, val dashed: Boolean = false,
    override val role: String = "", override val opacity: Float = 1f, override val fixed: Boolean = false,
) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

/** A drawing from the collection of ornaments in up to three colours. */
data class ArtItem(override val id: Int, override val frame: Frame, val art: Ornament, val colors: List<Int>, override val role: String = "", override val opacity: Float = 1f, override val fixed: Boolean = false) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

/**
 * A picture that is laid on the page with everything around it see-through: flowers, a candle, a frame of its own, or a
 * whole background. [cover] fills the place and cuts off what is too much. [flip] shows it as in a mirror. [hue] turns its
 * colours around, so that red roses can become pink or blue ones.
 */
data class PictureItem(
    override val id: Int, override val frame: Frame, val picture: String, val cover: Boolean = false, val flip: Boolean = false, val hue: Int = 0, override val role: String = "", override val opacity: Float = 1f, override val fixed: Boolean = false,
) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

enum class CodeShape(val label: String) { QR("QR code"), BARS("Barcode") }

data class CodeItem(override val id: Int, override val frame: Frame, val text: String, val code: CodeShape = CodeShape.QR, val color: Int = Tint.BLACK, override val role: String = "Code", override val opacity: Float = 1f, override val fixed: Boolean = false) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

/** Something that happens on a day of the calendar. A [year] of zero means every year. */
data class DayNote(val month: Int, val day: Int, val text: String, val color: Int, val year: Int = 0, val mark: DayMark = DayMark.CIRCLE) {
    fun fits(y: Int, m: Int, d: Int) = month == m && day == d && (year == 0 || year == y)
}

enum class DayMark(val label: String) { CIRCLE("Circle"), DOT("Dot"), BOX("Box"), HEART("Heart"), STAR("Star") }

enum class GridLines { NONE, ROWS, ALL, BOXES }

data class MonthLook(
    val face: Face = Face.INTER_BOLD, val headFace: Face = Face.INTER_BOLD, val ink: Int = Tint.BLACK, val head: Int = Tint.BLACK, val sunday: Int = 0xFFD32F2F.toInt(), val saturday: Int = 0,
    val headFill: Int = 0, val lines: GridLines = GridLines.NONE, val line: Int = 0x33000000, val cell: Int = 0, val radius: Float = 0f, val corner: Boolean = false, val size: Float = 0.5f, val headLetters: Int = 3, val others: Boolean = false,
)

/** The days of one month. [corner] numbers leave room in each box to write by hand. */
data class MonthItem(
    override val id: Int, override val frame: Frame, val year: Int, val month: Int, val look: MonthLook, val weekStart: Int = 7, override val role: String = "Dates", override val opacity: Float = 1f, override val fixed: Boolean = false,
) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

/** The list of what happens in a month, taken from the notes of the design. */
data class LegendItem(override val id: Int, override val frame: Frame, val year: Int, val month: Int, val look: TextLook, override val role: String = "List of days", override val opacity: Float = 1f, override val fixed: Boolean = false) : Item {
    override fun at(frame: Frame) = copy(frame = frame)
    override fun numbered(id: Int) = copy(id = id)
    override fun faded(opacity: Float) = copy(opacity = opacity)
    override fun locked(on: Boolean) = copy(fixed = on)
}

data class DesignPage(val items: List<Item>, val paper: Paint = Paint(Tint.WHITE)) {
    fun with(item: Item): DesignPage = copy(items = items.map { if (it.id == item.id) item else it })

    /** Puts a part at another height: 0 is at the very back. */
    fun layered(id: Int, to: Int): DesignPage {
        val item = item(id) ?: return this
        return copy(items = items.filter { it.id != id }.toMutableList().apply { add(to.coerceIn(0, size), item) })
    }

    fun item(id: Int): Item? = items.firstOrNull { it.id == id }
    val nextId: Int get() = (items.maxOfOrNull { it.id } ?: 0) + 1
}

/** Something to print: pages of one size with texts, photos and drawings. */
data class Design(val name: String, val width: Float, val height: Float, val pages: List<DesignPage>, val notes: List<DayNote> = emptyList(), val template: String = "") {
    /** The names of all pictures that the user has put in. Those that come with the app are not among them. */
    val photos: Set<String> get() = pages.flatMap { p -> p.items.flatMap { i -> when (i) { is PhotoItem -> listOf(i.photo, i.rim?.picture.orEmpty()); is PictureItem -> listOf(i.picture); else -> emptyList() } } }.filter { it.isNotEmpty() && !Reals.isBuiltIn(it) }.toSet()

    fun edit(page: Int, change: (DesignPage) -> DesignPage): Design = copy(pages = pages.mapIndexed { i, p -> if (i == page) change(p) else p })

    /** Passport photos and copies of cards: parts with the same name are the same thing several times. */
    val hasCopies: Boolean get() = template.removeSuffix(ALONE).let { it == "passport" || it.startsWith("card-") }

    /** Whether a change of one copy changes all of them. Two people can share a sheet when it is off. */
    val inStep: Boolean get() = hasCopies && !template.endsWith(ALONE)

    fun inStep(on: Boolean): Design = if (hasCopies) copy(template = template.removeSuffix(ALONE) + if (on) "" else ALONE) else this

    /** Puts the changed [item] on a page. Copies that are in step take over everything but its place. */
    fun edit(page: Int, item: Item): Design {
        val own = edit(page) { it.with(item) }
        return if (!inStep || item.role.isEmpty()) own else own.copy(pages = own.pages.map { p -> p.copy(items = p.items.map { if (it.role == item.role) follow(it, item) else it }) })
    }

    /** Puts photos into the places that are still empty, page by page. Places with the same name get the same photo when the copies are in step. */
    fun filled(photos: List<String>): Design {
        if (photos.isEmpty()) return this
        var next = 0
        val byRole = HashMap<String, String>()
        return photos { item ->
            val name = if (inStep) byRole.getOrPut(item.role) { photos.getOrNull(next++).orEmpty() } else photos.getOrNull(next++).orEmpty()
            if (name.isEmpty()) item else item.copy(photo = name)
        }
    }

    /** Puts each photo into the empty place that has its name, such as the front of a card. What has no place comes back. */
    fun placed(photos: List<Pair<String, String>>): Pair<Design, List<String>> {
        val left = photos.toMutableList()
        val full = photos { item ->
            val at = left.indexOfFirst { it.first == item.role }.takeIf { it >= 0 } ?: left.indexOfFirst { item.role.startsWith(it.first) }
            if (at < 0) item else item.copy(photo = left.removeAt(at).second)
        }
        return full to left.map { it.second }
    }

    private fun photos(empty: (PhotoItem) -> PhotoItem): Design = copy(pages = pages.map { p -> p.copy(items = p.items.map { if (it is PhotoItem && it.photo.isEmpty()) empty(it) else it }) })

    private fun follow(copy: Item, item: Item): Item = when {
        copy is TextItem && item is TextItem -> copy.copy(text = item.text, look = item.look)
        copy is PhotoItem && item is PhotoItem -> copy.copy(photo = item.photo, crop = item.crop, shape = item.shape, border = item.border, borderWidth = item.borderWidth, rim = item.rim)
        else -> copy
    }

    private companion object {
        const val ALONE = "-alone"
    }
}

/** A sheet of paper or a card. */
data class Sheet(val label: String, val width: Float, val height: Float) {
    val turned: Sheet get() = Sheet(label, height, width)
    val upright: Boolean get() = height >= width
}
