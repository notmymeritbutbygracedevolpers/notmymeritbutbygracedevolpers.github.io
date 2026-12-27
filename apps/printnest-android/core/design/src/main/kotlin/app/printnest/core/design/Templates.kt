package app.printnest.core.design

/** A ready-made design that the user picks and then fills in. */
class Template(val id: String, val label: String, val group: String, private val make: (Sheet) -> Design) {
    fun on(sheet: Sheet): Design = make(sheet).copy(template = id)
}

object Sheets {
    val A4 = Sheet("A4", 210f, 297f)
    val A3 = Sheet("A3", 297f, 420f)
    val A5 = Sheet("A5", 148f, 210f)
    val A6 = Sheet("A6", 105f, 148f)
    val CARD_4X6 = Sheet("4 \u00D7 6 in card", 101.6f, 152.4f)
    val PHOTO_5X7 = Sheet("5 \u00D7 7 in card", 127f, 178f)
    val POSTER = Sheet("12 \u00D7 18 in poster", 304.8f, 457.2f)
    val SQUARE = Sheet("Square, for WhatsApp", 150f, 150f)
    val STATUS = Sheet("WhatsApp status 9:16", 90f, 160f)
    val FLEX = Sheet("Flex 2 \u00D7 3 ft", 610f, 914f)
    val DL = Sheet("DL envelope", 110f, 220f)
    val C5 = Sheet("C5 envelope", 162f, 229f)
    val C6 = Sheet("C6 envelope", 114f, 162f)
    val NO10 = Sheet("Envelope 10 \u00D7 4.5 in", 114.3f, 254f)

    val CARDS = listOf(CARD_4X6, A4, A5, A6, PHOTO_5X7, SQUARE, STATUS, A3, POSTER, FLEX)
    val CALENDARS = listOf(A4, A3, A5, CARD_4X6, PHOTO_5X7, POSTER)
    val POST = listOf(DL, NO10, C6, C5, A4, A5, CARD_4X6)
}

/** Collects the parts of a page and gives them numbers. */
internal class Board(val w: Float, val h: Float) {
    val items = ArrayList<Item>()
    val unit = minOf(w, h)
    private var next = 1

    fun add(item: Item) { items += item.numbered(next++) }

    fun art(o: Ornament, x: Float, y: Float, w: Float, h: Float, vararg colors: Int, angle: Float = 0f, opacity: Float = 1f, role: String = "") =
        add(ArtItem(0, Frame(x, y, w, h, angle), o, colors.toList(), role, opacity, fixed = true))

    fun form(x: Float, y: Float, w: Float, h: Float, paint: Paint?, radius: Float = 0f, line: Int = 0, lineWidth: Float = 0f, shape: FormShape = FormShape.BOX, opacity: Float = 1f, dashed: Boolean = false) =
        add(FormItem(0, Frame(x, y, w, h), shape, paint, line, lineWidth, radius, dashed, opacity = opacity, fixed = true))

    fun text(role: String, text: String, box: Box, look: TextLook, angle: Float = 0f) = add(TextItem(0, Frame(box.x, box.y, box.w, box.h, angle), text, look, role))

    fun photo(role: String, box: Box, shape: PhotoShape, borderWidth: Float = 0f, border: Paint = Paint(Tint.WHITE), radius: Float = 0f, angle: Float = 0f, cut: Boolean = false) =
        add(PhotoItem(0, Frame(box.x, box.y, box.w, box.h, angle), shape = shape, border = border, borderWidth = borderWidth, radius = radius, role = role, cutLine = cut))

    fun page(paper: Paint) = DesignPage(items.toList(), paper)
}
