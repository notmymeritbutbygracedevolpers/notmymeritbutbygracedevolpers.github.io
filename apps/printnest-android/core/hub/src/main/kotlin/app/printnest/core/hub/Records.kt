package app.printnest.core.hub

import app.printnest.core.policy.Day

/**
 * Something that is kept on the phone and in the user's own Google Sheet. When both have a different version, the one
 * with the newer [changed] counts. [gone] marks what was deleted, so that the other side deletes it too.
 */
sealed interface Kept {
    val id: String
    val changed: Long
    val gone: Boolean
}

/** The same record with a new time, and perhaps deleted. */
fun Kept.touched(at: Long, away: Boolean = gone): Kept = when (this) {
    is Client -> copy(changed = at, gone = away)
    is Contract -> copy(changed = at, gone = away)
    is Paper -> copy(changed = at, gone = away)
    is Task -> copy(changed = at, gone = away)
    is Book -> copy(changed = at, gone = away)
    is Line -> copy(changed = at, gone = away)
}

/** Somebody the agent works for. */
data class Client(
    override val id: String, val name: String, val house: String = "", val place: String = "", val pin: String = "", val phones: List<String> = emptyList(), val mail: String = "", val birth: Day? = null,
    /** The name of the picture in the private folder of the app. */
    val photo: String = "",
    /** Leads to the same person in the contacts of the phone. */
    val contact: String = "",
    val note: String = "", override val changed: Long = 0, override val gone: Boolean = false,
) : Kept

/** How far the renewal of a policy has come. */
enum class Stage(val label: String) { OPEN("To do"), TOLD("Told"), DONE("Renewed"), LOST("Not renewed") }

enum class Source(val label: String) { POLICY("From the policy"), LIST("From a list"), PORTAL("From a portal"), BOOK("From the ledger"), HAND("Typed") }

/** A policy that ends on a day and has to be renewed. */
data class Contract(
    override val id: String, val client: String = "", val name: String, val phone: String = "", val insurer: String = "", val type: String = "", val vehicle: String = "", val number: String = "", val amount: Long = 0, val start: Day? = null, val end: Day? = null,
    /** The policy itself in the private folder of the app. */
    val paper: String = "",
    val stage: Stage = Stage.OPEN, val told: Day? = null, val source: Source = Source.HAND, val note: String = "", override val changed: Long = 0, override val gone: Boolean = false,
) : Kept {
    /** What tells one policy of a customer from the others. */
    val about: String get() = vehicle.ifEmpty { type.ifEmpty { insurer } }
}

enum class PaperKind(val label: String, val card: Boolean = false) {
    RC_FRONT("RC book, front", true), RC_BACK("RC book, back", true), AADHAAR_FRONT("Aadhaar, front", true), AADHAAR_BACK("Aadhaar, back", true), PAN("PAN card", true), LICENCE("Driving licence", true),
    MEDICLAIM("Mediclaim card", true), PHOTO("Passport photo"), POLICY("Policy"), OLD_POLICY("Earlier policy"), VEHICLE("Photo of the vehicle"), OTHER("Other paper")
}

/** A picture or a PDF that belongs to a client. */
data class Paper(
    override val id: String, val client: String, val kind: PaperKind = PaperKind.OTHER, val file: String = "", val title: String = "",
    /** The same file in the user's Google Drive, once it is there. */
    val drive: String = "",
    override val changed: Long = 0, override val gone: Boolean = false,
) : Kept

enum class Every(val label: String) { ONCE("Once"), DAY("Every day"), WEEK("Every week"), MONTH("Every month"), YEAR("Every year") }

/** Something to be done, with or without a day. [minute] counts from midnight, -1 means any time of the day. */
data class Task(
    override val id: String, val title: String, val note: String = "", val day: Day? = null, val minute: Int = -1, val done: Boolean = false, val client: String = "", val every: Every = Every.ONCE, override val changed: Long = 0, override val gone: Boolean = false,
) : Kept {
    /** The same thing again at its next turn, or null when it happens only once. */
    fun next(): Task? {
        val from = day ?: return null
        return when (every) {
            Every.ONCE -> null
            Every.DAY -> copy(day = from.plusDays(1))
            Every.WEEK -> copy(day = from.plusDays(7))
            Every.MONTH -> copy(day = Months.of(from).plus(1).let { Day(it.year, it.month, minOf(from.day, Day.monthLength(it.year, it.month))) })
            Every.YEAR -> copy(day = from.plusYears(1))
        }
    }
}

/** One month of one year, as on the head of a page. */
data class Months(val year: Int, val month: Int) : Comparable<Months> {
    fun plus(n: Int): Months = (year * 12 + month - 1 + n).let { Months(Math.floorDiv(it, 12), Math.floorMod(it, 12) + 1) }
    override fun compareTo(other: Months): Int = compareValuesBy(this, other, { it.year }, { it.month })
    val first: Day get() = Day(year, month, 1)
    val last: Day get() = Day(year, month, Day.monthLength(year, month))
    val key: String get() = "%04d-%02d".format(year, month)
    val title: String get() = NAMES[month - 1] + " " + year

    companion object {
        val NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        fun of(day: Day) = Months(day.year, day.month)
        fun parse(key: String): Months? = Regex("^(\\d{4})-(\\d{2})$").find(key)?.destructured?.let { (y, m) -> Months(y.toInt(), m.toInt()).takeIf { it.month in 1..12 } }
    }
}

/** The kinds of books that lie on an agent's desk. */
enum class BookKind(val label: String, val about: String) {
    REGISTER("Insurance register", "One page a month: income, paid to the company, GPay or cash, file, cover, renewal, type"),
    LIFE("LIC register", "Due date, paid date, premium, paid to LIC"),
    CASH("Income and expense", "Date, item, income, expense, balance"),
    TRADE("Sales by weight", "Date, item, rupees per kg, kg, income, expense"),
}

data class Book(override val id: String, val title: String, val kind: BookKind = BookKind.CASH, val company: String = "", val place: Int = 0, override val changed: Long = 0, override val gone: Boolean = false) : Kept

/** How a customer has paid. The letters are the ones from the paper register. */
enum class Paid(val letter: String, val label: String) { NONE("", "Not yet"), GPAY("G", "GPay"), CASH("C", "Cash"), CHEQUE("CH", "Cheque"), CARD("CD", "Card") }

/** One line of a book. Which parts are used depends on the kind of the book. */
data class Line(
    override val id: String, val book: String, val month: String, val place: Int = 0, val day: Day? = null, val name: String = "", val income: Long = 0, val spent: Long = 0, val paid: Paid = Paid.NONE,
    /** The papers are in the file, the cover is made, the letter is posted. */
    val filed: Boolean = false, val covered: Boolean = false, val posted: Boolean = false,
    val renewal: Day? = null, val type: String = "",
    /** Only in the LIC register: the day on which it was paid. */
    val paidOn: Day? = null,
    /** Only for sales by weight: paise for one kilogram, and grams. */
    val rate: Long = 0, val grams: Long = 0,
    val note: String = "", val client: String = "", val contract: String = "", override val changed: Long = 0, override val gone: Boolean = false,
) : Kept {
    /** A remark at the foot of the page, as it is written there with a pencil. */
    val remark: Boolean get() = place < 0
}
