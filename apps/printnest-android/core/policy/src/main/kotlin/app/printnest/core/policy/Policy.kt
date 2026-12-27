package app.printnest.core.policy

enum class PolicyKind { VEHICLE, HEALTH, OTHER }

/** A day, without a time zone that could move it. */
data class Day(val year: Int, val month: Int, val day: Int) : Comparable<Day> {
    override fun compareTo(other: Day): Int = compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    /** The way dates are written in India: 03/03/2027. */
    override fun toString(): String = "%02d/%02d/%04d".format(day, month, year)

    val isReal: Boolean get() = year in 2000..2099 && month in 1..12 && day in 1..31

    /** Days since a fixed day, good enough to compare two dates. */
    val count: Int get() {
        val m = (month + 9) % 12
        val y = year - m / 10
        return 365 * y + y / 4 - y / 100 + y / 400 + (m * 306 + 5) / 10 + day - 1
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
) {
    /** The digits at the end of the mobile number that can be read. */
    val mobileEnd: String get() = mobile.takeLastWhile { it.isDigit() }
    val mobileHidden: Boolean get() = '*' in mobile

    /** How much of what belongs on a cover is there. */
    val found: Int get() = listOf(name, address.firstOrNull().orEmpty(), pin, amount, expiry?.toString().orEmpty(), mobile, vehicle.ifEmpty { if (kind == PolicyKind.HEALTH) "-" else "" }).count { it.isNotEmpty() }
}
