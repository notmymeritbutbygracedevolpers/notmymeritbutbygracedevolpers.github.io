package app.printnest.core.hub

import app.printnest.core.policy.Dates
import app.printnest.core.policy.Day

/** One row of a Google Sheet, by the names of its columns. Everything is text there. */
class Row(private val cells: Map<String, String>) {
    fun text(name: String): String = cells[name].orEmpty().trim()

    /** 2027-12-29 as the app writes it, or 29/12/2027 as somebody types it into the sheet. */
    fun day(name: String): Day? = text(name).let { t -> Day.parse(t.take(10)) ?: typed(t) ?: Dates.all(t).firstOrNull()?.second }

    /** Birthdays can be long ago, and Dates only knows the days of policies. */
    private fun typed(text: String): Day? = TYPED.find(text)?.destructured?.let { (d, m, y) -> Day(y.toInt(), m.toInt(), d.toInt()).takeIf { it.isDate } }
    fun money(name: String): Long = Money.read(text(name)) ?: 0
    fun flag(name: String): Boolean = text(name).lowercase() in YES
    fun long(name: String): Long = text(name).substringBefore('.').toLongOrNull() ?: 0
    fun int(name: String): Int = long(name).toInt()
    inline fun <reified E : Enum<E>> choice(name: String, or: E): E = text(name).let { t -> enumValues<E>().firstOrNull { it.name.equals(t, ignoreCase = true) } } ?: or

    private companion object {
        val TYPED = Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b")
        val YES = setOf("yes", "true", "1", "y", "x", "\u2713")
    }
}

/**
 * How one kind of record is written into a sheet and read back. The sheet belongs to the user, who may look at it and
 * change it by hand, so the columns have plain names and the values are readable.
 */
class Table<T : Kept>(val name: String, val columns: List<String>, private val write: (T) -> List<String>, private val read: (Row, String, Long, Boolean) -> T?) {
    val all: List<String> get() = listOf("id") + columns + listOf("changed", "gone")

    fun row(record: T): Map<String, String> = all.zip(listOf(record.id) + write(record) + listOf(record.changed.toString(), if (record.gone) "yes" else "")).toMap()

    /** Null for a row without a number of its own, or one that makes no sense. */
    fun record(cells: Map<String, String>): T? {
        val row = Row(cells)
        val id = row.text("id")
        return if (id.isEmpty()) null else read(row, id, row.long("changed"), row.flag("gone"))
    }
}

/** All tables of the hub. Their names are the names of the sheets. */
object Tables {
    private fun yes(b: Boolean) = if (b) "yes" else ""
    private fun iso(d: Day?) = d?.iso.orEmpty()

    val CLIENTS = Table("Clients", listOf("name", "house", "place", "pin", "phones", "mail", "birth", "photo", "contact", "note"), { c: Client -> listOf(c.name, c.house, c.place, c.pin, c.phones.joinToString(" / "), c.mail, iso(c.birth), c.photo, c.contact, c.note) }) { r, id, changed, gone ->
        Client(id, r.text("name"), r.text("house"), r.text("place"), r.text("pin"), r.text("phones").split('/', ',', ';').map { p -> p.filter { it.isDigit() || it == '+' } }.filter { it.length >= 5 }, r.text("mail"), r.day("birth"), r.text("photo"), r.text("contact"), r.text("note"), changed, gone)
    }
    val POLICIES = Table("Policies", listOf("client", "name", "phone", "insurer", "type", "vehicle", "number", "amount", "start", "end", "stage", "told", "paper", "source", "note"), { c: Contract -> listOf(c.client, c.name, c.phone, c.insurer, c.type, c.vehicle, c.number, Money.plain(c.amount), iso(c.start), iso(c.end), c.stage.name.lowercase(), iso(c.told), c.paper, c.source.name.lowercase(), c.note) }) { r, id, changed, gone ->
        Contract(id, r.text("client"), r.text("name"), r.text("phone"), r.text("insurer"), r.text("type"), r.text("vehicle"), r.text("number"), r.money("amount"), r.day("start"), r.day("end"), r.text("paper"), r.choice("stage", Stage.OPEN), r.day("told"), r.choice("source", Source.HAND), r.text("note"), changed, gone)
    }
    val PAPERS = Table("Papers", listOf("client", "kind", "title", "file", "drive"), { p: Paper -> listOf(p.client, p.kind.name.lowercase(), p.title, p.file, p.drive) }) { r, id, changed, gone ->
        Paper(id, r.text("client"), r.choice("kind", PaperKind.OTHER), r.text("file"), r.text("title"), r.text("drive"), changed, gone)
    }
    val JOBS = Table("Jobs", listOf("title", "note", "day", "time", "done", "client", "every"), { t: Task -> listOf(t.title, t.note, iso(t.day), if (t.minute < 0) "" else "%02d:%02d".format(t.minute / 60, t.minute % 60), yes(t.done), t.client, t.every.name.lowercase()) }) { r, id, changed, gone ->
        Task(id, r.text("title"), r.text("note"), r.day("day"), minute(r.text("time")), r.flag("done"), r.text("client"), r.choice("every", Every.ONCE), changed, gone)
    }
    val BOOKS = Table("Books", listOf("title", "kind", "company", "place"), { b: Book -> listOf(b.title, b.kind.name.lowercase(), b.company, b.place.toString()) }) { r, id, changed, gone ->
        Book(id, r.text("title"), r.choice("kind", BookKind.CASH), r.text("company"), r.int("place"), changed, gone)
    }
    val LINES = Table(
        "Ledger", listOf("book", "month", "place", "day", "name", "income", "spent", "paid", "filed", "covered", "posted", "renewal", "type", "paidOn", "rate", "kg", "note", "client", "contract"),
        { l: Line ->
            listOf(
                l.book, l.month, l.place.toString(), iso(l.day), l.name, Money.plain(l.income), Money.plain(l.spent), l.paid.letter, yes(l.filed), yes(l.covered), yes(l.posted), iso(l.renewal), l.type, iso(l.paidOn),
                if (l.rate == 0L) "" else Money.plain(l.rate), if (l.grams == 0L) "" else Weight.plain(l.grams), l.note, l.client, l.contract,
            )
        },
    ) { r, id, changed, gone ->
        Line(
            id, r.text("book"), r.text("month").take(7), r.int("place"), r.day("day"), r.text("name"), r.money("income"), r.money("spent"), Paid.entries.firstOrNull { it.letter.equals(r.text("paid"), true) } ?: Paid.NONE, r.flag("filed"), r.flag("covered"), r.flag("posted"),
            r.day("renewal"), r.text("type"), r.day("paidOn"), r.money("rate"), Weight.read(r.text("kg")) ?: 0, r.text("note"), r.text("client"), r.text("contract"), changed, gone,
        )
    }

    val ALL: List<Table<*>> = listOf(CLIENTS, POLICIES, PAPERS, JOBS, BOOKS, LINES)

    fun minute(text: String): Int = Regex("^(\\d{1,2}):(\\d{2})").find(text.trim())?.destructured?.let { (h, m) -> h.toInt() * 60 + m.toInt() }?.takeIf { it in 0 until 24 * 60 } ?: -1
}

object Weight {
    fun plain(grams: Long): String = "${grams / 1000}" + if (grams % 1000 == 0L) "" else ".%03d".format(grams % 1000).trimEnd('0')

    fun read(kg: String): Long? = Regex("^(\\d{1,7})(?:\\.(\\d{1,3}))?$").find(kg.trim().lowercase().removeSuffix("kg").trim())?.destructured?.let { (whole, rest) -> whole.toLong() * 1000 + rest.padEnd(3, '0').toLong() }
}
