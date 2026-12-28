package app.printnest.core.hub

import app.printnest.core.policy.Day

/** What stands below the last line of a page. */
data class Totals(val count: Int = 0, val income: Long = 0, val spent: Long = 0, val grams: Long = 0, val gpay: Long = 0, val cash: Long = 0, val open: Int = 0) {
    val rest: Long get() = income - spent
}

/** The rules of the books, the same ones as on paper. */
object Ledgers {
    /** The lines of a page in their order. Remarks come apart. */
    fun page(lines: List<Line>, book: String, month: Months): List<Line> = lines.filter { !it.gone && !it.remark && it.book == book && it.month == month.key }.sortedWith(compareBy({ it.place }, { it.day ?: month.last }, { it.changed }))

    fun remarks(lines: List<Line>, book: String, month: Months): List<Line> = lines.filter { !it.gone && it.remark && it.book == book && it.month == month.key }.sortedByDescending { it.place }

    fun totals(page: List<Line>): Totals = Totals(
        page.size, page.sumOf { it.income }, page.sumOf { it.spent }, page.sumOf { it.grams }, page.filter { it.paid == Paid.GPAY }.sumOf { it.income }, page.filter { it.paid == Paid.CASH }.sumOf { it.income },
        page.count { it.income > 0 && it.paid == Paid.NONE },
    )

    /** What is left after each line of a cash book, beginning with what the pages before have left. */
    fun balances(page: List<Line>, before: Long): List<Long> {
        var now = before
        return page.map { line -> (now + line.income - line.spent).also { now = it } }
    }

    fun before(lines: List<Line>, book: String, month: Months): Long = lines.filter { !it.gone && !it.remark && it.book == book && it.month < month.key }.sumOf { it.income - it.spent }

    fun nextPlace(page: List<Line>): Int = (page.maxOfOrNull { it.place } ?: 0) + 1

    /** Rupees for one kilogram times the weight, rounded to whole paise. */
    fun price(rate: Long, grams: Long): Long = (rate * grams + 500) / 1000

    /** The line that a printed policy gives. The day is the day of the work, the renewal is the end of the policy. */
    fun of(contract: Contract, book: Book, today: Day, page: List<Line>, id: String, now: Long): Line = Line(
        id, book.id, Months.of(today).key, nextPlace(page), today, contract.name, contract.amount, contract.amount, renewal = contract.end, type = contract.type, client = contract.client, contract = contract.id, changed = now,
    )

    /** Puts [line] where the one with the place [to] stands, and moves the others on. */
    fun moved(page: List<Line>, line: Line, to: Int, now: Long): List<Line> {
        val order = page.filter { it.id != line.id }.toMutableList().apply { add(to.coerceIn(0, size), line) }
        return order.mapIndexedNotNull { i, l -> if (l.place == i + 1) null else l.copy(place = i + 1, changed = now) }
    }

    /** The years that a book has pages for, the newest first, always with this one. */
    fun months(lines: List<Line>, book: String, today: Day): List<Months> = (lines.filter { !it.gone && it.book == book }.mapNotNull { Months.parse(it.month) } + Months.of(today)).distinct().sortedDescending()

    /** How the money came in month by month, for a chart: twelve months up to [last]. */
    fun year(lines: List<Line>, book: String, last: Months): List<Pair<Months, Totals>> = (11 downTo 0).map { last.plus(-it) }.map { it to totals(page(lines, book, it)) }

    /** The books to start with. */
    fun first(now: Long, id: (Int) -> String): List<Book> = listOf(
        Book(id(0), "NIC register", BookKind.REGISTER, "NIC", 0, now), Book(id(1), "LIC register", BookKind.LIFE, "LIC", 1, now), Book(id(2), "Income and expense", BookKind.CASH, "", 2, now), Book(id(3), "Rubber", BookKind.TRADE, "", 3, now),
    )
}
