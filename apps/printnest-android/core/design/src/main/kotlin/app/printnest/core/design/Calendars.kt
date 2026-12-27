package app.printnest.core.design

enum class MonthWords(val label: String) { ENGLISH("English"), MALAYALAM("\u0D2E\u0D32\u0D2F\u0D3E\u0D33\u0D02"), BOTH("Both") }

/** What the user wants to have on the calendar. [weekStart] is 7 for Sunday and 1 for Monday. */
data class CalendarPlan(val year: Int, val firstMonth: Int = 1, val months: Int = 12, val perPage: Int = 1, val weekStart: Int = 7, val words: MonthWords = MonthWords.ENGLISH, val notes: List<DayNote> = emptyList()) {
    /** Year and month of the [index]th month. */
    fun month(index: Int): Pair<Int, Int> = (firstMonth - 1 + index).let { year + it / 12 to it % 12 + 1 }
    val pages: Int get() = (months + perPage - 1) / perPage
}

enum class CalendarStyle(val label: String, val photo: Boolean = true) {
    PHOTO_TOP("Photo on top"), WRITE("Big boxes to write", false), SHAPES("Modern shapes"), FULL("Whole page photo"), SIDE("Photo at the side"), ARCS("Colour arcs"), LETTERS("Big letters", false), POLAROID("Polaroid"),
    NATURE("Hills and sun", false), WATER("Watercolour"), NIGHT("Night"), GOLD("Golden"), LINES("Quiet lines"), WAVES("Waves"), PLANNER("Planner with notes", false), KIDS("Colourful"),
}

/** Calendars for a whole year or a part of it, one page after the other. */
object Calendars {
    private val ACCENTS = listOf(0x2563EB, 0xDB2777, 0x059669, 0xEA580C, 0x7C3AED, 0x0891B2, 0xDC2626, 0x4D7C0F, 0xC2410C, 0xB45309, 0x475569, 0xBE123C).map { Tint.of(it.toLong()) }
    private val INK = Tint.of(0x16202C)
    private val RED = Tint.of(0xD32F2F)

    /** Days that are fixed in India, and the Christian feasts that move. They can all be changed or removed. */
    fun usualDays(year: Int): List<DayNote> {
        val (em, ed) = Days.easter(year)
        fun moved(by: Int, text: String) = Days.plus(year, em, ed, by).let { (y, m, d) -> DayNote(m, d, text, Tint.of(0x7C3AED), y, DayMark.DOT) }
        return listOf(
            DayNote(1, 1, "New Year", Tint.of(0x2563EB), mark = DayMark.DOT), DayNote(1, 26, "Republic Day", Tint.of(0xEA580C), mark = DayMark.DOT), DayNote(5, 1, "May Day", Tint.of(0xDC2626), mark = DayMark.DOT),
            DayNote(8, 15, "Independence Day", Tint.of(0x059669), mark = DayMark.DOT), DayNote(10, 2, "Gandhi Jayanti", Tint.of(0x475569), mark = DayMark.DOT), DayNote(11, 1, "Kerala Piravi", Tint.of(0x059669), mark = DayMark.DOT), DayNote(12, 25, "Christmas", Tint.of(0xDC2626), mark = DayMark.DOT),
            moved(-2, "Good Friday"), moved(0, "Easter"),
        )
    }

    fun make(style: CalendarStyle, plan: CalendarPlan, sheet: Sheet): Design {
        val pages = (0 until plan.pages).map { p ->
            val board = Board(sheet.width, sheet.height)
            val months = (p * plan.perPage until minOf((p + 1) * plan.perPage, plan.months)).map(plan::month)
            val accent = ACCENTS[(months.first().second - 1) % 12]
            val paper = if (plan.perPage == 1) board.single(style, plan, months.first(), accent) else board.several(style, plan, months, accent)
            board.page(paper)
        }
        return Design("Calendar ${plan.year}", sheet.width, sheet.height, pages, plan.notes, "calendar:${style.name}")
    }

    private fun CalendarPlan.name(month: Int): String = when (words) {
        MonthWords.ENGLISH -> Days.MONTHS[month - 1]
        MonthWords.MALAYALAM -> Days.MALAYALAM[month - 1]
        MonthWords.BOTH -> Days.MONTHS[month - 1] + "  " + Days.MALAYALAM[month - 1]
    }

    private fun Board.days(box: Box, at: Pair<Int, Int>, plan: CalendarPlan, look: MonthLook) = add(MonthItem(0, Frame(box.x, box.y, box.w, box.h), at.first, at.second, look, plan.weekStart))
    private fun Board.legend(box: Box, at: Pair<Int, Int>, color: Int, size: Float) = add(LegendItem(0, Frame(box.x, box.y, box.w, box.h), at.first, at.second, TextLook(Face.INTER_BOLD, size, Paint(color), Side.START, line = 1.35f)))
    private fun Board.words(role: String, text: String, box: Box, face: Face, size: Float, color: Int, align: Side = Side.START, spacing: Float = 0f, capitals: Boolean = false, vertical: Side = Side.MIDDLE) =
        text(role, text, box, TextLook(face, size, Paint(color), align, vertical, 1.15f, spacing, wrap = false, capitals = capitals))

    /** One month on a page. Returns the colour of the paper. */
    private fun Board.single(style: CalendarStyle, plan: CalendarPlan, at: Pair<Int, Int>, accent: Int): Paint {
        val m = unit * 0.055f
        val name = plan.name(at.second)
        val year = at.first.toString()
        val wide = w > h
        val photoRole = "Photo for ${Days.MONTHS[at.second - 1]}"
        // Upright pages carry the photo above the days, wide ones next to them.
        val picture = if (wide) Box(m, m, w * 0.47f - m, h - 2 * m) else Box(m, m, w - 2 * m, h * 0.46f)
        val rest = if (wide) Box(w * 0.51f, m, w * 0.49f - m, h - 2 * m) else Box(m, picture.bottom + h * 0.02f, w - 2 * m, h - picture.bottom - h * 0.02f - m)
        val head = rest.h * if (wide) 0.16f else 0.17f
        val title = Box(rest.x, rest.y, rest.w * 0.72f, head)
        val yearBox = Box(rest.x + rest.w * 0.72f, rest.y, rest.w * 0.28f, head)
        val grid = Box(rest.x, rest.y + head * 1.08f, rest.w, rest.h * 0.70f)
        val below = Box(rest.x, grid.bottom + rest.h * 0.01f, rest.w, rest.bottom - grid.bottom - rest.h * 0.01f)
        val legendSize = rest.h * 0.036f

        when (style) {
            CalendarStyle.PHOTO_TOP -> {
                val full = if (wide) Box(0f, 0f, w * 0.49f, h) else Box(0f, 0f, w, h * 0.48f)
                photo(photoRole, full, PhotoShape.BOX)
                form(title.x, title.bottom + head * 0.02f, rest.w * 0.12f, unit * 0.008f, Paint(accent), unit * 0.004f)
                words("Month", name, title, Face.MONTSERRAT, head * 0.6f, INK, capitals = true, spacing = 0.04f)
                words("Year", year, yearBox, Face.OSWALD, head * 0.55f, accent, Side.END)
                days(grid, at, plan, MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, INK, Tint.of(0x6B7280), RED, others = true))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.WRITE -> {
                val top = h * 0.12f
                form(0f, 0f, w, top, Paint(listOf(accent, Tint.lighter(accent, 0.25f)), 0f))
                words("Month", name, Box(m, 0f, w * 0.65f, top), Face.MONTSERRAT, top * 0.5f, Tint.WHITE, capitals = true)
                words("Year", year, Box(w * 0.65f, 0f, w * 0.35f - m, top), Face.OSWALD, top * 0.5f, Tint.fade(Tint.WHITE, 0.9f), Side.END)
                days(Box(m * 0.7f, top + m * 0.5f, w - m * 1.4f, h - top - m * 1.1f), at, plan, MonthLook(Face.OSWALD, Face.INTER_BOLD, INK, INK, RED, accent, lines = GridLines.ALL, line = Tint.of(0x9AA5B1), corner = true, size = 0.62f, headLetters = 9, others = true))
            }
            CalendarStyle.SHAPES -> {
                val shapes = intArrayOf(accent, Tint.of(0xF9B233), Tint.darker(accent, 0.45f), Tint.of(0xF4EDE1), Tint.lighter(accent, 0.55f))
                if (wide) {
                    art(Ornament.TILES, 0f, 0f, w * 0.12f, h, *shapes)
                    photo(photoRole, Box(w * 0.12f, 0f, w * 0.37f, h), PhotoShape.BOX)
                } else {
                    photo(photoRole, Box(0f, 0f, w, h * 0.4f), PhotoShape.BOX)
                    art(Ornament.TILES_WIDE, 0f, h * 0.4f, w, h * 0.075f, *shapes)
                }
                words("Month", name, title, Face.OSWALD, head * 0.72f, INK, capitals = true)
                words("Year", year, yearBox, Face.OSWALD, head * 0.72f, accent, Side.END)
                days(grid, at, plan, MonthLook(Face.MONTSERRAT, Face.OSWALD, INK, Tint.WHITE, accent, headFill = Tint.darker(accent, 0.45f), radius = unit * 0.01f))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.FULL -> {
                photo(photoRole, Box(0f, 0f, w, h), PhotoShape.BOX)
                val card = if (wide) Box(w * 0.53f, h * 0.08f, w * 0.43f, h * 0.84f) else Box(w * 0.07f, h * 0.55f, w * 0.86f, h * 0.41f)
                form(card.x, card.y, card.w, card.h, Paint(Tint.fade(Tint.WHITE, 0.9f)), unit * 0.03f)
                val c = card.inset(card.w * 0.05f, card.h * 0.04f)
                words("Month", name, Box(c.x, c.y, c.w * 0.7f, c.h * 0.17f), Face.PLAYFAIR, c.h * 0.12f, INK)
                words("Year", year, Box(c.x + c.w * 0.7f, c.y, c.w * 0.3f, c.h * 0.17f), Face.PLAYFAIR, c.h * 0.1f, accent, Side.END)
                days(Box(c.x, c.y + c.h * 0.18f, c.w, c.h * 0.7f), at, plan, MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, INK, Tint.of(0x6B7280), RED))
                legend(Box(c.x, c.y + c.h * 0.89f, c.w, c.h * 0.11f), at, INK, c.h * 0.045f)
            }
            CalendarStyle.SIDE -> {
                val side = if (wide) Box(0f, 0f, w * 0.4f, h) else Box(0f, 0f, w * 0.34f, h)
                photo(photoRole, side, PhotoShape.BOX)
                form(side.right, 0f, unit * 0.012f, h, Paint(accent))
                val r = Box(side.right + m, m, w - side.right - 2 * m, h - 2 * m)
                words("Number", "%02d".format(at.second), Box(r.x, r.y, r.w * 0.5f, r.h * 0.2f), Face.OSWALD, minOf(r.h * 0.19f, r.w * 0.4f), Tint.fade(accent, 0.22f))
                words("Year", year, Box(r.x + r.w * 0.5f, r.y, r.w * 0.5f, r.h * 0.1f), Face.MONTSERRAT, r.w * 0.08f, accent, Side.END)
                words("Month", name, Box(r.x, r.y + r.h * 0.17f, r.w, r.h * 0.11f), Face.MONTSERRAT, r.w * 0.13f, INK, capitals = true)
                days(Box(r.x, r.y + r.h * 0.3f, r.w, r.h * 0.5f), at, plan, MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, INK, accent, RED, lines = GridLines.ROWS, line = Tint.of(0xDCE3EA)))
                legend(Box(r.x, r.y + r.h * 0.83f, r.w, r.h * 0.17f), at, INK, r.h * 0.026f)
            }
            CalendarStyle.ARCS -> {
                val a = unit * if (wide) 0.9f else 0.7f
                art(Ornament.ARCS, if (wide) 0f else w - a, if (wide) h - a else 0f, a, a, accent, Tint.lighter(accent, 0.35f), Tint.lighter(accent, 0.6f), Tint.of(0xFFD166), Tint.darker(accent, 0.35f), angle = 0f, opacity = 0.95f)
                photo(photoRole, if (wide) picture.inset(unit * 0.01f) else Box(m, m, w * 0.62f, h * 0.42f), PhotoShape.ARCH, unit * 0.014f, Paint(Tint.WHITE))
                words("Month", name, title, Face.DANCING, head * 0.85f, Tint.darker(accent, 0.2f))
                words("Year", year, yearBox, Face.MONTSERRAT, head * 0.42f, INK, Side.END)
                days(grid, at, plan, MonthLook(Face.MONTSERRAT, Face.MONTSERRAT, INK, accent, RED, lines = GridLines.BOXES, line = 0, cell = Tint.fade(accent, 0.09f), radius = unit * 0.02f, size = 0.44f))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.LETTERS -> {
                val short = Days.MONTHS[at.second - 1].take(3)
                words("Letters", short, Box(m, h * 0.03f, w - 2 * m, h * if (wide) 0.42f else 0.3f), Face.OSWALD, minOf(h * 0.4f, w * 0.52f), Tint.WHITE, capitals = true)
                words("Year", year, Box(m, h * if (wide) 0.03f else 0.31f, w - 2 * m, h * 0.06f), Face.MONTSERRAT, unit * 0.07f, Tint.fade(Tint.WHITE, 0.8f), Side.END, spacing = 0.2f)
                val card = Box(m, h * if (wide) 0.46f else 0.4f, w - 2 * m, h * (if (wide) 0.54f else 0.6f) - m)
                form(card.x, card.y, card.w, card.h, Paint(Tint.WHITE), unit * 0.04f)
                val c = card.inset(card.w * 0.05f, card.h * 0.05f)
                days(Box(c.x, c.y, c.w, c.h * 0.84f), at, plan, MonthLook(Face.OSWALD, Face.MONTSERRAT, INK, accent, RED))
                legend(Box(c.x, c.y + c.h * 0.86f, c.w, c.h * 0.14f), at, INK, c.h * 0.038f)
                return Paint(listOf(Tint.darker(accent, 0.12f), Tint.lighter(accent, 0.18f)), 45f)
            }
            CalendarStyle.POLAROID -> {
                art(Ornament.CONFETTI, 0f, 0f, w, h * 0.55f, accent, Tint.of(0xFFC107), Tint.lighter(accent, 0.4f), Tint.of(0x8BC34A), opacity = 0.85f)
                val pw = if (wide) minOf(picture.w * 0.84f, h * 0.7f) else minOf(w * 0.62f, h * 0.38f)
                val px = if (wide) picture.cx - pw / 2 else w / 2 - pw / 2
                val py = if (wide) h / 2 - pw * 0.6f else m
                val f = Frame(px, py, pw, pw * 1.16f, -4f)
                add(FormItem(0, f.moved(unit * 0.008f, unit * 0.01f), FormShape.BOX, Paint(0x33000000), radius = unit * 0.008f, fixed = true))
                add(FormItem(0, f, FormShape.BOX, Paint(Tint.WHITE), radius = unit * 0.006f, fixed = true))
                val inner = Frame(px + pw * 0.06f, py + pw * 0.06f, pw * 0.88f, pw * 0.88f)
                // The photo turns together with its white frame, around the same middle.
                val c = Turn.rotate(-4f, f.cx, f.cy).apply(Spot(inner.cx, inner.cy))
                add(PhotoItem(0, Frame(c.x - inner.w / 2, c.y - inner.h / 2, inner.w, inner.h, -4f), role = photoRole))
                words("Month", name, title, Face.VIBES, head * 0.95f, accent)
                words("Year", year, yearBox, Face.PLAYFAIR, head * 0.5f, INK, Side.END)
                days(grid, at, plan, MonthLook(Face.INTER_BOLD, Face.PLAYFAIR, INK, accent, RED))
                legend(below, at, INK, legendSize)
                return Paint(Tint.of(0xFFFBF3))
            }
            CalendarStyle.NATURE -> {
                val land = if (wide) Box(0f, 0f, w * 0.49f, h) else Box(0f, 0f, w, h * 0.46f)
                form(land.x, land.y, land.w, land.h, Paint(listOf(Tint.lighter(accent, 0.55f), Tint.lighter(accent, 0.88f))))
                art(Ornament.HILLS, land.x, land.y + land.h * 0.15f, land.w, land.h * 0.85f, Tint.darker(accent, 0.35f), Tint.lighter(accent, 0.1f), Tint.lighter(accent, 0.45f), Tint.of(0xFFD166))
                art(Ornament.PALMS, land.x + land.w * 0.02f, land.y + land.h * 0.38f, land.w * 0.42f, land.h * 0.55f, Tint.darker(accent, 0.7f))
                art(Ornament.BIRDS, land.x + land.w * 0.35f, land.y + land.h * 0.08f, land.w * 0.32f, land.h * 0.2f, Tint.darker(accent, 0.6f))
                words("Month", name, title, Face.MONTSERRAT, head * 0.6f, Tint.darker(accent, 0.35f))
                words("Year", year, yearBox, Face.MONTSERRAT, head * 0.45f, accent, Side.END)
                days(grid, at, plan, MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, INK, accent, RED))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.WATER -> {
                art(Ornament.WATER, 0f, 0f, w, h, Tint.lighter(accent, 0.35f), Tint.of(0xF7C5CC), Tint.of(0xFDE2A7), opacity = 0.9f)
                photo(photoRole, picture, PhotoShape.ROUND, unit * 0.016f, Paint(Tint.WHITE), unit * 0.05f)
                words("Month", name, title, Face.DANCING, head * 0.85f, Tint.darker(accent, 0.3f))
                words("Year", year, yearBox, Face.DANCING, head * 0.6f, accent, Side.END)
                form(grid.x - unit * 0.01f, grid.y - unit * 0.01f, grid.w + unit * 0.02f, grid.h + unit * 0.02f, Paint(Tint.fade(Tint.WHITE, 0.72f)), unit * 0.03f)
                days(grid, at, plan, MonthLook(Face.MONTSERRAT, Face.MONTSERRAT, INK, Tint.darker(accent, 0.2f), RED))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.NIGHT -> {
                photo(photoRole, picture, PhotoShape.ROUND, 0f, Paint(Tint.WHITE), unit * 0.03f)
                words("Month", name, title, Face.CINZEL, head * 0.6f, Tint.of(0xF6E3B4))
                words("Year", year, yearBox, Face.CINZEL, head * 0.45f, Tint.of(0xC9972B), Side.END)
                form(title.x, title.bottom, rest.w, unit * 0.003f, Paint(Tint.of(0xC9972B)))
                days(grid, at, plan, MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, Tint.of(0xEEF2F7), Tint.of(0xC9972B), Tint.of(0xFF8A80)))
                legend(below, at, Tint.of(0xEEF2F7), legendSize)
                return Paint(listOf(Tint.of(0x0D1321), Tint.of(0x1D2D44)), 60f)
            }
            CalendarStyle.GOLD -> {
                val gold = Tint.of(0xB8862B)
                art(Ornament.MANDALA, w - unit * 0.7f, h - unit * 0.75f, unit, unit, gold, opacity = 0.16f)
                form(m * 0.5f, m * 0.5f, w - m, h - m, null, unit * 0.01f, gold, unit * 0.005f)
                photo(photoRole, picture.inset(unit * 0.015f), PhotoShape.BOX, unit * 0.008f, Paint(listOf(gold, Tint.of(0xF7E3A1), gold), 45f))
                words("Month", name, title, Face.CINZEL, head * 0.6f, Tint.of(0x5B3A00))
                words("Year", year, yearBox, Face.CINZEL, head * 0.5f, gold, Side.END)
                art(Ornament.FLOURISH, rest.cx - rest.w * 0.25f, title.bottom - head * 0.1f, rest.w * 0.5f, head * 0.22f, gold)
                days(Box(grid.x, grid.y + head * 0.12f, grid.w, grid.h - head * 0.12f), at, plan, MonthLook(Face.PLAYFAIR, Face.CINZEL, Tint.of(0x3A2A10), gold, Tint.of(0xB3261E)))
                legend(below, at, Tint.of(0x3A2A10), legendSize)
                return Paint(Tint.of(0xFFFCF4))
            }
            CalendarStyle.LINES -> {
                photo(photoRole, picture, PhotoShape.BOX)
                words("Month", name, title, Face.INTER, head * 0.55f, INK)
                words("Year", year, yearBox, Face.INTER, head * 0.55f, Tint.of(0x9AA5B1), Side.END)
                days(grid, at, plan, MonthLook(Face.INTER, Face.INTER, INK, Tint.of(0x9AA5B1), RED, lines = GridLines.ROWS, line = Tint.of(0xD5DCE3), size = 0.42f, headLetters = 1))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.WAVES -> {
                val tones = intArrayOf(accent, Tint.lighter(accent, 0.35f), Tint.of(0xFFC857))
                photo(photoRole, if (wide) Box(0f, 0f, w * 0.49f, h) else Box(0f, 0f, w, h * 0.45f), PhotoShape.BOX)
                if (wide) art(Ornament.WAVE_LOW, 0f, h * 0.86f, w, h * 0.14f, *tones) else art(Ornament.WAVE_LOW, 0f, h * 0.33f, w, h * 0.125f, Tint.WHITE, tones[1], tones[0])
                words("Month", name, title, Face.MONTSERRAT, head * 0.62f, accent)
                words("Year", year, yearBox, Face.MONTSERRAT, head * 0.45f, INK, Side.END)
                days(grid, at, plan, MonthLook(Face.MONTSERRAT, Face.MONTSERRAT, INK, Tint.WHITE, RED, headFill = accent, radius = unit * 0.05f))
                legend(below, at, INK, legendSize)
            }
            CalendarStyle.PLANNER -> {
                words("Month", name, Box(m, m * 0.7f, w * 0.6f, h * 0.075f), Face.OSWALD, h * 0.06f, accent, capitals = true)
                words("Year", year, Box(w * 0.6f, m * 0.7f, w * 0.4f - m, h * 0.075f), Face.OSWALD, h * 0.06f, INK, Side.END)
                val notes = if (wide) Box(w * 0.76f, h * 0.13f, w * 0.24f - m, h * 0.87f - m) else Box(m, h * 0.77f, w - 2 * m, h * 0.23f - m)
                val area = if (wide) Box(m, h * 0.13f, w * 0.76f - 1.6f * m, h * 0.87f - m) else Box(m, h * 0.11f, w - 2 * m, h * 0.64f)
                days(area, at, plan, MonthLook(Face.OSWALD, Face.INTER_BOLD, INK, accent, RED, lines = GridLines.BOXES, line = Tint.of(0xB6C2CE), cell = Tint.fade(accent, 0.05f), radius = unit * 0.015f, corner = true, size = 0.6f, headLetters = 3))
                form(notes.x, notes.y, notes.w, notes.h, Paint(Tint.fade(accent, 0.08f)), unit * 0.02f)
                words("Notes", "Notes", Box(notes.x + m * 0.4f, notes.y + m * 0.2f, notes.w * 0.6f, unit * 0.045f), Face.DANCING, unit * 0.042f, accent)
                val step = unit * 0.048f
                var y = notes.y + unit * 0.045f + step * 1.4f
                while (y < notes.bottom - step * 0.4f) {
                    form(notes.x + m * 0.4f, y, notes.w - m * 0.8f, 0.25f, Paint(Tint.fade(accent, 0.4f)))
                    y += step
                }
            }
            CalendarStyle.KIDS -> {
                val play = listOf(0xFF6B6B, 0xFFD93D, 0x6BCB77, 0x4D96FF, 0xC77DFF).map { Tint.of(it.toLong()) }
                for (i in 0..13) form(w * ((i * 37) % 100) / 100f, h * ((i * 53) % 97) / 100f, unit * (0.05f + i % 4 * 0.02f), unit * (0.05f + i % 4 * 0.02f), Paint(Tint.fade(play[i % 5], 0.5f)), shape = FormShape.OVAL)
                photo(photoRole, picture, PhotoShape.HEXAGON, unit * 0.02f, Paint(play[at.second % 5]))
                form(rest.x, rest.y, rest.w, rest.h, Paint(Tint.fade(Tint.WHITE, 0.88f)), unit * 0.04f)
                words("Month", name, Box(title.x + rest.w * 0.03f, title.y, title.w, title.h), Face.BALOO, head * 0.72f, play[(at.second + 3) % 5])
                words("Year", year, Box(yearBox.x, yearBox.y, yearBox.w - rest.w * 0.03f, yearBox.h), Face.BALOO, head * 0.5f, INK, Side.END)
                days(grid.inset(rest.w * 0.02f, 0f), at, plan, MonthLook(Face.BALOO, Face.BALOO, INK, play[3], Tint.of(0xFF6B6B), lines = GridLines.BOXES, line = 0, cell = Tint.fade(play[(at.second + 1) % 5], 0.2f), radius = unit * 0.03f, size = 0.52f))
                legend(below.inset(rest.w * 0.03f, 0f), at, INK, legendSize)
                return Paint(Tint.of(0xFFFDF5))
            }
        }
        return Paint(Tint.WHITE)
    }

    /** Two, three, four, six or twelve months on one page. */
    private fun Board.several(style: CalendarStyle, plan: CalendarPlan, months: List<Pair<Int, Int>>, accent: Int): Paint {
        val dark = style == CalendarStyle.NIGHT
        val color = if (plan.perPage == 12) Tint.of(0x0E7490) else accent
        val ink = if (dark) Tint.of(0xEEF2F7) else INK
        val m = unit * 0.05f
        val wide = w > h
        val withPhoto = style.photo && !(wide && plan.perPage >= 6 && h < 220f && plan.perPage != 12)
        val years = months.map { it.first }.distinct()
        val head: Float
        when {
            withPhoto && wide -> {
                photo("Photo", Box(0f, 0f, w * 0.27f, h), PhotoShape.BOX)
                form(w * 0.27f, 0f, unit * 0.012f, h, Paint(color))
                head = h * 0.12f
            }
            withPhoto -> {
                photo("Photo", Box(0f, 0f, w, h * 0.2f), PhotoShape.BOX)
                form(0f, h * 0.2f, w, unit * 0.012f, Paint(color))
                head = h * 0.27f
            }
            style == CalendarStyle.SHAPES || style == CalendarStyle.LETTERS || style == CalendarStyle.NATURE -> {
                art(Ornament.TILES_WIDE, 0f, 0f, w, h * 0.09f)
                head = h * 0.17f
            }
            else -> head = h * 0.11f
        }
        val left = if (withPhoto && wide) w * 0.27f + m * 1.2f else m
        val room = w - left - m
        val titleHigh = h * 0.07f
        words("Year", years.joinToString(" \u2013 "), Box(left, head - titleHigh, room, titleHigh), if (style == CalendarStyle.GOLD) Face.CINZEL else Face.OSWALD, titleHigh * 0.86f, if (dark) Tint.of(0xF6E3B4) else color, Side.MIDDLE, spacing = 0.08f)
        val columns = columns(plan.perPage, room, h - head - m)
        val rows = (plan.perPage + columns - 1) / columns
        val gap = unit * 0.035f
        val cw = (room - gap * (columns - 1)) / columns
        val ch = (h - head - m * 1.2f - gap * rows) / rows
        val write = style == CalendarStyle.WRITE || style == CalendarStyle.PLANNER
        for ((i, at) in months.withIndex()) {
            val x = left + i % columns * (cw + gap)
            val y = head + gap * 0.8f + i / columns * (ch + gap)
            val c = if (plan.perPage == 12 || plan.perPage >= 3) ACCENTS[(at.second - 1) % 12] else color
            if (!dark) form(x - gap * 0.25f, y - gap * 0.2f, cw + gap * 0.5f, ch + gap * 0.4f, Paint(Tint.fade(c, 0.06f)), unit * 0.02f)
            val th = minOf(ch * 0.14f, cw * 0.14f)
            words("Month ${i + 1}", plan.name(at.second), Box(x + cw * 0.02f, y, cw * 0.96f, th), if (style == CalendarStyle.GOLD) Face.CINZEL else Face.MONTSERRAT, th * 0.72f, if (dark) Tint.of(0xC9972B) else c, Side.MIDDLE)
            val noted = !write && plan.perPage <= 6 && plan.notes.any { n -> (1..Days.inMonth(at.first, at.second)).any { n.fits(at.first, at.second, it) } }
            val gridHigh = (ch - th) * if (noted) 0.84f else 1f
            days(
                Box(x, y + th, cw, gridHigh), at, plan,
                if (write) MonthLook(Face.OSWALD, Face.INTER_BOLD, ink, ink, RED, lines = GridLines.ALL, line = Tint.of(0xA8B3BE), corner = true, size = 0.8f, headLetters = 3) else MonthLook(Face.INTER_BOLD, Face.INTER_BOLD, ink, if (dark) Tint.of(0xC9972B) else Tint.of(0x6B7280), if (dark) Tint.of(0xFF8A80) else RED, size = 0.62f, headLetters = if (cw < 60) 1 else 3),
            )
            if (noted) legend(Box(x + cw * 0.02f, y + th + gridHigh, cw * 0.96f, (ch - th) * 0.16f), at, ink, th * 0.4f)
        }
        return if (dark) Paint(listOf(Tint.of(0x0D1321), Tint.of(0x1D2D44)), 60f) else if (style == CalendarStyle.GOLD) Paint(Tint.of(0xFFFCF4)) else Paint(Tint.WHITE)
    }

    /** As many columns as give the months the roundest shape. */
    private fun columns(count: Int, w: Float, h: Float): Int = (1..count).filter { count % it == 0 }.minByOrNull { c ->
        val shape = w / c / (h / ((count + c - 1) / c))
        kotlin.math.abs(kotlin.math.ln(shape / 1.12f))
    } ?: 1
}
