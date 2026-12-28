package app.printnest.core.hub

import app.printnest.core.design.Box
import app.printnest.core.design.Face
import app.printnest.core.design.Ink
import app.printnest.core.design.Op
import app.printnest.core.design.Shape
import app.printnest.core.design.Side
import app.printnest.core.design.Tint
import app.printnest.core.policy.Day

/** Draws the pages of a book for the printer: the columns of the paper register, with clear type and the sums at the foot. Measures are millimetres on A4. */
class LedgerSheet(private val width: (String, Face) -> Float) {
    private class Column(val head: String, val wide: Float, val side: Side, val cell: (Row) -> Cell)

    private class Row(val number: Int, val line: Line?, val balance: Long)

    /** Either words, or a mark: a letter in a coloured round field, or a tick. */
    private class Cell(val text: String = "", val bold: Boolean = false, val color: Int = INK, val badge: Int = 0, val tick: Boolean = false)

    private class Colors(val main: Int, val soft: Int, val rule: Int)

    /** All pages of one month. With [empty] the page has no entries and is meant for the pen. */
    fun month(book: Book, month: Months, lines: List<Line>, remarks: List<Line> = emptyList(), before: Long = 0, empty: Boolean = false): List<List<Op>> {
        val columns = columns(book)
        val balances = Ledgers.balances(lines, before)
        val rows = lines.mapIndexed { i, l -> Row(i + 1, l, balances[i]) }
        val full = LINES_ON_PAGE
        val sheets = if (empty || rows.isEmpty()) listOf(emptyList()) else rows.chunked(full)
        val totals = Ledgers.totals(lines)
        return sheets.mapIndexed { p, part ->
            val last = p == sheets.lastIndex
            val shown = part + List((SHORTEST - part.size).coerceAtLeast(0)) { Row(p * full + part.size + it + 1, null, 0) }
            page(book, month, columns, shown, totals, remarks.takeIf { last }.orEmpty(), before, last && !empty, p + 1, sheets.size, empty)
        }
    }

    private fun page(book: Book, month: Months, columns: List<Column>, rows: List<Row>, totals: Totals, remarks: List<Line>, before: Long, sums: Boolean, number: Int, of: Int, empty: Boolean): List<Op> {
        val c = colors(book)
        val out = ArrayList<Op>()
        // The head: name of the book, the month, and what the month has brought.
        out += Op.Fill(Shape.box(Box(LEFT, 9f, WIDE, 21f), 3.2f), Ink.Plain(c.main))
        out += text(month.title, LEFT + 6f, 19.4f, 7.2f, Face.INTER_BOLD, Tint.WHITE)
        out += text(book.title, LEFT + 6f, 26f, 3.6f, Face.INTER, Tint.fade(Tint.WHITE, 0.88f))
        if (!empty) figures(book, totals, before).reversed().foldIndexed(LEFT + WIDE - 6f) { _, x, (label, value) ->
            val w = maxOf(width(value, Face.INTER_BOLD) * 4.6f, width(label, Face.INTER) * 2.9f)
            out += text(value, x, 19.2f, 4.6f, Face.INTER_BOLD, Tint.WHITE, Side.END)
            out += text(label, x, 25.2f, 2.9f, Face.INTER, Tint.fade(Tint.WHITE, 0.85f), Side.END)
            x - w - 7f
        }
        // The heads of the columns.
        val top = 33f
        var x = LEFT
        out += Op.Fill(Shape.box(Box(LEFT, top, WIDE, HEAD), 1.4f), Ink.Plain(c.soft))
        for (col in columns) {
            out += fit(col.head, x, top + HEAD * 0.66f, col.wide, 3.0f, Face.INTER_BOLD, c.main, if (col.side == Side.START) Side.START else Side.MIDDLE)
            x += col.wide
        }
        // The lines. Every second one is tinted, so that the eye keeps its way across.
        val foot = 297f - 13f - (if (sums) SUM + 2f else 0f) - (if (remarks.isEmpty()) 0f else 5f + minOf(remarks.size, MOST_REMARKS) * 4.6f)
        val high = minOf((foot - top - HEAD) / rows.size, 8.4f)
        val from = top + HEAD
        rows.forEachIndexed { i, row ->
            val y = from + i * high
            if (i % 2 == 1) out += Op.Fill(Shape.box(Box(LEFT, y, WIDE, high)), Ink.Plain(Tint.fade(c.soft, 0.45f)))
            out += Op.Stroke(Shape.line(LEFT, y + high, LEFT + WIDE, y + high), Ink.Plain(c.rule), 0.12f, round = false)
            var cx = LEFT
            for (col in columns) {
                out += draw(col.cell(row), cx, y, col.wide, high, col.side)
                cx += col.wide
            }
        }
        val end = from + rows.size * high
        x = LEFT
        for (col in columns.dropLast(1)) {
            x += col.wide
            out += Op.Stroke(Shape.line(x, top, x, end), Ink.Plain(c.rule), 0.12f, round = false)
        }
        out += Op.Stroke(Shape.box(Box(LEFT, top, WIDE, end - top), 1.4f), Ink.Plain(Tint.fade(c.main, 0.55f)), 0.25f, round = false)
        if (sums) out += sums(book, columns, totals, before, end + 1.5f, c)
        if (remarks.isNotEmpty()) {
            var y = end + (if (sums) SUM + 3f else 1.5f) + 4.4f
            for (r in remarks.take(MOST_REMARKS)) {
                out += Op.Fill(Shape.circle(LEFT + 1.6f, y - 1.1f, 0.6f), Ink.Plain(c.main))
                out += fit(listOf(r.name, r.note, r.day?.let { day(it) }.orEmpty()).filter { it.isNotBlank() }.joinToString("   "), LEFT + 2.4f, y, WIDE - 4f, 3.3f, Face.INTER, SOFT, Side.START)
                y += 4.6f
            }
        }
        out += text(if (of > 1) "Page $number of $of" else "", LEFT + WIDE, 290f, 2.8f, Face.INTER, SOFT, Side.END)
        out += text("${book.title}, ${month.title}", LEFT, 290f, 2.8f, Face.INTER, SOFT)
        return out
    }

    /** The numbers in the head, the most important one last. */
    private fun figures(book: Book, t: Totals, before: Long): List<Pair<String, String>> = when (book.kind) {
        BookKind.REGISTER -> listOf("GPay" to Money.rupees(t.gpay), "Cash" to Money.rupees(t.cash), "To ${book.company.ifEmpty { "company" }}" to Money.rupees(t.spent), "Income" to Money.rupees(t.income))
        BookKind.LIFE -> listOf("To ${book.company.ifEmpty { "LIC" }}" to Money.rupees(t.spent), "Premium" to Money.rupees(t.income))
        BookKind.CASH -> listOf("Income" to Money.rupees(t.income), "Expense" to Money.rupees(t.spent), "Balance" to Money.rupees(before + t.rest))
        BookKind.TRADE -> listOf("Weight" to Weight.plain(t.grams) + " kg", "Expense" to Money.rupees(t.spent), "Income" to Money.rupees(t.income))
    }

    private fun sums(book: Book, columns: List<Column>, t: Totals, before: Long, y: Float, c: Colors): List<Op> {
        val out = ArrayList<Op>()
        out += Op.Fill(Shape.box(Box(LEFT, y, WIDE, SUM), 1.4f), Ink.Plain(c.main))
        val base = y + SUM * 0.66f
        out += text(if (t.count == 1) "1 entry" else "${t.count} entries", LEFT + 3f, base, 3.6f, Face.INTER_BOLD, Tint.WHITE)
        var x = LEFT
        for (col in columns) {
            val value = when (col.head) {
                "Income", "Premium" -> Money.show(t.income)
                "Expense" -> Money.show(t.spent)
                "Kg" -> Weight.plain(t.grams)
                "Balance" -> Money.show(before + t.rest)
                else -> if (col.head.startsWith("To ")) Money.show(t.spent) else ""
            }
            if (value.isNotEmpty()) out += fit(value, x, base, col.wide, 3.6f, Face.INTER_BOLD, Tint.WHITE, Side.END)
            x += col.wide
        }
        if (book.kind == BookKind.REGISTER && t.open > 0) out += text("${t.open} not paid yet", LEFT + WIDE - 3f, base, 3.2f, Face.INTER, Tint.fade(Tint.WHITE, 0.9f), Side.END)
        return out
    }

    // ---- Columns ----

    private fun columns(book: Book): List<Column> {
        fun money(v: Long) = if (v == 0L) Cell() else Cell(Money.show(v))
        fun days(d: Day?) = Cell(d?.let { day(it) }.orEmpty())
        fun no(wide: Float) = Column("No", wide, Side.MIDDLE) { Cell(it.number.toString(), color = SOFT) }
        fun paid(wide: Float) = Column("G Pay", wide, Side.MIDDLE) { r -> r.line?.paid?.let { p -> if (p == Paid.NONE) Cell() else Cell(p.letter, true, Tint.WHITE, badge = if (p == Paid.GPAY) GREEN else if (p == Paid.CASH) ORANGE else BLUE) } ?: Cell() }
        val company = "To " + book.company.ifEmpty { "company" }
        return when (book.kind) {
            BookKind.REGISTER -> listOf(
                no(8f), Column("Date", 10f, Side.MIDDLE) { Cell(it.line?.day?.day?.toString().orEmpty()) }, Column("File", 10f, Side.MIDDLE) { r -> if (r.line?.filed == true) Cell("F", true, Tint.WHITE, badge = RED) else Cell() },
                Column("Name", 53f, Side.START) { Cell(it.line?.name.orEmpty(), true) }, Column("Income", 20f, Side.END) { money(it.line?.income ?: 0) }, Column(company, 20f, Side.END) { money(it.line?.spent ?: 0) }, paid(12f),
                Column("Cover", 11f, Side.MIDDLE) { Cell(tick = it.line?.covered == true) }, Column("Renewal", 20f, Side.MIDDLE) { days(it.line?.renewal) }, Column("Type", 21f, Side.START) { Cell(it.line?.type.orEmpty(), color = SOFT) }, Column("Post", 9f, Side.MIDDLE) { Cell(tick = it.line?.posted == true) },
            )
            BookKind.LIFE -> listOf(
                no(8f), Column("Due", 21f, Side.MIDDLE) { days(it.line?.day) }, Column("Paid", 21f, Side.MIDDLE) { days(it.line?.paidOn) }, Column("Name", 62f, Side.START) { Cell(it.line?.name.orEmpty(), true) }, Column("Premium", 24f, Side.END) { money(it.line?.income ?: 0) }, paid(12f),
                Column(company, 24f, Side.END) { money(it.line?.spent ?: 0) }, Column("Note", 22f, Side.START) { Cell(it.line?.note.orEmpty(), color = SOFT) },
            )
            BookKind.CASH -> listOf(
                Column("Date", 22f, Side.MIDDLE) { days(it.line?.day) }, Column("Item", 82f, Side.START) { r -> Cell(listOf(r.line?.name.orEmpty(), r.line?.note.orEmpty()).filter { it.isNotBlank() }.joinToString(", "), true) }, Column("Income", 28f, Side.END) { r -> r.line?.income?.takeIf { it != 0L }?.let { Cell(Money.show(it), color = GREEN) } ?: Cell() },
                Column("Expense", 28f, Side.END) { r -> r.line?.spent?.takeIf { it != 0L }?.let { Cell(Money.show(it), color = RED) } ?: Cell() }, Column("Balance", 34f, Side.END) { r -> if (r.line == null) Cell() else Cell(Money.show(r.balance), true) },
            )
            BookKind.TRADE -> listOf(
                Column("Date", 22f, Side.MIDDLE) { days(it.line?.day) }, Column("Item", 56f, Side.START) { Cell(it.line?.name.orEmpty(), true) }, Column("Rs per kg", 20f, Side.END) { money(it.line?.rate ?: 0) }, Column("Kg", 22f, Side.END) { r -> Cell(r.line?.grams?.takeIf { it > 0 }?.let { Weight.plain(it) }.orEmpty()) },
                Column("Income", 27f, Side.END) { money(it.line?.income ?: 0) }, Column("Expense", 24f, Side.END) { money(it.line?.spent ?: 0) }, Column("Note", 23f, Side.START) { Cell(it.line?.note.orEmpty(), color = SOFT) },
            )
        }
    }

    private fun draw(cell: Cell, x: Float, y: Float, w: Float, h: Float, side: Side): List<Op> {
        val size = minOf(h * 0.52f, 3.6f)
        val base = y + h / 2 + size * 0.36f
        if (cell.tick) {
            val s = size * 0.9f
            val cx = x + w / 2
            val cy = y + h / 2
            return listOf(Op.Stroke(Shape.of { move(cx - s * 0.5f, cy).line(cx - s * 0.12f, cy + s * 0.38f).line(cx + s * 0.55f, cy - s * 0.42f) }, Ink.Plain(GREEN), s * 0.2f))
        }
        if (cell.text.isEmpty()) return emptyList()
        val face = if (cell.bold) Face.INTER_BOLD else Face.INTER
        if (cell.badge != 0) {
            val r = minOf(h * 0.4f, 2.7f)
            val wide = maxOf(r * 2, width(cell.text, face) * size * 0.9f + r * 1.1f)
            return listOf(Op.Fill(Shape.box(Box(x + w / 2 - wide / 2, y + h / 2 - r, wide, r * 2), r), Ink.Plain(cell.badge)), text(cell.text, x + w / 2, y + h / 2 + size * 0.32f, size * 0.9f, face, cell.color, Side.MIDDLE))
        }
        return listOf(fit(cell.text, x, base, w, size, face, cell.color, side))
    }

    /** One line of text that becomes smaller, and in the end shorter, until it fits into its column. */
    private fun fit(words: String, x: Float, y: Float, wide: Float, size: Float, face: Face, color: Int, side: Side): Op {
        val room = wide - 2 * PAD
        val real = face.forText(words)
        var shown = words
        var s = size
        val full = width(shown, real) * s
        if (full > room) s = (size * room / full).coerceAtLeast(size * 0.68f)
        while (shown.length > 2 && width(shown, real) * s > room) shown = shown.dropLast(if (shown.endsWith('\u2026')) 2 else 1).trimEnd() + "\u2026"
        val at = when (side) { Side.START -> x + PAD; Side.MIDDLE -> x + wide / 2; Side.END -> x + wide - PAD }
        return Op.Text(shown, at, y, real, s, Ink.Plain(color), side)
    }

    private fun text(words: String, x: Float, y: Float, size: Float, face: Face, color: Int, side: Side = Side.START) = Op.Text(words, x, y, face.forText(words), size, Ink.Plain(color), side)

    // ---- The year ----

    /** One page with twelve months: a chart of the income and a table with the sums. */
    fun year(book: Book, months: List<Pair<Months, Totals>>): List<Op> {
        val c = colors(book)
        val out = ArrayList<Op>()
        val sum = Ledgers.totals(emptyList()).copy(months.sumOf { it.second.count }, months.sumOf { it.second.income }, months.sumOf { it.second.spent }, months.sumOf { it.second.grams })
        out += Op.Fill(Shape.box(Box(LEFT, 9f, WIDE, 21f), 3.2f), Ink.Plain(c.main))
        out += text("${months.first().first.title} to ${months.last().first.title}", LEFT + 6f, 19.4f, 6.4f, Face.INTER_BOLD, Tint.WHITE)
        out += text(book.title, LEFT + 6f, 26f, 3.6f, Face.INTER, Tint.fade(Tint.WHITE, 0.88f))
        out += text(Money.rupees(sum.income), LEFT + WIDE - 6f, 19.2f, 5.4f, Face.INTER_BOLD, Tint.WHITE, Side.END)
        out += text("Income", LEFT + WIDE - 6f, 25.4f, 3f, Face.INTER, Tint.fade(Tint.WHITE, 0.85f), Side.END)
        val chart = Box(LEFT + 4f, 40f, WIDE - 8f, 78f)
        val most = round(months.maxOf { maxOf(it.second.income, it.second.spent) })
        val spent = if (book.kind == BookKind.CASH || book.kind == BookKind.TRADE) "Expense" else "To " + book.company.ifEmpty { "company" }
        listOf("Income" to c.main, spent to ORANGE).foldIndexed(chart.right) { _, x, (label, color) ->
            out += text(label, x, 37f, 3f, Face.INTER, SOFT, Side.END)
            val w = width(label, Face.INTER) * 3f
            out += Op.Fill(Shape.box(Box(x - w - 4f, 34.6f, 2.6f, 2.6f), 0.6f), Ink.Plain(color))
            x - w - 9f
        }
        for (i in 0..4) {
            val y = chart.bottom - chart.h * i / 4
            out += Op.Stroke(Shape.line(chart.x, y, chart.right, y), Ink.Plain(c.rule), 0.15f, round = false)
            out += text(Money.show(most * i / 4), chart.x, y - 0.9f, 2.6f, Face.INTER, SOFT)
        }
        val step = (chart.w - 16f) / months.size
        months.forEachIndexed { i, (m, t) ->
            val x = chart.x + 16f + i * step
            val w = step * 0.34f
            if (t.income > 0) out += Op.Fill(Shape.box(Box(x, chart.bottom - chart.h * t.income / most, w, chart.h * t.income / most), 0.8f), Ink.Plain(c.main))
            if (t.spent > 0) out += Op.Fill(Shape.box(Box(x + w + 0.7f, chart.bottom - chart.h * t.spent / most, w, chart.h * t.spent / most), 0.8f), Ink.Plain(ORANGE))
            out += text(Months.NAMES[m.month - 1].take(3), x + w, chart.bottom + 4.6f, 3f, Face.INTER_BOLD, INK, Side.MIDDLE)
        }
        val heads = listOf("Month" to 54f, "Entries" to 24f, "Income" to 40f, spent to 40f, "Difference" to 36f)
        var y = 134f
        fun row(cells: List<String>, fill: Int, ink: Int, face: Face) {
            if (fill != 0) out += Op.Fill(Shape.box(Box(LEFT, y, WIDE, 9f), 1.4f), Ink.Plain(fill))
            var x = LEFT
            cells.forEachIndexed { i, t ->
                out += fit(t, x, y + 6f, heads[i].second, 3.7f, face, ink, if (i == 0) Side.START else Side.END)
                x += heads[i].second
            }
            y += 9.4f
        }
        fun cells(name: String, t: Totals) = listOf(name, t.count.toString(), Money.show(t.income), Money.show(t.spent), Money.show(t.rest))
        row(heads.map { it.first }, c.soft, c.main, Face.INTER_BOLD)
        months.forEachIndexed { i, (m, t) -> row(cells(m.title, t), if (i % 2 == 1) Tint.fade(c.soft, 0.45f) else 0, INK, Face.INTER) }
        row(cells("Together", sum), c.main, Tint.WHITE, Face.INTER_BOLD)
        return out
    }

    /** The next number above [paise] that divides nicely into four steps. */
    private fun round(paise: Long): Long {
        var step = 400_00L
        while (true) {
            for (f in listOf(1L, 2L, 3L, 5L)) if (step * f >= paise) return step * f
            step *= 10
        }
    }

    private fun colors(book: Book): Colors = when (book.kind) {
        BookKind.REGISTER -> Colors(Tint.of(0x0B6E6E), Tint.of(0xDDF0EF), Tint.of(0xB9D3D2))
        BookKind.LIFE -> Colors(Tint.of(0x1F3C88), Tint.of(0xE2E8F7), Tint.of(0xBFCAE3))
        BookKind.CASH -> Colors(Tint.of(0x6A2C70), Tint.of(0xF2E5F3), Tint.of(0xD8C2DA))
        BookKind.TRADE -> Colors(Tint.of(0x2F6B2F), Tint.of(0xE4F1E1), Tint.of(0xC2D8BE))
    }

    private fun day(d: Day): String = "%d-%d-%02d".format(d.day, d.month, d.year % 100)

    private companion object {
        const val LEFT = 8f
        const val WIDE = 194f
        const val HEAD = 7f
        const val SUM = 8f
        const val PAD = 1.2f
        const val LINES_ON_PAGE = 36
        const val SHORTEST = 31
        const val MOST_REMARKS = 6
        val INK = Tint.of(0x1B1B1F)
        val SOFT = Tint.of(0x5F6368)
        val GREEN = Tint.of(0x1E8E3E)
        val ORANGE = Tint.of(0xE8710A)
        val RED = Tint.of(0xC5221F)
        val BLUE = Tint.of(0x1A73E8)
    }
}
