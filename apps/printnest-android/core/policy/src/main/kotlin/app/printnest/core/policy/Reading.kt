package app.printnest.core.policy

/** Recognises single values in a piece of text: a name, a number plate, a phone number. */
object Reading {
    val NEXT_LABEL = Regex("\\s{2,}|\\b(?:Customer ID|PAN\\b|Address|City|District|State|Pin\\b|Pincode|Phone|Mobile|Telephone|E-?mail|Agent|GSTIN|Aadha?ar)\\b", RegexOption.IGNORE_CASE)
    private val NO_NAME = Regex("address|policy|insurance|\\boffice\\b|customer|details|\\bdob\\b|gender|email|mobile|\\bpremium\\b|registration|certificate|\\bnominee\\b|\\bnot applicable\\b", RegexOption.IGNORE_CASE)
    private val FIRM = Regex("^M\\s*/\\s*S\\b\\.?\\s*", RegexOption.IGNORE_CASE)
    private val KIN = Regex("(?:\\b[SDWC]\\s*/\\s*[O0]\\b|\\b(?:son|daughter|wife|care) of\\b).*", RegexOption.IGNORE_CASE)
    private val PLATE = Regex("(?<![A-Z0-9])([A-Z]{2})[ -]{0,3}(\\d{1,2})[ -]{0,3}([A-Z]{0,3})[ -]{0,3}(\\d{1,4})(?![A-Z0-9])")
    private val PHONE = Regex("(?<![A-Za-z0-9@*])[*xX\\d][*xX\\d \\-]{6,13}\\d(?![A-Za-z0-9@])")

    fun clean(text: String): String = text.trimStart(' ', ':', '-', '=', '.', '/').trim()

    /** Forms are often printed in two languages at once. Only the Latin half is read. */
    fun latin(text: String): String = text.map { if (it.code < 0x250 || it == '\u20B9' || it.code in 0x2010..0x201F) it else ' ' }.joinToString("").replace(Regex("\\s+"), " ").replace(Regex("^[ /]+"), "").trim()

    /** The name of a person or a firm. With [sure] a number that is glued to it is cut off, without it such a text is no name. */
    fun person(raw: String, sure: Boolean = false): String? {
        val whole = clean(raw)
        val firm = FIRM.containsMatchIn(whole)
        val line = whole.replace(FIRM, "").split(NEXT_LABEL)[0].replace(KIN, "").substringBefore('/')
        val digit = line.indexOfFirst { it.isDigit() }
        if (digit >= 0 && !sure) return null
        val name = (if (digit >= 0) line.substring(0, digit) else line).substringBefore('(').trim(' ', '.', ',', ':', '-', '_', '*', '"').replace(Regex("\\s+"), " ")
        return name.takeIf { t -> t.length in 3..70 && t.count { it.isLetter() } >= 3 && !NO_NAME.containsMatchIn(t) }?.let { if (firm) "M/s $it" else it }
    }

    fun plates(text: String): List<String> = PLATE.findAll(text.uppercase()).mapNotNull { match ->
        val (state, office, series, number) = match.destructured
        if (state !in States.PLATES) null else listOf(state, office.padStart(2, '0'), series, number).filter { it.isNotEmpty() }.joinToString("-")
    }.toList()

    fun plate(text: String): String? = plates(text).firstOrNull()

    /** Ten characters, with a star for each hidden digit. Without a label only a number with stars is taken. */
    fun phone(text: String, labelled: Boolean): String? {
        for (match in PHONE.findAll(text)) {
            val value = match.value.replace(Regex("[\\s-]"), "").map { if (it.isDigit()) it else '*' }.joinToString("")
            val digits = value.count { it.isDigit() }
            if (value.length < 8 || digits < 2 || '*' !in value && !labelled) continue
            val ten = value.takeLast(10).padStart(10, '*')
            if ('*' in ten && !ten.last().isDigit() || '*' !in ten && ten[0] !in '6'..'9') continue
            return ten
        }
        return null
    }
}
