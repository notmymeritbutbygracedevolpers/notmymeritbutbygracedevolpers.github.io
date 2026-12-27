package app.printnest.core.policy

object Dates {
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val NUMBERS = Regex("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})(?!\\d)")
    private val YEAR_FIRST = Regex("(?<!\\d)(\\d{4})[/-](\\d{1,2})[/-](\\d{1,2})(?!\\d)")
    private val NAMED = Regex("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[ /-]*(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[ ,/'-]*(\\d{4}|\\d{2})(?!\\d)", RegexOption.IGNORE_CASE)
    private val MONTH_FIRST = Regex("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.? (\\d{1,2}),? (\\d{4})", RegexOption.IGNORE_CASE)

    /** All dates in [text] with the places where they start. Days come before months, as everywhere in India. */
    fun all(text: String): List<Pair<Int, Day>> {
        val out = ArrayList<Pair<Int, Day>>()
        fun add(at: Int, year: String, month: Int, day: String) {
            val date = Day(year.toInt().let { if (it < 100) it + 2000 else it }, month, day.toInt())
            if (date.isReal) out += at to date
        }
        NUMBERS.findAll(text).forEach { m -> add(m.range.first, m.groupValues[3], m.groupValues[2].toInt(), m.groupValues[1]) }
        YEAR_FIRST.findAll(text).forEach { m -> add(m.range.first, m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3]) }
        NAMED.findAll(text).forEach { m -> add(m.range.first, m.groupValues[3], MONTHS.indexOf(m.groupValues[2].lowercase()) + 1, m.groupValues[1]) }
        MONTH_FIRST.findAll(text).forEach { m -> add(m.range.first, m.groupValues[3], MONTHS.indexOf(m.groupValues[1].lowercase()) + 1, m.groupValues[2]) }
        return out.sortedBy { it.first }
    }
}
