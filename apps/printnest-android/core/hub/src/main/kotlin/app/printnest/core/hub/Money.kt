package app.printnest.core.hub

import app.printnest.core.policy.Amounts
import kotlin.math.abs

/** Amounts are kept in paise, so that sums never lose anything. */
object Money {
    /** 7,371 or 2,346.50. Paise are only written when there are some. */
    fun show(paise: Long): String {
        val whole = Amounts.commas(abs(paise) / 100)
        val rest = abs(paise) % 100
        return (if (paise < 0) "-" else "") + whole + if (rest == 0L) "" else ".%02d".format(rest)
    }

    fun rupees(paise: Long): String = (if (paise < 0) "-" else "") + "\u20B9" + show(abs(paise))

    /** What somebody has typed: 7371, 7,371/- or Rs 2346.5. Null when it is no amount. */
    fun read(text: String): Long? {
        val clean = text.trim().removePrefix("\u20B9").replace(Regex("^(?i)rs\\.?\\s*"), "").replace(",", "").removeSuffix("/-").removeSuffix(".").trim()
        val match = Regex("^(-?)(\\d{1,12})(?:\\.(\\d{1,2}))?$").find(clean) ?: return null
        val (sign, whole, rest) = match.destructured
        val value = whole.toLong() * 100 + rest.padEnd(2, '0').take(2).toLong()
        return if (sign == "-") -value else value
    }

    /** The plain number for a table: 7371 or 2346.50. */
    fun plain(paise: Long): String = (if (paise < 0) "-" else "") + abs(paise) / 100 + if (paise % 100 == 0L) "" else ".%02d".format(abs(paise) % 100)
}
