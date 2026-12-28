package app.printnest.core.policy

/** Rupees in digits and in words, the Indian way with lakhs and crores. */
object Amounts {
    private val NUMBER = Regex("(?<![\\d.,/-])(\\d{1,3}(?:,\\d{2,3})+|\\d{2,9})(?:\\.(\\d{1,2}))?(?![\\d,]|[./-]\\d)")
    private val SMALL = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
    private val TENS = "- - twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
    private val KNOWN = (SMALL + TENS.drop(2) + listOf("hundred", "thousand", "lakh", "lakhs", "lac", "lacs", "crore", "crores", "fourty")).toSet()

    /** The first amount in [text], in whole rupees. */
    fun first(text: String): Long? = NUMBER.find(text)?.let { m -> m.groupValues[1].replace(",", "").toLongOrNull()?.let { if (m.groupValues[2].padEnd(2, '0').take(2) >= "50" && m.groupValues[2].isNotEmpty()) it + 1 else it } }

    /** 1234567 becomes 12,34,567. */
    fun commas(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        return digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
    }

    /** The words of an amount without "and", "rupees" and "only", so that two spellings can be compared. */
    fun words(value: Long): String {
        val out = ArrayList<String>()
        fun below100(n: Int) {
            if (n >= 20) {
                out += TENS[n / 10]
                if (n % 10 > 0) out += SMALL[n % 10]
            } else if (n > 0) out += SMALL[n]
        }
        fun part(n: Int, name: String) {
            if (n == 0) return
            if (n >= 100) {
                out += listOf(SMALL[(n / 100).coerceAtMost(9)], "hundred")
                below100(n % 100)
            } else below100(n)
            if (name.isNotEmpty()) out += name
        }
        part((value / 10_000_000).toInt(), "crore")
        part((value / 100_000 % 100).toInt(), "lakh")
        part((value / 1000 % 100).toInt(), "thousand")
        part((value % 1000).toInt(), "")
        return out.joinToString(" ")
    }

    /** "seven thousand three hundred seventy one" becomes 7371. Null when the words are no number. */
    fun number(words: String): Long? {
        var total = 0L
        var part = 0L
        var any = false
        for (word in words.lowercase().split(' ', '-').filter { it.isNotBlank() && it != "and" }) {
            when (word) {
                in SMALL -> part += SMALL.indexOf(word)
                in TENS.drop(2) -> part += TENS.indexOf(word) * 10
                "hundred" -> part = maxOf(part, 1) * 100
                "thousand" -> { total += maxOf(part, 1) * 1_000; part = 0 }
                "lakh" -> { total += maxOf(part, 1) * 100_000; part = 0 }
                "crore" -> { total = (total + maxOf(part, 1)) * 10_000_000; part = 0 }
                else -> return null
            }
            any = true
        }
        return if (any) total + part else null
    }

    /** Every amount that is written out in [text]. A word can be cut off at the end of a line, so lines are joined. */
    fun wordsIn(text: String): Set<String> {
        val out = HashSet<String>()
        var now = ArrayList<String>()
        fun end() {
            if (now.size > 1) out += now.joinToString(" ")
            now = ArrayList()
        }
        for (word in Regex("[A-Za-z]+|\\d+").findAll(text).map { it.value.lowercase() }) {
            when (word) {
                in KNOWN -> now += when (word) { "lakhs", "lac", "lacs" -> "lakh"; "crores" -> "crore"; "fourty" -> "forty"; else -> word }
                "and", "rupees", "rs" -> if (word != "and") end()
                else -> end()
            }
        }
        end()
        return out
    }
}
