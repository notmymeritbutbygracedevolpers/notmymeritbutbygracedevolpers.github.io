package app.printnest.core.hub

import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.Dates
import app.printnest.core.policy.Day
import app.printnest.core.policy.Reading

/** One policy as it stands in a list or on a page of a portal. */
data class Found(val name: String = "", val phone: String = "", val number: String = "", val vehicle: String = "", val insurer: String = "", val type: String = "", val amount: Long = 0, val start: Day? = null, val end: Day? = null) {
    /** A renewal needs somebody or something, and a day. */
    val useful: Boolean get() = end != null && (name.isNotEmpty() || vehicle.isNotEmpty() || number.isNotEmpty())

    fun contract(id: String, now: Long, source: Source) = Contract(id, name = name, phone = phone, insurer = insurer, type = type, vehicle = vehicle, number = number, amount = amount, start = start, end = end, source = source, changed = now)
}

/**
 * Finds policies in any list: the registers that insurers let their agents download, a table on a web page, or the cards
 * that a portal shows on a phone. Columns are known by their heads. A list without heads is read by what its cells look like.
 */
object ListReader {
    private enum class Role(words: String, not: String = "$^") {
        NUMBER("policy\\s*(?:no|num|#|id)|^policy$|pol\\.?\\s*no", "prev|old|expir"),
        PHONE("mobile|phone|contact|whats|\\bcell\\b|\\bmob\\b", "person|name|office|agent"),
        VEHICLE("vehicle|reg(?:n|istration)?\\.?\\s*(?:no|num|mark)|\\bregn\\b", "make|model|class|type|year"),
        END("expir|\\bdue\\b|renewal\\s*(?:date|due|on)|\\bend\\b|valid\\s*(?:till|up)|risk\\s*(?:end|to)|to\\s*date|policy\\s*to|ends", "premium|amount|start"),
        START("start|incept|from\\s*date|commence|risk\\s*from|policy\\s*from|issue|effective", "premium|amount"),
        AMOUNT("premium|amount|payable|\\btotal\\b|\\bnet\\b", "insured|\\bidv\\b|commission|brok|\\bod\\b|\\btp\\b|sum|tax|gst|cover|date|due date|mode"),
        TYPE("product|\\btype\\b|class|\\bplan\\b|\\blob\\b|department|scheme|category", "business|payment|agent|renewal"),
        INSURER("insurer|company", "previous"),
        NAME("(?:insured|customer|client|proposer|holder|party|member|owner).*name|name.*(?:insured|customer|client|proposer|holder|owner)|^\\s*name\\s*$|^(?:insured|customer|client|proposer|policy\\s*holder)$", "agent|office|nominee|father|product|plan|branch|\\bid\\b|code");

        private val yes = Regex(words, RegexOption.IGNORE_CASE)
        private val no = Regex(not, RegexOption.IGNORE_CASE)
        fun fits(text: String): Boolean = yes.containsMatchIn(text) && !no.containsMatchIn(text)

        companion object {
            fun of(text: String): Role? = if (text.length > 48) null else entries.firstOrNull { it.fits(text) }
        }
    }

    /** All policies of a table. [insurer] is what the page or the file is known to come from. */
    fun table(rows: List<List<String>>, insurer: String = ""): List<Found> {
        val head = rows.take(HEAD_ROWS).withIndex().maxByOrNull { (_, row) -> roles(row).size }?.takeIf { (_, row) -> roles(row).let { it.size >= 2 && (Role.END in it.values || Role.NUMBER in it.values || Role.VEHICLE in it.values) } }
        if (head == null) return rows.mapNotNull { plain(it, insurer).takeIf { f -> f.useful } }
        val roles = roles(head.value)
        return rows.drop(head.index + 1).mapNotNull { row -> labelled(roles.mapNotNull { (i, role) -> row.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }?.let { role to it } }, insurer).takeIf { it.useful } }
    }

    private fun roles(row: List<String>): Map<Int, Role> {
        val out = LinkedHashMap<Int, Role>()
        row.forEachIndexed { i, cell -> Role.of(cell.trim())?.let { role -> if (role !in out.values || role == Role.AMOUNT && Regex("total|gross|payable", RegexOption.IGNORE_CASE).containsMatchIn(cell)) { out.entries.removeAll { it.value == role }; out[i] = role } } }
        return out
    }

    /** All policies of a page that shows each one as a card. A card is the list of its lines. */
    fun cards(cards: List<List<String>>, insurer: String = ""): List<Found> = cards.map { card(it, insurer) }.filter { it.useful }

    private fun card(lines: List<String>, insurer: String): Found {
        val pairs = ArrayList<Pair<Role, String>>()
        val rest = ArrayList<String>()
        var waiting: Role? = null
        for (line in lines.flatMap { it.split('\n', '|', '\u2022') }.map { it.trim() }.filter { it.isNotEmpty() }) {
            val colon = Regex("^([A-Za-z .()/#-]{2,40}?)\\s*[:\\-]\\s*(.+)$").find(line)
            val role = colon?.let { Role.of(it.groupValues[1]) }
            val alone = Role.of(line.trimEnd(':', ' '))
            // "Expires on 12 Jan 2027" has its label and its value in one line without a colon.
            val glued = Role.entries.firstOrNull { it == Role.END && it.fits(line) && Dates.all(line).isNotEmpty() }
            when {
                role != null -> { pairs += role to colon.groupValues[2]; waiting = null }
                glued != null -> { pairs += glued to line; waiting = null }
                alone != null && line.none { it.isDigit() } -> waiting = alone
                waiting != null -> { pairs += waiting to line; waiting = null }
                else -> rest += line
            }
        }
        val known = labelled(pairs, insurer)
        val guess = plain(rest, insurer)
        return Found(
            known.name.ifEmpty { guess.name }, known.phone.ifEmpty { guess.phone }, known.number.ifEmpty { guess.number }, known.vehicle.ifEmpty { guess.vehicle }, known.insurer.ifEmpty { guess.insurer }, known.type.ifEmpty { guess.type }, if (known.amount > 0) known.amount else guess.amount, known.start ?: guess.start, known.end ?: guess.end,
        )
    }

    private fun labelled(cells: List<Pair<Role, String>>, insurer: String): Found {
        fun of(role: Role): String = cells.firstOrNull { it.first == role }?.second.orEmpty()
        val vehicle = Reading.plate(of(Role.VEHICLE)) ?: of(Role.VEHICLE).uppercase().filter { it.isLetterOrDigit() || it == '-' }.takeIf { it.length in 5..14 && it.any { c -> c.isDigit() } }.orEmpty()
        return Found(
            name(of(Role.NAME)), phone(of(Role.PHONE)), Regex("[A-Za-z0-9][A-Za-z0-9/-]{5,}").find(of(Role.NUMBER))?.value?.takeIf { v -> v.count { it.isDigit() } >= 5 }.orEmpty(), vehicle, of(Role.INSURER).ifEmpty { insurer }, type(of(Role.TYPE), vehicle), amount(of(Role.AMOUNT)), day(of(Role.START)), day(of(Role.END)),
        )
    }

    /** Without labels a cell is known by its look: a date, a number plate, a phone number, an amount. */
    private fun plain(cells: List<String>, insurer: String): Found {
        val days = cells.flatMap { c -> Dates.all(c).map { it.second } }.ifEmpty { cells.mapNotNull { serial(it) } }
        val vehicle = cells.firstNotNullOfOrNull { Reading.plate(it) }.orEmpty()
        val phone = cells.firstNotNullOfOrNull { c -> phone(c).takeIf { it.isNotEmpty() && c.count { x -> x.isLetter() } == 0 } }.orEmpty()
        val number = cells.firstOrNull { c -> c.length in 8..32 && c.count { it.isDigit() } >= 6 && c.none { it == ' ' || it == '.' } && Dates.all(c).isEmpty() && Reading.plate(c) == null && phone(c).isEmpty() }.orEmpty()
        val name = cells.filter { c -> c.count { it.isLetter() } >= 3 && c.none { it.isDigit() } }.mapNotNull { Reading.person(it) }.firstOrNull { it.length in 3..50 && !Regex("^(?:active|pending|due|renew|expired|view|details|download|private|comprehensive|two|package|health|motor)", RegexOption.IGNORE_CASE).containsMatchIn(it) }.orEmpty()
        val amount = cells.filter { c -> c != number && c != phone && c.none { it == '/' && c.contains(Regex("\\d/\\d")) } && Regex("^(?:\u20B9|rs\\.?|inr)?\\s*\\d{1,3}(?:,?\\d{2,3})*(?:\\.\\d{1,2})?(?:/-)?$", RegexOption.IGNORE_CASE).matches(c.trim()) }.map { amount(it) }.filter { it in 100_00L..500_000_00L }.maxOrNull() ?: 0
        val type = cells.firstNotNullOfOrNull { c -> TYPES.firstOrNull { it.first.containsMatchIn(c) }?.second }.orEmpty()
        return Found(name, phone, number, vehicle, insurer, type, amount, if (days.size > 1) days.min() else null, days.maxOrNull())
    }

    private fun name(text: String): String = Reading.person(Reading.latin(text), sure = true) ?: Reading.latin(text).take(60)
    private fun phone(text: String): String = Regex("(?<!\\d)(?:\\+?91[ -]?|0)?([6-9]\\d{4}[ -]?\\d{5})(?!\\d)").find(text)?.let { ContactMatcher.ten(it.groupValues[1]) }.orEmpty()
    private fun day(text: String): Day? = Dates.all(text).lastOrNull()?.second ?: serial(text)

    /** Spreadsheets keep days as numbers that count from the end of 1899. */
    private fun serial(text: String): Day? = Regex("^(\\d{5})(?:\\.\\d+)?$").find(text.trim())?.groupValues?.get(1)?.toInt()?.takeIf { it in 36_526..73_050 }?.let { Day.of(Day(1899, 12, 30).count + it) }

    private fun amount(text: String): Long = Money.read(text.replace(Regex("(?i)inr"), "").replace(Regex("[^0-9.,/-]"), "").trim(',', '.')) ?: 0

    private fun type(text: String, vehicle: String): String = TYPES.firstOrNull { it.first.containsMatchIn(text) }?.second ?: text.take(30).ifEmpty { if (vehicle.isEmpty()) "" else "Vehicle" }

    private val TYPES = listOf(
        "two[ -]?wheeler|motor ?cycle|scooter|\\b2 ?w\\b|\\bbike\\b" to "Bike", "private car|\\bcar\\b|\\bpvt\\b|4 ?wheeler|four wheeler" to "Car", "goods|\\bgcv\\b" to "Goods vehicle", "passenger|\\bpcv\\b|taxi|\\bbus\\b|\\bauto\\b" to "Passenger vehicle", "tractor" to "Tractor",
        "health|mediclaim|medi|hospital|parivar|optima|family|senior|star (?:comp|women|cardiac|young)|red carpet|super surplus" to "Health", "accident|\\bjpa\\b|\\bpa\\b" to "Accident", "fire|burglar|shop|house" to "Fire", "life|endowment|jeevan|money back|term" to "Life", "travel" to "Travel",
    ).map { (key, name) -> Regex(key, RegexOption.IGNORE_CASE) to name }

    private const val HEAD_ROWS = 25

    /** A text with commas, semicolons or tabs between its cells. Cells in quotes may hold all of them. */
    fun split(text: String): List<List<String>> {
        // The first lines can be a title without any mark.
        val start = text.lineSequence().take(HEAD_ROWS).toList()
        val mark = listOf(',', ';', '\t').maxByOrNull { m -> start.sumOf { line -> line.count { it == m } } } ?: ','
        val out = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() {
            row += cell.toString().trim()
            cell.setLength(0)
        }
        fun endRow() {
            endCell()
            if (row.any { it.isNotEmpty() }) out += row
            row = ArrayList()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == mark -> endCell()
                !quoted && (c == '\n' || c == '\r') -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        endRow()
        return out
    }
}
