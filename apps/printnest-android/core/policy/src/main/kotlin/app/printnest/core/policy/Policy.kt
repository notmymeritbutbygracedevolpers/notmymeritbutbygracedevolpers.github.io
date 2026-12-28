package app.printnest.core.policy

enum class PolicyKind { VEHICLE, HEALTH, OTHER }

/** A day, without a time zone that could move it. */
data class Day(val year: Int, val month: Int, val day: Int) : Comparable<Day> {
    override fun compareTo(other: Day): Int = compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    /** The way dates are written in India: 03/03/2027. */
    override fun toString(): String = "%02d/%02d/%04d".format(day, month, year)

    val isReal: Boolean get() = year in 2000..2099 && isDate

    /** A day that the calendar has. Birthdays may be older than any policy. */
    val isDate: Boolean get() = year in 1800..2200 && month in 1..12 && day in 1..monthLength(year, month)

    /** The day of the month stays the same. 29 February becomes 28 February in years that do not have it. */
    fun plusYears(years: Int): Day = Day(year + years, month, minOf(day, monthLength(year + years, month)))

    fun plusDays(days: Int): Day = of(count + days)

    /** Days since a fixed day, good enough to compare two dates. */
    val count: Int get() {
        val m = (month + 9) % 12
        val y = year - m / 10
        return 365 * y + y / 4 - y / 100 + y / 400 + (m * 306 + 5) / 10 + day - 1
    }

    /** 2027-03-03, which sorts by itself and has the same meaning everywhere. */
    val iso: String get() = "%04d-%02d-%02d".format(year, month, day)

    companion object {
        fun leap(year: Int): Boolean = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)

        fun monthLength(year: Int, month: Int): Int = when (month) {
            2 -> if (leap(year)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

        /** The other way round from [count]. */
        fun of(count: Int): Day {
            var y = (10000L * count + 14780) / 3652425
            var rest = count - (365 * y + y / 4 - y / 100 + y / 400)
            if (rest < 0) {
                y--
                rest = count - (365 * y + y / 4 - y / 100 + y / 400)
            }
            val m = (100 * rest + 52) / 3060
            return Day((y + (m + 2) / 12).toInt(), ((m + 2) % 12 + 1).toInt(), (rest - (m * 306 + 5) / 10 + 1).toInt())
        }

        fun parse(iso: String): Day? = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(iso.trim())?.destructured?.let { (y, m, d) -> Day(y.toInt(), m.toInt(), d.toInt()).takeIf { it.isDate } }
    }
}

/** What an insurance policy says about the customer. Everything that could not be found is empty. */
data class Policy(
    val insurer: String = "",
    val kind: PolicyKind = PolicyKind.OTHER,
    val number: String = "",
    val name: String = "",
    /** The address in natural pieces: the house, the post office, the places. State and PIN are kept apart. */
    val address: List<String> = emptyList(),
    val district: String = "",
    val state: String = "",
    val pin: String = "",
    val vehicle: String = "",
    val start: Day? = null,
    val expiry: Day? = null,
    /** Whole rupees with Indian commas, such as 14,267. */
    val amount: String = "",
    /** True when the amount was found a second time in words. */
    val amountChecked: Boolean = false,
    /** Ten characters. A star stands for each digit that the insurer has hidden. */
    val mobile: String = "",
    /** What is insured in one word: Car, Bike, Health. */
    val type: String = "",
) {
    /** The digits at the end of the mobile number that can be read. */
    val mobileEnd: String get() = mobile.takeLastWhile { it.isDigit() }
    val mobileHidden: Boolean get() = '*' in mobile

    /** How much of what belongs on a cover is there. */
    val found: Int get() = listOf(name, address.firstOrNull().orEmpty(), pin, amount, expiry?.toString().orEmpty(), mobile, vehicle.ifEmpty { if (kind == PolicyKind.HEALTH) "-" else "" }).count { it.isNotEmpty() }
}
