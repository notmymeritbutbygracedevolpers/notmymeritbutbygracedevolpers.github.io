package app.printnest.convert.office

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** Shows cell values the way Excel does, for the common number, percentage, currency, date and time formats. */
internal object ExcelNumbers {
    private val BUILT_IN = mapOf(
        0 to "General", 1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%", 11 to "0.00E+00",
        12 to "General", 13 to "General", 14 to "dd/mm/yyyy", 15 to "d-mmm-yy", 16 to "d-mmm", 17 to "mmm-yy", 18 to "h:mm AM/PM",
        19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss", 22 to "dd/mm/yyyy h:mm", 37 to "#,##0;(#,##0)", 38 to "#,##0;(#,##0)",
        39 to "#,##0.00;(#,##0.00)", 40 to "#,##0.00;(#,##0.00)", 44 to "#,##0.00", 45 to "mm:ss", 46 to "[h]:mm:ss", 47 to "mm:ss", 49 to "@",
    )

    fun code(id: Int, custom: Map<Int, String>): String = custom[id] ?: BUILT_IN[id] ?: "General"

    fun format(value: Double, code: String, date1904: Boolean = false): String {
        // Only a damaged file holds such a value. Excel shows this word for it.
        if (!value.isFinite()) return "#NUM!"
        if (code == "General" || code == "@" || code.isBlank()) return general(value)
        val (section, negativeShown) = pickSection(value, code)
        if (section == "General") return general(value)
        val clean = section.replace(Regex("\\[(?!h+]|m+]|s+])[^]]*]", RegexOption.IGNORE_CASE)) { m ->
            // [$₹-4009] keeps its currency sign.
            if (m.value.startsWith("[$")) "\"" + m.value.substring(2).substringBefore('-').trimEnd(']') + "\"" else ""
        }
        val bare = clean.replace(Regex("\"[^\"]*\"|\\\\."), "")
        if (Regex("[ymdhs]", RegexOption.IGNORE_CASE).containsMatchIn(bare)) return date(value, clean, date1904)
        val number = if (negativeShown) abs(value) else value
        return number(number, clean)
    }

    /** Chooses between `positive;negative;zero` and sections with a condition such as `[>=100000]`. */
    private fun pickSection(value: Double, code: String): Pair<String, Boolean> {
        val sections = split(code)
        val condition = Regex("\\[(<=|>=|<>|<|>|=)\\s*(-?[0-9.]+)]")
        val conditional = sections.any { condition.containsMatchIn(it) }
        if (conditional) {
            for (s in sections) {
                val m = condition.find(s) ?: return s to false
                if (matches(value, m.groupValues[1], m.groupValues[2].toDoubleOrNull() ?: 0.0)) return s to false
            }
            return sections.last() to false
        }
        return when {
            value < 0 && sections.size > 1 -> sections[1] to true
            value == 0.0 && sections.size > 2 -> sections[2] to false
            else -> sections[0] to false
        }
    }

    private fun matches(v: Double, op: String, limit: Double): Boolean = when (op) {
        ">=" -> v >= limit
        "<=" -> v <= limit
        ">" -> v > limit
        "<" -> v < limit
        "<>" -> v != limit
        else -> v == limit
    }

    /** Splits on semicolons that are not quoted or escaped. */
    private fun split(code: String): List<String> {
        val out = ArrayList<String>()
        val part = StringBuilder()
        var quoted = false
        var i = 0
        while (i < code.length) {
            val c = code[i]
            when {
                c == '\\' && i + 1 < code.length -> part.append(c).append(code[++i])
                c == '"' -> { quoted = !quoted; part.append(c) }
                c == ';' && !quoted -> { out += part.toString(); part.clear() }
                else -> part.append(c)
            }
            i++
        }
        out += part.toString()
        return out
    }

    private fun general(value: Double): String {
        if (value == floor(value) && abs(value) < 1e15) return value.toLong().toString()
        if (abs(value) >= 1e11 || abs(value) < 1e-9) return String.format(Locale.ROOT, "%.5E", value)
        return BigDecimal(value).round(java.math.MathContext(10)).stripTrailingZeros().toPlainString()
    }

    private sealed interface Token {
        data class Literal(val text: String) : Token
        data class Digit(val c: Char) : Token
        data object Point : Token
    }

    private fun number(value: Double, code: String): String {
        if (code.contains("E+", ignoreCase = true) || code.contains("E-", ignoreCase = true)) return String.format(Locale.ROOT, "%.2E", value)
        val tokens = ArrayList<Token>()
        var percent = false
        var grouping = false
        var scaleCommas = 0
        var i = 0
        while (i < code.length) {
            when (val c = code[i]) {
                '"' -> {
                    val end = code.indexOf('"', i + 1).let { if (it < 0) code.length else it }
                    tokens += Token.Literal(code.substring(i + 1, end))
                    i = end
                }
                '\\' -> if (i + 1 < code.length) tokens += Token.Literal(code[++i].toString())
                '_' -> { i++; tokens += Token.Literal(" ") }
                '*' -> i++
                '0', '#', '?' -> tokens += Token.Digit(c)
                '.' -> tokens += Token.Point
                ',' -> if (code.drop(i + 1).any { it in "0#?" }) grouping = true else scaleCommas++
                '%' -> { percent = true; tokens += Token.Literal("%") }
                '@' -> Unit
                else -> tokens += Token.Literal(c.toString())
            }
            i++
        }
        if (tokens.none { it is Token.Digit }) return tokens.filterIsInstance<Token.Literal>().joinToString("") { it.text }
        var scaled = BigDecimal(value.toString())
        if (percent) scaled = scaled.movePointRight(2)
        repeat(scaleCommas) { scaled = scaled.movePointLeft(3) }
        return assemble(scaled, tokens, grouping)
    }

    private fun assemble(value: BigDecimal, tokens: List<Token>, grouping: Boolean): String {
        val point = tokens.indexOf(Token.Point)
        val whole = if (point < 0) tokens else tokens.subList(0, point)
        val fraction = if (point < 0) emptyList() else tokens.subList(point + 1, tokens.size)
        val places = fraction.count { it is Token.Digit }
        val rounded = value.abs().setScale(places, RoundingMode.HALF_UP)
        val plain = rounded.toPlainString()
        val digits = plain.substringBefore('.').let { if (it == "0") "" else it }
        val decimals = plain.substringAfter('.', "")
        val sign = if (value.signum() < 0 && rounded.signum() != 0) "-" else ""

        // The whole part is filled from the right, so literal commas (Indian lakh formats) land in the right places.
        val reversed = StringBuilder()
        var at = digits.length - 1
        var written = 0
        val firstDigit = whole.indexOfFirst { it is Token.Digit }
        for (index in whole.indices.reversed()) {
            when (val t = whole[index]) {
                is Token.Literal -> {
                    val insideNumber = firstDigit in 0 until index && whole.subList(index, whole.size).any { it is Token.Digit }
                    if (!insideNumber || at >= 0) reversed.append(t.text.reversed())
                }
                is Token.Digit -> {
                    val take = if (index == firstDigit) at + 1 else 1
                    repeat(maxOf(take, 1)) {
                        val d = if (at >= 0) digits[at--] else if (t.c == '0') '0' else null
                        if (d != null) {
                            if (grouping && written > 0 && written % 3 == 0) reversed.append(',')
                            reversed.append(d)
                            written++
                        }
                    }
                }
                Token.Point -> Unit
            }
        }
        val out = StringBuilder(sign).append(reversed.reverse())
        if (point >= 0) {
            val tail = StringBuilder()
            var d = 0
            var keep = decimals.length
            val optional = fraction.filterIsInstance<Token.Digit>().map { it.c != '0' }
            while (keep > 0 && optional[keep - 1] && decimals[keep - 1] == '0') keep--
            if (keep > 0) tail.append('.')
            for (t in fraction) {
                when (t) {
                    is Token.Digit -> {
                        if (d < keep) tail.append(decimals[d])
                        d++
                    }
                    is Token.Literal -> tail.append(t.text)
                    Token.Point -> Unit
                }
            }
            out.append(tail)
        }
        return out.toString()
    }

    private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    private fun date(value: Double, code: String, date1904: Boolean): String {
        if (value < 0 || value > 2_958_466) return general(value)
        val seconds = (value * 86_400).roundToLong()
        // Excel counts a 29 February 1900 that never existed, so early dates are one day off.
        val base = if (date1904) LocalDateTime.of(1904, 1, 1, 0, 0) else LocalDateTime.of(1899, 12, if (value < 60) 31 else 30, 0, 0)
        val t = base.plusSeconds(seconds)
        val twelve = Regex("AM/PM|A/P", RegexOption.IGNORE_CASE).containsMatchIn(code)
        val out = StringBuilder()
        var lastWasHour = false
        val parts = Regex("\"[^\"]*\"|\\\\.|\\[h+]|\\[m+]|\\[s+]|AM/PM|A/P|y+|m+|d+|h+|s+(\\.0+)?|.", RegexOption.IGNORE_CASE).findAll(code).map { it.value }.toList()
        parts.forEachIndexed { index, part ->
            val low = part.lowercase()
            val nextUnit = parts.drop(index + 1).firstOrNull { it.lowercase().first() in "ymdhs" && it.first() != '"' }?.lowercase()
            when {
                part.startsWith("\"") -> out.append(part.trim('"'))
                part.startsWith("\\") -> out.append(part.drop(1))
                low.startsWith("[h") -> { out.append(seconds / 3600); lastWasHour = true }
                low.startsWith("[m") -> out.append(seconds / 60)
                low.startsWith("[s") -> out.append(seconds)
                low == "am/pm" -> out.append(if (t.hour < 12) "AM" else "PM")
                low == "a/p" -> out.append(if (t.hour < 12) "A" else "P")
                low.first() == 'y' -> out.append(if (low.length > 2) t.year.toString() else two(t.year % 100))
                low.first() == 'h' -> { val h = if (twelve) (t.hour + 11) % 12 + 1 else t.hour; out.append(if (low.length > 1) two(h) else h); lastWasHour = true }
                low.first() == 's' -> out.append(if (low.length > 1) two(t.second) else t.second)
                low.first() == 'm' && (lastWasHour || nextUnit?.startsWith("s") == true) -> { out.append(if (low.length > 1) two(t.minute) else t.minute); lastWasHour = false }
                low.first() == 'm' -> out.append(month(t.monthValue, low.length))
                low.first() == 'd' -> out.append(day(t, low.length))
                part == "_" || part == "*" || part == "@" -> Unit
                else -> out.append(part)
            }
        }
        return out.toString()
    }

    private fun month(m: Int, letters: Int) = when (letters) { 1 -> m.toString(); 2 -> two(m); 3 -> MONTHS[m - 1].take(3); 5 -> MONTHS[m - 1].take(1); else -> MONTHS[m - 1] }
    private fun day(t: LocalDateTime, letters: Int) = when (letters) {
        1 -> t.dayOfMonth.toString()
        2 -> two(t.dayOfMonth)
        3 -> DAYS[t.dayOfWeek.value - 1].take(3)
        else -> DAYS[t.dayOfWeek.value - 1]
    }
    private fun two(n: Int) = n.toString().padStart(2, '0')
}
