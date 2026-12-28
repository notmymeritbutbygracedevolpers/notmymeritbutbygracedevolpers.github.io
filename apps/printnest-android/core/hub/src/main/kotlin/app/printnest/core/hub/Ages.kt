package app.printnest.core.hub

import app.printnest.core.policy.Day

/** An age in years, months and days, with everything that a form may ask for. */
data class Age(val years: Int, val months: Int, val days: Int, val allMonths: Int, val weeks: Int, val allDays: Int, val nextBirthday: Day, val untilMonths: Int, val untilDays: Int, val turning: Int, val weekday: String) {
    /** The age that insurers count with: the birthday that is nearer. */
    val nearest: Int get() = if (months >= 6) years + 1 else years
}

object Ages {
    private val WEEK = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    fun weekday(day: Day): String = WEEK[Math.floorMod(day.count + 2, 7)]

    /** Null when [on] lies before [birth]. */
    fun of(birth: Day, on: Day): Age? {
        if (!birth.isDate || !on.isDate || on < birth) return null
        val (years, months, days) = between(birth, on)
        var next = birthday(birth, on.year)
        if (next < on || next == on) next = birthday(birth, on.year + 1)
        val (_, untilMonths, untilDays) = between(on, next)
        val all = on.count - birth.count
        return Age(years, months, days, years * 12 + months, all / 7, all, next, untilMonths + if (untilMonths == 0 && untilDays == 0) 12 else 0, untilDays, next.year - birth.year, weekday(birth))
    }

    private fun birthday(birth: Day, year: Int): Day = Day(year, birth.month, minOf(birth.day, Day.monthLength(year, birth.month)))

    /** Whole years, then whole months, then the days that are left. */
    fun between(from: Day, to: Day): Triple<Int, Int, Int> {
        var months = (to.year - from.year) * 12 + to.month - from.month
        fun after(m: Int): Day = Months.of(from).plus(m).let { Day(it.year, it.month, minOf(from.day, Day.monthLength(it.year, it.month))) }
        if (after(months) > to) months--
        return Triple(months / 12, months % 12, to.count - after(months).count)
    }

    /** The day on which somebody becomes [years] old. */
    fun turns(birth: Day, years: Int): Day = birthday(birth, birth.year + years)
}
