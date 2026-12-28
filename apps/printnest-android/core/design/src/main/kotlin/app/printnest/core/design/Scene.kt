package app.printnest.core.design

import kotlin.math.max
import kotlin.math.min

/** What a drawing has to ask from outside: the width of letters, the shape of photos, the pattern of codes. */
interface Studio {
    /** The width of [text] at size 1, without extra spacing. */
    fun width(text: String, face: Face): Float

    /** Width divided by height, or null when there is no such photo. */
    fun aspect(photo: String): Float?
    fun code(text: String, shape: CodeShape): Array<BooleanArray>?
}

/** Turns the parts of a page into steps that any painter can follow. */
class Scene(private val studio: Studio, private val empties: Boolean = true) {
    /** [empties] shows where photos are still missing. On paper such places stay white. */
    fun page(design: Design, index: Int): List<Op> {
        val page = design.pages[index]
        val whole = Box(0f, 0f, design.width, design.height)
        return listOf(Op.Fill(Shape.box(whole), page.paper.ink(whole))) + page.items.mapNotNull { item(it, design) }
    }

    fun item(item: Item, design: Design): Op? {
        val ops = when (item) {
            is TextItem -> text(item.text, item.look, item.frame.box)
            is PhotoItem -> photo(item)
            is PictureItem -> picture(item)
            is FormItem -> form(item)
            is ArtItem -> item.art.draw(item.frame.box, item.colors)
            is CodeItem -> code(item)
            is MonthItem -> month(item, design.notes)
            is LegendItem -> legend(item, design.notes)
        }
        if (ops.isEmpty()) return null
        val f = item.frame
        return if (f.angle == 0f && item.opacity >= 1f) Op.Group(Turn(), 1f, ops) else Op.Group(Turn.rotate(f.angle, f.cx, f.cy), item.opacity, ops)
    }

    // ---- Text ----

    private fun width(text: String, look: TextLook, size: Float): Float = (studio.width(text, look.face.forText(text)) + look.spacing * text.length) * size

    private fun broken(text: String, look: TextLook, size: Float, room: Float): List<String> {
        val out = ArrayList<String>()
        for (part in text.split('\n')) {
            var line = ""
            for (word in part.split(' ')) {
                val longer = if (line.isEmpty()) word else "$line $word"
                if (line.isNotEmpty() && width(longer, look, size) > room) {
                    out += line
                    line = word
                } else line = longer
            }
            out += line
        }
        return out
    }

    /** The largest size up to the wanted one at which the text stays inside its frame. */
    fun fitted(text: String, look: TextLook, box: Box): Pair<Float, List<String>> {
        var size = look.size
        repeat(STEPS) {
            val lines = if (look.wrap) broken(text, look, size, box.w) else text.split('\n')
            val wide = lines.maxOf { width(it, look, size) }
            val high = lines.size * size * look.line
            if (wide <= box.w * 1.001f && high <= box.h * 1.001f) return size to lines
            size *= if (look.wrap) SHRINK else min(SHRINK, box.w / max(wide, 0.001f)).coerceAtLeast(0.3f)
        }
        return size to if (look.wrap) broken(text, look, size, box.w) else text.split('\n')
    }

    private fun text(raw: String, look: TextLook, box: Box): List<Op> {
        if (raw.isBlank()) return emptyList()
        val shown = if (look.capitals) raw.uppercase() else raw
        val (size, lines) = fitted(shown, look, box)
        val step = size * look.line
        val high = lines.size * step
        var y = when (look.vertical) {
            Side.START -> box.y
            Side.MIDDLE -> box.cy - high / 2
            Side.END -> box.bottom - high
        }
        val out = ArrayList<Op>()
        // What lies around the letters of one line must not cover those of the line above.
        val around = ArrayList<Op>()
        val ink = look.paint.ink(Box(box.x, y, box.w, high))
        for (line in lines) {
            val face = look.face.forText(line)
            val foot = y + (step - (face.up + face.down) * size) / 2 + face.up * size
            // The space after the last letter does not count when a line is centred.
            val x = when (look.align) {
                Side.START -> box.x
                Side.MIDDLE -> box.cx + look.spacing * size / 2
                Side.END -> box.right + look.spacing * size
            }
            if (look.shade != 0) around += Op.Text(line, x + size * 0.035f, foot + size * 0.045f, face, size, Ink.Plain(look.shade), look.align, look.spacing)
            around += effect(look, size) { dx, dy, fill, line2, wide -> Op.Text(line, x + dx * size, foot + dy * size, face, size, Ink.Plain(fill), look.align, look.spacing, line2, wide * size) }
            out += Op.Text(line, x, foot, face, size, ink, look.align, look.spacing, look.outline, look.outlineWidth * size)
            y += step
        }
        return around + out
    }

    /** The layers below the letters, the lowest one first. Each one is given by its shift, its inside, its line and the width of that. */
    private fun effect(look: TextLook, size: Float, layer: (Float, Float, Int, Int, Float) -> Op): List<Op> {
        if (size <= 0f) return emptyList()
        val own = look.paint.colors.firstOrNull() ?: Tint.BLACK
        val rim = look.outlineWidth
        return when (look.effect) {
            TextEffect.NONE -> emptyList()
            TextEffect.SHADOW -> (if (look.effectColor != 0) look.effectColor else Tint.BLACK).let { c -> SOFT.map { (wide, see) -> layer(0.05f, 0.075f, Tint.CLEAR, Tint.fade(c, see), rim + wide) } + layer(0.05f, 0.075f, Tint.fade(c, 0.3f), Tint.CLEAR, 0f) }
            TextEffect.GLOW -> (if (look.effectColor != 0) look.effectColor else Tint.WHITE).let { c -> LIGHT.map { (wide, see) -> layer(0f, 0f, Tint.CLEAR, Tint.fade(c, see), rim + wide) } }
            TextEffect.LIFT -> (if (look.effectColor != 0) look.effectColor else Tint.darker(own, 0.55f)).let { c -> (DEPTH downTo 1).map { i -> layer(i * 0.011f, i * 0.013f, c, c, rim) } }
            TextEffect.DOUBLE -> (if (look.effectColor != 0) look.effectColor else Tint.darker(own, 0.35f)).let { c -> listOf(layer(0f, 0f, c, c, rim + 0.045f)) }
        }
    }

    // ---- Photos and forms ----

    private fun outline(shape: PhotoShape, box: Box, radius: Float): Shape = when (shape) {
        PhotoShape.BOX -> Shape.box(box)
        PhotoShape.ROUND -> Shape.box(box, if (radius > 0) radius else min(box.w, box.h) * 0.12f)
        PhotoShape.OVAL -> Shape.oval(box)
        PhotoShape.ARCH -> Shape.arch(box)
        PhotoShape.HEART -> Shape.heart(box)
        PhotoShape.HEXAGON -> Shape.hexagon(box)
    }

    private fun photo(p: PhotoItem): List<Op> {
        val box = p.frame.box
        val rim = p.rim
        val shape = rim?.opening(box) ?: outline(p.shape, box, p.radius)
        val out = ArrayList<Op>()
        // Below a frame the photo is a little larger than the opening, so that no gap can show.
        val place = if (rim == null) box else Box(box.x - box.w * UNDER, box.y - box.h * UNDER, box.w * (1 + 2 * UNDER), box.h * (1 + 2 * UNDER))
        if (p.photo.isNotEmpty() && studio.aspect(p.photo) != null) out += Op.Picture(p.photo, place, p.crop, shape, p.look) else if (empties) out += if (rim != null || p.shape == PhotoShape.OVAL || p.shape == PhotoShape.ARCH) person(box, shape) else empty(box, shape)
        if (rim != null) {
            if (studio.aspect(rim.picture) != null) rim.around(box).let { out += Op.Picture(rim.picture, it, Crop(), Shape.box(it), stretch = true) }
            return out
        }
        if (p.borderWidth > 0) out += Op.Stroke(shape, p.border.ink(box), p.borderWidth)
        if (p.cutLine) out += Op.Stroke(shape, Ink.Plain(0xFF9AA0A6.toInt()), 0.1f)
        return out
    }

    private fun picture(p: PictureItem): List<Op> {
        val box = p.frame.box
        if (studio.aspect(p.picture) == null) return if (empties && !p.fixed) empty(box, Shape.box(box)) else emptyList()
        val op = Op.Picture(p.picture, box, Crop(), Shape.box(box), stretch = !p.cover, hue = p.hue)
        return listOf(if (p.flip) Op.Group(Turn(-1f, 0f, 0f, 1f, 2 * box.cx, 0f), 1f, listOf(op)) else op)
    }

    /** A place for the portrait of somebody: head and shoulders on a soft field. */
    private fun person(box: Box, shape: Shape): List<Op> {
        val s = min(box.w, box.h)
        val body = Ink.Linear(Spot(box.cx, box.y), Spot(box.cx, box.bottom), listOf(Stop(0f, 0xFFB4C2D0.toInt()), Stop(1f, 0xFF8FA2B5.toInt())))
        val shoulders = box.cy + s * 0.18f
        return listOf(
            Op.Fill(shape, Ink.Linear(Spot(box.x, box.y), Spot(box.x, box.bottom), listOf(Stop(0f, 0xFFF1F5F8.toInt()), Stop(1f, 0xFFD3DEE8.toInt())))),
            Op.Group(Turn(), 1f, listOf(Op.Fill(Shape.oval(Box(box.cx - s * 0.17f, box.cy - s * 0.27f, s * 0.34f, s * 0.42f)), body), Op.Fill(Shape.oval(Box(box.cx - s * 0.36f, shoulders, s * 0.72f, box.bottom - shoulders + s * 0.4f)), body)), shape),
        )
    }

    /** A place for a photo that is still missing: a soft field with mountains and a sun. */
    private fun empty(box: Box, shape: Shape): List<Op> {
        val s = min(box.w, box.h) * 0.42f
        val x = box.cx - s / 2
        val y = box.cy - s / 2
        val ink = Ink.Plain(0xFF9DB2C6.toInt())
        return listOf(
            Op.Fill(shape, Ink.Linear(Spot(box.x, box.y), Spot(box.x, box.bottom), listOf(Stop(0f, 0xFFE9F0F6.toInt()), Stop(1f, 0xFFD5E0EA.toInt())))),
            Op.Stroke(Shape.box(Box(x, y + s * 0.1f, s, s * 0.8f), s * 0.12f), ink, s * 0.06f),
            Op.Fill(Shape.circle(x + s * 0.3f, y + s * 0.36f, s * 0.085f), ink),
            Op.Fill(Shape.polygon(Spot(x + s * 0.13f, y + s * 0.77f), Spot(x + s * 0.4f, y + s * 0.5f), Spot(x + s * 0.53f, y + s * 0.62f), Spot(x + s * 0.68f, y + s * 0.42f), Spot(x + s * 0.88f, y + s * 0.77f)), ink),
        )
    }

    private fun form(f: FormItem): List<Op> {
        val box = f.frame.box
        val shape = when (f.form) {
            FormShape.BOX -> Shape.box(box, f.radius)
            FormShape.OVAL -> Shape.oval(box)
            FormShape.LINE -> Shape.line(box.x, box.cy, box.right, box.cy)
        }
        val dash = if (f.dashed) listOf(f.lineWidth * 3.2f, f.lineWidth * 2.4f) else emptyList()
        return listOfNotNull(
            f.paint?.takeIf { f.form != FormShape.LINE }?.let { Op.Fill(shape, it.ink(box)) },
            if (f.lineWidth > 0) Op.Stroke(shape, Ink.Plain(f.line), f.lineWidth, dash, round = false) else null,
        )
    }

    private fun code(c: CodeItem): List<Op> {
        val dots = studio.code(c.text, c.code) ?: return if (empties) empty(c.frame.box, Shape.box(c.frame.box)) else emptyList()
        val box = c.frame.box
        val rows = dots.size
        val columns = dots.firstOrNull()?.size ?: return emptyList()
        val w = if (c.code == CodeShape.QR) min(box.w, box.h) / columns else box.w / columns
        val h = if (c.code == CodeShape.QR) w else box.h / rows
        val left = box.cx - w * columns / 2
        val top = box.cy - h * rows / 2
        val shape = Shape.of {
            for (r in 0 until rows) {
                var from = -1
                for (x in 0..columns) {
                    val dark = x < columns && dots[r][x]
                    if (dark && from < 0) from = x
                    if (!dark && from >= 0) {
                        move(left + from * w, top + r * h).line(left + x * w, top + r * h).line(left + x * w, top + (r + 1) * h).line(left + from * w, top + (r + 1) * h).close()
                        from = -1
                    }
                }
            }
        }
        return listOf(Op.Fill(shape, Ink.Plain(c.color)))
    }

    // ---- Calendars ----

    private fun month(m: MonthItem, notes: List<DayNote>): List<Op> {
        val l = m.look
        val box = m.frame.box
        val out = ArrayList<Op>()
        val first = (Days.weekday(m.year, m.month, 1) - m.weekStart + 7) % 7
        val length = Days.inMonth(m.year, m.month)
        // Boxes to write in always have the same height, a plain month takes only the rows that it needs.
        val rows = if (l.corner) (first + length + 6) / 7 else 6
        val headHigh = if (l.corner) box.h * 0.085f else box.h / 7.2f
        val w = box.w / 7
        val h = (box.h - headHigh) / rows
        val top = box.y + headHigh
        if (l.headFill != 0) out += Op.Fill(Shape.box(Box(box.x, box.y, box.w, headHigh), min(l.radius, headHigh / 2)), Ink.Plain(l.headFill))
        // Whole names only where they fit, or else their first three letters.
        val longest = Days.NAMES.maxOf { studio.width(it.uppercase(), l.headFace) }
        val whole = l.headLetters > 3 && w * 0.9f / longest > headHigh * 0.24f
        val letters = if (whole) 9 else min(l.headLetters, 3)
        val headSize = min(headHigh * 0.52f, w * if (whole) 0.9f / longest else if (letters == 3) 0.36f else 0.5f)
        for (c in 0..6) {
            val day = (m.weekStart - 1 + c) % 7 + 1
            val color = if (day == 7 && l.headFill == 0) l.sunday else l.head
            out += line(Days.NAMES[day - 1].take(letters).uppercase(), box.x + (c + 0.5f) * w, box.y + headHigh / 2, l.headFace, headSize, color)
        }
        out += grid(l, box, top, w, h, rows, first, length)
        for (cell in 0 until rows * 7) {
            val day = cell - first + 1
            val x = box.x + cell % 7 * w
            val y = top + cell / 7 * h
            val weekday = (m.weekStart - 1 + cell % 7) % 7 + 1
            if (day in 1..length) {
                out += dayOps(l, notes.filter { it.fits(m.year, m.month, day) }, day, weekday, Box(x, y, w, h))
            } else if (l.others) {
                val other = if (day < 1) Days.inMonth(if (m.month == 1) m.year - 1 else m.year, if (m.month == 1) 12 else m.month - 1) + day else day - length
                out += number(l, other, Box(x, y, w, h), Tint.fade(l.ink, 0.28f))
            }
        }
        return out
    }

    private fun grid(l: MonthLook, box: Box, top: Float, w: Float, h: Float, rows: Int, first: Int, length: Int): List<Op> {
        val thin = min(w, h) * 0.012f + 0.06f
        return when (l.lines) {
            GridLines.NONE -> emptyList()
            GridLines.ROWS -> (0..rows).map { Op.Stroke(Shape.line(box.x, top + it * h, box.right, top + it * h), Ink.Plain(l.line), thin, round = false) }
            GridLines.ALL -> (0..rows).map { Op.Stroke(Shape.line(box.x, top + it * h, box.right, top + it * h), Ink.Plain(l.line), thin, round = false) } +
                (0..7).map { Op.Stroke(Shape.line(box.x + it * w, top, box.x + it * w, top + rows * h), Ink.Plain(l.line), thin, round = false) }
            GridLines.BOXES -> (first until first + length).flatMap { cell ->
                val gap = min(w, h) * 0.045f
                val shape = Shape.box(Box(box.x + cell % 7 * w + gap, top + cell / 7 * h + gap, w - 2 * gap, h - 2 * gap), l.radius)
                listOfNotNull(if (l.cell != 0) Op.Fill(shape, Ink.Plain(l.cell)) else null, if (Tint.alpha(l.line) > 0) Op.Stroke(shape, Ink.Plain(l.line), thin) else null)
            }
        }
    }

    private fun dayOps(l: MonthLook, notes: List<DayNote>, day: Int, weekday: Int, cell: Box): List<Op> {
        val color = when {
            weekday == 7 -> l.sunday
            weekday == 6 && l.saturday != 0 -> l.saturday
            else -> l.ink
        }
        if (notes.isEmpty()) return number(l, day, cell, color)
        val out = ArrayList<Op>()
        if (l.corner) {
            // The notes are written into the box, one below the other.
            out += number(l, day, cell, notes.first().color)
            val size = min(cell.h * 0.15f, cell.w * 0.16f)
            val room = cell.w * 0.9f
            val from = cell.y + cell.h * 0.42f
            val most = ((cell.bottom - from) / (size * 1.35f)).toInt().coerceAtLeast(1)
            notes.take(most).forEachIndexed { i, note ->
                val y = from + i * size * 1.35f
                out += Op.Fill(Shape.box(Box(cell.x + cell.w * 0.05f, y, size * 0.22f, size * 1.1f), size * 0.1f), Ink.Plain(note.color))
                val look = TextLook(Face.INTER_BOLD, size, Paint(l.ink), Side.START, Side.MIDDLE, 1.1f, wrap = false)
                out += text(note.text, look, Box(cell.x + cell.w * 0.05f + size * 0.42f, y, room - size * 0.42f, size * 1.1f))
            }
            return out
        }
        val note = notes.first()
        val r = min(cell.w, cell.h) * 0.42f
        val marked = when (note.mark) {
            DayMark.DOT -> null
            DayMark.CIRCLE -> Shape.circle(cell.cx, cell.cy, r)
            DayMark.BOX -> Shape.box(Box(cell.cx - r, cell.cy - r, 2 * r, 2 * r), r * 0.35f)
            DayMark.HEART -> Shape.heart(Box(cell.cx - r * 1.1f, cell.cy - r, r * 2.2f, r * 2.1f))
            DayMark.STAR -> Shape.star(cell.cx, cell.cy, r * 1.35f, r * 0.72f, 5)
        }
        if (marked != null) {
            out += Op.Fill(marked, Ink.Plain(note.color))
            out += number(l, day, cell, Tint.on(note.color))
        } else {
            out += number(l, day, cell, color)
        }
        val dots = if (marked == null) notes else notes.drop(1)
        dots.take(4).forEachIndexed { i, n ->
            out += Op.Fill(Shape.circle(cell.cx + (i - (min(dots.size, 4) - 1) / 2f) * r * 0.5f, cell.cy + r * if (marked == null) 0.98f else 1.12f, r * 0.15f), Ink.Plain(n.color))
        }
        return out
    }

    private fun number(l: MonthLook, day: Int, cell: Box, color: Int): List<Op> {
        if (!l.corner) return listOf(line(day.toString(), cell.cx, cell.cy, l.face, min(cell.h * l.size, cell.w * 0.62f), color))
        val size = min(cell.h * 0.3f, cell.w * 0.3f) * l.size * 2
        return listOf(Op.Text(day.toString(), cell.x + cell.w * 0.07f, cell.y + cell.h * 0.05f + size * 0.95f, l.face, size, Ink.Plain(color)))
    }

    /** One line of letters around a point. Digits have no descenders, so they are centred by the height of capitals. */
    private fun line(text: String, x: Float, y: Float, face: Face, size: Float, color: Int) = Op.Text(text, x, y + size * CAP / 2, face, size, Ink.Plain(color), Side.MIDDLE)

    private fun legend(item: LegendItem, notes: List<DayNote>): List<Op> {
        val days = (1..Days.inMonth(item.year, item.month)).flatMap { d -> notes.filter { it.fits(item.year, item.month, d) } }
        if (days.isEmpty()) return emptyList()
        val box = item.frame.box
        val columns = if (box.w > box.h * 3.4f) 3 else if (box.w > box.h * 1.7f) 2 else 1
        val rows = (days.size + columns - 1) / columns
        val step = min(item.look.size * item.look.line, box.h / rows)
        val size = step / item.look.line
        val w = box.w / columns
        return days.flatMapIndexed { i, note ->
            val x = box.x + i / rows * w
            val y = box.y + i % rows * step
            listOf<Op>(Op.Fill(Shape.circle(x + size * 0.4f, y + step / 2, size * 0.26f), Ink.Plain(note.color))) +
                text("${note.day}  ${note.text}", item.look.copy(size = size, align = Side.START, wrap = false), Box(x + size, y, w - size * 1.4f, step))
        }
    }

    private companion object {
        const val STEPS = 40
        const val SHRINK = 0.95f
        const val CAP = 0.72f
        const val UNDER = 0.02f
        const val DEPTH = 8

        /** Lines of growing width that let a shadow and a glow run out softly. */
        val SOFT = listOf(0.10f to 0.05f, 0.075f to 0.07f, 0.05f to 0.09f, 0.03f to 0.12f, 0.012f to 0.16f)
        val LIGHT = listOf(0.24f to 0.08f, 0.18f to 0.11f, 0.13f to 0.14f, 0.09f to 0.18f, 0.055f to 0.24f, 0.028f to 0.34f)
    }
}

/** The calendar itself. Weekdays run from 1 for Monday to 7 for Sunday. */
object Days {
    val NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val MALAYALAM = listOf(
        "\u0D1C\u0D28\u0D41\u0D35\u0D30\u0D3F", "\u0D2B\u0D46\u0D2C\u0D4D\u0D30\u0D41\u0D35\u0D30\u0D3F", "\u0D2E\u0D3E\u0D7C\u0D1A\u0D4D\u0D1A\u0D4D", "\u0D0F\u0D2A\u0D4D\u0D30\u0D3F\u0D7D", "\u0D2E\u0D47\u0D2F\u0D4D", "\u0D1C\u0D42\u0D7A",
        "\u0D1C\u0D42\u0D32\u0D48", "\u0D13\u0D17\u0D38\u0D4D\u0D31\u0D4D\u0D31\u0D4D", "\u0D38\u0D46\u0D2A\u0D4D\u0D31\u0D4D\u0D31\u0D02\u0D2C\u0D7C", "\u0D12\u0D15\u0D4D\u0D1F\u0D4B\u0D2C\u0D7C", "\u0D28\u0D35\u0D02\u0D2C\u0D7C", "\u0D21\u0D3F\u0D38\u0D02\u0D2C\u0D7C",
    )

    fun leap(year: Int) = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    fun inMonth(year: Int, month: Int): Int = when (month) {
        2 -> if (leap(year)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    fun weekday(year: Int, month: Int, day: Int): Int {
        val y = if (month < 3) year - 1 else year
        val shift = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)[month - 1]
        val sundayIsZero = (y + y / 4 - y / 100 + y / 400 + shift + day) % 7
        return if (sundayIsZero == 0) 7 else sundayIsZero
    }

    /** Easter Sunday as month and day. */
    fun easter(year: Int): Pair<Int, Int> {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return n / 31 to n % 31 + 1
    }

    /** The day [add] days later. */
    fun plus(year: Int, month: Int, day: Int, add: Int): Triple<Int, Int, Int> {
        var y = year
        var m = month
        var d = day + add
        while (d > inMonth(y, m)) {
            d -= inMonth(y, m)
            if (++m > 12) { m = 1; y++ }
        }
        while (d < 1) {
            if (--m < 1) { m = 12; y-- }
            d += inMonth(y, m)
        }
        return Triple(y, m, d)
    }
}
